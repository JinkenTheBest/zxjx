<template>
  <section class="requisition-result" :aria-busy="loading">
    <header class="requisition-result__heading"><div><span>OUTBOUND RESULT</span><h3>领料出库结果</h3></div><el-button :disabled="loading" plain @click="reload">刷新结果</el-button></header>
    <div v-if="error" class="requisition-result__error" role="alert"><p>{{ error }}</p><el-button :disabled="loading" plain type="primary" @click="reload">重新加载</el-button></div>
    <p v-else-if="loading" class="requisition-result__state" role="status">正在查询领料出库结果…</p>
    <template v-else-if="result">
      <div class="requisition-result__identity"><strong :title="result.requisitionNo">{{ result.requisitionNo }}</strong><span>成本归属：{{ result.ownerType === 'COMPANY' ? '公司' : result.projectName || '项目名称未提供' }}</span></div>
      <el-alert v-if="result.summary.resultStatus === 'NOT_POSTED'" title="尚未出库" description="审批通过并完成实际出库后显示批次和成本结果。" type="info" :closable="false" show-icon />
      <el-alert v-else-if="result.summary.resultStatus === 'LEGACY_NO_FIFO'" title="历史领料记录未建立 FIFO 批次事实" description="保留原单记录，不推算历史批次、单价、成本或出库日期。" type="info" :closable="false" show-icon />
      <template v-else>
        <div class="requisition-result__summary">
          <article><span>整单原入账金额</span><strong>{{ formatBatchAmount(result.summary.originalBookingAmount!) }}</strong></article>
          <article><span>整单当前有效金额</span><strong>{{ formatBatchAmount(result.summary.effectiveAmount!) }}</strong></article>
          <article><span>实际出库时间</span><strong>{{ formatDisplayDateTime(result.summary.outboundTime, '未记录') }}</strong></article>
          <article><span>成本发生日期</span><strong>{{ formatDisplayDate(result.summary.costDate, '未记录') }}</strong></article>
        </div>
        <p class="requisition-result__hint">整单金额来自已记录成本；下方按仓展示，批次原始耗用价与当前有效价分别保留。领用批次数表示本行领料实际扣减的入库批次数，调价记录另列。</p>
        <section v-for="warehouse in result.warehouses" :key="warehouse.warehouseId" class="requisition-result__warehouse">
          <header>
            <h4>{{ warehouse.warehouseName }}</h4>
            <div class="requisition-result__warehouse-actions">
              <div class="requisition-result__warehouse-amounts"><span :title="`原始计算金额：${warehouse.originalAmount}`">本仓原始金额 {{ formatBatchAmount(warehouse.originalAmount) }}</span><span :title="`原始计算金额：${warehouse.effectiveAmount}`">本仓有效金额 {{ formatBatchAmount(warehouse.effectiveAmount) }}</span></div>
              <StockDocumentPrintButton title="领料出库单" :document-no="result.requisitionNo" status="已出库" :items="buildWarehousePrintItems(warehouse)" price-label="当前有效单价（元）" amount-label="当前有效金额（元）" :fields="[{ label: '成本归属', value: result.ownerType === 'COMPANY' ? '公司' : result.projectName }, { label: '仓库', value: warehouse.warehouseName }, { label: '实际出库时间', value: formatDisplayDateTime(result.summary.outboundTime) }, { label: '成本发生日期', value: formatDisplayDate(result.summary.costDate) }, { label: '本仓原始金额', value: formatBatchAmount(warehouse.originalAmount) }, { label: '本仓有效金额', value: formatBatchAmount(warehouse.effectiveAmount) }]" />
            </div>
          </header>
          <el-table :data="warehouse.items" empty-text="暂无领料明细" size="small">
            <el-table-column type="expand" width="44"><template #default="{ row: item }">
              <div class="requisition-result__allocations"><h5>批次分摊明细</h5><el-table :data="item.allocations" size="small">
                <el-table-column type="expand" width="44"><template #default="{ row: allocation }">
                  <div class="requisition-result__allocations"><h5>价格修订记录</h5>
                    <p class="requisition-result__hint">以下保留已记录的单价版本；未提供逐次历史金额，原始与当前金额见批次分摊明细。</p>
                    <el-table :data="allocation.priceRevisions" empty-text="暂无已记录的价格修订" size="small">
                      <el-table-column label="价格版本" prop="version" width="100" />
                      <el-table-column label="修订前有效单价" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }"><span :title="priceTrace(row.beforeGrossUnitPrice, row.beforeTaxRate)">{{ formatBatchPrice(row.beforeUnitPrice) }}</span></template></el-table-column>
                      <el-table-column label="修订后有效单价" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }"><span :title="priceTrace(row.afterGrossUnitPrice, row.afterTaxRate)">{{ formatBatchPrice(row.afterUnitPrice) }}</span></template></el-table-column>
                      <el-table-column label="调价原因" min-width="170" show-overflow-tooltip><template #default="{ row }">{{ row.reason || '未记录' }}</template></el-table-column>
                      <el-table-column label="操作人" min-width="120" show-overflow-tooltip><template #default="{ row }">{{ row.operatorName || '未记录' }}</template></el-table-column>
                      <el-table-column label="操作时间" min-width="175"><template #default="{ row }">{{ formatDisplayDateTime(row.operateTime, '未记录') }}</template></el-table-column>
                    </el-table>
                  </div>
                </template></el-table-column>
                <el-table-column label="来源入库单号" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ row.sourceDocumentNo || '无来源入库单号' }}</template></el-table-column>
                <el-table-column label="入库来源" min-width="135"><template #default="{ row }">{{ sourceLabel(row.sourceType) }}</template></el-table-column>
                <el-table-column label="入库日期" min-width="120"><template #default="{ row }">{{ formatDisplayDate(row.inboundTime, '未记录') }}</template></el-table-column>
                <el-table-column label="领用数量" min-width="115" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.qty) }}</template></el-table-column>
                <el-table-column label="耗用时有效单价" min-width="180" align="right" show-overflow-tooltip><template #default="{ row }"><span :title="priceTrace(row.consumedUnitPrice, row.taxRate)">{{ formatBatchPrice(row.netUnitPrice ?? row.consumedUnitPrice) }}</span></template></el-table-column>
                <el-table-column label="耗用时有效金额" min-width="145" align="right" show-overflow-tooltip><template #default="{ row }"><span :title="`原始计算金额：${row.consumedAmount}`">{{ formatTaxMoney(row.netAmount ?? row.consumedAmount) }}</span></template></el-table-column>
                <el-table-column label="原价格版本" prop="consumedPriceVersion" width="100" />
                <el-table-column label="当前有效单价" min-width="180" align="right"><template #default="{ row }">{{ formatBatchPrice(row.effectiveUnitPrice) }}</template></el-table-column>
                <el-table-column label="当前有效金额" min-width="145" align="right" show-overflow-tooltip><template #default="{ row }"><span :title="`有效计算金额：${row.effectiveAmount}`">{{ formatTaxMoney(row.effectiveAmount) }}</span></template></el-table-column>
                <el-table-column label="有效价格版本" prop="effectivePriceVersion" width="110" />
              </el-table></div>
            </template></el-table-column>
            <el-table-column prop="materialCode" label="物料编码" min-width="125" show-overflow-tooltip />
            <el-table-column prop="materialName" label="物料名称" min-width="170" show-overflow-tooltip />
            <el-table-column label="规格型号" min-width="135" show-overflow-tooltip><template #default="{ row }">{{ row.specModel || '未记录' }}</template></el-table-column>
            <el-table-column prop="unit" label="单位" width="75" />
            <el-table-column label="领用数量" min-width="130" align="right"><template #default="{ row }">{{ formatBatchQuantity(row.qty) }}</template></el-table-column>
            <el-table-column label="领用批次数" width="150" align="right">
              <template #header>
                领用批次数
                <el-popover placement="top" :width="320" trigger="click" title="什么是领用批次？">
                  <p>入库批次就是一批入库的物料。领用批次数表示这行领料用了几批库存，不是领了几次，也不是价格修改次数。</p>
                  <p>例如：领 5 个，从第一批扣 3 个、第二批扣 2 个，领用批次数就是 2；如果 5 个都从同一批扣，批次数就是 1。</p>
                  <p>展开本行，可查看各批次的来源入库单和领用数量。</p>
                  <template #reference><el-button link type="primary" aria-label="查看领用批次说明">说明</el-button></template>
                </el-popover>
              </template>
              <template #default="{ row }">{{ row.allocations.length }}</template>
            </el-table-column>
          </el-table>
        </section>
      </template>
    </template>
  </section>
