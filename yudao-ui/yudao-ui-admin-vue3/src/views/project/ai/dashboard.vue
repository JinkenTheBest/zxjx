<template>
  <ContentWrap class="ai-dashboard-wrap">
    <main class="ai-dashboard" aria-labelledby="ai-dashboard-title">
      <header class="ai-dashboard__hero">
        <div class="ai-dashboard__brand"><span class="ai-dashboard__badge" aria-hidden="true">AI</span><div>
          <h1 id="ai-dashboard-title">AI 辅助分析 <span>让数据会总结，让风险早发现</span></h1>
          <p>汇总经营事实与规则预警，提供可追溯的管理建议。</p>
        </div></div>
        <div class="ai-dashboard__hero-actions">
          <el-tag v-if="dashboard" :type="statusTagType(dashboard.status)">{{ statusLabel(dashboard.status) }}</el-tag>
          <el-button v-if="canRefreshPermission" data-test="ai-dashboard-refresh" :disabled="refreshing" :loading="refreshing" type="primary" @click="refreshDashboard">
            <Icon v-if="!refreshing" class="mr-6px" icon="ep:refresh" />{{ refreshing ? '分析中' : '重新分析' }}
          </el-button>
        </div>
      </header>
      <div v-if="dashboard" class="ai-dashboard__metadata">
        <span><Icon icon="ep:clock" /> 最近生成：{{ formatDisplayDateTime(dashboard.generatedAt, '尚未生成') }}</span>
        <span><Icon icon="ep:view" /> {{ dashboard.scopeLabel || '当前数据权限范围' }}</span>
        <span><Icon icon="ep:set-up" /> {{ ruleVersionText || '以本次快照规则为准' }}</span>
        <span><Icon icon="ep:connection" /> {{ totalSourceCount }} 条依据 · {{ activeFindingCount }} 项结论</span>
      </div>
      <el-alert v-if="errorMessage || refreshErrorMessage" :closable="false" show-icon data-test="ai-dashboard-error" :title="analysisMessage(errorMessage || refreshErrorMessage)" type="error">
        <template #default><el-button link type="primary" @click="retry">重新读取结果</el-button></template>
      </el-alert>
      <el-alert v-if="dashboard?.errorMessage && ['failed', 'partial'].includes(dashboard.status)" :closable="false" show-icon data-test="ai-dashboard-status-error" :title="analysisMessage(dashboard.errorMessage)" type="warning" />
      <div class="ai-dashboard__workspace">
        <nav class="ai-functions" aria-label="AI 分析功能">
          <h2>AI 功能</h2>
          <a v-for="section in displaySections" :key="section.key" :href="'#analysis-' + section.key" @click.prevent="focusSection(section.key)">
            <span class="ai-functions__icon"><Icon :icon="sectionPresentation(section.key).icon" /></span>
            <span><strong>{{ section.title }}</strong><small>{{ sectionPresentation(section.key).description }}</small></span>
          </a>
          <p>从事实出发<br />让每项建议都有依据</p>
        </nav>
        <section class="ai-analysis" aria-label="AI 辅助分析五类结论">
          <div class="ai-analysis__heading"><h2><Icon icon="ep:cpu" /> AI 分析结果</h2><span>只读分析 · 人工决策</span></div>
          <div v-if="pageStatus === 'loading'" class="state-panel" data-test="ai-dashboard-loading"><el-skeleton :rows="10" animated /></div>
          <el-empty v-else-if="pageStatus === 'empty'" data-test="ai-dashboard-empty" description="还没有分析结果，生成第一份经营分析">
            <el-button v-if="canRefreshPermission" type="primary" @click="refreshDashboard">开始分析</el-button>
          </el-empty>
          <el-empty v-else-if="pageStatus === 'failed' && !dashboard" data-test="ai-dashboard-failed" description="分析结果加载失败"><el-button @click="retry">重新读取</el-button></el-empty>
          <div v-if="pageStatus === 'running'" class="state-panel--running" data-test="ai-dashboard-running">
            <el-icon class="is-loading"><Loading /></el-icon><span>正在分析经营数据并生成建议，请稍候。已有结果保留显示。</span>
          </div>
          <template v-if="dashboard && pageStatus !== 'loading' && pageStatus !== 'empty'">
            <article v-for="section in dashboard.sections" :id="'analysis-' + section.key" :key="section.key" class="analysis-card" :class="'analysis-card--' + section.key" tabindex="-1">
              <div class="analysis-card__main">
                <div class="analysis-card__copy">
                  <div class="analysis-card__heading">
                    <span class="analysis-card__icon"><Icon :icon="sectionPresentation(section.key).icon" /></span>
                    <div><small>{{ sectionPresentation(section.key).eyebrow }}</small><h3>{{ section.title }}</h3></div>
                    <el-tag size="small" :type="statusTagType(section.status)">{{ statusLabel(section.status) }}</el-tag>
                  </div>
                  <p class="analysis-card__summary">{{ analysisMessage(section.summary) || '本次快照未返回这一项结论，请重新分析获取结果。' }}</p>
                  <p v-if="section.key === 'management-advice' && section.findings.length" class="analysis-card__advice">{{ section.findings[0].detail }}</p>
                  <div class="analysis-card__footer">
                    <el-button v-if="section.sourceCount > 0 && section.key !== 'management-advice'" link type="primary" @click="openSources(section.key, section.title, section.key + ':summary')"><Icon icon="ep:link" />查看 {{ section.sourceCount }} 条来源依据</el-button>
                    <span v-else><Icon icon="ep:link" /> {{ section.sourceCount }} 条来源依据</span>
                    <span>{{ sectionPresentation(section.key).note }}</span>
                  </div>
                </div>
                <AiSnapshotChart :section-key="section.key" :metrics="section.metrics" :findings="section.findings" :status="section.status" />
              </div>
              <details v-if="section.findings.length || visibleMetrics(section.metrics).length" class="analysis-card__details">
                <summary>查看指标、结论与来源 <span>{{ section.findings.length }} 项结论</span></summary>
                <div v-if="visibleMetrics(section.metrics).length" class="analysis-card__metrics">
                  <div v-for="metric in visibleMetrics(section.metrics)" :key="metric.key"><span>{{ metric.label }}</span><strong>{{ formatDecimalDisplay(metric.value) }}</strong></div>
                </div>
                <div v-if="section.findings.length" class="analysis-card__findings">
                  <article v-for="finding in section.findings" :key="String(finding.id || finding.title)">
                    <div class="analysis-card__finding-title"><el-tag v-if="finding.level" size="small" :type="findingLevelType(finding.level)">{{ findingLevelLabel(finding.level) }}</el-tag><strong>{{ findingTitle(section.key, finding.title) }}</strong></div>
                    <p v-if="finding.detail">{{ finding.detail }}</p>
                    <div class="analysis-card__finding-metrics"><span v-for="metric in visibleMetrics(finding.metrics)" :key="metric.key">{{ metric.label }} <b>{{ formatDecimalDisplay(metric.value) }}</b></span></div>
                    <el-button v-if="finding.sourceCount > 0 && finding.id" :data-test="'ai-dashboard-source-' + section.key + '-' + String(finding.id)" link type="primary" @click="openSources(section.key, section.title, String(finding.id))">查看 {{ finding.sourceCount }} 条依据 <Icon icon="ep:arrow-right" /></el-button>
                  </article>
                </div>
              </details>
            </article>
          </template>
        </section>
        <aside class="ai-safety">
          <h2><Icon icon="ep:lock" /> 安全边界</h2>
          <div class="ai-safety__intro"><Icon icon="ep:lock" /><p>AI 仅提供辅助分析和管理建议，业务处理仍由人员确认。</p></div>
          <div v-for="item in safetyItems" :key="item.title" class="ai-safety__item"><Icon :icon="item.icon" /><div><strong>{{ item.title }}</strong><p>{{ item.detail }}</p></div></div>
          <div class="ai-safety__seal" aria-hidden="true"><Icon icon="ep:cpu" /><span>AI</span><small>分析有据 · 决策有度</small></div>
        </aside>
      </div>
      <footer class="ai-audience"><div v-for="item in audiences" :key="item.title"><Icon :icon="item.icon" /><span><strong>{{ item.title }}</strong><small>{{ item.detail }}</small></span></div></footer>
      <p class="ai-dashboard__disclaimer"><Icon icon="ep:aim" /> 智能分析 · 辅助决策 · 风险提醒 · 安全可控</p>
    </main>
  </ContentWrap>
  <AiSourceDrawer v-model="sourceDrawerVisible" :run-id="dashboard?.runId || ''" :section-key="sourceSectionKey" :section-title="sourceSectionTitle" :finding-id="sourceFindingId" />
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { Loading } from '@element-plus/icons-vue'
import { computed, onMounted, onScopeDispose, ref } from 'vue'
import type {
  ProjectAiDashboardSectionKey,
  ProjectAiDashboardStatus,
} from '@/api/project/ai/dashboard'
import { ProjectAiDashboardApi } from '@/api/project/ai/dashboard'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatCostType } from '@/views/project/shared/businessDisplay'
import { getStatusLabel } from '../dashboard/dashboardFormat.mjs'
import {
  isStaleResponse,
  normalizeDashboard,
  normalizeRunId
} from './dashboardState.mjs'
import AiSourceDrawer from './components/AiSourceDrawer.vue'
import AiSnapshotChart from './components/AiSnapshotChart.vue'

