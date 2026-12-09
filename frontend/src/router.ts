import { createRouter, createWebHistory } from 'vue-router'
import { can, loadSession } from './session'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/LoginView.vue'), meta: { public: true } },
    { path: '/', redirect: '/assets' },
    { path: '/assets', component: () => import('./views/AssetsView.vue'), meta: { perm: 'asset:read' } },
    { path: '/assets/:id', component: () => import('./views/AssetDetailView.vue'), meta: { perm: 'asset:read' } },
    // Destino del QR impreso en la etiqueta: /a/<uuid público>
    { path: '/a/:publicId', component: () => import('./views/ScanView.vue'), meta: { perm: 'asset:read' } },
    { path: '/locations', component: () => import('./views/LocationsView.vue'), meta: { perm: 'location:read' } },
    { path: '/employees', component: () => import('./views/EmployeesView.vue'), meta: { perm: 'employee:read' } },
    { path: '/operations', component: () => import('./views/OperationsView.vue'), meta: { perm: 'movement:read' } },
    { path: '/operations/new', component: () => import('./views/NewOperationView.vue'), meta: { perm: 'custody:deliver' } },
    { path: '/custodies', component: () => import('./views/CustodiesView.vue'), meta: { perm: 'movement:read' } },
    { path: '/categories', component: () => import('./views/CategoriesView.vue'), meta: { perm: 'asset:read' } },
    { path: '/users', component: () => import('./views/UsersView.vue'), meta: { perm: 'user:manage' } },
    { path: '/:pathMatch(.*)*', redirect: '/assets' },
  ],
})

// Sin sesión se va al login recordando el destino: así un QR escaneado vuelve a la ficha tras iniciar sesión.
router.beforeEach(async (to) => {
  if (to.meta.public) return true
  if (!(await loadSession())) return { path: '/login', query: { redirect: to.fullPath } }
  const perm = to.meta.perm as string | undefined
  if (perm && !can(perm)) return '/assets'
  return true
})
