<script setup>
import { ref, onMounted } from 'vue'
import { api, getToken, setToken } from './api'
import Login from './components/Login.vue'

const logueado = ref(!!getToken())
const me = ref(null)

async function cargarSesion() { me.value = await api.get('/auth/me') }
onMounted(() => { if (logueado.value) cargarSesion() })
const entrar = () => { logueado.value = true; cargarSesion() }
const salir = () => { setToken(null); logueado.value = false; me.value = null }
</script>

<template>
  <Login v-if="!logueado" @ok="entrar" />
  <template v-else>
    <header>
      <b>Carped · Inventario</b>
      <span style="flex:1"></span>
      <span v-if="me">{{ me.email }} ({{ me.roles.join(', ') }})</span>
      <button @click="salir">Salir</button>
    </header>
    <main>
      <h2>Fase 0 completada</h2>
      <p>Base técnica lista: esquema, permisos y autenticación. Los módulos se construyen desde la Fase 1.</p>
      <p v-if="me">Permisos de esta sesión: {{ me.permissions.length }}</p>
    </main>
  </template>
</template>
