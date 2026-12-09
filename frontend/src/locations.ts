import type { LocationNode } from './types'

export interface FlatLocation { id: number; label: string; path: string }

/** Aplana el árbol para usarlo en un <select>, con sangría según la profundidad. */
export function flatten(nodes: LocationNode[], out: FlatLocation[] = []): FlatLocation[] {
  for (const n of nodes) {
    out.push({ id: n.id, label: `${'   '.repeat(n.depth)}${n.depth ? '└ ' : ''}${n.name} (${n.typeName})`, path: n.path })
    flatten(n.children, out)
  }
  return out
}
