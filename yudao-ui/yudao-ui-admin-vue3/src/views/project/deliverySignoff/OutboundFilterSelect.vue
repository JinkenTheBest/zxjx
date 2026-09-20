<template>
  <el-select
    :model-value="modelValue"
    :loading="loading"
    placeholder="请选择出库单"
    :no-data-text="error || '已加载记录中没有匹配项'"
    :filter-method="filterOptions"
    clearable
    filterable
    @change="(value) => emit('update:modelValue', value || undefined)"
    @visible-change="openOptions"
  >
    <el-option v-for="item in visibleOptions" :key="item.value" :label="item.label" :value="item.value" />
    <template #footer>
      <div class="source-options-footer">
        <span :role="error ? 'alert' : undefined">{{ error || `已加载 ${rows.length} / ${total} 条签收记录，可检索已加载的单号或项目名称` }}</span>
        <el-button v-if="error || rows.length < total" link type="primary" :loading="loading" @click="loadMore">
          {{ error ? '重新加载' : '加载更多' }}
        </el-button>
      </div>
    </template>
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectDeliverySignoffApi, type ProjectDeliverySignoffVO } from '@/api/project/deliverySignoff'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'

const props = defineProps<{ modelValue?: string; projectId?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const rows = ref<ProjectDeliverySignoffVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const opened = ref(false)
let sequence = 0
const options = computed(() => {
  const result = new Map<string, { value: string; label: string }>()
  for (const row of rows.value) {
    const value = normalizePositiveLong(row.outboundId)
    if (!value) continue
    const label = [row.outboundNo || `单号不可用（编号 ${value}）`, row.projectName].filter(Boolean).join(' · ')
    result.set(value, { value, label })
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
    // 使用本页既有读取权限独立遍历关联记录，不从当前结果页截取选项。
    const page = await ProjectDeliverySignoffApi.getSignoffPage({
      pageNo: pageNo.value, pageSize: 100, projectId: props.projectId
    })
    if (current !== sequence) return
    if (!page.list.length && rows.value.length < page.total) throw new Error('选项分页数据已变化，请重新打开页面后重试')
    rows.value = [...rows.value, ...page.list]
    total.value = page.total
    pageNo.value += 1
  } catch (cause) {
    if (current === sequence) error.value = getBusinessErrorMessage(cause, '出库单选项加载')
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
watch(() => props.projectId, () => {
  sequence += 1
  rows.value = []
  total.value = 0
  pageNo.value = 1
  loading.value = false
  error.value = ''
  keyword.value = ''
  if (opened.value) void loadMore()
})
onBeforeUnmount(() => { sequence += 1 })
</script>

<style scoped>
.source-options-footer { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; max-width: 480px; color: var(--el-text-color-secondary); font-size: 12px; }
</style>

