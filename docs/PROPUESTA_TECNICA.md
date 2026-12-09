# Propuesta técnica y funcional — Sistema de gestión de herramientas y trazabilidad

> Las secciones 1 a 20 son la **propuesta original**. Para saber **cómo está el sistema hoy** (qué funciona, qué está oculto y por qué, qué falta) vaya a la **sección 22**; el avance por fases está en la 21.
> Fecha: 2026-12-09. Idioma de la UI: español. Identificadores de código/BD/API: inglés (ver D-11).

---

## 0. Resumen ejecutivo

1. **Lo que existe hoy es un prototipo** (≈50 clases Java, 8 archivos Vue) que resuelve "quién tiene qué" con un único campo de estado. Viola el principio 3.1 (activo ≠ ubicación ≠ custodio). **Propongo reescribir el esquema de BD y el núcleo de movimientos**, conservando el esqueleto (Spring Boot, seguridad JWT, manejo de errores, empaquetado en capas).
2. **El stack se mantiene: Spring Boot + PostgreSQL + Vue.** El prompt prefiere Laravel/FastAPI/React "si no hay restricciones"; sí hay una restricción: usted pidió Spring Boot en 5 capas y ya existe código. Cambiar de stack solo añadiría costo.
3. **El diseño gira sobre tres ideas**: (a) la *custodia* es una tabla propia con una restricción única parcial que impide dos custodias activas; (b) la *ubicación* es un árbol (lista de adyacencia + ruta materializada); (c) el *historial* es un libro mayor (ledger) de solo-inserción, protegido también por la base de datos, no solo por la aplicación.
4. **Hay una contradicción de alcance que debe resolverse antes de construir** (ver §17, D-1): en la conversación inicial el sistema era *solo para administración, sin offline y sin técnicos usando el sistema*. Este prompt exige confirmación de recepción por el trabajador, escáner móvil y modo offline. Son tres productos de tamaño muy distinto.
5. **Recomendación de fases**: primero el núcleo de custodia con operación por el almacenero (fases 1–3), luego móvil/QR (fase 5) y offline solo si se confirma la necesidad real (fase 6).
6. **Costo de infraestructura estimado**: 5–12 USD/mes (app + Postgres administrado) + almacenamiento de fotos en un bucket compatible con S3 (capa gratuita de Cloudflare R2 o Backblaze B2 alcanza para este volumen). El escaneo con cámara exige **HTTPS**, por lo que el dominio con certificado es obligatorio desde la fase 5.

---

## 1. Diagnóstico del proyecto actual

### 1.1 Qué hay

| Área | Contenido |
|---|---|
| Raíz del repo | Landing estática (`index.html`, `assets/`, `logos/`, `terminos.html`, `sitemap.xml`…) **mezclada** con `backend/` y `frontend/` |
| `backend/` | Spring Boot 4.2.0, Java 21, Maven, JPA + Flyway + PostgreSQL, Spring Security (JWT HS256 vía oauth2-resource-server). Paquetes `controller / service(+impl) / repository / model / dto / config / exception` |
| `frontend/` | Vue 3 + Vite, sin router, sin TypeScript, JavaScript plano, 5 componentes |
| BD | Migración `V1__esquema_inicial.sql`: `usuario, persona, ubicacion, herramienta, movimiento` |
| Infra local | `docker-compose.yml` con Postgres 16 en el puerto **5433** (el 5432 está ocupado por un Postgres de Windows) |
| Pruebas | 6 pruebas: 5 unitarias con Mockito sobre las reglas de salida/devolución y 1 de arranque de contexto contra H2 |
| Git | Un solo commit (`Initial commit`, solo la landing). **`backend/`, `frontend/`, `docker-compose.yml` y `.gitignore` están sin versionar** |

### 1.2 Qué sirve y qué no

**Se conserva:** estructura de capas, `SecurityConfig` (JWT stateless, CORS), `GlobalExceptionHandler` con `ProblemDetail`, Flyway, patrón de DTO como `record`.

**Se rehace:**

| Problema detectado | Consecuencia | Resolución propuesta |
|---|---|---|
| `herramienta.estado` mezcla disponibilidad, custodia y mantenimiento (`EN_USO`, `REPARACION`…). La ubicación y el responsable se *deducen* del último movimiento | Imposible cambiar de ubicación sin cambiar de custodio (o al revés); viola 3.1 y reglas 12–13 | Custodia y ubicación como conceptos separados (§5, §6) |
| `movimiento` es una tabla normal: se puede hacer `UPDATE`/`DELETE` | Historial alterable, viola 3.4 | Triggers de BD que prohíben `UPDATE/DELETE` + revocar permisos (§12) |
| Ubicación = tabla plana (`nombre, tipo, dirección`) | No representa Altillo → Estante → Nivel | Árbol jerárquico (§5) |
| Un solo rol (`ADMIN`), sin permisos en el backend | Incumple §6 | RBAC por permisos con `@PreAuthorize` (§9) |
| Sin idempotencia ni bloqueo pesimista; solo `@Version` | Doble entrega posible bajo carga; reintentos duplican | `SELECT … FOR UPDATE` + índice único parcial + `Idempotency-Key` (§10) |
| Sin auditoría de cambios de datos maestros | Incumple 3.4 / módulo 9 | `audit_log` con diff JSON (§12) |
| Pruebas con **H2** | H2 no replica índices parciales, triggers ni bloqueos: **las pruebas de concurrencia no serían válidas** | Pruebas de integración con **Testcontainers + PostgreSQL real** (Docker ya está disponible) |
| Persona = técnico sin vínculo con usuario; sin estado laboral/fechas | Incumple módulo 5 | `employee` separado de `app_user`, vinculables |
| Borrado lógico en todas las tablas | Un `activo=false` en una herramienta con historial es ambiguo | Estados de ciclo de vida explícitos (§6.3) |
| Landing y sistema en la misma raíz | Despliegues y revisiones mezclados | Mover a `landing/`, `backend/`, `frontend/`, `docs/` (D-10) |
| Credenciales/secretos por defecto en `application.properties` | Riesgo si se despliega sin configurar | Fallar el arranque en perfil `prod` si faltan `JWT_SECRET`/`ADMIN_PASSWORD` |
| Frontend sin TypeScript ni router | Difícil de mantener con 20 pantallas | Vue 3 + TypeScript + Vue Router + Pinia (D-4) |

**Como no hay datos de producción, la migración V1 puede reescribirse sin migrar datos.** Esto debe confirmarse (D-9).

---

## 2. Arquitectura propuesta

### 2.1 Estilo: monolito modular

Un solo despliegue Spring Boot. Sin microservicios, Kafka, Elasticsearch ni Redis (3.5). 1 000 activos y decenas de movimientos al día los soporta PostgreSQL con holgura.

```
┌────────────┐   HTTPS    ┌──────────────────────────────┐    ┌────────────┐
│ Vue 3 PWA  │ ─────────► │ Spring Boot (monolito)       │ ─► │ PostgreSQL │
│ (admin +   │  REST/JSON │  controller→service→repo     │    └────────────┘
│  móvil)    │ ◄───────── │  JWT + RBAC + auditoría      │ ─► ┌────────────┐
└────────────┘            └──────────────────────────────┘    │ Bucket S3  │
                                                              │ (fotos/PDF)│
                                                              └────────────┘
```

### 2.2 Las 5 capas dentro de módulos por funcionalidad

Para no acabar con un paquete `service` de 60 clases, cada módulo lleva sus 5 capas (cumple su requisito y escala):

```
com.carped.inventory
├── common/        config, security, exception, audit, idempotency
├── identity/      controller · service(+impl) · repository · model · dto
├── hr/            employees
├── location/      árbol de ubicaciones
├── asset/         activos, categorías, QR, etiquetas
├── project/       obras, trabajos, solicitudes
├── custody/       entregas, devoluciones, transferencias, ledger  ← núcleo
├── quality/       inspecciones, incidentes, mantenimiento
├── report/        dashboard y reportes
└── storage/       adjuntos (interfaz + implementación S3)
```

Regla: **toda la lógica de negocio vive en `service/impl`**. El frontend solo presenta y envía intenciones ("entregar estos activos a este trabajador"), nunca calcula estados (regla 14.4).

### 2.3 Tecnología

| Necesidad | Decisión | Justificación |
|---|---|---|
| Backend | Spring Boot 4.2 / Java 21 (existente) | Restricción del usuario; JPA + transacciones + bloqueos maduros |
| BD | PostgreSQL 16 | Índices únicos parciales, `FOR UPDATE`, triggers, JSONB, CTE recursivas |
| Migraciones | Flyway (existente) | — |
| Autenticación | JWT de vida corta (15–30 min) + refresh token rotativo | Hoy dura 12 h sin renovación; para móvil y offline es insuficiente |
| QR | ZXing (`com.google.zxing`) en backend | Sin servicios externos |
| PDF (etiquetas, comprobantes) | OpenPDF (LGPL) | Ligero; evita un motor de plantillas pesado |
| Excel | Apache POI (`SXSSFWorkbook` en streaming) | Estándar |
| Archivos | Interfaz `FileStorage` + implementación S3 (R2/B2/MinIO) y una local para desarrollo | Evita acoplarse a un proveedor |
| Frontend | Vue 3 + TypeScript + Vue Router + Pinia + Vite, PWA | Continuidad con lo existente; el prompt pide React/Next pero nada obliga: es una app autenticada, sin necesidad de SEO |
| Escáner QR en navegador | `BarcodeDetector` con *fallback* a `@zxing/browser` | Funciona en Chrome Android; iOS Safari necesita el fallback |
| Pruebas | JUnit 5, Mockito, **Testcontainers (PostgreSQL)**, MockMvc | Validan restricciones reales de BD |
| Observabilidad | Logs JSON con `requestId`; actuator solo `health` | Proporcional |

---

## 3. Módulos y funcionalidades

