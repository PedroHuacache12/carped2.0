import { api } from './api'
import type { Opt } from './components/SearchSelect.vue'
import type { FlatLocation } from './locations'
import type { Employee, Page } from './types'

export const employeeOpt = (e: Employee): Opt => ({ id: e.id, label: e.fullName, sub: e.code + (e.jobTitle ? ' · ' + e.jobTitle : '') })

/** Trabajadores paginados de 20 en 20 con búsqueda en el servidor. */
export const loadEmployees = (status = 'ACTIVE') => async (q: string, page: number) => {
  const r = await api.get<Page<Employee>>(`/employees?status=${status}&size=20&page=${page}&q=${encodeURIComponent(q.trim())}`)
  return { items: r.items.map(employeeOpt), hasMore: page + 1 < r.totalPages }
}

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
