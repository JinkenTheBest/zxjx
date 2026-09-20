<template>
  <main class="page page-with-nav approval-list-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow left-text="返回" @click-left="goBack(router)" title="我的审批" class="luxury-nav" />

    <section class="workflow-header" data-test="approval-overview" data-testid="approval-overview">
      <div class="workflow-heading">
        <div>
          <p class="eyebrow">移动审批台</p>
          <h1 class="headline">审批任务</h1>
        </div>
        <span class="view-status">{{ activeTab === 'todo' ? '待处理' : '处理记录' }}</span>
      </div>
      <span class="workflow-code">Approval desk</span>
      <p class="supporting">按业务类型筛选待办或已办记录，进入详情后核对单据、流程与审批意见。</p>
      <div class="flow-track" aria-hidden="true">
        <span class="flow-node is-active" />
        <span class="flow-line" />
        <span class="flow-node" />
        <span class="flow-line" />
        <span class="flow-node" />
      </div>
      <div class="overview-metrics" aria-label="审批列表概览">
        <div>
          <span>{{ activeTab === 'todo' ? '待办数量' : '已办数量' }}</span>
          <strong>{{ total }}</strong>
        </div>
      </div>
    </section>

    <section class="approval-controls" data-test="approval-tab-summary" data-testid="approval-tab-summary">
      <p class="control-context">当前视图 · {{ activeTab === 'todo' ? '待处理' : '处理记录' }}</p>
      <van-tabs v-model:active="activeTab" class="apply-tabs" color="#2878e8" @change="reload">
        <van-tab title="待办" name="todo" />
        <van-tab title="已办" name="done" />
      </van-tabs>

      <div class="filter-heading">
        <div>
          <span>业务筛选</span>
          <strong>{{ activeTypeLabel }}</strong>
        </div>
        <button
          type="button"
          class="filter-reset"
          data-test="approval-filter-reset"
          data-testid="approval-filter-reset"
          :disabled="!applicationTypeFilter"
          @click="resetFilters"
        >重置</button>
      </div>
      <div class="filter-options" role="group" aria-label="按申请类型筛选">
        <button
          v-for="option in typeFilters"
          :key="option.value || 'all'"
          type="button"
          class="filter-chip"
          :class="{ active: applicationTypeFilter === option.value }"
          :aria-pressed="applicationTypeFilter === option.value"
          :data-test="`approval-filter-${option.value || 'all'}`"
          @click="selectType(option.value)"
        >{{ option.label }}</button>
      </div>
    </section>

    <van-pull-refresh
      v-model="refreshing"
      class="approval-results"
      :aria-busy="loading || refreshing"
      @refresh="reload"
    >
      <van-list
        v-model:loading="loading"
        :finished="finished"
        :finished-text="list.length ? '已加载全部审批记录' : ''"
        @load="loadList"
      >
        <article
          v-for="task in list"
          :key="`${activeTab}-${task.processInstanceId}-${task.taskId}`"
          class="task-card approval-task-card"
          data-test="approval-task-card"
          data-testid="approval-task-card"
          :data-state="task.approvalStatus || 'processing'"
        >
          <div class="task-header">
            <div class="task-identity">
              <span class="task-card-type" data-test="approval-card-type" data-testid="approval-card-type">
                {{ typeText(task.applicationType) }}
              </span>
              <h2 class="card-title">{{ task.applicationNo || task.taskName || '审批任务' }}</h2>
            </div>
            <span class="task-card-status" data-test="approval-card-status" data-testid="approval-card-status">
              <van-tag
                :color="statusColor(task.approvalStatus)"
                :text-color="statusTextColor(task.approvalStatus)"
              >{{ statusText(task.approvalStatus) }}</van-tag>
            </span>
          </div>

          <dl class="task-facts">
            <div>
              <dt>当前节点</dt>
              <dd>{{ task.taskName || '审批处理中' }}</dd>
            </div>
            <div>
              <dt>所属项目</dt>
              <dd>{{ relatedName(task.projectName, task.projectId) }}</dd>
            </div>
            <div>
              <dt>申请人</dt>
              <dd>{{ relatedName(task.applicantUserName, task.applicantUserId) }}</dd>
            </div>
            <div>
              <dt>{{ task.amount !== undefined ? '申请金额' : '创建时间' }}</dt>
              <dd>{{ task.amount !== undefined ? amountText(task.amount) : formatDisplayDateTime(task.createTime, task.createTime ? '时间异常' : '—') }}</dd>
            </div>
          </dl>

          <div class="task-footnote">
            <span>V{{ task.versionNo || 1 }}{{ task.latestFlag === false ? ' · 历史版本' : '' }}</span>
            <span v-if="task.aiRiskLevel">{{ riskText(task.aiRiskLevel) }}</span>
            <span v-else>{{ formatDisplayDateTime(task.createTime, task.createTime ? '时间异常' : '—') }}</span>
          </div>

          <div class="card-actions single-action">
            <van-button
              class="primary-action"
              block
              data-test="approval-open-detail"
              data-motion="pressable"
              :aria-label="`查看${task.applicationNo || task.taskName || '审批任务'}详情`"
              @click="openDetail(task)"
            >查看详情</van-button>
          </div>
        </article>
      </van-list>

      <section v-if="loadError" class="failure-card approval-failure" role="alert">
        <span class="state-kicker">加载失败</span>
        <strong>{{ loadError }}</strong>
        <p>当前筛选条件和已加载记录已保留，可重新加载这一页。</p>
        <van-button
          data-test="approval-retry"
          data-testid="approval-retry"
          data-motion="pressable"
          class="secondary-action"
          :disabled="loading"
          @click="retryLoad"
        >
          重新加载
        </van-button>
      </section>

      <section
        v-if="!loading && !loadError && list.length === 0"
        class="empty-state approval-empty"
        data-test="approval-empty-state"
        data-testid="approval-empty-state"
        role="status"
      >
        <span class="empty-mark" aria-hidden="true" />
        <strong>{{ applicationTypeFilter ? '当前筛选暂无审批任务' : '暂无审批任务' }}</strong>
        <p>{{ applicationTypeFilter ? '可重置筛选或切换待办/已办' : '可切换待办/已办或下拉刷新' }}</p>
      </section>
    </van-pull-refresh>

    <BottomTabs active="approval" />
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'

