<script setup lang="ts">
import { useRouter } from 'vue-router'
import { can, logout, session } from './session'

const router = useRouter()
const salir = async () => { await logout(); router.push('/login') }
</script>

<template>
  <header v-if="session.me">
    <b>Carped · Inventario</b>
    <nav>
      <router-link v-if="can('asset:read')" to="/assets">Herramientas</router-link>
      <router-link v-if="can('custody:deliver')" to="/operations/new">Nueva operación</router-link>
      <router-link v-if="can('movement:read')" to="/custodies">En custodia</router-link>
      <router-link v-if="can('movement:read')" to="/operations">Comprobantes</router-link>
      <router-link v-if="can('location:read')" to="/locations">Ubicaciones</router-link>
      <router-link v-if="can('employee:read')" to="/employees">Personal</router-link>
      <router-link v-if="can('asset:read')" to="/categories">Categorías</router-link>
      <router-link v-if="can('user:manage')" to="/users">Usuarios</router-link>
    </nav>
    <span class="grow"></span>
    <span class="who">{{ session.me.email }}</span>
    <button @click="salir">Salir</button>
  </header>
  <main><router-view /></main>
</template>
