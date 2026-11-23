<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import SelectionPanel from '@/components/SelectionPanel.vue'
import { queryProjectReport } from '@/api/report'

const props = defineProps<{ reportCode: string; fieldCode: string; label: string; modelValue: string; asOfDate?: string }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: string): void }>()
const open = ref(false), keyword = ref(''), loading = ref(false), error = ref('')
const options = ref<string[]>([])
let generation = 0
const matches = computed(() => {
  const search = keyword.value.trim().toLocaleLowerCase()
  return options.value.filter(value => value.toLocaleLowerCase().includes(search))
})
const load = async () => {
  const current = ++generation
  loading.value = true
  error.value = ''
  options.value = []
  try {
    const result = await queryProjectReport({ reportCode: props.reportCode, asOfDate: props.asOfDate || undefined, filters: [], groupBy: [], sorts: [] })
    if (current !== generation || !open.value) return
    const rows = (result.sections || []).flatMap(section => section.rows)
    options.value = [...new Set(rows.map(row => row[props.fieldCode])
      .filter((value): value is string => typeof value === 'string' && Boolean(value.trim())))]
  } catch {
    if (current === generation) error.value = `${props.label}选项读取失败，请重试`
  } finally {
    if (current === generation) loading.value = false
  }
}
const close = () => { open.value = false; generation++; loading.value = false }
const show = () => { open.value = true; keyword.value = ''; void load() }
const select = (value: string) => { emit('update:modelValue', value); close() }
watch(() => props.asOfDate, () => { if (open.value) void load() }, { flush: 'sync' })
onBeforeUnmount(close)
</script>

<template>
  <view>
    <view class="filter-field" role="button" @click="show">
      <text>{{ modelValue || `选择${label}` }}</text><uni-icons type="bottom" :size="18" color="#727f80" />
    </view>
    <SelectionPanel :open="open" :title="`选择${label}`" v-model:keyword="keyword" :search-placeholder="`搜索${label}`" @close="close">
      <view class="filter-option" role="button" @click="select('')">全部</view>
      <view v-for="value in matches" :key="value" class="filter-option" :class="{ selected: value === modelValue }" role="button" @click="select(value)">{{ value }}</view>
      <view v-if="loading" class="filter-message">正在加载{{ label }}…</view>
      <view v-else-if="error" class="filter-message"><text>{{ error }}</text><button @click="load">重试</button></view>
      <view v-else-if="!matches.length" class="filter-message">没有匹配的{{ label }}</view>
    </SelectionPanel>
  </view>
</template>

<style scoped>
.filter-field{display:flex;align-items:center;justify-content:space-between;gap:16rpx;min-height:82rpx;padding:0 20rpx;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;font-size:25rpx}.filter-field text:first-child{min-width:0;overflow-wrap:anywhere}.filter-option{padding:28rpx 20rpx;border-bottom:1rpx solid var(--zx-color-border);font-size:28rpx;line-height:1.6;overflow-wrap:anywhere}.filter-option.selected{color:var(--zx-color-primary-dark);background:var(--zx-color-primary-soft);font-weight:600}.filter-message{padding:32rpx 20rpx;color:var(--zx-color-muted);font-size:26rpx}
</style>
