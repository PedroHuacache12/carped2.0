<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { can } from '../session'
import type { Employee, Page } from '../types'

const items = ref<Employee[]>([])
const total = ref(0)
const totalPages = ref(0)
const error = ref('')
const formError = ref('')
const f = reactive({ q: '', status: '', page: 0 })
const form = ref<(Partial<Employee> & { fullName: string }) | null>(null)
const write = can('employee:write')
const seeDocument = can('employee:document:read')

async function load() {
  error.value = ''
  const p = new URLSearchParams({ page: String(f.page), size: '20' })
  if (f.q) p.set('q', f.q)
  if (f.status) p.set('status', f.status)
  try {
    const r = await api.get<Page<Employee>>('/employees?' + p)
    items.value = r.items; total.value = r.total; totalPages.value = r.totalPages
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)
watch(() => f.status, () => { f.page = 0; load() })
let timer: ReturnType<typeof setTimeout>
watch(() => f.q, () => { clearTimeout(timer); timer = setTimeout(() => { f.page = 0; load() }, 250) })

const nuevo = () => { formError.value = ''; form.value = { fullName: '' } }
// El documento enmascarado no se reenvía: solo se manda si la persona con permiso lo escribe de nuevo.
const editar = (e: Employee) => { formError.value = ''; form.value = { ...e, documentNumber: seeDocument ? e.documentNumber : null } }
const orNull = (s?: string | null) => (s == null || s.trim() === '' ? null : s.trim())

async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  const body = { fullName: v.fullName, documentNumber: seeDocument || !v.id ? orNull(v.documentNumber) : null, jobTitle: orNull(v.jobTitle), area: orNull(v.area), phone: orNull(v.phone), hiredOn: orNull(v.hiredOn), notes: orNull(v.notes) }
  try {
    await (v.id ? api.put(`/employees/${v.id}`, body) : api.post('/employees', body))
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}

async function cambiarEstado(e: Employee) {
  const status = e.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  if (status === 'INACTIVE' && !confirm(`¿Dar de baja a ${e.fullName}? Conservará su historial pero no podrá recibir herramientas.`)) return
  try { await api.put(`/employees/${e.id}/status`, { status }); await load() } catch (er) { error.value = errorMessage(er) }
}
</script>

<template>
  <div class="row" style="margin-bottom:.8rem">
    <h2 style="margin:0;flex:1 1 auto">Personal <span class="muted">({{ total }})</span></h2>
    <button v-if="write" class="primary" @click="nuevo">+ Nuevo trabajador</button>
  </div>
  <div class="row" style="margin-bottom:.8rem">
    <input v-model="f.q" placeholder="Buscar por nombre, código o documento…" />
    <select v-model="f.status"><option value="">Todos</option><option value="ACTIVE">Activos</option><option value="INACTIVE">Inactivos</option></select>
  </div>
  <p v-if="error" class="err">{{ error }}</p>

  <table>
    <thead><tr><th>Código</th><th>Nombre</th><th>Documento</th><th>Cargo / área</th><th>Teléfono</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="e in items" :key="e.id">
        <td>{{ e.code }}</td><td>{{ e.fullName }}</td><td>{{ e.documentNumber ?? '—' }}</td>
        <td>{{ [e.jobTitle, e.area].filter(Boolean).join(' · ') || '—' }}</td><td>{{ e.phone ?? '—' }}</td>
        <td><span class="tag" :class="e.status">{{ e.status === 'ACTIVE' ? 'Activo' : 'Inactivo' }}</span></td>
        <td class="actions" v-if="write"><button @click="editar(e)">Editar</button><button @click="cambiarEstado(e)">{{ e.status === 'ACTIVE' ? 'Dar de baja' : 'Reactivar' }}</button></td>
        <td v-else></td>
      </tr>
      <tr v-if="!items.length"><td colspan="7" class="muted">Sin resultados.</td></tr>
    </tbody>
  </table>
  <div v-if="totalPages > 1" class="pager">
    <button :disabled="f.page === 0" @click="f.page--; load()">‹ Anterior</button>
    <span class="muted">Página {{ f.page + 1 }} de {{ totalPages }}</span>
    <button :disabled="f.page + 1 >= totalPages" @click="f.page++; load()">Siguiente ›</button>
  </div>

  <Modal v-if="form" :title="form.id ? `Editar ${form.code}` : 'Nuevo trabajador'" @close="form = null">
    <form class="grid2" @submit.prevent="guardar">
      <label style="grid-column:1/-1">Nombre completo *<input v-model="form.fullName" required maxlength="150" /></label>
      <label v-if="seeDocument || !form.id">Documento de identidad<input v-model="form.documentNumber" maxlength="20" /></label>
      <label>Teléfono<input v-model="form.phone" maxlength="30" /></label>
      <label>Cargo<input v-model="form.jobTitle" maxlength="100" /></label>
      <label>Área<input v-model="form.area" maxlength="100" /></label>
      <label>Fecha de ingreso<input v-model="form.hiredOn" type="date" /></label>
      <label style="grid-column:1/-1">Observaciones<input v-model="form.notes" maxlength="500" /></label>
      <p v-if="formError" class="err" style="grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
