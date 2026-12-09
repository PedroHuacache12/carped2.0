<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { api } from '../api'
import type { Asset } from '../types'
import AppIcon from './AppIcon.vue'
import StatusBadge from './StatusBadge.vue'

const props = defineProps<{ asset: Asset; selected: boolean }>()
defineEmits<{ toggle: [] }>()

const thumb = ref('')
onMounted(async () => {
  if (props.asset.photoAttachmentId) thumb.value = await api.blobUrl(`/attachments/${props.asset.photoAttachmentId}/content`).catch(() => '')
})
onUnmounted(() => thumb.value && URL.revokeObjectURL(thumb.value))
const fmt = (d: string | null) => (d ? new Date(d).toLocaleDateString('es-PE') : '—')
</script>

<template>
  <article class="acard" :class="{ sel: selected }">
    <input type="checkbox" :checked="selected" aria-label="Seleccionar" @change="$emit('toggle')" />
    <router-link :to="`/assets/${asset.id}`" class="thumb"><img v-if="thumb" :src="thumb" alt="" /><AppIcon v-else name="tool" :size="30" /></router-link>
    <div class="main">
      <span class="code">{{ asset.code }}</span>
      <router-link :to="`/assets/${asset.id}`" class="title">{{ asset.name }}</router-link>
      <StatusBadge :status="asset.operationalStatus" />
      <dl class="facts">
        <div><dt>Categoría</dt><dd>{{ asset.categoryName }}</dd></div>
        <div><dt>Ubicación</dt><dd>{{ asset.locationPath ?? '—' }}</dd></div>
        <div><dt>Responsable</dt><dd>{{ asset.custodianName ?? '—' }}</dd></div>
      </dl>
    </div>
    <dl class="meta">
      <div><dt>Marca / modelo</dt><dd>{{ [asset.brand, asset.model].filter(Boolean).join(' ') || '—' }}</dd></div>
      <div><dt>N° de serie</dt><dd>{{ asset.serialNumber ?? '—' }}</dd></div>
      <div><dt>Adquirida</dt><dd>{{ fmt(asset.acquiredOn) }}</dd></div>
    </dl>
  </article>
</template>

<style scoped>
.acard { display: grid; grid-template-columns: auto 84px 1fr 270px; gap: 1rem; align-items: center; background: var(--surface); border: 1px solid var(--bd); border-radius: 14px; padding: .9rem 1.1rem; box-shadow: var(--shadow); }
.acard.sel { border-color: var(--c); background: #fdf6f7; }
.thumb { width: 84px; height: 84px; border-radius: 12px; border: 1px solid var(--bd); background: #f7f9fc; display: grid; place-items: center; color: #98a2b3; overflow: hidden; }
.thumb img { width: 100%; height: 100%; object-fit: cover; }
.main { display: grid; grid-template-columns: auto auto 1fr; gap: .1rem .6rem; align-items: center; min-width: 0; }
.main :deep(.badge) { justify-self: start; }
.code { grid-column: 1 / -1; font-size: .78rem; color: var(--muted); font-family: ui-monospace, Consolas, monospace; }
.title { font-size: 1.1rem; font-weight: 600; color: var(--text); }
.facts { grid-column: 1 / -1; display: flex; gap: 1.8rem; flex-wrap: wrap; margin-top: .45rem; }
.facts div { display: grid; gap: .1rem; } dt { font-size: .76rem; color: var(--muted); } dd { font-size: .9rem; }
.meta { display: grid; grid-template-columns: 1fr; gap: .45rem; border-left: 1px solid var(--bd); padding-left: 1.1rem; }
.meta div { display: grid; grid-template-columns: 105px 1fr; gap: .5rem; } .meta dt { font-size: .8rem; }
@media (max-width: 900px) {
  .acard { grid-template-columns: auto 64px 1fr; } .thumb { width: 64px; height: 64px; }
  .meta { grid-column: 1 / -1; border-left: 0; padding-left: 0; border-top: 1px solid var(--bd); padding-top: .6rem; }
}
</style>