import BottomTabs from '@/views/components/BottomTabs.vue'
import {
  getApprovalDonePage,
  getApprovalTodoPage,
  type ApplyType,
  type ApprovalTask
} from '@/api/mobileApply'

type ApprovalTab = 'todo' | 'done'
type ApprovalTypeFilter = '' | ApplyType

const router = useRouter()
const activeTab = ref<ApprovalTab>('todo')
const applicationTypeFilter = ref<ApprovalTypeFilter>('')
const list = ref<ApprovalTask[]>([])
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const refreshing = ref(false)
const finished = ref(false)
const loadError = ref('')
let requestGeneration = 0
let requestSequence = 0
let activeRequest: {
  generation: number
  tab: ApprovalTab
  type: ApprovalTypeFilter
  requestId: number
} | undefined
let refreshQueued = false

const typeFilters: Array<{ label: string; value: ApprovalTypeFilter }> = [
  { label: '全部', value: '' },
  { label: '费用', value: 'cost_apply' },
  { label: '领料', value: 'material_requisition' },
  { label: '计划 / 外协', value: 'plan_approval' }
]

const activeTypeLabel = computed(() =>
  typeFilters.find((option) => option.value === applicationTypeFilter.value)?.label || '全部'
)

const normalizeRecords = (data: { list?: ApprovalTask[]; records?: ApprovalTask[] }) => data.list || data.records || []

