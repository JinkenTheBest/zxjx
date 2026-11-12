<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import type {
  CostStructureResult,
  DashboardSummary,
  OverdueResult,
  ProjectRankResult,
  ProjectStatusResult,
  ReceiptTrendResult,
  WarningResult
} from '@/api/project/dashboard'
import { ProjectDashboardApi } from '@/api/project/dashboard'
import { useUserStore } from '@/store/modules/user'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import DashboardPanel from './components/DashboardPanel.vue'
import InventoryWarningRuleHint from '@/views/project/shared/InventoryWarningRuleHint.vue'
import MetricCard from './components/MetricCard.vue'
import CompanyCostOverview from '../companyCost/CompanyCostOverview.vue'
const companyOverview = ref<InstanceType<typeof CompanyCostOverview>>()
import { createCostOptions, createReceiptOptions, createStatusOptions } from './chartOptions'
import {
  formatMoney,
  formatPercent,
  getStatusLabel,
  getWarningLabel,
  toNumber
} from './dashboardFormat.mjs'

defineOptions({ name: 'ProjectDashboard' })

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const failedSections = ref<string[]>([])
const lastUpdated = ref('')
const summary = ref<DashboardSummary>()
const summaryLoading = ref(false)
const summaryError = ref(false)
const status = ref<ProjectStatusResult>()
const rank = ref<ProjectRankResult>()
const receipt = ref<ReceiptTrendResult>()
const warning = ref<WarningResult>()
const overdue = ref<OverdueResult>()
const cost = ref<CostStructureResult>()

const permissions = computed(() => userStore.getPermissions)
const can = (permission: string) =>
  userStore.getRoles.includes('super_admin') || permissions.value.has('*:*:*') || permissions.value.has(permission)
const canSetSafeStock = computed(() => can('project:material:update') && router.hasRoute('ProjectMaterial'))

const quickActions = computed(() =>
  [
    { label: '查看项目台账', note: '掌握项目基本情况', icon: 'ep:folder-opened', path: '/project/base', permission: 'project:base:query' },
    { label: '处理待办审批', note: '查看需要您处理的业务审批', icon: 'ep:finished', path: '/project/approval', permission: 'project:approval:query' },
    { label: '提交费用申请', note: '登记项目相关费用', icon: 'ep:money', path: '/project/cost-apply', permission: 'project:cost-apply:query' },
    { label: '发起领料申请', note: '准备生产所需物料', icon: 'ep:box', path: '/project/material-requisition', permission: 'project:material-requisition:query' },
    { label: '填写工作汇报', note: '记录今日项目进展', icon: 'ep:edit-pen', path: '/project/work-report', permission: 'project:work-report:query' },
    { label: '查看合同', note: '核对合同与回款情况', icon: 'ep:document', path: '/project/contract', permission: 'project:contract:query' }
  ].filter((item) => can(item.permission))
)

const metrics = computed(() => [
  {
    label: '项目总数',
    value: toNumber(summary.value?.projectCount),
    note: `推进中 ${toNumber(summary.value?.inProgressProjectCount)} · 已完成 ${toNumber(summary.value?.finishedProjectCount)}`,
    icon: 'ep:briefcase',
    tone: 'blue' as const
  },
  {
    label: '流程任务',
    value: toNumber(summary.value?.processTaskCount),
    note: `处理中 ${toNumber(summary.value?.inProgressProcessTaskCount)} 项`,
    icon: 'ep:connection',
    tone: 'gold' as const
  },
  {
    label: '合同总额',
    value: `¥${formatMoney(summary.value?.totalContractAmount)}`,
    note: `待收 ¥${formatMoney(summary.value?.unreceivedAmount)}`,
    icon: 'ep:document',
    tone: 'gold' as const
  },
  {
    label: '累计回款',
    value: `¥${formatMoney(summary.value?.totalReceivedAmount)}`,
    note: '已确认到账金额',
    icon: 'ep:wallet',
    tone: 'green' as const
  },
  {
    label: '项目成本',
    value: `¥${formatMoney(summary.value?.totalCostAmount)}`,
    note: '当前可见项目合计 · 不含公司成本',
    icon: 'ep:coin',
    tone: 'red' as const
  },
  {
    label: '回款利润',
    value: `¥${formatMoney(summary.value?.totalProfitAmount)}`,
    note: `已收金额减总成本 · 平均利润率 ${formatPercent(summary.value?.averageProfitRate, true)}`,
    icon: 'ep:trend-charts',
    tone: 'blue' as const
  },
  {
    label: '待办审批',
    value: toNumber(summary.value?.todoApprovalCount),
    note: `今日汇报 ${toNumber(summary.value?.todayWorkReportCount)} 份`,
    icon: 'ep:bell',
    tone: 'gold' as const
  },
  {
    label: '延期项目',
    value: toNumber(summary.value?.overdueProjectCount),
    note: `平均验收进度 ${formatPercent(summary.value?.averageProgressPercent)}`,
    icon: 'ep:warning',
    tone: 'red' as const
  }
])
const displayedMetrics = computed(() => (summaryError.value || !summary.value ? [] : metrics.value))
const dataStatusLabel = computed(() => {
  if (loading.value) return '正在更新经营数据'
  if (failedSections.value.length) return '部分数据待更新'
  return lastUpdated.value ? '经营数据已就绪' : '等待首次更新'
})

