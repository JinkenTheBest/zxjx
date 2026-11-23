<script setup lang="ts">
import { materialOutboundSummaryLabel, type MaterialRequisitionOutbound } from '@/api/materialRequisitionOutbound'
import { formatDate } from '@/domain/businessDisplay'
import { formatTaxDetail } from '@/domain/taxAmount'

defineProps<{ result: MaterialRequisitionOutbound }>()
const sourceNames: Record<string, string> = { stock_initialization: '初始库存', project_purchase_inbound: '采购入库', product_inbound: '成品入库' }
const showName = (name: string) => uni.showModal({ title: '完整名称', content: name, showCancel: false })
const showBatchHelp = () => uni.showModal({
  title: '什么是领用批次？',
  content: '入库批次就是一批入库的物料。领用批次数表示这行领料用了几批库存，不是领了几次，也不是价格修改次数。\n\n例如：领 5 个，从第一批扣 3 个、第二批扣 2 个，领用批次数就是 2；如果 5 个都从同一批扣，批次数就是 1。\n\n下方可查看各批次的来源入库单和领用数量。',
  showCancel: false,
  confirmText: '知道了'
})
</script>

<template>
  <view class="form-card zx-card outbound-result">
    <text class="form-card__title">领料出库结果</text>
    <text class="outbound-status">{{ materialOutboundSummaryLabel(result.summary) }}</text>
    <text v-if="result.summary.resultStatus === 'NOT_POSTED'" class="outbound-note">审批通过并实际出库后显示批次成本。</text>
    <text v-else-if="result.summary.resultStatus === 'LEGACY_NO_FIFO'" class="outbound-note">保留原申请记录，历史记录无 FIFO 批次，无法展示真实批次成本。</text>
    <template v-else>
      <view class="outbound-totals">
        <view><text>原入账金额</text><text>{{ result.summary.originalBookingAmount }} 元</text></view>
        <view><text>当前有效成本</text><text>{{ result.summary.effectiveAmount }} 元</text></view>
        <view><text>实际出库时间</text><text>{{ formatDate(result.summary.outboundTime, true) }}</text></view>
        <view><text>成本发生日期</text><text>{{ formatDate(result.summary.costDate) }}</text></view>
      </view>
      <view v-for="warehouse in result.warehouses" :key="warehouse.warehouseId" class="outbound-warehouse">
        <text class="outbound-name" :title="warehouse.warehouseName" @click="showName(warehouse.warehouseName)">{{ warehouse.warehouseName }}</text>
        <text class="outbound-note">仓库编号 {{ warehouse.warehouseCode }}</text>
        <text class="outbound-note">本仓原耗用金额 {{ warehouse.originalAmount }} 元</text>
        <text class="outbound-note">本仓现有效金额 {{ warehouse.effectiveAmount }} 元</text>
        <view v-for="(item, index) in warehouse.items" :key="item.requisitionItemId" class="outbound-item">
          <text class="outbound-name" :title="item.materialName" @click="showName(item.materialName)">{{ index + 1 }}. {{ item.materialName }}</text>
          <text class="outbound-note">{{ item.materialCode || '物料编码未填写' }} · {{ item.specModel || '规格未填写' }}</text>
          <view class="outbound-quantity">
            <text class="outbound-note">领用数量 {{ item.qty }} {{ item.unit }} · 领用批次数 {{ item.allocations.length }}</text>
            <button class="outbound-help" @click="showBatchHelp">批次说明</button>
          </view>
          <view v-for="(allocation, batchIndex) in item.allocations" :key="`${allocation.batchId}-${allocation.stockLedgerId}`" class="outbound-batch">
            <text class="outbound-batch__title">领用批次 {{ batchIndex + 1 }} · {{ formatDate(allocation.inboundTime) }} · {{ sourceNames[allocation.sourceType] || '来源类型未识别' }}</text>
            <text v-if="allocation.sourceDocumentNo">来源入库单 {{ allocation.sourceDocumentNo }}</text>
            <text>本次领用 {{ allocation.qty }} {{ item.unit }}</text>
            <text>原耗用单价 {{ allocation.netUnitPrice ?? allocation.consumedUnitPrice }} 元 · 版本 {{ allocation.consumedPriceVersion }}</text>
            <text>原耗用金额 {{ allocation.netAmount ?? allocation.consumedAmount }} 元</text>
            <text>耗用时含税单价 {{ formatTaxDetail(allocation.consumedUnitPrice) }}</text>
            <text>耗用时税率 {{ formatTaxDetail(allocation.taxRate, '%') }}</text>
            <text>耗用时税后单价 {{ formatTaxDetail(allocation.netUnitPrice) }}</text>
            <text>耗用时含税金额 {{ formatTaxDetail(allocation.consumedAmount) }}</text>
            <text>耗用时税后金额 {{ formatTaxDetail(allocation.netAmount) }}</text>
            <text>现有效单价 {{ allocation.effectiveUnitPrice }} 元 · 版本 {{ allocation.effectivePriceVersion }}</text>
            <text>现有效金额 {{ allocation.effectiveAmount }} 元</text>
            <view v-for="revision in allocation.priceRevisions" :key="revision.revisionId" class="outbound-revision">
              <text>调价记录 · 第 {{ revision.version }} 版</text>
              <text>{{ revision.beforeUnitPrice }} → {{ revision.afterUnitPrice }} 元</text>
              <text>{{ revision.reason }}</text>
              <text>{{ revision.operatorName || '操作人名称未提供' }} · {{ formatDate(revision.operateTime, true) }}</text>
            </view>
          </view>
        </view>
      </view>
    </template>
  </view>
