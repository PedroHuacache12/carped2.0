# Despliegue: backend en Railway + frontend en Vercel

```
Navegador ──► Vercel (frontend Vue, https) ──── VITE_API_URL ───►  Railway (backend Spring Boot) ──► PostgreSQL (Railway)
```

## Qué se crea solo y qué no

| Cosa | ¿Cómo? |
|---|---|
| Tablas de la base | **Solo.** Flyway crea todo el esquema (V1 … V14) en el primer arranque. |
| Clave de firma de sesiones (`JWT_SECRET`) | **Sola.** Si no se define, se genera al azar y se guarda en la base (tabla `app_secret`): no cambia entre reinicios. |
| Administrador inicial | **Solo.** Usuario `admin` / correo `admin@carped.pe`. Si no define `ADMIN_PASSWORD`, la contraseña se genera y se imprime **una vez** en el registro (`PRIMER ARRANQUE`); el sistema obliga a cambiarla al entrar. |
| Fotos y documentos | **Solos.** Se guardan dentro de PostgreSQL (`STORAGE_TYPE=db`): sobreviven a los despliegues sin disco persistente y entran en los respaldos de la base. |
| Conexión a la base | Con las variables `PG*` que Railway entrega (el script y la guía las enlazan). |
| Dirección del frontend (`CORS_ORIGIN`, `PUBLIC_URL`) | **Manual, una vez**: solo se conoce después de crear el proyecto en Vercel. |

> Railway no permite crear servicios y variables desde un archivo del repositorio (`railway.json` solo configura la construcción), por eso se ofrecen dos caminos: el script de abajo (automático) o la guía por pantalla.

## 1. Backend en Railway

### Camino A — script (recomendado)

```bash
npm i -g @railway/cli      # una vez
railway login
./ops/railway-setup.sh     # crea proyecto, PostgreSQL, servicio, variables y dominio; sube el código
```

> El script no se ha probado contra una cuenta real; si algún comando de la CLI cambió de nombre, use el camino B (equivale paso a paso).

### Camino B — por pantalla

1. Railway → **New Project → Deploy from GitHub repo** → elija el repositorio.
2. En el servicio creado: **Settings → Root Directory = `backend`** (usa `backend/Dockerfile` y `backend/railway.json`).
3. **New → Database → Add PostgreSQL**.
4. En el servicio del backend → **Variables → Raw Editor** y pegue:
   ```
   PGHOST=${{Postgres.PGHOST}}
   PGPORT=${{Postgres.PGPORT}}
   PGDATABASE=${{Postgres.PGDATABASE}}
   PGUSER=${{Postgres.PGUSER}}
   PGPASSWORD=${{Postgres.PGPASSWORD}}
   SPRING_PROFILES_ACTIVE=prod
   ```
   (Si su base no se llama `Postgres`, cambie ese nombre.)
5. **Settings → Networking → Generate Domain** → copie la dirección `https://….up.railway.app`.
6. Mire los registros (**Deployments → View logs**): al terminar el arranque busque `PRIMER ARRANQUE` para ver la contraseña temporal del administrador.

Compruebe: `https://su-backend.up.railway.app/actuator/health` → `{"status":"UP"}`.

## 2. Frontend en Vercel

1. Vercel → **Add New → Project** → importe el mismo repositorio.
2. **Root Directory = `frontend`** (Vercel detecta Vite; `frontend/vercel.json` ya trae la redirección de la aplicación de una página y las cabeceras de seguridad).
3. **Environment Variables**:
   - `VITE_API_URL` = la dirección del backend (sin `/` final), ej. `https://su-backend.up.railway.app`
   - (opcional) `VITE_ENABLE_WORK` = `true` para mostrar Obras y Trabajos.
4. **Deploy**. Copie la dirección final, ej. `https://carped-inventario.vercel.app`.

## 3. Conectar los dos (una sola vez)

Con la dirección de Vercel, en Railway → backend → Variables:

```
CORS_ORIGIN=https://carped-inventario.vercel.app
PUBLIC_URL=https://carped-inventario.vercel.app
```

(o `./ops/railway-setup.sh frontend https://carped-inventario.vercel.app`). El backend se reinicia solo.

- `CORS_ORIGIN` acepta varias direcciones separadas por coma (por ejemplo el dominio propio y la vista previa de Vercel).
- **`PUBLIC_URL` va impresa dentro del QR de las etiquetas: defínala con el dominio definitivo ANTES de imprimir.** Si luego cambia de dominio, las etiquetas ya impresas dejarán de abrir la ficha (el código `HER-000123` impreso sigue sirviendo con lector manual).

## Variables del backend (resumen)

| Variable | Obligatoria | Para qué |
|---|---|---|
| `PGHOST` `PGPORT` `PGDATABASE` `PGUSER` `PGPASSWORD` | sí (referencias a la base de Railway) | conexión a PostgreSQL (alternativa: `DB_URL`, `DB_USER`, `DB_PASSWORD`) |
| `SPRING_PROFILES_ACTIVE=prod` | ya viene en el Dockerfile | perfil de producción |
| `CORS_ORIGIN` | sí, tras crear Vercel | quién puede llamar a la API |
| `PUBLIC_URL` | sí, tras crear Vercel | dirección dentro del QR |
| `JWT_SECRET` | no | si se omite se genera y guarda en la base |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | no | correo y contraseña inicial del administrador (solo se usan si aún no hay usuarios) |
| `STORAGE_TYPE` | no (`db`) | `db` = archivos en la base; `local` = carpeta `STORAGE_PATH` (requiere volumen) |
| `JWT_MINUTES`, `JWT_REFRESH_DAYS`, `LOGIN_MAX_FAILURES`, `LOGIN_WINDOW_MINUTES` | no | duración de sesión y límite de intentos |

## Después del despliegue

- Ingrese con `admin` (o `admin@carped.pe`) y la contraseña del registro; cambie la contraseña y cree los usuarios reales en **Usuarios**.
- **Respaldos:** active los respaldos de la base en Railway (Postgres → Backups). Como las fotos están en la base, quedan incluidas.
- **Tamaño de la base:** cada foto o PDF ocupa su tamaño (máx. 10 MB) dentro de PostgreSQL; si algún día hay miles de archivos conviene pasar a un almacenamiento de objetos (S3/R2). El código ya lo contempla: solo hay que añadir otra implementación de `FileStorage`.
- **Cámara del celular:** requiere HTTPS; Vercel y Railway ya lo dan.
- **Costos:** Railway cobra por uso (el backend Java usa ~300–500 MB de RAM); Vercel tiene plan gratuito para este tamaño.
- **Probar en local lo mismo que producción:** `docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build` (servidor propio, archivos en volumen).
