<script setup>
import { ref } from 'vue'
import { api, setToken } from '../api'

const emit = defineEmits(['ok'])
const email = ref('')
const password = ref('')
const error = ref('')

async function entrar() {
  error.value = ''
  try {
    const { token } = await api.post('/auth/login', { email: email.value, password: password.value })
    setToken(token)
    emit('ok')
  } catch (e) { error.value = e.message }
}
</script>

<template>
  <form class="login" @submit.prevent="entrar">
    <h2 style="margin:0">Inventario Carped</h2>
    <input v-model="email" type="email" placeholder="Correo" required autofocus />
    <input v-model="password" type="password" placeholder="Contraseña" required />
    <p v-if="error" class="err">{{ error }}</p>
    <button class="primary">Ingresar</button>
  </form>
</template>
