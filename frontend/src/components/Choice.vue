<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { usePopup } from '../popup'

/** Lista desplegable simple, sin búsqueda, para pocas opciones fijas (estado, tipo, sexo…). Para listas largas o creables, usar SearchSelect. */
export type Val = string | number | null | undefined
export interface Choose { value: Val; label: string }
const props = defineProps<{ modelValue: Val; options: Choose[]; placeholder?: string; disabled?: boolean; required?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [v: Val] }>()

const hi = ref(0), list = ref<HTMLElement>()
const { root, pop, open, pos, show: openPop, close } = usePopup()
const shown = computed(() => props.options.find(o => o.value === props.modelValue)?.label ?? '')

function show() {
  if (props.disabled) return
  hi.value = Math.max(props.options.findIndex(o => o.value === props.modelValue), 0)
  openPop(); nextTick(() => list.value?.querySelector('.hi')?.scrollIntoView({ block: 'nearest' }))
}
function pick(o: Choose) { emit('update:modelValue', o.value); close() }
function onKey(e: KeyboardEvent) {
  if (!open.value) { if (e.key === 'ArrowDown' || e.key === 'ArrowUp') { show(); e.preventDefault() } return }
  if (e.key === 'ArrowDown') hi.value = Math.min(hi.value + 1, props.options.length - 1)
  else if (e.key === 'ArrowUp') hi.value = Math.max(hi.value - 1, 0)
  else if (e.key === 'Enter' || e.key === ' ') pick(props.options[hi.value])
  else if (e.key === 'Escape') { close(); e.stopPropagation() }
  else if (e.key !== 'Tab') return
  if (e.key !== 'Tab') { e.preventDefault(); nextTick(() => list.value?.querySelector('.hi')?.scrollIntoView({ block: 'nearest' })) } else close()
}
</script>

<template>
  <div ref="root" class="ss">
    <button type="button" class="ss-btn" :class="{ ph: !shown }" :disabled="disabled" aria-haspopup="listbox" :aria-expanded="open" @click="open ? close() : show()" @keydown="onKey">
      <span>{{ shown || placeholder || 'Elegir…' }}</span><span class="ss-caret" aria-hidden="true" />
    </button>
    <input v-if="required" class="ss-req" style="position:absolute;left:0;bottom:0;width:100%;height:1px;opacity:0;pointer-events:none;border:0;padding:0;min-height:0" tabindex="-1" required :value="modelValue ?? ''" aria-hidden="true" @focus="root?.querySelector('button')?.focus()" />
    <Teleport to="body">
      <div v-if="open" ref="pop" class="ss-pop" :style="pos" @click.prevent>
        <div ref="list" class="ss-list" role="listbox">
          <div v-for="(o, i) in options" :key="String(o.value)" class="ss-row" :class="{ hi: i === hi, sel: o.value === modelValue }" role="option" @mousedown.prevent="pick(o)" @mousemove="hi = i">{{ o.label }}</div>
        </div>
      </div>
    </Teleport>
  </div>
</template>
