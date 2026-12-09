<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../api'

const filas = ref([])
const error = ref('')
onMounted(async () => { try { filas.value = await api.get('/movimientos') } catch (e) { error.value = e.message } })
const fecha = (s) => new Date(s).toLocaleString('es-PE')
</script>

<template>
  <h2>Últimos movimientos</h2>
  <p v-if="error" class="err">{{ error }}</p>
  <table>
    <thead><tr><th>Fecha</th><th>Herramienta</th><th>Tipo</th><th>Persona</th><th>Ubicación</th><th>Condición</th><th>Nota</th><th>Registró</th></tr></thead>
    <tbody>
      <tr v-for="m in filas" :key="m.id">
        <td>{{ fecha(m.fechaHora) }}</td><td>{{ m.herramienta }}</td><td>{{ m.tipo }}</td><td>{{ m.persona }}</td>
        <td>{{ m.ubicacion }}</td><td>{{ m.condicion }}</td><td>{{ m.nota }}</td><td>{{ m.registradoPor }}</td>
      </tr>
    </tbody>
  </table>
</template>
