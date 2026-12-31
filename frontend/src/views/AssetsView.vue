<script setup lang="ts">
import CategorySelect from '../components/CategorySelect.vue'
import PageHeader from '../components/PageHeader.vue'
import EmptyState from '../components/EmptyState.vue'
import AppIcon from '../components/AppIcon.vue'
import AssetCard from '../components/AssetCard.vue'
import SearchSelect from '../components/SearchSelect.vue'
import { locationOpts } from '../pickers'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import AssetForm from '../components/AssetForm.vue'
import LabelPrint from '../components/LabelPrint.vue'
import MoveDialog from '../components/MoveDialog.vue'
import { STATUSES } from '../statuses'
import { flatten, type FlatLocation } from '../locations'
import { can } from '../session'
import type { Asset, Category, Dashboard, LocationNode, Page } from '../types'

const router = useRouter()
const route = useRoute()

const items = ref<Asset[]>([])
const total = ref(0)
const totalPages = ref(0)
const error = ref('')
const categories = ref<Category[]>([])
const locations = ref<FlatLocation[]>([])
const locFilter = computed<number | null>({ get: () => (f.locationId ? Number(f.locationId) : null), set: v => { f.locationId = v == null ? '' : String(v) } })
// seleccionadas: se guardan completas para poder moverlas aunque se cambie de página
const selected = ref<Map<number, Asset>>(new Map())
const showMove = ref(false)
const showForm = ref(false)
const showLabels = ref(false)
const counts = ref<Record<string, number> | null>(null)
const totalAll = ref(0)
const tabs = [{ v: '', l: 'Todas' }, ...STATUSES.map(x => ({ v: x.value as string, l: x.label }))]

const f = reactive({
  q: '', categoryId: '', page: 0,
  status: typeof route.query.status === 'string' ? route.query.status : '',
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
    await api.swr<Page<Asset>>('/assets?' + p, r => { items.value = r.items; total.value = r.total; totalPages.value = r.totalPages })
  } catch (e) { error.value = errorMessage(e) }
}

onMounted(async () => {
  if (can('report:read')) api.swr<Dashboard>('/dashboard', d => { counts.value = d.byStatus; totalAll.value = d.totalAssets }).catch(() => undefined)
  ;[categories.value, locations.value] = await Promise.all([
    api.get<Category[]>('/asset-categories'),
    api.get<LocationNode[]>('/locations/tree').then(t => flatten(t)).catch(() => []),
  ])
  load()
})
watch(() => [f.categoryId, f.locationId, f.status], () => { f.page = 0; load() })
let timer: ReturnType<typeof setTimeout>
watch(() => f.q, () => { clearTimeout(timer); timer = setTimeout(() => { f.page = 0; load() }, 250) })

const toggle = (a: Asset) => { selected.value.has(a.id) ? selected.value.delete(a.id) : selected.value.set(a.id, a) }
const toggleAll = (on: boolean) => { selected.value = on ? new Map(items.value.map(a => [a.id, a])) : new Map() }
const moved = () => { showMove.value = false; selected.value = new Map(); load() }
const onSaved = (a: Asset) => { showForm.value = false; router.push(`/assets/${a.id}`) }
</script>

<template>
  <PageHeader title="Herramientas" :subtitle="`${total} registradas`">
    <button v-if="selected.size && can('asset:write')" @click="showMove = true">Mover ({{ selected.size }})</button>
    <button v-if="selected.size" @click="showLabels = true">Imprimir etiquetas ({{ selected.size }})</button>
    <button v-if="can('asset:write')" @click="router.push('/import')">Importar Excel</button>
    <button v-if="can('asset:write')" class="primary" @click="showForm = true">+ Nueva herramienta</button>
  </PageHeader>

  <div class="tabs">
    <button v-for="t in tabs" :key="t.v" :class="{ on: f.status === t.v }" @click="f.status = t.v">{{ t.l }}<span v-if="counts">{{ t.v ? (counts[t.v] ?? 0) : totalAll }}</span></button>
  </div>

  <div class="toolbar">
    <label class="search"><AppIcon name="search" :size="16" /><input v-model="f.q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Buscar por código, nombre, marca o serie…" /></label>
    <CategorySelect v-model="f.categoryId" :categories="categories" mode="tree" empty-label="Todas las categorías" />
    <SearchSelect v-model="locFilter" :options="locationOpts(locations)" empty-label="Todas las ubicaciones" placeholder="Todas las ubicaciones" />
    <label class="all"><input type="checkbox" :checked="items.length > 0 && selected.size === items.length" @change="toggleAll(($event.target as HTMLInputElement).checked)" /> Seleccionar todo</label>
  </div>
  <p v-if="error" class="err">{{ error }}</p>

  <div class="list">
    <AssetCard v-for="a in items" :key="a.id" :asset="a" :selected="selected.has(a.id)" @toggle="toggle(a)" />
    <div v-if="!items.length" class="card"><EmptyState text="No hay herramientas con esos filtros." /></div>
  </div>

  <div v-if="totalPages > 1" class="pager">
    <button :disabled="f.page === 0" @click="f.page--; load()">‹ Anterior</button>
    <span class="muted">Página {{ f.page + 1 }} de {{ totalPages }}</span>
    <button :disabled="f.page + 1 >= totalPages" @click="f.page++; load()">Siguiente ›</button>
  </div>

  <AssetForm v-if="showForm" @saved="onSaved" @batch="showForm = false; load()" @close="showForm = false" />
  <MoveDialog v-if="showMove" :assets="[...selected.values()]" @close="showMove = false" @moved="moved" />
  <LabelPrint v-if="showLabels" :asset-ids="[...selected.keys()]" @close="showLabels = false" />
</template>
