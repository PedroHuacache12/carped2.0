<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import LocationItem from '../components/LocationItem.vue'
import Modal from '../components/Modal.vue'
import { flatten } from '../locations'
import { can } from '../session'
import type { LocationNode, LocationType } from '../types'

const tree = ref<LocationNode[]>([])
const types = ref<LocationType[]>([])
const error = ref('')
const formError = ref('')

type Dialog =
  | { kind: 'form'; id: number | null; parentId: number | null; title: string; typeId: number; code: string; name: string }
  | { kind: 'move'; node: LocationNode; newParentId: number | null }
const dialog = ref<Dialog | null>(null)

const manage = can('location:manage')
const admin = can('settings:manage')

// --- Tipos de ubicación (cada empresa define los suyos) ---
const allTypes = ref<LocationType[]>([])
const typeName = ref('')
const typeError = ref('')
const editing = ref<{ id: number; name: string } | null>(null)

async function loadTypes() {
  if (!admin) return
  try { allTypes.value = await api.get<LocationType[]>('/location-types/all') } catch (e) { typeError.value = errorMessage(e) }
}
async function typeAction(fn: () => Promise<unknown>) {
  typeError.value = ''
  try { await fn(); editing.value = null; typeName.value = ''; await Promise.all([load(), loadTypes()]) } catch (e) { typeError.value = errorMessage(e) }
}
const addType = () => typeAction(() => api.post('/location-types', { name: typeName.value }))
const renameType = () => editing.value && typeAction(() => api.put(`/location-types/${editing.value!.id}`, { name: editing.value!.name }))
const toggleType = (t: LocationType) => typeAction(() => api.post(`/location-types/${t.id}/${t.active ? 'deactivate' : 'activate'}`))

