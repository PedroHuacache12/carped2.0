#!/usr/bin/env bash
# Copia de seguridad: base de datos (pg_dump) + archivos (fotos y PDF). Uso: ops/backup.sh [carpeta_destino]
# Programar a diario (cron):  30 2 * * * cd /ruta/al/repo && ops/backup.sh /var/backups/carped
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash en Windows no debe reescribir rutas como /data
DEST="${1:-./backups}"; KEEP_DAYS="${KEEP_DAYS:-14}"
COMPOSE="docker compose -f docker-compose.prod.yml --env-file .env.prod"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$DEST"
$COMPOSE exec -T db pg_dump -U inventario -d inventario --format=custom --no-owner > "$DEST/db-$STAMP.dump"
$COMPOSE exec -T backend tar -C /data -cf - files > "$DEST/files-$STAMP.tar"
# una copia que no se puede leer no es una copia: verificar antes de dar por buena
$COMPOSE exec -T db pg_restore --list < "$DEST/db-$STAMP.dump" > /dev/null
find "$DEST" -name 'db-*.dump' -mtime +"$KEEP_DAYS" -delete
find "$DEST" -name 'files-*.tar' -mtime +"$KEEP_DAYS" -delete
echo "OK: $DEST/db-$STAMP.dump y files-$STAMP.tar (se conservan $KEEP_DAYS días). Copie también esta carpeta FUERA del servidor."