</template>

<style scoped>
.outbound-quantity{display:flex;flex-wrap:wrap;align-items:center;gap:8rpx 16rpx}.outbound-help{margin:0;padding:0 20rpx;min-height:80rpx;line-height:80rpx;background:var(--zx-color-surface-muted,#f9fbfc);color:var(--zx-color-primary-dark);font-size:24rpx;border:1rpx solid var(--zx-color-border);border-radius:12rpx}.outbound-help::after{border:none}
.outbound-result{gap:14rpx}.outbound-status{color:var(--zx-color-primary-dark);font-size:27rpx;font-weight:600}.outbound-note{display:block;color:var(--zx-color-muted);font-size:23rpx;line-height:1.65;overflow-wrap:anywhere}.outbound-totals{display:flex;flex-direction:column;gap:14rpx;margin-top:8rpx}.outbound-totals>view{display:flex;justify-content:space-between;gap:22rpx;font-size:24rpx;line-height:1.6}.outbound-totals>view>text:first-child{flex-shrink:0;color:var(--zx-color-muted)}.outbound-totals>view>text:last-child{text-align:right;overflow-wrap:anywhere;color:var(--zx-color-title)}.outbound-warehouse{display:flex;min-width:0;flex-direction:column;gap:8rpx;margin-top:18rpx;padding-top:22rpx;border-top:1rpx solid var(--zx-color-border)}.outbound-name{display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--zx-color-title);font-size:26rpx;font-weight:600}.outbound-item{display:flex;min-width:0;flex-direction:column;gap:8rpx;margin-top:16rpx}.outbound-batch{display:flex;flex-direction:column;gap:8rpx;margin-top:10rpx;padding:18rpx;border-radius:14rpx;background:var(--zx-color-surface-muted,#f9fbfc);color:var(--zx-color-muted);font-size:22rpx;line-height:1.65;overflow-wrap:anywhere}.outbound-revision{display:flex;flex-direction:column;gap:8rpx;margin-top:12rpx;padding-top:14rpx;border-top:1rpx solid var(--zx-color-border)}.outbound-batch__title{color:var(--zx-color-title);font-weight:600}
</style>
