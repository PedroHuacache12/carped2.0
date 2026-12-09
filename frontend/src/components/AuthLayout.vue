<script setup lang="ts">
import { ArrowLeftRight, Barcode, History, QrCode, ShieldCheck } from 'lucide-vue-next'
// Marco de las pantallas de acceso: fondo de marca, mensaje + maqueta del producto a la izquierda y tarjeta de acceso a la derecha
// (en celular, el formulario sube como hoja inferior).
defineProps<{ title: string; subtitle?: string }>()
</script>

<template>
  <div class="auth">
    <div class="auth-bg" aria-hidden="true"><span class="orb o1"></span><span class="orb o2"></span><span class="grid-fade"></span></div>

    <div class="auth-inner">
      <section class="auth-hero">
        <span class="auth-kicker">Control de herramientas</span>
        <h1>Cada herramienta,<br /><em>siempre localizada.</em></h1>
        <p>Sepa dónde está, quién la tiene y en qué estado: desde la entrega hasta la devolución.</p>

        <div class="showcase" aria-hidden="true">
          <div class="sc-card sc-tool">
            <div class="sc-qr"><QrCode :size="44" :stroke-width="1.4" /></div>
            <div class="sc-body"><small>HER-000123</small><b>Taladro percutor 13 mm</b><span class="sc-chip">En custodia · J. Pérez</span></div>
          </div>
          <div class="sc-card sc-move">
            <span class="sc-ico"><ArrowLeftRight :size="18" /></span>
            <div class="sc-body"><b>Entrega registrada</b><small>Almacén Central → Juan Pérez</small></div>
            <span class="sc-time">09:14</span>
          </div>
          <div class="sc-label">
            <span class="sc-bars"></span>
            <small>HER-000123</small>
          </div>
        </div>

        <ul class="auth-chips">
          <li><Barcode :size="16" /> QR, barras y Data Matrix</li>
          <li><History :size="16" /> Historial completo</li>
          <li><ShieldCheck :size="16" /> Accesos por rol</li>
        </ul>
      </section>

      <div class="auth-form">
        <div class="auth-card">
          <div class="auth-brandline"><img src="/logo/logo-carped-web.webp" alt="Carped" /></div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="auth-sub">{{ subtitle }}</p>
          <slot />
          <p class="auth-help">¿Problemas para ingresar? Comuníquese con el administrador del sistema.</p>
        </div>
      </div>
    </div>

    <footer class="auth-foot">© {{ new Date().getFullYear() }} Carped SAC</footer>
  </div>
</template>
