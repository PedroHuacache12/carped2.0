<script setup lang="ts">
import { computed, ref } from 'vue'
import Modal from './Modal.vue'
import { api, errorMessage } from '../api'
import { STATUSES } from '../statuses'
import type { Asset } from '../types'

/** Cambiar el estado de una herramienta con una nota opcional (queda en su historial). */
const props = defineProps<{ asset: Asset }>()
const emit = defineEmits<{ close: []; changed: [asset: Asset] }>()
const options = computed(() => STATUSES.filter(s => s.value !== props.asset.status))
const status = ref<string>(options.value[0].value)
const notes = ref('')
const err = ref(''), busy = ref(false)
async function save() {
  busy.value = true; err.value = ''
  try { emit('changed', await api.post<Asset>(`/assets/${props.asset.id}/status`, { status: status.value, notes: notes.value.trim() || null })) }
  catch (e) { err.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal :title="`Cambiar estado de ${asset.code}`" @close="emit('close')">
    <form class="grid2" style="grid-template-columns:1fr" @submit.prevent="save">
      <div class="opts" role="radiogroup" aria-label="Nuevo estado">
        <label v-for="s in options" :key="s.value" class="opt" :class="{ on: status === s.value }">
          <input v-model="status" type="radio" name="status" :value="s.value" /> {{ s.label }}
        </label>
      </div>
      <label>Nota (opcional)<input v-model="notes" maxlength="500" :placeholder="status === 'EN_REPARACION' ? 'Ej. enviada al taller Bosch' : 'Qué pasó'" /></label>
      <p v-if="err" class="err">{{ err }}</p>
      <div class="row"><button class="primary" :disabled="busy">{{ busy ? 'Guardando…' : 'Guardar' }}</button><button type="button" @click="emit('close')">Cancelar</button></div>
    </form>
  </Modal>
</template>

<style scoped>
.opts { display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: .5rem; }
.opt { display: flex; align-items: center; gap: .45rem; padding: .7rem .8rem; border: 1px solid var(--bd); border-radius: 10px; cursor: pointer; font-weight: 500; }
.opt.on { border-color: var(--c); background: var(--c-soft); }
.opt input { margin: 0; }
</style>
