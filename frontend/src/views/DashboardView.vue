<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import { WORK_MODULE } from '../features'
import type { Dashboard } from '../types'

const d = ref<Dashboard | null>(null)
const error = ref('')
onMounted(async () => { try { await api.swr<Dashboard>('/dashboard', r => { d.value = r }) } catch (e) { error.value = errorMessage(e) } })
const max = computed(() => Math.max(1, ...(d.value?.movementsLast7Days.map(x => x.count) ?? [1])))
const maxCat = computed(() => Math.max(1, ...(d.value?.byCategory.map(x => x.count) ?? [1])))
const states: [string, string][] = [['DISPONIBLE', 'Disponibles'], ['ASIGNADO', 'Asignadas'], ['EN_MANTENIMIENTO', 'Mantenimiento'], ['FUERA_DE_SERVICIO', 'Fuera de uso'], ['PERDIDO', 'Perdidas'], ['BAJA', 'De baja']]
</script>

<template>
  <PageHeader title="Resumen" subtitle="Estado actual del inventario" />
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <template v-if="d">
    <div class="kpis states">
      <div v-for="[k, l] in states" :key="k" class="kpi"><StatusBadge :status="k" :label="l" /><b>{{ d.byStatus[k] ?? 0 }}</b></div>
      <div class="kpi"><span class="muted" style="font-weight:600">Total</span><b>{{ d.totalAssets }}</b></div>
    </div>
    <h3>Requiere atención</h3>
    <div class="kpis">
      <router-link class="kpi alert" :class="{ on: d.overdueCustodies }" to="/custodies">Devoluciones vencidas<b>{{ d.overdueCustodies }}</b></router-link>
      <router-link class="kpi alert" :class="{ on: d.pendingDeliveries }" to="/operations">Entregas por confirmar<b>{{ d.pendingDeliveries }}</b></router-link>
      <router-link class="kpi alert" :class="{ on: d.transfersInTransit }" to="/operations">Traslados en tránsito<b>{{ d.transfersInTransit }}</b></router-link>
      <router-link class="kpi alert" :class="{ on: d.openIncidents }" to="/quality">Incidentes abiertos<b>{{ d.openIncidents }}</b></router-link>
      <router-link class="kpi alert" :class="{ on: d.openMaintenance }" to="/quality">En mantenimiento<b>{{ d.openMaintenance }}</b></router-link>
      <router-link v-if="WORK_MODULE" class="kpi alert" :class="{ on: d.pendingRequests }" to="/work-orders">Solicitudes por aprobar<b>{{ d.pendingRequests }}</b></router-link>
    </div>
    <div class="grid2" style="align-items:start">
      <div class="card"><h3>Movimientos, últimos 7 días</h3>
        <div v-for="x in d.movementsLast7Days" :key="x.day" class="bar"><span>{{ x.day.slice(5) }}</span><i :style="{ width: (x.count / max) * 100 + '%' }"></i><b>{{ x.count }}</b></div></div>
      <div class="card"><h3>Herramientas por categoría</h3>
        <div v-for="x in d.byCategory" :key="x.name" class="bar"><span>{{ x.name }}</span><i :style="{ width: (x.count / maxCat) * 100 + '%' }"></i><b>{{ x.count }}</b></div></div>
      <div class="card"><h3>Quién tiene más herramientas</h3>
        <p v-if="!d.topHolders.length"><small>Nadie tiene herramientas ahora.</small></p>
        <div v-for="h in d.topHolders" :key="h.employeeId" class="row" style="justify-content:space-between"><span>{{ h.employee }}</span><b>{{ h.tools }}</b></div></div>
      <div v-if="WORK_MODULE" class="card"><h3>Trabajos</h3><p>En curso: <b>{{ d.workOrdersInProgress }}</b></p></div>
    </div>
  </template>
</template>

<style scoped>
.kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: .8rem; margin-bottom: 1.4rem; }
@media (min-width: 1150px) { .kpis.states { grid-template-columns: repeat(7, minmax(0, 1fr)); } }
.kpi .badge { justify-self: start; }
h3 { margin: 0 0 .7rem; }
.kpi { background: #fff; border: 1px solid var(--bd); border-radius: 10px; box-shadow: var(--shadow); padding: .9rem; display: grid; gap: .3rem; color: inherit; text-decoration: none; font-size: .88rem; }
.kpi b { font-size: 1.8rem; letter-spacing: -.02em; }
.alert.on { border-color: #f0c36d; background: #fff9ec; }
.bar { display: grid; grid-template-columns: 110px 1fr 36px; align-items: center; gap: .5rem; font-size: .85rem; margin: .25rem 0; }
.bar i { display: block; height: 12px; background: var(--c); border-radius: 3px; min-width: 2px; }
.bar b { text-align: right; }
</style>
