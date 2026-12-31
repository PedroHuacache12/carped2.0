<script setup lang="ts">
import Choice from './Choice.vue'
const MARKS = [{ value: 'QR', label: 'QR (herramientas medianas y grandes)' }, { value: 'CODE128', label: 'Código de barras (mangos angostos: alicates, destornilladores)' }, { value: 'DATAMATRIX', label: 'Data Matrix (muy pequeño, más compacto que el QR)' }]
import { onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import type { LabelTemplate } from '../types'
import Modal from './Modal.vue'

/** Etiquetas de herramientas (assetIds) o de estantes y ubicaciones (locationIds). */
const props = defineProps<{ assetIds?: number[]; locationIds?: number[] }>()
const ids = props.locationIds ?? props.assetIds ?? []
const what = props.locationIds ? (ids.length === 1 ? 'ubicación' : 'ubicaciones') : (ids.length === 1 ? 'herramienta' : 'herramientas')
const emit = defineEmits<{ close: [] }>()

const templates = ref<LabelTemplate[]>([])
const templateId = ref(0)
const copies = ref(1)
const mark = ref<'QR' | 'CODE128' | 'DATAMATRIX'>('QR')
const error = ref('')
const busy = ref(false)

onMounted(async () => {
  templates.value = await api.get<LabelTemplate[]>('/label-templates')
  templateId.value = templates.value[0]?.id ?? 0
})

async function generate() {
  error.value = ''
  busy.value = true
  try {
    const url = await api.blobUrl(props.locationIds ? '/labels/locations/pdf' : '/labels/pdf', 'POST', { [props.locationIds ? 'locationIds' : 'assetIds']: ids, templateId: templateId.value, copies: copies.value, mark: mark.value })
    window.open(url, '_blank')
    emit('close')
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal :title="`Imprimir etiquetas (${ids.length} ${what})`" @close="emit('close')">
    <p v-if="locationIds" class="muted" style="margin:0">Pegue la etiqueta en el estante: al escanearla se ve lo que contiene y se pueden mover herramientas ahí con un toque.</p>
    <label>Tamaño de etiqueta
      <Choice v-model="templateId" :options="templates.map(t => ({ value: t.id, label: t.name }))" />
    </label>
    <label>Tipo de código
      <Choice v-model="mark" :options="MARKS" />
    </label>
    <label>Copias de cada una<input v-model.number="copies" type="number" min="1" max="20" /></label>
    <p class="muted">Se abre el PDF en una pestaña nueva para imprimirlo. En hojas, las etiquetas se llenan en orden.</p>
    <p v-if="error" class="err">{{ error }}</p>
    <div class="row">
      <button class="primary" :disabled="busy || !templateId" @click="generate">Generar PDF</button>
      <button @click="emit('close')">Cancelar</button>
    </div>
  </Modal>
</template>
