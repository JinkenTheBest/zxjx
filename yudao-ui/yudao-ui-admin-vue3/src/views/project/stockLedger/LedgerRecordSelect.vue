<template>
  <el-select
    :model-value="modelValue ? (field === 'bizId' ? `${bizType || selectedRow?.bizType}:${modelValue}` : modelValue) : undefined"
    :loading="loading"
    :placeholder="field === 'ledgerId' ? '请选择流水' : '请选择业务单据'"
    :no-data-text="error || '当前已加载记录中没有匹配项'"
    :filter-method="filterOptions"
    clearable
    filterable
    @change="selectRecord"
    @visible-change="openOptions"
  >
    <el-option v-for="item in visibleOptions" :key="item.key" :label="item.label" :value="item.value" />
    <template #footer>
      <div class="ledger-options-footer">
        <span>{{ error || `已加载 ${rows.length} / ${total} 条流水，可检索已加载的单号、名称或编号` }}</span>
        <el-button v-if="error || rows.length < total" link type="primary" :loading="loading" @click="loadMore">
          {{ error ? '重新加载' : '加载更多' }}
        </el-button>
      </div>
    </template>
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectStockLedgerApi, type ProjectStockLedgerVO } from '@/api/project/stockLedger'

const props = defineProps<{
  modelValue?: string
  field: 'ledgerId' | 'bizId'
  projectId?: string
  materialId?: string
  bizType?: string
  bizId?: string
}>()
const emit = defineEmits<{
  'update:modelValue': [value: string | undefined]
  'business-change': [value: string]
}>()
const rows = ref<ProjectStockLedgerVO[]>([])
const selectedRow = ref<ProjectStockLedgerVO>()
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const opened = ref(false)
let sequence = 0
const options = computed(() => {
  const result = new Map<string, { key: string; value: string; label: string; bizType: string }>()
  const selected = selectedRow.value
  const availableRows = [...rows.value]
  if (selected && String(props.field === 'ledgerId' ? selected.id : selected.bizId) === props.modelValue) availableRows.push(selected)
  for (const row of availableRows) {
    const value = String(props.field === 'ledgerId' ? row.id : row.bizId)
    const key = props.field === 'ledgerId' ? value : `${row.bizType}:${value}`
    const business = row.bizNo || row.bizDescription || `业务编号 ${row.bizId}`
    const label = props.field === 'ledgerId'
      ? [`流水 ${row.id}`, row.materialName, business].filter(Boolean).join(' · ')
      : [business, row.projectName].filter(Boolean).join(' · ')
    result.set(key, { key, value: props.field === 'bizId' ? key : value, label, bizType: row.bizType })
  }
  return [...result.values()]
})
const visibleOptions = computed(() => options.value.filter((item) =>
  `${item.label} ${item.value}`.toLowerCase().includes(keyword.value.toLowerCase())
))
const filterOptions = (value: string) => { keyword.value = value.trim() }
const loadMore = async () => {
  if (loading.value) return
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    const page = await ProjectStockLedgerApi.getStockLedgerPage({
      pageNo: pageNo.value, pageSize: 100,
      projectId: props.projectId, materialId: props.materialId, bizType: props.bizType, bizId: props.bizId
    })
    if (current !== sequence) return
    rows.value = [...rows.value, ...page.list]
    total.value = page.total
    pageNo.value += 1
  } catch {
    if (current === sequence) error.value = '选项加载失败，请重试'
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
const selectRecord = (value?: string) => {
  selectedRow.value = rows.value.find((row) =>
    (props.field === 'bizId' ? `${row.bizType}:${row.bizId}` : String(row.id)) === value
  )
  if (props.field === 'bizId' && value) {
    const item = options.value.find((option) => option.value === value)
    if (!item) return
    emit('business-change', item.bizType)
    emit('update:modelValue', value.slice(value.indexOf(':') + 1))
  } else emit('update:modelValue', value || undefined)
}
watch(() => [props.projectId, props.materialId, props.bizType, props.bizId], () => {
  sequence += 1
  rows.value = []
  total.value = 0
  pageNo.value = 1
  loading.value = false
  error.value = ''
  if (opened.value) void loadMore()
})
watch(() => props.modelValue, async (value) => {
  if (!value || (selectedRow.value && String(props.field === 'ledgerId' ? selectedRow.value.id : selectedRow.value.bizId) === value)) return
  try {
    const page = await ProjectStockLedgerApi.getStockLedgerPage({
      pageNo: 1, pageSize: 1, [props.field]: value, bizType: props.bizType
    })
    if (props.modelValue === value) selectedRow.value = page.list[0]
  } catch {
    if (props.modelValue === value) error.value = '已选记录加载失败，请重新选择'
  }
}, { immediate: true })
onBeforeUnmount(() => { sequence += 1 })
</script>

<style scoped>
.ledger-options-footer { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; max-width: 480px; color: var(--el-text-color-secondary); font-size: 12px; }
</style>
