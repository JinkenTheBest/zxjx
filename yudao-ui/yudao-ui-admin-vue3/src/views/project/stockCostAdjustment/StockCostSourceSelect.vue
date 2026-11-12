<template>
  <div class="cost-source-select">
    <el-form inline :model="query" @submit.prevent="search">
      <el-form-item label="原入库单号"><el-input v-model="query.sourceDocumentNo" clearable maxlength="100" placeholder="输入入库单号" :disabled="disabled" /></el-form-item>
      <el-form-item label="存货名称"><el-input v-model="query.materialName" clearable maxlength="100" placeholder="输入存货名称" :disabled="disabled" /></el-form-item>
      <el-form-item><el-button type="primary" :disabled="disabled" @click="search">搜索来源</el-button></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon><el-button link @click="load">重新加载</el-button></el-alert>
    <el-table v-else v-loading="loading" :data="list" row-key="sourceItemId" border empty-text="暂无可选择的采购入库来源">
      <el-table-column label="原入库单号" prop="sourceDocumentNo" min-width="145" show-overflow-tooltip />
      <el-table-column label="仓库" prop="warehouseName" min-width="110" show-overflow-tooltip />
      <el-table-column label="存货" prop="materialName" min-width="130" show-overflow-tooltip />
      <el-table-column label="规格型号" prop="specModel" min-width="100" show-overflow-tooltip />
      <el-table-column label="单位" prop="unit" width="65" />
      <el-table-column label="整批数量" min-width="100"><template #default="{ row }">{{ formatCostQuantity(row.inboundQty) }}</template></el-table-column>
      <el-table-column label="当前单价（元）" min-width="125"><template #default="{ row }">{{ formatCostPrice(row.currentUnitPrice) }}</template></el-table-column>
      <el-table-column label="操作" width="75"><template #default="{ row }"><el-button link type="primary" :disabled="disabled" @click="select(row)">选择</el-button></template></el-table-column>
    </el-table>
    <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" :disabled="disabled" @pagination="load" />
  </div>
</template>
<script setup lang="ts">
import { ProjectStockCostAdjustmentApi, type StockCostAdjustmentSource } from '@/api/project/stockCostAdjustment'
import { checkPermi } from '@/utils/permission'
import { formatCostQuantity, formatCostPrice, stockCostError } from './stockCostAdjustmentDisplay'
const props = withDefaults(defineProps<{ active?: boolean; disabled?: boolean; warehouseId?: string }>(), { active: true, disabled: false })
const emit = defineEmits<{ 'update:modelValue': [source: StockCostAdjustmentSource] }>()
const query = reactive({ pageNo: 1, pageSize: 5, sourceDocumentNo: '', materialName: '' })
const list = ref<StockCostAdjustmentSource[]>([]), total = ref(0), loading = ref(false), error = ref('')
const canCreate = computed(() => checkPermi(['project:stock-cost-adjustment:create']))
let generation = 0
const load = async () => {
  const current = ++generation
  if (!props.active || props.disabled) return
  error.value = ''; list.value = []; total.value = 0
  if (!canCreate.value) { loading.value = false; error.value = '成本调整来源加载失败：没有新建权限'; return }
  loading.value = true
  try {
    const result = await ProjectStockCostAdjustmentApi.getSourcePage({ ...query, warehouseId: props.warehouseId })
    if (current !== generation || !props.active || !canCreate.value) return
    list.value = result.list; total.value = result.total
  } catch (cause) { if (current === generation) error.value = stockCostError('成本调整来源加载失败', cause) }
  finally { if (current === generation) loading.value = false }
}
const search = () => { if (!props.disabled) { query.pageNo = 1; return load() } }
const select = (row: StockCostAdjustmentSource) => {
  if (!props.active || props.disabled || loading.value || !canCreate.value || !list.value.some(item => item.sourceItemId === row.sourceItemId && item.sourceDocumentId === row.sourceDocumentId)) return
  emit('update:modelValue', row)
}
watch(() => [props.active, props.warehouseId, canCreate.value], () => {
  generation++; loading.value = false; list.value = []; total.value = 0; error.value = ''; query.pageNo = 1
  if (props.active) void load()
}, { flush: 'sync' })
onMounted(load)
onBeforeUnmount(() => { generation++ })
</script>
<style scoped>
.cost-source-select { display: grid; gap: 12px; min-width: 0; }
</style>

