<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import { computed, ref } from 'vue'
import { api, ApiError, errorMessage } from '../api'

interface ImportRow { row: number; action: 'CREAR' | 'ACTUALIZAR' | 'SIN_CAMBIOS' | 'ERROR'; code: string | null; name: string | null; category: string | null; location: string | null; status: string | null; errors: string[] }
interface ImportResult { total: number; created: number; updated: number; unchanged: number; errors: number; newCategories: string[]; newLocations: string[]; rows: ImportRow[] }

const ACTION: Record<ImportRow['action'], { label: string; cls: string }> = {
  CREAR: { label: 'Nueva', cls: 'ok' }, ACTUALIZAR: { label: 'Actualizar', cls: 'info' }, SIN_CAMBIOS: { label: 'Sin cambios', cls: 'off' }, ERROR: { label: 'Error', cls: 'bad' },
}

const file = ref<File | null>(null)
const input = ref<HTMLInputElement | null>(null)
const preview = ref<ImportResult | null>(null)
const done = ref<ImportResult | null>(null)
const onlyErrors = ref(false)
const busy = ref(false)
const error = ref('')

const toApply = computed(() => (preview.value ? preview.value.created + preview.value.updated : 0))
const rows = computed(() => (preview.value?.rows ?? []).filter(r => !onlyErrors.value || r.action === 'ERROR'))

async function downloadTemplate() {
  error.value = ''
  try {
    const a = document.createElement('a')
    a.href = await api.blobUrl('/imports/assets/template.xlsx'); a.download = 'plantilla-herramientas.xlsx'; a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  } catch (e) { error.value = errorMessage(e) }
}

async function pick(e: Event) {
  const f = (e.target as HTMLInputElement).files?.[0]
  if (!f) return
  file.value = f; preview.value = null; done.value = null; error.value = ''; busy.value = true
  try {
    preview.value = await api.upload<ImportResult>('/imports/assets/preview', f)
    onlyErrors.value = preview.value.errors > 0
  } catch (err) { error.value = errorMessage(err) } finally { busy.value = false; if (input.value) input.value.value = '' }
}

async function runImport() {
  if (!file.value || !preview.value || preview.value.errors) return
  busy.value = true; error.value = ''
  try {
    done.value = await api.upload<ImportResult>('/imports/assets', file.value)
    api.clearCache()
  } catch (err) {
    error.value = err instanceof ApiError && err.code === 'IMPORT_HAS_ERRORS' ? err.message + '. Vuelva a subir el archivo para ver el detalle.' : errorMessage(err)
  } finally { busy.value = false }
}

function restart() { file.value = null; preview.value = null; done.value = null; error.value = '' }
</script>

