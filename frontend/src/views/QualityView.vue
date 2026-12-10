<script setup lang="ts">
import { ask } from '../confirm'
import Choice from '../components/Choice.vue'
import { conditionOpts } from '../options'
const INC_STATUS = [{ value: '', label: 'Todos' }, { value: 'ABIERTO', label: 'Abiertos' }, { value: 'CERRADO', label: 'Cerrados' }]
const MAINT_STATUS = [{ value: '', label: 'Todos' }, { value: 'ABIERTA', label: 'Abiertas' }, { value: 'FINALIZADA', label: 'Finalizadas' }, { value: 'CANCELADA', label: 'Canceladas' }]
import PageHeader from '../components/PageHeader.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import { flatten, type FlatLocation } from '../locations'
import Modal from '../components/Modal.vue'
import SearchSelect from '../components/SearchSelect.vue'
import { locationOpts } from '../pickers'
import { can } from '../session'
import type { Asset, Incident, LocationNode, Maintenance, Page } from '../types'

const tab = ref<'incidents' | 'maintenance'>('incidents')
const incidents = ref<Incident[]>([])
const orders = ref<Maintenance[]>([])
const locations = ref<FlatLocation[]>([])
const status = ref('ABIERTO')
const error = ref('')
const formError = ref('')
const conditions = ['EXCELENTE', 'BUENO', 'REGULAR', 'DANADO', 'INCOMPLETO']
const fmt = (s: string | null) => (s ? new Date(s).toLocaleString('es-PE') : '—')

// búsqueda de herramienta compartida por los formularios
const q = ref('')
const found = ref<Asset[]>([])
const asset = ref<Asset | null>(null)
let timer: ReturnType<typeof setTimeout>
watch(q, () => { clearTimeout(timer); timer = setTimeout(async () => { found.value = q.value.trim().length < 2 ? [] : (await api.get<Page<Asset>>('/assets?size=6&q=' + encodeURIComponent(q.value.trim()))).items }, 250) })
const choose = (a: Asset) => { asset.value = a; q.value = ''; found.value = [] }

type Form = null | 'incident' | 'inspection' | 'maintenance'
const form = ref<Form>(null)
const f = reactive({ type: 'DANO', description: '', result: 'APTO', condition: 'BUENO', kind: 'PREVENTIVO', vendor: '' })
const evalOf = ref<Incident | null>(null)
const ev = reactive({ decision: '', condition: '', notes: '', locationId: null as number | null })
const finishOf = ref<Maintenance | null>(null)
const fin = reactive({ operational: true, condition: 'BUENO', cost: null as number | null, notes: '' })

