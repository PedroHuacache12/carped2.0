<script setup lang="ts">
import CategorySelect from './CategorySelect.vue'
import SearchSelect from './SearchSelect.vue'
import QuickCategory from './QuickCategory.vue'
import QuickLocation from './QuickLocation.vue'
import { can } from '../session'
import { locationOpts } from '../pickers'
import { onMounted, reactive, ref } from 'vue'
import { api, errorMessage } from '../api'
import { flatten, type FlatLocation } from '../locations'
import type { Asset, Category, LocationNode } from '../types'
import Modal from './Modal.vue'
import LabelPrint from './LabelPrint.vue'
import { ask } from '../confirm'

/** locationId: ubicación ya elegida al registrar desde un estante o el plano 3D. */
const props = defineProps<{ asset?: Asset; locationId?: number }>()
// saved: una sola herramienta (alta o edición); batch: varias unidades creadas de una vez
const emit = defineEmits<{ saved: [asset: Asset]; batch: [assets: Asset[]]; close: [] }>()

const categories = ref<Category[]>([])
const locations = ref<FlatLocation[]>([])
const error = ref('')
const busy = ref(false)
const form = reactive({
  name: props.asset?.name ?? '', description: props.asset?.description ?? '', categoryId: props.asset?.categoryId ?? 0,
  brand: props.asset?.brand ?? '', model: props.asset?.model ?? '', serialNumber: props.asset?.serialNumber ?? '',
  acquiredOn: props.asset?.acquiredOn ?? '', supplier: props.asset?.supplier ?? '',
  acquisitionCost: props.asset?.acquisitionCost ?? null as number | null,
  notes: props.asset?.notes ?? '', locationId: props.locationId ?? 0, quantity: 1,
})
const printIds = ref<number[] | null>(null)
let created: Asset[] = []

const creating = ref<{ what: 'cat' | 'loc'; name: string } | null>(null)
const locSel = ref<InstanceType<typeof SearchSelect>>()
async function loadCategories() { categories.value = await api.get<Category[]>('/asset-categories') }
async function loadLocations() { locations.value = flatten(await api.get<LocationNode[]>('/locations/tree')) }
onMounted(() => Promise.all([loadCategories(), loadLocations()]))
async function createdCategory(id: number) { creating.value = null; await loadCategories(); form.categoryId = id }
async function createdLocation(id: number) {
  creating.value = null; await loadLocations()
  const l = locations.value.find(x => x.id === id)
  if (l) locSel.value?.pick(locationOpts([l])[0])
}

const orNull = (s: string) => (s.trim() === '' ? null : s.trim())

async function save() {
  error.value = ''
  if (!form.categoryId) { error.value = 'Elija una categoría'; return }
  const qty = props.asset ? 1 : Math.trunc(form.quantity || 1)
  if (qty < 1 || qty > 100) { error.value = 'La cantidad debe estar entre 1 y 100'; return }
  if (qty > 1 && form.serialNumber.trim()) { error.value = 'Con serie solo se registra una unidad: quite la serie o ponga cantidad 1'; return }
  busy.value = true
  const body = {
    name: form.name, description: orNull(form.description), categoryId: form.categoryId, brand: orNull(form.brand), model: orNull(form.model),
    serialNumber: orNull(form.serialNumber), acquiredOn: orNull(form.acquiredOn), supplier: orNull(form.supplier),
    acquisitionCost: form.acquisitionCost, notes: orNull(form.notes),
    locationId: form.locationId || null,
  }
  try {
    if (qty === 1) { emit('saved', props.asset ? await api.put<Asset>(`/assets/${props.asset.id}`, body) : await api.post<Asset>('/assets', body)); return }
    created = await api.post<Asset[]>('/assets/batch', { asset: body, quantity: qty })
    if (await ask({ title: `Se registraron ${qty} herramientas`, text: `${created[0].code} a ${created[qty - 1].code}`, confirmText: `Imprimir sus ${qty} etiquetas`, cancelText: 'Ahora no' })) printIds.value = created.map(a => a.id)
    else emit('batch', created)
  } catch (e) { error.value = errorMessage(e) } finally { busy.value = false }
}
</script>