| # | Módulo | Alcance propuesto | Fase |
|---|---|---|---|
| 1 | Dashboard | KPIs calculados con consultas reales; gráficos con barras/tabla simples | 4 |
| 2 | Activos | Alta individual, categorías jerárquicas, estado físico y de ciclo de vida, adjuntos, ficha | 1 |
| 3 | QR/Etiquetas | QR por activo, etiquetas PDF en varios tamaños, escaneo | 1 (generación) / 5 (escaneo) |
| 4 | Ubicaciones | Árbol, mover subárboles, conteos, desactivar | 1 |
| 5 | Personal | Trabajadores, estado laboral, vista de custodias | 1 |
| 6 | Obras | CRUD y estados | 3 |
| 7 | Trabajos | CRUD, personal, solicitud → aprobación → entrega → devolución | 3 |
| 8 | Custodias | Entrega, devolución, transferencia, traslado, operaciones múltiples | 2 |
| 9 | Trazabilidad/Auditoría | Ledger, línea de tiempo, `audit_log`, reversiones | 2 |
| 10 | Inspecciones/Mantenimiento | Inspección, incidentes, mantenimiento, bloqueos | 4 |
| — | Reportes | 18 reportes con filtros y export Excel/PDF | 4 |
| — | Usuarios/Permisos | RBAC configurable | 1 |
| — | PWA móvil | Escáner, confirmaciones, reporte de daños | 5 |
| — | Offline | Cola de sincronización | 6 (condicional) |
| — | **Consumibles** | Stock por cantidad (no por unidad) | **Fuera de alcance salvo aprobación (D-6)** |

**Consumibles:** el prompt los distingue correctamente de los activos. Modelarlos exige otra mecánica (saldo por ubicación, entradas/salidas por cantidad). Propongo **no incluirlos en las primeras fases**; la tabla `asset_category` lleva un flag `tracking_mode` (`INDIVIDUAL` | `CONSUMABLE`) para no cerrar la puerta, pero solo se implementa `INDIVIDUAL`.

---

## 4. Casos de uso principales

| ID | Caso de uso | Actor | Resultado |
|---|---|---|---|
| CU-01 | Registrar activo | Almacenero | Activo con código `HER-000125`, QR y ubicación inicial; evento `REGISTRO` en el ledger |
| CU-02 | Imprimir etiquetas | Almacenero | PDF con N etiquetas en la plantilla elegida |
| CU-03 | Administrar ubicaciones | Admin/Almacenero | Crear, renombrar, mover, desactivar nodos |
| CU-04 | Entregar herramientas (1..N) | Almacenero | Documento de entrega + custodias pendientes de confirmación |
| CU-05 | Confirmar recepción | Trabajador (o almacenero en su nombre, D-2) | Custodias `ACTIVA` |
| CU-06 | Devolver herramientas | Almacenero | Custodia `CERRADA`, estado físico verificado, ubicación destino |
| CU-07 | Transferir custodia | Trabajador origen + autorizador + trabajador destino | Custodia anterior cerrada, nueva abierta, ambas trazables |
| CU-08 | Trasladar entre ubicaciones | Almacenero | Cambio de ubicación (custodio intacto) en uno o dos pasos |
| CU-09 | Programar trabajo y solicitar herramientas | Supervisor | Solicitud (no es entrega) |
| CU-10 | Aprobar solicitud | Supervisor/Almacenero | Reserva lógica, aún sin entrega |
| CU-11 | Reportar daño/pérdida | Trabajador/Almacenero | Incidente, bloqueo del activo, última custodia conservada |
| CU-12 | Inspeccionar y mantener | Almacenero | Inspección, orden de mantenimiento, regreso a servicio |
| CU-13 | Corregir un movimiento erróneo | Admin | Evento `REVERSION` + nuevo movimiento correcto |
| CU-14 | Consultar línea de tiempo | Auditor/Admin | Historial completo e inmutable |
| CU-15 | Escanear QR | Cualquiera autenticado | Ficha según permisos |
| CU-16 | Sincronizar operaciones offline | Almacenero/Trabajador | Cada operación confirmada o rechazada con motivo |

---

## 5. Modelo de ubicaciones jerárquicas

### 5.1 Decisión

**Lista de adyacencia (`parent_id`) + ruta materializada (`path`)**, en una única tabla `location`.

| Alternativa | Veredicto |
|---|---|
| Tablas separadas `site`, `warehouse`, `room`, `shelf`… | ❌ Rígido: contradice "no obligar a que todos los almacenes tengan los mismos niveles" |
| `ltree` de PostgreSQL | ✅ Posible, pero ata el modelo a una extensión y complica JPA |
| Closure table | ➖ Correcta, pero excesiva para unos cientos de nodos |
| **Adyacencia + `path` materializado** | ✅ Simple, consultas de subárbol con `path LIKE '/1/4/%'` indexable; mover un nodo = actualizar el `path` del subárbol en una transacción |

### 5.2 Esquema

```
location_type(id, code UNIQUE, name, active)          -- configurable: SEDE, ALMACEN, CUARTO, ESTANTE…
location(
  id, parent_id → location,
  type_id → location_type,
  code UNIQUE NULL, name,
  path        TEXT NOT NULL,       -- '/1/4/9/'
  depth       INT  NOT NULL,
  project_id  → project NULL,      -- depósito temporal de una obra
  active, version, created_at, created_by
)
UNIQUE (parent_id, lower(name))     -- sin hermanos duplicados
INDEX  (path text_pattern_ops)
```

- "Sede", "Almacén" y "Depósito de obra" **no son tablas aparte**: son nodos raíz (o de primer nivel) con un tipo. Eliminamos `sites` y `warehouses` de la lista del prompt; justificación: duplicarían `location` sin aportar integridad.
- Los tipos son **descriptivos**: la BD no impone qué tipo puede ir bajo cuál.
- **Mover un nodo** (`POST /locations/{id}/move`): bloquea el nodo, verifica que el destino no esté en su propio subárbol (evita ciclos), actualiza `parent_id`, `path` y `depth` del subárbol, registra `audit_log`. Los activos no cambian de ubicación (siguen apuntando a la misma fila).
- **Desactivar:** no permitido si contiene activos actuales o hijos activos.
- **Un activo apunta siempre a una hoja o nodo concreto**: `asset.current_location_id`. El conteo por almacén se obtiene con `path LIKE`.
- **Capacidad**: columna `capacity` nullable reservada, sin lógica por ahora.

---

## 6. Modelo de activos, custodia y movimientos

### 6.1 Diagrama entidad-relación (núcleo)

```mermaid
erDiagram
    app_user ||--o| employee : "puede vincularse a"
    app_user }o--o{ role : tiene
    role }o--o{ permission : otorga
    app_user }o--o{ project : "alcance (supervisor)"

    asset_category ||--o{ asset_category : "padre"
    asset_category ||--o{ asset : clasifica
    location ||--o{ location : "padre"
    location_type ||--o{ location : tipifica
    project ||--o{ location : "depósitos"
    location ||--o{ asset : "ubicación actual (caché)"

    project ||--o{ work_order : contiene
    work_order ||--o{ work_order_employee : asigna
    employee ||--o{ work_order_employee : participa
    work_order ||--o{ work_order_asset : "solicita/aprueba"
    asset ||--o{ work_order_asset : requerido

    operation_document ||--o{ custody_assignment : agrupa
    operation_document ||--o{ asset_movement : agrupa
    asset ||--o{ custody_assignment : "custodias (historial)"
    employee ||--o{ custody_assignment : responsable
    work_order ||--o{ custody_assignment : "finalidad (opcional)"
    asset ||--o{ asset_movement : "ledger (solo inserción)"
    asset_movement ||--o| asset_movement : "revierte"

    asset ||--o{ inspection : tiene
    asset ||--o{ incident : tiene
    incident ||--o{ maintenance_record : origina
    asset ||--o{ maintenance_record : tiene
    attachment }o--|| asset : "adjunto a (polimórfico)"
    audit_log }o--|| app_user : "realizado por"
```

### 6.2 Tablas principales (diccionario resumido)

**`asset`** — el bien. Contiene *solo* datos del bien + dos columnas de **caché** mantenidas únicamente por el servicio de custodia.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | bigint PK | interno |
| `public_id` | uuid UNIQUE | **es lo que codifica el QR** (no secuencial, no adivinable) |
| `code` | varchar UNIQUE | `HER-000125`, generado por secuencia, inmutable |
| `name, description, brand, model, serial_number` | | |
| `category_id` | FK | |
| `acquired_on, supplier, acquisition_cost` | | |
| `physical_condition` | enum | `EXCELENTE, BUENO, REGULAR, DANADO, INCOMPLETO` |
| `lifecycle_status` | enum | `ACTIVO, EN_MANTENIMIENTO, FUERA_DE_SERVICIO, PERDIDO, BAJA` |
| `current_location_id` | FK nullable | caché; `NULL` = ubicación desconocida (p. ej. perdido) |
| `in_transit_to_id` | FK nullable | traslado en dos pasos |
| `version` | bigint | bloqueo optimista adicional |
| `created_at/by, updated_at/by` | | |

**El estado operativo visible NO se guarda como un campo editable**; se *calcula*:

```
si lifecycle_status ≠ ACTIVO                      → ese estado (MANTENIMIENTO, FUERA_DE_SERVICIO, PERDIDO, BAJA)
si no, si existe custodia PENDIENTE o ACTIVA       → ASIGNADO (PERMANENTE | TEMPORAL)
si no                                               → DISPONIBLE
```

Así es imposible tener "perdido y disponible" (regla 14) o "dado de baja y asignado": no existen como combinaciones almacenables. Un `CHECK` impide además `lifecycle_status IN ('PERDIDO','BAJA')` con ubicación en tránsito.

**`custody_assignment`** — quién es responsable, desde y hasta cuándo.

