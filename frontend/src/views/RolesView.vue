<script setup lang="ts">
import { ask } from '../confirm'
import { onMounted, ref } from 'vue'
import PageHeader from '../components/PageHeader.vue'
import Modal from '../components/Modal.vue'
import PermissionPicker from '../components/PermissionPicker.vue'
import { api, errorMessage } from '../api'
import type { Permission, Role } from '../types'

const roles = ref<Role[]>([])
const perms = ref<Permission[]>([])
const error = ref('')
const formError = ref('')
const form = ref<{ id: number | null; name: string; permissions: string[]; system: boolean } | null>(null)

async function load() {
  try { ;[roles.value, perms.value] = await Promise.all([api.get<Role[]>('/roles'), api.get<Permission[]>('/permissions')]) } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)

const nuevo = () => { formError.value = ''; form.value = { id: null, name: '', permissions: [], system: false } }
const ver = (r: Role) => { formError.value = ''; form.value = { id: r.id, name: r.name, permissions: [...r.permissions], system: r.system } }
const duplicar = (r: Role) => { formError.value = ''; form.value = { id: null, name: `${r.name} (copia)`, permissions: [...r.permissions], system: false } }

async function guardar() {
  const v = form.value
  if (!v) return
  formError.value = ''
  try {
    const body = { name: v.name, permissions: v.permissions }
    if (v.id) await api.put(`/roles/${v.id}`, body); else await api.post('/roles', body)
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}
async function borrar(r: Role) {
  if (!(await ask({ title: '¿Eliminar el rol?', text: `Se eliminará “${r.name}”. No se puede si hay usuarios que lo usan.`, confirmText: 'Eliminar', danger: true }))) return
  try { await api.del(`/roles/${r.id}`); await load() } catch (e) { error.value = errorMessage(e) }
}
</script>

<template>
  <PageHeader title="Roles y permisos">
    <button class="primary" @click="nuevo">+ Nuevo rol</button>
  </PageHeader>
  <p class="muted">Un rol es un grupo de permisos. Los de fábrica no se modifican; para uno propio, cree uno nuevo o duplique uno existente. Al cambiar un rol, sus usuarios deberán volver a iniciar sesión.</p>
  <p v-if="error" class="err">{{ error }}</p>
  <div class="tscroll"><table class="roles-grid">
    <thead><tr><th>Rol</th><th>Permisos</th><th>Usuarios</th><th></th></tr></thead>
    <tbody>
      <tr v-for="r in roles" :key="r.id">
        <td><b>{{ r.name }}</b><br /><span class="muted">{{ r.system ? 'De fábrica' : 'Personalizado' }}</span></td>
        <td>{{ r.permissions.length }}</td>
        <td>{{ r.userCount }}</td>
        <td class="actions">
          <button @click="ver(r)">{{ r.system ? 'Ver' : 'Editar' }}</button>
          <button @click="duplicar(r)">Duplicar</button>
          <button v-if="!r.system" class="danger" :disabled="r.userCount > 0" :title="r.userCount ? 'Está asignado a usuarios' : 'Eliminar'" @click="borrar(r)">Eliminar</button>
        </td>
      </tr>
    </tbody>
  </table></div>

  <Modal v-if="form" wide :title="form.system ? `Rol: ${form.name}` : form.id ? 'Editar rol' : 'Nuevo rol'" @close="form = null">
    <form @submit.prevent="guardar">
      <label>Nombre *<input v-model="form.name" required maxlength="80" :disabled="form.system" autofocus /></label>
      <p v-if="form.system" class="muted">Rol de fábrica: solo lectura. Use “Duplicar” para crear uno propio a partir de este.</p>
      <PermissionPicker v-model="form.permissions" :permissions="perms" :readonly="form.system" />
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row" style="margin-top:1rem">
        <button v-if="!form.system" class="primary" :disabled="!form.permissions.length || !form.name.trim()">Guardar</button>
        <button type="button" @click="form = null">{{ form.system ? 'Cerrar' : 'Cancelar' }}</button>
      </div>
    </form>
  </Modal>
</template>
