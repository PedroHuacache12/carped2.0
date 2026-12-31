<script setup lang="ts">
import { ask } from '../confirm'
import PageHeader from '../components/PageHeader.vue'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Box, ChevronRight, Printer } from 'lucide-vue-next'
import { api, errorMessage } from '../api'
import LocationItem from '../components/LocationItem.vue'
import EmptyState from '../components/EmptyState.vue'
import Modal from '../components/Modal.vue'
import StatusBadge from '../components/StatusBadge.vue'
import LabelPrint from '../components/LabelPrint.vue'
import SearchSelect, { type Opt } from '../components/SearchSelect.vue'
import { locationOpts } from '../pickers'
import { flatten } from '../locations'
import { can } from '../session'
import type { LocationNode, LocationType } from '../types'

const router = useRouter()
const tree = ref<LocationNode[]>([])
const types = ref<LocationType[]>([])
const error = ref('')
const formError = ref('')

type Dialog =
  | { kind: 'form'; id: number | null; parentId: number | null; title: string; typeId: number; code: string; name: string; levels?: number }
  | { kind: 'levels'; node: LocationNode; count: number }
  | { kind: 'move'; node: LocationNode; newParentId: number | null }
const dialog = ref<Dialog | null>(null)

const manage = can('location:manage')
const printIds = ref<number[] | null>(null)
/** Una ubicación con todo lo que contiene: imprimir un altillo saca también las etiquetas de sus estantes. */
const subtree = (n: LocationNode): number[] => [n.id, ...n.children.flatMap(subtree)]
const admin = can('settings:manage')
const tab = ref<'tree' | 'types'>('tree')
const showNewType = ref(false)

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
const typeOpts = () => types.value.map<Opt>(t => ({ id: t.id, label: t.name }))
const newTypeFrom = (name: string) => { typeName.value = name; typeError.value = ''; showNewType.value = true }
const addType = async () => {
  let created = null as LocationType | null
  await typeAction(async () => { created = await api.post<LocationType>('/location-types', { name: typeName.value }) })
  if (typeError.value) return
  showNewType.value = false
  if (created && dialog.value?.kind === 'form') dialog.value.typeId = created.id
}
const renameType = () => editing.value && typeAction(() => api.put(`/location-types/${editing.value!.id}`, { name: editing.value!.name }))
const toggleType = async (t: LocationType) => {
  if (t.active && !(await ask({ title: '¿Desactivar este tipo?', text: `“${t.name}” ya no se ofrecerá al crear ubicaciones. Las existentes no cambian.`, confirmText: 'Desactivar', danger: true }))) return
  await typeAction(() => api.post(`/location-types/${t.id}/${t.active ? 'deactivate' : 'activate'}`))
}

