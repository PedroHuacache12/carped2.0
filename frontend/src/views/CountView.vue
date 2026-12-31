<script setup lang="ts">
// Un conteo: se escanea lo que hay físicamente y se ve qué falta y qué sobra. Cerrado, queda como reporte de solo lectura.
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Camera, CameraOff, Flashlight, FlashlightOff, Keyboard, ScanLine, Undo2 } from 'lucide-vue-next'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import EmptyState from '../components/EmptyState.vue'
import { api, errorMessage, type ApiError } from '../api'
import { ask } from '../confirm'
import { parseScan } from '../qr'
import { can } from '../session'
import { useScanner } from '../useScanner'
import type { CountDetail, CountItem, CountScan } from '../types'

const route = useRoute()
const d = ref<CountDetail | null>(null)
const error = ref('')
const tab = ref<'found' | 'missing' | 'unexpected'>('missing')
const manual = ref('')
const markLost = ref(false)
const working = ref(false)
const notice = ref<{ type: 'ok' | 'warn' | 'err'; text: string } | null>(null)
let noticeTimer: ReturnType<typeof setTimeout> | undefined
function say(type: 'ok' | 'warn' | 'err', text: string) {
  notice.value = { type, text }; clearTimeout(noticeTimer); noticeTimer = setTimeout(() => (notice.value = null), 3500)
}

const open = computed(() => d.value?.count.status === 'OPEN')
const editable = computed(() => open.value && can('asset:write'))
const expected = computed(() => d.value ? d.value.count.found + d.value.count.missing : 0)
const pct = computed(() => expected.value ? Math.round(100 * (d.value!.count.found / expected.value)) : 0)
const tabs = computed(() => [
  { v: 'found' as const, l: 'Encontradas', n: d.value?.found.length ?? 0 },
  { v: 'missing' as const, l: 'No escaneadas', n: d.value?.missing.length ?? 0 },
  { v: 'unexpected' as const, l: 'Inesperadas', n: d.value?.unexpected.length ?? 0 },
])
const items = computed<CountItem[]>(() => d.value?.[tab.value] ?? [])
const fmt = (s: string | null) => s ? new Date(s).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' }) : ''

const { video, error: camError, cameraOn, starting, torchOk, torchOn, startCamera, stopCamera, toggleTorch: torch } = useScanner(t => void scan(t))
const toggleTorch = async () => { if (!(await torch())) say('warn', 'Esta cámara no permite usar la linterna.') }

async function load() {
  try { d.value = await api.get<CountDetail>(`/counts/${route.params.id}`) } catch (e) { error.value = errorMessage(e) }
}
watch(() => route.params.id, async () => {
  stopCamera(); d.value = null; error.value = ''
  await load()
  if (editable.value) { await nextTick(); void startCamera() }
}, { immediate: true })

let busy = false
async function scan(text: string) {
  if (busy || !editable.value) return
  const t = parseScan(text)
  if (!t || t.kind === 'location') { say('err', 'Escanee la etiqueta de una herramienta (no la de un estante).'); return }
  busy = true
  try {
    const r = await api.post<CountScan>(`/counts/${route.params.id}/scan`, { code: 'publicId' in t ? t.publicId : t.code })
    if (r.alreadyScanned) say('warn', `${r.code} ya estaba contada.`)
    else if (r.result === 'INESPERADA') say('warn', `${r.code} · ${r.name}: registrada en ${r.locationPath ?? 'ninguna ubicación'}.`)
    else say('ok', `${r.code} · ${r.name}`)
    navigator.vibrate?.(r.result === 'ENCONTRADA' && !r.alreadyScanned ? 60 : [40, 60, 40])
    await load()
  } catch (e) { say('err', errorMessage(e)) } finally { busy = false }
}
const addManual = async () => { const m = manual.value; manual.value = ''; if (m.trim()) await scan(m) }

async function act(fn: () => Promise<unknown>) {
  working.value = true
  try { await fn() } catch (e) {
    const f = (e as ApiError).failures
    say('err', f?.length ? f.map(x => x.message).join(' · ') : errorMessage(e))
  } finally { working.value = false }
}
const undo = (a: CountItem) => act(async () => { await api.del(`/counts/${route.params.id}/scan/${a.assetId}`); await load() })
const moveHere = (ids: number[]) => act(async () => {
  d.value = await api.post<CountDetail>(`/counts/${route.params.id}/move-here`, { assetIds: ids })
  say('ok', `${ids.length} movida${ids.length === 1 ? '' : 's'} a ${d.value.count.locationPath}`)
})