| Columna | Notas |
|---|---|
| `asset_id, employee_id` | |
| `kind` | `PERMANENTE` \| `TEMPORAL` |
| `work_order_id` | nullable; obligatorio solo para `TEMPORAL` si D-5 lo exige |
| `status` | `PENDIENTE_CONFIRMACION`, `ACTIVA`, `RECHAZADA`, `CERRADA` |
| `delivered_by` (usuario), `delivered_at` | quién entrega |
| `accepted_at`, `accepted_method` | `WORKER_APP`, `STOREKEEPER_ON_BEHALF`, `SIGNED_PAPER` |
| `expected_return_at` | nullable (permanentes) |
| `closed_at`, `closed_reason`, `received_by` | `DEVUELTA, TRANSFERIDA, PERDIDA, BAJA` |
| `delivery_document_id`, `closing_document_id` | |

```sql
-- La garantía dura contra dobles asignaciones (reglas 1 y 19):
CREATE UNIQUE INDEX uq_custody_one_open
  ON custody_assignment (asset_id)
  WHERE status IN ('PENDIENTE_CONFIRMACION','ACTIVA');
```

La aplicación valida y bloquea, pero **esta restricción es la última línea de defensa**: aunque un bug de código o una carrera se cuele, la BD rechaza el segundo `INSERT`.

**`operation_document`** — cabecera de una operación (comprobante). Una entrega de 5 herramientas = 1 documento + 5 custodias + 5 movimientos, en **una** transacción.

| Columna | Notas |
|---|---|
| `type` | `ENTREGA, DEVOLUCION, TRANSFERENCIA_CUSTODIA, TRASLADO, AJUSTE` |
| `number` | correlativo por tipo (`ENT-2026-000031`) |
| `status` | `CONFIRMADO`, `PENDIENTE_CONFIRMACION`, `ANULADO_POR_REVERSION` |
| `idempotency_key` | `UNIQUE(created_by, idempotency_key)` |
| `client_operation_id` (uuid), `client_occurred_at`, `server_received_at` | soporte offline |
| `created_by`, `pdf_attachment_id` | |

**`asset_movement`** — el libro mayor. **Solo inserción.**

| Columna | Notas |
|---|---|
| `id, document_id, asset_id` | |
| `type` | `REGISTRO, ENTREGA, DEVOLUCION, TRANSFERENCIA_CUSTODIA, TRASLADO_SALIDA, TRASLADO_RECEPCION, INSPECCION, DANO, PERDIDA, HALLAZGO, MANTENIMIENTO_INICIO, MANTENIMIENTO_FIN, BAJA, REVERSION` |
| `occurred_at` | **hora del servidor** (`now()`), nunca la del cliente |
| `performed_by` | usuario del sistema |
| `employee_id`, `from_custodian_id`, `to_custodian_id` | |
| `from_location_id`, `to_location_id` | |
| `work_order_id`, `custody_assignment_id` | |
| `condition_before/after` | |
| `reason`, `notes` | |
| `reverses_movement_id` | `UNIQUE`: un movimiento solo se revierte una vez |

Las ediciones de datos maestros (nombre, marca, etc.) **no** son movimientos: van a `audit_log` y la línea de tiempo del activo las muestra uniendo ambas fuentes.

### 6.3 Ubicación y custodia son independientes

| Operación | Cambia custodia | Cambia ubicación | Documento |
|---|---|---|---|
| Entrega | ✅ (abre) | opcional (destino de la entrega) | `ENTREGA` |
| Devolución | ✅ (cierra) | ✅ (ubicación de destino obligatoria) | `DEVOLUCION` |
| Transferencia de custodia | ✅ (cierra y abre) | ❌ | `TRANSFERENCIA_CUSTODIA` |
| Traslado | ❌ | ✅ | `TRASLADO` |

La ubicación solo se modifica a través de estas operaciones controladas (regla 12). `asset.current_location_id` es una **caché**; la verdad histórica es el ledger.

### 6.4 Consistencia (regla 13)

Una vista `v_asset_state` calcula el estado y la custodia actuales desde las tablas fuente, y una prueba automática compara el resultado con las columnas de caché de todos los activos. Si divergen, la prueba falla. En producción, el mismo chequeo corre como tarea nocturna y alerta; **no corrige silenciosamente**.

### 6.5 Pérdida y custodia

Al registrar una pérdida: la custodia se cierra con `closed_reason = PERDIDA` (se conserva `employee_id` como último custodio conocido), el activo pasa a `PERDIDO`, `current_location_id = NULL`, se crea un `incident` y un movimiento `PERDIDA`. Si el bien aparece: movimiento `HALLAZGO` → `ACTIVO` previa inspección.

---

## 7. Reglas de negocio y dónde se imponen

Cada regla se impone en **la capa más baja posible** (BD > servicio > UI).

| # | Regla | Capa principal | Mecanismo |
|---|---|---|---|
| 1 | Una sola custodia activa | **BD** | Índice único parcial `uq_custody_one_open` |
| 2 | No entregar si no disponible | Servicio | Estado calculado; `BusinessException(code=ASSET_NOT_AVAILABLE)` |
| 3 | En mantenimiento no se asigna | Servicio | `lifecycle_status ≠ ACTIVO` |
| 4 | Dado de baja sin movimientos operativos | Servicio + **BD** | Trigger en `asset_movement`: rechaza tipos operativos si `BAJA` |
| 5 | Trabajador inactivo no recibe | Servicio | `employee.status` |
| 6 | Devolución exige custodia existente | Servicio | Lee custodia abierta con bloqueo |
| 7 | Transferencia conserva custodio anterior | Servicio | Cierra y abre en la misma transacción; el movimiento guarda ambos |
| 8, 9 | Entrega/devolución registran quién da y quién recibe | **BD** | `NOT NULL` en `delivered_by`, `employee_id`, `received_by` |
| 10, 20 | Historial no se borra ni sobrescribe | **BD** | Triggers `BEFORE UPDATE OR DELETE` → `RAISE EXCEPTION`; `REVOKE UPDATE, DELETE` al rol de la app |
| 11 | Fechas consistentes | **BD** | `occurred_at DEFAULT now()` y sin valor desde el cliente |
| 12 | Ubicación solo por operaciones controladas | Servicio | Único servicio con permiso de escritura sobre `current_location_id`; sin endpoint de edición |
| 13 | Custodio actual = última asignación válida | Prueba + vista | §6.4 |
| 14 | Perdido no aparece disponible | Modelo | El estado se calcula; no es almacenable |
| 15 | Daño pasa por evaluación | Servicio | `incident` → `inspection` → decisión (mantenimiento / fuera de servicio / apto) |
| 16 | Sin ubicaciones incompatibles | Servicio | Un activo tiene exactamente una ubicación o `NULL`+tránsito; destino debe estar activo |
| 17 | Requerido ≠ asignado | Modelo | `work_order_asset` y `custody_assignment` son tablas separadas; la entrega referencia la solicitud |
| 18 | Operaciones masivas atómicas | Servicio | Una transacción por documento; todo o nada, con la lista de errores por activo |
| 19 | Concurrencia | BD + servicio | §10 |

---

## 8. Estados y ciclo de vida

```
Activo (lifecycle):   ACTIVO ⇄ EN_MANTENIMIENTO
                      ACTIVO → FUERA_DE_SERVICIO → (EN_MANTENIMIENTO | BAJA)
                      ACTIVO/…→ PERDIDO → ACTIVO (hallazgo, con inspección)
                      * → BAJA (terminal; solo reversión admin con motivo)

Custodia:             PENDIENTE_CONFIRMACION → ACTIVA → CERRADA
                      PENDIENTE_CONFIRMACION → RECHAZADA | (vencida/anulada)

Solicitud de trabajo: SOLICITADO → APROBADO → ENTREGADO → DEVUELTO
                                  ↘ RECHAZADO / CANCELADO

Traslado 2 pasos:     ENVIADO (asset.in_transit_to) → RECIBIDO
```

Las transiciones válidas viven en un único `enum` con un método `puedePasarA()`, probado de forma exhaustiva.

---

## 9. Roles y permisos

### 9.1 Modelo

RBAC por **permisos** (no por nombre de rol): `role ↔ permission` en tablas, editable por el administrador. El código solo conoce permisos (`@PreAuthorize("hasAuthority('custody:deliver')")`); los roles son agrupaciones configurables. Los permisos viajan en el JWT y se **revalidan contra la BD** en operaciones sensibles (un usuario desactivado pierde acceso sin esperar a que expire el token).

### 9.2 Permisos y roles semilla

| Permiso | Admin | Almacenero | Supervisor | Trabajador | Auditor |
|---|:-:|:-:|:-:|:-:|:-:|
| `asset:read` | ✅ | ✅ | ✅ (su obra) | ✅ (los suyos) | ✅ |
| `asset:write` | ✅ | ✅ | | | |
| `location:read` / `location:manage` | ✅ | ✅ (autorizadas) | ✅ read | | ✅ read |
| `employee:read` / `employee:write` | ✅ | ✅ read | ✅ read (su obra) | | ✅ read |
| `employee:document:read` (DNI) | ✅ | | | | |
| `custody:deliver`, `custody:receive` | ✅ | ✅ | | | |
| `custody:transfer:authorize` | ✅ | ✅ | ✅ | | |
| `custody:confirm` | | | | ✅ (propias) | |
| `movement:read` | ✅ | ✅ | ✅ (su obra) | ✅ (propios) | ✅ |
| `project:*`, `workorder:write` | ✅ | | ✅ (su obra) | | |
| `workorder:request` | ✅ | | ✅ | | |
| `inspection:write`, `maintenance:write` | ✅ | ✅ | | | |
| `incident:report` | ✅ | ✅ | ✅ | ✅ | |
| `audit:read` | ✅ | | | | ✅ |
| `report:read`, `report:export` | ✅ | ✅ | ✅ (su obra) | | ✅ |
| `user:manage`, `role:manage`, `settings:manage` | ✅ | | | | |

**Alcance por datos (scoping):** además del permiso, el supervisor solo ve lo de sus obras (`user_project`) y el trabajador solo lo suyo (`app_user.employee_id`). Se aplica en la capa de servicio con un `AccessScope` común, no en cada controlador.

**Separación de funciones:** quien registra una operación no puede ser quien la reversa (la reversión exige `movement:reverse` y un usuario distinto, configurable).

**Documento de identidad:** cifrado en reposo a nivel de columna y expuesto solo con `employee:document:read`; las consultas de lectura lo enmascaran por defecto.