</template>

<script setup lang="ts">
import StockDocumentPrintButton from '@/views/project/shared/StockDocumentPrintButton.vue'
import { ProjectMaterialRequisitionApi, type ProjectMaterialRequisitionOutboundVO, type ProjectMaterialRequisitionOutboundWarehouse } from '@/api/project/materialRequisition'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBatchQuantity, formatBatchPrice, formatBatchAmount } from '../warehouse/warehouseBatchDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import { formatRequisitionOutboundError } from './materialRequisitionRules.mjs'

const props = defineProps<{ requisitionId: string; warehouseId?: string; active?: boolean }>()
const result = ref<ProjectMaterialRequisitionOutboundVO>()
const loading = ref(false)
const error = ref('')
let generation = 0
const clear = () => { generation++; result.value = undefined; loading.value = false; error.value = '' }
const isCurrentRequest = (token: number) => token === generation && props.active !== false
const sourceNames: Record<string, string> = { project_purchase_inbound: '采购入库', product_inbound: '验收入库', stock_initialization: '首次库存初始化' }
const sourceLabel = (sourceType: string) => sourceNames[sourceType] || '其他入库来源'
const priceTrace = (gross?: string | null, rate?: string | null) =>
  gross != null && rate != null ? `含税单价：${gross}，税率：${formatTaxMoney(rate)}%` : undefined
