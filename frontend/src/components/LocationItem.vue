<script setup lang="ts">
import type { LocationNode } from '../types'

defineProps<{ node: LocationNode; manage: boolean }>()
const emit = defineEmits<{ add: [n: LocationNode]; edit: [n: LocationNode]; move: [n: LocationNode]; deactivate: [n: LocationNode] }>()
</script>

<template>
  <li>
    <div class="node">
      <span class="type">{{ node.typeName }}</span>
      <router-link :to="{ path: '/assets', query: { locationId: node.id } }"><b>{{ node.name }}</b></router-link>
      <span v-if="node.code" class="muted">[{{ node.code }}]</span>
      <span class="count">{{ node.assetCount }} herramienta{{ node.assetCount === 1 ? '' : 's' }}</span>
      <template v-if="manage">
        <button class="link" @click="emit('add', node)">+ Interna</button>
        <button class="link" @click="emit('edit', node)">Editar</button>
        <button class="link" @click="emit('move', node)">Mover</button>
        <button class="link danger" @click="emit('deactivate', node)">Desactivar</button>
      </template>
    </div>
    <ul v-if="node.children.length">
      <LocationItem v-for="c in node.children" :key="c.id" :node="c" :manage="manage"
        @add="emit('add', $event)" @edit="emit('edit', $event)" @move="emit('move', $event)" @deactivate="emit('deactivate', $event)" />
    </ul>
  </li>
</template>
