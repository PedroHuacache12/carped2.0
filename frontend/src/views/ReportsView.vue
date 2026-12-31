<script setup lang="ts">
import Choice from '../components/Choice.vue'
import PageHeader from '../components/PageHeader.vue'
import { onMounted, reactive, ref } from 'vue'
import { api, errorMessage } from '../api'
import { can } from '../session'
import { useRoute } from 'vue-router'
import type { ReportInfo, ReportTable } from '../types'

const route = useRoute()
const reports = ref<ReportInfo[]>([])
const sel = ref('')
const table = ref<ReportTable | null>(null)
const error = ref('')
const f = reactive({ from: '', to: '', days: 30 })
const current = () => reports.value.find(r => r.name === sel.value)

function query(format: string) {
  const p = new URLSearchParams({ format })
  const params = current()?.params ?? []
  if (params.includes('from') && f.from) p.set('from', f.from)
  if (params.includes('to') && f.to) p.set('to', f.to)
  if (params.includes('days')) p.set('days', String(f.days))
  return `/reports/${sel.value}?${p}`
}
async function run() { error.value = ''; try { table.value = await api.get<ReportTable>(query('json')) } catch (e) { error.value = errorMessage(e) } }
async function csv() {
  try {
    const a = document.createElement('a')
    a.href = await api.blobUrl(query('csv')); a.download = sel.value + '.csv'; a.click()
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(async () => { reports.value = await api.get<ReportInfo[]>('/reports'); sel.value = reports.value.find(r => r.name === route.query.name)?.name ?? reports.value[0]?.name ?? ''; if (sel.value) run() })
const pick = () => { table.value = null; run() }
</script>

<template>
  <PageHeader title="Reportes" />
  <div class="row" style="margin-bottom:1rem">
    <Choice :model-value="sel" :options="reports.map(r => ({ value: r.name, label: r.title }))" @update:model-value="sel = String($event); pick()" />
    <template v-if="current()?.params.includes('from')"><label>Desde <input type="date" v-model="f.from" /></label><label>Hasta <input type="date" v-model="f.to" /></label></template>
    <label v-if="current()?.params.includes('days')">Días sin movimiento <input type="number" min="0" v-model.number="f.days" /></label>
    <button class="primary" @click="run">Ver</button>
    <button v-if="can('report:read')" @click="csv">Descargar CSV (Excel)</button>
  </div>
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <div v-if="table" style="overflow-x:auto">
    <p><small>{{ table.rows.length }} filas</small></p>
    <div class="tscroll"><table>
      <thead><tr><th v-for="c in table.columns" :key="c">{{ c }}</th></tr></thead>
      <tbody>
        <tr v-for="(row, i) in table.rows" :key="i"><td v-for="(v, j) in row" :key="j">{{ v ?? '—' }}</td></tr>
        <tr v-if="!table.rows.length"><td :colspan="table.columns.length">Sin resultados.</td></tr>
      </tbody>
    </table></div>
  </div>
</template>
