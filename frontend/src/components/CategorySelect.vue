<script setup lang="ts">
import { computed } from 'vue'
import SearchSelect, { type Opt } from './SearchSelect.vue'
import type { Category } from '../types'

/**
 * Selector de categorías que respeta la jerarquía.
 *  - mode "leaf": solo se eligen las del último nivel; las que tienen subcategorías son encabezados (para asignar herramientas).
 *  - mode "tree": se pueden elegir todas, con sangría (para filtros y para elegir categoría padre).
 * exclude: id que no debe ofrecerse ni sus descendientes (una categoría no puede ser hija de sí misma).
 * keep: categoría actual; si ya no es de último nivel se conserva como opción para no perderla al editar.
 */
const props = defineProps<{
  categories: Category[]; mode: 'leaf' | 'tree'; emptyLabel?: string; emptyValue?: number | string | null; disabledEmpty?: boolean
  exclude?: number | null; keep?: number | null; createText?: string
}>()
const emit = defineEmits<{ create: [q: string] }>()
const model = defineModel<number | string | null>()

const byParent = computed(() => {
  const m = new Map<number | null, Category[]>()
  props.categories.forEach(c => { const k = c.parentId ?? null; (m.get(k) ?? m.set(k, []).get(k)!).push(c) })
  m.forEach(l => l.sort((a, b) => a.name.localeCompare(b.name, 'es')))
  return m
})
const kids = (id: number | null) => byParent.value.get(id) ?? []
const isLeaf = (id: number) => kids(id).length === 0
const byId = computed(() => new Map(props.categories.map(c => [c.id, c])))
const path = (c: Category): string => (c.parentId != null && byId.value.get(c.parentId) ? path(byId.value.get(c.parentId)!) + ' › ' : '') + c.name

/** Árbol aplanado (padres antes que hijas), sin la categoría excluida ni sus descendientes. */
const flat = computed(() => {
  const out: Category[] = []
  const walk = (p: number | null) => kids(p).forEach(c => { if (c.id === props.exclude) return; out.push(c); walk(c.id) })
  walk(null)
  return out
})
const parentPath = (c: Category) => (c.parentId != null && byId.value.get(c.parentId) ? path(byId.value.get(c.parentId)!) : undefined)

/** "leaf": solo último nivel (más la actual si ya no lo es). "tree": todas. */
const options = computed<Opt[]>(() => {
  const list = props.mode === 'tree' ? flat.value : flat.value.filter(c => isLeaf(c.id))
  const out: Opt[] = list.map(c => ({ id: c.id, label: c.name, sub: parentPath(c) }))
  const orphan = props.mode === 'leaf' && props.keep ? byId.value.get(props.keep) : undefined
  if (orphan && !isLeaf(orphan.id)) out.unshift({ id: orphan.id, label: path(orphan), sub: 'Actual: conviene elegir una subcategoría' })
  return out
})

const isEmpty = (v: unknown) => v == null || v === '' || v === 0
const inner = computed<number | null>({
  get: () => (isEmpty(model.value) ? null : Number(model.value)),
  set: v => { model.value = v == null ? (props.emptyValue ?? '') : v },
})
</script>

<template>
  <SearchSelect v-model="inner" :options="options" :placeholder="emptyLabel ?? 'Elegir…'" :empty-label="disabledEmpty ? undefined : emptyLabel" :create-text="createText" @create="emit('create', $event)" />
</template>
