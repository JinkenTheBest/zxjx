<template>
  <Dialog v-model="visible" title="库存批次详情" width="min(1180px, calc(100vw - 32px))" @close="close">
    <div class="warehouse-batch" :aria-busy="loading">
      <header v-if="selectedStock" class="warehouse-batch__header">
        <div><h3>{{ selectedStock.materialName }}</h3><p>{{ selectedStock.warehouseName || '本仓' }} · {{ selectedStock.materialCode || '未记录编码' }} · {{ selectedStock.specModel || '未记录规格' }} / {{ selectedStock.unit || '未记录单位' }}</p></div>
        <div class="warehouse-batch__balance"><span>本仓当前库存 <strong>{{ detail ? formatBatchQuantity(detail.currentStock) : selectedStock.currentStock }}</strong></span><span>可用库存 <strong>{{ detail ? formatBatchQuantity(detail.availableStock) : selectedStock.availableStock }}</strong></span></div>
      </header>
      <div v-if="activeBatch" class="warehouse-batch__toolbar"><el-button plain @click="backToList">返回批次列表</el-button><span>查看来源、实际耗用与价格版本</span><el-button v-if="canCreateCost && detail?.sourceType === 'project_purchase_inbound'" type="primary" @click="openAdjustment(detail)">申请改价</el-button></div>
      <div v-if="error" class="warehouse-batch__error" role="alert"><p>{{ error }}</p><el-button v-if="canRead && selectedStock" :disabled="loading" type="primary" plain @click="retry">重新加载</el-button></div>
      <div v-else-if="loading" class="warehouse-batch__state" role="status">正在加载{{ activeBatch ? '批次详情' : '批次列表' }}…</div>
      <template v-else-if="detail">
        <el-descriptions :column="3" border class="warehouse-batch__facts">
          <el-descriptions-item label="批次来源">{{ detail.sourceTypeName }}</el-descriptions-item>
          <el-descriptions-item label="来源单号">
            <el-button
              v-if="purchaseSourceId"
              link
              type="primary"
              :loading="openingPurchaseSource"
              :aria-label="`打开采购申请单详情 ${detail.sourceDocumentNo}`"
              :title="detail.sourceDocumentNo || undefined"
              @click="openPurchaseSource"
            >
              <span class="warehouse-batch__document">{{ detail.sourceDocumentNo }}</span>
            </el-button>
            <span v-else class="warehouse-batch__document" :title="detail.sourceDocumentNo || undefined">{{ detail.sourceDocumentNo || '未记录' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="来源业务日期">{{ formatDisplayDate(detail.sourceBusinessDate, '未记录') }}</el-descriptions-item>
          <el-descriptions-item label="入库时间">{{ formatDisplayDateTime(detail.inboundTime, '未记录') }}</el-descriptions-item>
          <el-descriptions-item label="操作人">{{ detail.operatorName || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="操作时间">{{ formatDisplayDateTime(detail.operateTime, '未记录') }}</el-descriptions-item>
          <el-descriptions-item label="入库数量">{{ formatBatchQuantity(detail.inboundQty) }}</el-descriptions-item>
          <el-descriptions-item label="净耗用数量">{{ formatBatchQuantity(detail.consumedQty) }}</el-descriptions-item>
          <el-descriptions-item label="剩余数量">{{ formatBatchQuantity(detail.remainingQty) }}</el-descriptions-item>
          <el-descriptions-item label="初始含税单价">{{ formatTaxMoney(detail.originalUnitPrice) }}</el-descriptions-item>
          <el-descriptions-item label="初始税率">{{ detail.originalTaxRate == null ? '—' : `${formatTaxMoney(detail.originalTaxRate)}%` }}</el-descriptions-item>
          <el-descriptions-item label="初始去税单价">{{ formatTaxMoney(detail.originalNetUnitPrice) }}</el-descriptions-item>
          <el-descriptions-item label="当前含税单价">{{ formatTaxMoney(detail.effectiveGrossUnitPrice ?? (detail.effectiveNetUnitPrice == null ? detail.effectiveUnitPrice : null)) }}</el-descriptions-item>
          <el-descriptions-item label="当前税率">{{ detail.effectiveTaxRate == null ? '—' : `${formatTaxMoney(detail.effectiveTaxRate)}%` }}</el-descriptions-item>
          <el-descriptions-item label="当前去税单价">{{ formatTaxMoney(detail.effectiveNetUnitPrice) }}</el-descriptions-item>
          <el-descriptions-item label="有效单价">{{ formatBatchPrice(detail.effectiveUnitPrice) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.effectiveRemainingAmount != null" label="余库有效金额">{{ formatTaxMoney(detail.effectiveRemainingAmount) }}</el-descriptions-item>
          <el-descriptions-item label="当前价格版本">{{ detail.priceVersion }}</el-descriptions-item>
        </el-descriptions>
        <h4>耗用记录（含已冲销）</h4>
        <el-table :data="detail.consumptions" empty-text="暂无已记录的耗用">
          <el-table-column label="耗用状态" width="100"><template #default="{ row }">{{ row.reversal ? '已冲销' : '有效耗用' }}</template></el-table-column>
          <el-table-column prop="bizTypeName" label="业务类型" min-width="115" show-overflow-tooltip />
          <el-table-column label="业务单号" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ row.sourceDocumentNo || '未记录' }}</template></el-table-column>
          <el-table-column label="出库业务日期" min-width="130"><template #default="{ row }">{{ formatDisplayDate(row.outboundDate, '未记录') }}</template></el-table-column>
          <el-table-column label="实际出库时间" min-width="170"><template #default="{ row }">{{ formatDisplayDateTime(row.outboundTime, '未记录') }}</template></el-table-column>
          <el-table-column label="数量" min-width="110" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.qty) }}</template></el-table-column>
          <el-table-column label="耗用单价（元）" min-width="180" align="right">
            <template #default="{ row }"><TaxDetailAmounts :gross="row.unitPrice" :net="row.netUnitPrice" :tax-rate="row.taxRate" show-tax-rate /></template>
          </el-table-column>
          <el-table-column label="耗用金额（元）" min-width="180" align="right">
            <template #default="{ row }"><TaxDetailAmounts :gross="row.amount" :net="row.netAmount" /></template>
          </el-table-column>
          <el-table-column prop="priceVersion" label="价格版本" width="90" />
          <el-table-column label="操作人" min-width="100"><template #default="{ row }">{{ row.operatorName || '未记录' }}</template></el-table-column>
          <el-table-column label="操作时间" min-width="170"><template #default="{ row }">{{ formatDisplayDateTime(row.operateTime, '未记录') }}</template></el-table-column>
          <el-table-column label="冲销操作人" min-width="110"><template #default="{ row }">{{ row.reversal ? row.reversal.operatorName || '未记录' : '—' }}</template></el-table-column>
          <el-table-column label="冲销操作时间" min-width="170"><template #default="{ row }">{{ row.reversal ? formatDisplayDateTime(row.reversal.operateTime, '未记录') : '—' }}</template></el-table-column>
          <el-table-column label="冲销金额（元）" min-width="180" align="right">
            <template #default="{ row }">
              <TaxDetailAmounts v-if="row.reversal" :gross="row.reversal.amount" :net="row.reversal.netAmount" />
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>
        <h4>已生效改价流水</h4>
        <p>以下为本批次已入账的价格变动；申请及审批状态可在仓库“改价记录”查看。</p>
        <el-table :data="detail.priceRevisions" empty-text="本批次暂无已生效的改价">
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column label="调整前单价（元）" min-width="190" align="right">
            <template #default="{ row }">
              <TaxDetailAmounts :gross="row.beforeGrossUnitPrice ?? (row.beforeNetUnitPrice == null ? row.beforeUnitPrice : null)" :net="row.beforeNetUnitPrice" :tax-rate="row.beforeTaxRate" show-tax-rate />
              <span class="price-before">有效 {{ formatBatchPrice(row.beforeUnitPrice) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="调整后单价（元）" min-width="190" align="right">
            <template #default="{ row }">
              <TaxDetailAmounts :gross="row.afterGrossUnitPrice ?? (row.afterNetUnitPrice == null ? row.afterUnitPrice : null)" :net="row.afterNetUnitPrice" :tax-rate="row.afterTaxRate" show-tax-rate />
              <span class="price-after">有效 {{ formatBatchPrice(row.afterUnitPrice) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="原因" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ row.reason || '未记录' }}</template></el-table-column>
          <el-table-column label="操作人" min-width="100"><template #default="{ row }">{{ row.operatorName || '未记录' }}</template></el-table-column>
          <el-table-column label="操作时间" min-width="170"><template #default="{ row }">{{ formatDisplayDateTime(row.operateTime, '未记录') }}</template></el-table-column>
          <el-table-column v-if="canViewCost" label="审批追溯" width="110" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="emit('viewCost', row.costAdjustmentId)">查看审批</el-button></template></el-table-column>
        </el-table>
      </template>
      <template v-else-if="selectedStock && !activeBatch">
        <el-alert v-if="total === 0" title="暂无已建立的批次记录" description="当前仓库余额保留；未记录的历史批次、价格和耗用不作推算。" type="info" :closable="false" show-icon />
        <el-table v-else :data="rows" empty-text="本页暂无批次记录">
          <el-table-column type="index" label="序号" width="60" />
          <el-table-column label="入库业务日期 / 时间" min-width="170"><template #default="{ row }">{{ row.sourceBusinessDate ? formatDisplayDate(row.sourceBusinessDate, '未记录') : formatDisplayDateTime(row.inboundTime, '未记录') }}</template></el-table-column>
          <el-table-column prop="warehouseName" label="仓库" min-width="100" show-overflow-tooltip />
          <el-table-column prop="sourceTypeName" label="来源" min-width="140" show-overflow-tooltip />
          <el-table-column label="来源单号" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ row.sourceDocumentNo || '未记录' }}</template></el-table-column>
          <el-table-column label="入库数量" min-width="110" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.inboundQty) }}</template></el-table-column>
          <el-table-column label="净耗用" min-width="110" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.consumedQty) }}</template></el-table-column>
          <el-table-column label="剩余" min-width="110" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.remainingQty) }}</template></el-table-column>
          <el-table-column label="原单价" min-width="190" align="right"><template #default="{ row }">{{ formatBatchPrice(row.originalUnitPrice) }}</template></el-table-column>
          <el-table-column label="有效单价" min-width="170" align="right"><template #default="{ row }">{{ formatBatchPrice(row.effectiveUnitPrice) }}</template></el-table-column>
          <el-table-column label="操作" :width="canCreateCost ? 165 : 80" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="openDetail(row)">详情</el-button><el-button v-if="canCreateCost && row.sourceType === 'project_purchase_inbound'" link type="primary" @click="openAdjustment(row)">申请改价</el-button></template></el-table-column>
        </el-table>
        <div v-if="total > 0" class="warehouse-batch__pagination"><span>共 {{ total }} 个批次</span><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="loadList" /></div>
      </template>
    </div>
    <StockCostAdjustmentForm v-if="visible && canCreateCost" ref="costFormRef" :warehouse-id="warehouseId" :batch-id="adjustmentBatchId" />
    <PlanApprovalDetailDialog v-if="visible && purchaseSourceId" ref="purchaseDetailRef" purchase-drawer />
    <template #footer><el-button @click="close">关闭</el-button></template>
  </Dialog>
