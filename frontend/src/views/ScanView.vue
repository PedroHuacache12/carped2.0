<script setup lang="ts">
// Destino del QR de una etiqueta: /a/<uuid> abre la herramienta, /l/<uuid> el estante o ubicación.
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import type { Asset, LocationDetail } from '../types'

const route = useRoute()
const router = useRouter()
const error = ref('')
const isLocation = route.path.startsWith('/l/')

onMounted(async () => {
  try {
    const id = route.params.publicId as string
    if (isLocation) router.replace(`/locations/${(await api.get<LocationDetail>(`/locations/lookup?code=${encodeURIComponent(id)}`)).id}`)
    else router.replace(`/assets/${(await api.get<Asset>(`/assets/by-public-id/${id}`)).id}`)
  } catch (e) { error.value = errorMessage(e) }
})
</script>

<template>
  <p v-if="error" class="err">No se pudo abrir {{ isLocation ? 'la ubicación' : 'la herramienta' }}: {{ error }}</p>
  <p v-else class="muted">Abriendo…</p>
</template>
