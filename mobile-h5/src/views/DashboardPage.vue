<template>
  <main class="page page-with-nav dashboard-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="经营驾驶舱" class="luxury-nav" @click-left="goBack(router)" />

    <header class="dashboard-hero">
      <div>
        <span class="hero-kicker">BUSINESS OVERVIEW</span>
        <h1>经营驾驶舱</h1>
        <p>项目、回款、成本、库存与交付风险使用 PC 端同一数据口径。</p>
      </div>
      <button type="button" :disabled="loading" :aria-busy="loading" @click="loadDashboard">
        <van-icon name="replay" aria-hidden="true" />
        {{ loading ? '更新中' : '刷新' }}
      </button>
      <div class="hero-meta">
        <span>{{ failedSections.length ? `有 ${failedSections.length} 项读取失败` : '经营数据已就绪' }}</span>
        <time>{{ lastUpdated || '等待首次更新' }}</time>
      </div>
    </header>

    <section v-if="failedSections.length" class="error-banner" role="alert">
      <div><strong>部分数据读取失败</strong><p>{{ failedSections.join('、') }}</p></div>
      <button type="button" :disabled="loading" @click="loadDashboard">重新加载</button>
    </section>

    <van-loading v-if="loading && !hasDashboardData" class="page-loading" color="var(--ui-blue-600)" vertical>
      读取经营数据
    </van-loading>

    <template v-else>
      <section class="dashboard-section" aria-labelledby="dashboard-summary-title">
        <div class="section-heading">
          <div><span>经营概览</span><h2 id="dashboard-summary-title">核心指标</h2></div>
          <small>实时汇总</small>
        </div>
        <div v-if="summary" class="metric-grid">
          <article v-for="metric in metrics" :key="metric.label" class="metric-card" :data-tone="metric.tone">
            <span>{{ metric.label }}</span>
            <strong>{{ metric.value }}</strong>
            <small>{{ metric.note }}</small>
          </article>
        </div>
        <van-empty v-else image-size="64" description="暂无经营概览" />
      </section>

      <section class="dashboard-section" aria-labelledby="dashboard-project-title">
        <div class="section-heading">
          <div><span>项目全景</span><h2 id="dashboard-project-title">状态与验收进度</h2></div>
          <small>{{ toInteger(projectStatus?.totalProjectCount) }} 个项目</small>
        </div>
        <div class="status-list">
          <div v-for="item in projectStatus?.statusDistributionList || []" :key="item.status" class="bar-row">
            <div><span>{{ statusLabel(item.status) }}</span><strong>{{ toInteger(item.count) }}</strong></div>
            <div class="bar-track"><i :style="{ width: percentageOf(item.count, projectStatus?.totalProjectCount) }"></i></div>
          </div>
        </div>
        <van-empty v-if="!(projectStatus?.statusDistributionList || []).length" image-size="64" description="暂无项目状态数据" />

        <div class="project-list">
          <article v-for="item in displayedRank" :key="String(item.projectId)" class="project-card">
            <div class="project-heading">
              <div><strong>{{ item.projectName || '项目名称不可用' }}</strong><span>{{ item.projectCode || '项目编号不可用' }}</span></div>
              <em>{{ statusLabel(item.status) }}</em>
            </div>
            <div class="progress-heading"><span>验收进度</span><strong>{{ formatPercent(item.progressPercent) }}</strong></div>
            <div class="progress-track"><i :style="{ width: progressWidth(item.progressPercent) }"></i></div>
            <small v-if="item.planFinishDate">计划完成 {{ item.planFinishDate }}</small>
          </article>
        </div>
        <van-empty v-if="!displayedRank.length" image-size="64" description="暂无项目进度数据" />
      </section>

      <section class="dashboard-section" aria-labelledby="dashboard-finance-title">
        <div class="section-heading">
          <div><span>资金与成本</span><h2 id="dashboard-finance-title">回款趋势与成本构成</h2></div>
          <small>{{ toInteger(receipt?.totalReceiptCount) }} 笔回款</small>
        </div>
        <div class="finance-summary">
          <div><span>累计回款</span><strong>{{ formatMoney(receipt?.totalReceiptAmount) }}</strong></div>
          <div><span>累计成本</span><strong>{{ formatMoney(cost?.totalCostAmount) }}</strong></div>
        </div>
        <div class="subsection-title">近期回款</div>
        <div class="compact-list">
          <div v-for="item in displayedReceipts" :key="item.receiptDate" class="compact-row">
            <span>{{ item.receiptDate }}</span><strong>{{ formatMoney(item.receiptAmount) }}</strong><small>{{ toInteger(item.receiptCount) }} 笔</small>
          </div>
        </div>
        <van-empty v-if="!displayedReceipts.length" image-size="56" description="暂无回款记录" />
        <div class="subsection-title">成本构成</div>
        <div class="cost-list">
          <div v-for="item in cost?.costTypeStructureList || []" :key="item.structureType" class="bar-row">
            <div><span>{{ costTypeLabel(item.structureType) }}</span><strong>{{ formatMoney(item.amount) }}</strong></div>
            <div class="bar-track bar-track--gold"><i :style="{ width: percentageOf(item.amount, cost?.totalCostAmount) }"></i></div>
          </div>
        </div>
        <van-empty v-if="!(cost?.costTypeStructureList || []).length" image-size="56" description="暂无成本数据" />
      </section>

      <section class="dashboard-section" aria-labelledby="dashboard-risk-title">
        <div class="section-heading">
          <div><span>风险提醒</span><h2 id="dashboard-risk-title">库存与延期</h2></div>
          <small>{{ toInteger(warning?.totalWarningCount) + toInteger(overdue?.overdueCount) }} 条</small>
        </div>
        <div class="risk-list">
          <article v-for="item in displayedWarnings" :key="String(item.materialId)" class="risk-row" :data-level="item.warningLevel">
            <van-icon name="warning-o" aria-hidden="true" />
            <div><strong>{{ item.materialName || '物料名称不可用' }}</strong><p>{{ item.materialCode || '物料编码不可用' }} · {{ warningLabel(item.warningLevel) }}</p></div>
            <span>缺口 {{ formatQuantity(item.stockGap, item.unit) }}</span>
          </article>
          <article v-for="item in displayedOverdue" :key="`overdue-${String(item.projectId)}`" class="risk-row" data-level="high">
            <van-icon name="clock-o" aria-hidden="true" />
            <div><strong>{{ item.projectName || '项目名称不可用' }}</strong><p>{{ item.projectCode || '项目编号不可用' }} · {{ formatPercent(item.progressPercent) }}</p></div>
            <span>延期 {{ toInteger(item.overdueDays) }} 天</span>
          </article>
        </div>
        <van-empty v-if="!displayedWarnings.length && !displayedOverdue.length" image-size="64" description="当前没有库存或延期提醒" />
      </section>
    </template>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber, formatGroupedDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import {
  getDashboardCostStructure,
  getDashboardOverdueProjects,
  getDashboardProjectRank,
  getDashboardProjectStatus,
  getDashboardReceiptTrend,
  getDashboardSummary,
  getDashboardWarningList,
  type CostStructureResult,
  type DashboardNumber,
  type DashboardSummary,
  type OverdueResult,
  type ProjectRankResult,
  type ProjectStatusResult,
  type ReceiptTrendResult,
  type WarningResult
} from '@/api/mobileDashboard'