</template>

<script setup lang="ts">
import { ProjectWarehouseBatchApi, WAREHOUSE_STOCK_PERMISSIONS, type WarehouseBatchRow, type WarehouseBatchDetail } from '@/api/project/warehouse/batch'
import type { ProjectWarehouseStockVO } from '@/api/project/warehouse/stock'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBatchQuantity, formatBatchPrice, batchError } from './warehouseBatchDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import TaxDetailAmounts from '@/views/project/shared/TaxDetailAmounts.vue'
import StockCostAdjustmentForm from '@/views/project/stockCostAdjustment/StockCostAdjustmentForm.vue'
import PlanApprovalDetailDialog from '@/views/project/planApproval/PlanApprovalDetailDialog.vue'
import { PurchaseInboundApi } from '@/api/project/purchaseInbound'
import { warehouseError } from './warehouseError'

const props = defineProps<{ warehouseId: string }>()
const emit = defineEmits<{ viewCost: [id: string] }>()
const message = useMessage()
const costFormRef = ref<InstanceType<typeof StockCostAdjustmentForm>>()
const purchaseDetailRef = ref<InstanceType<typeof PlanApprovalDetailDialog>>()
const openingPurchaseSource = ref(false)
const adjustmentBatchId = ref<string>()
const canCreateCost = computed(() => checkPermi(['project:stock-cost-adjustment:create']))
const canViewCost = computed(() => checkPermi(['project:stock-cost-adjustment:query']))
const visible = ref(false)
const loading = ref(false)
const error = ref('')
const selectedStock = ref<ProjectWarehouseStockVO>()
const rows = ref<WarehouseBatchRow[]>([])
const total = ref(0)
const detail = ref<WarehouseBatchDetail>()
const activeBatch = ref<WarehouseBatchRow>()
const query = reactive({ pageNo: 1, pageSize: 10 })
const canRead = computed(() => checkPermi(WAREHOUSE_STOCK_PERMISSIONS))
const purchaseSourceId = computed(() => {
  const batch = detail.value
  if (batch?.sourceType !== 'project_purchase_inbound' || !batch.sourceDocumentNo
    || !checkPermi(['project:product-inbound:query']) || !checkPermi(['project:plan-approval:query'])) return
  return normalizeWarehouseId(batch.sourceDocumentId)
})
let generation = 0
const clearContent = () => {
  generation++
  loading.value = false
  openingPurchaseSource.value = false
  selectedStock.value = undefined
  rows.value = []
  total.value = 0
  detail.value = undefined
  activeBatch.value = undefined
  error.value = ''
}
const close = () => { clearContent(); visible.value = false }
const currentRequest = (token: number, warehouseId: string, materialId: string) => token === generation && visible.value && canRead.value && props.warehouseId === warehouseId && selectedStock.value?.materialId === materialId
const loadList = async () => {
  if (loading.value || !visible.value || !selectedStock.value) return
  if (!canRead.value) { error.value = '批次列表加载失败：没有库存查看权限'; return }
  const { warehouseId, materialId } = selectedStock.value
  const token = ++generation
  loading.value = true
  error.value = ''
  rows.value = []
  total.value = 0
  detail.value = undefined
  activeBatch.value = undefined
  try {
    const result = await ProjectWarehouseBatchApi.getBatchPage({ warehouseId, materialId, ...query })
    if (!currentRequest(token, warehouseId, materialId)) return
    rows.value = result.list
    total.value = result.total
  } catch (cause) {
    if (currentRequest(token, warehouseId, materialId)) error.value = batchError('批次列表加载失败', cause)
  } finally {
    if (token === generation) loading.value = false
  }
}
const open = async (stock: ProjectWarehouseStockVO) => {
  clearContent()
  visible.value = true
  query.pageNo = 1
  query.pageSize = 10
  if (!canRead.value) { error.value = '批次列表加载失败：没有库存查看权限'; return }
  if (stock.warehouseId !== props.warehouseId || typeof stock.materialId !== 'string' || !normalizeWarehouseId(stock.materialId) || !normalizeWarehouseId(props.warehouseId)) {
    error.value = '批次列表加载失败：仓库或物料参数范围无效，请刷新库存列表'
    return
  }
  selectedStock.value = { ...stock }
  await loadList()
}
const openDetail = async (batch: WarehouseBatchRow) => {
  if (loading.value || !visible.value || !selectedStock.value) return
  if (!canRead.value) { error.value = '批次详情加载失败：没有库存查看权限'; return }
  const { warehouseId, materialId } = selectedStock.value
  if (batch.warehouseId !== warehouseId || batch.materialId !== materialId) { error.value = '批次详情加载失败：批次不属于当前仓库物料'; return }
  const token = ++generation
  activeBatch.value = batch
  detail.value = undefined
  error.value = ''
  loading.value = true
  try {
    const result = await ProjectWarehouseBatchApi.getBatchDetail({ warehouseId, batchId: batch.batchId })
    if (!currentRequest(token, warehouseId, materialId)) return
    if (result.materialId !== materialId) throw new Error('批次详情响应物料范围不一致')
    detail.value = result
  } catch (cause) {
    if (currentRequest(token, warehouseId, materialId)) error.value = batchError('批次详情加载失败', cause)
  } finally {
    if (token === generation) loading.value = false
  }
}
const backToList = () => { generation++; loading.value = false; openingPurchaseSource.value = false; activeBatch.value = undefined; detail.value = undefined; error.value = '' }
const openPurchaseSource = async () => {
  const batch = detail.value
  const sourceId = purchaseSourceId.value
  if (!batch || !sourceId || !visible.value || !canRead.value || openingPurchaseSource.value) return
  const token = generation
  const isCurrent = () => currentRequest(token, batch.warehouseId, batch.materialId) && purchaseSourceId.value === sourceId
  const node = '采购申请单详情打开失败'
  openingPurchaseSource.value = true
  try {
    const inbound = await PurchaseInboundApi.get(sourceId, true)
    if (!isCurrent()) return
    const matchesBatch = inbound.items.some((item) =>
      item.id === batch.sourceId && item.batchId === batch.batchId
      && item.warehouseId === batch.warehouseId && item.materialId === batch.materialId
      && item.planItemId === batch.purchasePlanItemId
    )
    if (inbound.id !== sourceId || inbound.purchaseSourceVerified !== true || !matchesBatch) {
      const reason = `${node}：采购来源缺失或与当前批次不一致`
      console.error(reason)
      message.error(reason)
      return
    }
    await purchaseDetailRef.value?.open(inbound.planApprovalId)
  } catch (cause) {
    if (isCurrent()) message.error(warehouseError(node, cause))
  } finally {
    if (token === generation) openingPurchaseSource.value = false
  }
}
const openAdjustment = async (batch: WarehouseBatchRow) => {
  if (!visible.value || !canRead.value || !canCreateCost.value || loading.value) return
  if (batch.sourceType !== 'project_purchase_inbound' || batch.warehouseId !== props.warehouseId || batch.materialId !== selectedStock.value?.materialId) {
    error.value = '批次改价打开失败：请选择本仓物料的采购入库批次'; return
  }
  const token = generation
  adjustmentBatchId.value = batch.batchId
  await nextTick()
  if (token === generation && visible.value && canCreateCost.value) void costFormRef.value?.open()
}
const retry = () => activeBatch.value ? openDetail(activeBatch.value) : loadList()
watch(() => props.warehouseId, close, { flush: 'sync' })
watch(visible, value => { if (!value) clearContent() }, { flush: 'sync' })
watch(canRead, allowed => {
  if (!allowed && visible.value) { clearContent(); error.value = '批次详情加载失败：库存查看权限已失效，请联系管理员' }
}, { flush: 'sync' })
onBeforeUnmount(close)
defineExpose({ open })
</script>

