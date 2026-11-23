<template>
  <div class="stock-cost-detail">
    <header class="stock-cost-detail__heading"><div><h3>{{ detail.sourceDocumentNo }} · 单价调整审批</h3><p>整批调价 · 原入库及领用数量保留</p></div><el-tag :type="detail.status === 'posted' ? 'success' : detail.status === 'rejected' ? 'danger' : 'warning'" effect="light" size="large">{{ detail.statusName }}</el-tag></header>
    <el-alert v-if="detail.decisionReason" :title="detail.decisionReason" :closable="false" type="info" />
    <section class="stock-cost-detail__overview" aria-label="本次单价调整">
      <div class="stock-cost-detail__material"><strong>{{ detail.materialName }}</strong><span>{{ detail.warehouseName }} · 调整 {{ formatCostQuantity(detail.inboundQty) }} {{ detail.unit }}</span></div>
      <div class="stock-cost-detail__prices">
        <div>
          <span>{{ detail.status === 'posted' ? '本次调整前有效单价 / 元' : '当前有效单价 / 元' }}</span>
          <strong class="price-before">{{ formatCostPrice(detail.status === 'posted' ? detail.beforeUnitPrice : detail.currentUnitPrice) }}</strong>
          <TaxDetailAmounts v-if="detail.status === 'posted'" :gross="detail.beforeGrossUnitPrice ?? (detail.beforeNetUnitPrice == null ? detail.beforeUnitPrice : null)" :net="detail.beforeNetUnitPrice" :tax-rate="detail.beforeTaxRate" show-tax-rate />
          <TaxDetailAmounts v-else :gross="detail.currentGrossUnitPrice ?? (detail.currentNetUnitPrice == null ? detail.currentUnitPrice : null)" :net="detail.currentNetUnitPrice" :tax-rate="detail.currentTaxRate" show-tax-rate />
        </div>
        <span class="stock-cost-detail__arrow">→</span>
        <div>
          <span>{{ detail.status === 'posted' ? '本次入账有效单价 / 元' : '申请有效单价 / 元' }}</span>
          <strong class="price-after">{{ formatTargetUnitPrice(detail) }}</strong>
          <TaxDetailAmounts :gross="detail.targetUnitPrice" :net="detail.netTargetUnitPrice" :tax-rate="detail.taxRate" show-tax-rate />
        </div>
      </div>
      <div v-if="detail.status === 'posted'" class="stock-cost-detail__booked"><span>本批调整前金额 <strong>{{ formatCostAmount(detail.beforeAmount) }}</strong> 元</span><span>本批调整后金额 <strong>{{ formatCostAmount(detail.afterAmount) }}</strong> 元</span><span>入账差额 <strong>{{ formatCostAmount(detail.differenceAmount) }}</strong> 元</span></div>
      <p class="stock-cost-detail__reason"><strong>调整原因：</strong>{{ detail.reason }}</p>
    </section>

    <el-tabs v-model="detailTab" class="stock-cost-detail__tabs">
      <el-tab-pane name="impact" :label="'成本影响（' + (detail.impactPreview?.impacts ?? detail.impacts).length + '）'">
    <section class="stock-cost-detail__impact">
      <header class="stock-cost-detail__section-heading"><div><h4>关联领料</h4><span>{{ detail.impactPreview ? '预计成本影响，尚未生效' : detail.status === 'rejected' ? '申请已拒绝' : '本次入账成本影响' }}</span></div><strong>{{ (detail.impactPreview?.impacts ?? detail.impacts).length }} 张领料单</strong></header>
      <template v-if="detail.impactPreview">
        <div class="stock-cost-detail__inventory"><div><span>剩余库存原金额 / 元</span><strong class="price-before">{{ formatCostAmount(detail.impactPreview.beforeInventoryAmount) }}</strong></div><div><span>预计库存金额 / 元</span><strong class="price-after">{{ formatCostAmount(detail.impactPreview.afterInventoryAmount) }}</strong></div><div><span>预计库存差额 / 元</span><strong>{{ formatCostAmount(detail.impactPreview.inventoryDifferenceAmount) }}</strong></div></div>
        <p class="stock-cost-detail__hint">展开每张领料单的全部批次：本次调价批次高亮、原价蓝色、新价红色；灰色批次未调整。</p>
      </template>
      <StockCostImpactRequisition v-for="impact in detail.impactPreview?.impacts ?? detail.impacts" :key="impact.requisitionId" :impact="impact" :estimated="!!detail.impactPreview" />
      <p v-if="!(detail.impactPreview?.impacts ?? detail.impacts).length" class="stock-cost-detail__empty">{{ detail.impactPreview ? '本批次暂无关联的已出库领料；剩余库存金额影响见上方' : detail.status === 'rejected' ? '申请已拒绝，未产生调价成本影响' : '本次入账没有关联的领料成本影响' }}</p>
      <p v-if="detail.impactPreview" class="stock-cost-detail__notice">预计结果尚未生效，财务审核入账时重新校验。</p>
    </section>

      </el-tab-pane>
      <el-tab-pane name="facts" label="单据资料">
        <section class="stock-cost-detail__panel"><h4>单据资料与核对信息</h4>
    <dl class="stock-cost-detail__facts">
      <div><dt>原入库单号</dt><dd :title="detail.sourceDocumentNo">{{ detail.sourceDocumentNo }}</dd></div>
      <div><dt>仓库</dt><dd>{{ detail.warehouseName }}</dd></div>
      <div><dt>存货编码</dt><dd>{{ detail.materialCode }}</dd></div>
      <div><dt>存货名称</dt><dd :title="detail.materialName">{{ detail.materialName }}</dd></div>
      <div><dt>规格型号</dt><dd>{{ detail.specModel || '未记录' }}</dd></div>
      <div><dt>单位</dt><dd>{{ detail.unit }}</dd></div>
      <div><dt>原入库数量</dt><dd>{{ formatCostQuantity(detail.inboundQty) }}</dd></div>
      <div><dt>调整数量</dt><dd>{{ formatCostQuantity(detail.inboundQty) }}</dd></div>
      <div><dt>原入库含税单价</dt><dd class="price-before">{{ formatCostPrice(detail.originalUnitPrice) }}</dd></div>
      <div><dt>正式含税单价</dt><dd :title="formatCostPrice(detail.targetUnitPrice)">{{ formatCostPrice(detail.targetUnitPrice) }}</dd></div>
      <div><dt>本单税率</dt><dd>{{ formatCostTaxRate(detail.taxRate) }}</dd></div>
      <div><dt>正式去税单价</dt><dd>{{ formatTaxMoney(detail.netTargetUnitPrice) }}</dd></div>
      <div><dt>当前有效单价</dt><dd :class="detail.currentPriceVersion > 0 ? 'price-after' : 'price-before'">{{ formatCostPrice(detail.currentUnitPrice) }}</dd></div>
      <div><dt>当前价格版本</dt><dd>{{ detail.currentPriceVersion }}</dd></div>
      <div><dt>核对轮次</dt><dd>{{ detail.checkRound }}</dd></div>
      <div><dt>核对单价 / 版本</dt><dd>{{ formatCostPrice(detail.checkedUnitPrice) }} / {{ detail.checkedPriceVersion ?? '—' }}</dd></div>
      <div><dt>核对时含税单价</dt><dd>{{ formatTaxMoney(detail.checkedGrossUnitPrice ?? (detail.checkedNetUnitPrice == null ? detail.checkedUnitPrice : null)) }}</dd></div>
      <div><dt>核对时税率</dt><dd>{{ formatCostTaxRate(detail.checkedTaxRate) }}</dd></div>
      <div><dt>核对时去税单价</dt><dd>{{ formatTaxMoney(detail.checkedNetUnitPrice) }}</dd></div>
      <div><dt>调整前有效单价</dt><dd :class="{ 'price-before': detail.beforeUnitPrice !== null }">{{ formatCostPrice(detail.beforeUnitPrice) }}</dd></div>
      <div><dt>调整前含税单价</dt><dd>{{ formatTaxMoney(detail.beforeGrossUnitPrice ?? (detail.beforeNetUnitPrice == null ? detail.beforeUnitPrice : null)) }}</dd></div>
      <div><dt>调整前税率</dt><dd>{{ formatCostTaxRate(detail.beforeTaxRate) }}</dd></div>
      <div><dt>调整前去税单价</dt><dd>{{ formatTaxMoney(detail.beforeNetUnitPrice) }}</dd></div>
      <div><dt>差异金额</dt><dd :title="rawAmount(detail.differenceAmount)">{{ formatCostAmount(detail.differenceAmount) }}</dd></div>
      <div><dt>调整前金额</dt><dd :title="rawAmount(detail.beforeAmount)">{{ formatCostAmount(detail.beforeAmount) }}</dd></div>
      <div><dt>调整后金额</dt><dd :title="rawAmount(detail.afterAmount)">{{ formatCostAmount(detail.afterAmount) }}</dd></div>
      <div><dt>入账时库存数量</dt><dd>{{ formatCostQuantity(detail.remainingQty) }}</dd></div>
      <div><dt>当前库存数量</dt><dd>{{ formatCostQuantity(detail.currentRemainingQty) }}</dd></div>
      <div><dt>库存调整前金额</dt><dd :title="rawAmount(detail.beforeRemainingAmount)">{{ formatCostAmount(detail.beforeRemainingAmount) }}</dd></div>
      <div><dt>库存调整后金额</dt><dd :title="rawAmount(detail.afterRemainingAmount)">{{ formatCostAmount(detail.afterRemainingAmount) }}</dd></div>
      <div><dt>申请人</dt><dd>{{ detail.applicantName || '未记录' }}</dd></div>
      <div><dt>提交时间</dt><dd>{{ formatDisplayDateTime(detail.submitTime, '—') }}</dd></div>
      <div><dt>仓库核对人</dt><dd>{{ detail.checkerName || '—' }}</dd></div>
      <div><dt>核对时间</dt><dd>{{ formatDisplayDateTime(detail.checkTime, '—') }}</dd></div>
      <div><dt>审核人</dt><dd>{{ detail.financeName || '—' }}</dd></div>
      <div><dt>审核入账时间</dt><dd>{{ formatDisplayDateTime(detail.financeTime, '—') }}</dd></div>
    </dl>
    <p v-if="detail.status !== 'posted'" class="stock-cost-detail__hint">尚未入账的金额以“—”显示，库存和成本以实际办理结果为准。</p>

        </section>
      </el-tab-pane>
      <el-tab-pane name="flow" label="审批流程">
        <section class="stock-cost-detail__panel"><ProjectApprovalTracePanel title="审批流程" :trace-data="approvalTrace" /></section>
      </el-tab-pane>
      <el-tab-pane name="vouchers" :label="'计价记录（' + detail.vouchers.length + '）'">
        <section class="stock-cost-detail__panel">
          <header class="stock-cost-detail__section-heading"><div><h4>红字 / 蓝字计价记录</h4><span>原成本冲销与正式价格入账对应展示</span></div></header>
          <p v-if="!detail.vouchers.length" class="stock-cost-detail__empty">{{ detail.status === 'rejected' ? '申请已拒绝，未生成计价记录。' : '财务审核入账后生成红字冲销与蓝字计价记录。' }}</p>
          <div v-else class="stock-cost-detail__vouchers">
            <article v-for="voucher in detail.vouchers" :key="voucher.id" class="stock-cost-voucher" :class="voucher.voucherType === 'RED' ? 'stock-cost-voucher--red' : 'stock-cost-voucher--blue'">
              <header><strong>{{ voucher.voucherType === 'RED' ? '红字 · 冲销原成本' : '蓝字 · 正式价入账' }}</strong><span>{{ voucher.voucherNo }}</span></header>
              <div class="stock-cost-voucher__amount"><span>有效计价金额 / 元</span><strong :title="rawAmount(voucher.amount)">{{ formatTaxMoney(voucher.amount) }}</strong></div>
              <dl>
                <div><dt>原入库单号</dt><dd>{{ voucher.sourceDocumentNo }}</dd></div>
                <div><dt>计价数量</dt><dd>{{ formatCostQuantity(voucher.quantity) }}</dd></div>
                <div><dt>有效单价 / 元</dt><dd :class="voucher.voucherType === 'RED' ? 'price-before' : 'price-after'">{{ formatCostPrice(voucher.unitPrice) }}</dd></div>
                <div><dt>含税单价 / 元</dt><dd>{{ formatTaxMoney(voucher.grossUnitPrice ?? (voucher.netUnitPrice == null ? voucher.unitPrice : null)) }}</dd></div>
                <div><dt>税率</dt><dd>{{ formatCostTaxRate(voucher.taxRate) }}</dd></div>
                <div><dt>去税单价 / 元</dt><dd>{{ formatTaxMoney(voucher.netUnitPrice) }}</dd></div>
                <div><dt>去税金额 / 元</dt><dd :title="rawAmount(voucher.netAmount ?? null)">{{ formatTaxMoney(voucher.netAmount) }}</dd></div>
                <div><dt>操作人</dt><dd>{{ voucher.operatorName || '未记录' }}</dd></div>
                <div><dt>入账时间</dt><dd>{{ formatDisplayDateTime(voucher.operateTime, '未记录') }}</dd></div>
              </dl>
            </article>
          </div>
        </section>
      </el-tab-pane>
      <el-tab-pane name="history" :label="'操作记录（' + detail.logs.length + '）'">
        <section class="stock-cost-detail__panel">
          <header class="stock-cost-detail__section-heading"><div><h4>各轮核对及操作记录</h4><span>按发生时间排列；展开单条记录查看完整变化与备注</span></div></header>
          <el-table :key="detail.id" :data="operationLogs" row-key="id" :max-height="480" class="stock-cost-detail__history" empty-text="暂无已记录的操作">
            <el-table-column type="expand" width="40"><template #default="{ row: log }">
              <div class="stock-cost-detail__log-details">
                <p v-if="log.reason && !log.visibleRows.some(row => row.afterRaw === log.reason && (row.key === 'reason' || row.key === 'decisionReason'))"><strong>备注：</strong>{{ log.reason }}</p>
                <el-table v-if="log.visibleRows.length" :data="log.visibleRows" size="small">
                  <el-table-column prop="label" label="记录字段" min-width="140" />
                  <el-table-column label="操作前" min-width="180" show-overflow-tooltip><template #default="{ row }"><span :class="{ 'price-before': row.kind === 'price' && row.before !== '—' }">{{ row.before }}</span></template></el-table-column>
                  <el-table-column label="操作后" min-width="180" show-overflow-tooltip><template #default="{ row }"><span :class="row.kind === 'price' && row.after !== '—' ? (row.key === 'originalUnitPrice' ? 'price-before' : 'price-after') : undefined">{{ row.after }}</span></template></el-table-column>
                </el-table>
              </div>
            </template></el-table-column>
            <el-table-column prop="actionName" label="操作节点" min-width="175" show-overflow-tooltip />
            <el-table-column label="办理人" width="100"><template #default="{ row }">{{ row.operatorName || '未记录' }}</template></el-table-column>
            <el-table-column label="关键变化" min-width="250"><template #default="{ row }">
              <div v-if="row.priceChange" class="stock-cost-detail__change"><span class="price-before">{{ row.priceChange.before }}</span><span>→</span><span class="price-after">{{ row.priceChange.after }}</span></div>
              <span v-else-if="row.statusChange">{{ row.statusChange.before === '—' ? '' : row.statusChange.before + ' → ' }}{{ row.statusChange.after }}</span><span v-else>查看记录明细</span>
              <small v-if="row.priceChange && row.statusChange" class="stock-cost-detail__history-status">{{ row.statusChange.after }}</small>
            </template></el-table-column>
            <el-table-column label="操作时间" width="175"><template #default="{ row }">{{ formatDisplayDateTime(row.operateTime, '未记录时间') }}</template></el-table-column>
          </el-table>
        </section>
      </el-tab-pane>
    </el-tabs>
    <el-alert v-if="detail.processInstanceId && !detail.approvalDetail" title="审批流程读取失败，请刷新详情后重试。" :closable="false" type="error" show-icon />
    <StockCostAdjustmentActions :detail="detail" :active="active" @completed="emit('completed')" />
  </div>