async function close() {
  const n = d.value!.missing.length
  const text = !n ? 'Todas las herramientas esperadas fueron encontradas. El resultado quedará guardado y ya no se podrá escanear.'
    : markLost.value ? `Las ${n} herramientas no escaneadas se marcarán como PERDIDAS (queda en su historial). Ya no se podrá escanear.`
    : `Quedan ${n} sin escanear: no se cambiará su estado. El resultado quedará guardado y ya no se podrá escanear.`
  if (!(await ask({ title: '¿Cerrar el conteo?', text, confirmText: 'Cerrar conteo', danger: markLost.value && n > 0 }))) return
  await act(async () => {
    d.value = await api.post<CountDetail>(`/counts/${route.params.id}/close`, { markMissingAsLost: markLost.value })
    stopCamera()
    say('ok', 'Conteo cerrado')
  })
}
</script>

<template>
  <PageHeader :title="d ? `Conteo #${d.count.id}` : 'Conteo'" :subtitle="d?.count.locationPath" />
  <p v-if="error" class="err">{{ error }}</p>

  <template v-if="d">
    <div class="card summary">
      <div class="info">
        <StatusBadge :status="open ? 'ACTIVE' : 'INACTIVE'" :label="open ? 'Abierto' : 'Cerrado'" />
        <small class="muted">Iniciado {{ fmt(d.count.startedAt) }} por {{ d.count.startedBy }}<template v-if="d.count.closedAt"> · cerrado {{ fmt(d.count.closedAt) }} por {{ d.count.closedBy }}</template></small>
        <small v-if="d.count.notes" class="muted">{{ d.count.notes }}</small>
      </div>
      <div class="progress">
        <b>{{ d.count.found }} de {{ expected }} encontradas</b>
        <div class="bar"><i :style="{ width: pct + '%' }"></i></div>
        <small v-if="d.count.unexpected" class="muted">{{ d.count.unexpected }} inesperada{{ d.count.unexpected === 1 ? '' : 's' }}</small>
      </div>
    </div>

    <section v-if="editable" class="scanbox">
      <div class="cam" :class="{ off: !cameraOn }">
        <video ref="video" playsinline muted></video>
        <template v-if="cameraOn">
          <div class="cam-tools">
            <button v-if="torchOk" type="button" class="round" :class="{ on: torchOn }" :title="torchOn ? 'Apagar linterna' : 'Encender linterna'" @click="toggleTorch"><component :is="torchOn ? FlashlightOff : Flashlight" :size="20" /></button>
            <button type="button" class="round" title="Apagar cámara" @click="stopCamera"><CameraOff :size="20" /></button>
          </div>
        </template>
        <div v-else class="placeholder">
          <ScanLine :size="34" />
          <p>{{ camError || (starting ? 'Esperando el permiso: acepte el aviso de cámara de su navegador.' : 'La cámara está apagada') }}</p>
          <button class="primary" :disabled="starting" @click="startCamera"><Camera :size="18" /> {{ starting ? 'Solicitando…' : camError ? 'Reintentar' : 'Activar cámara' }}</button>
        </div>
      </div>
      <form class="manual" @submit.prevent="addManual">
        <Keyboard :size="18" class="ico" />
        <input v-model="manual" placeholder="¿Sin cámara? Código HER-000123" autocomplete="off" autocapitalize="characters" autocorrect="off" spellcheck="false" enterkeyhint="done" />
        <button class="primary">Contar</button>
      </form>
    </section>
    <transition name="pop"><p v-if="notice" class="toast" :class="notice.type">{{ notice.text }}</p></transition>

    <div class="tabs">
      <button v-for="t in tabs" :key="t.v" :class="{ on: tab === t.v }" @click="tab = t.v">{{ t.l }}<span>{{ t.n }}</span></button>
    </div>
    <div v-if="tab === 'unexpected' && editable && items.length" class="bulk">
      <span class="muted">Estaban registradas en otro lugar. Si de verdad están aquí, muévalas.</span>
      <button class="primary" :disabled="working" @click="moveHere(items.map(i => i.assetId))">Mover todas aquí ({{ items.length }})</button>
    </div>
    <div v-if="items.length" class="card">
      <div v-for="a in items" :key="a.assetId" class="item">
        <div class="info">
          <span><router-link :to="'/assets/' + a.assetId"><b>{{ a.code }}</b></router-link> · {{ a.name }}</span>
          <small class="muted">{{ a.locationPath ?? 'Sin ubicación' }}<template v-if="a.scannedAt"> · {{ fmt(a.scannedAt) }}</template></small>
        </div>
        <StatusBadge :status="a.status" />
        <div v-if="editable && a.result !== 'NO_ESCANEADA'" class="row-acts">
          <button v-if="a.result === 'INESPERADA'" :disabled="working" @click="moveHere([a.assetId])">Mover aquí</button>
          <button class="icon-btn" title="Deshacer escaneo" :disabled="working" @click="undo(a)"><Undo2 :size="16" /></button>
        </div>
      </div>
    </div>
    <div v-else class="card"><EmptyState :text="tab === 'found' ? 'Aún no se encontró ninguna.' : tab === 'missing' ? 'No falta ninguna.' : 'No hay herramientas inesperadas.'" /></div>

    <div v-if="editable" class="closebar">
      <label class="check"><input v-model="markLost" type="checkbox" /> Marcar las no escaneadas ({{ d.missing.length }}) como perdidas</label>
      <button class="primary" :disabled="working" @click="close">Cerrar conteo</button>
    </div>
  </template>
