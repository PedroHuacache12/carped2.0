<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { WORK_MODULE } from './features'
import { can, logout, session } from './session'

const router = useRouter()
const online = ref(navigator.onLine)
window.addEventListener('online', () => (online.value = true))
window.addEventListener('offline', () => (online.value = false))
const salir = async () => { await logout(); router.push('/login') }
</script>

<template>
  <header v-if="session.me">
    <b>Carped · Inventario</b>
    <nav>
      <router-link v-if="can('asset:read')" to="/scan">Escanear</router-link>
      <router-link v-if="can('report:read')" to="/dashboard">Resumen</router-link>
      <router-link v-if="can('asset:read')" to="/assets">Herramientas</router-link>
      <router-link v-if="can('custody:deliver')" to="/operations/new">Nueva operación</router-link>
      <router-link v-if="can('movement:read')" to="/custodies">En custodia</router-link>
      <router-link v-if="can('movement:read')" to="/operations">Comprobantes</router-link>
      <router-link v-if="WORK_MODULE && can('project:read')" to="/projects">Obras</router-link>
      <router-link v-if="WORK_MODULE && can('workorder:read')" to="/work-orders">Trabajos</router-link>
      <router-link v-if="can('quality:read')" to="/quality">Calidad</router-link>
      <router-link v-if="can('report:read')" to="/reports">Reportes</router-link>
      <router-link v-if="can('location:read')" to="/locations">Ubicaciones</router-link>
      <router-link v-if="can('employee:read')" to="/employees">Personal</router-link>
      <router-link v-if="can('asset:read')" to="/categories">Categorías</router-link>
      <router-link v-if="can('user:manage')" to="/users">Usuarios</router-link>
    </nav>
    <span class="grow"></span>
    <router-link class="who" to="/change-password" title="Cambiar contraseña">{{ session.me.email }}</router-link>
    <button @click="salir">Salir</button>
  </header>
  <p v-if="!online" class="offline">Sin conexión: el sistema necesita internet para registrar operaciones. Vuelva a intentar cuando recupere la señal.</p>
  <main><router-view /></main>
</template>
