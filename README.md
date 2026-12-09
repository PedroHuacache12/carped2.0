# Carped

| Carpeta | Contenido |
|---|---|
| `landing/` | Página web pública de Carped SAC (HTML estático) |
| `backend/` | API del sistema de inventario: Spring Boot 4 · Java 21 · PostgreSQL |
| `frontend/` | Interfaz del sistema de inventario: Vue 3 · Vite |
| `docs/` | Propuesta técnica, decisiones y estado del sistema ([sección 22](docs/PROPUESTA_TECNICA.md#22-estado-actual-del-sistema-lo-que-hay-lo-que-está-oculto-y-por-qué)) |

## Qué incluye y qué está oculto

Herramientas con QR, custodia (entregas, devoluciones, transferencias, traslados), calidad, reportes, ubicaciones configurables, personal y usuarios. **Obras y trabajos** están construidos pero **ocultos en la interfaz** porque el cliente no los usa por ahora; se activan compilando el frontend con `VITE_ENABLE_WORK=true`. No hay modo offline ni consumibles, y el control de EPP está pendiente de decisión. Detalle y motivos en la sección 22 de la propuesta técnica.

## Desarrollo local

```bash
docker compose up -d                     # PostgreSQL en el puerto 5433
cd backend && ./mvnw spring-boot:run     # API en :8080
cd frontend && npm install && npm run dev  # UI en :5173
```

Variables útiles del backend: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ORIGIN`, `PUBLIC_URL` (base de la URL del QR), `STORAGE_PATH` (carpeta de fotos y PDF).

Usuario inicial: `admin@carped.pe` / `cambiar123` (solo desarrollo; en producción definir
`ADMIN_EMAIL`, `ADMIN_PASSWORD` y `JWT_SECRET` con el perfil `prod`).

Si cambió el esquema y la base local quedó con migraciones antiguas, recrearla:
`docker compose down -v && docker compose up -d`.

## Pruebas

```bash
cd backend && ./mvnw test   # requiere Docker encendido (Testcontainers levanta PostgreSQL)
```

El prototipo anterior (v0) se conserva en la etiqueta git `prototipo-v0`.

## Escáner QR y celular

La cámara solo funciona en **HTTPS** (o `localhost`). Para probar desde un celular en desarrollo use un túnel HTTPS (p. ej. `cloudflared tunnel --url http://localhost:5173`) y arranque el backend con `PUBLIC_URL` y `CORS_ORIGIN` apuntando a esa dirección. La app es instalable (PWA) desde el menú del navegador; no funciona sin internet.

**Antes de imprimir etiquetas reales** defina el dominio definitivo en `PUBLIC_URL`: el QR guarda esa URL.

## Producción

**Nube (Railway + Vercel):** [docs/DESPLIEGUE.md](docs/DESPLIEGUE.md): la base, la clave de sesiones y el administrador se crean solos; solo falta conectar las dos direcciones.

Ver [docs/OPERACIONES.md](docs/OPERACIONES.md): instalación con `docker-compose.prod.yml`, copias de seguridad (`ops/backup.sh`, `ops/restore.sh`), seguridad y monitoreo. La integración continua (`.github/workflows/ci.yml`) corre las pruebas y compila el frontend en cada push.
