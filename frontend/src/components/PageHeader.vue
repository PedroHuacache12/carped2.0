<script setup lang="ts">
import { onBeforeUnmount, watchEffect } from 'vue'
import { pageHead } from '../pageHead'

// El título y las acciones viven en la barra superior (App.vue); aquí solo se declaran.
const props = defineProps<{ title: string; subtitle?: string }>()
watchEffect(() => { pageHead.title = props.title; pageHead.subtitle = props.subtitle ?? '' })
onBeforeUnmount(() => { pageHead.title = ''; pageHead.subtitle = '' })
</script>

<template><Teleport to="#top-actions" defer><slot /></Teleport></template>
