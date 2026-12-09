<script setup lang="ts">
import Choice from '../components/Choice.vue'
import SearchSelect from '../components/SearchSelect.vue'
import { fromRecord } from '../options'
import { loadEmployees } from '../pickers'
const fetchEmployees = loadEmployees()
import PageHeader from '../components/PageHeader.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { can } from '../session'
import type { Employee, Page, Project } from '../types'

const items = ref<Project[]>([])
const employees = ref<Employee[]>([])
const total = ref(0)
const error = ref('')
const formError = ref('')
const f = reactive({ q: '', status: '', page: 0 })
const form = ref<(Partial<Project> & { name: string }) | null>(null)
const write = can('project:write')
const labels: Record<string, string> = { PLANNED: 'Planificada', IN_PROGRESS: 'En curso', SUSPENDED: 'Suspendida', FINISHED: 'Finalizada', CANCELLED: 'Cancelada' }
const next: Record<string, string[]> = { PLANNED: ['IN_PROGRESS', 'CANCELLED'], IN_PROGRESS: ['SUSPENDED', 'FINISHED', 'CANCELLED'], SUSPENDED: ['IN_PROGRESS', 'CANCELLED'], FINISHED: [], CANCELLED: [] }

async function load() {
  error.value = ''
  const p = new URLSearchParams({ page: String(f.page), size: '20' })
  if (f.q) p.set('q', f.q)
  if (f.status) p.set('status', f.status)
  try { const r = await api.get<Page<Project>>('/projects?' + p); items.value = r.items; total.value = r.total } catch (e) { error.value = errorMessage(e) }
}
onMounted(async () => { await load(); if (write) employees.value = (await api.get<Page<Employee>>('/employees?status=ACTIVE&size=100')).items })
watch(() => f.status, () => { f.page = 0; load() })
let timer: ReturnType<typeof setTimeout>
watch(() => f.q, () => { clearTimeout(timer); timer = setTimeout(() => { f.page = 0; load() }, 250) })

const orNull = (s?: string | null) => (s == null || s.trim() === '' ? null : s.trim())
async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  const body = { name: v.name, client: orNull(v.client), address: orNull(v.address), managerId: v.managerId ?? null, startsOn: orNull(v.startsOn), endsOn: orNull(v.endsOn), notes: orNull(v.notes) }
  try { await (v.id ? api.put(`/projects/${v.id}`, body) : api.post('/projects', body)); form.value = null; await load() } catch (e) { formError.value = errorMessage(e) }
}
async function cambiar(p: Project, status: string) {
  error.value = ''
  try { await api.put(`/projects/${p.id}/status`, { status }); await load() } catch (e) { error.value = errorMessage(e) }
}
</script>

<template>
  <PageHeader title="Obras" />
  <div class="row" style="margin-bottom:1rem">
    <input v-model="f.q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Buscar por nombre, código o cliente" />
    <Choice v-model="f.status" :options="fromRecord(labels, 'Todos los estados')" />
    <button v-if="write" class="primary" @click="form = { name: '' }; formError = ''">Nueva obra</button>
  </div>
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <div class="tscroll"><table>
    <thead><tr><th>Código</th><th>Obra</th><th>Cliente</th><th>Responsable</th><th>Estado</th><th>Trabajos abiertos</th><th></th></tr></thead>
    <tbody>
      <tr v-for="p in items" :key="p.id">
        <td>{{ p.code }}</td><td>{{ p.name }}<br><small>{{ p.address }}</small></td><td>{{ p.client }}</td><td>{{ p.managerName ?? '—' }}</td>
        <td><span class="tag">{{ labels[p.status] }}</span></td><td>{{ p.openWorkOrders }}</td>
        <td class="actions" v-if="write">
          <button v-if="!['FINISHED', 'CANCELLED'].includes(p.status)" @click="form = { ...p }; formError = ''">Editar</button>
          <button v-for="s in next[p.status]" :key="s" :class="{ danger: s === 'CANCELLED' }" @click="cambiar(p, s)">{{ labels[s] }}</button>
        </td><td v-else></td>
      </tr>
      <tr v-if="!items.length"><td colspan="7">Sin obras.</td></tr>
    </tbody>
  </table></div>
  <div class="row" style="margin-top:.6rem">
    <button :disabled="f.page === 0" @click="f.page--; load()">←</button><span>{{ total }} en total · página {{ f.page + 1 }}</span>
    <button :disabled="(f.page + 1) * 20 >= total" @click="f.page++; load()">→</button>
  </div>

  <Modal v-if="form" :title="form.id ? 'Editar obra' : 'Nueva obra'" @close="form = null">
    <form @submit.prevent="guardar" class="grid2">
      <label>Nombre <input v-model="form.name" required /></label>
      <label>Cliente <input v-model="form.client" /></label>
      <label>Dirección <input v-model="form.address" /></label>
      <label>Responsable <SearchSelect v-model="form.managerId" :load="fetchEmployees" :label="form.managerName ?? undefined" empty-label="—" placeholder="—" /></label>
      <label>Inicio <input type="date" v-model="form.startsOn" /></label>
      <label>Fin previsto <input type="date" v-model="form.endsOn" /></label>
      <label style="grid-column:1/-1">Notas <input v-model="form.notes" /></label>
      <p v-if="formError" style="color:var(--err);grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
