<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import { flatten, type FlatLocation } from '../locations'
import { WORK_MODULE } from '../features'
import { can } from '../session'
import type { Asset, Employee, LocationNode, Operation, Page, WorkOrder } from '../types'

type Kind = 'entrega' | 'devolucion' | 'transferencia' | 'traslado'
const router = useRouter()
const route = useRoute()
const kinds: Kind[] = ['entrega', 'devolucion', 'transferencia', 'traslado']
const kind = ref<Kind>(kinds.find(k => k === route.query.kind) ?? 'entrega')
const employees = ref<Employee[]>([])
const locations = ref<FlatLocation[]>([])
const works = ref<WorkOrder[]>([])
const picked = ref<Asset[]>([])
const found = ref<Asset[]>([])
const q = ref('')
const error = ref('')
const failures = ref<{ assetCode: string; message: string }[]>([])
const busy = ref(false)
const f = reactive({
  employeeId: null as number | null, workOrderId: null as number | null, toEmployeeId: null as number | null, locationId: null as number | null,
  workKind: 'PERMANENTE', noWorkReason: '', expectedReturnAt: '', confirmNow: true, reason: '', notes: '', inTransit: false, condition: '',
})
// Misma clave mientras el formulario no se envíe con éxito: un reintento o doble clic nunca duplica la operación.
let key = crypto.randomUUID()
const tabs: [Kind, string][] = [['entrega', 'Entrega'], ['devolucion', 'Devolución'], ['transferencia', 'Transferir custodia'], ['traslado', 'Trasladar ubicación']]

onMounted(async () => {
  const [e, t] = await Promise.all([api.get<Page<Employee>>('/employees?status=ACTIVE&size=100'), api.get<LocationNode[]>('/locations/tree')])
  employees.value = e.items; locations.value = flatten(t)
  // viene del escáner: ?assets=1,2,3 precarga las herramientas
  const ids = String(route.query.assets ?? '').split(',').filter(Boolean)
  picked.value = (await Promise.all(ids.map(i => api.get<Asset>('/assets/' + i).catch(() => null)))).filter((a): a is Asset => !!a)
  if (WORK_MODULE && can('workorder:read')) {
    const [a, b] = await Promise.all([api.get<Page<WorkOrder>>('/work-orders?status=IN_PROGRESS&size=100'), api.get<Page<WorkOrder>>('/work-orders?status=PLANNED&size=100')])
    works.value = [...a.items, ...b.items]
  }
})

let timer: ReturnType<typeof setTimeout>
watch(q, () => {
  clearTimeout(timer)
  timer = setTimeout(async () => {
    if (q.value.trim().length < 2) { found.value = []; return }
    found.value = (await api.get<Page<Asset>>('/assets?size=8&q=' + encodeURIComponent(q.value.trim()))).items
  }, 250)
})
watch(kind, () => { error.value = ''; failures.value = [] })

const add = (a: Asset) => { if (!picked.value.some(p => p.id === a.id)) picked.value.push(a); q.value = ''; found.value = [] }
const remove = (id: number) => { picked.value = picked.value.filter(p => p.id !== id) }

async function enviar() {
  error.value = ''; failures.value = []
  if (!picked.value.length) { error.value = 'Agregue al menos una herramienta'; return }
  const assetIds = picked.value.map(a => a.id)
  const empty = (s: string) => (s.trim() === '' ? null : s.trim())
  busy.value = true
  try {
    let op: Operation
    if (kind.value === 'entrega') {
      if (!f.employeeId) throw new Error('Elija al trabajador')
      op = await api.operate('/operations/deliveries', {
        employeeId: f.employeeId, kind: f.workKind, workOrderId: f.workOrderId, noWorkReason: empty(f.noWorkReason), assetIds, destinationLocationId: f.locationId,
        expectedReturnAt: f.expectedReturnAt ? new Date(f.expectedReturnAt).toISOString() : null, confirmNow: f.confirmNow, notes: empty(f.notes),
      }, key)
    } else if (kind.value === 'devolucion') {
      if (!f.locationId) throw new Error('Elija a dónde regresan las herramientas')
      op = await api.operate('/operations/returns', {
        items: assetIds.map(assetId => ({ assetId, physicalCondition: empty(f.condition) })), destinationLocationId: f.locationId, notes: empty(f.notes),
      }, key)
    } else if (kind.value === 'transferencia') {
      if (!f.toEmployeeId) throw new Error('Elija quién recibe la custodia')
      if (!f.reason.trim()) throw new Error('Indique el motivo')
      op = await api.operate('/operations/custody-transfers', { assetIds, toEmployeeId: f.toEmployeeId, reason: f.reason.trim() }, key)
    } else {
      if (!f.locationId) throw new Error('Elija la ubicación de destino')
      op = await api.operate('/operations/location-transfers', { assetIds, toLocationId: f.locationId, mode: f.inTransit ? 'IN_TRANSIT' : 'DIRECT', notes: empty(f.notes) }, key)
    }
    key = crypto.randomUUID()
    router.push('/operations?open=' + op.id)
  } catch (e) {
    error.value = errorMessage(e)
    const body = (e as { failures?: typeof failures.value }).failures
    if (body) failures.value = body
  } finally { busy.value = false }
}
</script>

