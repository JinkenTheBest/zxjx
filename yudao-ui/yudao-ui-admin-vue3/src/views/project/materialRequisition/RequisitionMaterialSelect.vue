<template>
  <el-select :model-value="displayValue" :disabled="disabled || !warehouseId" :loading="loading" filterable remote clearable fit-input-width :remote-method="search" :placeholder="warehouseId ? '请选择或检索本仓物料' : '请先选择仓库'" @update:model-value="emit('update:modelValue', String($event || ''))">
    <el-option v-for="item in options" :key="item.materialId" :value="item.materialId" :label="materialLabel(item)" />
    <template #empty>{{ loading ? '正在加载本仓物料' : error || '本仓没有匹配的物料' }}</template>
    <template #footer>
      <el-button v-if="error" link type="danger" :loading="loading" @click="retry">{{ error }}，点击重试</el-button>
      <el-button v-else-if="hasMore" link type="primary" :loading="loading" @click="loadMore">加载更多</el-button>
    </template>
  </el-select>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ProjectWarehouseStockApi, type ProjectWarehouseStockVO } from '@/api/project/warehouse/stock'

const props = withDefaults(defineProps<{ modelValue?: string; warehouseId: string; active?: boolean; disabled?: boolean }>(), { modelValue: '', active: true })
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const options = ref<ProjectWarehouseStockVO[]>([])
const displayValue = computed(() => options.value.some(item => item.materialId === props.modelValue) ? props.modelValue : '')
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const page = ref(1)
const hasMore = ref(false)
let sequence = 0
let selectedSequence = 0
let retryAppend = false
const materialLabel = (item: ProjectWarehouseStockVO) => [item.materialName, item.materialCode, item.specModel, `可领 ${item.availableStock} ${item.unit}`].filter(Boolean).join(' · ')
const merge = (items: ProjectWarehouseStockVO[]) => [...new Map(items.map(item => [item.materialId, item])).values()]
const validateOption = (item: ProjectWarehouseStockVO, warehouseId: string) => {
  if (item.warehouseId !== warehouseId || !item.materialId || !item.materialName?.trim()) throw new Error('本仓物料返回信息不完整或仓库不一致')
  return item
}
const search = async (value = '', append = false) => {
  if (!props.active || !props.warehouseId || props.disabled) return
  const current = ++sequence, warehouseId = props.warehouseId
  const targetPage = append ? page.value + 1 : 1
  keyword.value = value.trim(); retryAppend = append
  if (!append) { options.value = options.value.filter(item => item.materialId === props.modelValue); hasMore.value = false }
  loading.value = true; error.value = ''
  try {
    const result = await ProjectWarehouseStockApi.getStockPage({ warehouseId, pageNo: targetPage, pageSize: 20, keyword: keyword.value || undefined, requisition: true })
    if (current !== sequence || !props.active || props.warehouseId !== warehouseId) return
    if (!Number.isSafeInteger(result.total) || result.total < 0) throw new Error('本仓物料分页数量无效')
    options.value = merge([...options.value, ...result.list.map(item => validateOption(item, warehouseId))])
    page.value = targetPage
    hasMore.value = result.total > targetPage * 20
  } catch (cause) {
    if (current === sequence) { error.value = '领料物料查询失败'; console.error('领料物料查询失败：本仓物料加载失败', cause) }
  } finally { if (current === sequence) loading.value = false }
}
const restoreSelected = async () => {
  const current = ++selectedSequence, warehouseId = props.warehouseId, id = props.modelValue
  if (!props.active || !warehouseId || !id || options.value.some(item => item.materialId === id)) return
  try {
    const result = await ProjectWarehouseStockApi.getStock(warehouseId, id, true)
    if (current !== selectedSequence || !props.active || props.warehouseId !== warehouseId || props.modelValue !== id) return
    if (result.materialId !== id) throw new Error('已选物料返回标识不一致')
    options.value = merge([...options.value, validateOption(result, warehouseId)])
  } catch (cause) {
    if (current === selectedSequence) { error.value = '已选领料物料加载失败'; console.error('已选领料物料加载失败：名称回显失败', cause) }
  }
}
const loadMore = () => { if (!loading.value && hasMore.value) return search(keyword.value, true) }
const retry = async () => {
  if (error.value === '已选领料物料加载失败') { error.value = ''; await restoreSelected() }
  else await search(keyword.value, retryAppend)
}
watch(() => [props.warehouseId, props.active], () => {
  sequence++; selectedSequence++; options.value = []; loading.value = false; error.value = ''; keyword.value = ''; page.value = 1; hasMore.value = false; retryAppend = false
  void restoreSelected()
}, { immediate: true, flush: 'sync' })
watch(() => props.modelValue, () => { void restoreSelected() }, { flush: 'sync' })
</script>
