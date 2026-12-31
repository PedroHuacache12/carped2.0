export interface NavItem { to: string; label: string; icon: string; perm: string; group: string }

/** Menú lateral: una sola lista, el layout y el título de cabecera salen de aquí. */
export const NAV: NavItem[] = [
  { to: '/', label: 'Inicio', icon: 'search', perm: 'asset:read', group: 'Principal' },
  { to: '/dashboard', label: 'Resumen', icon: 'grid', perm: 'report:read', group: 'Principal' },
  { to: '/scan', label: 'Escanear', icon: 'scan', perm: 'asset:read', group: 'Principal' },
  { to: '/assets', label: 'Herramientas', icon: 'tool', perm: 'asset:read', group: 'Principal' },
  { to: '/locations', label: 'Ubicaciones', icon: 'pin', perm: 'location:read', group: 'Principal' },
  { to: '/warehouse-3d', label: 'Plano 3D', icon: 'cube', perm: 'location:read', group: 'Principal' },
  { to: '/counts', label: 'Conteos', icon: 'clipboard', perm: 'asset:read', group: 'Control' },
  { to: '/reports', label: 'Reportes', icon: 'chart', perm: 'report:read', group: 'Control' },
  { to: '/categories', label: 'Categorías', icon: 'tag', perm: 'asset:read', group: 'Catálogos' },
  { to: '/import', label: 'Importar Excel', icon: 'file', perm: 'asset:write', group: 'Catálogos' },
  { to: '/users', label: 'Usuarios', icon: 'key', perm: 'user:manage', group: 'Administración' },
  { to: '/roles', label: 'Roles y permisos', icon: 'shield', perm: 'role:manage', group: 'Administración' },
]
export const titleFor = (path: string) => NAV.filter(i => path === i.to || path.startsWith(i.to + '/')).sort((a, b) => b.to.length - a.to.length)[0]?.label ?? 'Inventario'
