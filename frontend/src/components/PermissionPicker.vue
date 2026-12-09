<script setup lang="ts">
import { computed } from 'vue'
import type { Permission } from '../types'

// Lista de permisos con casillas, agrupados por módulo. El modelo es la lista de permisos marcados; "hints" añade una nota por permiso (ej. "extra").
const props = defineProps<{ permissions: Permission[]; hints?: Record<string, string>; readonly?: boolean }>()
const model = defineModel<string[]>({ required: true })

const MODULES: Record<string, string> = {
  asset: 'Herramientas', location: 'Ubicaciones', employee: 'Personal', custody: 'Custodia', movement: 'Movimientos',
  project: 'Obras', workorder: 'Trabajos', inspection: 'Calidad', maintenance: 'Calidad', incident: 'Calidad', quality: 'Calidad',
  audit: 'Auditoría', report: 'Reportes', user: 'Administración', role: 'Administración', settings: 'Administración',
}
const groups = computed(() => {
  const m = new Map<string, Permission[]>()
  for (const p of props.permissions) {
    const g = MODULES[p.code.split(':')[0]] ?? 'Otros'
    m.set(g, [...(m.get(g) ?? []), p])
  }
  return [...m.entries()].sort((a, b) => a[0].localeCompare(b[0], 'es'))
})
const toggle = (c: string) => { model.value = model.value.includes(c) ? model.value.filter(x => x !== c) : [...model.value, c] }
</script>

<template>
  <div class="perms">
    <section v-for="[name, list] in groups" :key="name">
      <h4>{{ name }}</h4>
      <label v-for="p in list" :key="p.code">
        <input type="checkbox" :checked="model.includes(p.code)" :disabled="readonly" @change="toggle(p.code)" />
        <span>{{ p.description }} <small v-if="hints?.[p.code]" class="hint">{{ hints[p.code] }}</small></span>
      </label>
    </section>
  </div>
</template>
