<script setup lang="ts">
// Controles flotantes sobre el lienzo 3D: buscador, vistas, panel lateral del nivel elegido y barra de "Editar plano".
// No sabe nada de Three.js: recibe datos y emite intenciones; Warehouse3DViewer.vue las ejecuta.
import { computed, ref, watch } from 'vue'
import { Search, X, Plane, Rotate3d, Maximize, PencilRuler, Move, RotateCw, Lock, FolderInput, Plus, ExternalLink, MapPin } from 'lucide-vue-next'
import { api } from '../api'
import { statusLabel } from '../statuses'
import StatusBadge from './StatusBadge.vue'
import type { Asset, Page } from '../types'
import type { WhFloor, WhTarget } from '../warehouse/mapper'
import type { ViewMode } from '../warehouse/useWarehouse3D'

const props = defineProps<{
  targets: WhTarget[]                       // ubicaciones dibujadas, para buscarlas por nombre o código
  view: ViewMode; editing: boolean; canEdit: boolean; canMove: boolean
  drawer: { target: WhTarget; assets: Asset[]; total: number; loading: boolean } | null
  moving: Asset[] | null                     // herramientas esperando que se toque el nivel de destino
  transformMode: 'translate' | 'rotate'
  floors: WhFloor[]; floor: number | 'all'
}>()
const emit = defineEmits<{
  asset: [a: Asset]; location: [t: WhTarget]; view: [m: ViewMode | 'reset']
  edit: [on: boolean]; transform: [m: 'translate' | 'rotate']
  closeDrawer: []; move: [assets: Asset[]]; cancelMove: []; register: [t: WhTarget]; floor: [f: number | 'all']
}>()

// --- buscador: herramientas (API) y ubicaciones (del propio plano) ---
const q = ref(''), open = ref(false)
const assets = ref<Asset[]>([])
let seq = 0, timer: ReturnType<typeof setTimeout> | undefined
watch(q, v => {
  clearTimeout(timer)
  if (!v.trim()) { assets.value = []; return }
  timer = setTimeout(async () => {
    const mine = ++seq
    const r = await api.get<Page<Asset>>(`/assets?size=8&q=${encodeURIComponent(v.trim())}`).catch(() => null)
    if (mine === seq && r) assets.value = r.items
  }, 180)
})
const norm = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const places = computed(() => {
  const n = norm(q.value.trim())
  return n ? props.targets.filter(t => norm(t.label).includes(n) || (t.code && norm(t.code).includes(n))).slice(0, 5) : []
})
function pickAsset(a: Asset) { emit('asset', a); q.value = ''; open.value = false }
function pickPlace(t: WhTarget) { emit('location', t); q.value = ''; open.value = false }

// --- panel lateral ---
const selected = ref(new Set<number>())
watch(() => props.drawer?.target.locationId, () => { selected.value = new Set() })
function toggle(id: number) { const s = new Set(selected.value); if (s.has(id)) s.delete(id); else s.add(id); selected.value = s }
const chosen = computed(() => props.drawer?.assets.filter(a => selected.value.has(a.id)) ?? [])
</script>

