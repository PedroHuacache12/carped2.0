<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import jsQR from 'jsqr'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, errorMessage } from '../api'
import { parseScan } from '../qr'
import { can } from '../session'
import type { Asset, Page } from '../types'

const router = useRouter()
const video = ref<HTMLVideoElement | null>(null)
const batch = ref<Asset[]>([])
const manual = ref('')
const error = ref('')
const message = ref('')
const cameraOn = ref(false)
let stream: MediaStream | null = null
let timer: ReturnType<typeof setTimeout> | undefined
let busy = false
const lastSeen = new Map<string, number>()   // evita leer 20 veces el mismo QR mientras sigue frente a la cámara
const canvas = document.createElement('canvas')

async function startCamera() {
  error.value = ''
  if (!navigator.mediaDevices?.getUserMedia) { error.value = 'La cámara requiere una conexión segura (HTTPS). Use el código manual mientras tanto.'; return }
  try {
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
    video.value!.srcObject = stream
    await video.value!.play()
    cameraOn.value = true
    tick()
  } catch (e) { error.value = (e as DOMException).name === 'NotAllowedError' ? 'Permiso de cámara denegado. Habilítelo en el navegador.' : errorMessage(e) }
}
function stopCamera() { clearTimeout(timer); stream?.getTracks().forEach(t => t.stop()); stream = null; cameraOn.value = false }

// Chrome/Android lee QR, Code 128 y Data Matrix de forma nativa; el resto usa jsQR (solo QR).
type Detector = { detect(src: CanvasImageSource): Promise<{ rawValue: string }[]> }
let detector: Detector | null = null
const BD = (window as unknown as { BarcodeDetector?: { new (o: { formats: string[] }): Detector; getSupportedFormats(): Promise<string[]> } }).BarcodeDetector
void BD?.getSupportedFormats().then(f => {
  const formats = ['qr_code', 'code_128', 'data_matrix'].filter(x => f.includes(x))
  if (formats.length) detector = new BD({ formats })
}).catch(() => {})

function tick() {
  const v = video.value
  if (!cameraOn.value || !v) return
  if (detector && v.readyState >= 2) {
    detector.detect(v).then(r => { if (r[0]?.rawValue) onText(r[0].rawValue) }).catch(() => {})
  } else if (v.readyState >= 2 && v.videoWidth) {
    const scale = Math.min(1, 640 / v.videoWidth)
    canvas.width = Math.round(v.videoWidth * scale); canvas.height = Math.round(v.videoHeight * scale)
    const ctx = canvas.getContext('2d', { willReadFrequently: true })!
    ctx.drawImage(v, 0, 0, canvas.width, canvas.height)
    const img = ctx.getImageData(0, 0, canvas.width, canvas.height)
    const r = jsQR(img.data, img.width, img.height, { inversionAttempts: 'dontInvert' })
    if (r?.data) onText(r.data)
  }
  timer = setTimeout(tick, 120)
}

function onText(text: string) {
  const now = Date.now()
  if (now - (lastSeen.get(text) ?? 0) < 3000) return
  lastSeen.set(text, now)
  void add(text)
}

async function add(text: string) {
  if (busy) return
  busy = true
  error.value = ''; message.value = ''
  try {
    const t = parseScan(text)
    if (!t) { error.value = 'Ese código no es una etiqueta de herramienta de Carped.'; return }
    const a = 'publicId' in t
      ? await api.get<Asset>(`/assets/by-public-id/${t.publicId}`)
      : (await api.get<Page<Asset>>(`/assets?size=5&q=${t.code}`)).items.find(x => x.code === t.code)
    if (!a) { error.value = 'No existe una herramienta con ese código.'; return }
    if (batch.value.some(b => b.id === a.id)) { message.value = `${a.code} ya estaba en la lista.`; return }
    batch.value.unshift(a)
    message.value = `${a.code} · ${a.name} agregada.`
    navigator.vibrate?.(60)
  } catch (e) { error.value = errorMessage(e) } finally { busy = false }
}
const addManual = async () => { const m = manual.value; manual.value = ''; if (m.trim()) await add(m) }
const remove = (id: number) => { batch.value = batch.value.filter(b => b.id !== id) }