async function load() {
  error.value = ''
  try {
    ;[tree.value, types.value] = await Promise.all([api.get<LocationNode[]>('/locations/tree'), api.get<LocationType[]>('/location-types')])
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(() => { load(); loadTypes() })

const defaultType = () => types.value.find(t => t.code === 'ALMACEN')?.id ?? types.value[0]?.id ?? 0
const open = (d: Dialog) => { formError.value = ''; dialog.value = d }

const addRoot = () => open({ kind: 'form', id: null, parentId: null, title: 'Nuevo almacén o sede', typeId: defaultType(), code: '', name: '' })
const addChild = (n: LocationNode) => open({ kind: 'form', id: null, parentId: n.id, title: `Nueva ubicación dentro de “${n.name}”`, typeId: defaultType(), code: '', name: '' })
const edit = (n: LocationNode) => open({ kind: 'form', id: n.id, parentId: n.parentId, title: `Editar “${n.name}”`, typeId: types.value.find(t => t.code === n.typeCode)?.id ?? defaultType(), code: n.code ?? '', name: n.name })
const move = (n: LocationNode) => open({ kind: 'move', node: n, newParentId: n.parentId })

async function submit() {
  const d = dialog.value
  if (!d) return
  formError.value = ''
  try {
    if (d.kind === 'form') {
      const body = { parentId: d.parentId, typeId: d.typeId, code: d.code || null, name: d.name }
      await (d.id ? api.put(`/locations/${d.id}`, body) : api.post('/locations', body))
    } else {
      await api.post(`/locations/${d.node.id}/move`, { newParentId: d.newParentId })
    }
    dialog.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}

async function deactivate(n: LocationNode) {
  if (!confirm(`¿Desactivar “${n.name}”? Debe estar vacía.`)) return
  try { await api.post(`/locations/${n.id}/deactivate`); await load() } catch (e) { error.value = errorMessage(e) }
}

/** Destinos válidos para mover: cualquiera menos el propio nodo y sus descendientes. */
const moveTargets = (n: LocationNode) => flatten(tree.value).filter(l => !l.path.startsWith(n.path))
</script>

<template>
  <div class="row" style="margin-bottom:.8rem">
    <h2 style="margin:0;flex:1 1 auto">Ubicaciones físicas</h2>
    <button v-if="manage" class="primary" @click="addRoot">+ Nuevo almacén o sede</button>
  </div>
  <p class="muted">Cada almacén tiene su propia estructura: puede contener altillos, cuartos, patios, estantes, niveles, casilleros… sin niveles fijos.</p>
  <p v-if="error" class="err">{{ error }}</p>

  <div class="card tree">
    <ul>
      <LocationItem v-for="n in tree" :key="n.id" :node="n" :manage="manage" @add="addChild" @edit="edit" @move="move" @deactivate="deactivate" />
    </ul>
    <p v-if="!tree.length" class="muted">Todavía no hay ubicaciones. Empiece creando un almacén.</p>
  </div>

  <div v-if="admin" class="card" style="margin-top:1rem">
    <h3 style="margin-top:0">Tipos de ubicación</h3>
    <p class="muted">Los tipos describen la estructura real de su empresa (almacén, altillo, estante, casillero, patio…). Cree los que necesite; el sistema no asume niveles fijos.</p>
    <p v-if="typeError" class="err">{{ typeError }}</p>
    <ul style="list-style:none;padding:0;margin:0">
      <li v-for="t in allTypes" :key="t.id" class="row" style="padding:.25rem 0;border-top:1px solid #eee">
        <template v-if="editing?.id === t.id">
          <input v-model="editing.name" maxlength="80" style="flex:1 1 auto" @keyup.enter="renameType" />
          <button class="primary" @click="renameType">Guardar</button>
          <button @click="editing = null">Cancelar</button>
        </template>
        <template v-else>
          <span style="flex:1 1 auto" :class="{ muted: !t.active }">{{ t.name }} <small class="muted">· {{ t.usedBy }} en uso{{ t.active ? '' : ' · inactivo' }}</small></span>
          <button @click="editing = { id: t.id, name: t.name }">Renombrar</button>
          <button :disabled="t.active && !!t.usedBy" :title="t.active && t.usedBy ? 'Hay ubicaciones que usan este tipo' : ''" @click="toggleType(t)">{{ t.active ? 'Desactivar' : 'Reactivar' }}</button>
        </template>
      </li>
    </ul>
    <form class="row" style="margin-top:.6rem" @submit.prevent="addType">
      <input v-model="typeName" required maxlength="80" placeholder="Nuevo tipo (ej. Altillo)" style="flex:1 1 auto" />
      <button class="primary">+ Agregar tipo</button>
    </form>
  </div>

  <Modal v-if="dialog?.kind === 'form'" :title="dialog.title" @close="dialog = null">
    <form class="grid2" @submit.prevent="submit">
      <label>Nombre *<input v-model="dialog.name" required maxlength="120" autofocus /></label>
      <label>Tipo *<select v-model="dialog.typeId"><option v-for="t in types" :key="t.id" :value="t.id">{{ t.name }}</option></select></label>
      <label>Código (opcional)<input v-model="dialog.code" maxlength="40" /></label>
      <p v-if="formError" class="err" style="grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="dialog = null">Cancelar</button></div>
    </form>
  </Modal>

  <Modal v-if="dialog?.kind === 'move'" :title="`Mover “${dialog.node.name}”`" @close="dialog = null">
    <form @submit.prevent="submit" class="grid2" style="grid-template-columns:1fr">
      <label>Nuevo lugar padre
        <select v-model="dialog.newParentId">
          <option :value="null">(Ninguno: queda como raíz)</option>
          <option v-for="l in moveTargets(dialog.node)" :key="l.id" :value="l.id">{{ l.label }}</option>
        </select>
      </label>
      <p class="muted">Se mueve con todo lo que contiene. Las herramientas no cambian de ubicación: siguen en su estante.</p>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary">Mover</button><button type="button" @click="dialog = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