const statusOptions = computed(() => createStatusOptions(status.value))
const receiptOptions = computed(() => createReceiptOptions(receipt.value))
const costOptions = computed(() => createCostOptions(cost.value))
const displayedRank = computed(() => (rank.value?.rankList || []).slice(0, 6))
const displayedOverdue = computed(() => (overdue.value?.overdueProjectList || []).slice(0, 4))
const displayedWarnings = computed(() => (warning.value?.warningList || []).slice(0, 4))

const loadSummary = async () => {
  if (summaryLoading.value) return
  summaryLoading.value = true
  summaryError.value = false
  try {
    summary.value = await ProjectDashboardApi.getSummary()
    failedSections.value = failedSections.value.filter((section) => section !== '经营概览')
  } catch {
    summaryError.value = true
    if (!failedSections.value.includes('经营概览')) failedSections.value.push('经营概览')
  } finally {
    summaryLoading.value = false
  }
}

const loadDashboard = async () => {
  void companyOverview.value?.refresh()
  if (loading.value) return
  loading.value = true
  failedSections.value = []
  try {
    const requests = [
      ['经营概览', loadSummary(), () => undefined],
      ['项目状态', ProjectDashboardApi.getProjectStatus(), (value: ProjectStatusResult) => (status.value = value)],
      ['验收进度', ProjectDashboardApi.getProjectRank(), (value: ProjectRankResult) => (rank.value = value)],
      ['回款趋势', ProjectDashboardApi.getReceiptTrend(), (value: ReceiptTrendResult) => (receipt.value = value)],
      ['物料提醒', ProjectDashboardApi.getWarningList(), (value: WarningResult) => (warning.value = value)],
      ['延期提醒', ProjectDashboardApi.getOverdueProjects(), (value: OverdueResult) => (overdue.value = value)],
      ['成本构成', ProjectDashboardApi.getCostStructure(), (value: CostStructureResult) => (cost.value = value)]
    ] as const

    const results = await Promise.allSettled(requests.map((item) => item[1]))
    results.forEach((result, index) => {
      if (result.status === 'fulfilled') requests[index][2](result.value as never)
      else if (!failedSections.value.includes(requests[index][0])) failedSections.value.push(requests[index][0])
    })
    lastUpdated.value = formatDisplayDateTime(new Date())
  } finally {
    loading.value = false
  }
}

const go = (path: string, query?: Record<string, string>) => router.push({ path, query })

onMounted(loadDashboard)
</script>

