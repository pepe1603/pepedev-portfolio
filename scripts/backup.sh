#!/bin/sh
# Backup del VPS: Postgres + Garage (garage/meta y garage/data). Ejecutar como root
# (los ficheros de Garage son del usuario del contenedor). Ejemplo de cron diario:
#   0 3 * * * /opt/pepedev-portfolio/scripts/backup.sh >> /var/log/portfolio-backup.log 2>&1
set -eu
cd "$(dirname "$0")/.."

DEST=${BACKUP_DIR:-/var/backups/portfolio}
KEEP_DAYS=${BACKUP_KEEP_DAYS:-14}
STAMP=$(date +%Y%m%d-%H%M%S)
mkdir -p "$DEST"

docker compose exec -T postgres pg_dump -U portfolio_app -Fc portfolio > "$DEST/postgres-$STAMP.dump"

# Copiar el LMDB en caliente puede dar una copia corrupta: el snapshot (en
# garage/meta/snapshots) es el que vale para restaurar. Los bloques de data/ son
# inmutables, así que copiarlos en caliente es seguro.
docker compose exec -T garage /garage meta snapshot
tar -czf "$DEST/garage-$STAMP.tar.gz" garage/meta garage/data

find "$DEST" -maxdepth 1 -type f \( -name 'postgres-*.dump' -o -name 'garage-*.tar.gz' \) -mtime +"$KEEP_DAYS" -delete
echo "Backup $STAMP en $DEST"
