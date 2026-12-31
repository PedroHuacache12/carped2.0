import { createRouter, createWebHistory } from 'vue-router'
import { can, loadSession, session } from './session'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/LoginView.vue'), meta: { public: true } },
    { path: '/profile', component: () => import('./views/ProfileView.vue') },
    { path: '/change-password', component: () => import('./views/ChangePasswordView.vue'), meta: { bare: true } },
    { path: '/', component: () => import('./views/HomeView.vue'), meta: { perm: 'asset:read' } },
    { path: '/dashboard', component: () => import('./views/DashboardView.vue'), meta: { perm: 'report:read' } },
    { path: '/counts', component: () => import('./views/CountsView.vue'), meta: { perm: 'asset:read' } },
    { path: '/counts/:id', component: () => import('./views/CountView.vue'), meta: { perm: 'asset:read' } },
    { path: '/reports', component: () => import('./views/ReportsView.vue'), meta: { perm: 'report:read' } },
    { path: '/assets', component: () => import('./views/AssetsView.vue'), meta: { perm: 'asset:read' } },
    { path: '/assets/:id', component: () => import('./views/AssetDetailView.vue'), meta: { perm: 'asset:read' } },
    // Destino del QR impreso en la etiqueta: /a/<uuid público>
    { path: '/scan', component: () => import('./views/ScannerView.vue'), meta: { perm: 'asset:read' } },
    { path: '/a/:publicId', component: () => import('./views/ScanView.vue'), meta: { perm: 'asset:read' } },
    { path: '/locations', component: () => import('./views/LocationsView.vue'), meta: { perm: 'location:read' } },
    { path: '/locations/:id', component: () => import('./views/LocationDetailView.vue'), meta: { perm: 'location:read' } },
    { path: '/warehouse-3d', component: () => import('./components/Warehouse3DViewer.vue'), meta: { perm: 'location:read' } },
    { path: '/l/:publicId', component: () => import('./views/ScanView.vue'), meta: { perm: 'location:read' } },
    { path: '/categories', component: () => import('./views/CategoriesView.vue'), meta: { perm: 'asset:read' } },
    { path: '/import', component: () => import('./views/ImportView.vue'), meta: { perm: 'asset:write' } },
    { path: '/roles', component: () => import('./views/RolesView.vue'), meta: { perm: 'role:manage' } },
    { path: '/users', component: () => import('./views/UsersView.vue'), meta: { perm: 'user:manage' } },
    { path: '/:pathMatch(.*)*', redirect: '/assets' },
  ],
})

// Sin sesión se va al login recordando el destino: así un QR escaneado vuelve a la ficha tras iniciar sesión.
router.beforeEach(async (to) => {
  if (to.meta.public) return true
  if (!(await loadSession())) return { path: '/login', query: { redirect: to.fullPath } }
  // contraseña temporal: nada más hasta cambiarla (el backend también lo exige)
  if (session.me?.mustChangePassword && to.path !== '/change-password') return '/change-password'
  const perm = to.meta.perm as string | undefined
  if (perm && !can(perm)) return '/assets'
  return true
})
