<script setup lang="ts">
import { computed } from 'vue'
import { STATUSES } from '../statuses'
const props = defineProps<{ status: string; label?: string }>()
// tono: ok verde, warn ámbar, bad rojo, off gris
const OTHER: Record<string, [string, string]> = { ACTIVE: ['ok', 'Activo'], INACTIVE: ['off', 'Inactivo'] }
const m = computed<[string, string]>(() => {
  const s = STATUSES.find(x => x.value === props.status)
  return s ? [s.tone, s.label] : OTHER[props.status] ?? ['off', props.status]
})
</script>

<template><span class="badge" :class="m[0]"><i></i>{{ label ?? m[1] }}</span></template>