const loadList = async () => {
  const generation = requestGeneration
  const tab = activeTab.value
  const type = applicationTypeFilter.value
  if (
    activeRequest &&
    activeRequest.generation === generation &&
    activeRequest.tab === tab &&
    activeRequest.type === type
  ) return
  const requestId = ++requestSequence
  activeRequest = { generation, tab, type, requestId }
  loading.value = true
  loadError.value = ''
  const query: Parameters<typeof getApprovalTodoPage>[0] = { pageNo: pageNo.value, pageSize: 10 }
  if (type) query.applicationType = type
  try {
    const data = tab === 'todo' ? await getApprovalTodoPage(query) : await getApprovalDonePage(query)
    if (
      generation !== requestGeneration ||
      tab !== activeTab.value ||
      type !== applicationTypeFilter.value
    ) return
    const records = normalizeRecords(data)
    list.value.push(...records)
    total.value = typeof data.total === 'number' ? data.total : list.value.length
    finished.value = list.value.length >= data.total || records.length === 0
    pageNo.value += 1
  } catch {
    if (
      generation !== requestGeneration ||
      tab !== activeTab.value ||
      type !== applicationTypeFilter.value
    ) return
    loadError.value = '审批任务加载失败，请重试'
    finished.value = true
  } finally {
    if (!activeRequest || activeRequest.requestId !== requestId) return
    activeRequest = undefined
    if (
      refreshQueued &&
      generation === requestGeneration &&
      tab === activeTab.value &&
      type === applicationTypeFilter.value
    ) {
      refreshQueued = false
      list.value = []
      total.value = 0
      pageNo.value = 1
      finished.value = false
      loadError.value = ''
      void loadList()
      return
    }
    loading.value = false
    refreshing.value = false
  }
}

const reload = () => {
  if (
    activeRequest &&
    activeRequest.generation === requestGeneration &&
    activeRequest.tab === activeTab.value &&
    activeRequest.type === applicationTypeFilter.value
  ) {
    refreshQueued = true
    refreshing.value = true
    return
  }
  requestGeneration += 1
  refreshQueued = false
  list.value = []
  total.value = 0
  pageNo.value = 1
  finished.value = false
  void loadList()
}

const selectType = (type: ApprovalTypeFilter) => {
  if (applicationTypeFilter.value === type) return
  applicationTypeFilter.value = type
  reload()
}

const resetFilters = () => {
  if (!applicationTypeFilter.value) return
  applicationTypeFilter.value = ''
  reload()
}

const retryLoad = () => {
  if (loading.value) return
  finished.value = false
  void loadList()
}

const openDetail = (task: ApprovalTask) => {
  router.push({
    path: '/approval/detail',
    query: {
      processInstanceId: task.processInstanceId,
      taskId: task.taskId || '',
      mode: activeTab.value
    }
  })
}

const typeText = (type?: ApplyType) => {
  const map: Record<ApplyType, string> = {
    cost_apply: '费用申请',
    material_requisition: '领料申请',
    plan_approval: '计划审批'
  }
  return type ? map[type] || '类型未知' : '业务审批'
}

const statusText = (status?: string) => {
  const map: Record<string, string> = {
    draft: '草稿',
    pending: '待审批',
    processing: '审批中',
    approved: '已通过',
    rejected: '已驳回',
    confirmed: '已通过',
    withdrawn: '已撤回',
    superseded: '已替代',
    canceled: '已取消',
    cancelled: '已取消'
  }
  return status ? map[status] || '状态未知' : '状态未知'
}
const statusColor = (status?: string) => {
  if (status === 'approved' || status === 'confirmed') return '#eef8f1'
  if (status === 'rejected') return '#fff0ed'
  if (status === 'withdrawn') return '#f3eee4'
  if (status === 'pending' || status === 'processing') return '#fff5df'
  return '#f6efe2'
}

const statusTextColor = (status?: string) => {
  if (status === 'approved' || status === 'confirmed') return '#237a4b'
  if (status === 'rejected' || status === 'withdrawn') return '#a8442d'
  return '#946a12'
}

