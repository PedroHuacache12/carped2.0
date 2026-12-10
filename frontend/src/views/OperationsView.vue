<script setup lang="ts">
import { ask } from '../confirm'
import Choice from '../components/Choice.vue'
const TYPE_OPTS = [{ value: '', label: 'Todos los tipos' }, { value: 'ENTREGA', label: 'Entregas' }, { value: 'DEVOLUCION', label: 'Devoluciones' }, { value: 'TRANSFERENCIA_CUSTODIA', label: 'Transferencias de custodia' }, { value: 'TRASLADO', label: 'Traslados' }, { value: 'AJUSTE', label: 'Reversiones' }]
const STATUS_OPTS = [{ value: '', label: 'Todos los estados' }, { value: 'CONFIRMADO', label: 'Confirmado' }, { value: 'PENDIENTE_CONFIRMACION', label: 'Pendiente' }, { value: 'ANULADO', label: 'Anulado' }]
import PageHeader from '../components/PageHeader.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api, errorMessage } from '../api'
import Modal from '../components/Modal.vue'
import { can } from '../session'
import type { Operation, OperationSummary, Page } from '../types'

const route = useRoute()
const items = ref<OperationSummary[]>([])
const total = ref(0)
const error = ref('')
const detail = ref<Operation | null>(null)
const reason = ref('')
const f = reactive({ type: '', status: '', page: 0 })
const fmt = (s: string) => new Date(s).toLocaleString('es-PE')

async function load() {
  error.value = ''
  const p = new URLSearchParams({ page: String(f.page), size: '20' })
  if (f.type) p.set('type', f.type)
  if (f.status) p.set('status', f.status)
  try { await api.swr<Page<OperationSummary>>('/operations?' + p, r => { items.value = r.items; total.value = r.total }) } catch (e) { error.value = errorMessage(e) }
}
async function open(id: number) { error.value = ''; reason.value = ''; await api.swr<Operation>('/operations/' + id, r => { detail.value = r }) }
onMounted(async () => { await load(); if (route.query.open) await open(Number(route.query.open)) })
watch(() => [f.type, f.status], () => { f.page = 0; load() })

async function pdf() { window.open(await api.blobUrl(`/operations/${detail.value!.id}/receipt`), '_blank') }
async function act(path: string, body?: unknown, key?: string) {
  error.value = ''
  try {
    detail.value = key ? await api.operate<Operation>(path, body, key) : await api.post<Operation>(path, body)
    await load()
  } catch (e) { error.value = errorMessage(e) }
}
const confirmar = async () => {
  if (await ask({ title: '¿Confirmar recibido conforme?', text: 'Quedará registrado que el trabajador recibió las herramientas.', confirmText: 'Confirmar' })) await act(`/operations/${detail.value!.id}/confirm`)
}
const recibir = async () => {
  if (await ask({ title: '¿Confirmar la recepción?', text: 'Las herramientas pasarán a la ubicación de destino.', confirmText: 'Confirmar' })) await act(`/operations/${detail.value!.id}/receive`)
}
const revertir = async () => {
  if (!reason.value.trim()) { error.value = 'Indique el motivo de la reversión'; return }
  if (!(await ask({ title: '¿Revertir este comprobante?', text: 'Las herramientas volverán al estado anterior. Esta acción queda en el historial y no se puede deshacer.', confirmText: 'Revertir', danger: true }))) return
  return act(`/operations/${detail.value!.id}/reverse`, { reason: reason.value.trim() }, crypto.randomUUID())
}
</script>

<template>
  <PageHeader title="Comprobantes" />
  <div class="row" style="margin-bottom:1rem">
    <Choice v-model="f.type" :options="TYPE_OPTS" />
    <Choice v-model="f.status" :options="STATUS_OPTS" />
  </div>
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <div class="tscroll"><table>
    <thead><tr><th>N°</th><th>Tipo</th><th>Estado</th><th>Trabajador</th><th>Herram.</th><th>Fecha</th><th>Por</th></tr></thead>
    <tbody>
      <tr v-for="o in items" :key="o.id" class="clickable" @click="open(o.id)">
        <td><button class="link">{{ o.number }}</button></td><td>{{ o.type }}</td><td><span class="tag">{{ o.status }}</span></td>
        <td>{{ o.employee ?? '—' }}</td><td>{{ o.assetCount }}</td><td>{{ fmt(o.createdAt) }}</td><td>{{ o.createdBy }}</td>
      </tr>
      <tr v-if="!items.length"><td colspan="7">Sin comprobantes.</td></tr>
    </tbody>
  </table></div>
  <div class="row" style="margin-top:.6rem">
    <button :disabled="f.page === 0" @click="f.page--; load()">←</button><span>{{ total }} en total · página {{ f.page + 1 }}</span>
    <button :disabled="(f.page + 1) * 20 >= total" @click="f.page++; load()">→</button>
  </div>

  <Modal v-if="detail" :title="`${detail.number} · ${detail.status}`" wide @close="detail = null">
    <p>{{ detail.type }} · {{ fmt(detail.createdAt) }} · {{ detail.createdBy }}<span v-if="detail.employee"> · {{ detail.employee }}</span></p>
    <p v-if="detail.notes"><small>{{ detail.notes }}</small></p>
    <div class="tscroll"><table>
      <tr v-for="l in detail.lines" :key="l.movementId">
        <td>{{ l.assetCode }}</td><td>{{ l.assetName }}</td><td>{{ l.movementType }}</td><td>{{ l.fromLocation ?? '—' }} → {{ l.toLocation ?? '—' }}</td><td>{{ l.conditionAfter ?? '' }}</td>
      </tr>
    </table></div>
    <p v-if="error" style="color:var(--err)">{{ error }}</p>
    <div class="row" style="margin-top:.8rem">
      <button @click="pdf">Ver comprobante PDF</button>
      <button v-if="detail.type === 'ENTREGA' && detail.status === 'PENDIENTE_CONFIRMACION' && can('custody:deliver')" class="primary" @click="confirmar">Confirmar recibido conforme</button>
      <button v-if="detail.type === 'TRASLADO' && detail.status === 'PENDIENTE_CONFIRMACION' && can('custody:receive')" class="primary" @click="recibir">Confirmar recepción en destino</button>
    </div>
    <div v-if="can('movement:reverse') && detail.status !== 'ANULADO' && detail.type !== 'AJUSTE'" class="row" style="margin-top:.8rem">
      <input v-model="reason" placeholder="Motivo para revertir este comprobante" />
      <button class="danger" @click="revertir">Revertir</button>
    </div>
  </Modal>
</template>