defineOptions({ name: 'ProjectAiDashboard' })

const canRefreshPermission = computed(() => checkPermi(['project:ai:analyze']))
const dashboard = ref<ReturnType<typeof normalizeDashboard>>()
type DashboardPageStatus = ProjectAiDashboardStatus | 'loading'
const pageStatus = ref<DashboardPageStatus>('loading')
const errorMessage = ref('')
const refreshErrorMessage = ref('')
const refreshing = ref(false)
const sourceDrawerVisible = ref(false)
const sourceSectionKey = ref<ProjectAiDashboardSectionKey | ''>('')
const sourceSectionTitle = ref('')
const sourceFindingId = ref('')
const sectionPresentations: Record<ProjectAiDashboardSectionKey, { eyebrow: string; icon: string; note: string; tone: string; description: string }> = {
  'project-summary': { eyebrow: '项目全局', description: '自动总结项目经营情况', icon: 'ep:data-analysis', note: '经营事实摘要', tone: 'blue' },
  'cost-risk': { eyebrow: '成本监测', description: '识别成本异常和风险', icon: 'ep:trend-charts', note: '确定性成本规则', tone: 'gold' },
  'inventory-warning': { eyebrow: '物料保障', description: '关注库存预警和补货需求', icon: 'ep:box', note: '确定性库存规则', tone: 'green' },
  'expense-anomaly': { eyebrow: '费用治理', description: '提示费用风险与核查重点', icon: 'ep:wallet', note: '确定性费用规则', tone: 'orange' },
  'management-advice': { eyebrow: '经营建议', description: '生成优化建议和改进方向', icon: 'ep:guide', note: '只读管理建议', tone: 'navy' }
}
let requestToken = 0
const RUN_POLL_INTERVAL_MS = 2000
const MAX_RUN_POLL_ATTEMPTS = 60
let runPollTimer: ReturnType<typeof setTimeout> | undefined
let runPollResolver: ((active: boolean) => void) | undefined

