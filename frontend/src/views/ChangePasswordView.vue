<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, errorMessage, saveTokens } from '../api'
import { session } from '../session'
import type { Me } from '../types'

const router = useRouter()
const current = ref('')
const next = ref('')
const again = ref('')
const error = ref('')
const busy = ref(false)

async function submit() {
  error.value = ''
  if (next.value !== again.value) { error.value = 'Las contraseñas nuevas no coinciden'; return }
  busy.value = true
  try {
    saveTokens(await api.post('/auth/change-password', { currentPassword: current.value, newPassword: next.value }))
    session.me = await api.get<Me>('/auth/me')
    router.replace('/')
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <form class="login" @submit.prevent="submit">
    <h2 style="margin:0">Cambiar contraseña</h2>
    <p v-if="session.me?.mustChangePassword" class="muted">Su contraseña es temporal. Elija una nueva para continuar.</p>
    <input v-model="current" type="password" placeholder="Contraseña actual" autocomplete="current-password" required />
    <input v-model="next" type="password" placeholder="Nueva contraseña (mínimo 10 caracteres)" minlength="10" autocomplete="new-password" required />
    <input v-model="again" type="password" placeholder="Repita la nueva contraseña" minlength="10" autocomplete="new-password" required />
    <p v-if="error" class="err">{{ error }}</p>
    <button class="primary" :disabled="busy">Guardar</button>
    <router-link v-if="!session.me?.mustChangePassword" to="/profile">Cancelar</router-link>
  </form>
</template>
