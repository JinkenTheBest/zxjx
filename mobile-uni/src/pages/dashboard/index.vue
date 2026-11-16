<script setup lang="ts">
import { computed, ref } from 'vue'
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'
import type { DashboardCostItem } from '@/api/dashboard'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import AppIcon from '@/components/AppIcon.vue'
import { availableRoutedBusinessEntries } from '@/domain/businessMenuCatalog'
import { normalizeLongId } from '@/domain/longId'
import { navigateTo } from '@/platform/navigation'
import { authState } from '@/stores/auth'
import { formatDate, formatNumber, progressPresentation } from '@/domain/businessDisplay'
import DashboardBars from './DashboardBars.vue'
import CompanyCostOverview from '@/components/CompanyCostOverview.vue'
import DashboardOverview from './DashboardOverview.vue'
const companyOverview = ref<InstanceType<typeof CompanyCostOverview>>()
const costDimension = ref<'type' | 'source'>('type')
import DashboardPanel from './DashboardPanel.vue'
import { useDashboard } from './useDashboard'
import { costLabel, displayMoney, sourceLabel, statusLabel, warningLabel, warningReason } from './dashboardPresentation'

const dashboard = useDashboard()
const { states, allowed, permissionError } = dashboard
const loading = computed(() => Object.values(states).some(state => state.status === 'loading'))
const summary = computed(() => states.summary.data)
const recentAcceptanceProjects = computed(() => (states.rank.data?.rankList ?? [])
  .map(project => ({ project, id: normalizeLongId(project.projectId) ?? '' }))
  .sort((a, b) => b.id.length - a.id.length || b.id.localeCompare(a.id))
  .slice(0, 3)
  .map(({ project }) => project))
const failedCount = computed(() => Object.values(states).filter(state => state.status === 'error').length)
const updatedAt = computed(() => Math.max(0, ...Object.values(states).map(state => state.updatedAt || 0)))
const dataStatus = computed(() => loading.value ? '正在更新经营数据' : failedCount.value ? `${failedCount.value} 项数据读取失败` : updatedAt.value ? '经营数据已就绪' : '等待读取经营数据')
const entries = computed(() => availableRoutedBusinessEntries(authState.menus, authState.permissions))
const entryFor = (route: string) => entries.value.find(entry => entry.route === route)
const quickRoutes = [
  { route: '/pages/projects/index', label: '项目台账', note: '查看项目与进度' },
  { route: '/pages/approvals/index', label: '待办审批', note: '处理待办业务' },
  { route: '/pages/applications/index?kind=cost', label: '费用申请', note: '登记项目费用' },
  { route: '/pages/applications/index?kind=material', label: '领料申请', note: '准备生产物料' },
  { route: '/pages/work-reports/index', label: '工作汇报', note: '记录现场进展' },
  { route: '/pages/contracts/index', label: '合同管理', note: '核对合同资料' }
]
const quickActions = computed(() => quickRoutes.flatMap(action => {
  const entry = entryFor(action.route)
  return entry ? [{ ...action, icon: entry.icon }] : []
}))
const actionError = ref('')
const showWarningRule = ref(false)
const openEntry = async (route: string, projectId?: string) => {
  actionError.value = ''
  if (!allowed.value || !entryFor(route)) { actionError.value = '业务页面打开失败：当前账号没有该入口权限'; return }
  const url = projectId && route === '/pages/projects/index' ? `/pages/projects/detail?id=${encodeURIComponent(projectId)}` : route
  try { await navigateTo(url) }
  catch { actionError.value = '业务页面打开失败，请重试' }
}
const statusRows = computed(() => states.status.data?.statusDistributionList.map(row => ({ label: statusLabel(row.status), value: row.count, valueLabel: `${formatNumber(row.count)} 个` })) || [])
const receiptRows = computed(() => states.receipt.data?.trendList.map(row => ({ label: formatDate(row.receiptDate), value: row.receiptAmount, valueLabel: displayMoney(row.receiptAmount), detail: `${formatNumber(row.receiptCount)} 笔回款` })) || [])
const costRows = (rows: DashboardCostItem[], source = false) => rows.map(row => ({ label: source ? sourceLabel(row.structureType) : costLabel(row.structureType), value: row.amount, valueLabel: displayMoney(row.amount), detail: `${formatNumber(row.ledgerCount)} 条成本记录` }))
const warningRows = computed(() => states.warning.data?.warningDistributionList?.map(row => ({ label: warningLabel(row.warningLevel), value: row.count, valueLabel: `${formatNumber(row.count)} 项` })) || [])
onShow(dashboard.show)
onHide(dashboard.hide)
onUnload(dashboard.dispose)
</script>

