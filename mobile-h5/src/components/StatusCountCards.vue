<template>
  <section class="status-counts" aria-label="状态统计" :aria-busy="loading">
    <p class="status-counts-note">按当前查询条件统计各状态，不受分页影响</p>
    <p v-if="loading" role="status">正在统计状态…</p>
    <p v-else-if="error" role="alert">{{ error }} <button type="button" @click="reload">重试</button></p>
    <div v-else-if="visibleCounts.length" class="status-counts-grid">
      <div v-for="item in visibleCounts" :key="item.value"><span>{{ item.label }}</span><strong>{{ item.count }}</strong></div>
    </div>
    <p v-else>当前查询条件下暂无记录</p>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { request as http } from '@/utils/request'
const props = defineProps<{
  states: Array<{ value: string; label: string }>
  request: { url: string; params?: Record<string, unknown>; statusField?: string }
  refreshKey?: number
}>()
const counts = ref<Array<{ value: string; label: string; count: number }>>([])
const loading = ref(false), error = ref('')
const visibleCounts = computed(() => counts.value.filter(item => item.count > 0))
let generation = 0
async function reload() {
  const current = ++generation
  const states = props.states.map(state => ({ ...state }))
  const { url, statusField = 'status' } = props.request
  const params = { ...props.request.params }
  loading.value = true
  error.value = ''
  counts.value = []
  const result: typeof counts.value = []
  let next = 0
  try {
    await Promise.all(Array.from({ length: Math.min(4, states.length) }, async () => {
      while (next < states.length && current === generation) {
        const index = next++, state = states[index]
        const page = await http.get<{ total: number }>({ url, params: { ...params, [statusField]: state.value, pageNo: 1, pageSize: 1 } })
        if (!Number.isSafeInteger(page.total) || page.total < 0) throw new Error('状态统计返回了无效数量')
        result[index] = { ...state, count: page.total }
      }
    }))
    if (current === generation) counts.value = result
  } catch (cause) {
    if (current === generation) error.value = cause instanceof Error ? cause.message : '状态统计失败，请重试'
  } finally {
    if (current === generation) loading.value = false
  }
}
watch(() => JSON.stringify([props.request, props.states, props.refreshKey]), reload, { immediate: true })
onBeforeUnmount(() => { generation++ })
</script>

<style scoped>
.status-counts { margin-top: 16px; }
.status-counts p { font-size: 12px; color: var(--ui-text-secondary); line-height: 1.6; }
.status-counts-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.status-counts-grid > div { padding: 12px 6px; text-align: center; border: 1px solid var(--ui-border); border-radius: 12px; background: #f8fbff; }
.status-counts-grid span { display: block; font-size: 12px; color: var(--ui-text-secondary); }
.status-counts-grid strong { display: block; margin-top: 6px; font-size: 22px; color: var(--ui-text); }
.status-counts [role=alert] { color: var(--ui-danger); }
.status-counts button { min-height: 44px; padding: 0 12px; color: var(--ui-blue-600); border: 1px solid var(--ui-border); border-radius: 8px; background: white; }
</style>
