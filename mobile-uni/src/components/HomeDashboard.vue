<script setup lang="ts">
import { computed } from 'vue'
import type { DashboardSummary } from '@/api/dashboard'
import { chartWidth, dashboardCount, dashboardMoney, dashboardNumber, progressRing } from '@/domain/dashboardCharts'

const props = defineProps<{ status: 'idle' | 'loading' | 'ready' | 'error'; summary?: DashboardSummary; error?: string }>()
const emit = defineEmits<{ (event: 'retry'): void }>()
const financial = computed(() => [
  { label: '金额', value: props.summary?.totalContractAmount, tone: 'project' },
  { label: '成本', value: props.summary?.totalCostAmount, tone: 'cost' }
])
const financialMax = computed(() => Math.max(0, ...financial.value.map(item => dashboardNumber(item.value) ?? 0)))
const ticks = computed(() => Array.from({ length: 5 }, (_, index) => Math.round(financialMax.value * index / 4).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ',')))
const projects = computed(() => [
  { label: '项目总数', value: props.summary?.projectCount, tone: 'total' },
  { label: '推进中', value: props.summary?.inProgressProjectCount, tone: 'project' },
  { label: '延期项目', value: props.summary?.overdueProjectCount, tone: 'cost' }
])
const projectMax = computed(() => Math.max(0, ...projects.value.map(item => dashboardNumber(item.value) ?? 0)))
const projectCountWidth = computed(() => Math.min(104, Math.max(28, ...projects.value.map(item => dashboardCount(item.value).length * 13))))
const ring = computed(() => progressRing(props.summary?.averageProgressPercent))
const overdue = computed(() => dashboardNumber(props.summary?.overdueProjectCount))
</script>

<template>
  <view class="home-dashboard">
    <view v-if="status==='idle' || status==='loading'" class="cockpit-state"><view class="cockpit-loader" /><text>正在读取经营数据</text></view>
    <view v-else-if="status==='error'" class="cockpit-state cockpit-state--error"><text>{{ error || '经营驾驶舱读取：加载失败，请重试' }}</text><button @click="emit('retry')">重新加载</button></view>
    <template v-else-if="summary">
      <text class="cockpit-title">项目金额与成本</text>
      <view class="cockpit-money"><view><text>项目金额合计</text><text class="money-project">{{ dashboardMoney(summary.totalContractAmount) }}</text></view><view><text>项目成本</text><text class="money-cost">{{ dashboardMoney(summary.totalCostAmount) }}</text></view></view>
      <view class="fund-chart">
        <view v-for="item in financial" :key="item.tone" class="fund-chart__row"><text>{{ item.label }}</text><view class="fund-chart__track"><view :class="'chart-fill--'+item.tone" :style="{ width: chartWidth(item.value,financialMax)+'%' }" /></view><text>{{ dashboardMoney(item.value) }}</text></view>
        <view v-if="financialMax>0" class="fund-chart__axis"><text v-for="(tick,index) in ticks" :key="index">{{ tick }}</text></view>
        <text v-else class="cockpit-empty">{{ financial.every(item=>dashboardNumber(item.value)===0) ? '项目金额和成本均为零' : '项目金额或成本数据暂缺' }}</text>
      </view>
      <view class="cockpit-profit"><view class="cockpit-dot" /><text>项目利润</text><text>{{ dashboardMoney(summary.totalProfitAmount) }}</text></view>
      <view class="cockpit-production">
        <view class="project-chart"><text class="cockpit-title">项目执行</text><view v-for="item in projects" :key="item.tone" class="project-chart__row" :style="{ gridTemplateColumns: '108rpx '+projectCountWidth+'rpx minmax(0,1fr)' }"><text>{{ item.label }}</text><text>{{ dashboardCount(item.value) }}</text><view class="project-chart__track"><view :class="'chart-fill--'+item.tone" :style="{ width: chartWidth(item.value,projectMax)+'%' }" /></view></view></view>
        <view class="acceptance-chart"><text class="cockpit-title">平均验收进度</text><view class="acceptance-ring" :aria-label="'平均验收进度 '+ring.label">
          <view class="ring-layer ring-layer--first"><view class="ring-half"><view class="ring-fill" :style="{ transform: 'rotate('+ring.first+'deg)', opacity: ring.first>0?1:0 }" /></view></view>
          <view class="ring-layer"><view class="ring-half"><view class="ring-fill" :style="{ transform: 'rotate('+ring.second+'deg)', opacity: ring.second>0?1:0 }" /></view></view>
          <view class="ring-center"><text>{{ ring.label }}</text><text>平均进度</text></view>
        </view></view>
      </view>
      <view class="cockpit-attention" :class="{ 'cockpit-attention--clear': overdue===0 }"><text>{{ overdue===undefined ? '延期项目数量暂缺' : overdue>0 ? dashboardCount(summary.overdueProjectCount)+' 个延期项目需关注' : '当前暂无延期项目' }}</text></view>
    </template>
  </view>
</template>

