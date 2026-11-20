<template>
  <ContentWrap class="warehouse-stock" :body-style="{ padding: '0' }" :aria-busy="loading">
    <header class="warehouse-stock__header">
      <div><h2>本仓物料列表</h2><p>按物料查看当前库存与可用数量。</p></div>
      <div class="warehouse-stock__actions"><el-button :disabled="loading" plain @click="getList"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button><el-button v-if="checkPermi(['project:stock-initialization:create'])" type="primary" @click="openInitialization">首次库存初始化</el-button></div>
    </header>
    <form class="warehouse-stock__filters" role="search" @submit.prevent="search">
      <label :for="`warehouse-material-${warehouseId}`">物料搜索</label>
      <el-input :id="`warehouse-material-${warehouseId}`" v-model="query.keyword" clearable maxlength="128" placeholder="输入物料名称或编码" @clear="search" />
      <div class="warehouse-stock__filter-actions"><el-button type="primary" native-type="submit">搜索</el-button><el-button @click="reset">重置</el-button></div>
    </form>
    <div v-if="initializationNotice" class="warehouse-stock__error" role="alert">{{ initializationNotice }}</div>
    <div v-if="error" class="warehouse-stock__error" role="alert"><p>{{ error }}</p><el-button :disabled="loading" type="primary" plain @click="getList">重新加载</el-button></div>
    <div v-if="batchNotice" class="warehouse-stock__error" role="alert">{{ batchNotice }}</div>
    <el-table v-if="!error" v-loading="loading" :data="list" :empty-text="query.keyword ? '本仓没有匹配的物料，请调整筛选条件' : '本仓暂无物料'">
      <el-table-column prop="materialCode" label="物料编码" min-width="140" show-overflow-tooltip />
      <el-table-column prop="materialName" label="物料名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="specModel" label="规格型号" min-width="160" show-overflow-tooltip />
      <el-table-column prop="unit" label="单位" width="90" />
      <el-table-column label="库存数量" min-width="145" align="right"><template #default="{ row }"><strong>{{ formatStockQuantity(row.currentStock) }}</strong></template></el-table-column>
      <el-table-column label="可用数量" min-width="145" align="right"><template #default="{ row }">{{ formatStockQuantity(row.availableStock) }}</template></el-table-column>
      <el-table-column label="安全库存" min-width="145" align="right"><template #default="{ row }">{{ formatStockQuantity(row.safeStock) }}</template></el-table-column>
      <el-table-column v-if="canViewBatches || canEditSafetyStock" label="操作" :width="canViewBatches && canEditSafetyStock ? 190 : 110" fixed="right">
        <template #default="{ row }">
          <el-button v-if="canViewBatches" link type="primary" @click="openBatches(row)">批次详情</el-button>
          <el-button v-if="canEditSafetyStock" link type="primary" @click="openSafetyStock(row)">设置安全库存</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="!error" class="warehouse-stock__footer"><span>共 {{ total }} 种物料</span><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="getList" /></div>
    <WarehouseBatchDetail ref="batchRef" :warehouse-id="warehouseId" @view-cost="id => emit('viewCost', id)" />
    <StockInitializationForm ref="initializationRef" :warehouse-id="warehouseId" @success="handleInitialized" />
    <WarehouseSafeStockForm v-if="canEditSafetyStock" ref="safetyStockRef" :warehouse-id="warehouseId" @success="handleSafetyStockSaved" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { ProjectWarehouseStockApi, type ProjectWarehouseStockVO } from '@/api/project/warehouse/stock'
import { formatBatchQuantity } from './warehouseBatchDisplay'
import { warehouseError } from './warehouseError'
import { checkPermi } from '@/utils/permission'
import StockInitializationForm from './StockInitializationForm.vue'
import WarehouseBatchDetail from './WarehouseBatchDetail.vue'
import WarehouseSafeStockForm from './WarehouseSafeStockForm.vue'
import { WAREHOUSE_STOCK_PERMISSIONS } from '@/api/project/warehouse/batch'