---

## 10. Concurrencia e idempotencia

### 10.1 Entrega (una transacción, todo o nada)

```
@Transactional(isolation = READ_COMMITTED)
registrarEntrega(cmd, idempotencyKey):
  1. Si existe documento con (usuario, idempotencyKey) → devolver el resultado original.   ← idempotencia
  2. ids = cmd.assetIds ordenados ASC                                                       ← evita deadlocks
  3. SELECT … FROM asset WHERE id IN (:ids) ORDER BY id FOR UPDATE                          ← bloqueo pesimista
  4. Para cada activo: lifecycle = ACTIVO, sin custodia abierta, trabajador activo…
     Si alguno falla → lanzar excepción con la lista completa de fallos (no se guarda nada).
  5. INSERT operation_document
  6. INSERT custody_assignment (…)   ← el índice único parcial rechaza lo imposible
  7. INSERT asset_movement (ENTREGA)  por activo
  8. UPDATE asset.current_location_id si la entrega define destino
  9. INSERT audit_log
  10. COMMIT   (cualquier error → ROLLBACK de todo)
```

Capas de defensa: (a) bloqueo `FOR UPDATE` serializa a los dos almaceneros; (b) validación de estado tras el bloqueo; (c) índice único parcial por si algo falló; (d) `@Version` en `asset`.

**Respuesta al segundo almacenero:** `409 Conflict` con `code = ASSET_ALREADY_ASSIGNED`, indicando el custodio vigente.

### 10.2 Idempotencia

Header `Idempotency-Key: <uuid>` obligatorio en operaciones que modifican custodia/ubicación. Restricción `UNIQUE (created_by, idempotency_key)` en `operation_document`. Un reintento móvil devuelve **el mismo resultado** (200 con el documento original), no un duplicado ni un error.

### 10.3 Prueba de concurrencia

Test de integración con Testcontainers: 2–10 hilos intentan entregar el mismo activo a trabajadores distintos con claves distintas → exactamente **1** éxito, el resto `409`, y 1 sola fila abierta en `custody_assignment`.

---

## 11. Flujos operativos

### 11.1 Entrega

```
Almacenero                          Sistema                              Trabajador
 │ elige trabajador, modalidad,        │                                      │
 │ (trabajo), fecha prevista           │                                      │
 │ escanea/busca N activos ──────────► │ valida todo (FOR UPDATE)             │
 │                                     │ crea ENT-…, custodias PENDIENTES     │
 │ ◄──────── comprobante PDF ──────────│                                      │
 │                                     │ ── solicitud de confirmación ──────► │
 │                                     │ ◄──────── acepta / rechaza ───────── │
 │                                     │ custodia → ACTIVA (accepted_at)      │
```

Mientras esté `PENDIENTE_CONFIRMACION` el activo **ya está reservado** (no puede entregarse a otro) pero el documento figura "pendiente de confirmación". Si el trabajador no confirma en X horas, el almacenero decide: reiterar, confirmar a nombre del trabajador (con evidencia) o anular (movimiento compensatorio).

### 11.2 Devolución

1. Escanear QR → sistema muestra custodio vigente y trabajo asociado.
2. Indicar quién devuelve (por defecto el custodio) y quién recibe (usuario actual).
3. Verificar estado físico (`condition_after`); si empeoró a `DANADO`/`INCOMPLETO` → fotos obligatorias y apertura automática de `incident`.
4. Elegir **ubicación de destino** (obligatoria, del árbol).
5. Confirmar: custodia `CERRADA` (`DEVUELTA`), movimiento `DEVOLUCION`, comprobante.
6. Si quedó dañado → no pasa a disponible: queda `FUERA_DE_SERVICIO` hasta evaluación.

### 11.3 Transferencia entre trabajadores

Origen propone → autoriza usuario con `custody:transfer:authorize` → destino confirma. Hasta que el destino confirma, la custodia del origen sigue vigente (no hay "tierra de nadie"). Al confirmar: una transacción cierra la custodia anterior (`TRANSFERIDA`), abre la nueva `ACTIVA`, registra un movimiento con `from_custodian` y `to_custodian`.

### 11.4 Traslado entre ubicaciones

- **Dentro del mismo almacén/obra:** un paso (movimiento `TRASLADO_SALIDA` + `TRASLADO_RECEPCION` inmediatos).
- **Entre sedes/obras:** dos pasos: `ENVIADO` (`in_transit_to_id` fijado, ubicación actual `NULL`) → `RECIBIDO` por quien recibe en destino. Un activo "en tránsito" más de N días aparece en el reporte *sin ubicación conocida*.
- La custodia no se toca en ningún caso.

### 11.5 Corrección de errores

`POST /movements/{id}/reverse` con motivo obligatorio: crea un movimiento `REVERSION` que apunta al original (`reverses_movement_id`), restaura custodia/ubicación a su estado previo **si siguen siendo coherentes** (si el activo ya tuvo movimientos posteriores, se rechaza y se pide revertir en orden inverso). El original queda visible con la marca "revertido por #N".

---

## 12. Auditoría y trazabilidad

| Capa | Qué captura | Cómo |
|---|---|---|
| **Ledger de negocio** (`asset_movement`) | Todo evento de la vida del activo | Insertado por el servicio de custodia, en la misma transacción |
| **Audit log de datos** (`audit_log`) | Quién cambió qué campo (antes/después, JSONB), de qué entidad, cuándo, desde qué `requestId` | Interceptor de servicio que compara entidad antes/después (descartamos Hibernate Envers: duplica tablas y complica el modelo para este volumen) |
| **Inmutabilidad en BD** | Impide editar/borrar historial | Triggers que lanzan excepción en `UPDATE/DELETE` sobre `asset_movement`, `operation_document` (campos cerrados) y `audit_log`; el usuario de BD de la aplicación **no** tiene esos privilegios |
| **Línea de tiempo** | `GET /assets/{id}/timeline` | Une `asset_movement` + `audit_log` + `inspection` + `incident` ordenados por hora de servidor |

Los 12 interrogantes del §2 del prompt se responden con una sola consulta sobre el ledger: *quién tenía, quién entregó, quién recibió, cuándo, dónde, para qué trabajo, en qué estado, quién confirmó la devolución, qué pasó si se perdió, cuántos traslados, ubicación y custodio actuales*. Cada uno corresponde a una columna de `asset_movement`/`custody_assignment`.

**Eliminación:** no existe `DELETE` de historial en ninguna API. Los catálogos (categorías, tipos de ubicación) se *desactivan*. Un activo mal creado se corrige con `BAJA` motivo "alta errónea", no se borra.

---

## 13. Diseño de API (contratos principales)

Base `/api/v1`. JSON. Errores en RFC 7807 con un campo `code` estable (`ASSET_NOT_AVAILABLE`, `ASSET_ALREADY_ASSIGNED`, `EMPLOYEE_INACTIVE`, `VALIDATION_ERROR`…). Listados paginados `?page&size&sort` con filtros por query. Escrituras críticas con `Idempotency-Key`.

| Recurso | Endpoints |
|---|---|
| Auth | `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me` |
| Usuarios/roles | `GET/POST/PUT /users`, `GET/PUT /roles/{id}/permissions` |
| Personal | `GET/POST/PUT /employees`, `GET /employees/{id}/custodies`, `…/history` |
| Ubicaciones | `GET /locations/tree`, `GET/POST/PUT /locations`, `POST /locations/{id}/move`, `POST /locations/{id}/deactivate`, `GET /locations/{id}/assets` |
| Categorías | `GET/POST/PUT /asset-categories` |
| Activos | `GET /assets?q&category&location&status&custodian`, `POST /assets`, `GET/PUT /assets/{id}`, `GET /assets/by-public-id/{uuid}`, `GET /assets/{id}/timeline`, `GET /assets/{id}/qr.png`, `POST /assets/{id}/attachments` |
| Etiquetas | `POST /labels/pdf` `{assetIds[], templateId}` |
| Obras / trabajos | `…/projects`, `…/work-orders`, `POST /work-orders/{id}/requests`, `POST /work-order-requests/{id}/approve|reject` |
| **Operaciones** | `POST /operations/deliveries`, `POST /operations/returns`, `POST /operations/custody-transfers`, `POST /operations/location-transfers`, `POST /operations/{id}/confirm`, `POST /operations/{id}/cancel`, `POST /movements/{id}/reverse`, `GET /operations/{id}/receipt.pdf` |
| Custodias | `GET /custodies?status&employee&overdue=true`, `POST /custodies/{id}/confirm|reject` |
| Calidad | `POST /assets/{id}/inspections`, `POST /assets/{id}/incidents`, `POST /incidents/{id}/resolve`, `…/maintenance` |
| Dashboard/reportes | `GET /dashboard`, `GET /reports/{name}?…&format=json|xlsx|pdf` |
| Sincronización | `POST /sync/batch` (ver §15) |
| Auditoría | `GET /audit-logs?entity&user&from&to` |

**Ejemplo — entrega múltiple**

```http
POST /api/v1/operations/deliveries
Idempotency-Key: 0d4e…
{
  "employeeId": 42,
  "kind": "TEMPORAL",
  "workOrderId": 7,
  "expectedReturnAt": "2026-12-12T18:00:00-05:00",
  "assetIds": [125, 131, 140],
  "destinationLocationId": 88,
  "notes": "Instalación eléctrica piso 2"
}
→ 201 { "documentId": 311, "number": "ENT-2026-000031", "status": "PENDIENTE_CONFIRMACION", "custodies": [...] }
→ 409 { "code": "ASSET_NOT_AVAILABLE", "failures": [{ "assetId": 131, "code": "IN_MAINTENANCE" }] }   // no se guardó nada
```

---

## 14. Estrategia de QR y etiquetas

