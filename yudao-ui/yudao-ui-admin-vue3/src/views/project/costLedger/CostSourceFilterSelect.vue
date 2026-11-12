<template>
  <el-select
    :model-value="modelValue ? `${sourceType}:${modelValue}` : undefined"
    :loading="loading"
    placeholder="请选择来源单据"
    :no-data-text="error || '已加载记录中没有匹配项'"
    :filter-method="filterOptions"
    clearable
    filterable
    @change="selectSource"
    @visible-change="openOptions"
  >
    <el-option v-for="item in visibleOptions" :key="item.value" :label="item.label" :value="item.value" />
    <template #footer>
      <div class="source-options-footer">
        <span :role="error ? 'alert' : undefined">{{ error || `已加载 ${rows.length} / ${total} 条成本流水，可检索已加载的单号、名称或编号` }}</span>
        <el-button v-if="error || rows.length < total" link type="primary" :loading="loading" @click="loadMore">
          {{ error ? '重新加载' : '加载更多' }}
        </el-button>
      </div>
    </template>
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectCostLedgerApi, type ProjectCostLedgerVO } from '@/api/project/costLedger'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import { formatCostSource } from '@/views/project/shared/businessDisplay'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'

const props = defineProps<{ modelValue?: string; projectId?: string; sourceType?: string }>()
const emit = defineEmits<{
  'update:modelValue': [value: string | undefined]
  'source-change': [value: string]
}>()
const rows = ref<ProjectCostLedgerVO[]>([])
const selectedRow = ref<ProjectCostLedgerVO>()
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const opened = ref(false)
let sequence = 0
const options = computed(() => {
  const result = new Map<string, { value: string; label: string; row: ProjectCostLedgerVO }>()
  const available = [...rows.value]
  if (selectedRow.value && normalizePositiveLong(selectedRow.value.sourceId) === props.modelValue && selectedRow.value.sourceType === props.sourceType) available.push(selectedRow.value)
  for (const row of available) {
    const id = normalizePositiveLong(row.sourceId)
    if (!id) continue
    const value = `${row.sourceType}:${id}`
    const type = formatCostSource(row.sourceType)
    const sourceLabel = row.sourceType === 'freight_allocation' && row.sourceDocumentId
      ? row.sourceDescription || '运费单' : row.sourceNo || row.sourceDescription || '单号不可用'
    const label = [sourceLabel, type === '未知来源' ? row.sourceType : type, row.projectName].filter(Boolean).join(' · ')
    result.set(value, { value, label, row })
  }
  return [...result.values()]
})
const visibleOptions = computed(() => options.value.filter((item) =>
  `${item.label} ${item.value}`.toLowerCase().includes(keyword.value.toLowerCase())
))
const filterOptions = (value: string) => { keyword.value = value.trim() }
const selectSource = (value?: string) => {
  const option = options.value.find((item) => item.value === value)
  selectedRow.value = option?.row
  if (option) {
    emit('source-change', option.row.sourceType)
    emit('update:modelValue', normalizePositiveLong(option.row.sourceId))
  } else emit('update:modelValue', undefined)
}
const loadMore = async () => {
  if (loading.value) return
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    const page = await ProjectCostLedgerApi.getCostLedgerPage({
      pageNo: pageNo.value, pageSize: 100, projectId: props.projectId, sourceType: props.sourceType
    })
    if (current !== sequence) return
    if (!page.list.length && rows.value.length < page.total) throw new Error('选项分页数据已变化，请重新打开页面后重试')
    rows.value = [...rows.value, ...page.list]
    total.value = page.total
    pageNo.value += 1
  } catch (cause) {
    if (current === sequence) error.value = getBusinessErrorMessage(cause, '成本来源选项加载')
  } finally {
    if (current === sequence) loading.value = false
  }
}
const openOptions = (visible: boolean) => {
  opened.value = visible
  if (visible) {
    keyword.value = ''
    if (!rows.value.length || error.value) void loadMore()
  }
}
watch(() => [props.projectId, props.sourceType], () => {
  sequence += 1
  rows.value = []
  total.value = 0
  pageNo.value = 1
  loading.value = false
  error.value = ''
  keyword.value = ''
  if (!props.modelValue) selectedRow.value = undefined
  if (opened.value) void loadMore()
})
onBeforeUnmount(() => { sequence += 1 })
</script>

<style scoped>
.source-options-footer { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; max-width: 480px; color: var(--el-text-color-secondary); font-size: 12px; }
</style>
