import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { session } from './session'
import './style.css'

// Si el refresh falla (sesión vencida o revocada), volver al login conservando la página actual.
window.addEventListener('session-expired', () => {
  session.me = null
  if (router.currentRoute.value.path !== '/login') router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
})

createApp(App).use(router).mount('#app')
