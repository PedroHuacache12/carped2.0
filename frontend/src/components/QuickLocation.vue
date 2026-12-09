<script setup lang="ts">
import { onMounted, ref } from 'vue'
import Modal from './Modal.vue'
import SearchSelect from './SearchSelect.vue'
import { api, errorMessage } from '../api'
import { locationOpts } from '../pickers'
import type { FlatLocation } from '../locations'
import type { LocationType } from '../types'

const props = defineProps<{ name?: string; locations: FlatLocation[] }>()
const emit = defineEmits<{ close: []; created: [id: number] }>()
const types = ref<LocationType[]>([])
const f = ref({ name: props.name ?? '', typeId: 0, parentId: null as number | null })
const err = ref(''), busy = ref(false)
onMounted(async () => {
  types.value = await api.get<LocationType[]>('/location-types')
  f.value.typeId = types.value.find(t => t.code === 'ALMACEN')?.id ?? types.value[0]?.id ?? 0
})
async function save() {
  busy.value = true; err.value = ''
  try { emit('created', (await api.post<{ id: number }>('/locations', { ...f.value, code: null })).id) } catch (e) { err.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal title="Registrar ubicación" @close="emit('close')">
    <form class="grid2" style="grid-template-columns:1fr" @submit.prevent="save">
      <label>Nombre *<input v-model="f.name" required maxlength="120" autofocus /></label>
      <label>Tipo *<SearchSelect v-model="f.typeId" :options="types.map(t => ({ id: t.id, label: t.name }))" /></label>
      <label>Dentro de<SearchSelect v-model="f.parentId" :options="locationOpts(locations)" empty-label="(Ninguna: almacén o sede principal)" /></label>
      <p v-if="err" class="err">{{ err }}</p>
      <div class="row"><button class="primary" :disabled="busy">Guardar y elegir</button><button type="button" @click="emit('close')">Cancelar</button></div>
    </form>
  </Modal>
</template>