const statusLabel = (status?: string) => {
  const labels: Record<string, string> = {
    empty: '暂无快照',
    pending: '等待分析',
    running: '分析中',
    success: '分析完成',
    partial: '部分完成',
    failed: '分析失败'
  }
  return Object.prototype.hasOwnProperty.call(labels, status || '') ? labels[status || ''] : '未知状态'
}

const analysisMessage = (message?: string) => {
  const messages: Record<string, string> = {
    SNAPSHOT_EXECUTION_FAILED: '这份快照的分析执行曾失败，请重新分析获取最新结果；若仍失败，请根据各分析项提示处理。',
    ANALYZER_UNAVAILABLE: '该分析项未成功执行，请重新分析。',
    AI_MANAGEMENT_SUGGESTION_UNAVAILABLE: '管理建议未生成，请检查 Qwen 连接配置后重新分析。',
    AI_QUOTA_EXHAUSTED: 'Qwen 免费额度已用尽，请在阿里云百炼补充额度或关闭“仅使用免费额度”后重新分析。',
    AI_RESPONSE_INVALID: '模型返回格式不符合要求，请重新分析；若持续出现，请检查所选对话模型。',
    AI_CREDENTIAL_MISSING: '尚未配置可用的 Qwen 凭据，请先保存并连接。'
  }
  return message ? messages[message] || message : ''
}
const displaySections = computed(() => dashboard.value?.sections || normalizeDashboard({}).sections)
const focusSection = (key: string) => {
  const target = document.getElementById('analysis-' + key)
  target?.scrollIntoView({ block: 'nearest' })
  target?.focus({ preventScroll: true })
}
const safetyItems = [
  { title: '数据权限控制', detail: '仅分析当前账号可访问的数据', icon: 'ep:user' },
  { title: '分析过程可追溯', detail: '结论关联本次快照来源明细', icon: 'ep:document-checked' },
  { title: '结果仅供参考', detail: '不替代人工判断与业务决策', icon: 'ep:reading' },
  { title: '规则可核查', detail: '风险判断遵循既有规则与阈值', icon: 'ep:set-up' }
]
const audiences = [
  { title: '管理层', detail: '掌握经营状况，识别关键风险', icon: 'ep:user-filled' },
  { title: '财务部门', detail: '核查成本费用，关注资金效率', icon: 'ep:wallet-filled' },
  { title: '仓储部门', detail: '关注库存预警，安排补货计划', icon: 'ep:box' },
  { title: '生产部门', detail: '跟进项目进度，优化资源配置', icon: 'ep:office-building' }
]

