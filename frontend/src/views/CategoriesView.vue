<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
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
  const walk = (parent: number | null, depth: number) => items.value.filter(c => c.parentId === parent).forEach(c => { out.push({ c, depth }); walk(c.id, depth + 1) })
  walk(null, 0)
  return out
})

const open = (c?: Category) => { formError.value = ''; form.value = c ? { id: c.id, name: c.name, parentId: c.parentId } : { id: null, name: '', parentId: null } }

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
  if (!confirm(`¿Desactivar la categoría “${c.name}”?`)) return
  error.value = ''
  try { await api.post(`/asset-categories/${c.id}/deactivate`); await load() } catch (e) { error.value = errorMessage(e) }
}
</script>

<template>
  <div class="row" style="margin-bottom:.8rem">
    <h2 style="margin:0;flex:1 1 auto">Categorías</h2>
    <button v-if="write" class="primary" @click="open()">+ Nueva categoría</button>
  </div>
  <p v-if="error" class="err">{{ error }}</p>
  <table>
    <thead><tr><th>Nombre</th><th></th></tr></thead>
    <tbody>
      <tr v-for="r in rows" :key="r.c.id">
        <td :style="{ paddingLeft: 0.6 + r.depth * 1.5 + 'rem' }">{{ r.depth ? '└ ' : '' }}{{ r.c.name }}</td>
        <td class="actions" v-if="write"><button @click="open(r.c)">Editar</button><button class="danger" @click="deactivate(r.c)">Desactivar</button></td>
        <td v-else></td>
      </tr>
      <tr v-if="!rows.length"><td colspan="2" class="muted">Todavía no hay categorías (ej. Herramientas eléctricas, Equipos de medición…).</td></tr>
    </tbody>
  </table>

  <Modal v-if="form" :title="form.id ? 'Editar categoría' : 'Nueva categoría'" @close="form = null">
    <form @submit.prevent="save" class="grid2" style="grid-template-columns:1fr">
      <label>Nombre *<input v-model="form.name" required maxlength="100" autofocus /></label>
      <label>Categoría padre
        <select v-model="form.parentId">
          <option :value="null">(Ninguna: categoría principal)</option>
          <option v-for="c in items.filter(x => x.id !== form!.id)" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
      </label>
      <p v-if="formError" class="err">{{ formError }}</p>
      <div class="row"><button class="primary">Guardar</button><button type="button" @click="form = null">Cancelar</button></div>
    </form>
  </Modal>
</template>
