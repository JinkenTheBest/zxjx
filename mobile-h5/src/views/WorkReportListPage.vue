<template>
  <main class="page page-with-nav report-list-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow left-text="返回" @click-left="goBack(router)" title="报工记录" class="list-nav" />

    <section class="hero-panel" aria-label="报工记录概览">
      <p class="eyebrow">生产记录</p>
      <h1 class="headline">报工记录</h1>
      <p class="supporting">按项目、日期和状态查找报工，核对工时与现场进展。</p>
    </section>

    <section class="filter-panel" aria-label="报工筛选">
      <header class="section-heading">
        <div>
          <span class="section-kicker">筛选条件</span>
          <h2>查找报工记录</h2>
        </div>
      </header>
      <div class="filter-grid">
        <ProjectSelectField
          id="work-report-filter-projectId"
          v-model="filters.projectId"
          class="filter-field"
          data-testid="work-report-filter-projectId"
          label="项目"
          placeholder="请选择或检索项目"
        />
        <label v-if="isDepartmentLeader" class="filter-field" for="work-report-filter-processTaskId">
          <span>工序任务 ID</span>
          <input id="work-report-filter-processTaskId" v-model="filters.processTaskId" data-testid="work-report-filter-processTaskId" inputmode="numeric" autocomplete="off" placeholder="可选" />
        </label>
        <label v-if="isDepartmentLeader" class="filter-field" for="work-report-filter-reportDeptId">
          <span>报工部门</span>
          <select id="work-report-filter-reportDeptId" v-model="filters.reportDeptId" data-testid="work-report-filter-reportDeptId">
            <option value="">不限部门</option>
            <option v-for="dept in ledDepartments" :key="String(dept.id)" :value="String(dept.id)">{{ dept.name }}</option>
          </select>
        </label>
        <label class="filter-field" for="work-report-filter-status">
          <span>状态</span>
          <select id="work-report-filter-status" v-model="filters.status" data-testid="work-report-filter-status">
            <option value="">全部状态</option>
            <option value="normal">正常</option>
            <option value="revoked">已撤销</option>
          </select>
        </label>
        <label class="filter-field" for="work-report-filter-reportDateBegin">
          <span>开始日期</span>
          <input id="work-report-filter-reportDateBegin" v-model="filters.reportDateBegin" data-testid="work-report-filter-reportDateBegin" type="date" />
        </label>
        <label class="filter-field" for="work-report-filter-reportDateEnd">
          <span>结束日期</span>
          <input id="work-report-filter-reportDateEnd" v-model="filters.reportDateEnd" data-testid="work-report-filter-reportDateEnd" type="date" />
        </label>
      </div>
      <div class="filter-actions">
        <button type="button" class="primary-action" data-testid="work-report-search" @click="search">查询</button>
        <button type="button" class="secondary-action" data-testid="work-report-reset" @click="resetFilters">重置</button>
      </div>
      <p v-if="filterError" class="filter-error" role="alert">{{ filterError }}</p>
      <div v-if="departmentError" class="filter-error" role="alert">
        <span>{{ departmentError }}</span>
        <button type="button" class="secondary-action" :disabled="departmentLoading" @click="loadDepartments">重试</button>
      </div>
    </section>

    <header class="results-heading">
      <div>
        <span class="section-kicker">报工记录</span>
        <h2>现场进度</h2>
      </div>
      <span>每页 10 条</span>
    </header>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <van-list v-model:loading="loading" :finished="finished" finished-text="没有更多报工" @load="loadList">
        <article v-for="report in list" :key="String(report.id)" class="report-card">
          <div class="task-header">
            <div>
              <h2 class="card-title">{{ report.projectName || '项目名称暂不可用' }}</h2>
              <p class="report-date">报工日期：{{ displayReportDate(report.rawReportDate === undefined ? report.reportDate : report.rawReportDate) }}</p>
            </div>
            <span class="status-chip" :data-tone="report.status === 'revoked' ? 'muted' : 'success'">
              {{ reportStatusText(report.status) }}
            </span>
          </div>
          <div class="progress-summary">
            <div>
              <span>本次报工后进度</span>
              <strong>{{ formatDisplayNumber(report.progressPercent) }}%</strong>
            </div>
            <div class="progress-track" aria-hidden="true">
              <span :style="{ width: progressWidth(report.progressPercent) }"></span>
            </div>
          </div>
          <dl class="report-facts">
            <div><dt>项目编号</dt><dd>{{ report.projectCode || '—' }}</dd></div>
            <div><dt>工序</dt><dd>{{ report.processName || (report.processTaskId ? '工序名称不可用' : '—') }}</dd></div>
            <div><dt>报工人</dt><dd>{{ report.reportUserName || (report.reportUserId ? '人员名称不可用' : '—') }}</dd></div>
            <div><dt>报工部门</dt><dd>{{ report.reportDeptName || (report.reportDeptId ? '部门名称不可用' : '—') }}</dd></div>
            <div><dt>工时</dt><dd>工时：{{ formatDisplayNumber(report.workHours) }} 小时</dd></div>
            <div><dt>完成数量</dt><dd>{{ report.completedQty == null ? '—' : formatDisplayNumber(report.completedQty) }}</dd></div>
          </dl>
          <p class="report-content">{{ displayReportText(report, report.reportContent) }}</p>
          <div v-if="report.problemDesc || report.nextPlan" class="report-notes">
            <p v-if="report.problemDesc"><strong>问题说明</strong>{{ displayReportText(report, report.problemDesc) }}</p>
            <p v-if="report.nextPlan"><strong>下一步计划</strong>{{ displayReportText(report, report.nextPlan) }}</p>
          </div>
          <button
            v-if="hasLongText(report)"
            type="button"
            class="report-expand"
            :aria-expanded="expandedReportIds.has(String(report.id))"
            @click="toggleReportText(report)"
          >{{ expandedReportIds.has(String(report.id)) ? '收起全文' : '展开全文' }}</button>
          <FileUploadField
            v-if="report.attachmentUrls?.length"
            :model-value="report.attachmentUrls"
            class="report-attachments"
            label="现场照片"
            multiple
            readonly
          />
          <van-button
            v-if="report.status !== 'revoked' && canUpdateWorkReport"
            class="secondary-action edit-button"
            :aria-label="`编辑${report.projectName || '项目'}的${report.processName || '工序'}报工记录`"
            :data-testid="`work-report-edit-${String(report.id)}`"
            @click="openEditReport(report)"
          >编辑报工</van-button>
        </article>
      </van-list>
      <div v-if="loadError" class="filter-error load-error" role="alert">
        <span>{{ loadError }}</span>
        <button type="button" class="secondary-action" data-testid="work-report-retry" @click="retryLoad">重试</button>
      </div>
      <div v-if="!loading && !loadError && list.length === 0" class="empty-state">暂无报工记录</div>
    </van-pull-refresh>

    <section class="report-overview" aria-labelledby="report-list-title">
      <div class="overview-copy">
        <span class="overview-icon" aria-hidden="true"><van-icon name="records-o" /></span>
        <div>
          <h1 id="report-list-title">我的报工</h1>
          <p>按工序记录工时、完成数量、进度与现场情况。</p>
        </div>
      </div>
      <van-button
        v-if="canCreateWorkReport"
        class="primary-action create-button"
        icon="plus"
        aria-label="新增报工"
        @click="openCreateReport"
      >新增报工</van-button>
    </section>

    <BottomTabs active="reports" />
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast } from 'vant'

