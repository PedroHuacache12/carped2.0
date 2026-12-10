<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, errorMessage, saveTokens } from '../api'
import { logout, session } from '../session'
import type { Me } from '../types'
import AuthLayout from '../components/AuthLayout.vue'

const router = useRouter()
const current = ref('')
const next = ref('')
const again = ref('')
const error = ref('')
const busy = ref(false)

const salir = async () => { await logout(); router.replace('/login') }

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
  <AuthLayout title="Cambiar contraseña" :subtitle="session.me?.mustChangePassword ? 'Su contraseña es temporal. Elija una nueva para continuar.' : 'Al cambiarla se cierran las demás sesiones.'">
    <form class="auth-fields" @submit.prevent="submit">
      <label>Contraseña actual<input v-model="current" type="password" autocomplete="current-password" required /></label>
      <label>Nueva contraseña <span class="muted">(mínimo 10 caracteres)</span><input v-model="next" type="password" minlength="10" autocomplete="new-password" required /></label>
      <label>Repita la nueva contraseña<input v-model="again" type="password" minlength="10" autocomplete="new-password" required /></label>
      <p v-if="error" class="err" role="alert">{{ error }}</p>
      <button class="primary auth-submit" :disabled="busy">Guardar</button>
      <router-link v-if="!session.me?.mustChangePassword" to="/profile" class="auth-cancel">Cancelar</router-link>
      <button v-else type="button" class="linkbtn auth-cancel" @click="salir">Cerrar sesión</button>
    </form>
  </AuthLayout>
</template>
