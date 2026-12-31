<script setup lang="ts">
import { ask } from '../confirm'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import MoveDialog from '../components/MoveDialog.vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useScanner } from '../useScanner'
import { Camera, CameraOff, Flashlight, FlashlightOff, Keyboard, ListChecks, MapPin, ScanLine, Trash2, X } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { api, errorMessage } from '../api'
import { parseScan } from '../qr'
import { can } from '../session'
import type { Asset, LocationDetail, Page } from '../types'

const batch = ref<Asset[]>([])
// Destino: al escanear la etiqueta de un estante, lo escaneado se mueve ahí con un toque (sin elegir de una lista).
const target = ref<LocationDetail | null>(null)
const route = useRoute()
const manual = ref('')
const notice = ref<{ type: 'ok' | 'warn' | 'err'; text: string } | null>(null)   // resultado del último escaneo
// En celular hay dos pantallas: Escáner y Lista de escaneadas (en pantalla ancha se ven juntas).
const view = ref<'scan' | 'list'>('scan')
const mq = window.matchMedia('(max-width: 900px)')
const mobile = ref(mq.matches)
const onMq = () => { mobile.value = mq.matches }
mq.addEventListener('change', onMq)
let noticeTimer: ReturnType<typeof setTimeout> | undefined
function say(type: 'ok' | 'warn' | 'err', text: string) {
  notice.value = { type, text }; clearTimeout(noticeTimer); noticeTimer = setTimeout(() => (notice.value = null), 3500)
}
let busy = false
// viendo la lista en el celular: no leer códigos
const { video, error, cameraOn, starting, torchOk, torchOn, startCamera, stopCamera, toggleTorch: torch } = useScanner(t => void add(t), () => mobile.value && view.value === 'list')
const toggleTorch = async () => { if (!(await torch())) say('warn', 'Esta cámara no permite usar la linterna.') }

async function add(text: string) {
  if (busy) return
  busy = true
  try {
    const t = parseScan(text)
    if (!t) { say('err', 'Ese código no es una etiqueta de herramienta ni de estante.'); return }
    if (t.kind === 'location') {
      const l = await api.get<LocationDetail>(`/locations/lookup?code=${encodeURIComponent(t.code)}`).catch(() => null)
      if (!l) { say('err', `No existe una herramienta ni una ubicación con el código ${t.code}.`); return }
      target.value = l
      say('ok', batch.value.length ? `Destino: ${l.name}. Toque “Mover aquí”.` : `Destino: ${l.name}. Ahora escanee las herramientas.`)
      navigator.vibrate?.([40, 60, 40])
      return
    }
    const a = 'publicId' in t
      ? await api.get<Asset>(`/assets/by-public-id/${t.publicId}`)
      : (await api.get<Page<Asset>>(`/assets?size=5&q=${t.code}`)).items.find(x => x.code === t.code)
    if (!a) { say('err', 'No existe una herramienta con ese código.'); return }
    if (batch.value.some(b => b.id === a.id)) { say('warn', `${a.code} ya estaba en la lista.`); return }
    batch.value.unshift(a)
    say('ok', `${a.code} · ${a.name}`)
    navigator.vibrate?.(60)
  } catch (e) { say('err', errorMessage(e)) } finally { busy = false }
}
const addManual = async () => { const m = manual.value; manual.value = ''; if (m.trim()) await add(m) }
const clearAll = async () => {
  if (await ask({ title: '¿Vaciar la lista?', text: `Se quitarán las ${batch.value.length} herramientas escaneadas.`, confirmText: 'Vaciar', danger: true })) batch.value = []
}
const remove = (id: number) => { batch.value = batch.value.filter(b => b.id !== id) }

// Lo escaneado se mueve de una vez: un movimiento en el historial por herramienta
const showMove = ref(false)
const canMove = computed(() => can('asset:write') && batch.value.length > 0 && batch.value.every(a => a.status !== 'BAJA'))
const moving = ref(false)
async function moveHere() {
  if (!target.value) return
  moving.value = true
  const here = target.value, already = batch.value.filter(a => a.locationId === here.id).length
  try {
    const n = (await api.post<Asset[]>('/assets/move', { assetIds: batch.value.map(a => a.id), toLocationId: here.id })).length - already
    batch.value = []
    say('ok', n ? `${n} movida${n === 1 ? '' : 's'} a ${here.name}` + (already ? ` (${already} ya estaba${already === 1 ? '' : 'n'} ahí)` : '') : `Ya estaban todas en ${here.name}`)
    navigator.vibrate?.(60)
  }
  catch (e) { say('err', errorMessage(e)) } finally { moving.value = false }
}
function moved(list: Asset[]) {
  showMove.value = false
  const n = list.length
  batch.value = []
  say('ok', `${n} herramienta${n === 1 ? '' : 's'} movida${n === 1 ? '' : 's'} a ${list[0]?.locationName ?? ''}`)
}

