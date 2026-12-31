<script setup lang="ts">
// Visor 3D del almacén: dónde está cada herramienta, a pantalla completa.
// Conecta tres piezas: el motor (useWarehouse3D), el HUD (WarehouseHudOverlay) y la API (api.ts).
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import WarehouseHudOverlay from './WarehouseHudOverlay.vue'
import WarehouseBuilder, { type PlaceRack } from './WarehouseBuilder.vue'
import AssetForm from './AssetForm.vue'
import { api, errorMessage } from '../api'
import { ask } from '../confirm'
import { can } from '../session'
import { toWarehouseModel, type WarehouseModel, type WhTarget } from '../warehouse/mapper'
import { useWarehouse3D, type Pick } from '../warehouse/useWarehouse3D'
import type { Asset, LocationNode, Page } from '../types'

const route = useRoute()
const el = ref<HTMLElement | null>(null)
const model = ref<WarehouseModel | null>(null)
const error = ref(''), toast = ref('')
const drawer = ref<{ target: WhTarget; assets: Asset[]; total: number; loading: boolean } | null>(null)
const moving = ref<Asset[] | null>(null)
const registerAt = ref<WhTarget | null>(null)
const transformMode = ref<'translate' | 'rotate'>('translate')
const spot = ref<{ asset: Asset | null; photo: string }>({ asset: null, photo: '' })   // contenido del badge
const canEdit = can('location:manage'), canMove = can('asset:write')

const engine = useWarehouse3D(el, { onPick, onRackMoved, onGround })

// --- Armar plano: colocar estantes tocando el suelo ---
const placing = ref<PlaceRack | null>(null)
/** "Estante N" con el primer número libre en todo el almacén: así nunca hay dos con el mismo nombre. */
const nextName = computed(() => {
  const used = new Set((model.value?.racks ?? []).map(r => r.name.toLowerCase()))
  let n = 1; while (used.has(`estante ${n}`)) n++
  return `Estante ${n}`
})
function startPlacing(p: PlaceRack) { placing.value = p; engine.startPlacing(p.floorId) }
function stopPlacing() { placing.value = null; engine.stopPlacing() }
async function onGround(x: number, z: number) {
  const p = placing.value
  if (!p) return
  const name = nextName.value
  try {
    const rack = await api.post<LocationNode>('/locations', { parentId: p.parentId, typeId: p.typeId, name })
    await api.post(`/locations/${rack.id}/levels`, { count: p.levels })
    await api.put(`/locations/${rack.id}/layout`, { x, z, rotY: 0 })
    say(`${name} creado`)
    await load()
  } catch (e) { say(errorMessage(e)) }
}

// Herramientas de cada nivel, en orden de registro (el mismo de las cajas): se piden al pasar el mouse la primera vez
const levelAssets = ref<Record<number, Asset[] | null>>({})
watch(() => engine.hovered.value, h => {
  if (h?.item == null || h.levelId in levelAssets.value) return
  levelAssets.value[h.levelId] = null
  api.get<Page<Asset>>(`/assets?locationId=${h.levelId}&size=100`)
    .then(r => { levelAssets.value[h.levelId] = r.items.filter(a => a.locationId === h.levelId).sort((a, b) => a.id - b.id) })
    .catch(() => { delete levelAssets.value[h.levelId] })
})
const tip = computed(() => {
  const h = engine.hovered.value
  if (!h) return ''
  if (h.item == null) return model.value?.targets.get(h.levelId)?.path ?? ''
  const list = levelAssets.value[h.levelId]
  if (!list) return 'Cargando…'
  const a = list[h.item]
  return a ? `${a.code} · ${a.name}` : ''
})
const targets = computed(() => (model.value ? [...model.value.targets.values()] : []))

