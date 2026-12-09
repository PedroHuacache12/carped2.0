<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, errorMessage } from '../api'
import AssetForm from '../components/AssetForm.vue'
import LabelPrint from '../components/LabelPrint.vue'
import { can } from '../session'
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
const urls: string[] = []

async function blob(path: string) { const u = await api.blobUrl(path); urls.push(u); return u }

async function load() {
  error.value = ''
  try {
    asset.value = await api.get<Asset>(`/assets/${id.value}`)
    attachments.value = await api.get<Attachment[]>(`/assets/${id.value}/attachments`)
    qrUrl.value = await blob(`/assets/${id.value}/qr.png?size=300`)
    photoUrl.value = asset.value.photoAttachmentId ? await blob(`/attachments/${asset.value.photoAttachmentId}/content`) : ''
    timeline.value = can('movement:read') ? await api.get<TimelineEntry[]>(`/assets/${id.value}/timeline`) : []
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)
onBeforeUnmount(() => urls.forEach(URL.revokeObjectURL))

async function upload(ev: Event) {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  error.value = ''
  try { await api.upload(`/assets/${id.value}/attachments`, file); await load() } catch (e) { error.value = errorMessage(e) }
  input.value = ''
}
async function open(a: Attachment) { window.open(await blob(`/attachments/${a.id}/content`), '_blank') }

const fmt = (s: string) => new Date(s).toLocaleString('es-PE')
const size = (n: number) => (n > 1048576 ? (n / 1048576).toFixed(1) + ' MB' : Math.ceil(n / 1024) + ' KB')

const labels: Record<string, string> = {
  name: 'Nombre', description: 'Descripción', categoryId: 'Categoría', brand: 'Marca', model: 'Modelo', serialNumber: 'Serie',
  acquiredOn: 'Adquisición', supplier: 'Proveedor', acquisitionCost: 'Costo', physicalCondition: 'Estado físico', notes: 'Observaciones',
}
function describeAudit(e: TimelineEntry): string {
  if (!e.diff) return e.type
  try {
    const d = JSON.parse(e.diff) as Record<string, { from?: unknown; to?: unknown }>
    if (e.type === 'CREATE') return 'Registro de datos'
    return Object.entries(d).map(([k, v]) => v && typeof v === 'object' && 'to' in v ? `${labels[k] ?? k}: ${v.from ?? '—'} → ${v.to ?? '—'}` : `${labels[k] ?? k}: ${JSON.stringify(v)}`).join(' · ')
  } catch { return e.diff }
}
const movementNames: Record<string, string> = { REGISTRO: 'Registro', ENTREGA: 'Entrega', DEVOLUCION: 'Devolución', TRASLADO_SALIDA: 'Traslado (salida)', TRASLADO_RECEPCION: 'Traslado (recepción)' }
</script>

<template>
  <p><router-link to="/assets">‹ Volver a herramientas</router-link></p>
  <p v-if="error" class="err">{{ error }}</p>

  <template v-if="asset">
    <PageHeader :title="`${asset.code} · ${asset.name}`">
      <StatusBadge :status="asset.operationalStatus" />
      <button @click="showLabel = true">Imprimir etiqueta</button>
      <button v-if="can('asset:write') && asset.lifecycleStatus !== 'BAJA'" @click="showEdit = true">Editar</button>
    </PageHeader>

    <div class="card row" style="align-items:flex-start;gap:1.2rem">
      <dl style="flex:1 1 380px">
        <dt>Categoría</dt><dd>{{ asset.categoryName }}</dd>
        <dt>Ubicación actual</dt><dd>{{ asset.locationPath ?? 'Sin ubicación' }}</dd>
        <dt>Responsable actual</dt><dd>{{ asset.custodianName ?? '—' }} <span v-if="asset.custodyKind" class="muted">({{ asset.custodyKind }})</span></dd>
        <dt>Estado físico</dt><dd>{{ asset.physicalCondition }}</dd>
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
      <img v-if="photoUrl" :src="photoUrl" class="photo" alt="Foto de la herramienta" />
    </div>

    <div class="card">
      <h3 style="margin-bottom:.6rem">Fotos y documentos</h3>
      <input v-if="can('asset:write')" type="file" accept="image/jpeg,image/png,image/webp,application/pdf" @change="upload" />
      <p class="muted">JPG, PNG, WEBP o PDF, hasta 10 MB.</p>
      <ul>
        <li v-for="a in attachments" :key="a.id"><button class="link" @click="open(a)">{{ a.fileName }}</button> <span class="muted">{{ size(a.sizeBytes) }} · {{ fmt(a.uploadedAt) }}</span></li>
        <li v-if="!attachments.length" class="muted">Sin archivos.</li>
      </ul>
    </div>

    <div v-if="can('movement:read')" class="card">
      <h3 style="margin-bottom:.6rem">Línea de tiempo</h3>
      <table>
        <thead><tr><th>Fecha</th><th>Evento</th><th>Detalle</th><th>Registró</th></tr></thead>
        <tbody>
          <tr v-for="e in timeline" :key="e.source + e.id">
            <td>{{ fmt(e.at) }}</td>
            <td>{{ e.source === 'MOVEMENT' ? (movementNames[e.type] ?? e.type) : 'Cambio de datos' }}</td>
            <td>
              <template v-if="e.source === 'MOVEMENT'">
                <span v-if="e.employee">{{ e.employee }} · </span><span v-if="e.fromLocation">{{ e.fromLocation }} → </span>{{ e.toLocation }}
                <span v-if="e.notes" class="muted"> {{ e.notes }}</span>
              </template>
              <template v-else>{{ describeAudit(e) }}</template>
            </td>
            <td>{{ e.by ?? 'sistema' }}</td>
          </tr>
        </tbody>
      </table>
      <p class="muted">Las entregas, devoluciones y traslados aparecerán aquí desde la Fase 2.</p>
    </div>

    <AssetForm v-if="showEdit" :asset="asset" @saved="showEdit = false; load()" @close="showEdit = false" />
    <LabelPrint v-if="showLabel" :asset-ids="[asset.id]" @close="showLabel = false" />
  </template>
</template>