</template>

<style scoped>
.summary { display: flex; flex-wrap: wrap; gap: 1rem; justify-content: space-between; align-items: center; margin-bottom: 1rem; }
.summary .info { display: grid; gap: .25rem; justify-items: start; }
.progress { display: grid; gap: .3rem; min-width: 220px; flex: 0 1 320px; }
.bar { height: 10px; border-radius: 99px; background: var(--c-soft); overflow: hidden; }
.bar i { display: block; height: 100%; background: var(--c); transition: width .3s; }
.scanbox { display: grid; gap: .6rem; max-width: 520px; margin-bottom: 1rem; }
.cam { position: relative; background: #0b1220; border-radius: 16px; overflow: hidden; aspect-ratio: 4 / 3; box-shadow: var(--shadow); }
.cam video { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; display: block; }
.cam.off video { display: none; }
.placeholder { position: absolute; inset: 0; display: grid; place-content: center; justify-items: center; gap: .6rem; padding: 1rem; text-align: center; color: #c9d1e0; }
.placeholder p { margin: 0; font-size: .9rem; max-width: 30ch; }
.placeholder .primary { display: inline-flex; align-items: center; gap: .45rem; }
.cam-tools { position: absolute; top: .7rem; right: .7rem; display: flex; gap: .5rem; }
.round { width: 40px; height: 40px; min-height: 0; padding: 0; border-radius: 50%; border: 0; display: grid; place-items: center; background: #0008; color: #fff; }
.round.on { background: #fff; color: #111; }
.manual { display: flex; min-width: 0; align-items: center; gap: .5rem; background: var(--surface); border: 1px solid var(--bd); border-radius: 12px; padding: .35rem .35rem .35rem .75rem; }
.manual .ico { color: var(--muted); flex: none; }
.manual input { border: 0; padding: .45rem .2rem; min-width: 0; flex: 1; }
.manual input:focus { outline: none; }
.toast { position: sticky; top: .5rem; z-index: 5; max-width: 520px; margin: 0 0 1rem; padding: .6rem .9rem; border-radius: 12px; font-weight: 600; font-size: .9rem; color: #fff; background: #1b8a4b; }
.toast.warn { background: #b7791f; } .toast.err { background: #d33a3a; }
.pop-enter-active, .pop-leave-active { transition: opacity .2s; }
.pop-enter-from, .pop-leave-to { opacity: 0; }
.bulk { display: flex; flex-wrap: wrap; gap: .6rem; align-items: center; justify-content: space-between; margin-bottom: .6rem; }
.item { display: grid; grid-template-columns: 1fr auto auto; gap: .6rem; align-items: center; padding: .6rem 0; border-bottom: 1px solid var(--bd); }
.item:last-of-type { border-bottom: 0; }
.info { display: grid; min-width: 0; line-height: 1.35; }
.info small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.row-acts { display: flex; gap: .4rem; align-items: center; }
.icon-btn { width: 32px; height: 32px; min-height: 0; padding: 0; display: grid; place-items: center; border-radius: 8px; border: 1px solid var(--bd); color: var(--muted); background: var(--surface); }
.closebar { position: sticky; bottom: 0; display: flex; flex-wrap: wrap; gap: .6rem; align-items: center; justify-content: space-between; margin: 1rem -1rem -1rem; padding: .8rem 1rem; background: var(--surface); border-top: 1px solid var(--bd); }
.check { display: flex; flex-direction: row; align-items: center; gap: .4rem; font-weight: 500; }
.check input { width: auto; }
@media (max-width: 900px) { .item { grid-template-columns: 1fr auto; } .row-acts { grid-column: 1 / -1; justify-content: flex-end; } }
</style>
