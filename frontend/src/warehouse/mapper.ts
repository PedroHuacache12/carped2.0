import type { LocationNode } from '../types'

/**
 * Adaptador: convierte el árbol de ubicaciones del backend (GET /locations/tree) en lo que dibuja el visor 3D.
 * No hay que dibujar nada a mano: la forma sale de la jerarquía.
 *  - Un nodo cuyos hijos son todos hojas es un RACK y sus hijos son sus NIVELES (Estante 3 › Nivel 1, 2, 3).
 *  - Una hoja suelta junto a otras ramas es un rack de un solo nivel (Altillo › "Caja de brocas").
 *  - Lo que está más arriba son ZONAS (Almacén, Altillo, Patio): se pintan en el suelo alrededor de sus racks.
 *  - Las de tipo PISO (Sótano, Piso 1, Piso 2) son plantas: cada una se dibuja a su altura y se puede ver sola.
 * Si su API cambia, solo se ajusta este archivo.
 */

export interface WhFloor { id: number; name: string; order: number }
export interface WhLevel { id: number; name: string; code: string | null; count: number; index: number }
export interface WhRack {
  id: number; name: string; code: string | null; path: string; zoneId: number | null; floorId: number | null; count: number
  x: number; z: number; rotY: number            // metros y grados; si el backend no tiene posición, se acomoda solo
  placed: boolean                                // true = posición guardada con "Editar plano"
  levels: WhLevel[]                              // de abajo hacia arriba
}
export interface WhZone { id: number; name: string; code: string | null; typeCode: string; depth: number; floorId: number | null; rackIds: number[] }
/** Qué resaltar para una ubicación: un nivel exacto, un rack entero o varios racks (una zona). */
export interface WhTarget { locationId: number; label: string; path: string; code: string | null; rackIds: number[]; levelId: number | null; floorId: number | null }
export interface WarehouseModel { racks: WhRack[]; zones: WhZone[]; floors: WhFloor[]; targets: Map<number, WhTarget> }

export const RACK = { width: 2, depth: 0.7, levelHeight: 0.5, base: 0.12 } as const
/** Tipos que siempre son espacios (se pintan en el suelo), aunque todavía estén vacíos. */
export const CONTAINERS = new Set(['LOCAL', 'ALMACEN', 'PISO', 'ALTILLO', 'ZONA', 'PATIO'])
export const FLOOR_HEIGHT = 4.5                  // metros entre pisos cuando se ven todos juntos

/** Orden de los pisos por su nombre: sótanos abajo (Sótano 2 < Sótano 1), luego Piso 1, Piso 2…; azotea arriba. */
export function floorOrder(name: string, fallback: number): number {
  const n = name.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
  const num = Number(n.match(/\d+/)?.[0] ?? NaN)
  if (/sotano|subsuelo|semisotano|basement/.test(n)) return -(Number.isNaN(num) ? 1 : num)
  if (/azotea|techo|terraza/.test(n)) return 1000
  if (/planta baja|primer|^pb\b/.test(n)) return 1
  return Number.isNaN(num) ? 500 + fallback : num
}
const AISLE = 2.6, ROW_GAP = 0.6, PER_ROW = 4, ZONE_GAP = 4

const height = (n: LocationNode): number => (n.children.length ? 1 + Math.max(...n.children.map(height)) : 0)
const byName = (a: LocationNode, b: LocationNode) => a.name.localeCompare(b.name, 'es', { numeric: true })

