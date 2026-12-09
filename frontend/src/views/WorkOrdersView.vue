<script setup lang="ts">
import Choice from '../components/Choice.vue'
import SearchSelect from '../components/SearchSelect.vue'
import { fromRecord } from '../options'
import { loadEmployees } from '../pickers'
const fetchEmployees = loadEmployees()
import CategorySelect from '../components/CategorySelect.vue'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { can } from '../session'
import type { Asset, Category, Employee, Page, Project, WorkOrder } from '../types'

const items = ref<WorkOrder[]>([])
const projects = ref<Project[]>([])
const projectOpts = computed(() => projects.value.map(p => ({ id: p.id, label: p.code + ' · ' + p.name })))
const employees = ref<Employee[]>([])
const categories = ref<Category[]>([])
const total = ref(0)
const error = ref('')
const formError = ref('')
const f = reactive({ q: '', status: '', projectId: null as number | null, page: 0 })
const form = ref<(Partial<WorkOrder> & { name: string }) | null>(null)
const detail = ref<WorkOrder | null>(null)
const teamIds = ref<number[]>([])
const req = reactive({ q: '', found: [] as Asset[], categoryId: null as number | null, quantity: 1 })
const write = can('workorder:write'), request = can('workorder:request'), approve = can('workorder:approve')
const labels: Record<string, string> = { PLANNED: 'Planificado', IN_PROGRESS: 'En curso', SUSPENDED: 'Suspendido', FINISHED: 'Finalizado', CANCELLED: 'Cancelado' }
const next: Record<string, string[]> = { PLANNED: ['IN_PROGRESS', 'CANCELLED'], IN_PROGRESS: ['SUSPENDED', 'FINISHED', 'CANCELLED'], SUSPENDED: ['IN_PROGRESS', 'CANCELLED'], FINISHED: [], CANCELLED: [] }

async function load() {
  error.value = ''
  const p = new URLSearchParams({ page: String(f.page), size: '20' })
  if (f.q) p.set('q', f.q)
  if (f.status) p.set('status', f.status)
  if (f.projectId) p.set('projectId', String(f.projectId))
  try { const r = await api.get<Page<WorkOrder>>('/work-orders?' + p); items.value = r.items; total.value = r.total } catch (e) { error.value = errorMessage(e) }
}
onMounted(async () => {
  await load()
  projects.value = (await api.get<Page<Project>>('/projects?size=100')).items
  if (can('employee:read')) employees.value = (await api.get<Page<Employee>>('/employees?status=ACTIVE&size=100')).items
  categories.value = await api.get<Category[]>('/asset-categories')
})
watch(() => [f.status, f.projectId], () => { f.page = 0; load() })
let timer: ReturnType<typeof setTimeout>
watch(() => f.q, () => { clearTimeout(timer); timer = setTimeout(() => { f.page = 0; load() }, 250) })
watch(() => req.q, () => {
  clearTimeout(timer)
  timer = setTimeout(async () => { req.found = req.q.trim().length < 2 ? [] : (await api.get<Page<Asset>>('/assets?size=6&q=' + encodeURIComponent(req.q.trim()))).items }, 250)
})

async function open(id: number) { error.value = ''; detail.value = await api.get<WorkOrder>('/work-orders/' + id); teamIds.value = detail.value.team.map(t => t.id) }
const orNull = (s?: string | null) => (s == null || s.trim() === '' ? null : s.trim())
async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  const body = { projectId: v.projectId, name: v.name, description: orNull(v.description), scheduledFor: orNull(v.scheduledFor), leadId: v.leadId ?? null, notes: orNull(v.notes) }
  try { const r = await (v.id ? api.put<WorkOrder>(`/work-orders/${v.id}`, body) : api.post<WorkOrder>('/work-orders', body)); form.value = null; await load(); await open(r.id) } catch (e) { formError.value = errorMessage(e) }
}
async function run(fn: () => Promise<unknown>) { error.value = ''; try { await fn(); await open(detail.value!.id); await load() } catch (e) { error.value = errorMessage(e) } }
const cambiar = (s: string) => run(() => api.put(`/work-orders/${detail.value!.id}/status`, { status: s }))
const guardarEquipo = () => run(() => api.put(`/work-orders/${detail.value!.id}/team`, { employeeIds: teamIds.value }))
const pedirHerramienta = (a: Asset) => run(async () => { await api.post(`/work-orders/${detail.value!.id}/requests`, { assetId: a.id }); req.q = ''; req.found = [] })
const pedirCategoria = () => run(async () => { await api.post(`/work-orders/${detail.value!.id}/requests`, { categoryId: req.categoryId, quantity: req.quantity }); req.categoryId = null; req.quantity = 1 })
const decidir = (id: number, action: string) => run(() => api.post(`/work-order-requests/${id}/${action}`))
</script>