- **Contenido del QR:** únicamente una URL `https://<dominio>/a/<public_id>` donde `public_id` es un **UUID v4** del activo. No contiene nombre, custodio ni código correlativo → no filtra datos y no es enumerable.
- **Permanente:** identifica al activo, no a una asignación. Si la etiqueta se imprime de nuevo, es el mismo código.
- **Qué muestra el escaneo:** la ruta `/a/<uuid>` exige sesión. Sin sesión → pantalla de login; tras autenticarse → ficha según permisos. Un tercero que encuentre la herramienta solo vería "Propiedad de Carped — contacte a …" (texto configurable), sin datos internos.
- **Generación:** ZXing con nivel de corrección de errores **M** (tolera suciedad/desgaste de obra) y margen ("quiet zone") de 4 módulos.
- **Unicidad:** `public_id UNIQUE` y `code UNIQUE`; el escaneo valida que exista y que no esté dado de baja (si lo está, muestra la ficha en modo solo lectura).
- **Etiquetas:** tabla `label_template(name, width_mm, height_mm, columns, rows, margins, show_code, show_name, show_barcode)` para planchas adhesivas (p. ej. 50×25, 70×35, A4 3×8). `POST /labels/pdf` genera uno o muchos con OpenPDF. Código de barras Code 128 opcional con ZXing.
- **Etiquetas físicas en obra:** recomendado material resistente (poliéster/aluminio anodizado) para herramientas; es una decisión de compra, no de software.

---

## 15. Estrategia offline (PWA)

> **Advertencia:** esta es la parte más cara y riesgosa del proyecto. Recomiendo **no construirla hasta que existan las fases 1–5 en uso real** y se confirme la necesidad (D-3). Se diseña ahora solo para no tomar decisiones de modelo que la impidan (UUID de operación, hora de servidor vs. cliente, idempotencia), todas ya incluidas.

**Alcance offline propuesto (mínimo útil):**
- *Lectura:* caché local (IndexedDB) de los activos, trabajadores y ubicaciones del alcance del usuario, sincronizada al tener conexión.
- *Escritura:* devolución, entrega y confirmación de recepción **encoladas**.
- Fuera de alcance offline: altas masivas, administración de usuarios, reportes, mover ubicaciones.

**Mecánica:**

1. Service Worker (Workbox) + IndexedDB. Cada operación local lleva `client_operation_id` (UUID v4), `client_occurred_at` y el `Idempotency-Key`.
2. Estado visible de cada operación: `PENDIENTE DE SINCRONIZAR` (gris) → `CONFIRMADA` (verde) o `RECHAZADA` (rojo, con motivo). **Nunca se muestra como definitiva sin respuesta del servidor** (regla del prompt).
3. `POST /sync/batch` recibe la cola ordenada; el servidor procesa **cada operación como su propia transacción** y devuelve un resultado por operación. Una operación rechazada no bloquea las demás independientes.
4. El servidor guarda `client_occurred_at` y `server_received_at`; el ledger usa la hora del servidor como oficial y conserva la del cliente como evidencia.
5. **Conflictos:** si la herramienta ya fue asignada por otro usuario, la operación se **rechaza completa** (`ASSET_ALREADY_ASSIGNED`) y pasa a una bandeja de *"Conflictos por resolver"* con todos los datos de ambas partes. El sistema **no sobrescribe ni fusiona** automáticamente: un humano decide (p. ej. el activo físicamente sí se entregó dos veces y hay que reconciliar).
6. Reintentos seguros gracias a la idempotencia (§10.2).
7. La sesión offline usa el *refresh token* de larga vida (7–30 días) almacenado de forma segura; el dispositivo puede revocarse desde el panel de usuarios.

**Riesgo irreducible:** dos almacenes sin conexión pueden entregar físicamente el mismo activo antes de sincronizar. El software no puede evitarlo; solo detectarlo y dejarlo documentado. Mitigación operativa: asignar activos/ubicaciones a un almacenero por obra.

---

## 16. Plan de implementación por fases

Estimación orientativa para **un desarrollador**, jornada completa, incluyendo pruebas y documentación de cada fase. Son rangos para planificar, no compromisos.

| Fase | Contenido | Entregable verificable | Estimación |
|---|---|---|---|
| **0. Fundamentos** | Aprobación de decisiones; reorganizar repo (`landing/ backend/ frontend/ docs/`); reescribir V1 de BD; Testcontainers; CI básico; commit del código actual | Pruebas de integración corriendo sobre Postgres real | 1 semana |
| **1. Base operativa** | Auth + refresh + RBAC por permisos; personal; árbol de ubicaciones; categorías; activos; QR y etiquetas PDF; auditoría de datos maestros; adjuntos | Escenarios 1 y 9 | 4–5 sem |
| **2. Núcleo de custodia** | Documentos, entrega múltiple, devolución, transferencia, traslado, ledger inmutable, reversiones, línea de tiempo, comprobantes PDF, concurrencia e idempotencia | Escenarios 2, 3, 4, 5, 8 + pruebas de las 20 reglas | 5–6 sem |
| **3. Obras y trabajos** | Obras, trabajos, personal asignado, solicitudes → aprobación → entrega | Entrega ligada a trabajo; requerido ≠ asignado | 3 sem |
| **4. Calidad, dashboard y reportes** | Inspecciones, incidentes, mantenimiento, bloqueos; pérdida; dashboard; 18 reportes + Excel/PDF | Escenarios 6 y 7 | 4–5 sem |
| **5. Móvil/QR** | PWA instalable, escáner con cámara, confirmación del trabajador, reportar daños | Flujo completo desde un celular real con HTTPS | 3–4 sem |
| **6. Offline** *(condicional)* | Cola, sincronización, bandeja de conflictos | Escenario 10 | 4–6 sem |
| **7. Endurecimiento y despliegue** | Backups, monitoreo, manual de usuario, capacitación, prueba de carga ligera | Puesta en producción *(con su autorización)* | 2 sem |

**Total:** ≈ 22–28 semanas hasta la fase 5 incluida; +4–6 con offline. Es un proyecto de varios meses; **recomiendo liberar a producción tras la fase 2 o 3** (ya resuelve el problema central) y seguir iterando con uso real.

**Gate entre fases:** no se pasa a la siguiente sin (a) pruebas verdes, (b) reglas de la fase verificadas, (c) permisos verificados con pruebas de acceso denegado, (d) documentación actualizada, (e) revisión suya.

### Pruebas (cobertura mínima comprometida)

- **Unitarias** de dominio: máquina de estados, cálculo de estado operativo.
- **Integración con PostgreSQL real**: una prueba por cada una de las 20 reglas, los 10 escenarios de aceptación, e inmutabilidad (un `UPDATE` directo a `asset_movement` debe fallar).
- **Concurrencia:** N hilos sobre el mismo activo.
- **Seguridad:** matriz rol × endpoint (cada permiso con un caso permitido y uno denegado).
- **Reconciliación:** vista de estado vs. caché tras secuencias aleatorias de operaciones (*property-based light*).

---

## 17. Riesgos técnicos y operativos

| # | Riesgo | Prob. | Impacto | Mitigación |
|---|---|---|---|---|
| R1 | **Adopción**: los almaceneros no registran por ser lento → el sistema miente | Alta | Crítico | Flujo de pocos clics, escáner, entrega múltiple, recordar últimos valores, capacitación; el éxito se mide con inventarios físicos periódicos |
| R2 | **Alcance**: el prompt abarca ~6 meses; el cliente pidió "pocos clics, no tanta complejidad" | Alta | Alto | Fases con entrega temprana (tras fase 2); funcionalidades condicionales (consumibles, offline) |
| R3 | Trabajadores sin smartphone/datos → la confirmación de recepción por el trabajador no es viable | Media | Alto | Método alterno `STOREKEEPER_ON_BEHALF` con firma/foto del comprobante (D-2) |
| R4 | Conectividad en obra | Media | Medio | Decidir con datos reales si hace falta offline (D-3) |
| R5 | Etiquetas QR dañadas en obra | Alta | Medio | Material resistente; búsqueda por código como respaldo; reimpresión rápida (mismo QR) |
| R6 | Deriva entre caché y verdad (ubicación/custodia) | Baja | Alto | Única vía de escritura; vista de reconciliación; chequeo nocturno |
| R7 | Interbloqueos en entregas múltiples | Baja | Medio | Bloqueo siempre en orden ascendente de `id` |
| R8 | Datos personales (DNI) | Media | Alto | Cifrado de columna, permiso específico, logs de acceso; revisar Ley 29733 (Perú) con el cliente |
| R9 | Pérdida de datos / sin respaldo | Media | Crítico | Backups automáticos diarios del proveedor + prueba de restauración trimestral |
| R10 | Costos en la nube que crecen | Baja | Medio | Proveedor de precio fijo (Railway/Render/Fly) en vez de AWS por uso; alertas de gasto |
| R11 | Dependencia de una sola persona (mantenimiento) | Media | Medio | Documentación y pruebas; stack mainstream |
| R12 | Desfase de la hora entre dispositivos | Media | Bajo | Hora oficial = servidor; la del cliente solo como evidencia |
| R13 | iOS limita la PWA (cámara, almacenamiento) | Media | Medio | Probar en iPhone real en la fase 5; `@zxing/browser` como alternativa |
| R14 | Migrar y reescribir el prototipo pierde datos de prueba | Baja | Bajo | No hay datos de producción (D-9) |

---

## 18. Decisiones que requieren su aprobación