<template>
  <view class="dashboard-page">
    <PageHeader title="经营驾驶舱" eyebrow="经营总览" back>
      <button v-if="allowed" class="refresh" :disabled="loading" @click="dashboard.refresh(); companyOverview?.refresh()"><uni-icons type="refreshempty" :size="17" color="#276b5a" /><text>{{ loading ? '更新中' : '更新数据' }}</text></button>
    </PageHeader>
    <BusinessState v-if="!allowed" type="denied" title="暂无经营驾驶舱查看权限" :description="permissionError || '请联系管理员确认当前账号的经营驾驶舱权限。'" />
    <template v-else>
      <view class="data-banner" :class="{ 'data-banner--warning': failedCount }"><view class="data-banner__heading"><view class="data-dot" /><text>{{ dataStatus }}</text></view><text class="data-banner__time">{{ updatedAt ? `最近读取 ${formatDate(updatedAt, true)}` : '项目、回款与成本按当前账号可见范围汇总' }}</text><text v-if="failedCount" class="data-banner__note">未读取的数据可在对应卡片单独重试。</text></view>
      <view v-if="actionError" class="action-error">{{ actionError }}</view>
      <DashboardPanel title="经营概览" eyebrow="资金与业务总览" section-key="summary" :state="states.summary" bare @retry="dashboard.refresh('summary')">
        <DashboardOverview v-if="summary" :summary="summary" />
      </DashboardPanel>

      <CompanyCostOverview ref="companyOverview" compact />
      <view class="quick-panel"><view class="quick-heading"><text>快捷办理</text><text>按当前权限显示</text></view><view v-if="quickActions.length" class="quick-grid"><button v-for="action in quickActions" :key="action.route" class="quick-action" @click="openEntry(action.route)"><view class="quick-icon"><AppIcon :name="action.icon" /></view><view class="quick-copy"><text>{{ action.label }}</text><text>{{ action.note }}</text></view><uni-icons type="right" :size="14" color="#8a99a8" /></button></view><BusinessState v-else type="empty" title="暂无可办理的快捷事项" /></view>
      <DashboardPanel title="项目状态分布" eyebrow="项目数量" section-key="status" :state="states.status" @retry="dashboard.refresh('status')">
        <template #heading><text v-if="states.status.data" class="muted">共 {{ formatNumber(states.status.data.totalProjectCount) }} 个</text></template>
        <view v-if="statusRows.length" class="surface"><DashboardBars :rows="statusRows" /></view>
        <BusinessState v-else type="empty" title="暂无项目分布" />
      </DashboardPanel>

      <DashboardPanel title="验收进度" eyebrow="项目推进" section-key="rank" :state="states.rank" @retry="dashboard.refresh('rank')">
        <template #heading><button v-if="entryFor('/pages/projects/index')" class="section-link" @click="openEntry('/pages/projects/index')">查看项目台账 ›</button></template>
        <view v-if="recentAcceptanceProjects.length" class="record-list">
          <view v-for="(project, index) in recentAcceptanceProjects" :key="project.projectId" class="record">
            <view class="record__heading"><view class="project-name"><text class="rank-number">{{ index + 1 }}</text><text>{{ project.projectName || '项目名称未填写' }}</text></view><text class="status">{{ statusLabel(project.status) }}</text></view>
            <text v-if="project.projectCode" class="footnote">项目编号 {{ project.projectCode }}</text>
            <view class="progress-caption split"><text class="muted">验收进度</text><text>{{ progressPresentation(project.progressPercent).label }}</text></view>
            <view class="progress-track"><view class="progress-fill" :style="{ width: progressPresentation(project.progressPercent).width + '%' }" /></view>
            <text class="footnote">计划完成 {{ formatDate(project.planFinishDate) }}</text>
            <button v-if="entryFor('/pages/projects/index')" class="record-link" @click="openEntry('/pages/projects/index', project.projectId)">查看项目详情 <uni-icons type="right" :size="14" color="#276b5a" /></button>
          </view>
        </view>
        <BusinessState v-else type="empty" title="暂无项目进度" />
      </DashboardPanel>

      <DashboardPanel title="回款趋势" eyebrow="资金进展" section-key="receipt" :state="states.receipt" @retry="dashboard.refresh('receipt')">
        <template #heading><button v-if="entryFor('/pages/contracts/index')" class="section-link" @click="openEntry('/pages/contracts/index')">查看合同 ›</button></template>
        <view v-if="states.receipt.data" class="surface">
          <view class="section-summary"><view><text class="muted">期间回款金额</text><text class="total">{{ displayMoney(states.receipt.data.totalReceiptAmount) }}</text></view><text class="muted">{{ formatNumber(states.receipt.data.totalReceiptCount) }} 笔</text></view>
          <DashboardBars v-if="receiptRows.length" :rows="receiptRows" />
          <BusinessState v-else type="empty" title="该期间暂无回款" />
        </view>
      </DashboardPanel>

      <DashboardPanel title="项目支出分类" eyebrow="项目成本 · 不含公司支出" section-key="cost" :state="states.cost" @retry="dashboard.refresh('cost')">
        <template #heading><button v-if="entryFor('/pages/cost-ledger/index')" class="section-link" @click="openEntry('/pages/cost-ledger/index')">查看成本台账 ›</button></template>
        <view v-if="states.cost.data" class="surface">
          <view class="section-summary"><view><text class="muted">项目支出合计 · 不含公司成本</text><text class="total">{{ displayMoney(states.cost.data.totalCostAmount) }}</text></view><text class="muted">{{ formatNumber(states.cost.data.ledgerCount) }} 条记录</text></view>
          <view class="cost-dimensions"><button :class="{ selected: costDimension === 'type' }" @click="costDimension = 'type'">支出分类</button><button :class="{ selected: costDimension === 'source' }" @click="costDimension = 'source'">业务来源</button></view><template v-if="costDimension === 'type'">
          <DashboardBars v-if="states.cost.data.costTypeStructureList.length" :rows="costRows(states.cost.data.costTypeStructureList)" />
          <BusinessState v-else type="empty" title="暂无成本类型记录" />
          </template><view v-else-if="states.cost.data.sourceTypeStructureList" class="source-section">
            <text class="subheading">按业务来源</text><text class="footnote">与支出分类为同一批成本，金额不能重复相加。</text>
            <DashboardBars v-if="states.cost.data.sourceTypeStructureList.length" :rows="costRows(states.cost.data.sourceTypeStructureList, true)" />
            <BusinessState v-else type="empty" title="暂无成本来源记录" />
          </view>
          <BusinessState v-else type="empty" title="成本来源数据未提供" />
        </view>
      </DashboardPanel>

      <DashboardPanel title="物料预警" eyebrow="库存风险" section-key="warning" :state="states.warning" @retry="dashboard.refresh('warning')">
        <template #heading><button class="section-link" @click="showWarningRule = !showWarningRule">{{ showWarningRule ? '收起规则' : '预警规则' }} <uni-icons :type="showWarningRule ? 'top' : 'bottom'" :size="13" color="#72818e" /></button></template>
        <text v-if="showWarningRule" class="rule-note">安全库存为 0 时不启用预警。安全库存大于 0 时，可用库存 ≤ 安全库存 × 1.3 即预警。例如安全库存为 60，可用库存降到 78（含）即预警，低于 60 为库存不足，高于 78 解除预警。</text>
        <text class="warning-settings-hint">安全库存设置：电脑端经营驾驶舱 → 需要关注 → 设置安全库存。</text>
        <template v-if="states.warning.data">
          <view class="warning-overview"><text>共 {{ formatNumber(states.warning.data.totalWarningCount) }} 项</text><text>高 {{ formatNumber(states.warning.data.highWarningCount) }}</text><text>中 {{ formatNumber(states.warning.data.mediumWarningCount) }}</text><text>低 {{ formatNumber(states.warning.data.lowWarningCount) }}</text></view>
          <view v-if="warningRows.length" class="surface warning-distribution"><DashboardBars :rows="warningRows" /></view>
          <view v-if="states.warning.data.warningList.length" class="record-list">
            <view v-for="material in states.warning.data.warningList" :key="material.materialId" class="record record--warning">
              <view class="record__heading"><text class="record__name">{{ material.materialName || '存货名称未填写' }}</text><text class="warning-label">{{ warningLabel(material.warningLevel) }}</text></view>
              <view class="material-meta"><text>编码：{{ material.materialCode || '—' }}</text><text>规格：{{ material.specModel || '—' }}</text><text>单位：{{ material.unit || '—' }}</text></view>
              <view class="stock-values"><view><text class="muted">安全库存</text><text>{{ formatNumber(material.safeStock) }}</text></view><view><text class="muted">当前库存</text><text>{{ formatNumber(material.currentStock) }}</text></view><view><text class="muted">可用库存</text><text>{{ formatNumber(material.availableStock) }}</text></view><view><text class="muted">库存缺口</text><text>{{ formatNumber(material.stockGap) }}</text></view></view>
              <text class="warning-reason">{{ warningReason(material.warningReason) }}</text>
            </view>
          </view>
          <BusinessState v-else type="empty" title="暂无物料预警" />
        </template>
      </DashboardPanel>

      <DashboardPanel title="延期项目" eyebrow="交付风险" section-key="overdue" :state="states.overdue" @retry="dashboard.refresh('overdue')">
        <template #heading><text v-if="states.overdue.data" class="muted">{{ formatNumber(states.overdue.data.overdueCount) }} 个项目</text></template>
        <view v-if="states.overdue.data?.overdueProjectList.length" class="record-list">
          <view v-for="project in states.overdue.data.overdueProjectList" :key="project.projectId" class="record record--warning">
            <view class="record__heading"><text class="record__name">{{ project.projectName || '项目名称未填写' }}</text><text class="warning-label">延期 {{ formatNumber(project.overdueDays) }} 天</text></view>
            <text class="footnote">{{ project.projectCode || '未填写项目编号' }} · {{ statusLabel(project.status) }}</text>
            <view class="progress-caption split"><text class="muted">验收进度</text><text>{{ progressPresentation(project.progressPercent).label }}</text></view>
            <view class="progress-track"><view class="progress-fill" :style="{ width: progressPresentation(project.progressPercent).width + '%' }" /></view>
            <text class="footnote">计划完成 {{ formatDate(project.planFinishDate) }}</text>
            <button v-if="entryFor('/pages/projects/index')" class="record-link" @click="openEntry('/pages/projects/index', project.projectId)">查看项目详情 <uni-icons type="right" :size="14" color="#276b5a" /></button>
          </view>
        </view>
        <BusinessState v-else type="empty" title="暂无延期项目" />
      </DashboardPanel>
    </template>
  </view>
