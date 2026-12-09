<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { api, errorMessage } from '../api'
import { flatten, type FlatLocation } from '../locations'
import type { Asset, Category, LocationNode } from '../types'
import Modal from './Modal.vue'

const props = defineProps<{ asset?: Asset }>()
const emit = defineEmits<{ saved: [asset: Asset]; close: [] }>()

const categories = ref<Category[]>([])
const locations = ref<FlatLocation[]>([])
const error = ref('')
const busy = ref(false)
const form = reactive({
  name: props.asset?.name ?? '', description: props.asset?.description ?? '', categoryId: props.asset?.categoryId ?? 0,
  brand: props.asset?.brand ?? '', model: props.asset?.model ?? '', serialNumber: props.asset?.serialNumber ?? '',
  acquiredOn: props.asset?.acquiredOn ?? '', supplier: props.asset?.supplier ?? '',
  acquisitionCost: props.asset?.acquisitionCost ?? null as number | null,
  physicalCondition: props.asset?.physicalCondition ?? 'BUENO', notes: props.asset?.notes ?? '', locationId: 0,
})

onMounted(async () => {
  categories.value = await api.get<Category[]>('/asset-categories')
  locations.value = flatten(await api.get<LocationNode[]>('/locations/tree'))
})

const orNull = (s: string) => (s.trim() === '' ? null : s.trim())

async function save() {
  error.value = ''
  busy.value = true
  const body = {
    name: form.name, description: orNull(form.description), categoryId: form.categoryId, brand: orNull(form.brand), model: orNull(form.model),
    serialNumber: orNull(form.serialNumber), acquiredOn: orNull(form.acquiredOn), supplier: orNull(form.supplier),
    acquisitionCost: form.acquisitionCost, physicalCondition: form.physicalCondition, notes: orNull(form.notes),
    locationId: form.locationId || null,
  }
  try {
    emit('saved', props.asset ? await api.put<Asset>(`/assets/${props.asset.id}`, body) : await api.post<Asset>('/assets', body))
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal :title="asset ? `Editar ${asset.code}` : 'Nueva herramienta'" wide @close="emit('close')">
    <form class="grid2" @submit.prevent="save">
      <label>Nombre *<input v-model="form.name" required maxlength="150" /></label>
      <label>Categoría *
        <select v-model="form.categoryId" required>
          <option :value="0" disabled>Elegir…</option>
          <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
      </label>
      <label>Marca<input v-model="form.brand" /></label>
      <label>Modelo<input v-model="form.model" /></label>
      <label>N.º de serie<input v-model="form.serialNumber" /></label>
      <label>Estado físico
        <select v-model="form.physicalCondition">
          <option v-for="c in ['EXCELENTE','BUENO','REGULAR','DANADO','INCOMPLETO']" :key="c">{{ c }}</option>
        </select>
      </label>
      <label>Fecha de adquisición<input v-model="form.acquiredOn" type="date" /></label>
      <label>Proveedor<input v-model="form.supplier" /></label>
      <label>Costo (S/)<input v-model.number="form.acquisitionCost" type="number" min="0" step="0.01" /></label>
      <label v-if="!asset">Ubicación inicial
        <select v-model="form.locationId">
          <option :value="0">Sin ubicación todavía</option>
          <option v-for="l in locations" :key="l.id" :value="l.id">{{ l.label }}</option>
        </select>
      </label>
      <label style="grid-column: 1 / -1">Descripción<input v-model="form.description" /></label>
      <label style="grid-column: 1 / -1">Observaciones<input v-model="form.notes" /></label>
      <p v-if="asset" class="muted" style="grid-column: 1 / -1">La ubicación no se edita aquí: cambia únicamente con un traslado registrado.</p>
      <p v-if="error" class="err" style="grid-column: 1 / -1">{{ error }}</p>
      <div class="row" style="grid-column: 1 / -1">
        <button class="primary" :disabled="busy || !form.categoryId">Guardar</button>
        <button type="button" @click="emit('close')">Cancelar</button>
      </div>
    </form>
  </Modal>
</template>
