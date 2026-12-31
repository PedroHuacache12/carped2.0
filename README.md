# HERRACONTROL

**Sistema de gestión y trazabilidad de herramientas para el sector construcción.**

Demo: https://frontend-ten-taupe-92.vercel.app (requiere una cuenta)

## De qué trata

En muchas empresas las herramientas se anotan en Excel o en cuadernos, y cuando alguien busca una, nadie sabe en qué estante quedó.

HERRACONTROL registra cada herramienta con su foto y un código propio, y responde dos preguntas: **qué herramientas hay y dónde está guardada cada una** (almacén, altillo, estante, nivel).

## Qué permite hacer

- **Inventario:** ficha de cada herramienta con fotos, categoría, estado e historial completo.
- **Ubicaciones:** almacenes, altillos, estantes o cualquier estructura que defina la empresa.
- **Mover:** cambiar de lugar una o varias herramientas a la vez, escaneándolas con el celular.
- **Estado:** disponible, en reparación, dañada, perdida o de baja, con una nota de qué pasó.
- **Etiquetas y escaneo:** impresión de etiquetas con QR, código de barras (Code 128) o Data Matrix, y lectura con la cámara.
- **Reportes:** inventario por ubicación, movimientos, herramientas sin ubicación y las que no están disponibles, exportables a Excel.
- **Usuarios y permisos:** roles de administrador, almacenero y solo lectura, además de roles personalizados.

## Cómo funciona

1. Se registra la herramienta en su ubicación y se imprime su etiqueta.
2. Si se cambia de lugar, se escanea y se mueve: el historial guarda desde dónde, hacia dónde, quién y cuándo.
3. Si se malogra o se pierde, se cambia su estado con una nota.

El historial no se edita ni se borra, así que siempre es confiable.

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