| ID | Decisión | Mi recomendación | Si se elige otra cosa |
|---|---|---|---|
| **D-1** | **Alcance**: ¿el sistema es solo para administración (decisión inicial) o también lo usan trabajadores (confirmar, reportar daños)? | Fases 1–3 solo administración; trabajadores en la fase 5 | Si hay trabajadores desde el inicio, la fase 1 crece (login de trabajadores, confirmaciones) |
| **D-2** | **Confirmación de recepción**: ¿el trabajador confirma con su propio usuario en celular, o el almacenero registra "recibido conforme" con firma/foto? | Ambas: el método queda registrado en `accepted_method`; arrancar con el del almacenero | Solo trabajador: obliga a que todos tengan celular y cuenta |
| **D-3** | **Offline**: ¿es requisito real o deseable? (Antes respondió que los técnicos no usarían el sistema ni necesitaban offline) | Diferir a la fase 6 y decidir con datos de uso | Si es requisito desde el día 1, el costo y el riesgo suben notablemente |
| **D-4** | **Frontend**: Vue 3 + TypeScript + Router + Pinia (continuidad) en lugar de React/Next | Vue + TypeScript | React: reescribir lo existente (poco) a cambio de preferencia del prompt |
| **D-5** | **¿Todo préstamo temporal exige un trabajo?** | Sí para `TEMPORAL`, opcional para `PERMANENTE`, con una excepción "sin trabajo" que exige motivo | Obligatorio siempre: frena entregas urgentes |
| **D-6** | **Consumibles**: ¿se incluyen? | No ahora; módulo posterior con stock por cantidad | Incluirlos suma ~3–4 semanas y otro modelo |
| **D-7** | **Almacenamiento de archivos**: bucket S3-compatible (Cloudflare R2 / Backblaze B2) | R2 por la capa gratuita y sin cargo de salida | Disco del servidor: más simple, pero se pierde si el contenedor se recrea |
| **D-8** | **Hosting**: Railway/Render/Fly con Postgres administrado (5–12 USD/mes) vs. AWS | Proveedor de precio fijo | AWS: más control, pero factura variable y más operación (usted mencionó el temor a facturas altas) |
| **D-9** | **Reescribir V1 del esquema** sin migración de datos (el prototipo no tiene datos reales) | Sí | Si ya cargaron datos reales, hay que escribir V2 migrando |
| **D-10** | **Reorganizar el repo** en `landing/`, `backend/`, `frontend/`, `docs/` y mover la landing | Sí. *Aviso:* hoy la landing está en el hosting de microbusiness subida manualmente; moverla de carpeta no la afecta | Dejarla en la raíz: seguirá mezclada |
| **D-11** | **Idioma del código**: identificadores en inglés (tablas del prompt ya lo están), UI en español | Inglés en código/BD/API | Mantener español como en el prototipo: coherente con él, menos estándar |
| **D-12** | **Retención y privacidad**: ¿cuánto tiempo conservar historial y datos de trabajadores que salieron? | Historial indefinido (es el objetivo); datos personales anonimizables al salir previa política del cliente | Requiere asesoría legal local |
| **D-13** | **Idempotencia y refresh tokens**: añadir tokens de refresco y JWT corto | Sí | Mantener JWT de 12 h es más simple pero menos seguro y no apto para móvil/offline |
| **D-14** | **Primer despliegue**: ¿en qué fase se publica a producción? | Tras la fase 2 o 3, con datos reales de pocas obras | Esperar a todo: retroalimentación tardía |

---

## 19. Próximo paso

Si aprueba (total o parcialmente) las decisiones D-1 a D-14, la **Fase 0** consiste en:

1. Versionar el prototipo actual (commit) para conservarlo en el historial.
2. Reorganizar carpetas (D-10).
3. Añadir Testcontainers y migrar las pruebas de H2 a PostgreSQL real.
4. Reescribir la migración V1 con el nuevo modelo (D-9).
5. Redactar `docs/` adicional (reglas, API, modelo de datos) a partir de este documento.

No se ejecutará ninguna de estas acciones sin su autorización expresa, y nada se publicará ni desplegará sin ella.

---

## 20. Decisiones tomadas (2026-12-09)

| ID | Decisión |
|---|---|
| D-1 | Sistema **exclusivo para el área administrativa**. Los trabajadores son registros, no usuarios. |
| D-2 | La recepción la confirma el almacenero **en nombre del trabajador** (`accepted_method = STOREKEEPER_ON_BEHALF`); firma en papel o foto del comprobante opcional. |
| D-3 | **Sin offline.** Fase 6 descartada. |
| D-9 | No existe data real: se puede reescribir el esquema V1 sin migrar. |
| Consecuencias | Roles iniciales: Admin, Almacenero y Auditor. Supervisor y Trabajador quedan para una etapa futura. La Fase 5 se reduce a escaneo QR con la cámara del celular del almacenero. |
| Pendientes | D-4, D-5, D-6, D-7, D-8, D-10, D-11, D-12, D-13, D-14. |

## 21. Avance

**Fase 0 — completada (2026-12-09).** Landing en `landing/`; paquete `com.carped.inventory` (identificadores en inglés);
esquema V1 (identidad, personal, ubicaciones, activos, custodia, ledger, documentos, adjuntos, auditoría) y V2 (roles y permisos semilla);
Testcontainers con PostgreSQL real; 20 pruebas que verifican las garantías de la BD (una custodia abierta por activo, concurrencia con 8 hilos,
historial inmutable, baja, coherencia de custodia, idempotencia, roles) y la autenticación.
Quedan para la Fase 1: refresh tokens, TypeScript en el frontend, y los módulos de personal, ubicaciones, categorías, activos y QR.

**Fase 1 — completada (2026-12-09).**
Backend: refresh tokens rotativos con detección de reutilización; usuarios y roles; personal (código automático, DNI enmascarado salvo permiso `employee:document:read`);
ubicaciones en árbol (mover subárboles, sin ciclos, sin desactivar con contenido); categorías; activos (código `HER-nnnnnn`, UUID público, estado operativo calculado, evento `REGISTRO` en el ledger);
auditoría de datos maestros con diff; QR (ZXing, corrección M) y etiquetas PDF vectoriales en 4 plantillas; adjuntos validados por contenido real y no por el tipo declarado.
Frontend: Vue 3 + TypeScript + Router; login con renovación automática de sesión; herramientas (filtros, selección múltiple, impresión de etiquetas, ficha con QR, fotos y línea de tiempo);
ubicaciones (árbol editable); personal; categorías; usuarios. `/a/<uuid>` (destino del QR) conserva el destino a través del login.
Verificación: 49 pruebas de integración sobre PostgreSQL real + recorrido completo por HTTP (incluido CORS con el origen del navegador).
Hallazgo corregido durante las pruebas: la revocación de sesiones descartaba cambios pendientes del usuario (desactivarlo no surtía efecto).
Pendiente de Fase 1: escáner con la cámara (se hace en la Fase 5); almacenamiento S3/R2 (hoy disco local detrás de la interfaz `FileStorage`); imágenes en la lista.

### Fase 2 — Núcleo de custodia (completada)
- Operaciones atómicas (todo o nada) con un comprobante por operación: entrega, devolución, transferencia de custodia, traslado de ubicación (directo o en tránsito) y reversión.
- Concurrencia: bloqueo pesimista ordenado por id + índice único parcial `uq_custody_one_open`; 8 hilos sobre la misma herramienta → exactamente 1 éxito y 7 conflictos 409.
- Idempotencia: cabecera obligatoria `Idempotency-Key`; un reintento devuelve el comprobante original (`replayed: true`).
- Reversiones: se registran como movimientos `REVERSION` (el historial nunca se edita) y solo si no hubo movimientos posteriores sobre la herramienta.
- Comprobante PDF (`GET /operations/{id}/receipt`), listado de comprobantes y de custodias (con filtro de vencidas).
- Una devolución en estado DANADO deja la herramienta FUERA_DE_SERVICIO y (desde la Fase 4) abre un incidente para su evaluación.
- Pruebas: 63 de integración pasando (14 nuevas de custodia). Frontend: Nueva operación, Comprobantes (detalle, PDF, confirmar, recibir, revertir) y En custodia.

### Fase 3 — Obras y trabajos (completada)
- Obras y trabajos con ciclo de vida validado (PLANNED → IN_PROGRESS → SUSPENDED/FINISHED/CANCELLED); una obra no se cierra con trabajos abiertos, un trabajo no inicia si su obra no está en curso, y no se cierra con herramientas sin devolver (al cerrarlo se cancelan sus solicitudes pendientes).
- Equipo por trabajo. Si el trabajo tiene equipo, solo sus miembros reciben entregas contra él; un trabajo suspendido o cerrado no admite entregas.
- Solicitudes de herramientas (una concreta o N de una categoría): SOLICITADO → APROBADO → ENTREGADO → DEVUELTO (o RECHAZADO/CANCELADO). **Lo requerido y lo asignado son tablas distintas** y se concilian automáticamente al entregar, devolver o revertir. Una entrega sin solicitud previa se permite (queda en la custodia).
- Permisos nuevos: `project:read`, `workorder:read`, `workorder:request`, `workorder:approve` (el almacenero solicita/aprueba; crear obras y trabajos sigue siendo del administrador; el auditor solo lee).
- Códigos legibles `OBR-0001` y `TRB-00001` generados por la BD. Migración V4.
- Pruebas: 73 de integración pasando (10 nuevas). Frontend: Obras, Trabajos (detalle con equipo y solicitudes) y selector de trabajo en la entrega.

### Fase 4 — Calidad, dashboard y reportes (completada)
- **Incidentes** de daño o pérdida. El daño bloquea la herramienta (FUERA_DE_SERVICIO) y conserva al custodio; la pérdida cierra la custodia como PERDIDA (con comprobante de ajuste), conserva al último custodio y deja la ubicación en blanco. Un solo incidente abierto por herramienta.
- **Evaluación obligatoria** (regla 15): el incidente solo se cierra con una inspección y una decisión: daño → apta / mantenimiento / baja; pérdida → hallazgo (con ubicación) / baja. Mantenimiento y baja exigen que la herramienta ya esté de vuelta en el almacén. Una devolución en estado DANADO abre su incidente automáticamente (y revertir esa devolución lo anula).
- **Mantenimiento** preventivo o correctivo: una orden abierta por herramienta, la herramienta pasa a EN_MANTENIMIENTO (no se entrega), al finalizar vuelve operativa o queda fuera de servicio; cancelar restaura el estado previo. Costos registrados.
- **Inspecciones** sueltas (una "no apta" bloquea la herramienta) y **baja** de herramientas, solo con el permiso `asset:retire` (administrador). Todo queda en el libro mayor y en la línea de tiempo.
- **Dashboard**: estados, alertas (vencidas, entregas por confirmar, tránsito, incidentes, mantenimiento, solicitudes), actividad de 7 días, categorías y quién tiene más herramientas; todo calculado con consultas reales.
- **Reportes** (9): inventario, custodias, vencidas, movimientos, daños y pérdidas, mantenimiento y costos, sin movimiento, en tránsito, pedido vs entregado por trabajo. Vista en pantalla y descarga **CSV** (abre en Excel; las celdas que empiezan con `=`, `+` o `@` se neutralizan contra inyección de fórmulas).
- **Decisión pendiente:** se exporta CSV y no `.xlsx` ni PDF para no sumar una dependencia pesada; si el cliente lo exige se agrega Apache POI.
- Permisos nuevos: `quality:read`, `asset:retire`. Migración V5.
- Pruebas: 86 de integración pasando (13 nuevas). Frontend: Resumen (inicio), Calidad (incidentes y mantenimiento) y Reportes.

