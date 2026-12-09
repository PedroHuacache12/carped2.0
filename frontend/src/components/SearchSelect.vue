<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { usePopup } from '../popup'

/**
 * Selector reutilizable con búsqueda, scroll infinito (de 20 en 20) y botón para registrar lo que no existe.
 *  - Modo servidor: `load(q, page)` devuelve una página (el backend filtra y pagina).
 *  - Modo local: `options` (ya cargadas); se filtran aquí y se muestran de 20 en 20.
 *  - `creatable`: muestra "Registrar …" al final; emite `create(texto buscado)` y el padre llama a `pick()` con lo creado.
 */
export interface Opt { id: number; label: string; sub?: string }
const PAGE = 20
const props = defineProps<{
  modelValue: number | null | undefined
  load?: (q: string, page: number) => Promise<{ items: Opt[]; hasMore: boolean }>
  options?: Opt[]
  placeholder?: string
  emptyLabel?: string        // si existe, ofrece una opción "ninguno" arriba
  label?: string             // texto de respaldo para el valor actual cuando aún no está cargado
  createText?: string        // ej. "Registrar trabajador"
  disabled?: boolean
}>()
const emit = defineEmits<{ 'update:modelValue': [v: number | null]; create: [q: string] }>()

const q = ref(''), items = ref<Opt[]>([]), page = ref(0), hasMore = ref(false)
const loading = ref(false), error = ref(''), hi = ref(0)
const current = ref<Opt | null>(null)
const search = ref<HTMLInputElement>(), list = ref<HTMLElement>()
let token = 0, timer: ReturnType<typeof setTimeout> | undefined
const { root, pop, open, pos, show: openPop, close } = usePopup(() => clearTimeout(timer))

const plain = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const fetchPage = (text: string, p: number): Promise<{ items: Opt[]; hasMore: boolean }> => {
  if (props.load) return props.load(text, p)
  const k = plain(text.trim())
  const all = (props.options ?? []).filter(o => !k || plain(o.label + ' ' + (o.sub ?? '')).includes(k))
  return Promise.resolve({ items: all.slice(p * PAGE, (p + 1) * PAGE), hasMore: (p + 1) * PAGE < all.length })
}

async function more(reset = false) {
  if (loading.value || (!reset && !hasMore.value)) return
  const mine = ++token
  if (reset) { page.value = 0; items.value = []; hasMore.value = true }
  loading.value = true; error.value = ''
  try {
    const r = await fetchPage(q.value, page.value)
    if (mine !== token) return
    items.value = reset ? r.items : [...items.value, ...r.items]; hasMore.value = r.hasMore; page.value++
  } catch (e) { if (mine === token) { error.value = e instanceof Error ? e.message : 'No se pudo cargar'; hasMore.value = false } }
  finally { if (mine === token) loading.value = false }
}

// Fila 0 = "ninguno" (si hay emptyLabel); al final, "registrar" (si hay createText)
const rows = computed<(Opt | { id: null; label: string } | { create: true })[]>(() => [
  ...(props.emptyLabel ? [{ id: null, label: props.emptyLabel }] : []), ...items.value, ...(props.createText ? [{ create: true as const }] : []),
])
const isCreate = (r: unknown): r is { create: true } => !!r && typeof r === 'object' && 'create' in r

const shown = computed(() => current.value?.label ?? props.label ?? (props.options ?? []).find(o => o.id === props.modelValue)?.label ?? '')

watch(() => props.modelValue, v => { if (v == null) current.value = null; else if (current.value?.id !== v) current.value = (props.options ?? []).find(o => o.id === v) ?? null }, { immediate: true })
watch(q, () => { clearTimeout(timer); timer = setTimeout(() => { hi.value = 0; more(true) }, props.load ? 250 : 0) })

async function show() {
  if (props.disabled || open.value) return
  openPop(); q.value = ''
  hi.value = 0
  await more(true)
  await nextTick(); search.value?.focus()
}
function pick(o: Opt | null) { current.value = o; emit('update:modelValue', o?.id ?? null); close() }
function choose(r: (typeof rows.value)[number]) {
  if (isCreate(r)) { const t = q.value.trim(); close(); emit('create', t) } else pick(r.id == null ? null : (r as Opt))
}
function onScroll() {
  const el = list.value
  if (el && el.scrollTop + el.clientHeight >= el.scrollHeight - 40) more()
}
function onKey(e: KeyboardEvent) {
  if (e.key === 'ArrowDown') { hi.value = Math.min(hi.value + 1, rows.value.length - 1); e.preventDefault() }
  else if (e.key === 'ArrowUp') { hi.value = Math.max(hi.value - 1, 0); e.preventDefault() }
  else if (e.key === 'Enter') { const r = rows.value[hi.value]; if (r) choose(r); e.preventDefault() }
  else if (e.key === 'Escape') { close(); e.stopPropagation() }
  nextTick(() => list.value?.querySelector('.hi')?.scrollIntoView({ block: 'nearest' }))
}
onBeforeUnmount(() => clearTimeout(timer))
defineExpose({ pick })
</script>

<template>
  <div ref="root" class="ss">
    <button type="button" class="ss-btn" :class="{ ph: !shown && !emptyLabel }" :disabled="disabled" aria-haspopup="listbox" :aria-expanded="open" @click="open ? close() : show()">
      <span>{{ shown || placeholder || 'Elegir…' }}</span><span class="ss-caret" aria-hidden="true" />
    </button>
    <Teleport to="body"><div v-if="open" ref="pop" class="ss-pop" :style="pos" @click.prevent>
      <input ref="search" v-model="q" class="ss-q" type="search" placeholder="Buscar…" autocomplete="off" @keydown="onKey" />
      <div ref="list" class="ss-list" role="listbox" @scroll.passive="onScroll">
        <div v-for="(r, i) in rows" :key="isCreate(r) ? 'create' : (r.id ?? 'none')" class="ss-row" :class="{ hi: i === hi, create: isCreate(r), sel: !isCreate(r) && r.id === modelValue }"
             role="option" @mousedown.prevent="choose(r)" @mousemove="hi = i">
          <template v-if="isCreate(r)">＋ {{ createText }}<b v-if="q.trim()"> «{{ q.trim() }}»</b></template>
          <template v-else>{{ r.label }}<small v-if="'sub' in r && r.sub">{{ r.sub }}</small></template>
        </div>
        <p v-if="loading" class="ss-msg">Cargando…</p>
        <p v-else-if="error" class="ss-msg err">{{ error }}</p>
        <p v-else-if="!items.length" class="ss-msg">Sin resultados{{ createText ? '. Puede registrarlo abajo.' : '.' }}</p>
      </div>
    </div></Teleport>
  </div>
</template>
