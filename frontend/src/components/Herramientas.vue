<script setup>
import { ref, onMounted, watch } from 'vue'
import { api } from '../api'

const filas = ref([])
const personas = ref([])
const ubicaciones = ref([])
const error = ref('')
const q = ref('')
const estado = ref('')
const personaId = ref('')

const form = ref(null)      // alta/edición
const mov = ref(null)       // salida/devolución
const historial = ref(null) // { h, items }

async function cargar() {
  error.value = ''
  const p = new URLSearchParams()
  if (q.value) p.set('q', q.value)
  if (estado.value && !personaId.value) p.set('estado', estado.value)
  if (personaId.value) p.set('personaId', personaId.value)
  try { filas.value = await api.get('/herramientas?' + p) } catch (e) { error.value = e.message }
}
onMounted(async () => {
  ;[personas.value, ubicaciones.value] = await Promise.all([api.get('/personas'), api.get('/ubicaciones')])
  cargar()
})
watch([estado, personaId], cargar)
let t
watch(q, () => { clearTimeout(t); t = setTimeout(cargar, 250) })

// --- alta / edición ---
const nueva = () => (form.value = { id: null, codigo: '', nombre: '', marca: '', serie: '' })
const editar = (h) => (form.value = { ...h })
async function guardar() {
  error.value = ''
  try {
    const { id, codigo, nombre, marca, serie } = form.value
    const body = { codigo, nombre, marca, serie }
    id ? await api.put('/herramientas/' + id, body) : await api.post('/herramientas', body)
    form.value = null
    cargar()
  } catch (e) { error.value = e.message }
}
async function borrar(h) {
  if (!confirm(`¿Eliminar ${h.codigo}?`)) return
  try { await api.del('/herramientas/' + h.id); cargar() } catch (e) { error.value = e.message }
}
async function cambiarEstado(h, nuevo) {
  try { await api.put(`/herramientas/${h.id}/estado`, { estado: nuevo }); cargar() } catch (e) { error.value = e.message }
}

// --- salida / devolución: persona y ubicación se recuerdan para ahorrar clics ---
function abrirMov(h) {
  const tipo = h.estado === 'EN_USO' ? 'DEVOLUCION' : 'SALIDA'
  mov.value = {
    h, tipo, error: '',
    personaId: tipo === 'DEVOLUCION' ? (personas.value.find((p) => p.nombre === h.personaActual)?.id ?? '') : (localStorage.getItem('ultPersona') || ''),
    ubicacionId: tipo === 'DEVOLUCION' ? (ubicaciones.value.find((u) => u.nombre === h.ubicacionActual)?.id ?? '') : (localStorage.getItem('ultUbicacion') || ''),
    condicion: 'BUENA', nota: '',
  }
}
async function confirmarMov() {
  const m = mov.value
  try {
    await api.post('/movimientos', {
      herramientaId: m.h.id, personaId: Number(m.personaId), ubicacionId: Number(m.ubicacionId),
      tipo: m.tipo, condicion: m.condicion, nota: m.nota || null,
    })
    localStorage.setItem('ultPersona', m.personaId)
    localStorage.setItem('ultUbicacion', m.ubicacionId)
    mov.value = null
    cargar()
  } catch (e) { m.error = e.message }
}

async function verHistorial(h) {
  historial.value = { h, items: await api.get(`/herramientas/${h.id}/historial`) }
}
const fecha = (s) => new Date(s).toLocaleString('es-PE')
</script>