import BottomTabs from '@/views/components/BottomTabs.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import { getMyWorkReportPage, normalizeLongId, type WorkReport, type WorkReportQuery } from '@/api/mobileReport'
import FileUploadField from '@/components/FileUploadField.vue'
import { hasStoredPermission } from '@/utils/permissions'
import { getMyLedDepartments, type LedDeptOption } from '@/api/auth'
import { formatDisplayDate } from '@/utils/dateDisplay'

type WorkReportRecord = WorkReport

const route = useRoute()
const router = useRouter()
const list = ref<WorkReportRecord[]>([])
const expandedReportIds = reactive(new Set<string>())
const reportPreviewLength = 120
const hasLongText = (report: WorkReportRecord) =>
  [report.reportContent, report.problemDesc, report.nextPlan].some((text) => (text?.length || 0) > reportPreviewLength)
const displayReportText = (report: WorkReportRecord, text?: string) => {
  if (!text || expandedReportIds.has(String(report.id)) || text.length <= reportPreviewLength) return text || ''
  return `${text.slice(0, reportPreviewLength)}…`
}
const toggleReportText = (report: WorkReportRecord) => {
  const id = String(report.id)
  if (expandedReportIds.has(id)) expandedReportIds.delete(id)
  else expandedReportIds.add(id)
}
const pageNo = ref(1)
const loading = ref(false)
const refreshing = ref(false)
const finished = ref(false)
const loadError = ref('')
const filterError = ref('')
const listContextVersion = ref(0)
const requestingContext = ref<number | null>(null)
const failedRequestMode = ref<'replace' | 'append' | null>(null)
const canCreateWorkReport = hasStoredPermission('project:work-report:create')
const canUpdateWorkReport = hasStoredPermission('project:work-report:update')
const rawProcessTaskId = route.query.processTaskId
const ledDepartments = ref<LedDeptOption[]>([])
const departmentError = ref('')
const departmentLoading = ref(false)
const isDepartmentLeader = computed(() => ledDepartments.value.length > 0)

