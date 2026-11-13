<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import BottomNav from '@/components/BottomNav.vue'
import AcceptancePendingBadge from '@/components/AcceptancePendingBadge.vue'
import HomeDashboard from '@/components/HomeDashboard.vue'
import AppIcon from '@/components/AppIcon.vue'
import BusinessState from '@/components/BusinessState.vue'
import { getDashboardSummary, type DashboardSummary } from '@/api/dashboard'
import { getApprovalTodoTotal, getMyProcessTotal, getMyWorkReportTotal, getPendingHandoverTotal } from '@/api/workbench'
import { availableRoutedBusinessEntries, type RoutedBusinessEntry } from '@/domain/businessMenuCatalog'
import { decidePermission } from '@/platform/permissions'
import { requireSession } from '@/platform/pageAccess'
import { customNavigationPadding, navigateTo, resetTo } from '@/platform/navigation'
import { authState, refreshAuth } from '@/stores/auth'

type MetricState = { status: 'loading' | 'ready' | 'error'; total?: number; error?: string }
type DashboardState = { status: 'idle' | 'loading' | 'ready' | 'error'; summary?: DashboardSummary; error?: string }
const metrics = reactive<Record<'process' | 'report' | 'approval' | 'handover', MetricState>>({
  process: { status: 'loading' }, report: { status: 'loading' }, approval: { status: 'loading' }, handover: { status: 'loading' }
})
const dashboardState = reactive<DashboardState>({ status: 'idle' })
const pageError = ref('')
const navigationPadding = customNavigationPadding(28)
const now = new Date()
const greeting = now.getHours() < 12 ? '早上好' : now.getHours() < 18 ? '下午好' : '晚上好'
const today = `${now.getMonth() + 1}月${now.getDate()}日 星期${'日一二三四五六'[now.getDay()]}`
const entries = computed(() => availableRoutedBusinessEntries(authState.menus, authState.permissions))
const quickEntries = computed(() => entries.value.slice(0, 6))
const canViewDashboard = computed(() => authState.permissions.includes('*:*:*')
  || authState.permissions.includes('project:dashboard:query'))

const loadMetric = async (key: keyof typeof metrics, permission: string, loader: () => Promise<{ total: number }>) => {
  if (decidePermission(permission) !== 'allowed') return
  metrics[key] = { status: 'loading' }
  try {
    const result = await loader()
    if (!Number.isSafeInteger(result.total) || result.total < 0) throw new Error('服务返回的数量无效')
    metrics[key] = { status: 'ready', total: result.total }
  } catch (error) {
    metrics[key] = { status: 'error', error: error instanceof Error ? error.message : '统计读取：读取失败，请重试' }
  }
}

const loadDashboard = async () => {
  if (!canViewDashboard.value || dashboardState.status === 'loading') return
  dashboardState.status = 'loading'
  dashboardState.error = undefined
  try {
    dashboardState.summary = await getDashboardSummary()
    dashboardState.status = 'ready'
  } catch (error) {
    dashboardState.status = 'error'
    dashboardState.error = error instanceof Error ? error.message : '经营驾驶舱摘要：读取失败，请重试'
  }
}

const load = async () => {
  if (!await requireSession()) return
  pageError.value = ''
  try {
    if (!authState.ready) await refreshAuth()
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '权限读取：读取失败，请重试'
    return
  }
  await Promise.all([
    loadMetric('process', 'project:process-task:query', getMyProcessTotal),
    loadMetric('report', 'project:work-report:query', getMyWorkReportTotal),
    loadMetric('approval', 'project:approval:query', getApprovalTodoTotal),
    loadMetric('handover', 'project:process-handover:query', getPendingHandoverTotal),
    loadDashboard()
  ])
}

const metricText = (metric: MetricState) => metric.status === 'loading' ? '读取中…' : metric.status === 'error' ? '读取失败' : String(metric.total ?? 0)
const openEntry = async (entry: RoutedBusinessEntry) => navigateTo(entry.route)
const openApprovals = async () => {
  try { await navigateTo('/pages/approvals/index') }
  catch { uni.showToast({ title: '待办审批：页面打开失败，请重试', icon: 'none', duration: 2000 }) }
}

onShow(load)
</script>

