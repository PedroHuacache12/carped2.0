<script setup lang="ts">
import { ask } from '../confirm'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, errorMessage } from '../api'
import AssetForm from '../components/AssetForm.vue'
import LabelPrint from '../components/LabelPrint.vue'
import MoveDialog from '../components/MoveDialog.vue'
import StatusDialog from '../components/StatusDialog.vue'
import { statusLabel } from '../statuses'
import { can } from '../session'
import { Camera, FileText, Trash2, Upload } from 'lucide-vue-next'
import AppIcon from '../components/AppIcon.vue'
import type { Asset, Attachment, TimelineEntry } from '../types'

const route = useRoute()
const id = computed(() => Number(route.params.id))
const asset = ref<Asset | null>(null)
const attachments = ref<Attachment[]>([])
const timeline = ref<TimelineEntry[]>([])
const qrUrl = ref('')
const photoUrl = ref('')
const error = ref('')
const showEdit = ref(false)
const showLabel = ref(false)
const showMove = ref(false)
const showStatus = ref(false)
const afterChange = (a: Asset) => { asset.value = a; showMove.value = showStatus.value = false; load() }
const thumbs = ref<Record<number, string>>({})

const blob = (path: string) => api.blobUrl(path)

async function load() {
  error.value = ''
  try {
    let a0!: Asset
    await api.swr<Asset>(`/assets/${id.value}`, r => { asset.value = a0 = r })
    await api.swr<Attachment[]>(`/assets/${id.value}/attachments`, r => { attachments.value = r })
    qrUrl.value = await blob(`/assets/${id.value}/qr.png?size=300`)
    photoUrl.value = a0.photoAttachmentId ? await blob(`/attachments/${a0.photoAttachmentId}/content`) : ''
    for (const a of attachments.value) if (a.mimeType.startsWith('image/') && !thumbs.value[a.id]) thumbs.value[a.id] = await blob(`/attachments/${a.id}/content`)
    await api.swr<TimelineEntry[]>(`/assets/${id.value}/timeline`, r => { timeline.value = r })
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)

async function upload(ev: Event) {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  error.value = ''
  try { await api.upload(`/assets/${id.value}/attachments`, file); await load() } catch (e) { error.value = errorMessage(e) }
  input.value = ''
}
async function remove(a: Attachment) {
  if (!(await ask({ title: '¿Quitar este archivo?', text: `“${a.fileName}” dejará de estar en esta herramienta.`, confirmText: 'Quitar', danger: true }))) return
  try { await api.del(`/attachments/${a.id}`); await load() } catch (e) { error.value = errorMessage(e) }
}
async function open(a: Attachment) { window.open(await blob(`/attachments/${a.id}/content`), '_blank') }

const fmt = (s: string) => new Date(s).toLocaleString('es-PE')
const size = (n: number) => (n > 1048576 ? (n / 1048576).toFixed(1) + ' MB' : Math.ceil(n / 1024) + ' KB')

const labels: Record<string, string> = {
  name: 'Nombre', description: 'Descripción', categoryId: 'Categoría', brand: 'Marca', model: 'Modelo', serialNumber: 'Serie',
  acquiredOn: 'Adquisición', supplier: 'Proveedor', acquisitionCost: 'Costo', notes: 'Observaciones',
}
function parseDiff(e: TimelineEntry): Record<string, unknown> { try { return e.diff ? JSON.parse(e.diff) : {} } catch { return {} } }
function auditTitle(e: TimelineEntry): string {
  const d = parseDiff(e)
  if ('attachmentAdded' in d) return 'Archivo agregado'
  if ('attachmentRemoved' in d) return 'Archivo quitado'
  return e.type === 'CREATE' ? 'Alta de la herramienta' : 'Datos modificados'
}
function describeAudit(e: TimelineEntry): string {
  const d = parseDiff(e)
  if ('attachmentAdded' in d) return String(d.attachmentAdded)
  if ('attachmentRemoved' in d) return String(d.attachmentRemoved)
  if (e.type === 'CREATE') return ''
  return Object.entries(d).map(([k, v]) => {
    const t = v as { from?: unknown; to?: unknown } | null
    if (k === 'categoryId') return 'Categoría cambiada'   // solo trae números; el nombre no está en el registro
    return t && typeof t === 'object' && 'to' in t ? `${labels[k] ?? k}: ${t.from ?? '—'} → ${t.to ?? '—'}` : `${labels[k] ?? k}: ${JSON.stringify(v)}`
  }).join(' · ')
}
const movementNames: Record<string, string> = { REGISTRO: 'Registrada', MOVIMIENTO: 'Movida', CAMBIO_ESTADO: 'Cambio de estado' }
</script>

<template>
  <p><router-link to="/assets">‹ Volver a herramientas</router-link></p>
  <p v-if="error" class="err">{{ error }}</p>

  <div v-if="asset" class="detail">
    <PageHeader :title="asset.code" :subtitle="asset.name" />

    <div class="card hero">
      <img v-if="photoUrl" :src="photoUrl" class="pic" alt="Foto de la herramienta" />
      <label v-else-if="can('asset:write')" class="pic none" title="Tomar o subir foto"><Camera :size="34" /><span>Agregar foto</span>
        <input type="file" hidden accept="image/*" capture="environment" @change="upload" />
      </label>
      <div v-else class="pic none"><AppIcon name="tool" :size="40" /></div>
      <div class="info">
        <span class="code">{{ asset.code }} · {{ asset.categoryName }}</span>
        <h2>{{ asset.name }}</h2>
        <StatusBadge :status="asset.status" />
        <div class="where">
          <span class="muted">Dónde está</span>
          <router-link v-if="asset.locationId" :to="'/locations/' + asset.locationId"><AppIcon name="pin" :size="20" /> {{ asset.locationPath }}</router-link>
          <b v-else>Sin ubicación</b>
          <span v-if="asset.locationCode" class="muted">{{ asset.locationCode }}</span>
        </div>
      </div>
    </div>

    <div class="acts">
      <button v-if="can('asset:write') && asset.status !== 'BAJA'" class="primary" @click="showMove = true"><AppIcon name="move" />Mover</button>
      <button v-if="can('asset:write')" @click="showStatus = true"><AppIcon name="swap" />Cambiar estado</button>
      <button @click="showLabel = true"><AppIcon name="tag" />Imprimir etiqueta</button>
      <button v-if="can('asset:write') && asset.status !== 'BAJA'" @click="showEdit = true"><AppIcon name="edit" />Editar</button>
    </div>

    <details class="card collapsible">
      <summary><h3>Más datos</h3></summary>
      <div class="row" style="align-items:flex-start;gap:1.2rem;margin-top:.8rem">
        <dl style="flex:1 1 320px">
          <dt>Marca / modelo</dt><dd>{{ [asset.brand, asset.model].filter(Boolean).join(' · ') || '—' }}</dd>
          <dt>N.º de serie</dt><dd>{{ asset.serialNumber ?? '—' }}</dd>
          <dt>Adquisición</dt><dd>{{ asset.acquiredOn ?? '—' }} <span v-if="asset.supplier">· {{ asset.supplier }}</span> <span v-if="asset.acquisitionCost != null">· S/ {{ asset.acquisitionCost }}</span></dd>
          <dt>Descripción</dt><dd>{{ asset.description ?? '—' }}</dd>
          <dt>Observaciones</dt><dd>{{ asset.notes ?? '—' }}</dd>
        </dl>
        <div style="text-align:center">
          <img v-if="qrUrl" :src="qrUrl" class="qr" alt="Código QR" />
          <div class="muted">QR permanente</div>
        </div>
      </div>
    </details>

    <details class="card collapsible">
      <summary><h3>Fotos y documentos <span class="muted">({{ attachments.length }})</span></h3></summary>
      <div style="margin-top:.8rem">
        <label v-if="can('asset:write')" class="upload"><Upload :size="16" /> Subir foto o documento
          <input type="file" hidden accept="image/jpeg,image/png,image/webp,application/pdf" @change="upload" />
        </label>
        <p class="muted">JPG, PNG, WEBP o PDF, hasta 10 MB. La foto más reciente es la principal.</p>
        <ul class="files">
          <li v-for="a in attachments" :key="a.id">
            <button class="thumb" :title="a.fileName" @click="open(a)">
              <img v-if="thumbs[a.id]" :src="thumbs[a.id]" alt="" /><FileText v-else :size="22" />
            </button>
            <div class="meta">
              <button class="link" @click="open(a)">{{ a.fileName }}</button>
              <span class="muted">{{ size(a.sizeBytes) }} · {{ fmt(a.uploadedAt) }}</span>
            </div>
            <span v-if="a.id === asset?.photoAttachmentId" class="tag">Principal</span>
            <button v-if="can('asset:write')" class="danger" title="Quitar" @click="remove(a)"><Trash2 :size="16" /></button>
          </li>
          <li v-if="!attachments.length" class="muted">Sin archivos.</li>
        </ul>
      </div>
    </details>

    <div class="card">
      <h3 style="margin-bottom:.6rem">Historial</h3>
      <ol class="hist">
        <li v-for="e in timeline" :key="e.source + e.id">
          <b>{{ e.source === 'MOVEMENT' ? (movementNames[e.type] ?? e.type) : auditTitle(e) }}</b>
          <span>
            <template v-if="e.source === 'MOVEMENT'">
              <template v-if="e.type === 'CAMBIO_ESTADO'">{{ statusLabel(e.statusBefore) }} → <b>{{ statusLabel(e.statusAfter) }}</b></template>
              <template v-else><span v-if="e.fromLocation">{{ e.fromLocation }} → </span>{{ e.toLocation ?? (e.type === 'REGISTRO' ? 'sin ubicación' : '') }}</template>
              <i v-if="e.notes" class="muted"> “{{ e.notes }}”</i>
            </template>
            <template v-else>{{ describeAudit(e) }}</template>
          </span>
          <small class="muted">{{ fmt(e.at) }} · {{ e.by ?? 'sistema' }}</small>
        </li>
        <li v-if="!timeline.length" class="muted">Sin eventos.</li>
      </ol>
    </div>

    <AssetForm v-if="showEdit" :asset="asset" @saved="showEdit = false; load()" @close="showEdit = false" />
    <LabelPrint v-if="showLabel" :asset-ids="[asset.id]" @close="showLabel = false" />
    <MoveDialog v-if="showMove" :assets="[asset]" @close="showMove = false" @moved="afterChange($event[0])" />
    <StatusDialog v-if="showStatus" :asset="asset" @close="showStatus = false" @changed="afterChange" />
  </div>
</template>

<style scoped>
.hero { display: grid; grid-template-columns: 280px 1fr; gap: 1.2rem; align-items: start; }
.pic { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: 12px; border: 1px solid var(--bd); }
.pic.none { display: grid; place-items: center; align-content: center; gap: .4rem; background: #f7f9fc; color: #98a2b3; cursor: pointer; }
.info { display: grid; gap: .4rem; justify-items: start; min-width: 0; }
.info h2 { margin: 0; font-size: 1.4rem; }
.code { font-family: ui-monospace, Consolas, monospace; font-size: .85rem; color: var(--muted); }
.where { display: grid; gap: .15rem; margin-top: .5rem; padding: .7rem .9rem; border-radius: 10px; background: var(--c-soft); width: 100%; }
.where a, .where b { display: flex; align-items: center; gap: .4rem; font-size: 1.2rem; font-weight: 700; color: var(--c); overflow-wrap: anywhere; }
.acts { display: flex; gap: .5rem; flex-wrap: wrap; margin-bottom: 1rem; }
.acts button { display: inline-flex; align-items: center; gap: .4rem; }
.collapsible summary { cursor: pointer; list-style: none; } .collapsible summary::-webkit-details-marker { display: none; }
.collapsible summary h3::before { content: '▸ '; color: var(--muted); } .collapsible[open] summary h3::before { content: '▾ '; }
.hist { list-style: none; margin: 0; padding: 0; display: grid; }
.hist li { display: grid; gap: .1rem; padding: .6rem 0 .6rem 1rem; border-left: 2px solid var(--bd); position: relative; }
.hist li::before { content: ''; position: absolute; left: -6px; top: .85rem; width: 10px; height: 10px; border-radius: 50%; background: var(--c); }
.hist li.muted::before { display: none; }
@media (max-width: 700px) {
  .hero { grid-template-columns: 1fr; }
  .detail { padding-bottom: 4.5rem; }   /* espacio para la barra fija */
  .acts { position: fixed; left: 0; right: 0; bottom: 0; z-index: var(--z-top); margin: 0; padding: .5rem; gap: .35rem; flex-wrap: nowrap; background: var(--surface); border-top: 1px solid var(--bd); box-shadow: 0 -4px 16px #1018281a; }
  .acts button { flex: 1 1 0; flex-direction: column; gap: .15rem; padding: .4rem .2rem; font-size: .78rem; }
}
</style>