onMounted(() => {
  startCamera()
  if (route.query.to) api.get<LocationDetail>(`/locations/${route.query.to}`).then(l => (target.value = l)).catch(e => say('err', errorMessage(e)))
})
onBeforeUnmount(() => { clearTimeout(noticeTimer); mq.removeEventListener('change', onMq) })
</script>

<template>
  <PageHeader title="Escanear" />
  <div class="scanner">
  <div class="topbar">
    <form class="manual" @submit.prevent="addManual">
      <Keyboard :size="18" class="ico" />
      <input v-model="manual" placeholder="¿Sin cámara? Código de herramienta o estante" autocomplete="off" autocapitalize="characters" autocorrect="off" spellcheck="false" enterkeyhint="done" />
      <button class="primary">Agregar</button>
    </form>
    <button type="button" class="switch" @click="view = view === 'scan' ? 'list' : 'scan'">
      <template v-if="view === 'scan'"><ListChecks :size="18" /> Lista <span class="count">{{ batch.length }}</span></template>
      <template v-else><ScanLine :size="18" /> Escáner</template>
    </button>
  </div>

  <div v-if="target" class="dest">
    <MapPin :size="18" class="ico" />
    <div class="info"><small>Destino</small><b>{{ target.name }}</b><small class="muted">{{ target.path }}</small></div>
    <router-link :to="'/locations/' + target.id">Ver qué hay</router-link>
    <button class="icon-btn" title="Quitar destino" @click="target = null"><X :size="16" /></button>
  </div>

  <div class="scan" :class="'v-' + view">
    <section class="scan-cam">
      <div class="cam" :class="{ off: !cameraOn }">
        <video ref="video" playsinline muted></video>
        <template v-if="cameraOn">
          <div class="frame"><i></i><i></i><i></i><i></i><span class="line"></span></div>
          <div class="cam-tools">
            <button v-if="torchOk" type="button" class="round" :class="{ on: torchOn }" :title="torchOn ? 'Apagar linterna' : 'Encender linterna'" @click="toggleTorch"><component :is="torchOn ? FlashlightOff : Flashlight" :size="20" /></button>
            <button type="button" class="round" title="Apagar cámara" @click="stopCamera"><CameraOff :size="20" /></button>
          </div>
          <transition name="pop"><div v-if="notice" class="toast" :class="notice.type">{{ notice.text }}</div></transition>
        </template>
        <div v-else class="placeholder">
          <ScanLine :size="40" />
          <p>{{ error || (starting ? 'Esperando el permiso: acepte el aviso de cámara de su navegador.' : 'La cámara está apagada') }}</p>
          <button class="primary" :disabled="starting" @click="startCamera"><Camera :size="18" /> {{ starting ? 'Solicitando…' : error ? 'Reintentar' : 'Activar cámara' }}</button>
        </div>
      </div>
      <p v-if="cameraOn" class="hint">Apunte a la etiqueta (QR, código de barras o Data Matrix). Las herramientas se suman a la lista; la etiqueta de un estante lo fija como destino.</p>
      <transition name="pop"><p v-if="!cameraOn && notice" class="toast-inline" :class="notice.type">{{ notice.text }}</p></transition>
    </section>

    <section class="scan-list">
      <div v-if="batch.length" class="card">
        <div class="list-head">
          <h3>Escaneadas <span class="count">{{ batch.length }}</span></h3>
          <button class="linkbtn" @click="clearAll"><Trash2 :size="14" /> Vaciar lista</button>
        </div>
        <div v-for="a in batch" :key="a.id" class="item">
          <div class="info">
            <span><router-link :to="'/assets/' + a.id"><b>{{ a.code }}</b></router-link> · {{ a.name }}</span>
            <small class="muted">{{ a.locationPath ?? 'Sin ubicación' }}</small>
          </div>
          <StatusBadge :status="a.status" />
          <button class="icon-btn" title="Quitar" @click="remove(a.id)"><X :size="16" /></button>
        </div>
        <p class="muted" v-if="batch.some(a => a.status === 'BAJA')" style="margin:.8rem 0 0">Hay herramientas de baja en la lista: quítelas para poder mover las demás.</p>
      </div>
      <div v-else class="empty">
        <ScanLine :size="34" />
        <b>Aún no hay herramientas</b>
        <span>{{ target ? `Escanee las herramientas que van a ${target.name}.` : 'Escanee la etiqueta del estante de destino y luego las herramientas: se mueven todas juntas.' }}</span>
      </div>
    </section>
  </div>

  <div v-if="batch.length && can('asset:write')" class="actionbar" :class="['v-' + view, { 'has-dest': target }]">
    <template v-if="target">
      <button class="primary" :disabled="!canMove || moving" @click="moveHere">{{ moving ? 'Moviendo…' : `Mover ${batch.length} a ${target.name}` }}</button>
      <button :disabled="!canMove" @click="showMove = true">Otro destino</button>
    </template>
    <button v-else class="primary" :disabled="!canMove" @click="showMove = true">Mover ({{ batch.length }})</button>
  </div>
  <MoveDialog v-if="showMove" :assets="batch" @close="showMove = false" @moved="moved" />
  </div>