<template>
  <div class="hud" :class="{ editing }">
    <!-- buscador (mientras se arma el plano estorba: se oculta) -->
    <div v-show="!editing" class="search glass" :class="{ open: open && (assets.length || places.length) }">
      <Search :size="18" class="ico" />
      <input v-model="q" placeholder="Buscar herramienta, estante o código…" autocomplete="off" autocorrect="off" spellcheck="false" enterkeyhint="search"
             @focus="open = true" @blur="open = false" @keydown.esc="q = ''" />
      <button v-if="q" class="icon" title="Limpiar" @mousedown.prevent="q = ''"><X :size="16" /></button>
      <div v-if="open && (assets.length || places.length)" class="results">
        <button v-for="a in assets" :key="'a' + a.id" class="res" @mousedown.prevent="pickAsset(a)">
          <b>{{ a.code }}</b><span>{{ a.name }}</span>
          <small>{{ a.locationPath ?? 'Sin ubicación' }}</small>
        </button>
        <button v-for="t in places" :key="'l' + t.locationId" class="res place" @mousedown.prevent="pickPlace(t)">
          <MapPin :size="14" /><b>{{ t.code ?? t.label }}</b><span>{{ t.label }}</span><small>{{ t.path }}</small>
        </button>
      </div>
    </div>

    <!-- vistas -->
    <div class="views glass">
      <button :class="{ on: view === 'aerial' }" title="Vista aérea" @click="emit('view', 'aerial')"><Plane :size="18" /><span>Aérea</span></button>
      <button :class="{ on: view === 'free' }" title="Vista libre" @click="emit('view', 'free')"><Rotate3d :size="18" /><span>Libre</span></button>
      <button title="Ver todo" @click="emit('view', 'reset')"><Maximize :size="18" /><span>Reset</span></button>
      <template v-if="canEdit">
        <span class="sep" />
        <button :class="{ on: editing, warn: editing }" :title="editing ? 'Terminar de armar el plano' : 'Crear local, pisos, almacenes y estantes, y acomodarlos'" @click="emit('edit', !editing)">
          <component :is="editing ? Lock : PencilRuler" :size="18" /><span>{{ editing ? 'Listo' : 'Armar plano' }}</span>
        </button>
      </template>
    </div>

    <!-- pisos, como los botones de un ascensor: el de arriba es el más alto -->
    <div v-if="floors.length" class="floors glass" aria-label="Pisos">
      <button :class="{ on: floor === 'all' }" title="Ver todos los pisos" @click="emit('floor', 'all')">Todos</button>
      <button v-for="f in [...floors].reverse()" :key="f.id" :class="{ on: floor === f.id }" :title="f.name" @click="emit('floor', f.id)">{{ f.name }}</button>
    </div>

    <!-- barra de edición del plano -->
    <div v-if="editing" class="editbar glass">
      <span class="hint">Toque un rack y arrástrelo. Se guarda al soltar.</span>
      <button :class="{ on: transformMode === 'translate' }" title="Mover" @click="emit('transform', 'translate')"><Move :size="16" /><span>Mover</span></button>
      <button :class="{ on: transformMode === 'rotate' }" title="Girar" @click="emit('transform', 'rotate')"><RotateCw :size="16" /><span>Girar</span></button>
    </div>

    <!-- elegir destino -->
    <div v-if="moving" class="editbar glass pickbar">
      <FolderInput :size="18" />
      <span>Toque el nivel de destino para {{ moving.length === 1 ? moving[0].code : `las ${moving.length} herramientas` }}</span>
      <button @click="emit('cancelMove')">Cancelar</button>
    </div>

    <!-- panel lateral -->
    <transition name="slide">
      <aside v-if="drawer && !moving" class="drawer glass">
        <header>
          <div>
            <span class="code">{{ drawer.target.code ?? 'Sin código' }}</span>
            <h3>{{ drawer.target.label }}</h3>
            <small>{{ drawer.target.path }}</small>
          </div>
          <button class="icon" title="Cerrar" @click="emit('closeDrawer')"><X :size="18" /></button>
        </header>
        <div class="acts">
          <button v-if="canMove" class="primary" :disabled="!chosen.length" @click="emit('move', chosen)"><FolderInput :size="16" /> Mover{{ chosen.length ? ` (${chosen.length})` : '' }}</button>
          <button v-if="canMove" @click="emit('register', drawer.target)"><Plus :size="16" /> Registrar aquí</button>
          <router-link class="link" :to="'/locations/' + drawer.target.locationId"><ExternalLink :size="14" /> Abrir</router-link>
        </div>
        <p v-if="drawer.loading" class="muted pad">Cargando…</p>
        <p v-else-if="!drawer.assets.length" class="muted pad">Aquí no hay herramientas.</p>
        <ul v-else>
          <li v-for="a in drawer.assets" :key="a.id" :class="{ sel: selected.has(a.id) }">
            <input v-if="canMove" type="checkbox" :checked="selected.has(a.id)" :aria-label="`Elegir ${a.code}`" @change="toggle(a.id)" />
            <div class="info">
              <router-link :to="'/assets/' + a.id"><b>{{ a.code }}</b> · {{ a.name }}</router-link>
              <small v-if="a.locationId !== drawer.target.locationId">{{ a.locationName }}</small>
            </div>
            <StatusBadge :status="a.status" :title="statusLabel(a.status)" />
          </li>
        </ul>
        <p v-if="drawer.total > drawer.assets.length" class="muted pad">Se muestran {{ drawer.assets.length }} de {{ drawer.total }}.</p>
      </aside>
    </transition>
  </div>
</template>

<style scoped>
.hud { position: absolute; inset: 0; pointer-events: none; }
.hud > * { pointer-events: auto; }
.glass { background: rgba(255, 255, 255, .72); backdrop-filter: blur(14px) saturate(1.4); -webkit-backdrop-filter: blur(14px) saturate(1.4); border: 1px solid rgba(255, 255, 255, .6); box-shadow: 0 10px 30px rgba(16, 24, 40, .18); }
button { display: inline-flex; align-items: center; gap: .35rem; }
.icon { padding: .3rem; border: 0; background: none; color: var(--muted); }

.search { position: absolute; top: 1rem; left: 50%; transform: translateX(-50%); width: min(560px, calc(100% - 2rem)); display: flex; align-items: center; gap: .5rem; padding: .3rem .5rem .3rem .9rem; border-radius: 14px; }
.search.open { border-radius: 14px 14px 0 0; }
.search .ico { color: var(--muted); flex: none; }
.search input { border: 0; background: none; padding: .55rem .2rem; font-size: 1rem; }
.search input:focus { outline: none; }
.results { position: absolute; top: 100%; left: -1px; right: -1px; max-height: 60vh; overflow: auto; background: rgba(255, 255, 255, .96); border-radius: 0 0 14px 14px; box-shadow: 0 16px 30px rgba(16, 24, 40, .2); }
.res { width: 100%; display: grid; grid-template-columns: auto 1fr; column-gap: .6rem; text-align: left; border: 0; border-top: 1px solid var(--bd); border-radius: 0; padding: .6rem .9rem; background: none; }
.res small { grid-column: 1 / -1; color: var(--muted); }
.res.place { grid-template-columns: auto auto 1fr; color: var(--c); }
.res.place span, .res.place small { color: var(--text); } .res.place small { color: var(--muted); }
.res:hover { background: var(--c-soft); }

