<script setup lang="ts">
import { ref } from 'vue'
import { Eye, EyeOff, LoaderCircle } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage } from '../api'
import AuthLayout from '../components/AuthLayout.vue'
import { login, session } from '../session'

const route = useRoute()
const router = useRouter()
const user = ref('')
const password = ref('')
const show = ref(false)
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
  <AuthLayout title="Iniciar sesión" subtitle="Ingrese con su usuario o su correo.">
    <form class="auth-fields" @submit.prevent="submit">
      <label>Usuario o correo
        <input v-model="user" autocomplete="username" autocapitalize="none" spellcheck="false" required autofocus />
      </label>
      <label>Contraseña
        <span class="pw">
          <input v-model="password" :type="show ? 'text' : 'password'" autocomplete="current-password" required />
          <button type="button" class="pw-toggle" :aria-label="show ? 'Ocultar contraseña' : 'Mostrar contraseña'" @click="show = !show">
            <EyeOff v-if="show" :size="18" /><Eye v-else :size="18" />
          </button>
        </span>
      </label>
      <p v-if="error" class="err" role="alert">{{ error }}</p>
      <button class="primary auth-submit" :disabled="busy"><LoaderCircle v-if="busy" :size="16" class="spin" /> {{ busy ? 'Ingresando…' : 'Ingresar' }}</button>
    </form>
  </AuthLayout>
</template>
