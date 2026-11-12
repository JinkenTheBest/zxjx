<template>
  <el-select :model-value="modelValue" :disabled="disabled" :loading="loading" filterable remote clearable fit-input-width :remote-method="search" placeholder="请选择仍有未入库物料的采购审批" @update:model-value="emit('update:modelValue', String($event || ''))">
    <template #label>{{ selectedLabel || '采购审批名称读取中' }}</template>
    <el-option v-for="item in options" :key="item.id" :value="item.id" :label="item.planNo" />
    <template #empty>{{ loading ? '加载中' : error || '暂无仍有未入库物料的采购审批' }}</template>
    <template #footer>
      <el-button v-if="error" link type="danger" @click="retry">{{ error }}，点击重试</el-button>
      <el-button v-else-if="hasMore" link type="primary" :loading="loading" @click="loadMore">加载更多</el-button>
    </template>
  </el-select>
</template>
<script setup lang="ts">
import { ProjectPlanApprovalApi } from '@/api/project/planApproval'
import { PurchaseInboundApi, type PurchaseOwnerType, type PurchaseSourceOption } from '@/api/project/purchaseInbound'
import { normalizeWarehouseId } from '@/api/project/warehouse'
const props = withDefaults(defineProps<{ modelValue: string; ownerType: PurchaseOwnerType; selectedSource?: PurchaseSourceOption; active?: boolean; disabled?: boolean }>(), { active: true })
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const options = ref<PurchaseSourceOption[]>([])
const selectedLabel = ref('')
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const page = ref(1)
const hasMore = ref(false)
let sequence = 0
let selectedSequence = 0
let retryAppend = false
const option = (item: PurchaseSourceOption): PurchaseSourceOption => {
  const id = normalizeWarehouseId(item?.id)
  if (!id || typeof item.planNo !== 'string' || !item.planNo.trim()) throw new Error('采购来源信息无效')
  return { id, planNo: item.planNo }
}
const search = async (value = '', append = false) => {
  if (!props.active) return
  const current = ++sequence, ownerType = props.ownerType
  const targetPage = append ? page.value + 1 : 1
  keyword.value = value; retryAppend = append
  if (!append) { options.value = []; hasMore.value = false }
  loading.value = true; error.value = ''
  try {
    const pages = ownerType === 'COMPANY'
      ? [await PurchaseInboundApi.companySourcePage({ pageNo: targetPage, pageSize: 20, planNo: value || undefined })]
      : await Promise.all(['purchase', '采购'].map(planType => ProjectPlanApprovalApi.getPlanPage({ pageNo: targetPage, pageSize: 20, status: 'approved', planType, excludeFullyInbound: true, planNo: value || undefined })))
    if (current !== sequence || !props.active || ownerType !== props.ownerType) return
    const incoming = pages.flatMap(result => result.list.map(option))
    options.value = [...new Map([...options.value, ...incoming].map(item => [item.id, item])).values()]
    page.value = targetPage
    hasMore.value = pages.some(result => result.total > targetPage * 20)
  } catch { if (current === sequence) error.value = '采购计划加载失败' }
  finally { if (current === sequence) loading.value = false }
}
const loadMore = () => { if (!loading.value && hasMore.value) return search(keyword.value, true) }
const retry = () => error.value === '已选采购计划加载失败' ? restoreSelected() : search(keyword.value, retryAppend)
const restoreSelected = async () => {
  const current = ++selectedSequence, id = props.modelValue, ownerType = props.ownerType
  if (!props.active || !id) { selectedLabel.value = ''; return }
  const selected = options.value.find(item => item.id === id)
  if (selected) { selectedLabel.value = selected.planNo; return }
  selectedLabel.value = ''
  error.value = ''
  try {
    if (ownerType === 'COMPANY') {
      if (!props.selectedSource || props.selectedSource.id !== id) throw new Error('缺少已授权采购来源标签')
      selectedLabel.value = option(props.selectedSource).planNo; return
    }
    const item = await ProjectPlanApprovalApi.getPlan(id)
    if (current !== selectedSequence || !props.active || props.modelValue !== id || props.ownerType !== ownerType) return
    if (item.status !== 'approved' || !['purchase', '采购'].includes(item.planType)) throw new Error('采购计划不可选')
    selectedLabel.value = option(item).planNo
  } catch { if (current === selectedSequence) error.value = '已选采购计划加载失败' }
}
watch(() => [props.ownerType, props.active], () => {
  sequence++; selectedSequence++; options.value = []; selectedLabel.value = ''; loading.value = false; error.value = ''; keyword.value = ''; page.value = 1; hasMore.value = false; retryAppend = false
  void restoreSelected()
}, { immediate: true, flush: 'sync' })
watch(() => [props.modelValue, props.selectedSource], () => { void restoreSelected() }, { flush: 'sync' })
</script>