<style scoped>
.project-chart__row>text:nth-child(2){min-width:0;overflow-wrap:anywhere;text-align:right}
.home-dashboard{padding:28rpx;border-radius:22rpx;background:#fff;color:var(--zx-color-title)}.cockpit-title{display:block;font-family:'Songti SC','STSong','SimSun',serif;font-size:30rpx;font-weight:600;line-height:1.45}.cockpit-money{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:20rpx;margin-top:28rpx}.cockpit-money>view{min-width:0;display:flex;flex-direction:column;gap:10rpx}.cockpit-money>view+view{padding-left:20rpx;border-left:1rpx solid var(--zx-color-border)}.cockpit-money text:first-child{color:var(--zx-color-muted);font-size:24rpx}.cockpit-money text:last-child{font-size:34rpx;font-weight:600;line-height:1.4;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.money-project{color:var(--zx-color-primary-dark)}.money-cost{color:#b18b4a}.fund-chart{margin-top:32rpx}.fund-chart__row{display:grid;grid-template-columns:48rpx minmax(0,1fr) 180rpx;gap:12rpx;align-items:center;margin-top:18rpx;font-size:23rpx}.fund-chart__row>text:last-child{min-width:0;max-width:180rpx;text-align:right;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.fund-chart__track{height:28rpx;background:#eef0eb}.fund-chart__track>view{height:100%;border-radius:0 5rpx 5rpx 0;transition:width .35s ease}.chart-fill--project{background:var(--zx-color-primary)}.chart-fill--cost{background:#c69c54}.chart-fill--total{background:#7e9bab}.fund-chart__axis{display:flex;justify-content:space-between;margin:12rpx 192rpx 0 60rpx;padding-top:12rpx;border-top:1rpx solid var(--zx-color-border);color:var(--zx-color-muted);font-size:18rpx}.cockpit-profit{display:flex;align-items:baseline;flex-wrap:wrap;gap:12rpx;margin-top:26rpx;padding:22rpx 0;border-top:1rpx solid var(--zx-color-border);font-size:25rpx;color:var(--zx-color-muted)}.cockpit-profit text:last-child{color:var(--zx-color-title);overflow-wrap:anywhere}.cockpit-dot{width:12rpx;height:12rpx;flex:0 0 12rpx;border-radius:50%;background:#c69c54}.cockpit-production{display:grid;grid-template-columns:minmax(0,1.15fr) minmax(0,1fr);gap:24rpx;padding:28rpx 0;border-top:1rpx solid var(--zx-color-border)}.project-chart{min-width:0}.project-chart__row{display:grid;grid-template-columns:108rpx 24rpx minmax(0,1fr);gap:6rpx;align-items:center;margin-top:26rpx;font-size:22rpx;line-height:1.6}.project-chart__track{height:20rpx;border-radius:5rpx;background:#eef0eb;overflow:hidden}.project-chart__track>view{height:100%;border-radius:5rpx;transition:width .35s ease}.acceptance-chart{min-width:0;display:flex;flex-direction:column;align-items:center;border-left:1rpx solid var(--zx-color-border)}.acceptance-chart .cockpit-title{font-size:27rpx}.acceptance-ring{position:relative;width:174rpx;height:174rpx;margin-top:22rpx;overflow:hidden;border-radius:50%;background:#ecefeb}.ring-layer{position:absolute;inset:0}.ring-layer--first{transform:rotate(180deg)}.ring-half{position:absolute;top:0;right:0;width:50%;height:100%;overflow:hidden}.ring-fill{position:absolute;top:0;left:-100%;width:100%;height:100%;border-radius:100% 0 0 100% / 50% 0 0 50%;background:var(--zx-color-primary);transform-origin:100% 50%;transition:transform .4s ease}.ring-center{position:absolute;inset:24rpx;display:flex;align-items:center;justify-content:center;flex-direction:column;gap:6rpx;border-radius:50%;background:#fff}.ring-center text:first-child{font-size:38rpx;font-weight:600;line-height:1.2}.ring-center text:last-child{font-size:20rpx;color:var(--zx-color-muted)}.cockpit-attention{padding-top:22rpx;border-top:1rpx solid var(--zx-color-border);color:var(--zx-color-warning);font-size:24rpx;line-height:1.6}.cockpit-attention--clear{color:var(--zx-color-muted)}.cockpit-empty{display:block;margin:20rpx 0;color:var(--zx-color-muted);font-size:24rpx}.cockpit-state{display:flex;min-height:150rpx;align-items:center;justify-content:center;gap:14rpx;color:var(--zx-color-muted);font-size:25rpx;line-height:1.6}.cockpit-state--error{align-items:flex-start;flex-direction:column;color:var(--zx-color-danger)}.cockpit-state button{height:70rpx;margin:0;padding:0 24rpx;border:0;border-radius:14rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:25rpx;line-height:70rpx}.cockpit-loader{width:24rpx;height:24rpx;border:3rpx solid var(--zx-color-border);border-top-color:var(--zx-color-primary);border-radius:50%;animation:cockpit-spin .8s linear infinite}.cockpit-state button::after{border:0}@keyframes cockpit-spin{to{transform:rotate(360deg)}}@media(prefers-reduced-motion:reduce){.cockpit-loader,.ring-fill,.fund-chart__track>view,.project-chart__track>view{animation:none;transition:none}}
</style>
