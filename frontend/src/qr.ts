/** Lo que codifica la etiqueta es `<url pública>/a/<uuid>`. Se extrae el uuid sin depender del dominio: si el dominio cambia, las etiquetas viejas se siguen leyendo aquí. */
const UUID = /([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/i

export type ScanTarget = { publicId: string } | { code: string } | null

export function parseScan(text: string): ScanTarget {
  const t = text.trim()
  const id = UUID.exec(t)
  if (id) return { publicId: id[1].toLowerCase() }
  if (/^HER-\d{4,}$/i.test(t)) return { code: t.toUpperCase() }
  return null
}
