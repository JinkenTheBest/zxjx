<script setup lang="ts">
import type { MonthlyExpenseMonthly } from '@/api/monthlyExpense'
import { monthlyExpenseTypeLabel } from '@/api/monthlyExpense'
import { formatNumber } from '@/domain/businessDisplay'
import { formatTaxTotal } from '@/domain/taxAmount'
import { formatMonthlyMonth, formatMonthlyRatio } from './useMonthlyExpense'

defineProps<{ monthly?: MonthlyExpenseMonthly | null }>()
const showProject = (title: string, content: string) => uni.showModal({ title, content, showCancel: false })
</script>

<template>
  <view class="allocation">
    <text v-if="!monthly" class="allocation-empty">尚无已确认的月度分摊结果</text>
    <template v-else>
      <text class="allocation-caption">{{ formatMonthlyMonth(monthly.expenseMonth) }} · {{ monthlyExpenseTypeLabel(monthly.expenseType) }}</text>
      <view class="allocation-totals">
        <view><text>同月同类型已确认总额</text><text data-field="confirmedTotalAmount">{{ formatTaxTotal(monthly.confirmedTotalAmount) }} 元</text></view>
        <view><text>当月工费基数合计</text><text data-field="totalBasis">{{ formatTaxTotal(monthly.totalBasis) }} 元</text></view>
        <view><text>项目分摊合计</text><text data-field="projectAmount">{{ formatTaxTotal(monthly.projectAmount) }} 元</text></view>
        <view><text>公司成本转入金额</text><text data-field="companyAmount">{{ formatTaxTotal(monthly.companyAmount) }} 元</text></view>
        <view><text>有效归集合计</text><text data-field="allocatedTotal">{{ formatTaxTotal(monthly.allocatedTotal) }} 元</text></view>
      </view>
      <text v-if="!monthly.allocations.length" class="allocation-note">当月无符合条件项目，已确认费用转入公司成本。</text>
      <view v-for="row in monthly.allocations" :key="row.projectId" :data-project-id="row.projectId" class="allocation-project">
        <view class="allocation-project__head"><text role="button" @click="showProject('项目编号', row.projectCode)">{{ row.projectCode }}</text><text class="project-name" role="button" @click="showProject('项目名称', row.projectName)">{{ row.projectName }}</text></view>
        <view class="allocation-grid">
          <view><text>当月工费基数（元）</text><text data-field="basis">{{ formatNumber(row.basis) }}</text></view>
          <view><text>分摊比例</text><text data-field="ratio">{{ formatMonthlyRatio(row.ratio) }}</text></view>
          <view><text>尾差调整（元）</text><text data-field="tailAdjustment">{{ formatNumber(row.tailAdjustment) }}</text></view>
          <view><text>分摊金额（元）</text><text class="allocation-amount" data-field="amount">{{ formatNumber(row.amount) }}</text></view>
        </view>
      </view>
      <text v-if="monthly.allocations.length" class="allocation-note">各项目尾差调整以本行记录为准，金额均为本月同类型费用的有效分摊。</text>
    </template>
  </view>
</template>

<style scoped>
.allocation-caption{display:block;margin-bottom:18rpx;color:var(--zx-color-muted);font-size:23rpx}.allocation-totals>view{display:flex;justify-content:space-between;gap:18rpx;padding:11rpx 0;font-size:24rpx}.allocation-totals>view>text:first-child{color:var(--zx-color-muted)}.allocation-totals>view>text:last-child{text-align:right;overflow-wrap:anywhere;color:var(--zx-color-title)}.allocation-totals>view:first-child>text:last-child{color:var(--zx-color-primary-dark);font-weight:600}.allocation-totals{padding:20rpx;border-radius:16rpx;background:var(--zx-color-surface-muted,#f9fbfc)}.allocation-project{margin-top:24rpx;padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff}.allocation-project__head{display:flex;gap:18rpx;min-width:0;font-size:26rpx;color:var(--zx-color-title)}.allocation-project__head>text:first-child{flex-shrink:0;max-width:45%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.project-name{min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.allocation-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16rpx;margin-top:18rpx}.allocation-grid>view{display:flex;flex-direction:column;gap:7rpx;min-width:0}.allocation-grid text:first-child{color:var(--zx-color-muted);font-size:22rpx}.allocation-grid text:last-child{color:var(--zx-color-title);font-size:25rpx;overflow-wrap:anywhere}.allocation-grid .allocation-amount{color:var(--zx-color-primary-dark);font-weight:600}.allocation-empty,.allocation-note{display:block;color:var(--zx-color-muted);font-size:23rpx;line-height:1.65}.allocation-note{margin-top:18rpx}
</style>
