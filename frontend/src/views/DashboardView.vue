<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import { STATUSES, statusLabel } from '../statuses'
import type { Dashboard } from '../types'

const d = ref<Dashboard | null>(null)
const error = ref('')
onMounted(async () => { try { await api.swr<Dashboard>('/dashboard', r => { d.value = r }) } catch (e) { error.value = errorMessage(e) } })
const maxCat = computed(() => Math.max(1, ...(d.value?.byCategory.map(x => x.count) ?? [1])))
const fmt = (s: string) => new Date(s).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' })
const what = (r: Dashboard['recent'][number]) => r.type === 'MOVIMIENTO' ? `→ ${r.toLocation ?? ''}` : r.type === 'CAMBIO_ESTADO' ? `→ ${statusLabel(r.statusAfter)}` : 'Registrada'
</script>

<template>
  <PageHeader title="Resumen" subtitle="Qué hay y dónde está" />
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <template v-if="d">
    <div class="kpis">
      <div class="kpi"><span class="muted" style="font-weight:600">En inventario</span><b>{{ d.totalAssets }}</b></div>
      <router-link v-for="s in STATUSES" :key="s.value" class="kpi" :to="{ path: '/assets', query: { status: s.value } }"><StatusBadge :status="s.value" /><b>{{ d.byStatus[s.value] ?? 0 }}</b></router-link>
      <router-link class="kpi alert" :class="{ on: d.withoutLocation }" to="/reports?name=no-location">Sin ubicación<b>{{ d.withoutLocation }}</b></router-link>
    </div>
    <div class="grid2" style="align-items:start">
      <div class="card"><h3>Últimos cambios</h3>
        <p v-if="!d.recent.length"><small>Todavía no hay movimientos.</small></p>
        <div v-for="r in d.recent" :key="r.at + r.assetId + r.type" class="recent">
          <router-link :to="'/assets/' + r.assetId"><b>{{ r.assetCode }}</b> · {{ r.assetName }}</router-link>
          <span>{{ what(r) }}</span><small class="muted">{{ fmt(r.at) }}</small>
        </div>
      </div>
      <div class="card"><h3>Herramientas por categoría</h3>
        <div v-for="x in d.byCategory" :key="x.name" class="bar"><span>{{ x.name }}</span><i :style="{ width: (x.count / maxCat) * 100 + '%' }"></i><b>{{ x.count }}</b></div></div>
    </div>
  </template>
</template>

<style scoped>
.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: .8rem; margin-bottom: 1.4rem; }
.kpi .badge { justify-self: start; }
h3 { margin: 0 0 .7rem; }
.kpi { background: #fff; border: 1px solid var(--bd); border-radius: 10px; box-shadow: var(--shadow); padding: .9rem; display: grid; gap: .3rem; color: inherit; text-decoration: none; font-size: .88rem; }
.kpi b { font-size: 1.8rem; letter-spacing: -.02em; }
.alert.on { border-color: #f0c36d; background: #fff9ec; }
.recent { display: grid; grid-template-columns: 1fr auto; gap: 0 .6rem; padding: .45rem 0; border-bottom: 1px solid var(--bd); font-size: .9rem; }
.recent:last-child { border-bottom: 0; }
.recent small { grid-column: 1 / -1; }
.bar { display: grid; grid-template-columns: 110px 1fr 36px; align-items: center; gap: .5rem; font-size: .85rem; margin: .25rem 0; }
.bar i { display: block; height: 12px; background: var(--c); border-radius: 3px; min-width: 2px; }
.bar b { text-align: right; }
</style>
