<script setup lang="ts">
// Panel "Armar plano": Local › Piso › Almacén (altillo o zona) › Estante › Niveles; los estantes se colocan tocando el suelo del 3D.
// Pensado para alguien que nunca vio la pantalla de Ubicaciones: una pregunta a la vez, con ejemplos.
import { computed, onMounted, ref, watch } from 'vue'
import { Building2, Layers, LayoutGrid, Warehouse, X } from 'lucide-vue-next'
import { api, errorMessage } from '../api'
import type { LocationNode, LocationType } from '../types'
import type { WarehouseModel } from '../warehouse/mapper'

export interface PlaceRack { parentId: number; floorId: number | null; typeId: number; levels: number; parentName: string }

const props = defineProps<{ model: WarehouseModel; floor: number | 'all'; placing: PlaceRack | null; nextName: string }>()
const emit = defineEmits<{ changed: []; place: [p: PlaceRack]; stopPlacing: []; close: [] }>()

const types = ref<LocationType[]>([])
onMounted(async () => { types.value = await api.get<LocationType[]>('/location-types') })
const typeId = (code: string) => types.value.find(t => t.code === code)?.id

const step = ref<'menu' | 'rack' | 'zone' | 'floor'>('menu')
const error = ref(''), busy = ref(false)

// Lugares donde se puede poner algo (con su ruta para no confundirlos). El local solo agrupa pisos.
const places = computed(() => props.model.zones.map(z => ({ id: z.id, floorId: z.floorId, type: z.typeCode, label: props.model.targets.get(z.id)?.path ?? z.name })))
const inside = computed(() => places.value.filter(p => p.type !== 'LOCAL'))
const locals = computed(() => places.value.filter(p => p.type === 'LOCAL'))
const isEmpty = computed(() => !props.model.zones.length && !props.model.racks.length)
/** Por defecto: el piso que se está viendo, o el primer almacén, o lo primero que haya. */
const defaultPlace = (pref = 'ALMACEN') => {
  const list = inside.value
  if (typeof props.floor === 'number') {
    const f = props.floor
    return (pref === 'ALMACEN' && list.find(p => p.floorId === f && p.type === 'ALMACEN')?.id) || f
  }
  return list.find(p => p.type === pref)?.id ?? list[0]?.id ?? 0
}

// --- primer paso: local, pisos y almacén ---
const setup = ref({ local: 'Local principal', floors: 1, basement: false, warehouse: 'Almacén de herramientas', at: 'Piso 1' })
const floorNames = computed(() => [...(setup.value.basement ? ['Sótano'] : []), ...Array.from({ length: Math.max(setup.value.floors, 1) }, (_, i) => `Piso ${i + 1}`)])
watch(floorNames, n => { if (!n.includes(setup.value.at)) setup.value.at = n.includes('Piso 1') ? 'Piso 1' : n[0] })
async function createSetup() {
  await run(async () => {
    const local = (await api.post<LocationNode>('/locations', { parentId: null, typeId: typeId('LOCAL'), name: setup.value.local.trim() })).id
    for (const name of floorNames.value) {
      const floor = (await api.post<LocationNode>('/locations', { parentId: local, typeId: typeId('PISO'), name })).id
      if (name === setup.value.at) await api.post('/locations', { parentId: floor, typeId: typeId('ALMACEN'), name: setup.value.warehouse.trim() })
    }
  })
}

// --- estante ---
const rack = ref({ parentId: 0, levels: 4 })
function openRack() { rack.value.parentId = defaultPlace(); step.value = 'rack' }
function startPlacing() {
  const p = inside.value.find(x => x.id === rack.value.parentId)
  if (!p) { error.value = 'Elija dónde va'; return }
  const t = typeId('ESTANTE')
  if (!t) { error.value = 'Falta el tipo de ubicación Estante'; return }
  emit('place', { parentId: p.id, floorId: p.floorId, typeId: t, levels: Math.min(Math.max(rack.value.levels || 1, 1), 30), parentName: p.label })
}

