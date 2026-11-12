<template>
  <ContentWrap class="warehouse-requisition" :body-style="{ padding: '0' }" :aria-busy="loading">
    <header class="warehouse-requisition__header"><div><h2>本仓领料出库</h2><p>查看当前仓库已完成的领料出库结果，按原领料单可见范围展示。</p></div><el-button :disabled="loading" plain @click="loadList">刷新</el-button></header>
    <el-form class="warehouse-requisition__filter" :inline="true" :model="query" @submit.prevent="handleQuery"><el-form-item label="原领料单号"><el-input v-model="query.requisitionNo" clearable placeholder="请输入原领料单号" @keyup.enter="handleQuery" /></el-form-item><el-form-item><el-button type="primary" :disabled="loading" @click="handleQuery">查询</el-button></el-form-item></el-form>
    <div v-if="error" class="warehouse-requisition__error" role="alert"><p>{{ error }}</p><el-button :disabled="loading" plain type="primary" @click="loadList">重新加载</el-button></div>
    <el-table v-else v-loading="loading" :data="rows" empty-text="本仓暂无可查看的领料出库记录">
      <el-table-column prop="requisitionNo" label="原领料单号" min-width="180" show-overflow-tooltip />
      <el-table-column label="成本归属" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ row.ownerType === 'COMPANY' ? '公司' : row.projectName || '项目名称未提供' }}</template></el-table-column>
      <el-table-column label="实际出库时间" min-width="175"><template #default="{ row }">{{ formatDisplayDateTime(row.summary.outboundTime, '未记录') }}</template></el-table-column>
      <el-table-column label="成本发生日期" min-width="125"><template #default="{ row }">{{ formatDisplayDate(row.summary.costDate, '未记录') }}</template></el-table-column>
      <el-table-column label="本仓原始金额" min-width="145" align="right"><template #default="{ row }"><span :title="row.warehouses[0].originalAmount">{{ formatBatchAmount(row.warehouses[0].originalAmount) }}</span></template></el-table-column>
      <el-table-column label="本仓有效金额" min-width="145" align="right"><template #default="{ row }"><span :title="row.warehouses[0].effectiveAmount">{{ formatBatchAmount(row.warehouses[0].effectiveAmount) }}</span></template></el-table-column>
      <el-table-column label="操作" width="90" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="openDetail(row)">查看结果</el-button></template></el-table-column>
    </el-table>
    <footer v-if="!error" class="warehouse-requisition__footer"><span>共 {{ total }} 条本仓结果</span><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="loadList" /></footer>
    <Dialog v-model="detailVisible" title="本仓领料出库结果" width="min(1080px, calc(100vw - 32px))" @close="closeDetail"><MaterialRequisitionOutboundResult v-if="selectedId" :requisition-id="selectedId" :warehouse-id="warehouseId" :active="detailVisible" /><template #footer><el-button @click="closeDetail">关闭</el-button></template></Dialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ProjectMaterialRequisitionApi, type ProjectMaterialRequisitionOutboundVO } from '@/api/project/materialRequisition'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBatchAmount } from './warehouseBatchDisplay'
import { formatRequisitionOutboundError } from '../materialRequisition/materialRequisitionRules.mjs'
import MaterialRequisitionOutboundResult from '../materialRequisition/MaterialRequisitionOutboundResult.vue'

const props = defineProps<{ warehouseId: string }>()
const query = reactive({ pageNo: 1, pageSize: 10, requisitionNo: '' })
const rows = ref<ProjectMaterialRequisitionOutboundVO[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const selectedId = ref<string>()
const detailVisible = ref(false)
let generation = 0
const closeDetail = () => { detailVisible.value = false; selectedId.value = undefined }
const openDetail = (row: ProjectMaterialRequisitionOutboundVO) => {
  if (row.warehouses.length !== 1 || row.warehouses[0].warehouseId !== props.warehouseId) { error.value = '领料出库查询失败：返回领料范围不一致'; return }
  selectedId.value = row.requisitionId
  detailVisible.value = true
}
const loadList = async () => {
  const token = ++generation, warehouseId = props.warehouseId
  rows.value = []; total.value = 0; error.value = ''; loading.value = false
  if (typeof warehouseId !== 'string' || !normalizeWarehouseId(warehouseId)) { error.value = '领料出库查询失败：查询参数无效'; return }
  loading.value = true
  try {
    const data = await ProjectMaterialRequisitionApi.getOutboundPage({ warehouseId, ...query, requisitionNo: query.requisitionNo.trim() || undefined })
    if (token !== generation) return
    rows.value = data.list
    total.value = data.total
  } catch (cause) {
    if (token === generation) error.value = formatRequisitionOutboundError(cause)
  } finally {
    if (token === generation) loading.value = false
  }
}
const handleQuery = () => { query.pageNo = 1; void loadList() }
watch(() => props.warehouseId, () => { closeDetail(); query.pageNo = 1; query.requisitionNo = ''; void loadList() }, { immediate: true, flush: 'sync' })
watch(detailVisible, value => { if (!value) selectedId.value = undefined }, { flush: 'sync' })
onBeforeUnmount(() => { generation++; closeDetail(); rows.value = [] })
</script>

<style scoped lang="scss">
.warehouse-requisition { overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.warehouse-requisition__header { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 20px 22px; border-bottom: 1px solid var(--ui-border); }.warehouse-requisition__header h2 { margin: 0; color: var(--ui-navy-900); font-size: 18px; }.warehouse-requisition__header p { margin: 8px 0 0; color: var(--ui-text-secondary); font-size: 13px; }
.warehouse-requisition__filter { padding: 18px 22px 0; }.warehouse-requisition__error { margin: 18px 22px; padding: 12px 16px; border-left: 3px solid var(--ui-danger); background: var(--ui-canvas); }
.warehouse-requisition__footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 22px; color: var(--ui-text-secondary); font-size: 13px; }.warehouse-requisition__footer :deep(.pagination-container) { margin: 0; }
.warehouse-requisition :deep(.el-table__row td) { height: 48px; font-variant-numeric: tabular-nums; }
@media (max-width: 768px) { .warehouse-requisition__footer { flex-direction: column; align-items: flex-start; overflow-x: auto; } }
</style>