const relatedName = (name: string | undefined, id: unknown) => name?.trim() || (id != null && id !== '' ? '名称不可用' : '—')

const amountText = (amount?: string | number) => amount == null || amount === '' ? '-' : `${formatDisplayNumber(amount)} 元`

const riskText = (risk?: string) => ({
  high: '高风险',
  medium: '中风险',
  low: '低风险',
  normal: '风险正常'
}[risk || ''] || (risk ? '风险等级未知' : '未评估'))

</script>

<style scoped>
.approval-list-page {
  background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%);
}

.workflow-header,
.approval-controls,
.approval-task-card,
.approval-failure,
.approval-empty {
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
}

.workflow-header {
  position: relative;
  overflow: hidden;
  padding: 18px 16px 15px;
}

.workflow-header::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%));
  content: "";
}

.workflow-heading,
.filter-heading,
.task-header,
.task-footnote {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.workflow-heading > div,
.task-identity {
  min-width: 0;
}

.workflow-header .eyebrow {
  margin-bottom: 5px;
  color: var(--ui-gold-700);
  font-size: 12px;
}

.workflow-header .headline {
  font-size: clamp(23px, 7vw, 28px);
}

.view-status,
.workflow-code,
.task-card-type {
  display: inline-flex;
  align-items: center;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.view-status {
  min-height: 30px;
  flex-shrink: 0;
  padding: 5px 10px;
  background: rgb(40 120 232 / 9%);
  color: var(--ui-blue-600);
}

.workflow-code {
  min-height: 24px;
  margin-top: 10px;
  padding: 3px 9px;
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
  letter-spacing: .04em;
}

.workflow-header .supporting {
  max-width: 38rem;
  margin-top: 10px;
}

.flow-track {
  display: grid;
  grid-template-columns: 12px 1fr 12px 1fr 12px;
  align-items: center;
  margin-top: 15px;
}

.flow-node {
  width: 10px;
  height: 10px;
  border: 2px solid #c8d3e1;
  border-radius: 50%;
  background: white;
}

.flow-node.is-active {
  border-color: var(--ui-gold-600);
  background: var(--ui-gold-600);
  box-shadow: 0 0 0 4px rgb(200 138 36 / 12%);
}

.flow-line {
  height: 1px;
  background: linear-gradient(90deg, var(--ui-gold-400), #d7e0eb);
}

.overview-metrics {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  margin-top: 15px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
}

.overview-metrics div {
  min-width: 0;
  padding: 11px 8px;
  text-align: center;
}

.overview-metrics div + div {
  border-left: 1px solid var(--ui-border);
}

.overview-metrics span,
.overview-metrics strong {
  display: block;
}

.overview-metrics span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.overview-metrics strong {
  margin-top: 4px;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 18px;
  overflow-wrap: anywhere;
}

.approval-controls {
  margin: 12px 0;
  padding: 8px 12px 12px;
}

.control-context {
  margin: 2px 4px 4px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.apply-tabs {
  overflow: hidden;
  border-radius: var(--ui-radius-md);
}

.apply-tabs :deep(.van-tabs__wrap),
.apply-tabs :deep(.van-tab) {
  min-height: 48px;
}

.filter-heading {
  align-items: center;
  margin-top: 11px;
  padding-top: 12px;
  border-top: 1px solid var(--ui-border);
}

.filter-heading span,
.filter-heading strong {
  display: block;
}

.filter-heading span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.filter-heading strong {
  margin-top: 3px;
  color: var(--ui-text);
  font-size: 14px;
}

.filter-reset,
.filter-chip {
  min-height: 48px;
  border-radius: var(--ui-radius-sm);
  font: inherit;
  font-weight: 700;
  touch-action: manipulation;
}

.filter-reset {
  min-width: 72px;
  border: 1px solid rgb(40 120 232 / 24%);
  background: #f7faff;
  color: var(--ui-blue-600);
}

.filter-reset:disabled {
  color: var(--ui-text-disabled);
  background: #f6f8fb;
}

.filter-options {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-top: 10px;
}

.filter-chip {
  min-width: 0;
  padding: 0 8px;
  border: 1px solid var(--ui-border);
  background: white;
  color: var(--ui-text-secondary);
}

.filter-chip.active {
  border-color: rgb(40 120 232 / 42%);
  background: rgb(40 120 232 / 8%);
  color: var(--ui-blue-600);
}

.approval-results {
  min-height: 180px;
}

.approval-task-card {
  position: relative;
  overflow: hidden;
  margin-bottom: 12px;
  padding: 15px 14px 14px 17px;
}

.approval-task-card::before {
  position: absolute;
  top: 14px;
  bottom: 14px;
  left: 0;
  width: 3px;
  border-radius: 0 3px 3px 0;
  background: var(--ui-blue-600);
  content: "";
}

.approval-task-card[data-state="approved"]::before,
.approval-task-card[data-state="confirmed"]::before {
  background: var(--ui-success);
}

.approval-task-card[data-state="rejected"]::before,
.approval-task-card[data-state="withdrawn"]::before {
  background: var(--ui-danger);
}

.task-card-type {
  min-height: 25px;
  padding: 3px 8px;
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
}

.task-identity .card-title {
  margin-top: 8px;
  font-size: 17px;
}

.task-card-status {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
}

.task-card-status :deep(.van-tag) {
  border-color: transparent;
}

.task-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 9px;
  margin: 14px 0 0;
}

.task-facts div {
  min-width: 0;
  padding: 10px;
  border: 1px solid var(--ui-border);
  border-radius: 10px;
  background: #f9fbfe;
}

.task-facts dt,
.task-facts dd {
  margin: 0;
}

.task-facts dt {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.task-facts dd {
  margin-top: 5px;
  color: var(--ui-text);
  font-size: 13px;
  font-weight: 700;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.task-footnote {
  align-items: center;
  margin-top: 11px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.45;
}

.task-footnote span {
  min-width: 0;
  overflow-wrap: anywhere;
}

.single-action {
  grid-template-columns: 1fr;
  margin-top: 13px;
}

.single-action :deep(.van-button),
.approval-failure :deep(.van-button) {
  min-height: 48px;
}

.approval-failure,
.approval-empty {
  display: grid;
  gap: 8px;
  padding: 22px 16px;
}

.approval-failure {
  border-color: rgb(227 73 73 / 28%);
  color: var(--ui-danger);
}

.approval-failure p,
.approval-empty p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.state-kicker {
  color: var(--ui-danger);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: .08em;
}

.approval-empty {
  justify-items: center;
  border-style: dashed;
  text-align: center;
}

.empty-mark {
  position: relative;
  width: 44px;
  height: 44px;
  border: 1px solid rgb(40 120 232 / 24%);
  border-radius: 50%;
  background: rgb(40 120 232 / 6%);
}

.empty-mark::before,
.empty-mark::after {
  position: absolute;
  top: 21px;
  width: 12px;
  height: 2px;
  background: var(--ui-blue-600);
  content: "";
}

.empty-mark::before { left: 9px; }
.empty-mark::after { right: 9px; }

.approval-empty strong {
  color: var(--ui-text);
  font-size: 16px;
}

@media (max-width: 374px) {
  .approval-list-page {
    padding-right: 12px;
    padding-left: 12px;
  }

  .workflow-header,
  .approval-controls {
    padding-right: 12px;
    padding-left: 12px;
  }

  .filter-options {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .task-facts {
    gap: 7px;
  }
}

@media (min-width: 410px) {
  .approval-list-page {
    padding-right: 18px;
    padding-left: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .approval-task-card,
  .filter-chip,
  .filter-reset {
    transition: none;
  }
}
</style>
