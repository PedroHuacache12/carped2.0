<script setup lang="ts">
import { ask } from './confirm'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from './components/AppIcon.vue'
import { APP_NAME, COMPANY } from './brand'
import { NAV, titleFor } from './nav'
import { pageHead } from './pageHead'
import { can, logout, session } from './session'

const router = useRouter()
const route = useRoute()
const online = ref(navigator.onLine)
window.addEventListener('online', () => (online.value = true))
window.addEventListener('offline', () => (online.value = false))
const salir = async () => {
  if (!(await ask({ title: '¿Cerrar sesión?', text: 'Tendrá que volver a ingresar con su usuario y contraseña.', confirmText: 'Cerrar sesión' }))) return
  await logout(); router.push('/login')
}

const collapsed = ref(localStorage.getItem('side') === 'collapsed')
watch(collapsed, v => localStorage.setItem('side', v ? 'collapsed' : 'open'))
const open = ref(false) // menú lateral en móvil
watch(() => route.path, () => (open.value = false))

const groups = computed(() => {
  const g: Record<string, typeof NAV> = {}
  NAV.filter(i => can(i.perm)).forEach(i => (g[i.group] ??= []).push(i))
  return Object.entries(g)
})
const title = computed(() => titleFor(route.path))
const initial = computed(() => (session.me?.fullName || session.me?.email || '?')[0].toUpperCase())
const year = new Date().getFullYear()
</script>

<template>
  <div v-if="session.me && !route.meta.bare" class="shell" :class="{ open, collapsed }">
    <aside class="side">
      <div class="brand">
        <img class="logo" src="/logo/logo-carped-web.webp" alt="Carped" /><b class="lbl">{{ APP_NAME }}</b>
      </div>
      <nav>
        <template v-for="[g, items] in groups" :key="g">
          <span class="group lbl">{{ g }}</span><hr class="sep" />
          <router-link v-for="i in items" :key="i.to" :to="i.to" :title="collapsed ? i.label : undefined"><AppIcon :name="i.icon" /><span class="lbl">{{ i.label }}</span></router-link>
        </template>
      </nav>
      <div class="me">
        <router-link class="who" to="/profile" title="Mi perfil">
          <span class="avatar">{{ initial }}</span>
          <span class="lbl who-text"><b>{{ session.me.fullName }}</b><small>{{ session.me.username }}</small></span>
        </router-link>
        <button class="icon-btn" title="Cerrar sesión" aria-label="Cerrar sesión" @click="salir"><AppIcon name="logout" /></button>
      </div>
    </aside>
    <button class="fold" :title="collapsed ? 'Expandir menú' : 'Contraer menú'" aria-label="Contraer menú" @click="collapsed = !collapsed"><AppIcon :name="collapsed ? 'chevR' : 'chevL'" :size="14" /></button>
    <div class="scrim" @click="open = false"></div>

    <div class="body">
      <header class="top">
        <button class="icon-btn menu" aria-label="Abrir menú" @click="open = !open"><AppIcon name="menu" :size="20" /></button>
        <div class="ttl"><h1>{{ pageHead.title || title }}</h1><small v-if="pageHead.subtitle">{{ pageHead.subtitle }}</small></div>
        <span class="grow"></span>
        <div id="top-actions" class="row"></div>
      </header>
      <p v-if="!online" class="offline">Sin conexión: el sistema necesita internet para registrar operaciones. Vuelva a intentar cuando recupere la señal.</p>
      <main><router-view /></main>
      <footer class="foot">© {{ year }} {{ COMPANY }} · {{ APP_NAME }}</footer>
    </div>
  </div>
  <router-view v-else />
</template>