const props = defineProps<{ warehouseId: string }>()
const emit = defineEmits<{ viewCost: [id: string] }>()
const formatStockQuantity = (value: unknown) => {
  const text = value == null ? '' : String(value).trim()
  if (!text) return '未记录'
  try { return formatBatchQuantity(text) }
  catch (cause) { console.error('本仓库存数量展示失败：数量格式异常', cause); return '数量异常' }
}
const query = reactive({ pageNo: 1, pageSize: 10, keyword: '' })
const list = ref<ProjectWarehouseStockVO[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const initializationNotice = ref('')
const batchNotice = ref('')
const canViewBatches = computed(() => checkPermi(WAREHOUSE_STOCK_PERMISSIONS))
const canEditSafetyStock = computed(() => checkPermi(['project:material:update']))
const safetyStockRef = ref<InstanceType<typeof WarehouseSafeStockForm>>()
const openSafetyStock = (row: ProjectWarehouseStockVO) => safetyStockRef.value?.open(row)
const handleSafetyStockSaved = (warehouseId: string) => {
  if (warehouseId === props.warehouseId) void getList()
}
const batchRef = ref<InstanceType<typeof WarehouseBatchDetail>>()
const openBatches = (row: ProjectWarehouseStockVO) => {
  if (!checkPermi(WAREHOUSE_STOCK_PERMISSIONS)) { batchNotice.value = '批次详情打开失败：没有库存查看权限'; return }
  if (row.warehouseId !== props.warehouseId) { batchNotice.value = '批次详情打开失败：库存记录不属于当前仓库，请刷新后重试'; return }
  batchNotice.value = ''
  void batchRef.value?.open(row)
}
const initializationRef = ref<InstanceType<typeof StockInitializationForm>>()
const openInitialization = () => {
  if (!checkPermi(['project:stock-initialization:create'])) { initializationNotice.value = '首次库存初始化失败：没有初始化操作权限'; return }
  initializationNotice.value = ''
  initializationRef.value?.open()
}
const handleInitialized = async (warehouseId: string) => {
  if (warehouseId !== props.warehouseId) return
  const refreshed = await getList()
  if (warehouseId === props.warehouseId && !refreshed) initializationNotice.value = `初始化已确认，但本仓库存刷新失败：${error.value || '查询已变化，请重新加载'}`
}
let requestId = 0
const getList = async () => {
  const current = ++requestId
  const warehouseId = props.warehouseId
  list.value = []
  total.value = 0
  error.value = ''
  loading.value = false
  if (!/^[1-9]\d{0,18}$/.test(warehouseId) || (warehouseId.length === 19 && warehouseId > '9223372036854775807')) {
    error.value = '本仓库存加载失败：仓库参数无效，请从仓库菜单重新进入'
    return false
  }
  loading.value = true
  try {
    const data = await ProjectWarehouseStockApi.getStockPage({ ...query, keyword: query.keyword.trim() || undefined, warehouseId })
    if (current !== requestId) return false
    if (!Array.isArray(data?.list) || !Number.isInteger(data.total) || data.total < 0 || data.list.some(row => String(row.warehouseId) !== warehouseId)) {
      throw new Error('本仓库存分页响应或仓库范围无效')
    }
    list.value = data.list
    total.value = data.total
    initializationNotice.value = ''
    return true
  } catch (cause) {
    if (current === requestId) error.value = warehouseError('本仓库存加载失败', cause)
    return false
  } finally {
    if (current === requestId) loading.value = false
  }
}
const search = () => { query.pageNo = 1; return getList() }
const reset = () => { query.keyword = ''; return search() }
watch(() => props.warehouseId, () => { query.pageNo = 1; query.keyword = ''; initializationNotice.value = ''; batchNotice.value = ''; void getList() }, { immediate: true })
onBeforeUnmount(() => { requestId++ })
</script>

<style scoped lang="scss">
.warehouse-stock { overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.warehouse-stock__header { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 20px 22px; border-bottom: 1px solid var(--ui-border); }
.warehouse-stock__actions { display: flex; align-items: center; gap: 8px; }
.warehouse-stock__filters { display: grid; grid-template-columns: auto minmax(220px, 380px) auto; justify-content: start; align-items: center; gap: 12px; margin: 0; padding: 16px 22px; border-bottom: 1px solid var(--ui-border); }
.warehouse-stock__filters label { color: var(--ui-text-secondary); font-size: 14px; white-space: nowrap; }
.warehouse-stock__filter-actions { display: flex; gap: 8px; }
.warehouse-stock__filter-actions :deep(.el-button) { margin: 0; }
.warehouse-stock__header h2 { margin: 0; color: var(--ui-navy-900); font-size: 18px; }
.warehouse-stock__header p { margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; }
.warehouse-stock :deep(.el-table__header th) { height: 44px; color: var(--ui-navy-800); }
.warehouse-stock :deep(.el-table__row td) { height: 48px; font-variant-numeric: tabular-nums; }
.warehouse-stock__error { margin: 20px; padding: 16px; border-left: 3px solid var(--ui-danger); background: var(--ui-canvas); }
.warehouse-stock__footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 20px; color: var(--ui-text-secondary); font-size: 13px; }
.warehouse-stock__footer :deep(.pagination-container) { margin: 0; }
@media (max-width: 768px) { .warehouse-stock__footer { align-items: flex-start; flex-direction: column; overflow-x: auto; } }
@media (max-width: 620px) { .warehouse-stock__filters { grid-template-columns: minmax(0, 1fr); justify-content: stretch; } }
</style>
