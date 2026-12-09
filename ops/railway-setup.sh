#!/usr/bin/env bash
# Crea en Railway TODO el backend: proyecto, PostgreSQL, servicio, variables (referencias a la base) y dominio público.
# Requisitos: Railway CLI (https://docs.railway.com/guides/cli) y haber ejecutado "railway login".
#
#   Paso 1 (backend):   ./ops/railway-setup.sh
#   Paso 2 (frontend):  despliegue en Vercel (ver docs/DESPLIEGUE.md) y luego
#                       ./ops/railway-setup.sh frontend https://su-app.vercel.app
#
# NO hay que crear secretos: JWT_SECRET se genera solo en la base y la contraseña del administrador
# aparece una vez en el registro del primer arranque (railway logs).
set -euo pipefail
cd "$(dirname "$0")/.."

SERVICE=backend

if [ "${1:-}" = "frontend" ]; then
  URL="${2:?uso: $0 frontend https://su-app.vercel.app}"
  URL="${URL%/}"
  # CORS_ORIGIN deja entrar al frontend; PUBLIC_URL es la dirección que lleva el QR de las etiquetas.
  railway variables --service "$SERVICE" --set "CORS_ORIGIN=$URL" --set "PUBLIC_URL=$URL"
  echo "Listo: el backend se reinicia solo con la dirección del frontend ($URL)."
  exit 0
fi

railway init --name carped-inventario
railway add --database postgres
railway add --service "$SERVICE"

# Referencias a la base de datos de Railway: se actualizan solas si cambia la contraseña o el host.
railway variables --service "$SERVICE" \
  --set 'PGHOST=${{Postgres.PGHOST}}' \
  --set 'PGPORT=${{Postgres.PGPORT}}' \
  --set 'PGDATABASE=${{Postgres.PGDATABASE}}' \
  --set 'PGUSER=${{Postgres.PGUSER}}' \
  --set 'PGPASSWORD=${{Postgres.PGPASSWORD}}' \
  --set 'SPRING_PROFILES_ACTIVE=prod'

# Sube y construye backend/ (usa backend/Dockerfile y backend/railway.json)
( cd backend && railway up --service "$SERVICE" --detach )
railway domain --service "$SERVICE"

echo
echo "Backend en construcción. Copie la dirección https://….up.railway.app de arriba:"
echo "  - en Vercel como VITE_API_URL"
echo "  - y cuando tenga la dirección de Vercel:  ./ops/railway-setup.sh frontend https://su-app.vercel.app"
echo "Contraseña inicial del administrador:  railway logs --service $SERVICE | grep 'PRIMER ARRANQUE'"