const buildWarehousePrintItems = (warehouse: ProjectMaterialRequisitionOutboundWarehouse) =>
  warehouse.items.flatMap(item => item.allocations.map(allocation => ({
    materialName: item.materialName,
    specModel: item.specModel,
    unit: item.unit,
    qty: allocation.qty,
    unitPrice: allocation.effectiveUnitPrice,
    amount: allocation.effectiveAmount,
    warehouseName: warehouse.warehouseName,
    remark: [
      allocation.sourceDocumentNo ? `来源入库单：${allocation.sourceDocumentNo}` : '',
      `原始耗用单价：${allocation.consumedUnitPrice}，原始耗用金额：${allocation.consumedAmount}`,
      allocation.taxRate != null ? `耗用时税率：${formatTaxMoney(allocation.taxRate)}%` : ''
    ].filter(Boolean).join('；')
  })))
const reload = async () => {
  clear()
  if (props.active === false) return
  const id = props.requisitionId, warehouseId = props.warehouseId
  if (typeof id !== 'string' || !normalizeWarehouseId(id) || (warehouseId !== undefined && (typeof warehouseId !== 'string' || !normalizeWarehouseId(warehouseId)))) {
    error.value = '领料出库查询失败：查询参数无效'
    return
  }
  const token = generation
  loading.value = true
  try {
    const data = await ProjectMaterialRequisitionApi.getOutbound(id, warehouseId)
    if (!isCurrentRequest(token)) return
    result.value = data
  } catch (cause) {
    if (isCurrentRequest(token)) error.value = formatRequisitionOutboundError(cause)
  } finally {
    if (token === generation) loading.value = false
  }
}
watch(() => [props.requisitionId, props.warehouseId, props.active], reload, { immediate: true, flush: 'sync' })
onBeforeUnmount(clear)
</script>

<style scoped lang="scss">
.requisition-result { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); color: var(--ui-text); }
.requisition-result__heading, .requisition-result__warehouse > header { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 16px; }
.requisition-result__heading span { color: var(--ui-gold-700); font-size: 10px; font-weight: 700; letter-spacing: .12em; }
.requisition-result h3, .requisition-result h4, .requisition-result h5 { margin: 4px 0 0; color: var(--ui-navy-900); }
.requisition-result h3 { font-size: 16px; }.requisition-result h4 { font-size: 15px; }.requisition-result h5 { margin-bottom: 12px; font-size: 13px; }
.requisition-result__identity { display: flex; flex-wrap: wrap; gap: 12px 20px; margin-bottom: 16px; font-size: 13px; }
.requisition-result__identity strong { max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.requisition-result__summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.requisition-result__summary article { padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.requisition-result__summary span { display: block; margin-bottom: 8px; color: var(--ui-text-secondary); font-size: 12px; }
.requisition-result__summary strong { color: var(--ui-navy-900); font-size: 16px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.requisition-result__hint, .requisition-result__state { color: var(--ui-text-secondary); font-size: 12px; line-height: 1.8; }
.requisition-result__warehouse { margin-top: 22px; }
.requisition-result__warehouse-actions { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 12px 20px; margin-left: auto; min-width: 0; }
.requisition-result__warehouse-amounts { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px 16px; color: var(--ui-text-secondary); font-size: 12px; }
.requisition-result__allocations { padding: 14px 18px 18px; background: var(--ui-canvas); }
.requisition-result__error { padding: 12px 16px; border-left: 3px solid var(--ui-danger); background: var(--ui-canvas); font-size: 13px; }
.requisition-result :deep(.el-table__row td) { height: 44px; font-variant-numeric: tabular-nums; }
@media (max-width: 640px) { .requisition-result { padding: 14px; }.requisition-result__summary { grid-template-columns: 1fr; } }
</style>