<template>
  <main class="cockpit">
    <header class="cockpit-header">
      <div class="cockpit-header__intro">
        <p class="cockpit-header__eyebrow">项目经营中心</p>
        <h1>经营驾驶舱</h1>
        <p class="cockpit-header__lead">聚焦项目推进、回款、成本和风险，把今天最重要的事放在眼前。</p>
      </div>
      <div class="cockpit-header__actions">
        <div class="cockpit-header__context" role="status">
          <span>数据状态</span>
          <strong>{{ dataStatusLabel }}</strong>
          <small>{{ lastUpdated ? `最近更新 ${lastUpdated}` : '尚无更新时间' }}</small>
        </div>
        <el-button :disabled="loading" :loading="loading" @click="loadDashboard">
          <Icon icon="ep:refresh" class="mr-6px" />
          {{ loading ? '正在更新' : '更新数据' }}
        </el-button>
      </div>
      <div class="cockpit-header__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <div v-if="failedSections.length" class="cockpit-alert" role="alert">
      <Icon icon="ep:warning" :size="20" />
      <div>
        <strong>{{ failedSections.join('、') }}暂未更新</strong>
        <span>其他内容已正常展示，现有数据没有被修改。请稍后点击“更新数据”重试。</span>
      </div>
      <el-button link :disabled="loading" @click="loadDashboard">重新更新</el-button>
    </div>

    <section class="metric-grid" aria-label="核心经营数据">
      <el-skeleton v-if="loading && !summary && !summaryError" :rows="2" animated class="metric-grid__skeleton" />
      <div v-if="summaryError" class="cockpit-alert metric-grid__error" role="alert">
        <div>
          <strong>经营概览暂未更新</strong>
          <span>核心经营数据暂时不可用，请稍后重试。</span>
        </div>
        <el-button link :disabled="loading || summaryLoading" @click="loadSummary">
          {{ summaryLoading ? '正在重试' : '重试经营概览' }}
        </el-button>
      </div>
      <MetricCard
        v-for="(item, index) in displayedMetrics"
        :key="item.label"
        v-bind="item"
        :style="{ animationDelay: `${index * 55}ms` }"
      />
    </section>

    <CompanyCostOverview ref="companyOverview" compact />

    <section class="cockpit-grid cockpit-grid--overview">
      <DashboardPanel
        eyebrow="项目数量"
        title="项目状态分布"
        :loading="loading && !status"
        :empty="!loading && !(status?.statusDistributionList?.length)"
        empty-text="当前还没有可统计的项目"
        empty-action="前往项目台账"
        @empty-action="go('/project/base')"
      >
        <Echart :options="statusOptions" height="248px" />
      </DashboardPanel>

      <DashboardPanel
        eyebrow="资金进展"
        title="回款趋势"
        :loading="loading && !receipt"
        :empty="!loading && !(receipt?.trendList?.length)"
        empty-text="当前还没有已确认的回款记录"
        empty-action="查看合同与回款"
        @empty-action="go('/project/contract')"
      >
        <template #extra>
          <div class="panel-summary">
            <strong>¥{{ formatMoney(receipt?.totalReceiptAmount) }}</strong>
            <span>{{ toNumber(receipt?.totalReceiptCount) }} 笔回款</span>
          </div>
        </template>
        <Echart :options="receiptOptions" height="248px" />
      </DashboardPanel>

      <DashboardPanel
        eyebrow="项目成本 · 不含公司支出"
        title="项目支出分类"
        :loading="loading && !cost"
        :empty="!loading && !(cost?.costTypeStructureList?.length)"
        empty-text="当前还没有可统计的成本记录"
        empty-action="查看成本台账"
        @empty-action="go('/project/cost-ledger')"
      >
        <template #extra>
          <div class="panel-summary">
            <strong>¥{{ formatMoney(cost?.totalCostAmount) }}</strong>
            <span>{{ toNumber(cost?.ledgerCount) }} 笔成本记录</span>
          </div>
        </template>
        <Echart :options="costOptions" height="248px" />
      </DashboardPanel>
    </section>

    <section class="cockpit-grid cockpit-grid--work">
      <DashboardPanel
        eyebrow="推进节奏"
        title="验收进度"
        :loading="loading && !rank"
        :empty="!loading && !displayedRank.length"
        empty-text="当前还没有正在推进的项目"
        empty-action="查看项目台账"
        @empty-action="go('/project/base')"
      >
        <template #extra>
          <el-button link @click="go('/project/base')">查看全部</el-button>
        </template>
        <div class="progress-list">
          <button
            v-for="item in displayedRank"
            :key="item.projectId"
            class="progress-item"
            type="button"
            @click="go('/project/base', { projectId: String(item.projectId) })"
          >
            <div class="progress-item__title">
              <div><strong>{{ formatBusinessName(item.projectName, item.projectId) }}</strong><span>{{ item.projectCode }}</span></div>
              <span>{{ getStatusLabel(item.status) }}</span>
            </div>
            <div class="progress-item__track">
              <i
                :style="{
                  width: `${Math.max(0, Math.min(100, toNumber(item.progressPercent)))}%`
                }"
              ></i>
            </div>
            <div class="progress-item__foot">
              <span>计划完成 {{ formatDisplayDate(item.planFinishDate, item.planFinishDate == null || item.planFinishDate === '' ? '待安排' : '日期异常') }}</span>
              <strong>{{ formatPercent(item.progressPercent) }}</strong>
            </div>
          </button>
        </div>
      </DashboardPanel>

      <DashboardPanel
        eyebrow="风险提醒"
        title="需要关注"
        :loading="loading && !overdue && !warning"
        :empty="!loading && !displayedOverdue.length && !displayedWarnings.length"
        empty-text="当前没有延期项目或物料风险"
      >
        <template #extra>
          <div class="panel-summary panel-summary--risk">
            <strong>
              延期 {{ toNumber(overdue?.overdueCount) }} · 物料
              {{ toNumber(warning?.totalWarningCount) }}
            </strong>
            <span>
              物料提醒 高 {{ toNumber(warning?.highWarningCount) }} · 中
              {{ toNumber(warning?.mediumWarningCount) }} · 低
              {{ toNumber(warning?.lowWarningCount) }}
              <InventoryWarningRuleHint />
            </span>
            <el-button v-if="canSetSafeStock" link type="primary" @click="go('/project/material')">设置安全库存</el-button>
          </div>
        </template>
        <div class="attention-list">
          <button
            v-for="item in displayedOverdue"
            :key="`project-${item.projectId}`"
            class="attention-item attention-item--danger"
            type="button"
            @click="go('/project/base', { projectId: String(item.projectId) })"
          >
            <span class="attention-item__icon"><Icon icon="ep:clock" /></span>
            <div><strong>{{ formatBusinessName(item.projectName, item.projectId) }}</strong><span>计划已延后 {{ item.overdueDays }} 天，当前验收进度 {{ formatPercent(item.progressPercent) }}</span></div>
            <Icon icon="ep:arrow-right" />
          </button>
          <button
            v-for="item in displayedWarnings"
            :key="`material-${item.materialId}`"
            class="attention-item attention-item--warning"
            type="button"
            @click="go('/project/material')"
          >
            <span class="attention-item__icon"><Icon icon="ep:box" /></span>
            <div><strong>{{ formatBusinessName(item.materialName, item.materialId) }} · {{ getWarningLabel(item.warningLevel) }}</strong><span>可用 {{ formatDecimalDisplay(item.availableStock) }}{{ item.unit || '' }}，安全库存 {{ formatDecimalDisplay(item.safeStock) }}{{ item.unit || '' }}</span></div>
            <Icon icon="ep:arrow-right" />
          </button>
        </div>
      </DashboardPanel>

      <DashboardPanel
        class="cockpit-quick-panel"
        eyebrow="下一步工作"
        title="快捷办理"
        :empty="!quickActions.length"
        empty-text="当前没有可办理的快捷事项"
      >
        <div class="quick-grid">
          <button v-for="item in quickActions" :key="item.path" type="button" @click="go(item.path)">
            <span><Icon :icon="item.icon" :size="20" /></span>
            <div><strong>{{ item.label }}</strong><small>{{ item.note }}</small></div>
            <Icon icon="ep:arrow-right" />
          </button>
        </div>
      </DashboardPanel>
    </section>
  </main>
