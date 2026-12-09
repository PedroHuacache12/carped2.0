<script setup lang="ts">
import Choice from '../components/Choice.vue'
import { DOC_OPTS, SEX_OPTS } from '../options'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { cleanDoc, DOC_TYPES, docLabel, docRules } from '../documents'
import PermissionPicker from '../components/PermissionPicker.vue'
import type { AppUser, Permission, Role } from '../types'

const users = ref<AppUser[]>([])
const roles = ref<Role[]>([])
const perms = ref<Permission[]>([])
const error = ref('')
const formError = ref('')
interface UserForm {
  id: number | null; email: string; username: string; password: string; active: boolean; roles: string[]; extraPermissions: string[]; deniedPermissions: string[]
  firstName: string; paternalSurname: string; maternalSurname: string; sex: string; documentType: string; documentNumber: string; phone: string; address: string
}
const form = ref<UserForm | null>(null)

async function load() {
  try { ;[users.value, roles.value, perms.value] = await Promise.all([api.get<AppUser[]>('/users'), api.get<Role[]>('/roles'), api.get<Permission[]>('/permissions')]) } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)

const nuevo = () => { formError.value = ''; form.value = { id: null, email: '', username: '', password: '', active: true, roles: ['ALMACENERO'], extraPermissions: [], deniedPermissions: [], firstName: '', paternalSurname: '', maternalSurname: '', sex: '', documentType: 'DNI', documentNumber: '', phone: '', address: '' } }
const editar = (u: AppUser) => {
  formError.value = ''
  form.value = { id: u.id, email: u.email, username: u.username, password: '', active: u.active, roles: [...u.roles], extraPermissions: [...u.extraPermissions], deniedPermissions: [...u.deniedPermissions], firstName: u.firstName ?? '', paternalSurname: u.paternalSurname ?? '',
    maternalSurname: u.maternalSurname ?? '', sex: u.sex ?? '', documentType: u.documentType ?? 'DNI', documentNumber: u.documentNumber ?? '', phone: u.phone ?? '', address: u.address ?? '' }
}
const digits = (e: Event, k: 'documentNumber' | 'phone') => {
  const raw = (e.target as HTMLInputElement).value
  form.value![k] = k === 'phone' ? raw.replace(/\D/g, '') : cleanDoc(form.value!.documentType, raw)
}
/** Propuesta de usuario: inicial del nombre + apellido paterno, sin tildes. Si ya existe, el sistema agrega un número. */
const suggested = computed(() => {
  const f = form.value
  if (!f || !f.firstName.trim() || !f.paternalSurname.trim()) return 'se genera solo'
  return (f.firstName.trim()[0] + f.paternalSurname).normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9._-]/g, '')
})
/** Permisos que dan los roles marcados. Lo que se marque o desmarque a mano se guarda como excepción del usuario. */
const fromRoles = computed(() => new Set(roles.value.filter(r => form.value?.roles.includes(r.code)).flatMap(r => r.permissions)))
const extras = (v: UserForm) => v.extraPermissions.filter(c => !fromRoles.value.has(c))
const denied = (v: UserForm) => v.deniedPermissions.filter(c => fromRoles.value.has(c))
const checked = computed({
  get: () => perms.value.map(p => p.code).filter(c => fromRoles.value.has(c) ? !form.value!.deniedPermissions.includes(c) : form.value!.extraPermissions.includes(c)),
  set: (now: string[]) => {
    const f = form.value!
    f.extraPermissions = perms.value.map(p => p.code).filter(c => !fromRoles.value.has(c) && now.includes(c))
    f.deniedPermissions = perms.value.map(p => p.code).filter(c => fromRoles.value.has(c) && !now.includes(c))
  },
})
const hints = computed(() => {
  const h: Record<string, string> = {}
  if (!form.value) return h
  for (const c of extras(form.value)) h[c] = '· extra'
  for (const c of denied(form.value)) h[c] = '· quitado'
  return h
})
const changes = computed(() => (form.value ? extras(form.value).length + denied(form.value).length : 0))
const resetPerms = () => { form.value!.extraPermissions = []; form.value!.deniedPermissions = [] }
const roleName = (code: string) => roles.value.find(r => r.code === code)?.name ?? code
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
    if (v.id) await api.put(`/users/${v.id}`, { extraPermissions: extras(v), deniedPermissions: denied(v), username: n(v.username), active: v.active, roles: v.roles, password: v.password || null, ...profile })
    else await api.post('/users', { extraPermissions: extras(v), username: n(v.username), email: v.email, password: v.password, roles: v.roles, ...profile })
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
  <div class="tscroll"><table class="users-table">
    <thead><tr><th>Nombre</th><th>Usuario</th><th>Correo</th><th>Documento</th><th>Celular</th><th>Roles</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="u in users" :key="u.id">
        <td><span class="who-cell"><span class="avatar">{{ (u.fullName || '?')[0].toUpperCase() }}</span><b>{{ u.fullName }}</b></span></td>
        <td>{{ u.username }}</td>
        <td>{{ u.email }}</td>
        <td><template v-if="u.documentNumber"><span class="muted">{{ docLabel(u.documentType) }}</span> {{ u.documentNumber }}</template><span v-else class="muted">—</span></td>
        <td>{{ u.phone ?? '—' }}</td>
        <td>
          <span v-for="r in u.roles" :key="r" class="tag">{{ roleName(r) }}</span>
          <span v-if="u.extraPermissions.length || u.deniedPermissions.length" class="muted" title="Tiene permisos ajustados respecto a sus roles"> · ajustado</span>
        </td>
        <td><StatusBadge :status="u.active ? 'ACTIVE' : 'INACTIVE'" /></td>
        <td class="actions"><button @click="editar(u)">Editar</button></td>
      </tr>
    </tbody>
  </table></div>

  <Modal v-if="form" wide :title="form.id ? 'Editar usuario' : 'Nuevo usuario'" @close="form = null">
    <form @submit.prevent="guardar" class="user-form">
      <section class="col grid2">
        <h4 class="sec">Datos personales</h4>
        <label>Nombres *<input v-model="form.firstName" autocapitalize="words" required maxlength="80" autofocus /></label>
        <label>Sexo *<Choice v-model="form.sex" :options="SEX_OPTS" placeholder="Seleccione…" required /></label>
        <label>Apellido paterno *<input v-model="form.paternalSurname" autocapitalize="words" required maxlength="60" /></label>
        <label>Apellido materno<input v-model="form.maternalSurname" autocapitalize="words" maxlength="60" /></label>
        <label>Tipo de documento *<Choice v-model="form.documentType" :options="DOC_OPTS" @update:model-value="form.documentNumber = ''" /></label>
        <label>N.º de documento *<input :value="form.documentNumber" required :inputmode="docRules(form.documentType).numeric ? 'numeric' : 'text'" :pattern="docRules(form.documentType).pattern" :maxlength="docRules(form.documentType).max" :title="docRules(form.documentType).hint" @input="digits($event, 'documentNumber')" /></label>
        <label>Celular<input :value="form.phone" inputmode="numeric" pattern="[0-9]{9}" maxlength="9" title="9 dígitos" @input="digits($event, 'phone')" /></label>
        <label>Dirección<input v-model="form.address" maxlength="200" /></label>
        <h4 class="sec">Acceso</h4>
        <label>Usuario<input v-model="form.username" :placeholder="suggested" pattern="[a-z0-9._-]{3,30}" maxlength="30" autocapitalize="none" title="3 a 30 caracteres: minúsculas, números, punto, guion" /></label>
        <label>Correo *<input v-model="form.email" autocapitalize="none" spellcheck="false" type="email" required :disabled="!!form.id" /></label>
        <p class="muted" style="grid-column:1/-1;margin:0">Puede ingresar con su usuario o con su correo. {{ form.id ? '' : 'Si deja el usuario vacío se genera solo; si ya existe, se agrega un número (jperez2).' }}</p>
        <label style="grid-column:1/-1">{{ form.id ? 'Nueva contraseña (dejar vacío para no cambiarla)' : 'Contraseña * (mínimo 10 caracteres)' }}
          <input v-model="form.password" type="password" :required="!form.id" minlength="10" autocomplete="new-password" />
        </label>
        <label v-if="form.id" class="role-card active-toggle" style="grid-column:1/-1"><input v-model="form.active" type="checkbox" /><span><b>Usuario activo</b><small class="muted">Si lo desactiva, no podrá ingresar y se cierran sus sesiones.</small></span></label>
      </section>

      <section class="col">
        <h4 class="sec">Roles</h4>
        <div class="role-cards">
          <label v-for="r in roles" :key="r.code" class="role-card" :class="{ on: form.roles.includes(r.code) }">
            <input type="checkbox" :checked="form.roles.includes(r.code)" @change="toggleRole(r.code)" />
            <span><b>{{ r.name }}</b><small class="muted">{{ r.permissions.length }} permisos</small></span>
          </label>
        </div>
        <h4 class="sec perm-head">
          <span>Permisos <span class="tag">{{ checked.length }} de {{ perms.length }}</span></span>
          <button v-if="changes" type="button" class="link" @click="resetPerms">Restablecer a los del rol ({{ changes }})</button>
        </h4>
        <p class="muted" style="margin:0 0 .5rem">Al elegir un rol se marcan sus permisos. Puede marcar o desmarcar cualquiera para esta persona.</p>
        <div class="perm-box"><PermissionPicker v-model="checked" :permissions="perms" :hints="hints" /></div>
      </section>

      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row form-foot"><button class="primary" :disabled="!form.roles.length">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