async function load() {
  error.value = ''
  try {
    ;[tree.value, types.value] = await Promise.all([api.get<LocationNode[]>('/locations/tree'), api.get<LocationType[]>('/location-types')])
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(() => { load(); loadTypes() })

const defaultType = () => types.value.find(t => t.code === 'LOCAL')?.id ?? types.value[0]?.id ?? 0
const open = (d: Dialog) => { formError.value = ''; dialog.value = d }

/** Lo que normalmente va dentro de cada cosa: así el tipo ya viene elegido. */
const CHILD: Record<string, string> = { LOCAL: 'PISO', PISO: 'ALMACEN', ALMACEN: 'ESTANTE', ALTILLO: 'ESTANTE', ZONA: 'ESTANTE', PATIO: 'ESTANTE', ESTANTE: 'NIVEL', NIVEL: 'CAJA' }
const typeIdOf = (code: string) => types.value.find(t => t.code === code)?.id
const addRoot = () => open({ kind: 'form', id: null, parentId: null, title: 'Nuevo local', typeId: defaultType(), code: '', name: '', levels: 0 })
const addChild = (n: LocationNode) => open({ kind: 'form', id: null, parentId: n.id, title: `Agregar dentro de “${n.name}”`, typeId: typeIdOf(CHILD[n.typeCode] ?? '') ?? defaultType(), code: '', name: '', levels: 4 })
const addLevels = (n: LocationNode) => open({ kind: 'levels', node: n, count: 3 })
/** El campo de niveles solo tiene sentido al crear estantes. */
const isShelf = (typeId: number) => types.value.find(t => t.id === typeId)?.code === 'ESTANTE'
const edit = (n: LocationNode) => open({ kind: 'form', id: n.id, parentId: n.parentId, title: `Editar “${n.name}”`, typeId: types.value.find(t => t.code === n.typeCode)?.id ?? defaultType(), code: n.code ?? '', name: n.name })
const move = (n: LocationNode) => open({ kind: 'move', node: n, newParentId: n.parentId })

async function submit() {
  const d = dialog.value
  if (!d) return
  formError.value = ''
  try {
    if (d.kind === 'form') {
      const body = { parentId: d.parentId, typeId: d.typeId, code: d.code || null, name: d.name }
      if (d.id) await api.put(`/locations/${d.id}`, body)
      else {
        const created = await api.post<LocationNode>('/locations', body)
        if (d.levels && isShelf(d.typeId)) await api.post(`/locations/${created.id}/levels`, { count: d.levels })
      }
    } else if (d.kind === 'levels') {
      await api.post(`/locations/${d.node.id}/levels`, { count: d.count })
    } else {
      await api.post(`/locations/${d.node.id}/move`, { newParentId: d.newParentId })
    }
    dialog.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}

async function deactivate(n: LocationNode) {
  if (!(await ask({ title: '¿Desactivar la ubicación?', text: `“${n.name}” debe estar vacía. Ya no se podrá elegir como destino.`, confirmText: 'Desactivar', danger: true }))) return
  try { await api.post(`/locations/${n.id}/deactivate`); await load() } catch (e) { error.value = errorMessage(e) }
}

/** Destinos válidos para mover: cualquiera menos el propio nodo y sus descendientes. */
const moveTargets = (n: LocationNode) => flatten(tree.value).filter(l => !l.path.startsWith(n.path))
</script>

<template>
  <PageHeader title="Ubicaciones" subtitle="Dónde se guarda cada herramienta">
    <button v-if="tab === 'tree' && tree.length" title="Imprimir etiquetas" @click="printIds = tree.flatMap(subtree)"><Printer :size="16" /><span class="hide-sm">Imprimir etiquetas</span></button>
    <button v-if="manage && tab === 'tree'" class="primary" @click="addRoot">+ Nuevo local</button>
    <button v-if="admin && tab === 'types'" class="primary" @click="showNewType = true">+ Nuevo tipo</button>
  </PageHeader>

  <div class="tabs">
    <button :class="{ on: tab === 'tree' }" @click="tab = 'tree'">Estructura</button>
    <button v-if="admin" :class="{ on: tab === 'types' }" @click="tab = 'types'">Tipos de ubicación<span>{{ allTypes.length }}</span></button>
  </div>
  <p v-if="error" class="err">{{ error }}</p>

  <div v-if="tab === 'tree'" class="card guide">
    <div>
      <b>Así se arma</b>
      <p class="steps">
        <span>Local</span><ChevronRight :size="14" /><span>Piso</span><ChevronRight :size="14" /><span>Almacén, altillo o zona</span><ChevronRight :size="14" /><span>Estante</span><ChevronRight :size="14" /><span>Niveles</span>
      </p>
      <small class="muted">Ej.: <i>Local principal › Sótano › Almacén de herramientas › Estante 3 › Nivel 2</i>. Use <b>+</b> en cada fila para agregar lo que va dentro.</small>
    </div>
    <button @click="router.push('/warehouse-3d')"><Box :size="16" /> Armarlo en el plano 3D</button>
  </div>

  <div v-if="tab === 'tree'" class="card tree">
    <ul>
      <LocationItem v-for="n in tree" :key="n.id" :node="n" :manage="manage" @print="printIds = subtree($event)" @levels="addLevels" @add="addChild" @edit="edit" @move="move" @deactivate="deactivate" />
    </ul>
    <EmptyState v-if="!tree.length" text="Todavía no hay ubicaciones. Cree su local con “+ Nuevo local” o ármelo tocando el suelo en el plano 3D." />
  </div>

  <template v-if="tab === 'types' && admin">
    <p class="muted" style="margin:0 0 .8rem">Los tipos describen los niveles de su estructura (local, piso, almacén, estante, nivel…). Cree los que necesite al elegir el tipo de cada ubicación.</p>
    <p v-if="typeError" class="err">{{ typeError }}</p>
    <div class="tscroll"><table>
      <thead><tr><th>Tipo</th><th>Ubicaciones en uso</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        <tr v-for="t in allTypes" :key="t.id">
          <td>
            <div v-if="editing?.id === t.id" class="row" style="flex-wrap:nowrap">
              <input v-model="editing.name" maxlength="80" @keyup.enter="renameType" /><button class="primary" @click="renameType">Guardar</button><button @click="editing = null">Cancelar</button>
            </div>
            <b v-else :class="{ muted: !t.active }">{{ t.name }}</b>
          </td>
          <td>{{ t.usedBy }}</td>
          <td><StatusBadge :status="t.active ? 'ACTIVE' : 'INACTIVE'" /></td>
          <td class="actions">
            <button @click="editing = { id: t.id, name: t.name }">Renombrar</button>
            <button :disabled="t.active && !!t.usedBy" :title="t.active && t.usedBy ? 'Hay ubicaciones que usan este tipo' : ''" @click="toggleType(t)">{{ t.active ? 'Desactivar' : 'Reactivar' }}</button>
          </td>
        </tr>
      </tbody>
    </table></div>
  </template>

  <Modal v-if="dialog?.kind === 'form'" :title="dialog.title" @close="dialog = null">
    <form class="grid2" @submit.prevent="submit">
      <label>Nombre *<input v-model="dialog.name" required maxlength="120" autofocus /></label>
      <label>Tipo *<SearchSelect v-model="dialog.typeId" :options="typeOpts()" :create-text="admin ? 'Registrar tipo' : undefined" @create="newTypeFrom" /></label>
      <label v-if="!dialog.id && isShelf(dialog.typeId)">¿Cuántos niveles tiene?
        <input v-model.number="dialog.levels" type="number" min="0" max="30" inputmode="numeric" />
        <small class="muted">Se crean “Nivel 1”, “Nivel 2”… dentro del estante (de abajo hacia arriba).</small>
      </label>
      <label>Código de la etiqueta<input v-model="dialog.code" maxlength="40" placeholder="Ej. ALT1-E03 · vacío: se asigna uno" autocapitalize="characters" autocorrect="off" spellcheck="false" /></label>
      <p v-if="formError" class="err" style="grid-column:1/-1">{{ formError }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary">Guardar</button><button type="button" @click="dialog = null">Cancelar</button></div>
    </form>
  </Modal>

  <Modal v-if="dialog?.kind === 'levels'" :title="`Agregar niveles a “${dialog.node.name}”`" @close="dialog = null">
    <form @submit.prevent="submit" class="grid2" style="grid-template-columns:1fr">
      <label>¿Cuántos niveles agregar?<input v-model.number="dialog.count" type="number" min="1" max="30" required inputmode="numeric" autofocus /></label>
      <p class="muted">Se numeran después de los que ya tiene{{ dialog.node.children.length ? ` (tiene ${dialog.node.children.length})` : '' }}. Cada nivel es una ubicación: tiene su etiqueta y en el plano 3D es una repisa.</p>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary">Agregar</button><button type="button" @click="dialog = null">Cancelar</button></div>
    </form>
  </Modal>

  <Modal v-if="dialog?.kind === 'move'" :title="`Mover “${dialog.node.name}”`" @close="dialog = null">
    <form @submit.prevent="submit" class="grid2" style="grid-template-columns:1fr">
      <label>Nuevo lugar padre
        <SearchSelect v-model="dialog.newParentId" :options="locationOpts(moveTargets(dialog.node))" empty-label="(Ninguno: queda como raíz)" placeholder="(Ninguno: queda como raíz)" />
      </label>
      <p class="muted">Se mueve con todo lo que contiene. Las herramientas no cambian de ubicación: siguen en su estante.</p>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary">Mover</button><button type="button" @click="dialog = null">Cancelar</button></div>
    </form>
  </Modal>
  <LabelPrint v-if="printIds" :location-ids="printIds" @close="printIds = null" />
  <Modal v-if="showNewType" title="Nuevo tipo de ubicación" @close="showNewType = false">
    <form @submit.prevent="addType" class="grid2" style="grid-template-columns:1fr">
      <label>Nombre *<input v-model="typeName" required maxlength="80" placeholder="Ej. Altillo, Patio, Casillero" autofocus /></label>
      <p v-if="typeError" class="err">{{ typeError }}</p>
      <div class="row"><button class="primary">Agregar</button><button type="button" @click="showNewType = false">Cancelar</button></div>
    </form>
  </Modal>
</template>

<style scoped>
.guide { display: flex; flex-wrap: wrap; gap: .8rem 1.2rem; align-items: center; justify-content: space-between; }
.guide b { font-size: .95rem; }
@media (max-width: 700px) { .hide-sm { display: none; } }
.steps { display: flex; flex-wrap: wrap; align-items: center; gap: .3rem; margin: .45rem 0 .35rem; color: var(--muted); }
.steps span { padding: .2rem .6rem; border-radius: 99px; background: var(--c-soft); color: var(--c); font-weight: 600; font-size: .85rem; }
.guide button { display: inline-flex; align-items: center; gap: .4rem; }
</style>