const statusTagType = (status?: string) => {
  if (status === 'success') return 'success'
  if (status === 'partial' || status === 'pending' || status === 'running') return 'warning'
  if (status === 'failed') return 'danger'
  return 'info'
}

const findingLevelLabel = (level?: string) => {
  const labels: Record<string, string> = { high: '高风险', medium: '需关注', low: '低风险', normal: '正常' }
  return Object.prototype.hasOwnProperty.call(labels, level || '') ? labels[level || ''] : '未知风险'
}

const findingLevelType = (level?: string) => {
  if (level === 'high') return 'danger'
  if (level === 'medium') return 'warning'
  if (level === 'normal' || level === 'low') return 'success'
  return 'info'
}

const sectionPresentation = (key: ProjectAiDashboardSectionKey) => sectionPresentations[key]
const totalSourceCount = computed(() => dashboard.value?.sections.reduce((total, section) => total + section.sourceCount, 0) || 0)
const activeFindingCount = computed(() => dashboard.value?.sections.reduce((total, section) => total + section.findings.length, 0) || 0)
const ruleVersionText = computed(() => {
  const versions = dashboard.value?.ruleVersions
  if (!versions || typeof versions === 'string') return versions || ''
  return Object.values(versions).map((version, index) => `规则 ${index + 1}：V${version}`).join(' · ')
})