<style scoped lang="scss">
.warehouse-batch { color: var(--ui-text); font-size: 13px; }
.warehouse-batch__header { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 12px; margin-bottom: 16px; padding: 14px 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.warehouse-batch h3 { margin: 0; color: var(--ui-navy-900); font-size: 17px; }
.warehouse-batch h4 { margin: 20px 0 10px; color: var(--ui-navy-900); font-size: 14px; }
.warehouse-batch__header p { margin: 6px 0 0; color: var(--ui-text-secondary); }
.warehouse-batch__balance { display: flex; flex-wrap: wrap; align-items: center; gap: 16px; color: var(--ui-text-secondary); }
.warehouse-batch__balance strong { margin-left: 6px; color: var(--ui-navy-900); font-variant-numeric: tabular-nums; }
.warehouse-batch__toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; color: var(--ui-text-secondary); }
.price-before { color: var(--ui-blue-600); font-weight: 600; }
.price-after { color: var(--ui-danger); font-weight: 600; }
.warehouse-batch__error { padding: 12px 16px; border-left: 3px solid var(--ui-danger); background: var(--ui-canvas); }
.warehouse-batch__state { padding: 24px; color: var(--ui-text-secondary); }
.warehouse-batch__document { display: inline-block; max-width: 220px; overflow: hidden; vertical-align: middle; text-overflow: ellipsis; white-space: nowrap; }
.warehouse-batch__pagination { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-top: 14px; color: var(--ui-text-secondary); }
.warehouse-batch__pagination :deep(.pagination-container) { margin: 0; }
.warehouse-batch :deep(.el-table__header th) { height: 40px; color: var(--ui-navy-800); }
.warehouse-batch :deep(.el-table__row td) { height: 42px; font-variant-numeric: tabular-nums; }
.warehouse-batch :deep(.el-descriptions__content) { font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
@media (max-width: 768px) { .warehouse-batch__pagination { flex-direction: column; align-items: flex-start; overflow-x: auto; } }
</style>
