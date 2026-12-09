<script setup lang="ts">
import { computed, ref, watchEffect } from 'vue'
import PageHeader from '../components/PageHeader.vue'
import { api, errorMessage } from '../api'
import { docLabel } from '../documents'
import { session } from '../session'
import type { Me } from '../types'

const me = computed(() => session.me!)
const phone = ref('')
const address = ref('')
const msg = ref('')
const error = ref('')
watchEffect(() => { phone.value = me.value.phone ?? ''; address.value = me.value.address ?? '' })

async function save() {
  msg.value = ''; error.value = ''
  try {
    session.me = await api.put<Me>('/auth/me', { phone: phone.value.trim() || null, address: address.value.trim() || null })
    msg.value = 'Datos guardados.'
  } catch (e) { error.value = errorMessage(e) }
}
</script>

<template>
  <PageHeader title="Mi perfil" />
  <div class="profile">
    <div class="card wide profile-head">
      <span class="avatar big">{{ (me.fullName || '?')[0].toUpperCase() }}</span>
      <div>
        <h3 style="margin:0">{{ me.fullName }}</h3>
        <div class="muted">@{{ me.username }}</div>
        <div class="chips"><span v-for="r in me.roles" :key="r" class="tag">{{ r }}</span></div>
      </div>
    </div>

    <div class="card">
      <h3>Datos de la cuenta</h3>
      <dl class="facts">
        <div><dt>Usuario</dt><dd>{{ me.username }}</dd></div>
        <div><dt>Correo</dt><dd>{{ me.email }}</dd></div>
        <div><dt>Documento</dt><dd :class="{ muted: !me.documentNumber }">{{ me.documentNumber ? `${docLabel(me.documentType)} ${me.documentNumber}` : 'Sin registrar' }}</dd></div>
        <div><dt>Permisos</dt><dd>{{ me.permissions.length }}</dd></div>
      </dl>
      <p class="muted" style="margin-bottom:0">Nombre, documento y roles los gestiona el administrador en “Usuarios”.</p>
    </div>

    <form class="card" @submit.prevent="save">
      <h3>Contacto</h3>
      <label>Celular<input v-model="phone" inputmode="numeric" pattern="[0-9]{9}" maxlength="9" placeholder="9 dígitos" @input="phone = phone.replace(/\D/g, '')" /></label>
      <label>Dirección<input v-model="address" maxlength="200" /></label>
      <p v-if="error" class="err">{{ error }}</p>
      <p v-if="msg" class="ok">{{ msg }}</p>
      <div class="row"><button class="primary">Guardar</button></div>
    </form>

    <div class="card wide security">
      <div>
        <h3>Seguridad</h3>
        <p class="muted">Al cambiar la contraseña se cierran las demás sesiones abiertas.</p>
      </div>
      <router-link to="/change-password"><button>Cambiar contraseña</button></router-link>
    </div>
  </div>
</template>
