<script setup lang="ts">
import PageHeader from '../components/PageHeader.vue'
import { onMounted, reactive, ref, watch } from 'vue'
import { api, errorMessage } from '../api'
import type { Custody, Page } from '../types'

const items = ref<Custody[]>([])
const total = ref(0)
const error = ref('')
const f = reactive({ overdue: false, page: 0 })
const fmt = (s: string | null) => (s ? new Date(s).toLocaleDateString('es-PE') : '—')

async function load() {
  error.value = ''
  try {
    await api.swr<Page<Custody>>(`/custodies?size=20&page=${f.page}&overdue=${f.overdue}`, r => { items.value = r.items; total.value = r.total })
  } catch (e) { error.value = errorMessage(e) }
}
onMounted(load)
watch(() => f.overdue, () => { f.page = 0; load() })
</script>

<template>
  <PageHeader title="En custodia" subtitle="Herramientas que están en manos de alguien" />
  <label class="row" style="margin-bottom:1rem"><input type="checkbox" v-model="f.overdue" /> Solo con devolución vencida</label>
  <p v-if="error" style="color:var(--err)">{{ error }}</p>
  <div class="tscroll"><table>
    <thead><tr><th>Herramienta</th><th>Trabajador</th><th>Tipo</th><th>Estado</th><th>Entregada</th><th>Devolver antes de</th><th>Comprobante</th></tr></thead>
    <tbody>
      <tr v-for="c in items" :key="c.id" :style="c.overdue ? 'background:#fff1f1' : ''">
        <td><router-link :to="'/assets/' + c.assetId">{{ c.assetCode }}</router-link> · {{ c.assetName }}</td><td>{{ c.employeeName }}</td><td>{{ c.kind }}</td>
        <td><span class="tag">{{ c.status }}</span></td><td>{{ fmt(c.deliveredAt) }}</td><td>{{ fmt(c.expectedReturnAt) }}<b v-if="c.overdue" style="color:var(--err)"> · vencida</b></td><td>{{ c.documentNumber }}</td>
      </tr>
      <tr v-if="!items.length"><td colspan="7">Nada en custodia.</td></tr>
    </tbody>
  </table></div>
  <div class="row" style="margin-top:.6rem">
    <button :disabled="f.page === 0" @click="f.page--; load()">←</button><span>{{ total }} en total · página {{ f.page + 1 }}</span>
    <button :disabled="(f.page + 1) * 20 >= total" @click="f.page++; load()">→</button>
  </div>
</template>