const router = useRouter()
const loading = ref(false)
const failedSections = ref<string[]>([])
const lastUpdated = ref('')
const summary = ref<DashboardSummary>()
const projectStatus = ref<ProjectStatusResult>()
const projectRank = ref<ProjectRankResult>()
const receipt = ref<ReceiptTrendResult>()
const warning = ref<WarningResult>()
const overdue = ref<OverdueResult>()
const cost = ref<CostStructureResult>()

const toNumber = (value: DashboardNumber) => {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}
const toInteger = (value: DashboardNumber) => Math.round(toNumber(value))
const formatPercent = (value: DashboardNumber) => `${formatDisplayNumber(value ?? 0)}%`
const formatRatePercent = (value: DashboardNumber) => `${formatDisplayNumber(value ?? 0, '0', 2)}%`
const progressWidth = (value: DashboardNumber) => `${Math.min(100, Math.max(0, toNumber(value)))}%`
const percentageOf = (value: DashboardNumber, total: DashboardNumber) => {
  const totalNumber = toNumber(total)
  return totalNumber > 0 ? `${Math.min(100, Math.max(0, toNumber(value) / totalNumber * 100))}%` : '0%'
}
const formatMoney = (value: DashboardNumber) => `¥${formatGroupedDisplayNumber(value ?? 0)}`
const formatQuantity = (value: DashboardNumber, unit?: string) => `${formatDisplayNumber(value ?? 0)}${unit ? ` ${unit}` : ''}`