async function load(first = false) {
  try {
    model.value = toWarehouseModel(await api.get<LocationNode[]>('/locations/tree'))
    await engine.build(model.value)
    if (first) {
      engine.setView('reset')
      const id = Number(route.query.locationId)               // /warehouse-3d?locationId=12 llega enfocado
      if (id) await openLocation(id)
    }
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(() => { engine.init(); load(true) })

function say(text: string) { toast.value = text; setTimeout(() => { if (toast.value === text) toast.value = '' }, 3200) }

// --- elegir un nivel, una herramienta o una ubicación ---
async function openLocation(locationId: number) {
  const t = model.value?.targets.get(locationId)
  if (!t) { say('Esa ubicación no está en el plano'); return }
  engine.focus(locationId)
  drawer.value = { target: t, assets: drawer.value?.target.locationId === locationId ? drawer.value.assets : [], total: 0, loading: true }
  try {
    const r = await api.get<Page<Asset>>(`/assets?locationId=${locationId}&size=100`)
    if (drawer.value?.target.locationId === locationId) drawer.value = { target: t, assets: r.items, total: r.total, loading: false }
  } catch (e) { say(errorMessage(e)); if (drawer.value) drawer.value.loading = false }
}
async function onAsset(a: Asset) {
  if (!a.locationId) { say(`${a.code} no tiene ubicación todavía`); return }
  spot.value = { asset: a, photo: '' }
  await openLocation(a.locationId)
  // Las cajas del nivel van en orden de registro: la de esta herramienta es la que brilla
  const ids = (drawer.value?.assets ?? []).filter(x => x.locationId === a.locationId).map(x => x.id).sort((x, y) => x - y)
  if (ids.includes(a.id)) engine.markItem(a.locationId, ids.indexOf(a.id))
  if (a.photoAttachmentId) spot.value.photo = await api.blobUrl(`/attachments/${a.photoAttachmentId}/content`).catch(() => '')
}
function onLocation(t: WhTarget) { spot.value = { asset: null, photo: '' }; engine.markItem(null); openLocation(t.locationId) }
function onPick(p: Pick) {
  if (moving.value) { void finishMove(p.levelId); return }
  spot.value = { asset: null, photo: '' }
  engine.markItem(null)
  openLocation(p.levelId)
}
function closeDrawer() { drawer.value = null; spot.value = { asset: null, photo: '' }; engine.markItem(null); engine.focus(null, false) }

// --- mover tocando el nivel de destino ---
function startMove(list: Asset[]) { moving.value = list; engine.focus(null, false) }
async function finishMove(levelId: number) {
  const list = moving.value!, t = model.value!.targets.get(levelId)!
  if (!(await ask({ title: `¿Mover a ${t.label}?`, text: `${list.length === 1 ? list[0].code + ' · ' + list[0].name : list.length + ' herramientas'} → ${t.path}`, confirmText: 'Mover' }))) return
  try {
    await api.post('/assets/move', { assetIds: list.map(a => a.id), toLocationId: levelId, notes: 'Desde el plano 3D' })
    moving.value = null
    levelAssets.value = {}
    say(`${list.length === 1 ? list[0].code : list.length + ' herramientas'} movida${list.length === 1 ? '' : 's'} a ${t.label}`)
    await load()
    await openLocation(levelId)
  } catch (e) { say(errorMessage(e)) }
}

// --- Editar plano: guardar la posición del rack al soltarlo ---
function setEditing(on: boolean) { if (on) closeDrawer(); else stopPlacing(); engine.setEditing(on); if (on) engine.setTransformMode(transformMode.value) }
function setTransform(m: 'translate' | 'rotate') { transformMode.value = m; engine.setTransformMode(m) }
async function onRackMoved(rackId: number, x: number, z: number, rotY: number) {
  try {
    await api.put(`/locations/${rackId}/layout`, { x, z, rotY: ((rotY % 360) + 360) % 360 })
    say('Posición guardada')
  } catch (e) { say(errorMessage(e)) }
}

async function registered() { registerAt.value = null; levelAssets.value = {}; await load(); if (drawer.value) await openLocation(drawer.value.target.locationId) }
</script>

<template>
  <div class="wh3d">
    <div ref="el" class="canvas" />

    <WarehouseHudOverlay :targets="targets" :view="engine.view.value" :editing="engine.editing.value" :can-edit="canEdit" :can-move="canMove"
      :drawer="drawer" :moving="moving" :transform-mode="transformMode" :floors="model?.floors ?? []" :floor="engine.floor.value" @floor="engine.setFloor($event)"
      @asset="onAsset" @location="onLocation" @view="engine.setView" @edit="setEditing" @transform="setTransform"
      @close-drawer="closeDrawer" @move="startMove" @cancel-move="moving = null" @register="registerAt = $event" />

    <!-- badge sobre el nivel enfocado -->
    <div v-if="engine.focused.value && engine.badge.value.visible && !moving" class="badge" :style="{ left: engine.badge.value.x + 'px', top: engine.badge.value.y + 'px' }">
      <img v-if="spot.photo" :src="spot.photo" alt="" />
      <div>
        <b class="code">{{ engine.focused.value.code ?? engine.focused.value.label }}</b>
        <span v-if="spot.asset">{{ spot.asset.code }} · {{ spot.asset.name }}</span>
        <span v-else>{{ engine.focused.value.label }}</span>
      </div>
    </div>

    <div v-if="tip && !engine.editing.value" class="tip" :class="{ item: engine.hovered.value?.item != null }">{{ tip }}</div>
    <transition name="fade"><div v-if="toast" class="toast">{{ toast }}</div></transition>
    <div v-if="error" class="empty"><p class="err">{{ error }}</p></div>
    <div v-else-if="model && !model.racks.length && !engine.editing.value" class="empty">
      <p><b>Todavía no hay estantes para dibujar.</b></p>
      <button v-if="canEdit" class="primary" @click="setEditing(true)">Armar el plano</button>
      <p v-else class="muted">Pida a un administrador que arme el plano del almacén.</p>
    </div>
    <WarehouseBuilder v-if="model && engine.editing.value" :model="model" :floor="engine.floor.value" :placing="placing" :next-name="nextName"
      @changed="load()" @place="startPlacing" @stop-placing="stopPlacing" @close="setEditing(false)" />

    <AssetForm v-if="registerAt" :location-id="registerAt.locationId" @close="registerAt = null" @saved="registered" @batch="registered" />
  </div>
</template>

<style scoped>
.wh3d { position: absolute; inset: 0; overflow: hidden; background: #dfe4ea; }
.canvas { position: absolute; inset: 0; }
.canvas :deep(canvas) { display: block; touch-action: none; }
.badge { position: absolute; transform: translate(-50%, calc(-100% - 14px)); display: flex; align-items: center; gap: .6rem; padding: .45rem .8rem .45rem .45rem; border-radius: 12px; background: #172033; color: #fff; box-shadow: 0 10px 24px rgba(16, 24, 40, .35); pointer-events: none; white-space: nowrap; max-width: 320px; }
.badge::after { content: ''; position: absolute; left: 50%; bottom: -6px; transform: translateX(-50%) rotate(45deg); width: 12px; height: 12px; background: #172033; }
.badge img { width: 44px; height: 44px; object-fit: cover; border-radius: 8px; }
.badge div { display: grid; min-width: 0; padding-left: .35rem; }
.badge .code { font-family: ui-monospace, Consolas, monospace; color: #ffb020; }
.badge span { font-size: .82rem; overflow: hidden; text-overflow: ellipsis; }
.tip.item { background: #ff9f1c; color: #172033; font-weight: 700; }
.tip { position: absolute; left: 50%; bottom: 1rem; transform: translateX(-50%); padding: .4rem .8rem; border-radius: 10px; background: rgba(23, 32, 51, .85); color: #fff; font-size: .85rem; pointer-events: none; }
.toast { position: absolute; left: 50%; bottom: 4.5rem; transform: translateX(-50%); padding: .6rem 1rem; border-radius: 12px; background: #1b8a4b; color: #fff; font-weight: 600; box-shadow: 0 8px 20px rgba(0, 0, 0, .25); }
.empty { position: absolute; inset: 0; display: grid; place-content: center; justify-items: center; gap: .4rem; background: rgba(223, 228, 234, .85); }
.fade-enter-active, .fade-leave-active { transition: opacity .2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
@media (max-width: 700px) { .tip { display: none; } }
</style>
