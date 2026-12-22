#!/usr/bin/env bash
# Puts one version on this server: deploy.sh <version> [registry user, whose token comes on standard input]
# Makes a backup first, waits until the app answers and otherwise goes back to the previous version.
set -euo pipefail
cd "$(dirname "$0")"

version=${1:?Which version?}
[[ $version =~ ^[0-9a-f]{40}$ ]] || { echo "Not a version: $version" >&2; exit 1; }
setting() { sed -n "s/^$1=//p" .env | tail -1 | tr -d "'"; }
previous=$(setting ELAN_VERSION)

use() { sed -i "s/^ELAN_VERSION=.*/ELAN_VERSION=$1/" .env; }
start() { docker compose up -d --remove-orphans --wait --wait-timeout 240; }

grep -q '^ELAN_VERSION=' .env || { echo "ELAN_VERSION is missing in .env" >&2; exit 1; }
if [[ $(setting ELAN_ACCESS) == open ]]; then
    [[ -z $(setting SPRING_PROFILES_ACTIVE) ]] || { echo "An open site must not run with a test profile" >&2; exit 1; }
    [[ -n $(setting ELAN_BACKUP_TARGET) ]] || { echo "An open site needs backups: set ELAN_BACKUP_TARGET" >&2; exit 1; }
fi

if [[ -n ${2:-} ]]; then
    # The token is valid only as long as the workflow runs, and is not kept here.
    DOCKER_CONFIG=$(mktemp -d)
    export DOCKER_CONFIG
    trap 'rm -rf "$DOCKER_CONFIG"' EXIT
    docker login ghcr.io -u "$2" --password-stdin >/dev/null
    ELAN_VERSION=$version docker compose pull -q
fi

if [[ -n $(setting ELAN_BACKUP_TARGET) && -n $(docker compose ps -q postgres) ]]; then
    ./backup.sh
fi

use "$version"
if start; then
    echo "Version $version is running"
    docker image prune -af --filter "until=336h" >/dev/null
    exit 0
fi

echo "Version $version did not start" >&2
docker compose ps --format '{{.Service}}: {{.Status}}' >&2
if [[ $previous =~ ^[0-9a-f]{40}$ && $previous != "$version" ]]; then
    use "$previous"
    start && echo "Went back to version $previous" >&2
fi
exit 1