<template>
  <div class="bar">
    <input v-model="q" placeholder="Buscar por código o nombre…" />
    <select v-model="estado" :disabled="!!personaId">
      <option value="">Todos los estados</option>
      <option>DISPONIBLE</option><option>EN_USO</option><option>REPARACION</option><option>BAJA</option>
    </select>
    <select v-model="personaId">
      <option value="">Cualquier persona</option>
      <option v-for="p in personas" :key="p.id" :value="p.id">Lo tiene: {{ p.nombre }}</option>
    </select>
    <button class="primary" @click="nueva">+ Nueva herramienta</button>
  </div>
  <p v-if="error && !form && !mov" class="err">{{ error }}</p>

  <table>
    <thead><tr><th>Código</th><th>Herramienta</th><th>Estado</th><th>Quién la tiene</th><th>Dónde</th><th></th></tr></thead>
    <tbody>
      <tr v-for="h in filas" :key="h.id">
        <td>{{ h.codigo }}</td>
        <td>{{ h.nombre }} <small>{{ h.marca }}</small></td>
        <td><span class="tag" :class="h.estado">{{ h.estado }}</span></td>
        <td>{{ h.personaActual }}</td><td>{{ h.ubicacionActual }}</td>
        <td class="acc">
          <button v-if="h.estado === 'DISPONIBLE'" class="primary" @click="abrirMov(h)">Salida</button>
          <button v-else-if="h.estado === 'EN_USO'" class="primary" @click="abrirMov(h)">Devolución</button>
          <button v-else-if="h.estado === 'REPARACION'" @click="cambiarEstado(h, 'DISPONIBLE')">Reparada</button>
          <button @click="verHistorial(h)">Historial</button>
          <button @click="editar(h)">Editar</button>
          <button v-if="h.estado === 'DISPONIBLE'" @click="cambiarEstado(h, 'BAJA')">Dar de baja</button>
          <button v-if="h.estado !== 'EN_USO'" class="danger" @click="borrar(h)">Eliminar</button>
        </td>
      </tr>
    </tbody>
  </table>

  <!-- alta / edición -->
  <div v-if="form" class="modal-bg" @click.self="form = null">
    <form class="modal" @submit.prevent="guardar">
      <h3 style="margin:0">{{ form.id ? 'Editar herramienta' : 'Nueva herramienta' }}</h3>
      <label>Código <input v-model="form.codigo" required /></label>
      <label>Nombre <input v-model="form.nombre" required /></label>
      <label>Marca <input v-model="form.marca" /></label>
      <label>Serie <input v-model="form.serie" /></label>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="bar"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </div>

  <!-- salida / devolución -->
  <div v-if="mov" class="modal-bg" @click.self="mov = null">
    <form class="modal" @submit.prevent="confirmarMov">
      <h3 style="margin:0">{{ mov.tipo === 'SALIDA' ? 'Salida' : 'Devolución' }}: {{ mov.h.codigo }} · {{ mov.h.nombre }}</h3>
      <label>{{ mov.tipo === 'SALIDA' ? 'Quién se la lleva' : 'Quién la devuelve' }}
        <select v-model="mov.personaId" required><option value="" disabled>Elegir…</option><option v-for="p in personas" :key="p.id" :value="p.id">{{ p.nombre }}</option></select>
      </label>
      <label>{{ mov.tipo === 'SALIDA' ? 'Destino' : 'Se devuelve en' }}
        <select v-model="mov.ubicacionId" required><option value="" disabled>Elegir…</option><option v-for="u in ubicaciones" :key="u.id" :value="u.id">{{ u.nombre }} ({{ u.tipo }})</option></select>
      </label>
      <label>Condición
        <select v-model="mov.condicion"><option>BUENA</option><option>REGULAR</option><option>DANADA</option></select>
      </label>
      <label>Nota <input v-model="mov.nota" maxlength="500" /></label>
      <p v-if="mov.error" class="err">{{ mov.error }}</p>
      <div class="bar"><button class="primary">Confirmar</button><button type="button" @click="mov = null">Cancelar</button></div>
    </form>
  </div>

  <!-- historial -->
  <div v-if="historial" class="modal-bg" @click.self="historial = null">
    <div class="modal wide">
      <h3 style="margin:0">Historial: {{ historial.h.codigo }} · {{ historial.h.nombre }}</h3>
      <table>
        <thead><tr><th>Fecha</th><th>Tipo</th><th>Persona</th><th>Ubicación</th><th>Condición</th><th>Nota</th></tr></thead>
        <tbody><tr v-for="m in historial.items" :key="m.id">
          <td>{{ fecha(m.fechaHora) }}</td><td>{{ m.tipo }}</td><td>{{ m.persona }}</td><td>{{ m.ubicacion }}</td><td>{{ m.condicion }}</td><td>{{ m.nota }}</td>
        </tr></tbody>
      </table>
      <button @click="historial = null">Cerrar</button>
    </div>
  </div>
</template>
