<script setup lang="ts">
import type { LocationNode } from '../types'
import AppIcon from './AppIcon.vue'
import { Layers, Printer } from 'lucide-vue-next'

defineProps<{ node: LocationNode; manage: boolean }>()
const emit = defineEmits<{ print: [n: LocationNode]; levels: [n: LocationNode]; add: [n: LocationNode]; edit: [n: LocationNode]; move: [n: LocationNode]; deactivate: [n: LocationNode] }>()
</script>

<template>
  <li>
    <div class="node">
      <span class="type">{{ node.typeName }}</span>
      <router-link class="name" :to="'/locations/' + node.id">{{ node.name }}</router-link>
      <span v-if="node.code" class="code">{{ node.code }}</span>
      <span class="count">{{ node.assetCount }} herramienta{{ node.assetCount === 1 ? '' : 's' }}</span>
      <span class="acts">
        <button class="icon-btn" title="Imprimir etiqueta" @click="emit('print', node)"><Printer :size="16" /></button>
        <template v-if="manage">
        <button v-if="node.typeCode === 'ESTANTE'" class="icon-btn" title="Agregar niveles" @click="emit('levels', node)"><Layers :size="16" /></button>
        <button class="icon-btn" title="Agregar dentro (piso, altillo, estante, nivel…)" @click="emit('add', node)"><AppIcon name="plus" :size="16" /></button>
        <button class="icon-btn" title="Editar" @click="emit('edit', node)"><AppIcon name="edit" :size="16" /></button>
        <button class="icon-btn" title="Mover" @click="emit('move', node)"><AppIcon name="move" :size="16" /></button>
        <button class="icon-btn bad" title="Desactivar" @click="emit('deactivate', node)"><AppIcon name="ban" :size="16" /></button>
        </template>
      </span>
    </div>
    <ul v-if="node.children.length">
      <LocationItem v-for="c in node.children" :key="c.id" :node="c" :manage="manage"
        @print="emit('print', $event)" @levels="emit('levels', $event)" @add="emit('add', $event)" @edit="emit('edit', $event)" @move="emit('move', $event)" @deactivate="emit('deactivate', $event)" />
    </ul>
  </li>
</template>

<style scoped>
.name { font-weight: 600; color: var(--text); } .name:hover { color: var(--c); }
.code { font-family: ui-monospace, Consolas, monospace; font-size: .78rem; color: var(--muted); }
.acts { margin-left: auto; display: flex; gap: .1rem; opacity: 0; transition: opacity .12s; }
.node:hover .acts, .node:focus-within .acts { opacity: 1; }
.acts .icon-btn { padding: .3rem; } .acts .bad:hover { color: var(--err); background: #fdecec; }
@media (hover: none) { .acts { opacity: 1; } }
</style>
