#!/usr/bin/env bash
# Sends an encrypted copy of the database to another provider. Runs every night and before each new version.
set -euo pipefail
cd "$(dirname "$0")"

setting() { sed -n "s/^$1=//p" .env | tail -1 | tr -d "'"; }
key=$(setting ELAN_BACKUP_KEY)
target=$(setting ELAN_BACKUP_TARGET)
days=$(setting ELAN_BACKUP_DAYS)
ping=$(setting ELAN_BACKUP_PING)
[[ -n $key && -n $target ]] || { echo "Set ELAN_BACKUP_KEY and ELAN_BACKUP_TARGET in .env" >&2; exit 1; }
export RCLONE_CONFIG=$PWD/rclone.conf

file=$(mktemp)
trap 'rm -f "$file"' EXIT
# Encrypted before it touches the disk. pipefail stops here when the dump breaks off, so half a copy is never sent.
docker compose exec -T postgres pg_dump -U elan -d elan --format=custom | age -r "$key" >"$file"

name=elan-$(date -u +%Y%m%dT%H%M%SZ).dump.age
rclone copyto "$file" "$target/$name"
[[ $(rclone size "$target/$name" --json) == *"\"bytes\":$(stat -c %s "$file")"* ]] \
    || { echo "The copy did not arrive whole" >&2; exit 1; }
# Only after the new copy has arrived, and only our own files.
rclone delete "$target" --include 'elan-*.dump.age' --min-age "${days:-30}d"

[[ -z $ping ]] || curl -fsS -m 20 --retry 3 -o /dev/null "$ping"
echo "Backup $name is stored"
