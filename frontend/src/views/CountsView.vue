<script setup lang="ts">
// Conteos físicos: se elige una ubicación, se escanea lo que hay y se compara con lo registrado.
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PageHeader from '../components/PageHeader.vue'
import Modal from '../components/Modal.vue'
import SearchSelect from '../components/SearchSelect.vue'
import EmptyState from '../components/EmptyState.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage, ApiError } from '../api'
import { flatten, type FlatLocation } from '../locations'
import { locationOpts } from '../pickers'
import { can } from '../session'
import type { CountDetail, LocationNode, StockCount } from '../types'

const route = useRoute(), router = useRouter()
const counts = ref<StockCount[]>([])
const error = ref('')
const showNew = ref(false), locations = ref<FlatLocation[]>([])
const to = ref<number | null>(null), notes = ref(''), err = ref(''), busy = ref(false)
const fmt = (s: string | null) => s ? new Date(s).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' }) : ''

async function load() {
  try { counts.value = await api.get<StockCount[]>('/counts') } catch (e) { error.value = errorMessage(e) }
}
async function openNew(locationId: number | null = null) {
  to.value = locationId; notes.value = ''; err.value = ''; showNew.value = true
  if (!locations.value.length) locations.value = flatten(await api.get<LocationNode[]>('/locations/tree'))
}
/** Si ya hay un conteo abierto en esa ubicación, se continúa ese en vez de abrir otro. */
async function openExisting(locationId: number) {
  const open = await api.get<StockCount[]>(`/counts?locationId=${locationId}&status=OPEN`)
  if (open[0]) { await router.replace(`/counts/${open[0].id}`); return true }
  return false
}
async function start() {
  if (!to.value) { err.value = 'Elija la ubicación a contar'; return }
  busy.value = true; err.value = ''
  try {
    const d = await api.post<CountDetail>('/counts', { locationId: to.value, notes: notes.value.trim() || null })
    await router.push(`/counts/${d.count.id}`)
  } catch (e) {
    if (e instanceof ApiError && e.code === 'COUNT_ALREADY_OPEN' && await openExisting(to.value)) return
    err.value = errorMessage(e)
  } finally { busy.value = false }
}

onMounted(async () => {
  const loc = Number(route.query.locationId)   // desde “Contar esta ubicación”
  if (loc) {
    try { if (await openExisting(loc)) return } catch (e) { error.value = errorMessage(e) }
    if (can('asset:write')) void openNew(loc)
  }
  load()
})
</script>

<template>
  <PageHeader title="Conteos" subtitle="Compare lo que hay en un lugar con lo registrado">
    <button v-if="can('asset:write')" class="primary" @click="openNew()">+ Nuevo conteo</button>
  </PageHeader>
  <p v-if="error" class="err">{{ error }}</p>

  <div v-if="counts.length" class="tscroll"><table>
    <thead><tr><th>#</th><th>Ubicación</th><th>Estado</th><th>Encontradas</th><th>Inesperadas</th><th>Inicio</th><th>Cierre</th></tr></thead>
    <tbody>
      <tr v-for="c in counts" :key="c.id" class="link" @click="router.push(`/counts/${c.id}`)">
        <td><router-link :to="`/counts/${c.id}`">#{{ c.id }}</router-link></td>
        <td><b>{{ c.locationPath }}</b><br /><small class="muted">{{ c.locationCode }}</small></td>
        <td><StatusBadge :status="c.status === 'OPEN' ? 'ACTIVE' : 'INACTIVE'" :label="c.status === 'OPEN' ? 'Abierto' : 'Cerrado'" /></td>
        <td>{{ c.found }} de {{ c.found + c.missing }}</td>
        <td>{{ c.unexpected }}</td>
        <td>{{ fmt(c.startedAt) }}<br /><small class="muted">{{ c.startedBy }}</small></td>
        <td>{{ fmt(c.closedAt) }}<br /><small class="muted">{{ c.closedBy }}</small></td>
      </tr>
    </tbody>
  </table></div>
  <div v-else-if="!error" class="card"><EmptyState text="Aún no hay conteos. Elija una ubicación y escanee lo que encuentre en ella." /></div>

  <Modal v-if="showNew" title="Nuevo conteo" @close="showNew = false">
    <form class="grid2" style="grid-template-columns:1fr" @submit.prevent="start">
      <p class="muted" style="margin:0">Se cuenta la ubicación elegida y todo lo que está dentro de ella (altillos, estantes…).</p>
      <label>¿Qué ubicación va a contar? *
        <SearchSelect v-model="to" :options="locationOpts(locations)" placeholder="Buscar ubicación…" />
      </label>
      <label>Nota (opcional)<input v-model="notes" maxlength="500" placeholder="Ej. inventario de fin de mes" /></label>
      <p v-if="err" class="err">{{ err }}</p>
      <div class="row"><button class="primary" :disabled="busy">{{ busy ? 'Abriendo…' : 'Empezar a contar' }}</button><button type="button" @click="showNew = false">Cancelar</button></div>
    </form>
  </Modal>
</template>

<style scoped>
tr.link { cursor: pointer; }
td { vertical-align: top; }
</style>
