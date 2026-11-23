<script setup lang="ts">
import type { MonthlyExpensePreview } from '@/api/monthlyExpense'
import { formatTaxTotal } from '@/domain/taxAmount'
import { formatMonthlyRatio } from './useMonthlyExpense'
defineProps<{ preview: MonthlyExpensePreview }>()
</script>
<template>
  <view class="preview-card">
    <view class="preview-title"><text>确认后分摊预览</text><text class="preview-status">尚未生效</text></view>
    <text class="preview-copy">已确认 {{ formatTaxTotal(preview.confirmedAmount) }} 元 ＋ 本笔 {{ preview.recordAmount }} 元</text>
    <view class="preview-total"><text>预计月度总额</text><text>{{ formatTaxTotal(preview.totalAmount) }} 元</text></view>
    <text class="preview-copy">工费总基数 {{ formatTaxTotal(preview.totalBasis) }} 元；项目分摊 {{ formatTaxTotal(preview.projectAmount) }} 元；公司成本 {{ formatTaxTotal(preview.companyAmount) }} 元。</text>
    <view v-for="row in preview.allocations" :key="row.projectId" class="preview-project">
      <text class="project-name">{{ row.projectName }}</text>
      <text class="preview-copy">工费基数 {{ row.basis }} 元 · 占比 {{ formatMonthlyRatio(row.ratio) }}</text>
      <text class="preview-copy">尾差调整 {{ row.tailAdjustment }} 元</text>
      <view class="preview-total"><text>预计分摊</text><text>{{ row.amount }} 元</text></view>
    </view>
    <text v-if="!preview.allocations.length" class="preview-warning">当月没有有效工费基数，确认后费用将归入公司成本。</text>
    <text class="preview-copy">此处为本笔确认后的月度合计分摊，不含其他待确认费用。请先核对项目及金额；正式确认时按最新费用和工费基数重新核算。</text>
  </view>
</template>
<style scoped>
.preview-card{margin:24rpx 0;padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:20rpx;background:#fff}.preview-title,.preview-total{display:flex;justify-content:space-between;gap:16rpx;color:var(--zx-color-title);font-size:27rpx;font-weight:600}.preview-status,.preview-warning{color:#a46612;font-size:23rpx}.preview-copy,.preview-warning{display:block;margin-top:14rpx;font-size:23rpx;line-height:1.7;overflow-wrap:anywhere}.preview-copy{color:var(--zx-color-muted)}.preview-total{margin-top:16rpx}.preview-project{margin-top:20rpx;padding-top:20rpx;border-top:1rpx solid var(--zx-color-border)}.project-name{font-weight:600;color:var(--zx-color-title)}
.preview-total text:last-child{min-width:0;text-align:right;overflow-wrap:anywhere}
</style>
