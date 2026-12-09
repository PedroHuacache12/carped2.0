<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { cleanDoc, DOC_TYPES, docLabel, docRules } from '../documents'
import type { AppUser, Role } from '../types'

const users = ref<AppUser[]>([])
const roles = ref<Role[]>([])
const error = ref('')
const formError = ref('')
interface UserForm {
  id: number | null; email: string; password: string; active: boolean; roles: string[]
  firstName: string; paternalSurname: string; maternalSurname: string; sex: string; documentType: string; documentNumber: string; phone: string; address: string
}
const form = ref<UserForm | null>(null)

async function load() {
  try { ;[users.value, roles.value] = await Promise.all([api.get<AppUser[]>('/users'), api.get<Role[]>('/roles')]) } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)

const nuevo = () => { formError.value = ''; form.value = { id: null, email: '', password: '', active: true, roles: ['ALMACENERO'], firstName: '', paternalSurname: '', maternalSurname: '', sex: '', documentType: 'DNI', documentNumber: '', phone: '', address: '' } }
const editar = (u: AppUser) => {
  formError.value = ''
  form.value = { id: u.id, email: u.email, password: '', active: u.active, roles: [...u.roles], firstName: u.firstName ?? '', paternalSurname: u.paternalSurname ?? '',
    maternalSurname: u.maternalSurname ?? '', sex: u.sex ?? '', documentType: u.documentType ?? 'DNI', documentNumber: u.documentNumber ?? '', phone: u.phone ?? '', address: u.address ?? '' }
}
const digits = (e: Event, k: 'documentNumber' | 'phone') => {
  const raw = (e.target as HTMLInputElement).value
  form.value![k] = k === 'phone' ? raw.replace(/\D/g, '') : cleanDoc(form.value!.documentType, raw)
}
const toggleRole = (code: string) => {
  const r = form.value!.roles
  r.includes(code) ? r.splice(r.indexOf(code), 1) : r.push(code)
}

async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  try {
    const n = (s: string) => s.trim() || null
    const profile = { firstName: n(v.firstName), paternalSurname: n(v.paternalSurname), maternalSurname: n(v.maternalSurname), sex: n(v.sex),
      documentType: n(v.documentNumber) ? v.documentType : null, documentNumber: n(v.documentNumber), phone: n(v.phone), address: n(v.address) }
    if (v.id) await api.put(`/users/${v.id}`, { active: v.active, roles: v.roles, password: v.password || null, ...profile })
    else await api.post('/users', { email: v.email, password: v.password, roles: v.roles, ...profile })
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}
</script>

<template>
  <PageHeader title="Usuarios del sistema">
    <button class="primary" @click="nuevo">+ Nuevo usuario</button>
  </PageHeader>
  <p class="muted">Solo el personal administrativo tiene usuario. Los técnicos son registros en “Personal”, no cuentas.</p>
  <p v-if="error" class="err">{{ error }}</p>
  <table>
    <thead><tr><th>Usuario</th><th>Documento</th><th>Celular</th><th>Roles</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="u in users" :key="u.id">
        <td><b>{{ u.fullName }}</b><br v-if="u.fullName !== u.email" /><span v-if="u.fullName !== u.email" class="muted">{{ u.email }}</span></td>
        <td><template v-if="u.documentNumber"><span class="muted">{{ docLabel(u.documentType) }}</span> {{ u.documentNumber }}</template><template v-else>—</template></td><td>{{ u.phone ?? '—' }}</td><td>{{ u.roles.join(', ') }}</td>
        <td><StatusBadge :status="u.active ? 'ACTIVE' : 'INACTIVE'" /></td>
        <td class="actions"><button @click="editar(u)">Editar</button></td>
      </tr>
    </tbody>
  </table>

  <Modal v-if="form" :title="form.id ? 'Editar usuario' : 'Nuevo usuario'" @close="form = null">
    <form @submit.prevent="guardar" class="grid2">
      <label>Nombres *<input v-model="form.firstName" required maxlength="80" autofocus /></label>
      <label>Sexo *<select v-model="form.sex" required><option value="" disabled>Seleccione…</option><option value="M">Masculino</option><option value="F">Femenino</option></select></label>
      <label>Apellido paterno *<input v-model="form.paternalSurname" required maxlength="60" /></label>
      <label>Apellido materno<input v-model="form.maternalSurname" maxlength="60" /></label>
      <label>Tipo de documento *<select v-model="form.documentType" @change="form.documentNumber = ''"><option v-for="t in DOC_TYPES" :key="t.v" :value="t.v">{{ t.l }}</option></select></label>
      <label>N.º de documento *<input :value="form.documentNumber" required :inputmode="docRules(form.documentType).numeric ? 'numeric' : 'text'" :pattern="docRules(form.documentType).pattern" :maxlength="docRules(form.documentType).max" :title="docRules(form.documentType).hint" @input="digits($event, 'documentNumber')" /></label>
      <label>Celular<input :value="form.phone" inputmode="numeric" pattern="[0-9]{9}" maxlength="9" title="9 dígitos" @input="digits($event, 'phone')" /></label>
      <label style="grid-column:1/-1">Dirección<input v-model="form.address" maxlength="200" /></label>
      <label style="grid-column:1/-1">Correo (será su usuario) *<input v-model="form.email" type="email" required :disabled="!!form.id" /></label>
      <label style="grid-column:1/-1">{{ form.id ? 'Nueva contraseña (dejar vacío para no cambiarla)' : 'Contraseña * (mínimo 10 caracteres)' }}
        <input v-model="form.password" type="password" :required="!form.id" minlength="10" autocomplete="new-password" />
      </label>
      <fieldset style="grid-column:1/-1;border:1px solid var(--bd);border-radius:8px">
        <legend>Roles</legend>
        <label v-for="r in roles" :key="r.code" style="display:flex;gap:.5rem;align-items:center">
          <input type="checkbox" :checked="form.roles.includes(r.code)" @change="toggleRole(r.code)" />
          <span><b>{{ r.name }}</b> <span class="muted">({{ r.permissions.length }} permisos)</span></span>
        </label>
      </fieldset>
      <label v-if="form.id" style="grid-column:1/-1;display:flex;gap:.5rem;align-items:center"><input v-model="form.active" type="checkbox" /> Usuario activo</label>
      <p v-if="formError" class="err" style="grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary" :disabled="!form.roles.length">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