<template>
  <PageHeader title="Nueva operación" />
  <div class="row" style="margin-bottom:1rem">
    <button v-for="[k, label] in tabs" :key="k" :class="{ primary: kind === k }" @click="kind = k">{{ label }}</button>
  </div>

  <div class="card">
    <h3>Herramientas</h3>
    <div class="row" style="margin:.6rem 0">
      <input v-model="q" placeholder="Buscar por código (HER-000001), nombre o serie…" />
    </div>
    <div v-if="found.length" class="card" style="padding:.4rem">
      <div v-for="a in found" :key="a.id" class="row" style="padding:.25rem">
        <button class="link" @click="add(a)">+ {{ a.code }} · {{ a.name }}</button>
        <StatusBadge :status="a.operationalStatus" />
        <small>{{ a.custodianName ?? a.locationName }}</small>
      </div>
    </div>
    <table v-if="picked.length">
      <tr v-for="a in picked" :key="a.id">
        <td>{{ a.code }}</td><td>{{ a.name }}</td>
        <td><StatusBadge :status="a.operationalStatus" /> {{ a.custodianName ?? a.locationName }}</td>
        <td><button class="danger" @click="remove(a.id)">Quitar</button></td>
      </tr>
    </table>
    <p v-else><small>Aún no agregó herramientas. Puede cargar varias en un solo comprobante.</small></p>
  </div>

  <div class="card grid2">
    <label v-if="kind === 'entrega'">Trabajador
      <select v-model="f.employeeId"><option :value="null">— elegir —</option><option v-for="e in employees" :key="e.id" :value="e.id">{{ e.fullName }} ({{ e.code }})</option></select>
    </label>
    <label v-if="kind === 'transferencia'">Recibe la custodia
      <select v-model="f.toEmployeeId"><option :value="null">— elegir —</option><option v-for="e in employees" :key="e.id" :value="e.id">{{ e.fullName }} ({{ e.code }})</option></select>
    </label>
    <label v-if="kind !== 'transferencia'">{{ kind === 'devolucion' ? 'Regresan a' : kind === 'traslado' ? 'Destino' : 'Ubicación de uso (opcional)' }}
      <select v-model="f.locationId"><option :value="null">— {{ kind === 'entrega' ? 'sin cambio' : 'elegir' }} —</option><option v-for="l in locations" :key="l.id" :value="l.id">{{ l.label }}</option></select>
    </label>
    <template v-if="kind === 'entrega'">
      <label>Tipo
        <select v-model="f.workKind"><option value="PERMANENTE">Permanente (asignada a la persona)</option><option value="TEMPORAL">Temporal (préstamo)</option></select>
      </label>
      <label v-if="WORK_MODULE">Trabajo (opcional)
        <select v-model="f.workOrderId"><option :value="null">— sin trabajo —</option><option v-for="w in works" :key="w.id" :value="w.id">{{ w.code }} · {{ w.name }} ({{ w.projectName }})</option></select>
      </label>
      <label v-if="f.workKind === 'TEMPORAL' && !f.workOrderId">Motivo del préstamo <input v-model="f.noWorkReason" placeholder="Obra, tienda o motivo del préstamo" /></label>
      <label>Devolución prevista <input type="datetime-local" v-model="f.expectedReturnAt" /></label>
      <label class="row"><input type="checkbox" v-model="f.confirmNow" /> Recibido conforme (registrado por el almacenero en nombre del trabajador)</label>
    </template>
    <label v-if="kind === 'devolucion'">Estado físico al recibir (vacío = sin cambio)
      <select v-model="f.condition"><option value="">— sin cambio —</option><option>EXCELENTE</option><option>BUENO</option><option>REGULAR</option><option>DANADO</option><option>INCOMPLETO</option></select>
    </label>
    <label v-if="kind === 'transferencia'">Motivo <input v-model="f.reason" placeholder="Ej. cambio de cuadrilla" /></label>
    <label v-if="kind === 'traslado'" class="row"><input type="checkbox" v-model="f.inTransit" /> Dejar en tránsito hasta confirmar la recepción</label>
    <label v-if="kind !== 'transferencia'">Notas <input v-model="f.notes" /></label>
  </div>

  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <ul v-if="failures.length"><li v-for="x in failures" :key="x.assetCode" style="color:var(--err)">{{ x.message }}</li></ul>
  <button class="primary" :disabled="busy || !can('custody:deliver')" @click="enviar">{{ busy ? 'Registrando…' : 'Registrar y generar comprobante' }}</button>
</template>
