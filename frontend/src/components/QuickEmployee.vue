<script setup lang="ts">
import { ref } from 'vue'
import Modal from './Modal.vue'
import { api, errorMessage } from '../api'
import Choice from './Choice.vue'
import { DOC_OPTS, SEX_OPTS } from '../options'
import { cleanDoc, docRules } from '../documents'
import type { Employee } from '../types'

const props = defineProps<{ name?: string }>()
const emit = defineEmits<{ close: []; created: [e: Employee] }>()
const f = ref({ firstName: props.name ?? '', paternalSurname: '', maternalSurname: '', sex: null as string | null, documentType: 'DNI', documentNumber: '' })
const err = ref(''), busy = ref(false)
async function save() {
  busy.value = true; err.value = ''
  try {
    const v = f.value
    emit('created', await api.post<Employee>('/employees', { ...v, maternalSurname: v.maternalSurname.trim() || null }))
  } catch (e) { err.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <Modal title="Registrar trabajador" @close="emit('close')">
    <form class="grid2" @submit.prevent="save">
      <label>Nombres *<input v-model="f.firstName" autocapitalize="words" required maxlength="80" autofocus /></label>
      <label>Sexo *<Choice v-model="f.sex" :options="SEX_OPTS" placeholder="Seleccione…" required /></label>
      <label>Apellido paterno *<input v-model="f.paternalSurname" autocapitalize="words" required maxlength="60" /></label>
      <label>Apellido materno<input v-model="f.maternalSurname" autocapitalize="words" maxlength="60" /></label>
      <label>Tipo de documento *<Choice v-model="f.documentType" :options="DOC_OPTS" @update:model-value="f.documentNumber = ''" /></label>
      <label>N.º de documento *<input :value="f.documentNumber" required :inputmode="docRules(f.documentType).numeric ? 'numeric' : 'text'" :pattern="docRules(f.documentType).pattern" :maxlength="docRules(f.documentType).max" :title="docRules(f.documentType).hint" @input="f.documentNumber = cleanDoc(f.documentType, ($event.target as HTMLInputElement).value)" /></label>
      <p v-if="err" class="err" style="grid-column:1/-1">{{ err }}</p>
      <div class="row" style="grid-column:1/-1"><button class="primary" :disabled="busy">Guardar y elegir</button><button type="button" @click="emit('close')">Cancelar</button></div>
    </form>
    <p class="muted" style="margin:.6rem 0 0;font-size:.8rem">El resto de datos (celular, cargo, área…) se completa luego en Personal.</p>
  </Modal>
</template>