async function load() {
  error.value = ''
  try {
    if (tab.value === 'incidents') incidents.value = (await api.get<Page<Incident>>('/incidents?size=50' + (status.value ? '&status=' + status.value : ''))).items
    else orders.value = (await api.get<Page<Maintenance>>('/maintenance?size=50' + (status.value ? '&status=' + status.value : ''))).items
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(async () => { await load(); if (can('location:read')) locations.value = flatten(await api.get<LocationNode[]>('/locations/tree')) })
watch([tab, status], () => { if (tab.value === 'maintenance' && status.value === 'ABIERTO') status.value = 'ABIERTA'; if (tab.value === 'incidents' && status.value === 'ABIERTA') status.value = 'ABIERTO'; load() })

function openForm(k: Form) { form.value = k; formError.value = ''; asset.value = null; f.description = ''; f.vendor = '' }
async function submit() {
  formError.value = ''
  if (!asset.value) { formError.value = 'Elija la herramienta'; return }
  try {
    const id = asset.value.id
    if (form.value === 'incident') await api.post('/incidents', { assetId: id, type: f.type, description: f.description })
    else if (form.value === 'inspection') await api.post('/inspections', { assetId: id, result: f.result, conditionFound: f.condition, notes: f.description || null })
    else await api.post('/maintenance', { assetId: id, kind: f.kind, description: f.description, vendor: f.vendor || null })
    form.value = null; await load()
  } catch (e) { formError.value = errorMessage(e) }
}
const decisions = (i: Incident) => (i.type === 'DANO' ? [['APTO', 'Apta: vuelve a servicio'], ['MANTENIMIENTO', 'Enviar a mantenimiento'], ['BAJA', 'Dar de baja']] : [['HALLAZGO', 'Apareció: volver a servicio'], ['BAJA', 'Dar de baja']])
const openEval = (i: Incident) => { evalOf.value = i; formError.value = ''; Object.assign(ev, { decision: '', condition: '', notes: '', locationId: null }) }
async function evaluate() {
  formError.value = ''
  try {
    await api.post(`/incidents/${evalOf.value!.id}/evaluate`, { decision: ev.decision, conditionFound: ev.condition || null, notes: ev.notes || null, locationId: ev.locationId })
    evalOf.value = null; await load()
  } catch (e) { formError.value = errorMessage(e) }
}
const openFinish = (m: Maintenance) => { finishOf.value = m; formError.value = ''; Object.assign(fin, { operational: true, condition: 'BUENO', cost: null, notes: '' }) }
async function finish() {
  formError.value = ''
  try { await api.post(`/maintenance/${finishOf.value!.id}/finish`, { operational: fin.operational, resultCondition: fin.operational ? fin.condition : null, cost: fin.cost, notes: fin.notes || null }); finishOf.value = null; await load() }
  catch (e) { formError.value = errorMessage(e) }
}
async function cancel(m: Maintenance) {
  if (!(await ask({ title: '¿Cancelar la orden de mantenimiento?', text: 'La herramienta dejará de estar en mantenimiento por esta orden.', confirmText: 'Cancelar orden', cancelText: 'Volver', danger: true }))) return
  try { await api.post(`/maintenance/${m.id}/cancel`); await load() } catch (e) { error.value = errorMessage(e) } }
</script>

<template>
  <PageHeader title="Calidad" />
  <div class="row" style="margin-bottom:1rem">
    <button :class="{ primary: tab === 'incidents' }" @click="tab = 'incidents'">Incidentes</button>
    <button :class="{ primary: tab === 'maintenance' }" @click="tab = 'maintenance'">Mantenimiento</button>
    <Choice v-model="status" :options="tab === 'incidents' ? INC_STATUS : MAINT_STATUS" />
    <span class="grow"></span>
    <button v-if="can('incident:report')" @click="openForm('incident')">Reportar daño / pérdida</button>
    <button v-if="can('inspection:write')" @click="openForm('inspection')">Registrar inspección</button>
    <button v-if="can('maintenance:write')" @click="openForm('maintenance')">Nueva orden de mantenimiento</button>
  </div>
  <p v-if="error" style="color:var(--err)">{{ error }}</p>

  <div class="tscroll" v-if="tab === 'incidents'"><table>
    <thead><tr><th>Fecha</th><th>Herramienta</th><th>Tipo</th><th>Descripción</th><th>Último custodio</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="i in incidents" :key="i.id">
        <td>{{ fmt(i.reportedAt) }}</td><td><router-link :to="'/assets/' + i.assetId">{{ i.assetCode }}</router-link> · {{ i.assetName }}</td>
        <td><span class="tag" :class="i.type === 'PERDIDA' ? 'PERDIDO' : 'FUERA_DE_SERVICIO'">{{ i.type }}</span></td><td>{{ i.description }}</td><td>{{ i.employeeName ?? '—' }}</td>
        <td>{{ i.status }}<br><small v-if="i.decision">{{ i.decision }}</small></td>
        <td><button v-if="i.status === 'ABIERTO' && can('inspection:write')" class="primary" @click="openEval(i)">Evaluar</button></td>
      </tr>
      <tr v-if="!incidents.length"><td colspan="7">Sin incidentes.</td></tr>
    </tbody>
  </table></div>
  <div class="tscroll" v-else><table>
    <thead><tr><th>Inicio</th><th>Herramienta</th><th>Tipo</th><th>Descripción</th><th>Proveedor</th><th>Estado</th><th>Costo</th><th></th></tr></thead>
    <tbody>
      <tr v-for="m in orders" :key="m.id">
        <td>{{ fmt(m.startedAt) }}</td><td><router-link :to="'/assets/' + m.assetId">{{ m.assetCode }}</router-link> · {{ m.assetName }}</td><td>{{ m.kind }}</td>
        <td>{{ m.description }}</td><td>{{ m.vendor ?? '—' }}</td><td>{{ m.status }}</td><td>{{ m.cost ?? '—' }}</td>
        <td class="actions"><template v-if="m.status === 'ABIERTA' && can('maintenance:write')"><button class="primary" @click="openFinish(m)">Finalizar</button><button class="danger" @click="cancel(m)">Cancelar</button></template></td>
      </tr>
      <tr v-if="!orders.length"><td colspan="8">Sin órdenes.</td></tr>
    </tbody>
  </table></div>

  <Modal v-if="form" :title="form === 'incident' ? 'Reportar daño o pérdida' : form === 'inspection' ? 'Registrar inspección' : 'Nueva orden de mantenimiento'" @close="form = null">
    <div class="grid2">
      <div style="grid-column:1/-1">
        <p v-if="asset"><b>{{ asset.code }}</b> · {{ asset.name }} <button class="link" @click="asset = null">cambiar</button></p>
        <template v-else>
          <input v-model="q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Buscar herramienta por código o nombre…" />
          <div v-for="a in found" :key="a.id"><button class="link" @click="choose(a)">{{ a.code }} · {{ a.name }} ({{ a.operationalStatus }})</button></div>
        </template>
      </div>
      <label v-if="form === 'incident'">Tipo <Choice v-model="f.type" :options="[{ value: 'DANO', label: 'Daño' }, { value: 'PERDIDA', label: 'Pérdida' }]" /></label>
      <label v-if="form === 'inspection'">Resultado <Choice v-model="f.result" :options="[{ value: 'APTO', label: 'Apta' }, { value: 'REQUIERE_MANTENIMIENTO', label: 'Requiere mantenimiento' }, { value: 'NO_APTO', label: 'No apta (la bloquea)' }]" /></label>
      <label v-if="form === 'inspection'">Condición encontrada <Choice v-model="f.condition" :options="conditionOpts()" /></label>
      <label v-if="form === 'maintenance'">Tipo <Choice v-model="f.kind" :options="[{ value: 'PREVENTIVO', label: 'Preventivo' }, { value: 'CORRECTIVO', label: 'Correctivo' }]" /></label>
      <label v-if="form === 'maintenance'">Proveedor / taller <input v-model="f.vendor" /></label>
      <label style="grid-column:1/-1">{{ form === 'inspection' ? 'Notas' : 'Descripción' }} <input v-model="f.description" :required="form !== 'inspection'" /></label>
    </div>
    <p v-if="formError" style="color:var(--err)">{{ formError }}</p>
    <div class="row" style="margin-top:.8rem"><button class="primary" @click="submit">Guardar</button><button @click="form = null">Cancelar</button></div>
  </Modal>

  <Modal v-if="evalOf" :title="`Evaluar ${evalOf.assetCode} (${evalOf.type})`" @close="evalOf = null">
    <p>{{ evalOf.description }}</p>
    <div class="grid2">
      <label>Decisión <Choice v-model="ev.decision" :options="[{ value: '', label: '— elegir —' }, ...decisions(evalOf).map(([value, label]) => ({ value, label }))]" /></label>
      <label>Condición encontrada <Choice v-model="ev.condition" :options="conditionOpts(undefined, { value: '', label: '— sin cambio —' })" /></label>
      <label v-if="ev.decision === 'HALLAZGO'">Dónde apareció <SearchSelect v-model="ev.locationId" :options="locationOpts(locations)" placeholder="Buscar ubicación…" /></label>
      <label style="grid-column:1/-1">Notas <input v-model="ev.notes" /></label>
    </div>
    <p v-if="formError" style="color:var(--err)">{{ formError }}</p>
    <div class="row" style="margin-top:.8rem"><button class="primary" :disabled="!ev.decision" @click="evaluate">Resolver incidente</button><button @click="evalOf = null">Cancelar</button></div>
  </Modal>

  <Modal v-if="finishOf" :title="`Finalizar mantenimiento de ${finishOf.assetCode}`" @close="finishOf = null">
    <div class="grid2">
      <label class="row"><input type="checkbox" v-model="fin.operational" /> Quedó operativa (si no, queda fuera de servicio)</label>
      <label v-if="fin.operational">Condición final <Choice v-model="fin.condition" :options="conditionOpts('DANADO')" /></label>
      <label>Costo (S/) <input type="number" min="0" step="0.01" v-model.number="fin.cost" /></label>
      <label>Notas <input v-model="fin.notes" /></label>
    </div>
    <p v-if="formError" style="color:var(--err)">{{ formError }}</p>
    <div class="row" style="margin-top:.8rem"><button class="primary" @click="finish">Finalizar</button><button @click="finishOf = null">Cancelar</button></div>
  </Modal>
</template>
