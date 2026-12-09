<script setup lang="ts">
import { computed } from 'vue'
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
  exclude?: number | null; keep?: number | null
}>()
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

/** Árbol aplanado con profundidad, sin la categoría excluida ni sus descendientes. */
const flat = computed(() => {
  const out: { c: Category; depth: number }[] = []
  const walk = (p: number | null, depth: number) => kids(p).forEach(c => { if (c.id === props.exclude) return; out.push({ c, depth }); walk(c.id, depth + 1) })
  walk(null, 0)
  return out
})

/** Grupos para "leaf": cada categoría con subcategorías abre un grupo con sus hijas de último nivel. */
const groups = computed(() => {
  const out: { label: string; items: Category[] }[] = []
  const walk = (p: number | null) => kids(p).forEach(c => {
    if (isLeaf(c.id)) return
    const leaves = kids(c.id).filter(k => isLeaf(k.id))
    if (leaves.length) out.push({ label: path(c), items: leaves })
    walk(c.id)
  })
  walk(null)
  return out
})
const rootLeaves = computed(() => kids(null).filter(c => isLeaf(c.id)))
const keepOrphan = computed(() => {
  const c = props.keep ? byId.value.get(props.keep) : undefined
  return c && !isLeaf(c.id) ? c : undefined
})
</script>

<template>
  <select v-model="model">
    <option :value="emptyValue ?? ''" :disabled="disabledEmpty">{{ emptyLabel ?? 'Elegir…' }}</option>
    <template v-if="mode === 'tree'">
      <option v-for="r in flat" :key="r.c.id" :value="r.c.id">{{ '   '.repeat(r.depth) + (r.depth ? '└ ' : '') + r.c.name }}</option>
    </template>
    <template v-else>
      <option v-if="keepOrphan" :value="keepOrphan.id">{{ path(keepOrphan) }} (actual: conviene elegir una subcategoría)</option>
      <option v-for="c in rootLeaves" :key="c.id" :value="c.id">{{ c.name }}</option>
      <optgroup v-for="g in groups" :key="g.label" :label="g.label">
        <option v-for="c in g.items" :key="c.id" :value="c.id">{{ c.name }}</option>
      </optgroup>
    </template>
  </select>
</template>