const statusLabel = (status?: string) => ({
  draft: '草稿', opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认',
  pending_dispatch: '待分派', dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收',
  reworking: '返修中', pending_inbound: '待入库', partial_inbound: '部分入库', pending_outbound: '待发货',
  partial_outbound: '部分发货', delivered: '已发货', warranty: '售后/质保中', voided: '已作废',
  pending: '待审批', approved: '已通过', in_progress: '进行中', completed: '已完成', finished: '已完成',
  suspended: '已暂停', cancelled: '已取消', rejected: '已退回'
}[status || ''] || status || '未知状态')
const warningLabel = (level?: string) => ({ high: '紧急', medium: '预警', low: '提醒' }[level || ''] || '提醒')
const costTypeLabel = (type?: string) => ({
  purchase: '采购成本', material: '材料成本', labor: '人工成本', outsourcing: '外协成本', expense: '费用', rework: '返工成本',
  service: '服务', loss: '损耗', adjustment: '调整', outsourcing_service: '外协服务费',
  outsourcing_loss: '外协损耗', outsourcing_adjustment: '外协调整', other: '其他成本'
}[type || ''] || type || '其他成本')

const metrics = computed(() => summary.value ? [
  { label: '项目总数', value: toInteger(summary.value.projectCount), note: `推进中 ${toInteger(summary.value.inProgressProjectCount)} · 已完成 ${toInteger(summary.value.finishedProjectCount)}`, tone: 'blue' },
  { label: '流程任务', value: toInteger(summary.value.processTaskCount), note: `处理中 ${toInteger(summary.value.inProgressProcessTaskCount)} 项`, tone: 'gold' },
  { label: '合同总额', value: formatMoney(summary.value.totalContractAmount), note: `待收 ${formatMoney(summary.value.unreceivedAmount)}`, tone: 'gold' },
  { label: '累计回款', value: formatMoney(summary.value.totalReceivedAmount), note: '已确认到账金额', tone: 'green' },
  { label: '累计成本', value: formatMoney(summary.value.totalCostAmount), note: '全部项目成本合计', tone: 'red' },
  { label: '回款利润', value: formatMoney(summary.value.totalProfitAmount), note: `已收金额减总成本 · 平均利润率 ${formatRatePercent(summary.value.averageProfitRate)}`, tone: 'blue' },
  { label: '待办审批', value: toInteger(summary.value.todoApprovalCount), note: `今日汇报 ${toInteger(summary.value.todayWorkReportCount)} 份`, tone: 'gold' },
  { label: '延期项目', value: toInteger(summary.value.overdueProjectCount), note: `平均验收进度 ${formatPercent(summary.value.averageProgressPercent)}`, tone: 'red' }
] : [])
const displayedRank = computed(() => (projectRank.value?.rankList || []).slice(0, 6))
const displayedReceipts = computed(() => (receipt.value?.trendList || []).slice(-6).reverse())
const displayedWarnings = computed(() => (warning.value?.warningList || []).slice(0, 4))
const displayedOverdue = computed(() => (overdue.value?.overdueProjectList || []).slice(0, 4))
const hasDashboardData = computed(() => Boolean(summary.value || projectStatus.value || projectRank.value || receipt.value || warning.value || overdue.value || cost.value))

