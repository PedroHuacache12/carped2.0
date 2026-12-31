<script setup lang="ts">
// Pantalla de un estante o ubicación: a donde lleva el QR pegado en él. Qué hay aquí y cómo traer más.
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Box, ScanLine, Printer, List, ListChecks } from 'lucide-vue-next'
import PageHeader from '../components/PageHeader.vue'
import AssetCard from '../components/AssetCard.vue'
import EmptyState from '../components/EmptyState.vue'
import LabelPrint from '../components/LabelPrint.vue'
import MoveDialog from '../components/MoveDialog.vue'
import { api, errorMessage } from '../api'
import { can } from '../session'
import type { Asset, LocationDetail, Page } from '../types'

const route = useRoute()
const router = useRouter()
const loc = ref<LocationDetail | null>(null)
const items = ref<Asset[]>([]), total = ref(0)
const selected = ref(new Map<number, Asset>())
const error = ref('')
const showLabel = ref(false), showMove = ref(false)

async function load() {
  error.value = ''
  const id = route.params.id
  try {
    loc.value = await api.get<LocationDetail>(`/locations/${id}`)
    const r = await api.get<Page<Asset>>(`/assets?locationId=${id}&size=200`)
    items.value = r.items; total.value = r.total
  } catch (e) { error.value = errorMessage(e) }
}
watch(() => route.params.id, () => { selected.value = new Map(); load() }, { immediate: true })

const toggle = (a: Asset) => { const m = new Map(selected.value); if (m.has(a.id)) m.delete(a.id); else m.set(a.id, a); selected.value = m }
function moved() { showMove.value = false; selected.value = new Map(); load() }
</script>

<template>
  <PageHeader :title="loc?.name ?? 'Ubicación'" :subtitle="loc?.path">
    <button v-if="loc" @click="showLabel = true"><Printer :size="16" /> Imprimir etiqueta</button>
  </PageHeader>
  <p v-if="error" class="err">{{ error }}</p>

  <template v-if="loc">
    <div class="card head">
      <div>
        <span class="code">{{ loc.code }}</span>
        <h2>{{ loc.name }} <small class="muted">{{ loc.typeName }}</small></h2>
        <p class="muted">{{ loc.path }}</p>
      </div>
      <div class="acts">
        <button v-if="can('asset:write')" class="primary btn" @click="router.push({ path: '/scan', query: { to: loc.id } })"><ScanLine :size="18" /> Traer herramientas aquí</button>
        <button v-if="can('asset:write')" class="btn" @click="router.push({ path: '/counts', query: { locationId: loc.id } })"><ListChecks :size="18" /> Contar esta ubicación</button>
        <button class="btn" @click="router.push({ path: '/warehouse-3d', query: { locationId: loc.id } })"><Box :size="18" /> Ver en el plano 3D</button>
        <button class="btn" @click="router.push({ path: '/assets', query: { locationId: loc.id } })"><List :size="18" /> Ver en el listado</button>
      </div>
    </div>

    <div class="list-head">
      <h3>Aquí hay {{ total }} herramienta{{ total === 1 ? '' : 's' }}</h3>
      <button v-if="selected.size && can('asset:write')" class="primary" @click="showMove = true">Mover ({{ selected.size }})</button>
    </div>
    <div class="list">
      <AssetCard v-for="a in items" :key="a.id" :asset="a" :selected="selected.has(a.id)" @toggle="toggle(a)" />
    </div>
    <p v-if="total > items.length" class="muted">Se muestran {{ items.length }} de {{ total }}: use “Ver en el listado” para buscar entre todas.</p>
    <EmptyState v-if="!items.length" text="Este lugar está vacío. Toque “Traer herramientas aquí” y escanéelas." />
  </template>

  <LabelPrint v-if="showLabel && loc" :location-ids="[loc.id]" @close="showLabel = false" />
  <MoveDialog v-if="showMove" :assets="[...selected.values()]" @close="showMove = false" @moved="moved" />
</template>

<style scoped>
.head { display: flex; flex-wrap: wrap; gap: 1rem; justify-content: space-between; align-items: center; margin-bottom: 1.2rem; }
.head h2 { margin: .1rem 0; }
.head p { margin: 0; }
.code { font-family: ui-monospace, Consolas, monospace; font-weight: 700; font-size: 1.05rem; color: var(--c); }
.acts { display: flex; flex-wrap: wrap; gap: .5rem; }
.btn { display: inline-flex; align-items: center; gap: .45rem; }
.list-head { display: flex; align-items: center; justify-content: space-between; gap: .5rem; margin-bottom: .6rem; }
.list-head h3 { margin: 0; }
</style>