</template>

<style scoped>
.dashboard-page { min-height: 100vh; box-sizing: border-box; width: 100%; max-width: 520px; margin: 0 auto; padding: 16rpx 28rpx calc(48rpx + env(safe-area-inset-bottom)); color: var(--zx-color-title); background: var(--zx-color-canvas, #f5f7fa); }
.refresh { display: flex; align-items: center; gap: 10rpx; flex: none; margin: 0; padding: 0 18rpx; color: var(--zx-color-primary-dark); background: #fff; border: 1rpx solid #dce6e1; border-radius: 14rpx; font-size: 23rpx; line-height: 64rpx; white-space: nowrap; }
.dashboard-page button::after { border: 0; }
.dashboard-page button[disabled] { opacity: .55; }
.dashboard-page button:focus-visible { outline: 2px solid #338a73; outline-offset: 2px; }
.muted,.footnote { color: var(--zx-color-muted); font-size: 23rpx; line-height: 1.65; }
.data-banner { margin: 14rpx 0 30rpx; padding: 24rpx 26rpx; border-radius: 18rpx; background: #eaf2ef; border: 1rpx solid #dae8e1; }
.data-banner__heading { display: flex; align-items: center; gap: 12rpx; font-size: 25rpx; font-weight: 600; color: #276b5a; }
.data-dot { width: 12rpx; height: 12rpx; flex-shrink: 0; border-radius: 50%; background: #338a73; }
.data-banner__time,.data-banner__note { display: block; margin-top: 8rpx; color: var(--zx-color-muted); font-size: 21rpx; line-height: 1.6; }
.data-banner--warning { background: #fff7eb; border-color: #ecd9b5; }
.data-banner--warning .data-banner__heading { color: #986d2d; }
.data-banner--warning .data-dot { background: #c99228; }
.action-error { margin: 20rpx 0; padding: 20rpx; color: #b85249; background: #fff1ef; border-radius: 14rpx; font-size: 24rpx; line-height: 1.6; }
.footnote { display: block; margin-top: 14rpx; font-size: 21rpx; overflow-wrap: anywhere; }
.surface { min-width: 0; }
.record { background: #f7f9fb; border: 1rpx solid #e8edf2; border-radius: 18rpx; padding: 24rpx; min-width: 0; }
.record-list { display: flex; flex-direction: column; gap: 22rpx; }
.record__heading,.section-summary,.split { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 16rpx; align-items: baseline; }
.record__name,.project-name { font-weight: 600; line-height: 1.5; font-size: 27rpx; min-width: 0; overflow-wrap: anywhere; }
.project-name { display: flex; flex: 1; align-items: baseline; gap: 14rpx; }
.project-name>text:last-child { min-width: 0; }
.rank-number { flex-shrink: 0; color: #a6b3bd; font-weight: 500; font-variant-numeric: tabular-nums; }
.status { padding: 6rpx 12rpx; border-radius: 8rpx; background: #e9f2ed; color: var(--zx-color-primary-dark); font-size: 21rpx; }
.progress-caption { margin-top: 24rpx; font-size: 24rpx; }
.progress-track { height: 9rpx; background: #e9efe8; border-radius: 9rpx; overflow: hidden; margin-top: 12rpx; }
.progress-fill { height: 100%; border-radius: inherit; background: var(--zx-color-primary); }
.section-summary { padding: 0 0 24rpx; margin-bottom: 24rpx; border-bottom: 1rpx solid #edf1f5; }
.section-summary > view { min-width: 0; }
.total { display: block; margin-top: 8rpx; font-size: 36rpx; font-weight: 650; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.section-summary > .muted { flex-shrink: 0; }
.subheading { display: block; font-size: 24rpx; font-weight: 600; margin-bottom: 24rpx; }
.source-section { margin-top: 26rpx; }
.source-section .footnote { margin: -8rpx 0 24rpx; }
.warning-overview { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 16rpx; padding: 22rpx 24rpx; background: #fff7e9; border-radius: 14rpx; color: #8a642e; font-size: 23rpx; margin-bottom: 26rpx; }
.warning-distribution { margin-bottom: 22rpx; }
.record--warning { border-left: 5rpx solid #c59a53; }
.warning-label { padding: 6rpx 12rpx; border-radius: 8rpx; background: #fff1d7; color: #946f32; font-size: 21rpx; }
.stock-values { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 22rpx; margin-top: 26rpx; }
.stock-values > view { display: flex; flex-direction: column; gap: 8rpx; font-size: 26rpx; overflow-wrap: anywhere; }
.warning-reason { display: block; margin-top: 24rpx; color: #946f32; font-size: 23rpx; line-height: 1.65; }
.material-meta { display: flex; flex-direction: column; gap: 8rpx; margin-top: 20rpx; font-size: 21rpx; color: var(--zx-color-muted); line-height: 1.6; overflow-wrap: anywhere; }
.rule-note { display: block; margin-bottom: 24rpx; padding: 20rpx; border-radius: 12rpx; background: #f5f7fa; color: var(--zx-color-muted); font-size: 22rpx; line-height: 1.7; }
.warning-settings-hint { display: block; margin-bottom: 20rpx; color: var(--zx-color-muted); font-size: 22rpx; line-height: 1.6; }
.cost-dimensions{display:flex;gap:8rpx;padding:6rpx;margin:22rpx 0 28rpx;border-radius:14rpx;background:#f0f3f6}.cost-dimensions button{flex:1;min-width:0;margin:0;font-size:24rpx;line-height:64rpx;background:transparent;color:var(--zx-color-muted);border-radius:10rpx}.cost-dimensions button.selected{background:#fff;color:var(--zx-color-primary-dark);font-weight:600;box-shadow:0 2rpx 6rpx rgba(25,52,70,.06)}
.section-link,.record-link { display: flex; align-items: center; justify-content: center; gap: 8rpx; margin: 0; padding: 0; border: 0; background: transparent; color: #276b5a; font-size: 22rpx; line-height: 56rpx; }
.record-link { width: 100%; margin-top: 22rpx; padding-top: 12rpx; border-top: 1rpx solid #e1e8ef; justify-content: space-between; }
.quick-panel { padding: 28rpx; margin: 24rpx 0; border: 1rpx solid #e1e8ef; border-radius: 24rpx; background: #fff; }
.quick-heading { display: flex; align-items: baseline; justify-content: space-between; gap: 16rpx; margin-bottom: 22rpx; }
.quick-heading>text:first-child { font-size: 30rpx; font-weight: 600; }.quick-heading>text:last-child { color: var(--zx-color-muted); font-size: 21rpx; }
.quick-grid { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 16rpx; }
.quick-action { display: flex; align-items: center; gap: 12rpx; min-width: 0; margin: 0; padding: 20rpx 14rpx; text-align: left; line-height: 1.5; background: #f7f9fb; border: 1rpx solid #edf1f5; border-radius: 14rpx; }
.quick-icon { width: 34rpx; height: 34rpx; flex-shrink: 0; }.quick-copy { display: flex; flex: 1; min-width: 0; flex-direction: column; gap: 6rpx; }.quick-copy>text:first-child { font-size: 24rpx; font-weight: 600; color: var(--zx-color-title); }.quick-copy>text:last-child { font-size: 19rpx; color: var(--zx-color-muted); }
@media (max-width: 360px) { .quick-grid { grid-template-columns: minmax(0,1fr); } }
</style>