// 仅映射 DashboardAssembler 生成的受控字段；结论和来源自由文本保持原样。
const reportLabels: Record<string, string> = {
  overdue_projects: '逾期项目', project_progress: '项目执行总览', project_status: '项目执行总览', project_rank: '项目执行总览',
  receipt_trend: '回款趋势', work_hours: '工时统计', profit_rank: '项目利润分析', cost_structure: '成本结构',
  material: '领料分析', warning_list: '库存预警', expense: '费用分析'
}
const metricLabels: Record<string, string> = {
  incompleteProjectCount: '合同金额待补充项目', analyzedProjectCount: '可完整分析项目',
  visibleMaterialCount: '物料数', analyzableMaterialCount: '可分析物料数', incompleteMaterialCount: '库存数据待补充', totalWarningCount: '预警物料数', highWarningCount: '低于安全库存', mediumWarningCount: '接近安全库存',
  visibleProjectCount: '可见项目数', inProgressProjectCount: '进行中项目数', completedProjectCount: '已完成项目数', overdueProjectCount: '逾期项目数',
  averageProgressPercent: '平均进度', totalContractAmount: '合同总额', totalReceivedAmount: '累计回款', totalCostAmount: '累计成本', totalProfitAmount: '回款利润', totalWorkHours: '累计工时',
  contractAmount: '合同金额', receivedAmount: '回款金额', profitAmount: '回款利润', profitRate: '回款利润率', averageProfitRate: '平均回款利润率', progressPercent: '进度', progressRate: '进度比例', receivedRate: '回款比例',
  materialAmount: '材料成本', expenseAmount: '费用金额', otherAmount: '其他成本', laborAmount: '人工成本', laborWorkHours: '人工工时',
  totalCostRate: '成本占比', materialCostRate: '材料成本占比', expenseCostRate: '费用占比', costLedgerCount: '成本流水数', expenseApplicationCount: '费用申请数',
  totalCostRateMediumThreshold: '成本中风险阈值', totalCostRateHighThreshold: '成本高风险阈值', paymentLagThreshold: '回款滞后阈值',
  safeStock: '安全库存', currentStock: '当前库存', availableStock: '可用库存', safeStockGap: '安全库存缺口', maxStock: '库存上限', maxStockGap: '超储数量',
  recentDays: '近期天数', recentOutboundCount: '近期出库次数', recentOutboundQty: '近期出库数量', frequentOutboundCountThreshold: '频繁出库阈值', backlogDaysThreshold: '积压天数阈值',
  itemCount: '明细数', totalQty: '总数量', totalAmount: '总金额', shortageItemCount: '短缺明细数', overReferencePriceItemCount: '超参考价明细数', referencePriceRateMediumThreshold: '参考价中风险阈值',
  reportCode: '报表类型', reportName: '报表名称', rowCount: '记录数', numericMetricCount: '数值指标数', totalMetricValue: '指标合计', maxMetricValue: '最大指标值', maxMetricLabel: '最大指标项',
  currentCostAmount: '当前成本', projectedCostAmount: '预计成本', applyAmount: '申请金额', remainingBudget: '剩余预算', projectedCostRate: '预计成本占比', applyAmountRate: '申请金额占比',
  applyAmountRateMediumThreshold: '申请金额中风险阈值', applyAmountRateHighThreshold: '申请金额高风险阈值', projectedCostRateHighThreshold: '预计成本高风险阈值',
  amount: '金额', amountRate: '金额占比', sourceCount: '来源数', applyNo: '申请单号', requisitionNo: '领料单号', approvalStatus: '审批状态', status: '项目状态', costType: '费用类型',
  projectCode: '项目编号', projectName: '项目名称', materialCode: '物料编码', materialName: '物料名称', specModel: '规格型号', unit: '单位',
  planFinishDate: '计划完成日期', bizDate: '业务日期', latestOutboundTime: '最近出库时间', dimension: '统计维度', itemName: '项目名称', metricName: '指标名称', metricValue: '指标值', metricUnit: '指标单位',
  filename: '文件名', sheetName: '工作表', remark: '备注'
}
const hiddenMetricKeys = new Set(['reportBizId', 'projectId', 'materialId', 'costApplyId', 'requisitionId'])
const visibleMetrics = (metrics?: Array<{ label: string; value: string | number }>) => (metrics || []).flatMap((metric) => {
  const separator = metric.label.lastIndexOf(' · ')
  const report = metric.label.slice(0, separator)
  if (separator < 0) {
    if (metric.label === 'profitRate' || metric.label === 'averageProfitRate') return [{ ...metric, key: metric.label, label: metricLabels[metric.label], value: metric.value === '' || metric.value == null ? '—' : `${formatDecimalDisplay(metric.value, '—', 2)}%` }]
    return [{ ...metric, key: metric.label, value: metric.value === '' || metric.value == null ? '—' : metric.value }]
  }
  const key = metric.label.slice(separator + 3)
  if (hiddenMetricKeys.has(key)) return []
  let value = metric.value === '' || metric.value == null ? '—' : metric.value
  if ((key === 'profitRate' || key === 'averageProfitRate') && metric.value != null && metric.value !== '') value = `${formatDecimalDisplay(metric.value, '—', 2)}%`
  if (key === 'reportCode') value = Object.prototype.hasOwnProperty.call(reportLabels, value) ? reportLabels[String(value)] : '未知报表'
  if (key === 'status') value = getStatusLabel(value)
  if (key === 'approvalStatus') {
    const labels: Record<string, string> = { draft: '草稿', submitted: '已提交', processing: '审批中', approved: '已通过', confirmed: '已确认', rejected: '已驳回', withdrawn: '已撤回', canceled: '已取消', superseded: '已废弃', voided: '已作废' }
    value = Object.prototype.hasOwnProperty.call(labels, value) ? labels[value] : '未知状态'
  }
  if (key === 'costType') value = formatCostType(value)
  if (key === 'planFinishDate' || key === 'bizDate') value = formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
  if (key === 'latestOutboundTime') value = formatDisplayDateTime(value, value == null || value === '' ? '-' : '日期异常')
  const label = Object.prototype.hasOwnProperty.call(metricLabels, key) ? metricLabels[key] : /[\u4e00-\u9fff]/.test(key) ? key : '未命名指标'
  return [{ key: metric.label, label: `${report} · ${label}`, value }]
})
const findingTitle = (sectionKey: ProjectAiDashboardSectionKey, title?: string) => {
  if (sectionKey !== 'management-advice') return title || '分析结论'
  const labels: Record<string, string> = { REVIEW_PROGRESS: '复核进度', REVIEW_COST: '复核成本', REVIEW_MATERIAL: '复核物料', REVIEW_INVENTORY: '复核库存', REVIEW_REPORT: '复核报表' }
  return Object.prototype.hasOwnProperty.call(labels, title || '') ? labels[title || ''] : '未知建议类型'
}