</template>

<style lang="scss" scoped>
.cockpit {
  min-height: calc(100vh - 100px);
  padding: 18px;
  color: var(--ui-text);
  background:
    linear-gradient(135deg, rgb(40 120 232 / 3%), transparent 34%),
    var(--ui-canvas);
}

.cockpit-header {
  position: relative;
  display: flex;
  min-height: 124px;
  align-items: center;
  justify-content: space-between;
  gap: 28px;
  margin-bottom: 16px;
  overflow: hidden;
  padding: 22px 24px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background:
    radial-gradient(circle at 86% 4%, rgb(40 120 232 / 9%), transparent 31%),
    linear-gradient(112deg, var(--ui-gold-050), #fff 44%);
  box-shadow: var(--ui-shadow-card);
}

.cockpit-header::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-400), var(--ui-blue-600) 42%, transparent 78%);
  content: '';
}

.cockpit-header__intro,
.cockpit-header__actions {
  position: relative;
  z-index: 1;
}

.cockpit-header__eyebrow {
  margin: 0 0 7px;
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.17em;
}

.cockpit-header h1 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: clamp(28px, 3vw, 36px);
  font-weight: 750;
  letter-spacing: -0.03em;
}

.cockpit-header__lead {
  margin: 8px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.cockpit-header__actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.cockpit-header__context {
  display: grid;
  min-width: 178px;
  gap: 3px;
  padding: 11px 14px;
  border: 1px solid var(--ui-border);
  border-left: 3px solid var(--ui-gold-400);
  border-radius: var(--ui-radius-sm);
  background: rgb(255 255 255 / 82%);
}

.cockpit-header__context span,
.cockpit-header__context small {
  color: var(--ui-text-secondary);
  font-size: 10px;
}

.cockpit-header__context strong {
  color: var(--ui-navy-900);
  font-size: 13px;
}

.cockpit-header__actions :deep(.el-button) {
  min-height: 42px;
  padding-inline: 17px;
}

.cockpit-header__trail {
  position: absolute;
  right: 24px;
  bottom: 13px;
  display: flex;
  gap: 5px;
}

.cockpit-header__trail i {
  width: 18px;
  height: 2px;
  border-radius: 99px;
  background: var(--ui-gold-400);
}

.cockpit-header__trail i:nth-child(2) {
  width: 8px;
  background: var(--ui-blue-600);
}

.cockpit-header__trail i:nth-child(3) {
  width: 4px;
  background: var(--ui-navy-800);
}

.cockpit-alert {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
  padding: 13px 16px;
  border: 1px solid #efc7bf;
  border-radius: var(--ui-radius-md);
  color: #a83f30;
  background: #fff7f5;
}

.cockpit-alert > div {
  display: grid;
  flex: 1;
  gap: 3px;
}

.cockpit-alert strong {
  font-size: 13px;
}

.cockpit-alert span {
  color: #745f5a;
  font-size: 11px;
  line-height: 1.6;
}

.cockpit-alert :deep(.el-button) {
  min-height: 36px;
  color: var(--ui-blue-600);
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.metric-grid__skeleton,
.metric-grid__error {
  grid-column: 1 / -1;
}

.metric-grid__skeleton {
  min-height: 116px;
  padding: 20px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
}

.metric-grid__error {
  margin-bottom: 0;
}

.cockpit-grid {
  display: grid;
  gap: 12px;
  margin-top: 12px;
}

.cockpit-grid--overview {
  grid-template-columns: minmax(250px, 0.82fr) minmax(400px, 1.45fr) minmax(280px, 1fr);
}

.cockpit-grid--work {
  grid-template-columns: minmax(430px, 1.35fr) minmax(340px, 1fr);
}

.cockpit-quick-panel {
  grid-column: 1 / -1;
}

.panel-summary {
  display: grid;
  justify-items: end;
  gap: 2px;
}

.panel-summary strong {
  color: var(--ui-gold-700);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
}

.panel-summary span {
  color: var(--ui-text-secondary);
  font-size: 10px;
}

.panel-summary--risk {
  max-width: 220px;
}

.panel-summary--risk span {
  line-height: 1.4;
  text-align: right;
}

.progress-list,
.attention-list {
  display: grid;
  gap: 6px;
}

.progress-item {
  width: 100%;
  min-height: 62px;
  padding: 10px 2px;
  border: 0;
  color: var(--ui-text);
  text-align: left;
  background: transparent;
  cursor: pointer;
  transition:
    padding var(--ui-motion-fast) var(--ui-ease-out),
    background var(--ui-motion-fast) var(--ui-ease-out);
}

.progress-item + .progress-item {
  border-top: 1px solid var(--ui-border);
}

.progress-item:hover {
  padding-inline: 8px;
  border-radius: 8px;
  background: var(--ui-gold-050);
}

.progress-item__title,
.progress-item__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.progress-item__title div {
  display: flex;
  min-width: 0;
  align-items: baseline;
  gap: 8px;
}

.progress-item__title strong {
  overflow: hidden;
  color: var(--ui-navy-900);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.progress-item__title span,
.progress-item__foot {
  color: var(--ui-text-secondary);
  font-size: 10px;
}

.progress-item__track {
  height: 5px;
  margin: 9px 0 7px;
  overflow: hidden;
  border-radius: 99px;
  background: #e8edf3;
}

.progress-item__track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--ui-blue-600), var(--ui-gold-400));
  transition: width 0.7s var(--ui-ease-out);
}

