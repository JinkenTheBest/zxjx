<template>
  <div>
    <el-select
      :model-value="modelValue == null ? '' : String(modelValue)"
      :disabled="!orderId"
      :loading="loading"
      :remote-method="search"
      :placeholder="orderId ? '请选择发料明细，可搜索发料单号' : '请先选择外协订单'"
      filterable remote clearable class="!w-100%"
      @change="emit('update:modelValue', $event == null ? '' : String($event))"
    >
      <el-option v-for="item in displayedOptions" :key="item.id" :value="item.id" :label="item.label" />
    </el-select>
    <div v-if="error" role="alert">
      {{ error }} <el-button link type="primary" :disabled="loading" @click="load">重试</el-button>
    </div>
    <el-button v-else-if="hasMore" link type="primary" :loading="loading" @click="load">加载更多发料明细</el-button>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingIssueApi } from '@/api/project/outsourcing/issue'

type Option = { id: string; label: string }
const props = defineProps<{ orderId?: string; modelValue?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const options = ref<Option[]>([])
const selected = ref<Option>()
const loading = ref(false)
const error = ref('')
const hasMore = ref(false)
let keyword = ''
let pageNo = 1
let generation = 0
const displayedOptions = computed(() => selected.value && !options.value.some(x => x.id === selected.value?.id)
  ? [selected.value, ...options.value] : options.value)
watch(() => props.modelValue, (id) => {
  selected.value = displayedOptions.value.find(x => x.id === String(id ?? ''))
})
const load = async () => {
  if (!props.orderId || loading.value) return
  const current = generation
  loading.value = true
  error.value = ''
  try {
    const page = await ProjectOutsourcingIssueApi.getIssuePage({
      orderId: String(props.orderId), status: 'CONFIRMED', pageNo, pageSize: 20,
      issueNo: keyword || undefined
    })
    if (current !== generation) return
    const details = await Promise.all(page.list.map(x => ProjectOutsourcingIssueApi.getIssue(String(x.id))))
    if (current !== generation) return
    const next = details.filter(x => String(x.orderId) === String(props.orderId) && x.status === 'CONFIRMED')
      .flatMap(x => (x.items ?? []).map(item => ({
        id: String(item.id),
        label: [x.issueNo, item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot,
          `发料数量 ${item.quantity}${item.unitSnapshot || ''}`].filter(Boolean).join(' · ')
      })))
    options.value = [...new Map([...options.value, ...next].map(x => [x.id, x])).values()]
    selected.value = options.value.find(x => x.id === String(props.modelValue ?? '')) || selected.value
    hasMore.value = page.total > pageNo * 20
    pageNo++
  } catch {
    if (current === generation) error.value = '发料明细加载失败，请重试'
  } finally {
    if (current === generation) loading.value = false
  }
}
const search = (value: string) => {
  generation++
  keyword = value.trim()
  pageNo = 1
  options.value = []
  hasMore.value = false
  loading.value = false
  error.value = ''
  void load()
}
watch(() => props.orderId, () => { selected.value = undefined; search('') }, { immediate: true })
onBeforeUnmount(() => generation++)
</script>