const applyDashboard = (payload: unknown, token: number) => {
  if (isStaleResponse(token, requestToken)) return false
  const next = normalizeDashboard(payload)
  dashboard.value = next.runId || next.generatedAt || next.sections.some((section) => section.sourceCount > 0) ? next : undefined
  pageStatus.value = dashboard.value ? next.status : 'empty'
  return true
}

const clearRunPolling = () => {
  if (runPollTimer !== undefined) {
    clearTimeout(runPollTimer)
    runPollTimer = undefined
  }
  const resolvePoll = runPollResolver
  runPollResolver = undefined
  resolvePoll?.(false)
}

const waitForRunPoll = () =>
  new Promise<boolean>((resolve) => {
    runPollResolver = resolve
    runPollTimer = setTimeout(() => {
      runPollTimer = undefined
      runPollResolver = undefined
      resolve(true)
    }, RUN_POLL_INTERVAL_MS)
  })

class DashboardRunError extends Error {}
const pollRunUntilTerminal = async (runId: string, token: number) => {
  for (let attempt = 0; attempt < MAX_RUN_POLL_ATTEMPTS; attempt += 1) {
    if (isStaleResponse(token, requestToken)) return undefined
    if (attempt > 0 && (!(await waitForRunPoll()) || isStaleResponse(token, requestToken))) return undefined

    const runResult = await ProjectAiDashboardApi.getRun(runId)
    if (isStaleResponse(token, requestToken)) return undefined

    const run = normalizeDashboard(runResult)
    if (run.status === 'pending' || run.status === 'running') {
      pageStatus.value = 'running'
      continue
    }
    if (run.status === 'failed') {
      throw new DashboardRunError(analysisMessage(run.errorMessage) || '分析运行失败，请重试')
    }
    return { run, runResult }
  }
  throw new DashboardRunError('分析仍未返回结果，请稍后点击“重新读取结果”；不要重复提交分析。')
}

const loadLatest = async () => {
  if (refreshing.value) return
  const token = ++requestToken
  if (!dashboard.value) pageStatus.value = 'loading'
  errorMessage.value = ''
  refreshErrorMessage.value = ''
  try {
    const result = await ProjectAiDashboardApi.getLatest()
    if (!applyDashboard(result, token)) return
  } catch (error) {
    if (isStaleResponse(token, requestToken)) return
    errorMessage.value = getBusinessErrorMessage(error, '分析快照加载')
    pageStatus.value = dashboard.value ? dashboard.value.status : 'failed'
  }
}

const retry = () => void loadLatest()

const refreshDashboard = async () => {
  if (!canRefreshPermission.value || refreshing.value) return
  clearRunPolling()
  const token = ++requestToken
  refreshing.value = true
  errorMessage.value = ''
  refreshErrorMessage.value = ''
  try {
    const refreshResult = await ProjectAiDashboardApi.refresh()
    const runId = normalizeRunId(
      typeof refreshResult === 'string' ? refreshResult : refreshResult?.runId ?? refreshResult?.id
    )
    if (!runId) throw new Error('刷新未返回有效运行编号')
    const polledRun = await pollRunUntilTerminal(runId, token)
    if (!polledRun) return
    const { run, runResult } = polledRun
    const nextDashboard = runResult?.dashboard || (run.sections.some((section) => section.summary || section.sourceCount) ? runResult : undefined)
    const latest = nextDashboard || (await ProjectAiDashboardApi.getLatest())
    applyDashboard(latest, token)
  } catch (error) {
    if (isStaleResponse(token, requestToken)) return
    refreshErrorMessage.value = error instanceof DashboardRunError ? error.message : getBusinessErrorMessage(error, '分析刷新')
    pageStatus.value = dashboard.value ? dashboard.value.status : 'failed'
  } finally {
    if (!isStaleResponse(token, requestToken)) refreshing.value = false
  }
}

const openSources = (sectionKey: ProjectAiDashboardSectionKey, title: string, findingId: string) => {
  if (!dashboard.value?.runId || !findingId) return
  sourceSectionKey.value = sectionKey
  sourceSectionTitle.value = title
  sourceFindingId.value = findingId
  sourceDrawerVisible.value = true
}

onMounted(() => {
  void loadLatest()
})

onScopeDispose(() => {
  requestToken += 1
  clearRunPolling()
})
</script>

<style lang="scss" scoped src="./dashboard.scss"></style>