.progress-item__foot strong {
  color: var(--ui-blue-600);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}

.attention-item {
  display: grid;
  width: 100%;
  min-height: 58px;
  grid-template-columns: 34px minmax(0, 1fr) 16px;
  align-items: center;
  gap: 10px;
  padding: 10px 11px;
  border: 1px solid var(--ui-border);
  border-radius: 10px;
  color: var(--ui-text);
  text-align: left;
  background: var(--ui-surface);
  cursor: pointer;
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    background var(--ui-motion-fast) var(--ui-ease-out);
}

.attention-item:hover {
  border-color: #b9cce3;
  background: #f6f9fd;
}

.attention-item__icon {
  display: grid;
  width: 32px;
  height: 32px;
  place-items: center;
  border-radius: 8px;
}

.attention-item--danger .attention-item__icon {
  color: #b94d3d;
  background: #fcece8;
}

.attention-item--warning .attention-item__icon {
  color: #a76c10;
  background: #fff4dc;
}

.attention-item div {
  display: grid;
  min-width: 0;
  gap: 3px;
}

.attention-item strong {
  overflow: hidden;
  color: var(--ui-navy-900);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.attention-item div span {
  color: var(--ui-text-secondary);
  font-size: 10px;
  line-height: 1.5;
}

.attention-item > :deep(.el-icon) {
  color: var(--ui-text-secondary);
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.quick-grid button {
  display: grid;
  width: 100%;
  min-height: 62px;
  grid-template-columns: 38px minmax(0, 1fr) 16px;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: 10px;
  color: var(--ui-text);
  text-align: left;
  background: var(--ui-canvas);
  cursor: pointer;
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    background var(--ui-motion-fast) var(--ui-ease-out);
}

.quick-grid button:hover {
  border-color: var(--ui-border);
  background: var(--ui-gold-050);
}

.quick-grid button > span {
  display: grid;
  width: 36px;
  height: 36px;
  place-items: center;
  border: 1px solid #d8e2ef;
  border-radius: 9px;
  color: var(--ui-blue-600);
  background: #f4f8fd;
}

.quick-grid button div {
  display: grid;
  min-width: 0;
  gap: 3px;
}

.quick-grid strong {
  color: var(--ui-navy-900);
  font-size: 12px;
}

.quick-grid small {
  overflow: hidden;
  color: var(--ui-text-secondary);
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.quick-grid button > :deep(.el-icon) {
  color: var(--ui-text-secondary);
}

.cockpit button:focus-visible,
.cockpit :deep(.el-button:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 22%);
  outline-offset: 2px;
}

@media (max-width: 1480px) {
  .cockpit-grid--overview {
    grid-template-columns: minmax(250px, 0.8fr) minmax(430px, 1.35fr);
  }

  .cockpit-grid--overview > :last-child {
    grid-column: 1 / -1;
  }
}

@media (max-width: 1080px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .cockpit-grid--overview,
  .cockpit-grid--work {
    grid-template-columns: minmax(0, 1fr);
  }

  .cockpit-grid--overview > :last-child,
  .cockpit-quick-panel {
    grid-column: auto;
  }

  .quick-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .cockpit {
    padding: 10px;
  }

  .cockpit-header {
    align-items: flex-start;
    flex-direction: column;
    padding: 20px;
  }

  .cockpit-header__actions {
    width: 100%;
    align-items: stretch;
    flex-direction: column;
  }

  .cockpit-header__context {
    min-width: 0;
  }

  .cockpit-header__actions :deep(.el-button) {
    width: 100%;
  }

  .cockpit-header__trail {
    display: none;
  }

  .metric-grid,
  .quick-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .cockpit-alert {
    align-items: flex-start;
    flex-wrap: wrap;
  }
}

@media (prefers-reduced-motion: reduce) {
  .cockpit,
  .cockpit :deep(*) {
    scroll-behavior: auto !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