<template>
  <view class="app-page home-page" :style="navigationPadding">
    <view class="zx-page-shell">
      <view class="home-hero zx-motion">
        <view class="home-hero__content"><text class="home-hero__date">{{ today }}</text><text class="home-hero__title">{{ greeting }}，现场工作台</text><text class="home-hero__desc">聚焦今天的工序推进、业务申请与待办审批。</text></view>
        <button class="profile-button zx-pressable" @click="resetTo('/pages/profile/index')"><view class="profile-button__icon"><AppIcon name="profile" /></view><text>个人中心</text></button>
      </view>
      <BusinessState v-if="pageError" type="error" title="工作台加载失败" :description="pageError" />
      <template v-else>
        <view class="section-title home-section home-section--overview zx-motion"><view><view class="section-title__mark"></view><text class="section-title__main">今日概览</text></view><text>实时业务数据</text></view>
        <view class="metrics-grid home-section home-section--overview zx-motion">
          <view v-if="decidePermission('project:process-task:query') === 'allowed'" class="metric-card zx-card zx-pressable" role="button" aria-label="查看当前工序" @click="navigateTo('/pages/my-processes/index')"><view class="metric-card__icon"><AppIcon name="task" /></view><view class="metric-card__copy"><text class="metric-card__value" :class="{ 'metric-card__value--error': metrics.process.status === 'error' }">{{ metricText(metrics.process) }}</text><text class="metric-card__label">当前工序</text></view></view>
          <view v-if="decidePermission('project:work-report:query') === 'allowed'" class="metric-card zx-card"><view class="metric-card__icon"><AppIcon name="report" /></view><view class="metric-card__copy"><text class="metric-card__value" :class="{ 'metric-card__value--error': metrics.report.status === 'error' }">{{ metricText(metrics.report) }}</text><text class="metric-card__label">报工记录</text></view></view>
          <button v-if="decidePermission('project:approval:query') === 'allowed'" class="metric-card metric-card--link zx-card zx-pressable" aria-label="查看待办审批列表" @click="openApprovals"><view class="metric-card__icon"><AppIcon name="approval" /></view><view class="metric-card__copy"><text class="metric-card__value" :class="{ 'metric-card__value--error': metrics.approval.status === 'error' }">{{ metricText(metrics.approval) }}</text><text class="metric-card__label">待办审批</text></view><text class="metric-card__arrow">›</text></button>
          <view v-if="decidePermission('project:process-handover:query') === 'allowed' && (metrics.handover.status !== 'ready' || (metrics.handover.total || 0) > 0)" class="metric-card zx-card zx-pressable" role="button" aria-label="查看待审核交接" @click="navigateTo('/pages/handovers/index')"><view class="metric-card__icon"><AppIcon name="handover" /></view><view class="metric-card__copy"><text class="metric-card__value" :class="{ 'metric-card__value--error': metrics.handover.status === 'error' }">{{ metricText(metrics.handover) }}</text><text class="metric-card__label">待审核交接</text></view></view>
        </view>
        <view v-if="canViewDashboard" class="dashboard-wrap home-section home-section--dashboard zx-motion">
          <view class="section-title dashboard-heading"><view><view class="section-title__mark section-title__mark--gold"></view><text class="section-title__main">经营驾驶舱</text></view><text>同一经营口径</text></view>
          <HomeDashboard :status="dashboardState.status" :summary="dashboardState.summary" :error="dashboardState.error" @retry="loadDashboard" />
        </view>
        <view class="section-title home-section home-section--entries zx-motion"><view><view class="section-title__mark"></view><text class="section-title__main">常用操作</text></view><button class="zx-pressable" @click="resetTo('/pages/features/index')">全部功能 <text>›</text></button></view>
        <view v-if="quickEntries.length" class="entry-grid home-section home-section--entries zx-motion">
          <button v-for="entry in quickEntries" :key="entry.component" class="entry-card zx-card zx-pressable" @click="openEntry(entry)"><view class="entry-card__icon"><AppIcon :name="entry.icon" /></view><text class="entry-card__title">{{ entry.title }}</text><text class="entry-card__arrow">›</text><AcceptancePendingBadge v-if="entry.component === 'project/quality/acceptanceapplication/index'" /></button>
        </view>
        <BusinessState v-else type="empty" title="暂无可用功能" description="当前账号没有已授权的移动业务入口。" />
      </template>
      <view class="page-bottom-space"></view>
    </view>
    <BottomNav active="home" />
  </view>
</template>

