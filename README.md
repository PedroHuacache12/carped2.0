# HERRACONTROL

**Sistema de gestión y trazabilidad de herramientas para el sector construcción.**

Demo: https://frontend-ten-taupe-92.vercel.app (requiere una cuenta)

## De qué trata

En muchas constructoras las herramientas se controlan con Excel, cuadernos o WhatsApp. Cuando una se pierde, nadie sabe con certeza quién la tenía ni dónde estaba.

HERRACONTROL es una plataforma web que identifica cada herramienta con un código propio y registra todo lo que le ocurre. En cualquier momento responde tres preguntas: **dónde está, quién es responsable y en qué estado se encuentra**.

## Qué permite hacer

- **Inventario:** ficha de cada herramienta con fotos, categoría, estado e historial completo.
- **Etiquetas y escaneo:** impresión de etiquetas con QR, código de barras (Code 128) o Data Matrix, y lectura del QR con la cámara del celular.
- **Custodia:** entregas, devoluciones y transferencias entre trabajadores, con comprobante en PDF.
- **Ubicaciones:** almacenes, estantes, patios o cualquier estructura que defina la empresa, y traslados entre ellas.
- **Calidad:** incidentes por daño o pérdida, inspecciones, mantenimiento y bajas.
- **Reportes y alertas:** devoluciones vencidas, entregas por confirmar y reportes exportables a CSV.
- **Usuarios y permisos:** roles de administrador, almacenero y auditor, además de roles personalizados.

## Cómo funciona

1. Se registra la herramienta y se imprime su etiqueta.
2. Al entregarla, el almacenero la escanea y la asigna a un trabajador.
3. El sistema genera el comprobante y guarda el movimiento.
4. Al devolverla, se registra su estado y queda disponible otra vez.

Los movimientos no se editan ni se borran: un error se corrige con una reversión, así que el historial siempre es confiable.

## Estado actual

El sistema lo usa el personal administrativo y necesita conexión a internet. El módulo de **obras y trabajos** está construido, pero viene oculto en la interfaz; se activa al compilar el frontend con `VITE_ENABLE_WORK=true`.

## Tecnología

| Carpeta | Contenido |
|---|---|
| `frontend/` | Aplicación web instalable: Vue 3, TypeScript, Vite |
| `backend/` | API: Java 21, Spring Boot 4, PostgreSQL |
| `landing/` | Página web de Constructora Carped S.A.C. |
| `docs/` | [Propuesta técnica](docs/PROPUESTA_TECNICA.md), [despliegue](docs/DESPLIEGUE.md) y [operaciones](docs/OPERACIONES.md) |

## Ejecutarlo en local

Requiere Docker, Java 21 y Node.js. Cada bloque va en una terminal distinta, desde la raíz del repositorio.

```bash
docker compose up -d                          # PostgreSQL
cd backend && ./mvnw spring-boot:run          # API en http://localhost:8080
```

```bash
cd frontend && npm install && npm run dev     # Interfaz en http://localhost:5173
```

Acceso inicial, solo para desarrollo: `admin@carped.pe` / `cambiar123`.

Pruebas del backend (con Docker encendido): `cd backend && ./mvnw test`
