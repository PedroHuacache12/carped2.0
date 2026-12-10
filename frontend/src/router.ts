import { createRouter, createWebHistory } from 'vue-router'
import { WORK_MODULE } from './features'
import { can, loadSession, session } from './session'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/LoginView.vue'), meta: { public: true } },
    { path: '/profile', component: () => import('./views/ProfileView.vue') },
    { path: '/change-password', component: () => import('./views/ChangePasswordView.vue'), meta: { bare: true } },
    { path: '/', redirect: '/dashboard' },
    { path: '/dashboard', component: () => import('./views/DashboardView.vue'), meta: { perm: 'report:read' } },
    { path: '/quality', component: () => import('./views/QualityView.vue'), meta: { perm: 'quality:read' } },
    { path: '/reports', component: () => import('./views/ReportsView.vue'), meta: { perm: 'report:read' } },
    { path: '/assets', component: () => import('./views/AssetsView.vue'), meta: { perm: 'asset:read' } },
    { path: '/assets/:id', component: () => import('./views/AssetDetailView.vue'), meta: { perm: 'asset:read' } },
    // Destino del QR impreso en la etiqueta: /a/<uuid público>
    { path: '/scan', component: () => import('./views/ScannerView.vue'), meta: { perm: 'asset:read' } },
    { path: '/a/:publicId', component: () => import('./views/ScanView.vue'), meta: { perm: 'asset:read' } },
    { path: '/locations', component: () => import('./views/LocationsView.vue'), meta: { perm: 'location:read' } },
    { path: '/employees', component: () => import('./views/EmployeesView.vue'), meta: { perm: 'employee:read' } },
    { path: '/operations', component: () => import('./views/OperationsView.vue'), meta: { perm: 'movement:read' } },
    { path: '/operations/new', component: () => import('./views/NewOperationView.vue'), meta: { perm: 'custody:deliver' } },
    { path: '/custodies', component: () => import('./views/CustodiesView.vue'), meta: { perm: 'movement:read' } },
    ...(WORK_MODULE ? [
      { path: '/projects', component: () => import('./views/ProjectsView.vue'), meta: { perm: 'project:read' } },
      { path: '/work-orders', component: () => import('./views/WorkOrdersView.vue'), meta: { perm: 'workorder:read' } },
    ] : []),
    { path: '/categories', component: () => import('./views/CategoriesView.vue'), meta: { perm: 'asset:read' } },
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
