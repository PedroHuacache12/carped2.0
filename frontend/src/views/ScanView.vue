<script setup lang="ts">
// Destino del QR de la etiqueta (/a/<uuid>): resuelve el activo y redirige a su ficha.
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import type { Asset } from '../types'

const route = useRoute()
const router = useRouter()
const error = ref('')

onMounted(async () => {
  try {
    const a = await api.get<Asset>(`/assets/by-public-id/${route.params.publicId}`)
    router.replace(`/assets/${a.id}`)
  } catch (e) { error.value = errorMessage(e) }
})
</script>

<template>
  <p v-if="error" class="err">No se pudo abrir la herramienta: {{ error }}</p>
  <p v-else class="muted">Abriendo ficha…</p>
</template>
