#!/bin/sh
# Starts the local database and loads dist/db_installer/sql (login + game).
# The schema name comes from URL in the server Database.ini files.
# Refuses to touch a database that already has tables, unless --force is given.
# --force DELETES the whole database (accounts, characters, everything) first.
set -eu

DIR=$(cd "$(dirname "$0")" && pwd)
DIST="$DIR/../dist"
SQL="$DIST/db_installer/sql"
CONTAINER=l2-forged-db
FORCE=0

case "${1:-}" in
	"") ;;
	--force) FORCE=1 ;;
	*) echo "Usage: $0 [--force]" >&2; exit 1 ;;
esac

db_name()
{
	sed -n 's#^URL *= *jdbc:mysql://[^/]*/\([A-Za-z0-9_]*\).*#\1#p' "$DIST/$1/config/Database.ini"
}

DB=$(db_name game)
[ -n "$DB" ] || { echo "No database name found in dist/game/config/Database.ini" >&2; exit 1; }
[ "$DB" = "$(db_name login)" ] || { echo "Login and game Database.ini name different databases." >&2; exit 1; }

# podman-compose hangs instead of failing when a port is taken, so look first.
check_ports()
{
	[ -z "$("$ENGINE" ps -q --filter "name=^$CONTAINER\$")" ] || return 0
	for port in $(sed -n 's/^ *- "127\.0\.0\.1:\([0-9]*\):.*/\1/p' "$DIR/compose.yml"); do
		if ss -ltnH "sport = :$port" | grep -q .; then
			echo "Port $port is in use. Stop what uses it (another L2 database?) or change it in compose.yml." >&2
			exit 1
		fi
	done
}

if command -v podman-compose >/dev/null 2>&1; then
	ENGINE=podman
	check_ports
	podman-compose -f "$DIR/compose.yml" up -d
else
	ENGINE=docker
	check_ports
	docker compose -f "$DIR/compose.yml" up -d
fi

client()
{
	"$ENGINE" exec -i "$CONTAINER" mariadb -h127.0.0.1 -uroot --default-character-set=utf8mb4 "$@"
}

# TCP only answers once first-time initialization is over.
echo "Waiting for the database ..."
tries=0
until client -e "SELECT 1" >/dev/null 2>&1; do
	tries=$((tries + 1))
	[ "$tries" -lt 60 ] || { echo "Database did not start. See: $ENGINE logs $CONTAINER" >&2; exit 1; }
	sleep 1
done

tables=$(client -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB'")
if [ "$tables" -gt 0 ] && [ "$FORCE" = 0 ]; then
	echo "$DB already has $tables tables, nothing changed. Use --force to delete it and reinstall." >&2
	exit 1
fi

client -e "DROP DATABASE IF EXISTS $DB; CREATE DATABASE $DB CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"

for file in "$SQL"/login/*.sql "$SQL"/game/*.sql; do
	echo "Loading ${file##*/}"
	client "$DB" < "$file" || { echo "Failed: $file. Fix it and run again with --force." >&2; exit 1; }
done

echo "Done: $(client -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB'") tables in $DB."
echo "phpMyAdmin: http://localhost:8080"
