#!/usr/bin/env bash
# Restaura una copia. DESTRUYE los datos actuales. Uso: ops/restore.sh backups/db-AAAA.dump [backups/files-AAAA.tar]
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash en Windows no debe reescribir rutas como /data
DB="${1:?indique el archivo .dump}"; FILES="${2:-}"
COMPOSE="docker compose -f docker-compose.prod.yml --env-file .env.prod"
read -r -p "Esto reemplaza TODOS los datos actuales. Escriba SI para continuar: " ok
[ "$ok" = "SI" ] || { echo "Cancelado"; exit 1; }
$COMPOSE stop backend
$COMPOSE exec -T db psql -U inventario -d postgres -c "DROP DATABASE IF EXISTS inventario WITH (FORCE)" -c "CREATE DATABASE inventario OWNER inventario"
$COMPOSE exec -T db pg_restore -U inventario -d inventario --no-owner < "$DB"
[ -z "$FILES" ] || $COMPOSE run --rm -T --no-deps --entrypoint sh backend -c "find /data/files -mindepth 1 -delete && tar -C /data -xf -" < "$FILES"
$COMPOSE start backend
echo "Restauración terminada."
