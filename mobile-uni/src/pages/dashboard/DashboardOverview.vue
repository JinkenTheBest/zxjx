<script setup lang="ts">
import { computed } from 'vue'
import type { DashboardSummary } from '@/api/dashboard'
import { formatNumber, progressPresentation } from '@/domain/businessDisplay'
import AppIcon from '@/components/AppIcon.vue'
import { displayMoney, displayProfitRate } from './dashboardPresentation'

const props = defineProps<{ summary: DashboardSummary }>()
const moneyMetrics = computed(() => [
  { label: '合同总额', value: displayMoney(props.summary.totalContractAmount), note: `待收 ${displayMoney(props.summary.unreceivedAmount)}`, icon: 'contract', tone: 'gold' },
  { label: '累计回款', value: displayMoney(props.summary.totalReceivedAmount), note: '已确认到账金额', icon: 'receipt', tone: 'green' },
  { label: '项目成本', value: displayMoney(props.summary.totalCostAmount), note: '可见项目合计 · 不含公司成本', icon: 'expense', tone: 'blue' },
  { label: '回款利润', value: displayMoney(props.summary.totalProfitAmount), note: `平均回款利润率 ${displayProfitRate(props.summary.averageProfitRate)}`, icon: 'report', tone: Number(props.summary.totalProfitAmount) < 0 ? 'red' : 'green' }
])
const executionMetrics = computed(() => [
  { label: '项目总数', value: props.summary.projectCount, note: `推进中 ${formatNumber(props.summary.inProgressProjectCount)} · 已完成 ${formatNumber(props.summary.finishedProjectCount)}`, icon: 'project' },
  { label: '工序任务', value: props.summary.processTaskCount, note: `进行中 ${formatNumber(props.summary.inProgressProcessTaskCount)} 项`, icon: 'task' },
  { label: '待办审批', value: props.summary.todoApprovalCount, note: `今日报工 ${formatNumber(props.summary.todayWorkReportCount)} 份`, icon: 'approval' },
  { label: '延期项目', value: props.summary.overdueProjectCount, note: '需关注计划与实际进展', icon: 'acceptance' }
])
const progress = computed(() => progressPresentation(props.summary.averageProgressPercent))
</script>

<template>
  <view class="dashboard-overview">
    <view class="money-grid">
      <view v-for="metric in moneyMetrics" :key="metric.label" class="money-card" :class="`money-card--${metric.tone}`">
        <view class="metric-heading"><text>{{ metric.label }}</text><view class="metric-icon"><AppIcon :name="metric.icon" /></view></view>
        <text class="metric-amount">{{ metric.value }}</text>
        <text class="metric-note">{{ metric.note }}</text>
      </view>
    </view>
    <view class="execution-card">
      <view class="execution-heading"><text>项目与执行</text><text>当前可见范围</text></view>
      <view class="execution-grid">
        <view v-for="metric in executionMetrics" :key="metric.label" class="execution-item">
          <view class="execution-label"><view class="execution-icon"><AppIcon :name="metric.icon" /></view><text>{{ metric.label }}</text></view>
          <text class="execution-value">{{ formatNumber(metric.value) }}</text><text class="metric-note">{{ metric.note }}</text>
        </view>
      </view>
      <view class="acceptance-progress"><view><text>平均验收进度</text><text class="acceptance-percent">{{ progress.label }}</text></view><view class="acceptance-track"><view :style="{ width: `${progress.width}%` }" /></view></view>
    </view>
    <view class="metric-definition"><uni-icons type="info" :size="15" color="#72818e" /><text>回款利润＝累计回款－项目成本。公司成本单独核算，合同金额不代表已回款。</text></view>
  </view>
</template>

<style scoped>
.money-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:20rpx}.money-card{min-width:0;padding:24rpx 22rpx;border:1rpx solid #e1e8ef;border-radius:22rpx;background:#fff;box-shadow:0 5rpx 18rpx rgba(25,52,70,.03);border-top:5rpx solid #4d82c8}.money-card--gold{border-top-color:#cb9b42}.money-card--green{border-top-color:#338a73}.money-card--red{border-top-color:#ce6c61}.metric-heading{display:flex;align-items:center;justify-content:space-between;gap:8rpx;font-size:25rpx;color:var(--zx-color-muted);line-height:1.5}.metric-icon{width:36rpx;height:36rpx;flex-shrink:0}.metric-amount{display:block;margin-top:18rpx;font-size:36rpx;font-weight:700;color:var(--zx-color-title);font-variant-numeric:tabular-nums;line-height:1.3;letter-spacing:-.5rpx;overflow-wrap:anywhere}.money-card--red .metric-amount{color:#b85249}.metric-note{display:block;margin-top:12rpx;font-size:21rpx;line-height:1.65;color:var(--zx-color-muted);overflow-wrap:anywhere}.execution-card{margin-top:22rpx;padding:26rpx;border:1rpx solid #e1e8ef;border-radius:22rpx;background:#fff}.execution-heading{display:flex;align-items:baseline;justify-content:space-between;gap:16rpx;padding-bottom:22rpx;border-bottom:1rpx solid #edf1f5}.execution-heading>text:first-child{font-size:28rpx;font-weight:600}.execution-heading>text:last-child{font-size:21rpx;color:var(--zx-color-muted)}.execution-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:28rpx 24rpx;padding:26rpx 0}.execution-item{min-width:0}.execution-label{display:flex;align-items:center;gap:10rpx;font-size:24rpx;color:var(--zx-color-muted)}.execution-icon{width:30rpx;height:30rpx;flex-shrink:0}.execution-value{display:block;margin-top:12rpx;font-size:40rpx;font-weight:700;font-variant-numeric:tabular-nums;overflow-wrap:anywhere}.execution-item .metric-note{margin-top:4rpx}.acceptance-progress{padding-top:24rpx;border-top:1rpx solid #edf1f5}.acceptance-progress>view:first-child{display:flex;justify-content:space-between;gap:20rpx;font-size:24rpx;color:var(--zx-color-muted)}.acceptance-percent{color:var(--zx-color-primary-dark);font-weight:600}.acceptance-track{height:12rpx;margin-top:16rpx;overflow:hidden;background:#e9f0ed;border-radius:10rpx}.acceptance-track>view{height:100%;border-radius:inherit;background:#338a73}.metric-definition{display:flex;align-items:flex-start;gap:12rpx;margin:20rpx 4rpx 0;color:var(--zx-color-muted);font-size:21rpx;line-height:1.7}.metric-definition>text{min-width:0;flex:1}
</style>