const applyResult = <T>(result: PromiseSettledResult<T>, label: string, assign: (value: T) => void) => {
  if (result.status === 'fulfilled') assign(result.value)
  else failedSections.value.push(label)
}

const loadDashboard = async () => {
  if (loading.value) return
  loading.value = true
  failedSections.value = []
  try {
    const results = await Promise.allSettled([
      getDashboardSummary(), getDashboardProjectStatus(), getDashboardProjectRank(),
      getDashboardReceiptTrend(), getDashboardWarningList(), getDashboardOverdueProjects(),
      getDashboardCostStructure()
    ] as const)
    applyResult(results[0], '经营概览', (value) => { summary.value = value })
    applyResult(results[1], '项目状态', (value) => { projectStatus.value = value })
    applyResult(results[2], '验收进度', (value) => { projectRank.value = value })
    applyResult(results[3], '回款趋势', (value) => { receipt.value = value })
    applyResult(results[4], '库存提醒', (value) => { warning.value = value })
    applyResult(results[5], '延期提醒', (value) => { overdue.value = value })
    applyResult(results[6], '成本构成', (value) => { cost.value = value })
    lastUpdated.value = new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit' }).format(new Date())
  } finally {
    loading.value = false
  }
}

onMounted(loadDashboard)
</script>