// --- almacén, altillo, zona o patio ---
const zone = ref({ name: '', type: 'ALMACEN', parentId: 0 })
function openZone() { zone.value = { name: '', type: 'ALMACEN', parentId: defaultPlace('PISO') }; step.value = 'zone' }
async function createZone() {
  await run(() => api.post('/locations', { parentId: zone.value.parentId, typeId: typeId(zone.value.type), name: zone.value.name.trim() }))
}

// --- piso ---
const floorForm = ref<{ name: string; parentId: number | null }>({ name: '', parentId: null })
function openFloor() {
  const used = new Set(props.model.floors.map(f => f.name.toLowerCase()))
  let n = 1; while (used.has(`piso ${n}`)) n++
  floorForm.value = { name: `Piso ${n}`, parentId: locals.value[0]?.id ?? null }
  step.value = 'floor'
}
async function createFloor() {
  await run(() => api.post('/locations', { parentId: floorForm.value.parentId, typeId: typeId('PISO'), name: floorForm.value.name.trim() }))
}

async function run(fn: () => Promise<unknown>) {
  error.value = ''; busy.value = true
  try { await fn(); step.value = 'menu'; emit('changed') } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
watch(step, () => { error.value = '' })
</script>

<template>
  <section class="builder glass">
    <header>
      <b>Armar plano</b>
      <button class="icon" title="Cerrar" @click="emit('close')"><X :size="16" /></button>
    </header>

    <!-- colocando estantes -->
    <div v-if="placing" class="body">
      <p class="big">Toque el suelo donde va <b>{{ nextName }}</b></p>
      <p class="muted">Dentro de {{ placing.parentName }}, con {{ placing.levels }} niveles. Puede tocar varias veces para poner varios seguidos.</p>
      <button class="primary wide" @click="emit('stopPlacing')">Listo</button>
    </div>

    <!-- 1.º: local, pisos y almacén -->
    <form v-else-if="isEmpty" class="body" @submit.prevent="createSetup">
      <p class="big">Empecemos por el local</p>
      <p class="muted">El edificio o sede donde está el almacén.</p>
      <label>¿Cómo se llama el local?<input v-model="setup.local" required maxlength="120" autofocus /></label>
      <label>¿Cuántos pisos tiene?
        <select v-model.number="setup.floors">
          <option :value="1">Uno solo</option>
          <option v-for="n in [2, 3, 4, 5]" :key="n" :value="n">{{ n }} pisos</option>
        </select>
      </label>
      <label class="check"><input v-model="setup.basement" type="checkbox" /> Tiene sótano</label>
      <label>¿Cómo se llama el almacén?<input v-model="setup.warehouse" required maxlength="120" /></label>
      <label v-if="floorNames.length > 1">¿En qué piso está?
        <select v-model="setup.at"><option v-for="n in floorNames" :key="n">{{ n }}</option></select>
      </label>
      <p v-if="error" class="err">{{ error }}</p>
      <button class="primary wide" :disabled="busy || !types.length">{{ busy ? 'Creando…' : 'Crear' }}</button>
    </form>

    <!-- menú -->
    <div v-else-if="step === 'menu'" class="body">
      <p class="muted">¿Qué quiere agregar?</p>
      <button class="option" @click="openRack"><LayoutGrid :size="20" /><span><b>Estante</b><small>Con sus niveles. Se ubica tocando el suelo.</small></span></button>
      <button class="option" @click="openZone"><Warehouse :size="20" /><span><b>Almacén, altillo o zona</b><small>Un espacio dentro de un piso que agrupa estantes.</small></span></button>
      <button class="option" @click="openFloor"><Layers :size="20" /><span><b>Piso</b><small>Sótano, Piso 2… del local.</small></span></button>
      <p class="hint"><Building2 :size="14" /> Para mover o girar un estante, tóquelo y arrástrelo.</p>
    </div>

    <form v-else-if="step === 'rack'" class="body" @submit.prevent="startPlacing">
      <p class="big">Nuevo estante</p>
      <label>¿Dónde va?
        <select v-model.number="rack.parentId"><option v-for="p in inside" :key="p.id" :value="p.id">{{ p.label }}</option></select>
      </label>
      <label>¿Cuántos niveles tiene?<input v-model.number="rack.levels" type="number" min="1" max="30" required inputmode="numeric" /></label>
      <p class="muted">Se llamará <b>{{ nextName }}</b> y tendrá Nivel 1 (abajo) a Nivel {{ rack.levels || 1 }}.</p>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary">Ubicarlo en el plano</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>

    <form v-else-if="step === 'zone'" class="body" @submit.prevent="createZone">
      <p class="big">Nuevo espacio</p>
      <label>¿Qué es?
        <select v-model="zone.type"><option value="ALMACEN">Almacén</option><option value="ALTILLO">Altillo</option><option value="ZONA">Zona</option><option value="PATIO">Patio</option></select>
      </label>
      <label>Nombre<input v-model="zone.name" required maxlength="120" placeholder="Ej. Almacén de herramientas, Altillo 1" autofocus /></label>
      <label>¿Dentro de qué?
        <select v-model.number="zone.parentId"><option v-for="p in inside" :key="p.id" :value="p.id">{{ p.label }}</option></select>
      </label>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary" :disabled="busy">Crear</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>

    <form v-else class="body" @submit.prevent="createFloor">
      <p class="big">Nuevo piso</p>
      <label>Nombre<input v-model="floorForm.name" required maxlength="120" placeholder="Ej. Piso 2, Sótano" autofocus /></label>
      <label v-if="locals.length > 1">¿De qué local?
        <select v-model.number="floorForm.parentId"><option v-for="w in locals" :key="w.id" :value="w.id">{{ w.label }}</option></select>
      </label>
      <p class="muted">Los pisos se ordenan por nombre: Sótano abajo, luego Piso 1, Piso 2…</p>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary" :disabled="busy">Crear</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>
  </section>
</template>

<style scoped>
/* a la derecha: a la izquierda están los pisos; debajo de la barra Mover/Girar; con scroll si la pantalla es baja */
.builder { position: absolute; top: 4.6rem; right: 1rem; width: min(320px, calc(100% - 2rem)); max-height: calc(100% - 5.6rem); border-radius: 16px; overflow: auto; z-index: 2; }
header { position: sticky; top: 0; z-index: 1; }
.glass { background: rgba(255, 255, 255, .9); backdrop-filter: blur(14px); -webkit-backdrop-filter: blur(14px); border: 1px solid rgba(255, 255, 255, .6); box-shadow: 0 10px 30px rgba(16, 24, 40, .2); }
header { display: flex; justify-content: space-between; align-items: center; padding: .7rem .9rem; background: #172033; color: #fff; }
.icon { border: 0; background: none; color: inherit; padding: .2rem; }
.body { display: grid; gap: .7rem; padding: .9rem; }
.big { margin: 0; font-size: 1.02rem; font-weight: 700; }
.muted { margin: 0; font-size: .85rem; }
.check { display: flex; align-items: center; gap: .5rem; }
.wide { width: 100%; justify-content: center; }
.option { display: flex; align-items: center; gap: .7rem; text-align: left; padding: .7rem .8rem; border-radius: 12px; }
.option span { display: grid; } .option small { color: var(--muted); font-weight: 400; }
.option:hover { border-color: var(--c); }
.option svg { color: var(--c); flex: none; }
.hint { display: flex; align-items: center; gap: .35rem; margin: .2rem 0 0; font-size: .8rem; color: var(--muted); }
@media (max-height: 500px) and (min-width: 701px) { .builder { top: 4rem; max-height: calc(100% - 8rem); } }
@media (max-width: 700px) { .builder { top: auto; bottom: 0; left: 0; right: 0; width: 100%; border-radius: 16px 16px 0 0; max-height: 55%; } }
</style>
