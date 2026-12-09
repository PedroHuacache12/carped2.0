<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import type { AppUser, Role } from '../types'

const users = ref<AppUser[]>([])
const roles = ref<Role[]>([])
const error = ref('')
const formError = ref('')
const form = ref<{ id: number | null; email: string; password: string; active: boolean; roles: string[] } | null>(null)

async function load() {
  try { ;[users.value, roles.value] = await Promise.all([api.get<AppUser[]>('/users'), api.get<Role[]>('/roles')]) } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)

const nuevo = () => { formError.value = ''; form.value = { id: null, email: '', password: '', active: true, roles: ['ALMACENERO'] } }
const editar = (u: AppUser) => { formError.value = ''; form.value = { id: u.id, email: u.email, password: '', active: u.active, roles: [...u.roles] } }
const toggleRole = (code: string) => {
  const r = form.value!.roles
  r.includes(code) ? r.splice(r.indexOf(code), 1) : r.push(code)
}

async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  try {
    if (v.id) await api.put(`/users/${v.id}`, { active: v.active, roles: v.roles, password: v.password || null })
    else await api.post('/users', { email: v.email, password: v.password, roles: v.roles })
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}
</script>

<template>
  <div class="row" style="margin-bottom:.8rem">
    <h2 style="margin:0;flex:1 1 auto">Usuarios del sistema</h2>
    <button class="primary" @click="nuevo">+ Nuevo usuario</button>
  </div>
  <p class="muted">Solo el personal administrativo tiene usuario. Los técnicos son registros en “Personal”, no cuentas.</p>
  <p v-if="error" class="err">{{ error }}</p>
  <table>
    <thead><tr><th>Correo</th><th>Roles</th><th>Estado</th><th></th></tr></thead>
    <tbody>
      <tr v-for="u in users" :key="u.id">
        <td>{{ u.email }}</td><td>{{ u.roles.join(', ') }}</td>
        <td><span class="tag" :class="u.active ? 'ACTIVE' : 'INACTIVE'">{{ u.active ? 'Activo' : 'Inactivo' }}</span></td>
        <td class="actions"><button @click="editar(u)">Editar</button></td>
      </tr>
    </tbody>
  </table>

  <Modal v-if="form" :title="form.id ? 'Editar usuario' : 'Nuevo usuario'" @close="form = null">
    <form @submit.prevent="guardar" class="grid2" style="grid-template-columns:1fr">
      <label>Correo *<input v-model="form.email" type="email" required :disabled="!!form.id" /></label>
      <label>{{ form.id ? 'Nueva contraseña (dejar vacío para no cambiarla)' : 'Contraseña * (mínimo 8 caracteres)' }}
        <input v-model="form.password" type="password" :required="!form.id" minlength="10" autocomplete="new-password" />
      </label>
      <fieldset style="border:1px solid var(--bd);border-radius:6px">
        <legend>Roles</legend>
        <label v-for="r in roles" :key="r.code" style="display:flex;gap:.5rem;align-items:center">
          <input type="checkbox" :checked="form.roles.includes(r.code)" @change="toggleRole(r.code)" />
          <span><b>{{ r.name }}</b> <span class="muted">({{ r.permissions.length }} permisos)</span></span>
        </label>
      </fieldset>
      <label v-if="form.id" style="display:flex;gap:.5rem;align-items:center"><input v-model="form.active" type="checkbox" /> Usuario activo</label>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary" :disabled="!form.roles.length">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
