<script setup lang="ts">
import AppIcon from './AppIcon.vue'
defineProps<{ text: string }>()
</script>

<template><div class="empty"><AppIcon name="inbox" :size="28" /><p>{{ text }}</p><slot /></div></template>