</template>

<style scoped>
.topbar { display: flex; gap: .6rem; align-items: center; max-width: 520px; margin-bottom: .9rem; }
.topbar .manual { flex: 1; min-width: 0; }
.switch { display: none; flex: none; align-items: center; gap: .4rem; padding: .6rem .85rem; border-radius: 12px; font-weight: 700; background: #172033; color: #fff; border: 0; }
.switch:hover:not(:disabled) { background: #0b1220; }
.switch .count { background: #fff; color: #172033; margin-left: .1rem; }
.scan { display: grid; grid-template-columns: minmax(0, 520px) minmax(0, 1fr); gap: 1.2rem; align-items: start; }
.scan-cam { display: grid; grid-template-columns: minmax(0, 1fr); gap: .7rem; min-width: 0; }
.cam { position: relative; background: #0b1220; border-radius: 16px; overflow: hidden; aspect-ratio: 4 / 3; box-shadow: var(--shadow); }
.cam { width: 100%; min-width: 0; }
.cam video { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; display: block; }
.cam.off video { display: none; }
.placeholder { position: absolute; inset: 0; display: grid; place-content: center; justify-items: center; gap: .6rem; padding: 1rem; text-align: center; color: #c9d1e0; }
.placeholder p { margin: 0; font-size: .9rem; max-width: 30ch; }
.placeholder .primary { display: inline-flex; align-items: center; gap: .45rem; }
.frame { position: absolute; inset: 16%; pointer-events: none; }
.frame i { position: absolute; width: 28px; height: 28px; border: 4px solid #fff; }
.frame i:nth-child(1) { top: 0; left: 0; border-right: 0; border-bottom: 0; border-top-left-radius: 10px; }
.frame i:nth-child(2) { top: 0; right: 0; border-left: 0; border-bottom: 0; border-top-right-radius: 10px; }
.frame i:nth-child(3) { bottom: 0; left: 0; border-right: 0; border-top: 0; border-bottom-left-radius: 10px; }
.frame i:nth-child(4) { bottom: 0; right: 0; border-left: 0; border-top: 0; border-bottom-right-radius: 10px; }
.frame .line { position: absolute; left: 6%; right: 6%; height: 2px; background: var(--c); box-shadow: 0 0 10px 2px var(--c); animation: sweep 2.2s ease-in-out infinite alternate; }
@keyframes sweep { from { top: 6%; } to { top: 94%; } }
.cam-tools { position: absolute; top: .7rem; right: .7rem; display: flex; gap: .5rem; }
.round { width: 40px; height: 40px; min-height: 0; padding: 0; border-radius: 50%; border: 0; display: grid; place-items: center; background: #0008; color: #fff; backdrop-filter: blur(4px); }
.round:hover:not(:disabled) { background: #000b; }
.round.on { background: #fff; color: #111; }
.toast { position: absolute; left: .8rem; right: .8rem; bottom: .8rem; padding: .65rem .9rem; border-radius: 12px; font-weight: 600; font-size: .9rem; color: #fff; background: #1b8a4b; box-shadow: 0 6px 20px #0006; }
.toast.warn { background: #b7791f; } .toast.err { background: #d33a3a; }
.toast-inline { margin: 0; padding: .55rem .8rem; border-radius: 10px; font-weight: 600; font-size: .88rem; color: #fff; background: #1b8a4b; }
.toast-inline.warn { background: #b7791f; } .toast-inline.err { background: #d33a3a; }
.pop-enter-active, .pop-leave-active { transition: opacity .2s, transform .2s; }
.pop-enter-from, .pop-leave-to { opacity: 0; transform: translateY(8px); }
.hint { margin: 0; color: var(--muted); font-size: .82rem; }
.manual { display: flex; min-width: 0; align-items: center; gap: .5rem; background: var(--surface); border: 1px solid var(--bd); border-radius: 12px; padding: .35rem .35rem .35rem .75rem; }
.manual .ico { color: var(--muted); flex: none; }
.manual input { border: 0; padding: .45rem .2rem; min-width: 0; flex: 1; }
.manual input:focus { outline: none; }
.manual:focus-within { border-color: var(--c); outline: 2px solid var(--c-soft); }
.dest { display: flex; align-items: center; gap: .7rem; max-width: 520px; margin-bottom: .9rem; padding: .55rem .6rem .55rem .85rem; border-radius: 12px; background: var(--c-soft); border: 1px solid var(--c); }
.dest .ico { color: var(--c); flex: none; }
.dest .info { flex: 1; }
.dest .info small:first-child { font-size: .72rem; font-weight: 700; text-transform: uppercase; letter-spacing: .04em; color: var(--c); }
.dest a { font-weight: 600; font-size: .88rem; white-space: nowrap; }
.list-head { display: flex; align-items: center; justify-content: space-between; gap: .5rem; margin-bottom: .4rem; }
.count { display: inline-grid; place-items: center; min-width: 1.5rem; height: 1.5rem; padding: 0 .4rem; margin-left: .3rem; border-radius: 99px; background: var(--c-soft); color: var(--c); font-size: .8rem; }
.linkbtn { display: inline-flex; align-items: center; gap: .3rem; }
.item { display: grid; grid-template-columns: 1fr auto auto; gap: .6rem; align-items: center; padding: .6rem 0; border-bottom: 1px solid var(--bd); }
.item:last-of-type { border-bottom: 0; }
.info { display: grid; min-width: 0; line-height: 1.35; }
.info small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.icon-btn { width: 32px; height: 32px; min-height: 0; padding: 0; display: grid; place-items: center; border-radius: 8px; border: 1px solid var(--bd); color: var(--muted); background: var(--surface); }
.icon-btn:hover:not(:disabled) { color: var(--err); border-color: var(--err); background: var(--surface); }
.empty { display: grid; justify-items: center; gap: .35rem; text-align: center; padding: 2.2rem 1rem; color: var(--muted); border: 1.5px dashed var(--bd); border-radius: 16px; background: var(--surface); }
.empty b { color: var(--text); }
.empty span { font-size: .88rem; max-width: 36ch; }
.actionbar { position: sticky; bottom: 0; z-index: var(--z-top); display: flex; gap: .5rem; flex-wrap: wrap; margin: 1rem -1rem -1rem; padding: .8rem 1rem; background: var(--surface); border-top: 1px solid var(--bd); box-shadow: 0 -6px 18px #1018280f; }
.actionbar button { flex: 1 1 140px; padding: .75rem 1rem; font-size: .95rem; }
@media (max-width: 900px) {
  /* Celular: la pantalla es de borde a borde (sin márgenes ni esquinas) y la cámara ocupa todo el alto libre */
  .scanner { position: absolute; inset: 0; display: flex; flex-direction: column; }  /* ocupa todo el contenido; ver main:has(.scanner) en style.css */
  .topbar { max-width: none; margin: 0; padding: .6rem .8rem; background: var(--surface); border-bottom: 1px solid var(--bd); flex: none; }
  .switch { display: inline-flex; }
  .scan { flex: 1; min-height: 0; display: flex; flex-direction: column; gap: 0; align-items: stretch; }
  .scan.v-scan .scan-list, .scan.v-list .scan-cam { display: none; }
  .scan-cam { flex: 1; min-height: 0; display: flex; flex-direction: column; gap: 0; }
  .cam { flex: 1; min-height: 0; aspect-ratio: auto; border-radius: 0; box-shadow: none; }
  .hint { display: none; }
  .toast-inline { margin: .6rem .8rem; }
  .scan-list { flex: 1; min-height: 0; overflow-y: auto; padding: .8rem; }
  .actionbar { position: static; margin: 0; flex: none; }
  .actionbar.v-scan:not(.has-dest) { display: none; }   /* con destino, mover aquí está siempre a un toque */
  .dest { max-width: none; margin: 0; border-radius: 0; border-width: 0 0 1px; flex: none; }
}
</style>