<template>
  <PageHeader title="Importar Excel" subtitle="Registrar o actualizar muchas herramientas a la vez" />

  <div v-if="done" class="card">
    <h3 style="margin-top:0">Importación terminada</h3>
    <p>Se registraron <b>{{ done.created }}</b> herramientas nuevas y se actualizaron <b>{{ done.updated }}</b>.
      <template v-if="done.newLocations.length"> Se crearon {{ done.newLocations.length }} ubicaciones.</template>
      <template v-if="done.newCategories.length"> Se crearon {{ done.newCategories.length }} categorías.</template>
    </p>
    <div class="row">
      <button class="primary" @click="$router.push('/assets')">Ver herramientas</button>
      <button @click="restart">Importar otro archivo</button>
    </div>
  </div>

  <template v-else>
    <div class="card step">
      <span class="n">1</span>
      <div class="grow">
        <h3>Descargue la plantilla</h3>
        <p class="muted">Llene una fila por herramienta. Deje el Código vacío para las nuevas; escriba un código existente (HER-000123) para actualizarla. La hoja «Instrucciones» explica cada columna.</p>
        <button @click="downloadTemplate">Descargar plantilla Excel</button>
      </div>
    </div>

    <div class="card step">
      <span class="n">2</span>
      <div class="grow">
        <h3>Suba el archivo y revise</h3>
        <p class="muted">Aún no se guarda nada: primero verá qué se hará con cada fila.</p>
        <div class="row">
          <label class="filebtn"><input ref="input" type="file" accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" :disabled="busy" @change="pick" /><span>{{ file ? 'Cambiar archivo' : 'Elegir archivo .xlsx' }}</span></label>
          <span v-if="file" class="muted">{{ file.name }}</span>
          <span v-if="busy && !preview" class="muted">Revisando…</span>
        </div>
      </div>
    </div>

    <p v-if="error" class="err" style="margin-bottom:1rem">{{ error }}</p>

    <template v-if="preview">
      <div class="tiles">
        <div class="tile ok"><b>{{ preview.created }}</b><span>Nuevas</span></div>
        <div class="tile info"><b>{{ preview.updated }}</b><span>Actualizadas</span></div>
        <div class="tile" :class="preview.errors ? 'bad' : ''"><b>{{ preview.errors }}</b><span>Con error</span></div>
        <div class="tile"><b>{{ preview.newLocations.length }}</b><span>Ubicaciones nuevas</span></div>
        <div class="tile"><b>{{ preview.newCategories.length }}</b><span>Categorías nuevas</span></div>
      </div>
      <details v-if="preview.newLocations.length || preview.newCategories.length" class="card">
        <summary>Ver ubicaciones y categorías que se crearán</summary>
        <p v-if="preview.newLocations.length"><b>Ubicaciones:</b> {{ preview.newLocations.join(' · ') }}</p>
        <p v-if="preview.newCategories.length"><b>Categorías:</b> {{ preview.newCategories.join(' · ') }}</p>
      </details>

      <div class="toolbar">
        <label><input v-model="onlyErrors" type="checkbox" :disabled="!preview.errors" /> Solo filas con error</label>
        <span class="muted">{{ preview.total }} filas<template v-if="preview.unchanged"> · {{ preview.unchanged }} sin cambios</template></span>
      </div>
      <div class="tscroll"><table>
        <thead><tr><th>Fila</th><th>Acción</th><th>Código</th><th>Nombre</th><th>Categoría</th><th>Ubicación</th><th>Estado</th><th>Problema</th></tr></thead>
        <tbody>
          <tr v-for="r in rows" :key="r.row">
            <td>{{ r.row }}</td>
            <td><span class="badge" :class="ACTION[r.action].cls">{{ ACTION[r.action].label }}</span></td>
            <td>{{ r.code ?? '—' }}</td><td>{{ r.name ?? '—' }}</td><td>{{ r.category ?? '—' }}</td><td>{{ r.location ?? '—' }}</td><td>{{ r.status ?? '—' }}</td>
            <td><ul v-if="r.errors.length" class="errs"><li v-for="m in r.errors" :key="m">{{ m }}</li></ul></td>
          </tr>
          <tr v-if="!rows.length"><td colspan="8">Sin filas.</td></tr>
        </tbody>
      </table></div>

      <div class="card step" style="margin-top:1rem">
        <span class="n">3</span>
        <div class="grow">
          <h3>Importe</h3>
          <p v-if="preview.errors" class="err">Corrija {{ preview.errors === 1 ? 'la fila con error' : `las ${preview.errors} filas con error` }} en el Excel y vuelva a subirlo. No se importa nada mientras haya errores.</p>
          <p v-else-if="!toApply" class="muted">No hay nada que registrar ni actualizar.</p>
          <p v-else class="muted">Todo se guarda de una vez: si algo falla, no se guarda nada. Los movimientos y cambios de estado quedan en el historial.</p>
          <button class="primary" :disabled="busy || !!preview.errors || !toApply" @click="runImport">{{ busy ? 'Importando…' : `Importar ${toApply} herramienta${toApply === 1 ? '' : 's'}` }}</button>
        </div>
      </div>
    </template>
  </template>
</template>

<style scoped>
.step { display: flex; gap: 1rem; align-items: flex-start; }
.step h3 { margin: 0 0 .3rem; }
.step .n { flex: none; width: 2rem; height: 2rem; border-radius: 50%; display: grid; place-items: center; font-weight: 700; background: var(--info-soft); color: var(--info); }
.filebtn input { position: absolute; opacity: 0; width: 1px; height: 1px; }
.filebtn span { display: inline-block; padding: .5rem .9rem; border: 1px solid var(--bd); border-radius: var(--radius); cursor: pointer; background: var(--surface); font-weight: 600; }
.filebtn input:focus-visible + span { outline: 2px solid var(--info); }
.tiles { display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: .8rem; margin-bottom: 1rem; }
.tile { background: var(--surface); border: 1px solid var(--bd); border-radius: var(--radius); padding: .8rem 1rem; display: flex; flex-direction: column; }
.tile b { font-size: 1.6rem; } .tile span { color: var(--muted); font-size: .85rem; }
.tile.ok b { color: var(--ok); } .tile.info b { color: var(--info); } .tile.bad b { color: var(--err); }
.errs { margin: 0; padding-left: 1rem; color: var(--err); font-size: .85rem; }
</style>
