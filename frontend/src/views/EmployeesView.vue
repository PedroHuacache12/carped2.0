<script setup lang="ts">
import { ask } from '../confirm'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { can } from '../session'
import Choice from '../components/Choice.vue'
import { DOC_OPTS, SEX_OPTS } from '../options'
import { cleanDoc, docLabel, docRules } from '../documents'
const STATUS_OPTS = [{ value: '', label: 'Todos' }, { value: 'ACTIVE', label: 'Activos' }, { value: 'INACTIVE', label: 'Inactivos' }]
import type { Employee, Page } from '../types'

const items = ref<Employee[]>([])
const total = ref(0)
const totalPages = ref(0)
const error = ref('')
const formError = ref('')
const f = reactive({ q: '', status: '', page: 0 })
const form = ref<(Partial<Employee> & { firstName: string }) | null>(null)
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

const nuevo = () => { formError.value = ''; form.value = { firstName: '', sex: null, documentType: 'DNI' } }
// El documento enmascarado no se reenvía: solo se manda si la persona con permiso lo escribe de nuevo.
const editar = (e: Employee) => { formError.value = ''; 
  // registros antiguos solo tienen nombre completo: se precarga en "Nombres" para que se separe al guardar
  form.value = { ...e, firstName: e.firstName ?? e.fullName, documentType: e.documentType ?? 'DNI', documentNumber: seeDocument ? e.documentNumber : null }
}
const digits = (ev: Event, k: 'documentNumber' | 'phone') => {
  const raw = (ev.target as HTMLInputElement).value
  form.value![k] = k === 'phone' ? raw.replace(/\D/g, '') : cleanDoc(form.value!.documentType, raw)
}
const orNull = (s?: string | null) => (s == null || s.trim() === '' ? null : s.trim())

async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  const body = { firstName: v.firstName, paternalSurname: orNull(v.paternalSurname), maternalSurname: orNull(v.maternalSurname), sex: v.sex || null, email: orNull(v.email), address: orNull(v.address), documentType: v.documentType || 'DNI', documentNumber: seeDocument || !v.id ? orNull(v.documentNumber) : null, jobTitle: orNull(v.jobTitle), area: orNull(v.area), phone: orNull(v.phone), hiredOn: orNull(v.hiredOn), notes: orNull(v.notes) }
  try {
    await (v.id ? api.put(`/employees/${v.id}`, body) : api.post('/employees', body))
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}

async function cambiarEstado(e: Employee) {
  const status = e.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  if (status === 'INACTIVE' && !(await ask({ title: '¿Dar de baja al trabajador?', text: `${e.fullName} conservará su historial, pero ya no podrá recibir herramientas.`, confirmText: 'Dar de baja', danger: true }))) return
  try { await api.put(`/employees/${e.id}/status`, { status }); await load() } catch (er) { error.value = errorMessage(er) }
}
</script>

<template>
  <PageHeader title="Personal" :subtitle="`${total} registrados`">
    <button v-if="write" class="primary" @click="nuevo">+ Nuevo trabajador</button>
  </PageHeader>
  <div class="row" style="margin-bottom:.8rem">
    <input v-model="f.q" enterkeyhint="search" autocorrect="off" spellcheck="false" autocomplete="off" placeholder="Buscar por nombre, código o documento…" />
    <Choice v-model="f.status" :options="STATUS_OPTS" />
  </div>
  <p v-if="error" class="err">{{ error }}</p>

  <div class="tscroll"><table>
    <thead><tr><th>Código</th><th>Nombre</th><th>Documento</th><th>Cargo / área</th><th>Celular</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="e in items" :key="e.id">
        <td>{{ e.code }}</td><td>{{ e.fullName }}</td><td><template v-if="e.documentNumber"><span class="muted">{{ docLabel(e.documentType) }}</span> {{ e.documentNumber }}</template><template v-else>—</template></td>
        <td>{{ [e.jobTitle, e.area].filter(Boolean).join(' · ') || '—' }}</td><td>{{ e.phone ?? '—' }}</td>
        <td><StatusBadge :status="e.status" /></td>
        <td class="actions" v-if="write"><button @click="editar(e)">Editar</button><button @click="cambiarEstado(e)">{{ e.status === 'ACTIVE' ? 'Dar de baja' : 'Reactivar' }}</button></td>
        <td v-else></td>
      </tr>
      <tr v-if="!items.length"><td colspan="7" class="muted">Sin resultados.</td></tr>
    </tbody>
  </table></div>
  <div v-if="totalPages > 1" class="pager">
    <button :disabled="f.page === 0" @click="f.page--; load()">‹ Anterior</button>
    <span class="muted">Página {{ f.page + 1 }} de {{ totalPages }}</span>
    <button :disabled="f.page + 1 >= totalPages" @click="f.page++; load()">Siguiente ›</button>
  </div>

  <Modal v-if="form" :title="form.id ? `Editar ${form.code}` : 'Nuevo trabajador'" @close="form = null">
    <form class="grid2" @submit.prevent="guardar">
      <label>Nombres *<input v-model="form.firstName" autocapitalize="words" required maxlength="80" autofocus /></label>
      <label>Sexo *<Choice v-model="form.sex" :options="SEX_OPTS" placeholder="Seleccione…" required /></label>
      <label>Apellido paterno *<input v-model="form.paternalSurname" autocapitalize="words" required maxlength="60" /></label>
      <label>Apellido materno<input v-model="form.maternalSurname" autocapitalize="words" maxlength="60" /></label>
      <label v-if="seeDocument || !form.id">Tipo de documento *<Choice v-model="form.documentType" :options="DOC_OPTS" @update:model-value="form.documentNumber = ''" /></label>
      <label v-if="seeDocument || !form.id">N.º de documento *<input :value="form.documentNumber" :required="!form.id" :inputmode="docRules(form.documentType).numeric ? 'numeric' : 'text'" :pattern="docRules(form.documentType).pattern" :maxlength="docRules(form.documentType).max" :title="docRules(form.documentType).hint" @input="digits($event, 'documentNumber')" /></label>
      <label>Celular<input :value="form.phone" inputmode="numeric" pattern="[0-9]{9}" maxlength="9" title="9 dígitos" @input="digits($event, 'phone')" /></label>
      <label>Correo<input v-model="form.email" autocapitalize="none" spellcheck="false" type="email" maxlength="150" /></label>
      <label>Dirección<input v-model="form.address" maxlength="200" /></label>
      <label>Cargo<input v-model="form.jobTitle" maxlength="100" /></label>
      <label>Área<input v-model="form.area" maxlength="100" /></label>
      <label>Fecha de ingreso<input v-model="form.hiredOn" type="date" /></label>
      <label style="grid-column:1/-1">Observaciones<input v-model="form.notes" maxlength="500" /></label>
      <p v-if="formError" class="err" style="grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