### Fase 5 — Escáner QR con la cámara y app instalable (completada)
- **Escáner** (`/scan`): lee el QR con la cámara trasera del celular (jsQR, funciona en Android e iOS), acumula varias herramientas en una lista y ofrece solo las acciones que corresponden a **todas** juntas (entregar / trasladar si están disponibles; devolver / transferir si están asignadas). La acción abre "Nueva operación" con las herramientas ya cargadas: escanear, escanear, "Entregar", elegir trabajador, listo. Alternativa sin cámara: escribir el código `HER-000123`.
- **Verificado:** el PNG que imprime el backend se decodifica con ZXing y con jsQR (la misma librería que usa la app) y apunta a `/a/<uuid>`.
- **PWA**: manifiesto, íconos, atajo "Escanear" y service worker que solo acelera la carga de la aplicación. No guarda datos ni llamadas a la API (D-3, sin offline): sin señal se muestra un aviso y no se puede operar.
- **La cámara exige HTTPS** (o `localhost`). Para probar con un celular en desarrollo hace falta un túnel HTTPS o desplegar; es requisito del navegador, no de la aplicación.
- **Riesgo operativo:** el QR contiene la URL pública completa. El escáner de la app extrae solo el identificador, así que sigue leyendo etiquetas viejas aunque cambie el dominio, pero un celular que las lea con la cámara nativa abriría el dominio impreso. Conviene fijar el dominio definitivo (`PUBLIC_URL`) **antes de imprimir las etiquetas reales**.
- Pendiente: no se probó en un celular físico (requiere HTTPS); probar en iPhone y Android reales al desplegar.

### Fase 7 — Endurecimiento y despliegue (preparado, sin desplegar)
- **Acceso:** contraseña mínima de 10 caracteres; la inicial del administrador y las que asigna un administrador son **temporales** (la API solo permite cambiarla hasta hacerlo); cambio de contraseña que cierra las demás sesiones; límite de intentos de ingreso (429 con `Retry-After`); limpieza diaria de sesiones vencidas.
- **Trazabilidad:** `X-Request-Id` en cada respuesta, en los logs y en `audit_log.request_id`.
- **Cabeceras y errores:** CSP, HSTS, `nosniff`, sin rastros internos en errores; perfil `prod` sin valores por defecto (si falta un secreto, no arranca).
- **Contenedores:** `backend/Dockerfile` y `frontend/Dockerfile` (usuarios sin privilegios, healthcheck), nginx con CSP y caché correcta, `docker-compose.prod.yml` (base sin puerto publicado, HTTPS opcional con Caddy).
- **Copias:** `ops/backup.sh` y `ops/restore.sh`, **probados con un desastre simulado** (base destruida y archivos borrados → restaurados, la foto se descargó de nuevo).
- **CI:** GitHub Actions corre las pruebas del backend y compila + audita el frontend.
- **Verificado de punta a punta en local:** imágenes construidas, arranque en perfil `prod`, cambio de contraseña obligatorio, bloqueo tras 5 fallos, cabeceras, base inaccesible desde fuera.
- Pruebas: 92 de integración pasando (5 nuevas). `npm audit`: 0 vulnerabilidades.
- **No se desplegó nada.** Pendiente de decisión del cliente: hosting, dominio (define el QR), HTTPS, doble factor, Excel/PDF real. Ver `docs/OPERACIONES.md`.

### Decisión posterior: obras y trabajos ocultos
El cliente no gestionará obras ni trabajos por ahora. El backend y sus pruebas se conservan; en la interfaz quedan **ocultos** (menú, rutas, selector de trabajo en la entrega, tarjetas del resumen y el reporte "pedido vs entregado"). Se activan compilando el frontend con `VITE_ENABLE_WORK=true`. Sin trabajos, un préstamo temporal exige indicar el motivo.

### Tipos de ubicación configurables desde la interfaz
En *Ubicaciones* (permiso `settings:manage`) cada empresa crea, renombra, desactiva y reactiva sus propios tipos (altillo, patio, casillero…). El código interno se genera del nombre (`Estante metálico` → `ESTANTE_METALICO`) y no cambia al renombrar. Un tipo en uso por ubicaciones activas no se puede desactivar. Endpoints: `GET /location-types/all`, `POST /location-types`, `PUT /location-types/{id}`, `POST /location-types/{id}/deactivate|activate`.

### Datos personales del usuario del sistema
Además del correo, cada usuario guarda nombres, apellido paterno, apellido materno, sexo (M/F), DNI (8 dígitos, único), celular (9 dígitos) y dirección (migración `V7`). La pantalla pide como obligatorios nombres, apellido paterno, sexo y DNI; la API los valida si vienen, para no romper al administrador semilla, que no los tiene. El DNI y el celular no se copian al registro de auditoría. El nombre completo aparece en la barra superior y en la lista de usuarios.

---

## 22. Estado actual del sistema (lo que hay, lo que está oculto y por qué)

Resumen para quien llega nuevo. Las secciones 1 a 20 son la propuesta original; la 21 es el avance por fases; esta sección dice **cómo está el sistema hoy**. Última actualización: 2026-12-09.

### 22.1 Qué funciona hoy

Uso exclusivo del área administrativa (D-1). Los trabajadores son registros, no usuarios. Requiere internet (D-3).

| Pantalla (menú) | Qué permite | Permiso |
|---|---|---|
| Resumen | Estados, alertas (devoluciones vencidas, entregas por confirmar, traslados, incidentes, mantenimiento), actividad de 7 días, categorías, quién tiene más herramientas | `report:read` |
| Escanear | Lee el QR de la etiqueta con la cámara, junta varias herramientas y ofrece solo las acciones válidas para todas juntas | `asset:read` |
| Herramientas | Lista en tarjetas con foto, pestañas por estado con contador, filtros (categoría, ubicación, texto), alta, edición, ficha con QR, fotos, línea de tiempo e impresión de etiquetas PDF | `asset:read` / `asset:write` |
| Nueva operación | Entrega, devolución, transferencia de custodia y traslado de ubicación (directo o en tránsito); un comprobante por operación | `custody:deliver` |
| En custodia | Quién tiene qué, con filtro de devoluciones vencidas | `movement:read` |
| Comprobantes | Detalle, PDF, confirmar recepción, recibir traslado y revertir | `movement:read` |
| Calidad | Incidentes (daño o pérdida) con evaluación obligatoria, mantenimiento, inspecciones y baja | `quality:read` |
| Reportes | 9 reportes en pantalla y CSV | `report:read` |
| Ubicaciones | Pestañas **Estructura** (árbol editable) y **Tipos de ubicación** (cada empresa crea los suyos) | `location:read` / `location:manage` / `settings:manage` |
| Personal | Trabajadores (los que reciben herramientas) | `employee:read` / `employee:write` |
| Categorías | Árbol con alta en línea ("+ Subcategoría" sin ventana emergente) | `asset:read` / `asset:write` |
| Usuarios | Cuentas del sistema y sus roles | `user:manage` |

Roles: **Administrador**, **Almacenero** y **Auditor** (solo lectura). Supervisor y Trabajador quedan para una etapa futura (D-1).

Seguridad y operación: contraseñas temporales con cambio obligatorio, límite de intentos, sesiones rotativas, cabeceras de seguridad, auditoría con diff y `X-Request-Id`, copias de seguridad probadas, contenedores y CI. Ver `docs/OPERACIONES.md`.

### 22.2 Qué está oculto y por qué

| Oculto | Por qué | Qué sigue existiendo |
|---|---|---|
| **Obras** y **Trabajos** (menú, rutas, selector de trabajo en la entrega, tarjetas del resumen y el reporte "pedido vs entregado") | El cliente indicó que **por ahora no gestionará obras ni trabajos**; mostrarlos solo agregaba ruido y obligaba a llenar datos que no usa | **Todo el backend** (API, reglas, migración V4) y sus pruebas siguen activos y probados. Solo la interfaz está oculta |

Cómo se activan: compilar el frontend con `VITE_ENABLE_WORK=true` (`frontend/.env.example`). El interruptor es `src/features.ts`.

Consecuencias de tenerlos ocultos:
- Sin trabajos, un **préstamo temporal exige indicar el motivo** (D-5: antes lo cubría el trabajo).
- **Ocultar no es proteger:** los endpoints siguen respondiendo a quien tenga un token con permisos `project:*` o `workorder:*`. Si el cliente nunca los usará y se quiere cerrar la superficie, hay que quitarlos del backend o retirar esos permisos de los roles.
- **Limitación conocida:** `frontend/Dockerfile` no recibe `VITE_ENABLE_WORK` como argumento de construcción. Para activar los módulos en producción hay que agregar `ARG VITE_ENABLE_WORK` y pasarlo en `docker-compose.prod.yml`.

### 22.3 Qué no existe y por qué

