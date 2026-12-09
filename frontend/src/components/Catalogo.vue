<script setup>
// CRUD genérico para personas y ubicaciones.
import { ref, onMounted } from 'vue'
import { api } from '../api'

const props = defineProps({ ruta: String, titulo: String, campos: Array })
const filas = ref([])
const form = ref(null)
const error = ref('')

const cargar = async () => (filas.value = await api.get(props.ruta))
onMounted(cargar)

const nuevo = () => (form.value = { id: null, ...Object.fromEntries(props.campos.map((c) => [c.k, c.opciones ? c.opciones[0] : '']))})
const editar = (f) => (form.value = { ...f })

async function guardar() {
  error.value = ''
  try {
    const { id, ...datos } = form.value
    id ? await api.put(`${props.ruta}/${id}`, datos) : await api.post(props.ruta, datos)
    form.value = null
    await cargar()
  } catch (e) { error.value = e.message }
}
async function borrar(f) {
  if (!confirm(`¿Eliminar "${f.nombre}"?`)) return
  try { await api.del(`${props.ruta}/${f.id}`); await cargar() } catch (e) { error.value = e.message }
}
</script>

<template>
  <div class="bar"><h2 style="margin:0;flex:1">{{ titulo }}</h2><button class="primary" @click="nuevo">+ Nuevo</button></div>
  <p v-if="error && !form" class="err">{{ error }}</p>
  <table>
    <thead><tr><th v-for="c in campos" :key="c.k">{{ c.t }}</th><th></th></tr></thead>
    <tbody>
      <tr v-for="f in filas" :key="f.id">
        <td v-for="c in campos" :key="c.k">{{ f[c.k] }}</td>
        <td class="acc"><button @click="editar(f)">Editar</button><button class="danger" @click="borrar(f)">Eliminar</button></td>
      </tr>
    </tbody>
  </table>

  <div v-if="form" class="modal-bg" @click.self="form = null">
    <form class="modal" @submit.prevent="guardar">
      <h3 style="margin:0">{{ form.id ? 'Editar' : 'Nuevo' }}</h3>
      <label v-for="c in campos" :key="c.k">{{ c.t }}
        <select v-if="c.opciones" v-model="form[c.k]"><option v-for="o in c.opciones" :key="o">{{ o }}</option></select>
        <input v-else v-model="form[c.k]" :required="c.req" />
      </label>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="bar"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </div>
</template>
