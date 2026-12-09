<script setup>
import { ref } from 'vue'
import { getToken, setToken } from './api'
import Login from './components/Login.vue'
import Herramientas from './components/Herramientas.vue'
import Catalogo from './components/Catalogo.vue'
import Movimientos from './components/Movimientos.vue'

const logueado = ref(!!getToken())
const tab = ref('herramientas')
const tabs = { herramientas: 'Herramientas', movimientos: 'Movimientos', personas: 'Personas', ubicaciones: 'Ubicaciones' }
const salir = () => { setToken(null); logueado.value = false }

const personaCampos = [
  { k: 'nombre', t: 'Nombre', req: true }, { k: 'dni', t: 'DNI' }, { k: 'telefono', t: 'Teléfono' },
]
const ubicacionCampos = [
  { k: 'nombre', t: 'Nombre', req: true },
  { k: 'tipo', t: 'Tipo', req: true, opciones: ['TIENDA', 'OBRA', 'ALMACEN'] },
  { k: 'direccion', t: 'Dirección' },
]
</script>

<template>
  <Login v-if="!logueado" @ok="logueado = true" />
  <template v-else>
    <header>
      <b>Carped · Inventario</b>
      <button v-for="(t, k) in tabs" :key="k" class="tab" :class="{ on: tab === k }" @click="tab = k">{{ t }}</button>
      <span style="flex:1"></span>
      <button @click="salir">Salir</button>
    </header>
    <main>
      <Herramientas v-if="tab === 'herramientas'" />
      <Movimientos v-else-if="tab === 'movimientos'" />
      <Catalogo v-else-if="tab === 'personas'" ruta="/personas" titulo="Personas" :campos="personaCampos" />
      <Catalogo v-else ruta="/ubicaciones" titulo="Ubicaciones" :campos="ubicacionCampos" />
    </main>
  </template>
</template>