// Qué se puede hacer con TODA la lista a la vez (una operación = un comprobante)
const allIn = (...s: string[]) => batch.value.length > 0 && batch.value.every(a => s.includes(a.operationalStatus))
const actions = computed(() => [
  { kind: 'entrega', label: 'Entregar', ok: allIn('DISPONIBLE'), perm: 'custody:deliver' },
  { kind: 'devolucion', label: 'Devolver', ok: allIn('ASIGNADO'), perm: 'custody:receive' },
  { kind: 'transferencia', label: 'Transferir custodia', ok: allIn('ASIGNADO'), perm: 'custody:transfer:authorize' },
  { kind: 'traslado', label: 'Trasladar', ok: allIn('DISPONIBLE', 'FUERA_DE_SERVICIO', 'EN_MANTENIMIENTO'), perm: 'custody:deliver' },
].filter(a => can(a.perm)))
const go = (kind: string) => router.push({ path: '/operations/new', query: { kind, assets: batch.value.map(a => a.id).join(',') } })

onMounted(startCamera)
onBeforeUnmount(stopCamera)
</script>

<template>
  <PageHeader title="Escanear" />
  <div class="cam">
    <video ref="video" playsinline muted></video>
    <div v-if="cameraOn" class="frame"></div>
  </div>
  <div class="row" style="margin:.6rem 0">
    <button v-if="!cameraOn" class="primary" @click="startCamera">Activar cámara</button>
    <button v-else @click="stopCamera">Apagar cámara</button>
    <form class="row" style="flex:1 1 220px" @submit.prevent="addManual"><input v-model="manual" placeholder="o escriba el código (HER-000123)" /><button>Agregar</button></form>
  </div>
  <p v-if="error" class="err">{{ error }}</p>
  <p v-else-if="message" style="color:var(--ok)">{{ message }}</p>

  <div v-if="batch.length" class="card">
    <h3 style="margin-bottom:.5rem">Herramientas escaneadas ({{ batch.length }})</h3>
    <div v-for="a in batch" :key="a.id" class="item">
      <div><router-link :to="'/assets/' + a.id"><b>{{ a.code }}</b></router-link> · {{ a.name }}<br>
        <small class="muted">{{ a.custodianName ? 'Con ' + a.custodianName : (a.locationName ?? 'Sin ubicación') }}</small></div>
      <StatusBadge :status="a.operationalStatus" />
      <button class="danger" @click="remove(a.id)">✕</button>
    </div>
    <div class="row" style="margin-top:.8rem">
      <button v-for="a in actions" :key="a.kind" class="primary big" :disabled="!a.ok" @click="go(a.kind)">{{ a.label }} ({{ batch.length }})</button>
    </div>
    <p class="muted" v-if="actions.length && actions.every(a => !a.ok)">Mezcló herramientas en distinto estado: quite las que no correspondan para operarlas juntas.</p>
  </div>
  <p v-else class="muted">Apunte la cámara a la etiqueta. Puede escanear varias herramientas y operarlas con un solo comprobante.</p>
</template>

<style scoped>
.cam { position: relative; background: #000; border-radius: 10px; overflow: hidden; max-width: 520px; aspect-ratio: 4 / 3; }
video { width: 100%; height: 100%; object-fit: cover; }
.frame { position: absolute; inset: 20%; border: 3px solid #fff9; border-radius: 12px; pointer-events: none; }
.item { display: grid; grid-template-columns: 1fr auto auto; gap: .6rem; align-items: center; padding: .4rem 0; border-bottom: 1px solid var(--bd); }
.big { padding: .7rem 1rem; font-size: 1rem; }
</style>
