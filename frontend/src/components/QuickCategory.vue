<script setup lang="ts">
import { ref } from 'vue'
import Modal from './Modal.vue'
import CategorySelect from './CategorySelect.vue'
import { api, errorMessage } from '../api'
import type { Category } from '../types'

const props = defineProps<{ name?: string; categories: Category[] }>()
const emit = defineEmits<{ close: []; created: [id: number] }>()
const f = ref({ name: props.name ?? '', parentId: null as number | null })
const err = ref(''), busy = ref(false)
async function save() {
  busy.value = true; err.value = ''
  try { emit('created', (await api.post<Category>('/asset-categories', { name: f.value.name.trim(), parentId: f.value.parentId })).id) } catch (e) { err.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal title="Registrar categoría" @close="emit('close')">
    <form class="grid2" style="grid-template-columns:1fr" @submit.prevent="save">
      <label>Nombre *<input v-model="f.name" required maxlength="120" autofocus /></label>
      <label>Dentro de<CategorySelect v-model="f.parentId" :categories="categories" mode="tree" :empty-value="null" empty-label="(Ninguna: categoría principal)" /></label>
      <p v-if="err" class="err">{{ err }}</p>
      <div class="row"><button class="primary" :disabled="busy">Guardar y elegir</button><button type="button" @click="emit('close')">Cancelar</button></div>
    </form>
  </Modal>
</template>
