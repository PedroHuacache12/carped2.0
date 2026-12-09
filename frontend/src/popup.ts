import { onBeforeUnmount, onMounted, ref } from 'vue'

/** Lógica común de los selectores desplegables: la lista vive en <body> (Teleport), se coloca bajo el campo (o encima si no hay espacio) y se cierra al hacer clic fuera. */
export function usePopup(onClose?: () => void) {
  const root = ref<HTMLElement>(), pop = ref<HTMLElement>()
  const open = ref(false), pos = ref<Record<string, string>>({})

  function place() {
    const r = root.value!.getBoundingClientRect()
    const up = window.innerHeight - r.bottom < 320 && r.top > 320
    pos.value = { left: r.left + 'px', width: r.width + 'px', ...(up ? { bottom: window.innerHeight - r.top + 4 + 'px' } : { top: r.bottom + 4 + 'px' }) }
  }
  const show = () => { place(); open.value = true }
  const close = () => { open.value = false; onClose?.() }

  const inside = (e: Event) => root.value?.contains(e.target as Node) || pop.value?.contains(e.target as Node)
  const outside = (e: MouseEvent) => { if (open.value && !inside(e)) close() }
  const moved = (e: Event) => { if (open.value && !pop.value?.contains(e.target as Node)) place() }
  onMounted(() => { document.addEventListener('mousedown', outside); window.addEventListener('scroll', moved, true); window.addEventListener('resize', moved) })
  onBeforeUnmount(() => { document.removeEventListener('mousedown', outside); window.removeEventListener('scroll', moved, true); window.removeEventListener('resize', moved) })
  return { root, pop, open, pos, show, close }
}