.views { position: absolute; left: 1rem; bottom: 1rem; display: flex; gap: .25rem; padding: .3rem; border-radius: 14px; }
.views button { border: 0; background: none; padding: .5rem .7rem; border-radius: 10px; font-weight: 600; color: #3b4658; }
.views button.on { background: #172033; color: #fff; }
.views button.warn { background: var(--c); }
.floors { position: absolute; left: 1rem; top: 50%; transform: translateY(-50%); display: grid; gap: .2rem; padding: .3rem; border-radius: 14px; max-height: 60%; overflow: auto; }
.floors button { justify-content: center; border: 0; background: none; padding: .5rem .8rem; border-radius: 10px; font-weight: 600; color: #3b4658; white-space: nowrap; }
.floors button.on { background: #172033; color: #fff; }
.views .sep { width: 1px; background: var(--bd); margin: .3rem .15rem; }

.editbar { position: absolute; top: 1rem; left: 50%; transform: translateX(-50%); display: flex; align-items: center; gap: .5rem; padding: .45rem .5rem .45rem .9rem; border-radius: 12px; font-size: .88rem; font-weight: 600; white-space: nowrap; }
.editbar button { padding: .4rem .7rem; gap: .35rem; }
.editbar button.on { background: #172033; color: #fff; border-color: #172033; }
.pickbar { top: 5rem; background: rgba(154, 27, 58, .92); color: #fff; border-color: transparent; }

.drawer { position: absolute; top: 1rem; right: 1rem; bottom: 1rem; width: min(380px, calc(100% - 2rem)); border-radius: 16px; display: flex; flex-direction: column; overflow: hidden; }
.drawer header { display: flex; justify-content: space-between; gap: .5rem; padding: 1rem 1rem .6rem; }
.drawer h3 { margin: .1rem 0; } .drawer header small { color: var(--muted); }
.code { font-family: ui-monospace, Consolas, monospace; font-weight: 700; color: var(--c); }
.acts { display: flex; flex-wrap: wrap; align-items: center; gap: .4rem; padding: 0 1rem .8rem; border-bottom: 1px solid var(--bd); }
.acts .primary { background: var(--c); color: #fff; border-color: var(--c); }
.acts .link { margin-left: auto; display: inline-flex; align-items: center; gap: .3rem; font-size: .88rem; font-weight: 600; }
.drawer ul { list-style: none; margin: 0; padding: .3rem 0; overflow: auto; flex: 1; }
.drawer li { display: grid; grid-template-columns: auto 1fr auto; gap: .6rem; align-items: center; padding: .55rem 1rem; }
.drawer li.sel { background: var(--c-soft); }
.drawer li .info { display: grid; min-width: 0; }
.drawer li .info a { color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.drawer li small { color: var(--muted); }
.pad { padding: .8rem 1rem; margin: 0; }
.slide-enter-active, .slide-leave-active { transition: transform .22s ease, opacity .22s; }
.slide-enter-from, .slide-leave-to { transform: translateX(24px); opacity: 0; }

@media (max-width: 700px) {
  .views span { display: none; }
  .floors { top: 7.6rem; transform: none; left: .6rem; }
  .floors button { padding: .4rem .55rem; font-size: .8rem; }
  .editbar { top: 4.4rem; white-space: normal; width: calc(100% - 2rem); flex-wrap: wrap; }
  .drawer { top: auto; left: 0; right: 0; bottom: 0; width: 100%; max-height: 55%; border-radius: 16px 16px 0 0; }
  .views { bottom: auto; top: 4.4rem; }
  .drawer ~ .views, .hud:has(.drawer) .views { display: none; }
  /* armando el plano: vistas arriba a la izquierda, Mover/Girar arriba a la derecha (solo iconos), pisos debajo */
  .editing .views { top: .6rem; left: .6rem; }
  .editing .editbar { top: .6rem; left: auto; right: .6rem; transform: none; width: auto; padding: .3rem; }
  .editing .editbar .hint, .editing .editbar button span { display: none; }
  .editing .floors { top: 4.4rem; }
}
/* pantallas bajas (celular horizontal): pisos en una fila abajo a la derecha, vistas solo con iconos */
@media (max-height: 500px) and (min-width: 701px) {
  .views span { display: none; }
  .floors { top: auto; bottom: 1rem; right: 1rem; left: auto; transform: none; grid-auto-flow: column; max-width: 50%; }
  .floors button { padding: .4rem .6rem; font-size: .82rem; }
  .hud:has(.drawer) .floors { display: none; }
  .editing .editbar { left: auto; right: 1rem; transform: none; padding: .3rem; }
  .editing .editbar .hint, .editing .editbar button span { display: none; }
}
</style>