<template>
  <LabelPrint v-if="printIds" :asset-ids="printIds" @close="emit('batch', created)" />
  <Modal v-else :title="asset ? `Editar ${asset.code}` : 'Nueva herramienta'" wide @close="emit('close')">
    <form class="asset-form" @submit.prevent="save">
      <fieldset>
        <legend>Qué es</legend>
        <div class="grid2">
          <label>Nombre *<input v-model="form.name" required maxlength="150" autocapitalize="sentences" placeholder="Ej. Taladro percutor" /></label>
          <label>Categoría *
            <CategorySelect v-model="form.categoryId" :categories="categories" mode="leaf" :empty-value="0" disabled-empty :keep="asset?.categoryId" :create-text="can('asset:write') ? 'Registrar categoría' : undefined" @create="creating = { what: 'cat', name: $event }" />
          </label>
          <label>Marca<input v-model="form.brand" maxlength="100" /></label>
          <label>Modelo<input v-model="form.model" maxlength="100" /></label>
          <label>N.º de serie
            <input v-model="form.serialNumber" maxlength="100" :disabled="!asset && form.quantity > 1" autocapitalize="characters" autocorrect="off" spellcheck="false" autocomplete="off" />
            <small v-if="!asset && form.quantity > 1" class="muted">Con varias unidades no se pone serie: regístrelas una por una si cada una tiene la suya.</small>
          </label>
          <label>Descripción<input v-model="form.description" maxlength="500" /></label>
        </div>
      </fieldset>

      <fieldset v-if="!asset">
        <legend>Dónde y cuántas</legend>
        <div class="grid2">
          <label>Ubicación
            <SearchSelect ref="locSel" :model-value="form.locationId || null" :options="locationOpts(locations)" empty-label="Sin ubicación todavía" placeholder="Sin ubicación todavía"
                          :create-text="can('location:manage') ? 'Registrar ubicación' : undefined" @update:model-value="form.locationId = $event ?? 0" @create="creating = { what: 'loc', name: $event }" />
          </label>
          <label>Cantidad de unidades
            <input v-model.number="form.quantity" type="number" min="1" max="100" inputmode="numeric" />
            <small class="muted">Cada unidad recibe su propio código y etiqueta.</small>
          </label>
        </div>
      </fieldset>
      <p v-else class="muted note">La ubicación y el estado no se editan aquí: use <b>Mover</b> o <b>Cambiar estado</b> en la ficha, así quedan en el historial.</p>

      <fieldset>
        <legend>Compra <span>(opcional)</span></legend>
        <div class="grid3">
          <label>Fecha<input v-model="form.acquiredOn" type="date" /></label>
          <label>Proveedor<input v-model="form.supplier" maxlength="150" /></label>
          <label>Costo (S/)<input v-model.number="form.acquisitionCost" type="number" min="0" step="0.01" inputmode="decimal" /></label>
          <label class="full">Notas<input v-model="form.notes" maxlength="500" /></label>
        </div>
      </fieldset>

      <p v-if="error" class="err">{{ error }}</p>
      <div class="actions">
        <button type="button" @click="emit('close')">Cancelar</button>
        <button class="primary" :disabled="busy || !form.categoryId">{{ busy ? 'Guardando…' : !asset && form.quantity > 1 ? `Registrar ${form.quantity} unidades` : 'Guardar' }}</button>
      </div>
    </form>
  </Modal>
  <QuickCategory v-if="creating?.what === 'cat'" :name="creating.name" :categories="categories" @close="creating = null" @created="createdCategory" />
  <QuickLocation v-if="creating?.what === 'loc'" :name="creating.name" :locations="locations" @close="creating = null" @created="createdLocation" />
</template>

<style scoped>
.asset-form { display: grid; gap: 1.1rem; }
fieldset { border: 0; padding: 0; margin: 0; min-width: 0; }
legend { width: 100%; padding: 0 0 .35rem; margin-bottom: .7rem; border-bottom: 1px solid var(--bd); font-size: .78rem; font-weight: 700; letter-spacing: .05em; text-transform: uppercase; color: var(--muted); }
legend span { text-transform: none; letter-spacing: 0; font-weight: 500; }
.grid3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: .8rem; }
.grid3 .full { grid-column: 1 / -1; }
.note { margin: 0; }
/* Guardar siempre a la vista, aunque el formulario sea largo */
.actions { position: sticky; bottom: -1.3rem; display: flex; justify-content: flex-end; gap: .5rem; margin: 0 -1.3rem -1.3rem; padding: .8rem 1.3rem; background: var(--surface); border-top: 1px solid var(--bd); }
@media (max-width: 700px) {
  .grid3 { grid-template-columns: 1fr 1fr; }
  .actions button { flex: 1; }
  /* En el celular el formulario ocupa toda la pantalla */
  :global(.modal-bg:has(.asset-form)) { padding: 0; }
  :global(.modal:has(.asset-form)) { width: 100%; height: 100%; max-height: 100dvh; border-radius: 0; align-content: start; }
}
</style>
