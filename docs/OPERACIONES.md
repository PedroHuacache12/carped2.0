# Operación y despliegue

Guía para quien instala y mantiene el sistema. Todo lo de aquí fue probado en local con `docker-compose.prod.yml` (arranque, cambio de contraseña inicial, límite de intentos, copia y restauración con archivos). **No se ha desplegado en ningún servidor**: eso requiere decidir hosting y dominio.

## 1. Qué se instala

| Pieza | Imagen | Notas |
|---|---|---|
| `db` | PostgreSQL 16 | Sin puerto publicado: solo la ve el backend. Volumen `pgdata`. |
| `backend` | Java 21 (usuario sin privilegios) | Perfil `prod`. Volumen `files` (fotos y PDF). |
| `web` | nginx sin privilegios | Sirve la aplicación y reenvía `/api` al backend (mismo origen, sin CORS). |
| `caddy` *(opcional)* | Caddy 2 | HTTPS automático. Con `--profile https`. |

Costo orientativo: un servidor pequeño (2 GB de RAM) alcanza para este volumen; 5–12 USD/mes en un VPS, más el dominio.

## 2. Primera instalación

```bash
cp .env.prod.example .env.prod      # completar: DB_PASSWORD, JWT_SECRET (openssl rand -base64 36), PUBLIC_URL, ADMIN_*
docker compose -f docker-compose.prod.yml --env-file .env.prod --profile https up -d --build
```

- Si falta una variable obligatoria, la aplicación **no arranca** (por diseño).
- Al primer ingreso, el administrador debe cambiar la contraseña inicial; hasta entonces la API solo permite cambiarla.
- **`PUBLIC_URL` va dentro del QR de las etiquetas.** Fíjela al dominio definitivo *antes* de imprimir etiquetas reales.
- La cámara del celular exige HTTPS: use el perfil `https` (Caddy) o el HTTPS de su plataforma.

## 3. Actualizar

```bash
git pull
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```
Las migraciones de base de datos (Flyway) se aplican solas al arrancar. **Haga una copia antes de actualizar** (sección 4).

## 4. Copias de seguridad (obligatorio)

```bash
ops/backup.sh /var/backups/carped          # base de datos + archivos; verifica que la copia se pueda leer
```
- Programarlo a diario: `30 2 * * * cd /ruta/repo && ops/backup.sh /var/backups/carped`.
- Se conservan 14 días (`KEEP_DAYS`). **Copie también la carpeta fuera del servidor** (otro disco o almacenamiento en la nube): una copia en el mismo servidor no protege si el servidor se pierde.
- Restaurar (destruye los datos actuales y pide confirmación): `ops/restore.sh backups/db-AAAA.dump backups/files-AAAA.tar`.
- **Pruebe una restauración en un entorno aparte al menos cada trimestre.** Una copia no probada no es una copia.

## 5. Seguridad: qué hay y qué falta

Implementado y probado:
- Contraseñas con BCrypt, mínimo 10 caracteres; la que asigna un administrador es temporal y obliga a cambiarla.
- Límite de intentos: 5 fallos por cuenta+IP en 15 minutos (y un tope por IP); responde 429.
- Sesiones: acceso de 30 min + refresh con rotación; reutilizar uno viejo cierra todas las sesiones; desactivar un usuario o cambiar su contraseña las cierra.
- Permisos por rol en cada endpoint (con pruebas de acceso denegado); historial de movimientos y auditoría de solo inserción (triggers en la base).
- Cabeceras: CSP estricta, HSTS (bajo HTTPS), `nosniff`, `X-Frame-Options`, sin `Referrer`; errores sin rastros internos; archivos subidos validados por contenido, no por el tipo declarado.
- Cada petición lleva `X-Request-Id`, que también queda en el registro de auditoría y en los logs.
- Exportaciones CSV protegidas contra inyección de fórmulas.

Límites conocidos (decisiones, no olvidos):
- El freno de intentos vive en memoria: vale para **una** instancia del backend (la configuración actual). Con varias, habría que moverlo a la base de datos o al proxy.
- El token de acceso dura 30 min y no se puede revocar antes (se mitiga con vida corta + refresh rotado).
- Los tokens se guardan en `localStorage`; la CSP estricta mitiga el robo por scripts. Pasar a cookies `HttpOnly` es una mejora futura.
- No hay doble factor de autenticación. Recomendable si el sistema se expone a internet con datos sensibles.
- Los archivos están en disco local del servidor. Si crece, migrar a almacenamiento tipo S3 (la interfaz `FileStorage` ya lo permite).

## 6. Monitoreo mínimo

- Salud: `GET /actuator/health` (el contenedor ya tiene `HEALTHCHECK`). Conecte un monitor externo gratuito (p. ej. UptimeRobot) a `https://su-dominio/actuator/health`.
- Logs: `docker compose -f docker-compose.prod.yml logs -f backend` — cada línea lleva el `requestId`. Cuando un usuario reporte un error, pídale la hora y busque por ese identificador (se muestra en la cabecera `X-Request-Id`).
- Disco: vigile el espacio del volumen de la base y de archivos.

## 7. Problemas frecuentes

| Síntoma | Causa probable |
|---|---|
| El backend no arranca y el log dice "defina …" | Falta una variable obligatoria en `.env.prod`. |
| "Demasiados intentos fallidos" | Se superó el límite; esperar 15 min o reiniciar el backend (borra el contador). |
| La cámara no abre | La página no está en HTTPS, o el navegador no tiene permiso de cámara. |
| Etiquetas viejas abren un dominio que ya no existe | `PUBLIC_URL` cambió después de imprimir. El escáner de la app igual las lee (solo usa el identificador). |
| Error de checksum de Flyway | La base tiene un esquema de otra versión de desarrollo; en producción nunca se editan migraciones ya aplicadas. |