<template>
  <PageHeader title="Trabajos" />
  <div class="row" style="margin-bottom:1rem">
    <input v-model="f.q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Buscar por nombre o código" />
    <SearchSelect v-model="f.projectId" :options="projectOpts" empty-label="Todas las obras" placeholder="Todas las obras" />
    <Choice v-model="f.status" :options="fromRecord(labels, 'Todos los estados')" />
    <button v-if="write" class="primary" @click="form = { name: '', projectId: f.projectId ?? undefined }; formError = ''">Nuevo trabajo</button>
  </div>
  <p v-if="error && !detail" style="color:var(--err)">{{ error }}</p>
  <div class="tscroll"><table>
    <thead><tr><th>Código</th><th>Trabajo</th><th>Obra</th><th>Responsable</th><th>Estado</th><th>Herram. en uso</th></tr></thead>
    <tbody>
      <tr v-for="w in items" :key="w.id" class="clickable" @click="open(w.id)">
        <td>{{ w.code }}</td><td><button class="link">{{ w.name }}</button></td><td>{{ w.projectName }}</td><td>{{ w.leadName ?? '—' }}</td>
        <td><span class="tag">{{ labels[w.status] }}</span></td><td>{{ w.openCustodies }}</td>
      </tr>
      <tr v-if="!items.length"><td colspan="6">Sin trabajos.</td></tr>
    </tbody>
  </table></div>
  <div class="row" style="margin-top:.6rem">
    <button :disabled="f.page === 0" @click="f.page--; load()">←</button><span>{{ total }} en total · página {{ f.page + 1 }}</span>
    <button :disabled="(f.page + 1) * 20 >= total" @click="f.page++; load()">→</button>
  </div>

  <Modal v-if="form" :title="form.id ? 'Editar trabajo' : 'Nuevo trabajo'" @close="form = null">
    <form @submit.prevent="guardar" class="grid2">
      <label>Obra <SearchSelect v-model="form.projectId" :options="projectOpts" :disabled="!!form.id" placeholder="Elegir obra…" /></label>
      <label>Nombre <input v-model="form.name" required /></label>
      <label>Fecha programada <input type="date" v-model="form.scheduledFor" /></label>
      <label>Responsable <SearchSelect v-model="form.leadId" :load="fetchEmployees" :label="form.leadName ?? undefined" empty-label="—" placeholder="—" /></label>
      <label style="grid-column:1/-1">Descripción <input v-model="form.description" /></label>
      <p v-if="formError" style="color:var(--err);grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>

  <Modal v-if="detail" :title="`${detail.code} · ${detail.name}`" wide @close="detail = null">
    <p>{{ detail.projectName }} · <span class="tag">{{ labels[detail.status] }}</span> · Herramientas en uso: <b>{{ detail.openCustodies }}</b></p>
    <p v-if="detail.description"><small>{{ detail.description }}</small></p>
    <p v-if="error" style="color:var(--err)">{{ error }}</p>
    <div v-if="write" class="row" style="margin-bottom:.8rem">
      <button v-if="!['FINISHED', 'CANCELLED'].includes(detail.status)" @click="form = { ...detail }; formError = ''">Editar</button>
      <button v-for="s in next[detail.status]" :key="s" :class="{ danger: s === 'CANCELLED' }" @click="cambiar(s)">{{ labels[s] }}</button>
    </div>

    <h3>Equipo</h3>
    <div v-if="write && !['FINISHED', 'CANCELLED'].includes(detail.status)" class="row" style="margin:.4rem 0">
      <select v-model="teamIds" multiple size="5"><option v-for="e in employees" :key="e.id" :value="e.id">{{ e.fullName }}</option></select>
      <button @click="guardarEquipo">Guardar equipo</button>
    </div>
    <p v-else-if="detail.team.length">{{ detail.team.map(t => t.fullName).join(', ') }}</p>
    <p v-else><small>Sin equipo definido: se puede entregar a cualquier trabajador.</small></p>

    <h3 style="margin-top:1rem">Herramientas solicitadas</h3>
    <div class="tscroll" v-if="detail.requests.length"><table>
      <tr v-for="r in detail.requests" :key="r.id">
        <td>{{ r.assetCode ? `${r.assetCode} · ${r.assetName}` : `${r.quantity} × ${r.categoryName} (cualquiera)` }}</td>
        <td><span class="tag">{{ r.status }}</span></td>
        <td class="actions" v-if="approve">
          <button v-if="r.status === 'SOLICITADO'" class="primary" @click="decidir(r.id, 'approve')">Aprobar</button>
          <button v-if="r.status === 'SOLICITADO'" @click="decidir(r.id, 'reject')">Rechazar</button>
          <button v-if="['SOLICITADO', 'APROBADO'].includes(r.status)" class="danger" @click="decidir(r.id, 'cancel')">Cancelar</button>
        </td>
      </tr>
    </table></div>
    <p v-else><small>Aún no hay solicitudes. Lo solicitado es una reserva lógica; la entrega real se registra en "Nueva operación".</small></p>
    <div v-if="request && ['PLANNED', 'IN_PROGRESS'].includes(detail.status)" class="card" style="margin-top:.6rem">
      <div class="row"><input v-model="req.q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Pedir una herramienta concreta (código o nombre)…" /></div>
      <div v-for="a in req.found" :key="a.id" class="row"><button class="link" @click="pedirHerramienta(a)">+ {{ a.code }} · {{ a.name }}</button><StatusBadge :status="a.operationalStatus" /></div>
      <div class="row" style="margin-top:.4rem">
        <CategorySelect v-model="req.categoryId" :categories="categories" mode="tree" :empty-value="null" empty-label="…o N de una categoría" />
        <input type="number" min="1" max="50" v-model.number="req.quantity" style="max-width:90px" />
        <button :disabled="!req.categoryId" @click="pedirCategoria">Solicitar</button>
      </div>
    </div>
  </Modal>
</template>
