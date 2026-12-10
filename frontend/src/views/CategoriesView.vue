<script setup lang="ts">
import { ask } from '../confirm'
import CategorySelect from '../components/CategorySelect.vue'
import { computed, nextTick, onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import AppIcon from '../components/AppIcon.vue'
import PageHeader from '../components/PageHeader.vue'
import EmptyState from '../components/EmptyState.vue'
import { can } from '../session'
import type { Category } from '../types'

const items = ref<Category[]>([])
const error = ref('')
const formError = ref('')
const form = ref<{ id: number | null; name: string; parentId: number | null } | null>(null)
const write = can('asset:write')

const load = async () => { try { items.value = await api.get<Category[]>('/asset-categories') } catch (e) { error.value = errorMessage(e) } }
onMounted(load)

/** Orden de árbol con sangría: cada categoría seguida de sus hijas. */
const rows = computed(() => {
  const out: { c: Category; depth: number }[] = []
  const walk = (parent: number | null, depth: number) => items.value.filter(c => (c.parentId ?? null) === parent).forEach(c => { out.push({ c, depth }); walk(c.id, depth + 1) })
  walk(null, 0)
  return out
})

// Alta rápida sin modal: arriba para categorías principales; "+ Subcategoría" abre una fila justo debajo de la categoría.
// Enter agrega y deja la fila abierta para cargar varias seguidas; Esc cierra.
const adding = ref<{ parentId: number | null; name: string } | null>({ parentId: null, name: '' })
const addError = ref('')
const addInput = ref<HTMLInputElement[] | HTMLInputElement | null>(null)
const focusAdd = async () => { await nextTick(); const el = addInput.value; (Array.isArray(el) ? el[0] : el)?.focus() }
const startAdd = (parentId: number | null) => { addError.value = ''; adding.value = { parentId, name: '' }; focusAdd() }
async function addNow() {
  const a = adding.value
  if (!a || !a.name.trim()) return
  addError.value = ''
  try {
    await api.post('/asset-categories', { name: a.name.trim(), parentId: a.parentId })
    a.name = ''
    await load()
    focusAdd()
  } catch (e) { addError.value = errorMessage(e) }
}

const open = (c: Category) => { formError.value = ''; form.value = { id: c.id, name: c.name, parentId: c.parentId } }

async function save() {
  const v = form.value
  if (!v) return
  formError.value = ''
  try {
    const body = { name: v.name, parentId: v.parentId }
    await (v.id ? api.put(`/asset-categories/${v.id}`, body) : api.post('/asset-categories', body))
    form.value = null
    await load()
  } catch (e) { formError.value = errorMessage(e) }
}
async function deactivate(c: Category) {
  if (!(await ask({ title: '¿Desactivar la categoría?', text: `“${c.name}” dejará de ofrecerse al registrar herramientas.`, confirmText: 'Desactivar', danger: true }))) return
  error.value = ''
  try { await api.post(`/asset-categories/${c.id}/deactivate`); await load() } catch (e) { error.value = errorMessage(e) }
}
</script>

<template>
  <PageHeader title="Categorías" subtitle="Clasifique sus herramientas, con subcategorías si lo necesita">
    <button v-if="write" class="primary" @click="startAdd(null)">+ Nueva categoría</button>
  </PageHeader>
  <p v-if="error" class="err">{{ error }}</p>

  <div class="card cats">
    <form v-if="write && adding && adding.parentId === null" class="addrow" @submit.prevent="addNow">
      <input ref="addInput" v-model="adding.name" maxlength="100" placeholder="Nombre de la categoría principal y Enter…" @keyup.esc="adding = null" />
      <button class="primary" :disabled="!adding.name.trim()">Agregar</button>
    </form>
    <p v-if="addError && adding?.parentId === null" class="err" style="padding:0 .6rem .5rem">{{ addError }}</p>

    <template v-for="r in rows" :key="r.c.id">
      <div class="crow" :style="{ paddingLeft: .8 + r.depth * 1.6 + 'rem' }">
        <span v-if="r.depth" class="elbow">└</span>
        <b :class="{ sub: r.depth }">{{ r.c.name }}</b>
        <span v-if="write" class="acts">
          <button class="add" @click="startAdd(r.c.id)"><AppIcon name="plus" :size="14" /> Subcategoría</button>
          <button class="icon-btn" title="Editar" @click="open(r.c)"><AppIcon name="edit" :size="16" /></button>
          <button class="icon-btn bad" title="Desactivar" @click="deactivate(r.c)"><AppIcon name="ban" :size="16" /></button>
        </span>
      </div>
      <template v-if="write && adding?.parentId === r.c.id">
        <form class="addrow" :style="{ marginLeft: 1.6 + (r.depth + 1) * 1.6 + 'rem' }" @submit.prevent="addNow">
          <input ref="addInput" v-model="adding.name" maxlength="100" :placeholder="`Subcategoría de “${r.c.name}” y Enter…`" @keyup.esc="adding = null" />
          <button class="primary" :disabled="!adding.name.trim()">Agregar</button>
          <button type="button" @click="adding = null">Cerrar</button>
        </form>
        <p v-if="addError" class="err" style="padding:0 .6rem .5rem">{{ addError }}</p>
      </template>
    </template>
    <EmptyState v-if="!rows.length && !adding" text="Todavía no hay categorías." />
  </div>

  <Modal v-if="form" title="Editar categoría" @close="form = null">
    <form @submit.prevent="save" class="grid2" style="grid-template-columns:1fr">
      <label>Nombre *<input v-model="form.name" required maxlength="100" autofocus /></label>
      <label>Categoría padre
        <CategorySelect v-model="form.parentId" :categories="items" mode="tree" :empty-value="null" empty-label="(Ninguna: categoría principal)" :exclude="form.id" />
      </label>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