<style scoped lang="scss">
.metric-card--link{width:100%;margin:0;border:0;text-align:left;line-height:normal}.metric-card--link::after{border:0}.metric-card__arrow{margin-left:auto;color:var(--zx-color-muted);font-size:32rpx}
.app-page{min-height:100vh;padding:calc(env(safe-area-inset-top) + 28rpx) 28rpx 0;background:radial-gradient(circle at 85% 0,rgba(19,138,114,.09),transparent 28%),var(--zx-color-canvas)}
.home-hero{position:relative;display:flex;overflow:hidden;align-items:flex-start;gap:20rpx;padding:34rpx;border:1rpx solid rgba(19,138,114,.12);border-radius:30rpx;background:linear-gradient(135deg,#fff 0%,#f0faf7 100%);box-shadow:var(--zx-shadow-card)}
.home-hero::after{position:absolute;right:-48rpx;bottom:-78rpx;width:220rpx;height:220rpx;border:30rpx solid rgba(19,138,114,.06);border-radius:50%;content:''}.home-hero__content{position:relative;z-index:1;display:flex;min-width:0;flex:1;flex-direction:column}.home-hero__date{width:max-content;padding:7rpx 14rpx;border-radius:99rpx;background:var(--zx-color-warning-soft);color:var(--zx-color-warning);font-size:20rpx;font-weight:700}.home-hero__title{margin-top:15rpx;color:var(--zx-color-title);font-size:38rpx;font-weight:900;letter-spacing:-1rpx}.home-hero__desc{margin-top:10rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.55}.profile-button{position:relative;z-index:1;display:flex;height:64rpx;align-items:center;gap:8rpx;margin:0;padding:0 18rpx;border:1rpx solid rgba(19,138,114,.2);border-radius:18rpx;background:rgba(255,255,255,.82);color:var(--zx-color-primary-dark);font-size:21rpx;line-height:62rpx}.profile-button__icon{width:27rpx;height:27rpx}
.section-title{display:flex;align-items:center;justify-content:space-between;margin:38rpx 2rpx 20rpx;color:var(--zx-color-muted);font-size:21rpx}.section-title>view{display:flex;align-items:center;gap:12rpx}.section-title__mark{width:7rpx;height:28rpx;border-radius:99rpx;background:linear-gradient(180deg,var(--zx-color-primary),#4bbba3)}.section-title__main{color:var(--zx-color-title);font-size:31rpx;font-weight:900}.section-title button{height:54rpx;margin:0;padding:0 16rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:rgba(255,255,255,.86);color:var(--zx-color-primary-dark);font-size:21rpx;line-height:52rpx}.section-title button text{margin-left:4rpx;font-size:27rpx}
.metrics-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16rpx}.metric-card{display:flex;min-width:0;align-items:center;gap:18rpx;padding:22rpx}.metric-card__icon,.entry-card__icon{display:flex;width:62rpx;height:62rpx;box-sizing:border-box;align-items:center;justify-content:center;flex:0 0 auto;padding:12rpx;border-radius:19rpx;background:linear-gradient(145deg,var(--zx-color-primary-soft),#dff3ee)}.metric-card__copy{display:flex;min-width:0;flex-direction:column}.metric-card__value{max-width:100%;overflow:hidden;color:var(--zx-color-title);font-size:31rpx;font-weight:900;line-height:1.1;text-overflow:ellipsis;white-space:nowrap}.metric-card__value--error{color:var(--zx-color-danger);font-size:19rpx}.metric-card__label{margin-top:7rpx;color:var(--zx-color-muted);font-size:20rpx}.entry-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16rpx}.entry-card{display:flex;min-height:98rpx;align-items:center;gap:16rpx;margin:0;padding:18rpx 20rpx;text-align:left}.entry-card__title{min-width:0;flex:1;overflow:hidden;color:var(--zx-color-title);font-size:22rpx;font-weight:750;text-overflow:ellipsis;white-space:nowrap}.entry-card__arrow{color:#9aabba;font-size:32rpx;font-weight:400}.page-bottom-space{height:calc(132rpx + env(safe-area-inset-bottom))}
.dashboard-heading{margin-top:38rpx}.section-title__mark--gold{background:linear-gradient(180deg,#f2ba56,#c97b12)}.home-section{animation:home-section-rise 420ms ease-out both}.home-section--overview{animation-delay:60ms}.home-section--dashboard{animation-delay:120ms}.home-section--entries{animation-delay:180ms}
@media(max-width:359px){.profile-button text{display:none}.profile-button{width:64rpx;justify-content:center;padding:0}.metrics-grid,.entry-grid{grid-template-columns:1fr}}
@keyframes home-section-rise{from{opacity:0;transform:translateY(18rpx)}to{opacity:1;transform:translateY(0)}}

</style>

<style scoped>.entry-card{position:relative}</style>