export function toWarehouseModel(tree: LocationNode[]): WarehouseModel {
  const racks: WhRack[] = [], zones: WhZone[] = [], floors: WhFloor[] = [], targets = new Map<number, WhTarget>()
  const names = new Map<number, string>()

  const fullPath = (n: LocationNode, parentPath: string) => (parentPath ? `${parentPath} › ${n.name}` : n.name)

  function asRack(n: LocationNode, zoneId: number | null, floorId: number | null, path: string, levels: LocationNode[]) {
    const own = levels.length ? levels.slice().sort(byName) : [n]                  // una hoja suelta es su propio único nivel
    racks.push({
      id: n.id, name: n.name, code: n.code, path, zoneId, floorId, count: n.assetCount,
      x: n.x ?? 0, z: n.z ?? 0, rotY: n.rotY ?? 0, placed: n.x != null && n.z != null,
      levels: own.map((l, i) => ({ id: l.id, name: l.name, code: l.code, count: l.assetCount, index: i })),
    })
    targets.set(n.id, { locationId: n.id, label: n.name, path, code: n.code, rackIds: [n.id], levelId: levels.length ? null : n.id, floorId })
    for (const l of levels) targets.set(l.id, { locationId: l.id, label: l.name, path: fullPath(l, path), code: l.code, rackIds: [n.id], levelId: l.id, floorId })
  }

  function walk(n: LocationNode, zoneId: number | null, floorId: number | null, parentPath: string) {
    const path = fullPath(n, parentPath)
    names.set(n.id, n.name)
    const h = height(n)
    if (!CONTAINERS.has(n.typeCode)) {                      // un almacén, piso o altillo vacío no es un rack
      if (h === 1) return asRack(n, zoneId, floorId, path, n.children)
      if (h === 0) return asRack(n, zoneId, floorId, path, [])
    }
    if (n.typeCode === 'PISO') { floors.push({ id: n.id, name: n.name, order: floorOrder(n.name, floors.length) }); floorId = n.id }
    zones.push({ id: n.id, name: n.name, code: n.code, typeCode: n.typeCode, depth: n.depth, floorId, rackIds: [] })
    for (const c of n.children.slice().sort(byName)) walk(c, n.id, floorId, path)
  }
  for (const r of tree.slice().sort(byName)) walk(r, null, null, '')
  floors.sort((a, b) => a.order - b.order)

  // Cada zona conoce todos los racks de su subárbol (para resaltarla entera y pintar su suelo)
  const zoneById = new Map(zones.map(z => [z.id, z]))
  const parentOf = new Map<number, number | null>()
  const index = (nodes: LocationNode[], parent: number | null) => nodes.forEach(n => { parentOf.set(n.id, parent); index(n.children, n.id) })
  index(tree, null)
  for (const r of racks) for (let p = r.zoneId; p != null; p = parentOf.get(p) ?? null) zoneById.get(p)?.rackIds.push(r.id)
  for (const z of zones) {
    let path = z.name
    for (let p = parentOf.get(z.id) ?? null; p != null; p = parentOf.get(p) ?? null) path = `${names.get(p)} › ${path}`
    targets.set(z.id, { locationId: z.id, label: z.name, path, code: z.code, rackIds: z.rackIds, levelId: null, floorId: z.floorId })
  }

  // Cada piso se acomoda por separado, alrededor del mismo centro: al apilarlos quedan uno sobre otro
  const byFloor = new Map<number | null, WhRack[]>()
  for (const r of racks) byFloor.set(r.floorId, [...(byFloor.get(r.floorId) ?? []), r])
  for (const list of byFloor.values()) autoLayout(list)
  return { racks, zones, floors, targets }
}

/** Racks sin posición guardada: filas de 4 por zona, con pasillo; las zonas se ponen una al lado de otra. */
function autoLayout(racks: WhRack[]) {
  const leafZones = new Map<number | null, WhRack[]>()
  for (const r of racks) leafZones.set(r.zoneId, [...(leafZones.get(r.zoneId) ?? []), r])
  let cursorX = 0
  for (const [, list] of leafZones) {
    const free = list.filter(r => !r.placed)
    free.forEach((r, i) => {
      const col = i % PER_ROW, row = Math.floor(i / PER_ROW)
      r.x = cursorX + col * (RACK.width + ROW_GAP) + RACK.width / 2
      r.z = row * (RACK.depth + AISLE)
      r.rotY = 0
    })
    const cols = Math.min(PER_ROW, Math.max(free.length, 1))
    cursorX += cols * (RACK.width + ROW_GAP) + ZONE_GAP
  }
  // Centrar todo lo acomodado alrededor del origen
  const free = racks.filter(r => !r.placed)
  if (free.length) {
    const cx = (Math.min(...free.map(r => r.x)) + Math.max(...free.map(r => r.x))) / 2
    const cz = (Math.min(...free.map(r => r.z)) + Math.max(...free.map(r => r.z))) / 2
    for (const r of free) { r.x -= cx; r.z -= cz }
  }
}
