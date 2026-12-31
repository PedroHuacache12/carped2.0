<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import AppIcon from '../components/AppIcon.vue'
import AssetCard from '../components/AssetCard.vue'
import AssetForm from '../components/AssetForm.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import { can } from '../session'
import { STATUSES, statusLabel } from '../statuses'
import type { Asset, Dashboard, Page } from '../types'

const router = useRouter()
const q = ref('')
const box = ref<HTMLInputElement>()
const results = ref<Asset[] | null>(null)
const total = ref(0)
const error = ref('')
const d = ref<Dashboard | null>(null)
const showForm = ref(false)

onMounted(() => {
  box.value?.focus()
  if (can('report:read')) api.swr<Dashboard>('/dashboard', r => { d.value = r }).catch(() => undefined)
})

// Búsqueda al escribir; `seq` descarta respuestas viejas si llegan después de una más nueva
let timer: ReturnType<typeof setTimeout>, seq = 0
watch(q, v => {
  clearTimeout(timer)
  const text = v.trim()
  if (!text) { results.value = null; return }
  timer = setTimeout(async () => {
    const n = ++seq
    try {
      const r = await api.get<Page<Asset>>('/assets?' + new URLSearchParams({ q: text, size: '20' }))
      if (n === seq) { results.value = r.items; total.value = r.total; error.value = '' }
    } catch (e) { if (n === seq) error.value = errorMessage(e) }
  }, 200)
})

const fmt = (s: string) => new Date(s).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' })
const what = (r: Dashboard['recent'][number]) => r.type === 'MOVIMIENTO' ? `→ ${r.toLocation ?? ''}` : r.type === 'CAMBIO_ESTADO' ? `→ ${statusLabel(r.statusAfter)}` : 'Registrada'
</script>

<template>
  <PageHeader title="Inicio" subtitle="Busque una herramienta y vea dónde está" />

  <label class="search big"><AppIcon name="search" :size="22" />
    <input ref="box" v-model="q" type="search" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="¿Qué busca? Ej.: taladro, HER-000123, Bosch…" />
  </label>
  <p v-if="error" class="err">{{ error }}</p>

  <template v-if="results">
    <p class="muted">{{ total }} {{ total === 1 ? 'resultado' : 'resultados' }}<template v-if="total > results.length"> · se muestran {{ results.length }}, <router-link to="/assets">ver todas</router-link></template></p>
    <div class="list">
      <AssetCard v-for="a in results" :key="a.id" :asset="a" compact />
      <div v-if="!results.length" class="card muted">No se encontró “{{ q }}”. Pruebe con otra palabra o con el código de la etiqueta.</div>
    </div>
  </template>

  <template v-else>
    <div class="go">
      <router-link to="/scan"><AppIcon name="scan" :size="28" />Escanear</router-link>
      <button v-if="can('asset:write')" @click="showForm = true"><AppIcon name="plus" :size="28" />Registrar herramienta</button>
      <router-link v-if="can('location:read')" to="/locations"><AppIcon name="pin" :size="28" />Ubicaciones</router-link>
    </div>

    <template v-if="d">
      <div class="kpis">
        <router-link class="kpi" to="/assets"><span>En inventario</span><b>{{ d.totalAssets }}</b></router-link>
        <router-link v-for="s in STATUSES" :key="s.value" class="kpi" :to="{ path: '/assets', query: { status: s.value } }"><StatusBadge :status="s.value" /><b>{{ d.byStatus[s.value] ?? 0 }}</b></router-link>
        <router-link class="kpi" :class="{ alert: d.withoutLocation }" to="/reports?name=no-location"><span>Sin ubicación</span><b>{{ d.withoutLocation }}</b></router-link>
      </div>
      <div class="card"><h3>Últimos cambios</h3>
        <p v-if="!d.recent.length" class="muted">Todavía no hay movimientos.</p>
        <router-link v-for="r in d.recent" :key="r.at + r.assetId + r.type" class="recent" :to="'/assets/' + r.assetId">
          <span><b>{{ r.assetCode }}</b> · {{ r.assetName }}</span><span>{{ what(r) }}</span><small class="muted">{{ fmt(r.at) }}</small>
        </router-link>
      </div>
    </template>
  </template>

  <AssetForm v-if="showForm" @saved="a => router.push(`/assets/${a.id}`)" @batch="router.push('/assets')" @close="showForm = false" />
</template>

<style scoped>
.search.big { margin-bottom: 1rem; padding: 0 1rem; border-width: 2px; border-radius: 12px; }
.search.big input { font-size: 1.15rem; padding: .9rem 0; }
.go { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: .8rem; margin-bottom: 1.2rem; }
.go > * { display: grid; justify-items: center; gap: .5rem; padding: 1.2rem .6rem; border: 1px solid var(--bd); border-radius: 12px; background: var(--surface); box-shadow: var(--shadow); color: var(--c); font-weight: 600; font-size: 1rem; text-align: center; }
.go > *:hover { text-decoration: none; background: var(--c-soft); }
.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(110px, 1fr)); gap: .6rem; margin-bottom: 1.2rem; }
.kpi { background: var(--surface); border: 1px solid var(--bd); border-radius: 10px; padding: .6rem .7rem; display: grid; gap: .2rem; color: inherit; font-size: .8rem; }
.kpi:hover { text-decoration: none; border-color: var(--c); }
.kpi .badge { justify-self: start; } .kpi b { font-size: 1.4rem; }
.kpi.alert { border-color: #f0c36d; background: #fff9ec; }
h3 { margin: 0 0 .6rem; }
.recent { display: grid; grid-template-columns: 1fr auto; gap: 0 .6rem; padding: .55rem 0; border-bottom: 1px solid var(--bd); font-size: .9rem; color: inherit; }
.recent:hover { text-decoration: none; background: var(--bg); }
.recent:last-child { border-bottom: 0; }
.recent small { grid-column: 1 / -1; }
</style>
