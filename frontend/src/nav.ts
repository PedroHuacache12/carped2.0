import { WORK_MODULE } from './features'

export interface NavItem { to: string; label: string; icon: string; perm: string; group: string; work?: boolean }

/** Menú lateral: una sola lista, el layout y el título de cabecera salen de aquí. */
export const NAV: NavItem[] = [
  { to: '/dashboard', label: 'Resumen', icon: 'grid', perm: 'report:read', group: 'Principal' },
  { to: '/scan', label: 'Escanear', icon: 'scan', perm: 'asset:read', group: 'Principal' },
  { to: '/assets', label: 'Herramientas', icon: 'tool', perm: 'asset:read', group: 'Principal' },
  { to: '/operations/new', label: 'Nueva operación', icon: 'swap', perm: 'custody:deliver', group: 'Operación' },
  { to: '/custodies', label: 'En custodia', icon: 'hand', perm: 'movement:read', group: 'Operación' },
  { to: '/operations', label: 'Comprobantes', icon: 'file', perm: 'movement:read', group: 'Operación' },
  { to: '/projects', label: 'Obras', icon: 'building', perm: 'project:read', group: 'Operación', work: true },
  { to: '/work-orders', label: 'Trabajos', icon: 'clipboard', perm: 'workorder:read', group: 'Operación', work: true },
  { to: '/quality', label: 'Calidad', icon: 'shield', perm: 'quality:read', group: 'Control' },
  { to: '/reports', label: 'Reportes', icon: 'chart', perm: 'report:read', group: 'Control' },
  { to: '/locations', label: 'Ubicaciones', icon: 'pin', perm: 'location:read', group: 'Catálogos' },
  { to: '/employees', label: 'Personal', icon: 'users', perm: 'employee:read', group: 'Catálogos' },
  { to: '/categories', label: 'Categorías', icon: 'tag', perm: 'asset:read', group: 'Catálogos' },
  { to: '/users', label: 'Usuarios', icon: 'key', perm: 'user:manage', group: 'Administración' },
  { to: '/roles', label: 'Roles y permisos', icon: 'shield', perm: 'role:manage', group: 'Administración' },
].filter(i => WORK_MODULE || !i.work)

export const titleFor = (path: string) => NAV.filter(i => path === i.to || path.startsWith(i.to + '/')).sort((a, b) => b.to.length - a.to.length)[0]?.label ?? 'Inventario'