const recentWeek = () => {
  const end = new Date()
  const begin = new Date(end)
  begin.setDate(begin.getDate() - 6)
  const format = (date: Date) =>
    `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  return { reportDateBegin: format(begin), reportDateEnd: format(end) }
}

const filters = reactive({
  projectId: '',
  processTaskId: rawProcessTaskId === undefined ? '' : String(rawProcessTaskId),
  reportDeptId: '',
  ...recentWeek(),
  status: ''
})

const loadDepartments = async () => {
  if (departmentLoading.value) return
  departmentLoading.value = true
  departmentError.value = ''
  try {
    ledDepartments.value = await getMyLedDepartments()
    if (!ledDepartments.value.some((dept) => String(dept.id) === filters.reportDeptId)) {
      filters.reportDeptId = ''
    }
  } catch {
    ledDepartments.value = []
    filters.reportDeptId = ''
    departmentError.value = '部门负责人信息加载失败，暂无法显示负责人筛选，请重试'
  } finally {
    departmentLoading.value = false
  }
}

onMounted(loadDepartments)

const normalizeRecords = (data: { list?: WorkReport[]; records?: WorkReport[] }) =>
  (data.list || data.records || []) as WorkReportRecord[]

const errorMessage = (error: unknown) => error instanceof Error && error.message ? error.message : '报工列表加载失败，请重试'

const buildLongFilter = (value: string, label: string) => {
  if (!value.trim()) return undefined
  const normalized = normalizeLongId(value)
  if (normalized === null) {
    const message = label === '工序标识' ? '工序标识无效' : `${label} 无效`
    filterError.value = message
    showFailToast(message)
    return null
  }
  return normalized
}

const buildQuery = (requestedPageNo = pageNo.value) => {
  filterError.value = ''
  const projectId = buildLongFilter(filters.projectId, '项目 ID')
  const processTaskId = buildLongFilter(filters.processTaskId, '工序标识')
  const reportDeptId = isDepartmentLeader.value ? buildLongFilter(filters.reportDeptId, '报工部门') : undefined
  if (projectId === null || processTaskId === null || reportDeptId === null) return null
  if (filters.reportDateBegin && filters.reportDateEnd && filters.reportDateBegin > filters.reportDateEnd) {
    filterError.value = '开始日期不能晚于结束日期'
    return null
  }
  const query: WorkReportQuery = { pageNo: requestedPageNo, pageSize: 10 }
  if (projectId) query.projectId = projectId
  if (processTaskId) query.processTaskId = processTaskId
  if (reportDeptId) query.reportDeptId = reportDeptId
  if (filters.reportDateBegin) query.reportDateBegin = filters.reportDateBegin
  if (filters.reportDateEnd) query.reportDateEnd = filters.reportDateEnd
  if (filters.status.trim()) query.status = filters.status.trim()
  return query
}

const loadList = async (options: { replace?: boolean } = {}) => {
  const contextVersion = listContextVersion.value
  if (requestingContext.value === contextVersion) return
  if (loadError.value) return
  const replace = options.replace === true
  const requestPageNo = replace ? 1 : pageNo.value
  const query = buildQuery(requestPageNo)
  if (!query) {
    failedRequestMode.value = null
    loading.value = false
    refreshing.value = false
    return
  }
  requestingContext.value = contextVersion
  loadError.value = ''
  failedRequestMode.value = null
  try {
    const data = await getMyWorkReportPage(query)
    if (contextVersion !== listContextVersion.value) return
    const records = normalizeRecords(data)
    const nextList = replace ? records : [...list.value, ...records]
    list.value = nextList
    finished.value = nextList.length >= data.total || records.length === 0
    pageNo.value = requestPageNo + 1
    failedRequestMode.value = null
  } catch (error) {
    if (contextVersion === listContextVersion.value) {
      loadError.value = errorMessage(error)
      failedRequestMode.value = replace ? 'replace' : 'append'
    }
  } finally {
    if (requestingContext.value === contextVersion) requestingContext.value = null
    if (contextVersion === listContextVersion.value) {
      loading.value = false
      refreshing.value = false
    }
  }
}

const openCreateReport = () => {
  if (!canCreateWorkReport) return
  if (!filters.processTaskId) {
    router.push('/processes')
    return
  }
  const processTaskId = normalizeLongId(filters.processTaskId)
  if (processTaskId === null) {
    showFailToast('工序标识无效')
    return
  }
  router.push({ path: '/work-report/create', query: { processTaskId } })
}

const openEditReport = (report: WorkReportRecord) => {
  if (!canUpdateWorkReport || report.status === 'revoked') return
  const reportId = normalizeLongId(report.id)
  const processTaskId = normalizeLongId(report.processTaskId)
  if (!reportId || !processTaskId) {
    showFailToast('报工记录标识无效')
    return
  }
  router.push({
    path: '/work-report/create',
    query: {
      reportId,
      processTaskId,
      progressPercent: String(report.progressPercent)
    }
  })
}

const reportStatusText = (status?: string) => ({
  normal: '正常',
  revoked: '已撤销'
}[status || ''] || (status ? '未知状态' : '正常'))

const displayReportDate = (value: unknown) => value == null || value === ''
  ? '未填写' : formatDisplayDate(value, '日期异常')

const progressWidth = (value: string) => {
  const match = /^(\d+)(?:\.(\d+))?$/.exec(String(value).trim())
  if (!match) return '0%'
  const integerPart = match[1].replace(/^0+/, '') || '0'
  if (integerPart.length > 3 || (integerPart.length === 3 && integerPart >= '100')) return '100%'
  return `${integerPart}${match[2] ? `.${match[2]}` : ''}%`
}

const reload = () => {
  listContextVersion.value += 1
  loadError.value = ''
  failedRequestMode.value = null
  loading.value = true
  void loadList({ replace: true })
}

const search = () => reload()

const resetFilters = () => {
  filters.projectId = ''
  filters.processTaskId = ''
  filters.reportDeptId = ''
  Object.assign(filters, recentWeek())
  filters.status = ''
  filterError.value = ''
  reload()
}

const retryLoad = () => {
  const replace = failedRequestMode.value === 'replace'
  loadError.value = ''
  loading.value = true
  void loadList({ replace })
}

const onRefresh = () => {
  reload()
}
</script>

<style scoped>
.report-list-page {
  padding: calc(64px + env(safe-area-inset-top)) 12px calc(92px + env(safe-area-inset-bottom));
  background:
    radial-gradient(circle at 0 0, rgb(40 120 232 / 8%), transparent 26%),
    var(--ui-canvas);
}

.list-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
  backdrop-filter: blur(14px);
}

.list-nav :deep(.van-nav-bar__title) {
  color: var(--ui-navy-950);
  font-size: 18px;
  font-weight: 700;
}

.report-overview,
.filter-panel,
.report-card,
.load-error,
.empty-state {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.report-overview {
  display: grid;
  gap: 14px;
  margin: 16px 0 12px;
  padding: 16px;
  background:
    linear-gradient(115deg, rgb(40 120 232 / 7%), transparent 58%),
    var(--ui-surface);
}

.overview-copy {
  display: flex;
  align-items: center;
  gap: 12px;
}

.overview-icon {
  display: grid;
  flex: 0 0 auto;
  width: 46px;
  height: 46px;
  place-items: center;
  border-radius: 14px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 10%);
  font-size: 25px;
}

.report-overview h1,
.section-heading h2,
.results-heading h2 {
  margin: 0;
  color: var(--ui-navy-950);
}

.report-overview h1 {
  font-size: 20px;
}

.report-overview p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.create-button {
  min-height: 48px;
  border-radius: 9px;
}

.filter-panel {
  margin: 14px 0 12px;
  padding: 14px;
}

.section-heading,
.results-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.section-heading {
  margin-bottom: 12px;
  padding-bottom: 11px;
  border-bottom: 1px solid var(--ui-border);
}

.section-heading h2,
.results-heading h2 {
  margin-top: 3px;
  font-size: 16px;
}

.results-heading > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.section-kicker {
  color: var(--ui-blue-600);
  font-size: 11px;
  font-weight: 700;
}

.filter-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 9px;
}

.filter-field {
  display: grid;
  min-width: 0;
  gap: 6px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.filter-field input,
.filter-field select {
  box-sizing: border-box;
  min-width: 0;
  width: 100%;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-text);
  background: #f8fbff;
  font: 14px/1 var(--ui-font-body);
}

.filter-field input:focus,
.filter-field select:focus {
  border-color: var(--ui-blue-600);
  outline: 2px solid rgb(40 120 232 / 14%);
  outline-offset: 1px;
}

.filter-actions {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 10px;
  margin-top: 12px;
}

.filter-actions button {
  min-height: 48px;
  border-radius: 9px;
  font: 700 14px/1 var(--ui-font-body);
}

.filter-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 10px 0 0;
  color: var(--ui-danger);
  font-size: 13px;
  line-height: 1.5;
}

.filter-error .secondary-action {
  flex: 0 0 auto;
  min-height: 44px;
  padding: 0 12px;
}

.results-heading {
  margin: 18px 2px 10px;
}

.report-card {
  margin-bottom: 10px;
  padding: 14px;
}

.task-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.task-header > div {
  min-width: 0;
}

.report-number {
  display: block;
  margin-bottom: 3px;
  color: var(--ui-text-secondary);
  font: 500 11px/1.4 var(--ui-font-number);
}

.task-header .card-title {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 24px;
  font-weight: 800;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.report-date {
  margin: 8px 0 4px;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.5;
}

.status-chip {
  display: inline-flex;
  flex: 0 0 auto;
  min-height: 28px;
  align-items: center;
  padding: 0 10px;
  border-radius: 999px;
  color: var(--ui-success);
  background: rgb(31 157 106 / 10%);
  font-size: 12px;
  font-weight: 700;
}

.status-chip[data-tone="muted"] {
  color: var(--ui-text-secondary);
  background: #edf1f6;
}

.progress-summary {
  margin-top: 14px;
  padding: 12px;
  border-radius: var(--ui-radius-md);
  background: #f5f8fd;
}

.progress-summary > div:first-child {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.progress-summary span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.progress-summary strong {
  color: var(--ui-blue-600);
  font: 700 18px/1 var(--ui-font-number);
}

.progress-track {
  overflow: hidden;
  height: 6px;
  margin-top: 9px;
  border-radius: 999px;
  background: #dfe7f1;
}

.progress-track span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--ui-blue-600), var(--ui-blue-500));
}

.report-facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 1px;
  overflow: hidden;
  margin: 12px 0 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-border);
}

.report-facts div {
  min-width: 0;
  padding: 10px;
  background: #fff;
}

.report-facts dt,
.report-facts dd {
  margin: 0;
}

.report-facts dt {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.report-facts dd {
  margin-top: 4px;
  color: var(--ui-text);
  font: 600 12px/1.45 var(--ui-font-number);
  overflow-wrap: anywhere;
}

.report-content {
  margin: 12px 0 0;
  padding-left: 11px;
  border-left: 3px solid var(--ui-gold-400);
  color: var(--ui-text);
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.report-notes {
  display: grid;
  gap: 8px;
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: var(--ui-radius-sm);
  background: var(--ui-gold-050);
}

.report-notes p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.report-expand {
  min-height: 44px;
  padding: 0 8px;
  border: 0;
  color: var(--ui-blue-600);
  background: transparent;
  font: 600 14px/1.5 var(--ui-font-body);
  cursor: pointer;
}

.report-notes strong {
  margin-right: 8px;
  color: var(--ui-gold-700);
}

.report-attachments {
  margin-top: 12px;
}

.edit-button {
  width: 100%;
  min-height: 46px;
  margin-top: 12px;
}

.load-error,
.empty-state {
  padding: 18px;
}

.load-error {
  border-color: rgb(227 73 73 / 25%);
  background: #fff7f7;
}

.empty-state {
  margin: 10px 0;
  color: var(--ui-text-secondary);
  text-align: center;
}

@media (min-width: 410px) {
  .report-list-page {
    padding-right: 16px;
    padding-left: 16px;
  }

  .filter-grid {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 359px) {
  .section-heading,
  .results-heading,
  .task-header {
    flex-direction: column;
  }

  .filter-actions,
  .report-facts {
    grid-template-columns: 1fr;
  }

  .filter-error {
    align-items: flex-start;
    flex-direction: column;
  }
}

@media (prefers-reduced-motion: reduce) {
  .report-card,
  .progress-track span {
    transition: none;
  }
}
</style>
