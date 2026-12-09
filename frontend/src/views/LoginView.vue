<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage } from '../api'
import { login, session } from '../session'

const route = useRoute()
const router = useRouter()
const user = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)

async function submit() {
  error.value = ''
  busy.value = true
  try {
    await login(user.value, password.value)
    if (session.me?.mustChangePassword) { router.replace('/change-password'); return }
    const target = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/') ? route.query.redirect : '/'
    router.replace(target)
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <form class="login" @submit.prevent="submit">
    <div class="brand" style="padding:0"><img class="logo" src="/logo/logo-carped-web.webp" alt="Carped" /><b>Carped</b><small>Inventario</small></div>
    <p class="muted" style="margin:0">Ingrese con su cuenta para continuar.</p>
    <input v-model="user" placeholder="Usuario o correo" autocomplete="username" autocapitalize="none" required autofocus />
    <input v-model="password" type="password" placeholder="Contraseña" autocomplete="current-password" required />
    <p v-if="error" class="err">{{ error }}</p>
    <button class="primary" :disabled="busy">Ingresar</button>
  </form>
</template>
