<script setup lang="ts">
// Panel "Armar plano": crear el almacén, sus pisos, altillos o zonas, y colocar estantes tocando el suelo del 3D.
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

// Lugares donde se puede poner algo: almacenes, pisos, altillos y zonas (con su ruta para no confundirlos)
const places = computed(() => props.model.zones.map(z => ({ id: z.id, floorId: z.floorId, depth: z.depth, label: props.model.targets.get(z.id)?.path ?? z.name, isFloor: z.id === z.floorId })))
const warehouses = computed(() => places.value.filter(p => p.depth === 0))
const hasWarehouse = computed(() => warehouses.value.length > 0)
/** Por defecto, el piso que se está viendo; si no, el único almacén. */
const defaultPlace = () => (typeof props.floor === 'number' ? props.floor : warehouses.value.length === 1 ? warehouses.value[0].id : places.value[0]?.id ?? 0)

// --- primer paso: el almacén ---
const wh = ref({ name: 'Almacén Central', floors: 1, basement: false })
async function createWarehouse() {
  await run(async () => {
    const id = (await api.post<LocationNode>('/locations', { parentId: null, typeId: typeId('ALMACEN'), name: wh.value.name.trim() })).id
    if (wh.value.floors > 1 || wh.value.basement) {
      const names = [...(wh.value.basement ? ['Sótano'] : []), ...Array.from({ length: Math.max(wh.value.floors, 1) }, (_, i) => `Piso ${i + 1}`)]
      for (const name of names) await api.post('/locations', { parentId: id, typeId: typeId('PISO'), name })
    }
  })
}

// --- estante ---
const rack = ref({ parentId: 0, levels: 4 })
function openRack() { rack.value.parentId = defaultPlace(); step.value = 'rack' }
function startPlacing() {
  const p = places.value.find(x => x.id === rack.value.parentId)
  if (!p) { error.value = 'Elija dónde va'; return }
  const t = typeId('ESTANTE')
  if (!t) { error.value = 'Falta el tipo de ubicación Estante'; return }
  emit('place', { parentId: p.id, floorId: p.floorId, typeId: t, levels: Math.min(Math.max(rack.value.levels || 1, 1), 30), parentName: p.label })
}

// --- altillo, zona o patio ---
const zone = ref({ name: '', type: 'ALTILLO', parentId: 0 })
function openZone() { zone.value = { name: '', type: 'ALTILLO', parentId: defaultPlace() }; step.value = 'zone' }
async function createZone() {
  await run(() => api.post('/locations', { parentId: zone.value.parentId, typeId: typeId(zone.value.type), name: zone.value.name.trim() }))
}

// --- piso ---
const floorForm = ref({ name: '', parentId: 0 })
function openFloor() {
  const used = new Set(props.model.floors.map(f => f.name.toLowerCase()))
  let n = 1; while (used.has(`piso ${n}`)) n++
  floorForm.value = { name: `Piso ${n}`, parentId: warehouses.value[0]?.id ?? 0 }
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

    <!-- 1.º: el almacén -->
    <form v-else-if="!hasWarehouse" class="body" @submit.prevent="createWarehouse">
      <p class="big">Empecemos por su almacén</p>
      <label>¿Cómo se llama?<input v-model="wh.name" required maxlength="120" autofocus /></label>
      <label>¿Cuántos pisos tiene?
        <select v-model.number="wh.floors">
          <option :value="1">Uno solo</option>
          <option v-for="n in [2, 3, 4, 5]" :key="n" :value="n">{{ n }} pisos</option>
        </select>
      </label>
      <label class="check"><input v-model="wh.basement" type="checkbox" /> Tiene sótano</label>
      <p v-if="error" class="err">{{ error }}</p>
      <button class="primary wide" :disabled="busy || !types.length">{{ busy ? 'Creando…' : 'Crear almacén' }}</button>
    </form>

    <!-- menú -->
    <div v-else-if="step === 'menu'" class="body">
      <p class="muted">¿Qué quiere agregar?</p>
      <button class="option" @click="openRack"><LayoutGrid :size="20" /><span><b>Estante</b><small>Con sus niveles. Se ubica tocando el suelo.</small></span></button>
      <button class="option" @click="openZone"><Warehouse :size="20" /><span><b>Altillo, zona o patio</b><small>Un espacio que agrupa estantes.</small></span></button>
      <button class="option" @click="openFloor"><Layers :size="20" /><span><b>Piso</b><small>Sótano, Piso 2… si el almacén tiene varios.</small></span></button>
      <p class="hint"><Building2 :size="14" /> Para mover o girar un estante, tóquelo y arrástrelo.</p>
    </div>

    <form v-else-if="step === 'rack'" class="body" @submit.prevent="startPlacing">
      <p class="big">Nuevo estante</p>
      <label>¿Dónde va?
        <select v-model.number="rack.parentId"><option v-for="p in places" :key="p.id" :value="p.id">{{ p.label }}</option></select>
      </label>
      <label>¿Cuántos niveles tiene?<input v-model.number="rack.levels" type="number" min="1" max="30" required inputmode="numeric" /></label>
      <p class="muted">Se llamará <b>{{ nextName }}</b> y tendrá Nivel 1 (abajo) a Nivel {{ rack.levels || 1 }}.</p>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary">Ubicarlo en el plano</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>

    <form v-else-if="step === 'zone'" class="body" @submit.prevent="createZone">
      <p class="big">Nuevo espacio</p>
      <label>¿Qué es?
        <select v-model="zone.type"><option value="ALTILLO">Altillo</option><option value="ZONA">Zona</option><option value="PATIO">Patio</option></select>
      </label>
      <label>Nombre<input v-model="zone.name" required maxlength="120" placeholder="Ej. Altillo 1, Zona de soldadura" autofocus /></label>
      <label>¿Dentro de qué?
        <select v-model.number="zone.parentId"><option v-for="p in places" :key="p.id" :value="p.id">{{ p.label }}</option></select>
      </label>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary" :disabled="busy">Crear</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>

    <form v-else class="body" @submit.prevent="createFloor">
      <p class="big">Nuevo piso</p>
      <label>Nombre<input v-model="floorForm.name" required maxlength="120" placeholder="Ej. Piso 2, Sótano" autofocus /></label>
      <label v-if="warehouses.length > 1">¿De qué almacén?
        <select v-model.number="floorForm.parentId"><option v-for="w in warehouses" :key="w.id" :value="w.id">{{ w.label }}</option></select>
      </label>
      <p class="muted">Los pisos se ordenan por nombre: Sótano abajo, luego Piso 1, Piso 2…</p>
      <p v-if="error" class="err">{{ error }}</p>
      <div class="row"><button class="primary" :disabled="busy">Crear</button><button type="button" @click="step = 'menu'">Atrás</button></div>
    </form>
  </section>
</template>

<style scoped>
.builder { position: absolute; top: 5rem; left: 1rem; width: min(320px, calc(100% - 2rem)); border-radius: 16px; overflow: hidden; z-index: 2; }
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
@media (max-width: 700px) { .builder { top: auto; bottom: 0; left: 0; width: 100%; border-radius: 16px 16px 0 0; max-height: 60%; overflow: auto; } }
</style>