<style scoped>
.dashboard-page { max-width: 520px; width: 100%; box-sizing: border-box; margin-left: auto; margin-right: auto; padding-left: 18px; padding-right: 18px; background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%); }
.dashboard-hero { position: relative; overflow: hidden; padding: 18px 16px 15px; color: var(--ui-text); border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }
.dashboard-hero::after { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%)); content: ""; }
.hero-kicker { color: var(--ui-gold-700); font-size: 10px; font-weight: 800; letter-spacing: .12em; }
.dashboard-hero h1 { margin: 7px 0 0; font-size: 27px; }
.dashboard-hero p { max-width: 270px; margin: 8px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.55; }
.dashboard-hero > button { display: flex; min-height: 44px; align-items: center; gap: 6px; margin-top: 14px; padding: 0 13px; border: 1px solid var(--ui-blue-600); border-radius: var(--ui-radius-sm); color: white; background: var(--ui-blue-600); font: inherit; }
.hero-meta { position: relative; z-index: 1; display: flex; justify-content: space-between; margin-top: 18px; padding-top: 12px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 11px; }
.error-banner { display: flex; justify-content: space-between; gap: 12px; margin-top: 12px; padding: 13px 14px; border: 1px solid rgb(227 73 73 / 24%); border-radius: 14px; color: var(--ui-danger); background: #fff7f7; }
.error-banner p { margin: 4px 0 0; font-size: 12px; }
.error-banner button { min-width: 88px; border: 0; border-radius: 10px; color: #fff; background: var(--ui-danger); font: inherit; }
.page-loading { margin-top: 72px; }
.dashboard-section { margin-top: 14px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.section-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; margin-bottom: 13px; }
.section-heading span { color: var(--ui-gold-700); font-size: 10px; font-weight: 800; letter-spacing: .1em; }
.section-heading h2 { margin: 4px 0 0; color: var(--ui-navy-950); font-size: 18px; }
.section-heading small { color: var(--ui-text-secondary); font-size: 11px; }
.metric-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; }
.metric-card { min-width: 0; padding: 13px; border: 1px solid rgb(40 120 232 / 12%); border-radius: 14px; background: #f8fbff; }
.metric-card > span { color: var(--ui-text-secondary); font-size: 11px; }
.metric-card > strong { display: block; margin-top: 7px; overflow-wrap: anywhere; color: var(--ui-navy-950); font-family: var(--ui-font-number); font-size: 20px; }
.metric-card > small { display: block; margin-top: 5px; color: var(--ui-text-secondary); font-size: 10px; line-height: 1.4; }
.metric-card[data-tone='gold'] { border-color: rgb(200 138 36 / 18%); background: #fffaf0; }
.metric-card[data-tone='green'] { border-color: rgb(31 157 106 / 16%); background: #f3fbf7; }
.metric-card[data-tone='red'] { border-color: rgb(227 73 73 / 14%); background: #fff7f7; }
.status-list, .cost-list { display: grid; gap: 11px; }
.bar-row > div:first-child { display: flex; justify-content: space-between; gap: 12px; color: var(--ui-text-secondary); font-size: 12px; }
.bar-row strong { color: var(--ui-navy-950); }
.bar-track, .progress-track { height: 6px; margin-top: 6px; overflow: hidden; border-radius: 999px; background: #e8eef6; }
.bar-track i, .progress-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--ui-blue-600), var(--ui-blue-500)); }
.bar-track--gold i { background: linear-gradient(90deg, var(--ui-gold-700), var(--ui-gold-400)); }
.project-list { display: grid; gap: 9px; margin-top: 14px; }
.project-card { padding: 13px; border-radius: 14px; background: #f7faff; }
.project-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.project-heading div { min-width: 0; }
.project-heading strong, .project-heading span { display: block; overflow-wrap: anywhere; }
.project-heading strong { color: var(--ui-navy-950); font-size: 14px; }
.project-heading span, .project-card > small { margin-top: 4px; color: var(--ui-text-secondary); font-size: 10px; }
.project-heading em { flex: 0 0 auto; padding: 3px 8px; border-radius: 999px; color: var(--ui-blue-600); background: rgb(40 120 232 / 9%); font-size: 10px; font-style: normal; }
.progress-heading { display: flex; justify-content: space-between; margin-top: 12px; color: var(--ui-text-secondary); font-size: 11px; }
.progress-heading strong { color: var(--ui-navy-950); }
.finance-summary { display: grid; grid-template-columns: 1fr 1fr; gap: 9px; }
.finance-summary div { padding: 12px; border-radius: 13px; background: #f7faff; }
.finance-summary span, .finance-summary strong { display: block; }
.finance-summary span { color: var(--ui-text-secondary); font-size: 11px; }
.finance-summary strong { margin-top: 6px; color: var(--ui-navy-950); font-family: var(--ui-font-number); font-size: 16px; overflow-wrap: anywhere; }
.subsection-title { margin: 16px 0 8px; color: var(--ui-navy-950); font-size: 13px; font-weight: 800; }
.compact-list { display: grid; gap: 1px; overflow: hidden; border-radius: 12px; background: var(--ui-border); }
.compact-row { display: grid; grid-template-columns: 1fr auto auto; gap: 9px; padding: 10px 11px; background: #fff; color: var(--ui-text-secondary); font-size: 11px; }
.compact-row strong { color: var(--ui-navy-950); }
.risk-list { display: grid; gap: 8px; }
.risk-row { display: grid; grid-template-columns: 30px minmax(0, 1fr) auto; align-items: center; gap: 9px; padding: 11px; border-radius: 13px; background: #fff8ec; }
.risk-row > .van-icon { display: grid; width: 30px; height: 30px; place-items: center; border-radius: 50%; color: var(--ui-warning); background: #fff; font-size: 17px; }
.risk-row div { min-width: 0; }
.risk-row strong, .risk-row p { overflow-wrap: anywhere; }
.risk-row strong { color: var(--ui-navy-950); font-size: 12px; }
.risk-row p { margin: 3px 0 0; color: var(--ui-text-secondary); font-size: 10px; }
.risk-row > span { color: var(--ui-warning); font-size: 10px; font-weight: 700; }
.risk-row[data-level='high'] { background: #fff3f3; }
.risk-row[data-level='high'] > .van-icon, .risk-row[data-level='high'] > span { color: var(--ui-danger); }
@media (max-width: 359px) { .dashboard-hero > button { position: static; margin-top: 14px; } .metric-grid, .finance-summary { grid-template-columns: 1fr; } }
</style>