</template>

<script setup lang="ts">
import type { StockCostAdjustmentDetail } from '@/api/project/stockCostAdjustment'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import TaxDetailAmounts from '@/views/project/shared/TaxDetailAmounts.vue'
import { formatCostQuantity, formatCostPrice, formatCostAmount, formatCostTaxRate, formatTargetUnitPrice } from './stockCostAdjustmentDisplay'
import StockCostAdjustmentActions from './StockCostAdjustmentActions.vue'
import StockCostImpactRequisition from './StockCostImpactRequisition.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'

const props = defineProps<{ detail: StockCostAdjustmentDetail; active?: boolean }>()
const approvalTrace = computed(() => ({ started: !!props.detail.processInstanceId, sourceType: 'stock-cost-adjustment', status: props.detail.approvalDetail?.status, activityNodes: props.detail.approvalDetail?.activityNodes || [] }))
const emit = defineEmits<{ completed: [] }>()
const rawAmount = (value: string | null) => value === null ? undefined : '原始计算金额：' + value
const statusNames: Record<string, string> = { draft: '草稿', warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账', rejected: '已拒绝', POSTED: '已入账', RECHECK_REQUIRED: '需重新核对', approve: '通过', reject: '拒绝' }
const fields: Array<[string, string, 'text' | 'quantity' | 'price' | 'amount' | 'tax']> = [
  ['adjustmentNo', '调整单号', 'text'], ['sourceDocumentNo', '原入库单号', 'text'],
  ['warehouseName', '仓库', 'text'], ['materialCode', '存货编码', 'text'], ['materialName', '存货名称', 'text'],
  ['specModel', '规格型号', 'text'], ['unit', '单位', 'text'], ['inboundQty', '调整数量', 'quantity'],
  ['originalUnitPrice', '原入库单价', 'price'], ['targetUnitPrice', '正式含税单价', 'price'],
  ['taxRate', '本单税率', 'tax'], ['netTargetUnitPrice', '税后正式单价', 'price'],
  ['checkedUnitPrice', '核对单价', 'price'], ['latestUnitPrice', '最新核对依据单价', 'price'],
  ['checkedGrossUnitPrice', '核对时含税单价', 'price'], ['checkedTaxRate', '核对时税率', 'tax'],
  ['checkedNetUnitPrice', '核对时税后单价', 'price'],
  ['checkRound', '核对轮次', 'text'], ['checkedPriceVersion', '核对价格版本', 'text'],
  ['latestPriceVersion', '最新价格版本', 'text'], ['status', '状态', 'text'], ['result', '处理结果', 'text'],
  ['decision', '办理决定', 'text'], ['reason', '调整原因', 'text'], ['decisionReason', '处理说明', 'text'],
  ['beforeUnitPrice', '调整前有效单价', 'price'], ['beforeGrossUnitPrice', '调整前含税单价', 'price'],
  ['beforeTaxRate', '调整前税率', 'tax'], ['beforeNetUnitPrice', '调整前税后单价', 'price'],
  ['beforeAmount', '调整前金额', 'amount'],
  ['afterAmount', '调整后金额', 'amount'], ['differenceAmount', '差异金额', 'amount'],
  ['remainingQty', '入账时库存数量', 'quantity'], ['beforeRemainingAmount', '库存调整前金额', 'amount'],
  ['afterRemainingAmount', '库存调整后金额', 'amount']
]
const snapshotValue = (value: unknown, kind: typeof fields[number][2]): string => {
  if (value == null) return '—'
  if (typeof value !== 'string') return '记录格式异常'
  try {
    if (kind === 'quantity') return formatCostQuantity(value)
    if (kind === 'price') return formatCostPrice(formatTaxMoney(value))
    if (kind === 'amount') {
      const amount = formatTaxMoney(value)
      if (amount === '—') throw new Error('调整记录金额格式异常')
      return amount
    }
    if (kind === 'tax') return formatCostTaxRate(value)
    return statusNames[value] || value
  } catch (cause) {
    console.error('成本调整日志展示失败：记录格式异常', cause)
    return '记录格式异常，请核对'
  }
}
const snapshotRows = (before: Record<string, unknown> | null, after: Record<string, unknown> | null) =>
  fields.filter(([key]) => Object.prototype.hasOwnProperty.call(before || {}, key) || Object.prototype.hasOwnProperty.call(after || {}, key))
    .map(([key, label, kind]) => ({ key, label, kind, beforeRaw: before?.[key], afterRaw: after?.[key], before: snapshotValue(before?.[key], kind), after: snapshotValue(after?.[key], kind) }))
const detailTab = ref('impact')
const operationLogs = computed(() => props.detail.logs.map(log => {
  const rows = snapshotRows(log.beforeSnapshot, log.afterSnapshot)
  const compactRows = rows.filter(row => {
    // 按原始值比较，避免金额显示四舍五入后掩盖实际变化。
    if ((row.beforeRaw ?? null) === (row.afterRaw ?? null)) return false
    return log.actionType !== 'stock_cost_create' || ['originalUnitPrice', 'targetUnitPrice', 'netTargetUnitPrice', 'taxRate', 'inboundQty', 'status', 'reason'].includes(row.key)
  })
  const oldTarget = log.beforeSnapshot.netTargetUnitPrice ?? log.beforeSnapshot.targetUnitPrice
  const target = log.afterSnapshot.netTargetUnitPrice ?? log.afterSnapshot.targetUnitPrice
  const priceChange = target != null && oldTarget !== target ? {
    before: snapshotValue(oldTarget ?? log.afterSnapshot.originalUnitPrice, 'price'),
    after: snapshotValue(target, 'price')
  } : undefined
  return { ...log, rows, compactRows, statusChange: compactRows.find(row => row.key === 'status'), priceChange, visibleRows: rows }
}))
watch(() => props.detail.id, () => { detailTab.value = 'impact' })
</script>

<style scoped>
.stock-cost-detail__tabs { margin-top: 24px; min-width: 0; }
.stock-cost-detail__tabs :deep(.el-tabs__header) { margin-bottom: 0; padding: 0 20px; border: 1px solid var(--ui-border); border-radius: 10px 10px 0 0; background: var(--ui-surface); }
.stock-cost-detail__tabs :deep(.el-tabs__item) { height: 54px; font-size: 14px; font-weight: 600; color: var(--ui-text-secondary); }
.stock-cost-detail__tabs :deep(.el-tabs__item.is-active) { color: var(--ui-blue-600); }
.stock-cost-detail__tabs :deep(.el-tabs__active-bar) { height: 3px; background: var(--ui-blue-600); }
.stock-cost-detail__tabs :deep(.el-tabs__nav-wrap::after) { height: 0; }
.stock-cost-detail__tabs :deep(.el-tabs__content) { min-width: 0; }
.stock-cost-detail__tabs .stock-cost-detail__impact, .stock-cost-detail__panel { margin: 0; padding: 24px; border: 1px solid var(--ui-border); border-top: 0; border-radius: 0 0 10px 10px; background: var(--ui-surface); min-width: 0; }
.stock-cost-detail__panel > h4 { margin-bottom: 18px; font-size: 17px; }
.stock-cost-detail__booked { display: flex; flex-wrap: wrap; gap: 14px 28px; padding: 14px 0; margin-bottom: 14px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); }
.stock-cost-detail__booked strong { margin-left: 6px; color: var(--ui-navy-900); font-variant-numeric: tabular-nums; }
.stock-cost-detail__vouchers { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 22px; }
.stock-cost-voucher { min-width: 0; padding: 20px; border: 1px solid var(--ui-border); border-top: 4px solid var(--ui-blue-600); border-radius: 8px; }
.stock-cost-voucher--red { border-top-color: var(--ui-danger); }
.stock-cost-voucher header { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.stock-cost-voucher header strong { color: var(--ui-blue-600); font-size: 15px; }
.stock-cost-voucher--red header strong { color: var(--ui-danger); }
.stock-cost-voucher header span { color: var(--ui-text-secondary); font-size: 12px; overflow-wrap: anywhere; }
.stock-cost-voucher__amount { display: grid; gap: 8px; padding: 22px 0; margin: 0 0 14px; border-bottom: 1px dashed var(--ui-border); }
.stock-cost-voucher__amount > span { color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-voucher__amount > strong { color: var(--ui-navy-900); font-size: 30px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.stock-cost-voucher dl { margin: 0; display: grid; gap: 12px; }
.stock-cost-voucher dl > div { display: grid; grid-template-columns: 90px minmax(0, 1fr); gap: 12px; }
.stock-cost-voucher dl dt, .stock-cost-voucher dl dd { margin: 0; padding: 0; background: transparent; line-height: 1.6; }
.stock-cost-voucher dl dd { white-space: normal; overflow-wrap: anywhere; text-align: right; }
.stock-cost-detail__change { display: flex; flex-wrap: wrap; gap: 8px; font-variant-numeric: tabular-nums; }
.stock-cost-detail__history-status { display: block; margin-top: 4px; color: var(--ui-text-secondary); }
.stock-cost-detail__empty { padding: 28px 16px; text-align: center; color: var(--ui-text-secondary); background: var(--ui-canvas); border-radius: 8px; }
@media (max-width: 720px) { .stock-cost-detail__vouchers { grid-template-columns: 1fr; } .stock-cost-detail__tabs .stock-cost-detail__impact, .stock-cost-detail__panel { padding: 16px; } }
.stock-cost-detail { min-width: 0; width: 100%; max-width: 100%; box-sizing: border-box; color: var(--ui-text); font-size: 13px; }
.stock-cost-detail > *, .stock-cost-detail__heading > div, .stock-cost-detail__facts > div { min-width: 0; max-width: 100%; box-sizing: border-box; }
.stock-cost-detail__heading h3 { overflow-wrap: anywhere; }
.stock-cost-detail__heading { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 10px; align-items: center; }
.stock-cost-detail__heading { margin-bottom: 14px; }
.stock-cost-detail h3, .stock-cost-detail h4 { margin: 0; color: var(--ui-navy-900); }
.stock-cost-detail__heading p, .stock-cost-detail__heading > span, .stock-cost-detail__hint { color: var(--ui-text-secondary); }
.stock-cost-detail__facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); margin: 14px 0; border-top: 1px solid var(--ui-border); border-left: 1px solid var(--ui-border); }
.stock-cost-detail__facts > div { display: grid; grid-template-columns: 125px minmax(0, 1fr); border-right: 1px solid var(--ui-border); border-bottom: 1px solid var(--ui-border); }
.stock-cost-detail dt, .stock-cost-detail dd { margin: 0; padding: 10px 12px; }
.stock-cost-detail dt { color: var(--ui-text-secondary); background: var(--ui-canvas); }
.stock-cost-detail dd { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-variant-numeric: tabular-nums; }
.stock-cost-detail__reason { line-height: 1.7; white-space: pre-wrap; }
.stock-cost-detail h4 { margin-bottom: 12px; font-size: 14px; }
.stock-cost-detail__overview { padding: 22px; margin: 18px 0; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.stock-cost-detail__material { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 10px; align-items: center; }
.stock-cost-detail__material > strong { font-size: 18px; color: var(--ui-navy-900); overflow-wrap: anywhere; }
.stock-cost-detail__material > span { color: var(--ui-text-secondary); }
.stock-cost-detail__prices { display: flex; flex-wrap: wrap; align-items: center; gap: 24px; margin: 24px 0; }
.stock-cost-detail__prices > div, .stock-cost-detail__inventory > div { display: grid; min-width: 0; gap: 10px; }
.stock-cost-detail__prices div > span, .stock-cost-detail__inventory div > span { color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-detail__prices strong { font-size: 28px; line-height: 1.3; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.stock-cost-detail__arrow { color: var(--ui-text-secondary); font-size: 24px; }
.stock-cost-detail__overview .stock-cost-detail__reason { margin: 0; padding-top: 16px; border-top: 1px solid var(--ui-border); }
.stock-cost-detail__impact { padding: 22px; margin: 24px 0; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.stock-cost-detail__section-heading { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 20px; }
.stock-cost-detail__section-heading h4 { margin: 0 0 6px; font-size: 18px; }
.stock-cost-detail__section-heading div > span { color: var(--ui-text-secondary); }
.stock-cost-detail__section-heading > strong { padding: 7px 12px; border-radius: 6px; background: var(--ui-canvas); color: var(--ui-navy-900); }
.stock-cost-detail__inventory { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px; padding: 18px; margin-bottom: 20px; background: var(--ui-canvas); border-radius: 8px; }
.stock-cost-detail__inventory strong { font-size: 22px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.stock-cost-detail__notice { margin: 16px 0 0; padding: 10px 12px; border-left: 3px solid var(--ui-gold-600); background: var(--ui-canvas); color: var(--ui-text-secondary); }
.stock-cost-detail__log-details { margin-top: 10px; padding: 12px; background: var(--ui-canvas); border-radius: var(--ui-radius-md); }
.price-before { color: var(--ui-blue-600); font-weight: 600; }
.price-after { color: var(--ui-danger); font-weight: 600; }
@media (max-width: 720px) { .stock-cost-detail__facts { grid-template-columns: 1fr; } .stock-cost-detail__inventory { grid-template-columns: 1fr; } .stock-cost-detail__overview, .stock-cost-detail__impact { padding: 16px; } .stock-cost-detail__prices strong { font-size: 23px; } }
</style>
