<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import AssetForm from '../components/AssetForm.vue'
import LabelPrint from '../components/LabelPrint.vue'
import { flatten, type FlatLocation } from '../locations'
import { can } from '../session'
import type { Asset, Category, LocationNode, Page } from '../types'

const router = useRouter()
const route = useRoute()

const items = ref<Asset[]>([])
const total = ref(0)
const totalPages = ref(0)
const error = ref('')
const categories = ref<Category[]>([])
const locations = ref<FlatLocation[]>([])
const selected = ref<Set<number>>(new Set())
const showForm = ref(false)
const showLabels = ref(false)

const f = reactive({
  q: '', categoryId: '', status: '', page: 0,
  locationId: typeof route.query.locationId === 'string' ? route.query.locationId : '',
})

async function load() {
  error.value = ''
  const p = new URLSearchParams({ page: String(f.page), size: '20' })
  if (f.q) p.set('q', f.q)
  if (f.categoryId) p.set('categoryId', f.categoryId)
  if (f.locationId) p.set('locationId', f.locationId)
  if (f.status) p.set('status', f.status)
  try {
    const r = await api.get<Page<Asset>>('/assets?' + p)
    items.value = r.items; total.value = r.total; totalPages.value = r.totalPages
  } catch (e) { error.value = errorMessage(e) }
}

onMounted(async () => {
  ;[categories.value, locations.value] = await Promise.all([
    api.get<Category[]>('/asset-categories'),
    api.get<LocationNode[]>('/locations/tree').then(t => flatten(t)).catch(() => []),
  ])
  load()
})
watch(() => [f.categoryId, f.locationId, f.status], () => { f.page = 0; load() })
let timer: ReturnType<typeof setTimeout>
watch(() => f.q, () => { clearTimeout(timer); timer = setTimeout(() => { f.page = 0; load() }, 250) })

const toggle = (id: number) => { selected.value.has(id) ? selected.value.delete(id) : selected.value.add(id) }
const toggleAll = (on: boolean) => { selected.value = on ? new Set(items.value.map(a => a.id)) : new Set() }
const onSaved = (a: Asset) => { showForm.value = false; router.push(`/assets/${a.id}`) }
</script>

<template>
  <div class="row" style="margin-bottom:.8rem">
    <h2 style="margin:0;flex:1 1 auto">Herramientas <span class="muted">({{ total }})</span></h2>
    <button v-if="selected.size" @click="showLabels = true">Imprimir etiquetas ({{ selected.size }})</button>
    <button v-if="can('asset:write')" class="primary" @click="showForm = true">+ Nueva herramienta</button>
  </div>

  <div class="row" style="margin-bottom:.8rem">
    <input v-model="f.q" placeholder="Buscar por código, nombre, marca o serie…" />
    <select v-model="f.categoryId"><option value="">Todas las categorías</option><option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option></select>
    <select v-model="f.locationId"><option value="">Todas las ubicaciones</option><option v-for="l in locations" :key="l.id" :value="l.id">{{ l.label }}</option></select>
    <select v-model="f.status">
      <option value="">Todos los estados</option>
      <option v-for="s in ['DISPONIBLE','ASIGNADO','EN_MANTENIMIENTO','FUERA_DE_SERVICIO','PERDIDO','BAJA']" :key="s">{{ s }}</option>
    </select>
  </div>
  <p v-if="error" class="err">{{ error }}</p>

  <table>
    <thead><tr>
      <th><input type="checkbox" :checked="items.length > 0 && selected.size === items.length" @change="toggleAll(($event.target as HTMLInputElement).checked)" /></th>
      <th>Código</th><th>Herramienta</th><th>Categoría</th><th>Estado</th><th>Ubicación</th><th>Responsable</th>
    </tr></thead>
    <tbody>
      <tr v-for="a in items" :key="a.id" class="clickable">
        <td><input type="checkbox" :checked="selected.has(a.id)" @change="toggle(a.id)" /></td>
        <td><router-link :to="`/assets/${a.id}`">{{ a.code }}</router-link></td>
        <td>{{ a.name }} <span class="muted">{{ a.brand }}</span></td>
        <td>{{ a.categoryName }}</td>
        <td><span class="tag" :class="a.operationalStatus">{{ a.operationalStatus }}</span></td>
        <td>{{ a.locationPath ?? '—' }}</td>
        <td>{{ a.custodianName ?? '—' }}</td>
      </tr>
      <tr v-if="!items.length"><td colspan="7" class="muted">No hay herramientas con esos filtros.</td></tr>
    </tbody>
  </table>

  <div v-if="totalPages > 1" class="pager">
    <button :disabled="f.page === 0" @click="f.page--; load()">‹ Anterior</button>
    <span class="muted">Página {{ f.page + 1 }} de {{ totalPages }}</span>
    <button :disabled="f.page + 1 >= totalPages" @click="f.page++; load()">Siguiente ›</button>
  </div>

  <AssetForm v-if="showForm" @saved="onSaved" @close="showForm = false" />
  <LabelPrint v-if="showLabels" :asset-ids="[...selected]" @close="showLabels = false" />
</template>