| Tema | Estado | Por qué |
|---|---|---|
| **Modo offline** | Descartado (D-3, fase 6 eliminada) | El sistema lo usa solo el personal administrativo con conexión. Sin señal, la app avisa y no deja operar; el service worker no guarda datos ni llamadas a la API |
| **Trabajadores como usuarios** (confirmar con su celular, reportar daños) | No existe (D-1, D-2) | Decisión del cliente: la recepción la confirma el almacenero en nombre del trabajador (`STOREKEEPER_ON_BEHALF`) |
| **Consumibles** (stock por cantidad) | Fuera de alcance (D-6) | Requieren otra mecánica (saldo por ubicación, entradas y salidas por cantidad); este sistema sigue **unidades individuales** con historial |
| **EPP** | Pendiente de decisión, ver 22.7 | Son un caso intermedio y requieren decisión de alcance con el cliente |
| **Excel y PDF reales** en reportes | Solo CSV (que Excel abre) | Evita sumar una dependencia pesada; se agrega Apache POI si el cliente lo exige |
| **Doble factor de autenticación** | No existe | Pendiente de decisión del cliente |
| **Alta escaneando el código del fabricante** | No existe | Idea evaluada: el código de barras identifica el modelo y no la unidad, y las bases públicas de productos cubren mal las herramientas. Se necesitaría un campo "código del fabricante" y un botón "escanear para registrar" |
| **Despliegue** | **No se desplegó nada** | Faltan decisiones: hosting, dominio final (queda impreso en el QR), HTTPS |

### 22.4 Decisiones de arquitectura que se respetan

1. **Custodia independiente de ubicación.** Quién es responsable de una herramienta (`custody_assignment`) y dónde está (`asset.current_location_id`) son dimensiones separadas: Juan puede ser responsable de un taladro que está en cualquier lugar.
2. **Historial, no sobrescritura.** Ningún cambio de ubicación o de custodio ocurre sin un movimiento que lo explique en el libro mayor (`asset_movement`), protegido por triggers de la base de datos. Los errores se corrigen con reversiones, nunca editando el pasado.
3. **Ubicaciones jerárquicas configurables.** Árbol de profundidad libre; los tipos (almacén, altillo, estante, patio…) son datos que cada empresa define desde la pantalla, no una lista fija. Un tipo en uso no se puede desactivar.

### 22.5 Datos de personas

- **Usuarios del sistema** y **Personal** guardan: nombres, apellido paterno, apellido materno, sexo (M/F), tipo y número de documento, celular (9 dígitos), correo y dirección. Migraciones V7 y V8.
- **Tipo de documento** (V9): DNI (8 dígitos), carné de extranjería (9 a 12 letras o números), pasaporte (6 a 20), PTP (9 a 15) y otro (6 a 20). Un documento es único **por tipo y número**. Lo que ya existía quedó como DNI.
- En la pantalla son obligatorios nombres, apellido paterno, sexo y documento; la API valida el formato si los datos llegan, pero no los exige (el administrador inicial no tiene datos personales).
- En Personal, `full_name` se conserva y lo arma el sistema con los campos nuevos, porque lo usan comprobantes y reportes. Los registros antiguos solo tienen ese nombre: al editarlos hay que separarlo.
- El documento del trabajador se muestra enmascarado salvo permiso `employee:document:read`; la auditoría nunca guarda DNI ni celular completos.

### 22.6 Interfaz

- **Marco fijo**: menú lateral (colapsable, con tu perfil y cierre de sesión al pie), barra superior con título y acciones de cada página, pie fijo; solo el contenido hace scroll. En celular el menú es un cajón.
- **Sistema de diseño propio, sin librería de componentes**: variables de color y de capas (`z-index`) en `style.css`; acento rojo vino tomado del logo de Carped; iconos Lucide.
- **Componentes reutilizables**: `AppIcon`, `StatusBadge`, `PageHeader` (envía título y acciones a la barra superior), `EmptyState`, `AssetCard`, `CategorySelect`. El menú sale de una sola lista (`src/nav.ts`).
- **Categorías**: al asignar una herramienta solo se eligen las de **último nivel** (las que tienen subcategorías son encabezados). Es una regla de la pantalla y no del backend: ya hay herramientas guardadas en categorías principales y esa exigencia las dejaría sin poder editarse. El filtro por categoría incluye todos los niveles descendientes.
- **Logo e iconos de la app instalable** (PWA) generados con el logo de Carped.

### 22.7 EPP (cascos, guantes, botas…): pendiente de decisión

**Hoy:** los EPP de más valor y con identificación propia (arnés con serie, casco con código) se registran como herramientas: entrega, devolución y comprobante funcionan. En la base de pruebas ya existe la categoría "EPPS".

**No cubre** los EPP de uso diario:
- **Stock por cantidad** ("200 pares de guantes, entregué 40, quedan 160").
- **Tallas** (bota, casco, ropa).
- **Vida útil y reposición** (fecha de vencimiento o de próximo cambio).
- **Entrega sin devolución:** el EPP se entrega, el trabajador firma y queda en su historial.
- **Registro legal de entrega de EPP** por trabajador, con firma y fecha, que exige la normativa peruana de seguridad y salud en el trabajo (Ley 29783, SUNAFIL).

**Propuesta si se aprueba:** un módulo aparte dentro del mismo sistema con catálogo de EPP con tallas, stock por cantidad, entregas por trabajador con firma, alertas de reposición y vencimiento, y registro de entregas imprimible. Reutilizaría trabajadores, login, comprobantes y auditoría. Es trabajo considerable.

**Decisión pendiente con el cliente:** ¿necesita control de EPP por cantidad o le basta seguir los de más valor como herramientas?

### 22.7b Etiquetas para herramientas pequeñas

El QR no cabe en un alicate o un destornillador, así que al imprimir se elige el **tipo de código**: **QR** (medianas y grandes; codifica la URL pública), **Código de barras Code 128** (franja angosta con el código `HER-000123`) o **Data Matrix** (más compacto que el QR; codifica `HER-000123`). Hay dos plantillas nuevas de rollo (40×15 y 30×12 mm, migración V10). Al escanear, la cámara lee los tres formatos en Chrome/Android (`BarcodeDetector`); en iPhone la cámara solo lee QR, y para barras o Data Matrix se usa un lector de mano (escribe el código y Enter en el campo manual, que ya funciona) o se teclea el código.

### 22.7c Usuario de acceso y trazabilidad

Cada cuenta tiene un **usuario** único (sin distinguir mayúsculas) y un **correo** único; se puede ingresar con cualquiera de los dos en un solo campo. El usuario se propone como inicial del nombre + apellido paterno sin tildes (Juan Pérez → `jperez`); si ya existe se agrega un número (`jperez2`, `jperez3`) y el administrador puede cambiarlo. La identidad real es el **id** de la cuenta: cambiar nombre, usuario o correo no rompe el historial. En el campo "Registró" de la línea de tiempo, operaciones, calidad y reportes se muestra el **nombre completo** (con el usuario como respaldo). Limitación conocida: se muestra el nombre actual de la persona, no cómo se llamaba el día de la acción. La migración V11 completa el usuario de las cuentas existentes (el administrador inicial queda como `admin`).

### 22.7d Roles personalizados y permisos adicionales

Los permisos de una persona = **permisos de sus roles + extras − excepciones** que el administrador marque o desmarque. Dos formas de ampliarlos:
- **Roles y permisos** (menú Administración, permiso `role:manage`): crear un rol propio marcando permisos agrupados por módulo, o **duplicar** uno existente y ajustarlo. Los tres de fábrica (Administrador, Almacenero, Auditor) son de solo lectura y no se borran; un rol asignado a usuarios no se puede eliminar.
- **Permisos por usuario**: en el formulario del usuario, al elegir roles se marcan sus permisos en la segunda columna y el administrador puede **marcar o desmarcar** cualquiera para esa persona (se guardan como extras o como excepciones “quitado”; hay un botón para restablecer a los del rol). En la lista aparece “(ajustado)”.

Los permisos viajan en el token de acceso, así que al cambiar un rol o los permisos de un usuario se cierran sus sesiones: el cambio aplica en cuanto vence el token actual y la persona vuelve a entrar. Todo queda en la auditoría. Nota: quien tiene `user:manage` puede asignar roles y permisos (incluido Administrador); por eso ese permiso debe darse solo a personas de plena confianza.

### 22.7e Despliegue en la nube (Railway + Vercel)

Guía completa en [DESPLIEGUE.md](DESPLIEGUE.md). El backend arranca en producción sin secretos manuales: el esquema lo crea Flyway, `JWT_SECRET` se genera y guarda en la base si falta, la contraseña del administrador se imprime una vez en el registro si falta, y los archivos se guardan en PostgreSQL (`STORAGE_TYPE=db`, sin disco persistente). Solo se configuran a mano las direcciones del frontend (`CORS_ORIGIN`, `PUBLIC_URL`) y, en Vercel, `VITE_API_URL`. `ops/railway-setup.sh` automatiza la creación del proyecto en Railway (no probado contra una cuenta real).

### 22.8 Pendientes de decisión

| Tema | Detalle |
|---|---|
| Hosting y dominio final | El dominio queda impreso en el QR (`PUBLIC_URL`): definirlo **antes de imprimir** etiquetas reales |
| HTTPS | Obligatorio para que la cámara funcione fuera de `localhost` |
| Doble factor | Sin definir |
| Excel y PDF en reportes | Hoy solo CSV |
| Obras y trabajos | ¿Se activan más adelante? (ver 22.2) |
| EPP | Ver 22.7 |
| Alta por código del fabricante | Ver 22.3 |
| Traslado de una herramienta mientras está en custodia | Hoy no se permite |
| Pruebas en celulares reales | Android e iPhone, al desplegar |

### 22.9 Base de datos y pruebas

| Migración | Contenido |
|---|---|
| V1 | Esquema base (identidad, personal, ubicaciones, activos, custodia, libro mayor, documentos, adjuntos, auditoría) |
| V2 | Roles y permisos semilla |
| V3 | Refresh tokens y etiquetas |
| V4 | Obras y trabajos |
| V5 | Calidad (incidentes, mantenimiento, inspecciones) |
| V6 | Política de contraseñas (cambio obligatorio) |
| V7 | Datos personales del usuario |
| V8 | Datos personales del trabajador |
| V9 | Tipo de documento |

**98 pruebas de integración** sobre PostgreSQL real (Testcontainers) pasan. El frontend compila sin errores de tipos y `npm audit` no reporta vulnerabilidades.
