#!/usr/bin/env bash
# Fills an empty database from a backup: restore.sh <file.dump.age> <file with the private key>
# For the regular rehearsal and for a new server. Refuses when the database already holds anything.
set -euo pipefail
file=$(realpath "${1:?Which backup?}")
key=$(realpath "${2:?Which private key?}")
cd "$(dirname "$0")"

docker compose up -d --wait postgres
sql() { docker compose exec -T postgres psql -U elan -d elan -v ON_ERROR_STOP=1 -At -c "$1"; }

if [[ $(sql "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'") != 0 ]]; then
    echo "The database is not empty, nothing was changed" >&2
    exit 1
fi
age -d -i "$key" "$file" \
    | docker compose exec -T postgres pg_restore -U elan -d elan --no-owner --exit-on-error --single-transaction
echo "Restored: $(sql 'SELECT count(*) FROM client') clients, $(sql 'SELECT count(*) FROM appointment') appointments," \
    "last change $(sql 'SELECT max(occurred_at) FROM audit_log')"
