import type { Opt } from './components/SearchSelect.vue'
import type { FlatLocation } from './locations'

/** Opciones de ubicación con su ruta legible (Almacén › Estante) en vez de la ruta de ids. */
export const locationOpts = (l: FlatLocation[]): Opt[] => {
  const stack: string[] = []
  return l.map(x => {
    const depth = (x.label.length - x.label.trimStart().length) / 3
    const name = x.label.trim().replace(/^└ /, '')
    stack.length = depth
    const sub = stack.length ? stack.join(' › ') : undefined
    stack.push(name.replace(/ \([^)]*\)$/, ''))
    return { id: x.id, label: name, sub }
  })
}
