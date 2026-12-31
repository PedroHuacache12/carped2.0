<script setup lang="ts">
import { onMounted, ref } from 'vue'
import Modal from './Modal.vue'
import SearchSelect from './SearchSelect.vue'
import QuickLocation from './QuickLocation.vue'
import { api, errorMessage, type ApiError } from '../api'
import { flatten, type FlatLocation } from '../locations'
import { locationOpts } from '../pickers'
import { can } from '../session'
import type { Asset, LocationNode } from '../types'

/** Mover una o varias herramientas a otra ubicación (un movimiento en el historial por cada una). */
const props = defineProps<{ assets: Asset[] }>()
const emit = defineEmits<{ close: []; moved: [assets: Asset[]] }>()
const locations = ref<FlatLocation[]>([])
const to = ref<number | null>(null)
const notes = ref('')
const err = ref(''), busy = ref(false)
const creating = ref<string | null>(null)
const sel = ref<InstanceType<typeof SearchSelect>>()
const load = async () => { locations.value = flatten(await api.get<LocationNode[]>('/locations/tree')) }
onMounted(load)
async function created(id: number) {
  creating.value = null; await load()
  const l = locations.value.find(x => x.id === id)
  if (l) sel.value?.pick(locationOpts([l])[0])
}
async function save() {
  if (!to.value) { err.value = 'Elija a dónde van'; return }
  busy.value = true; err.value = ''
  try {
    emit('moved', await api.post<Asset[]>('/assets/move', { assetIds: props.assets.map(a => a.id), toLocationId: to.value, notes: notes.value.trim() || null }))
  } catch (e) {
    const f = (e as ApiError).failures
    err.value = f?.length ? f.map(x => x.message).join(' · ') : errorMessage(e)
  } finally { busy.value = false }
}
const n = props.assets.length
</script>

<template>
  <Modal :title="n === 1 ? `Mover ${assets[0].code}` : `Mover ${n} herramientas`" @close="emit('close')">
    <form class="grid2" style="grid-template-columns:1fr" @submit.prevent="save">
      <p v-if="n === 1" class="muted" style="margin:0">Ahora en: {{ assets[0].locationPath ?? 'sin ubicación' }}</p>
      <label>¿A dónde van? *
        <SearchSelect ref="sel" v-model="to" :options="locationOpts(locations)" placeholder="Buscar ubicación…"
          :create-text="can('location:manage') ? 'Registrar ubicación' : undefined" @create="creating = $event" />
      </label>
      <label>Nota (opcional)<input v-model="notes" maxlength="500" placeholder="Ej. reorden del altillo" /></label>
      <p v-if="err" class="err">{{ err }}</p>
      <div class="row"><button class="primary" :disabled="busy">{{ busy ? 'Moviendo…' : 'Mover' }}</button><button type="button" @click="emit('close')">Cancelar</button></div>
    </form>
  </Modal>
  <QuickLocation v-if="creating !== null" :name="creating" :locations="locations" @close="creating = null" @created="created" />
</template>
