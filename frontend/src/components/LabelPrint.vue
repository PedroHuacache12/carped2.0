<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, errorMessage } from '../api'
import type { LabelTemplate } from '../types'
import Modal from './Modal.vue'

const props = defineProps<{ assetIds: number[] }>()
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
    const url = await api.blobUrl('/labels/pdf', 'POST', { assetIds: props.assetIds, templateId: templateId.value, copies: copies.value, mark: mark.value })
    window.open(url, '_blank')
    emit('close')
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal :title="`Imprimir etiquetas (${assetIds.length} herramienta${assetIds.length === 1 ? '' : 's'})`" @close="emit('close')">
    <label>Tamaño de etiqueta
      <select v-model="templateId"><option v-for="t in templates" :key="t.id" :value="t.id">{{ t.name }}</option></select>
    </label>
    <label>Tipo de código
      <select v-model="mark">
        <option value="QR">QR (herramientas medianas y grandes)</option>
        <option value="CODE128">Código de barras (mangos angostos: alicates, destornilladores)</option>
        <option value="DATAMATRIX">Data Matrix (muy pequeño, más compacto que el QR)</option>
      </select>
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
