/**
 * Lo que codifican las etiquetas: `<url>/a/<uuid>` (herramienta) o `<url>/l/<uuid>` (estante o ubicación).
 * Se extrae el uuid sin depender del dominio: si el dominio cambia, las etiquetas viejas se siguen leyendo.
 * Code 128 y Data Matrix llevan solo el código: HER-000123 es herramienta; cualquier otro, de ubicación (ALT1-E03, UBI-0004).
 */
const UUID = /([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/i

export type ScanTarget =
  | { kind: 'asset'; publicId: string } | { kind: 'asset'; code: string }
  | { kind: 'location'; code: string }      // uuid del QR o código corto: el backend acepta ambos
  | null

export function parseScan(text: string): ScanTarget {
  const t = text.trim()
  const id = UUID.exec(t)
  if (id) return /\/l\/[0-9a-f-]{36}/i.test(t) ? { kind: 'location', code: id[1].toLowerCase() } : { kind: 'asset', publicId: id[1].toLowerCase() }
  if (/^HER-\d{4,}$/i.test(t)) return { kind: 'asset', code: t.toUpperCase() }
  if (/^[\w.-]{1,40}$/.test(t)) return { kind: 'location', code: t.toUpperCase() }
  return null
}
