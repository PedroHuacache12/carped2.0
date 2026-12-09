# Carped

| Carpeta | Contenido |
|---|---|
| `landing/` | Página web pública de Carped SAC (HTML estático) |
| `backend/` | API del sistema de inventario: Spring Boot 4 · Java 21 · PostgreSQL |
| `frontend/` | Interfaz del sistema de inventario: Vue 3 · Vite |
| `docs/` | Propuesta técnica y decisiones |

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
