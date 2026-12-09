<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ status: string; label?: string }>()
// tono por estado: ok verde, info azul, warn ámbar, bad rojo, off gris
const MAP: Record<string, [string, string]> = {
  DISPONIBLE: ['ok', 'Disponible'], ASIGNADO: ['info', 'Asignado'], EN_MANTENIMIENTO: ['warn', 'En mantenimiento'],
  FUERA_DE_SERVICIO: ['warn', 'Fuera de servicio'], PERDIDO: ['bad', 'Perdido'], BAJA: ['off', 'De baja'],
  ACTIVE: ['ok', 'Activo'], INACTIVE: ['off', 'Inactivo'],
}
const m = computed(() => MAP[props.status] ?? ['off', props.status])
</script>

<template><span class="badge" :class="m[0]"><i></i>{{ label ?? m[1] }}</span></template>
