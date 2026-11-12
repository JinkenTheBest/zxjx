<script setup lang="ts">
import type { CostAdjustmentImpact } from '@/api/stockCostAdjustment'
defineProps<{ impact: Omit<CostAdjustmentImpact, 'id'>; estimated: boolean }>()
</script>

<template>
  <view class="impact-requisition">
    <view class="impact-heading"><text>{{ impact.requisitionNo }}</text><text>{{ impact.ownerType === 'company' ? '公司' : impact.projectName || '项目名称未记录' }}</text></view>
    <text class="impact-caption">{{ impact.occurDate }} · 全部领用批次{{ impact.batchDetailsError ? '读取失败' : ' · ' + impact.batches.length + ' 批' }}</text>
    <text v-if="impact.batchDetailsError" class="impact-error">{{ impact.batchDetailsError }}</text>
    <view v-for="(batch, index) in impact.batches" :key="batch.batchId" class="impact-batch" :class="batch.adjusted ? 'impact-batch--adjusted' : 'impact-batch--unchanged'">
      <view class="batch-heading"><text>批次 {{ index + 1 }} · {{ batch.materialName || '物料名称未记录' }}</text><text class="batch-state">{{ batch.adjusted ? '本次调价' : '未调整' }}</text></view>
      <text class="batch-source">{{ batch.sourceDocumentNo || '来源单号未记录' }} · {{ batch.warehouseName || '仓库未记录' }}</text>
      <view class="batch-fact"><text>领用数量</text><text>{{ batch.consumedQty }} {{ batch.unit }}</text></view>
      <view class="batch-fact"><text>调整前单价</text><text :class="{ 'price-before': batch.adjusted }">{{ batch.beforeUnitPrice }} 元</text></view>
      <view class="batch-fact"><text>调整后单价</text><text :class="{ 'price-after': batch.adjusted }">{{ batch.afterUnitPrice }} 元</text></view>
      <view class="batch-fact"><text>本批原金额</text><text :class="{ 'price-before': batch.adjusted }">{{ batch.beforeAmount }} 元</text></view>
      <view class="batch-fact"><text>{{ estimated ? '本批预计金额' : '本批新金额' }}</text><text :class="{ 'price-after': batch.adjusted }">{{ batch.afterAmount }} 元</text></view>
      <view class="batch-fact"><text>本批差额</text><text :class="{ 'price-after': batch.adjusted }">{{ batch.adjusted ? batch.differenceAmount + ' 元' : '无变动' }}</text></view>
    </view>
    <view class="impact-total"><text class="total-heading">领料单合计</text>
      <view class="batch-fact"><text>调整前</text><text class="price-before">{{ impact.beforeAmount }} 元</text></view>
      <view class="batch-fact"><text>{{ estimated ? '预计调整后' : '调整后' }}</text><text class="price-after">{{ impact.afterAmount }} 元</text></view>
      <view class="batch-fact"><text>整单差额</text><text>{{ impact.differenceAmount }} 元</text></view>
    </view>
    <text class="impact-caption">每批金额＝领用数量×单价。整单按精确金额汇总后取两位，可能与逐行显示金额相差 0.01 元。</text>
  </view>
</template>

<style scoped>
.impact-requisition { margin-top: 20px; border-top: 1px solid #dfe6ec; padding-top: 18px; color: #17345a; }
.impact-heading, .batch-heading { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; font-weight: 600; }
.impact-heading > text:last-child { font-weight: 400; font-size: 12px; }
.impact-caption { display: block; margin: 8px 0; font-size: 12px; line-height: 1.7; color: #65758a; }
.impact-batch { border: 1px solid #dfe4ea; border-radius: 10px; padding: 14px 12px; margin-top: 12px; }
.impact-batch--adjusted { background: #eef5ff; border-color: #b7d0f3; border-left: 3px solid #2878e8; }
.impact-batch--unchanged { background: #f5f6f8; color: #707b8a; }
.batch-state { flex-shrink: 0; font-size: 11px; padding: 2px 5px; border: 1px solid currentColor; border-radius: 4px; }
.batch-source { display: block; margin: 8px 0 12px; font-size: 12px; line-height: 1.6; word-break: break-all; }
.batch-fact { display: flex; justify-content: space-between; gap: 12px; margin-top: 9px; font-size: 13px; line-height: 1.6; }
.batch-fact > text:last-child { text-align: right; overflow-wrap: anywhere; }
.impact-total { padding: 16px 0 8px; }
.total-heading { font-weight: 600; }
.price-before { color: #2878e8; font-weight: 600; }
.price-after { color: #d83333; font-weight: 600; }
.impact-error { display: block; padding: 12px; background: #fff1f0; color: #b42318; line-height: 1.6; }
</style>
