<template>
  <main class="page page-with-nav process-detail-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="工序详情" class="process-nav" @click-left="goBack(router)" />

    <van-loading v-if="loading" class="page-loading" color="var(--ui-blue-600)" vertical>
      加载工序详情
    </van-loading>

    <section v-else-if="detailError" class="state-card state-error" role="alert">
      <strong>工序详情暂时无法加载</strong>
      <p>{{ detailError }}</p>
      <van-button
        data-testid="process-detail-retry"
        class="secondary-action"
        :disabled="actionLoading"
        @click="loadDetail"
      >重新加载</van-button>
    </section>

    <section v-else-if="task" class="detail-shell">
      <article class="process-hero">
        <div class="hero-heading">
          <div class="hero-copy">
            <span class="context-label">工序执行</span>
            <h1>{{ task.processName }}</h1>
            <p>{{ task.projectName || '项目名称不可用' }}</p>
          </div>
          <span class="status-pill" :data-tone="statusTone(task.status)">
            {{ statusText(task.status) }}
          </span>
        </div>

        <div class="progress-summary">
          <van-circle
            :current-rate="Number(task.progressPercent || 0)"
            :rate="Number(task.progressPercent || 0)"
            :speed="40"
            :stroke-width="72"
            color="#2878e8"
            layer-color="#e9eff7"
            size="112px"
          >
            <div class="van-circle__text">{{ formatPercent(task.progressPercent) }}</div>
          </van-circle>
          <div class="progress-copy">
            <span>当前完成进度</span>
            <strong>{{ formatPercent(task.progressPercent) }}</strong>
            <p>工序权重 {{ formatPercent(task.weightPercent) }}</p>
          </div>
        </div>

        <div class="schedule-strip" aria-label="计划周期">
          <div>
            <span>计划开始</span>
            <strong>{{ displayPlanDate(task.planStartDate) }}</strong>
          </div>
          <span class="schedule-line" aria-hidden="true"></span>
          <div>
            <span>计划完成</span>
            <strong>{{ displayPlanDate(task.planFinishDate) }}</strong>
          </div>
        </div>
      </article>

      <section class="detail-card" aria-labelledby="process-context-title">
        <div class="section-heading">
          <div>
            <span>任务上下文</span>
            <h2 id="process-context-title">项目与负责人</h2>
          </div>
        </div>
        <dl class="facts-grid">
          <div>
            <dt>工序编号</dt>
            <dd>{{ task.processCode || '未设置' }}</dd>
          </div>
          <div>
            <dt>项目名称</dt>
            <dd>{{ task.projectName || '项目名称不可用' }}</dd>
          </div>
          <div>
            <dt>项目编号</dt>
            <dd>{{ task.projectCode || '未设置' }}</dd>
          </div>
          <div>
            <dt>负责人</dt>
            <dd>{{ task.ownerUserName || (task.ownerUserId ? '负责人信息不可用' : '未分配') }}</dd>
          </div>
          <div>
            <dt>负责部门</dt>
            <dd>{{ task.ownerDeptName || (task.ownerDeptId ? '部门信息不可用' : '未分配') }}</dd>
          </div>
        </dl>
      </section>

      <section class="detail-card" aria-labelledby="process-timeline-title">
        <div class="section-heading">
          <div>
            <span>执行记录</span>
            <h2 id="process-timeline-title">实际进度</h2>
          </div>
        </div>
        <dl class="timeline-list">
          <div>
            <dt>开始时间</dt>
            <dd>{{ formatDateTime(task.startTime) }}</dd>
          </div>
          <div>
            <dt>完成时间</dt>
            <dd>{{ displayFinishTime(task) }}</dd>
          </div>
        </dl>
        <div v-if="task.remark" class="remark-panel">
          <strong>工序备注</strong>
          <p>{{ task.remark }}</p>
        </div>
      </section>

      <section class="action-card" aria-labelledby="process-actions-title">
        <div class="section-heading">
          <div>
            <span>可用操作</span>
            <h2 id="process-actions-title">处理当前工序</h2>
          </div>
          <p>操作项按当前状态和账号权限显示</p>
        </div>
        <div class="action-stack">
          <van-button
            v-if="task.status === 'in_progress'"
            class="primary-action"
            block
            icon="edit"
            :disabled="actionLoading"
            @click="openReport"
          >新增报工</van-button>
          <van-button
            class="secondary-action"
            block
            icon="orders-o"
            :disabled="actionLoading"
            @click="openReports"
          >报工记录</van-button>
          <van-button
            v-if="task.status === 'pending'"
            class="primary-action"
            block
            :disabled="actionLoading"
            :loading="actionLoading && activeAction === 'start'"
            @click="startTask"
          >开始工序</van-button>
          <van-button
            v-if="task.status === 'paused'"
            class="primary-action"
            block
            :disabled="actionLoading"
            :loading="actionLoading && activeAction === 'resume'"
            @click="startTask"
          >恢复工序</van-button>
          <van-button
            v-if="task.status === 'in_progress'"
            class="secondary-action"
            block
            :disabled="actionLoading"
            :loading="actionLoading && activeAction === 'pause'"
            @click="pauseTask"
          >暂停工序</van-button>
          <van-button
            v-if="task.status === 'in_progress'"
            class="primary-action"
            block
            :disabled="actionLoading || !canFinishTask"
            :loading="actionLoading && activeAction === 'finish'"
            @click="finishTask"
          >完成工序</van-button>
          <p v-if="task.status === 'in_progress' && !canFinishTask" class="action-hint">
            完成进度达到100%后可完成工序
          </p>
        </div>
      </section>
    </section>

    <van-empty v-else description="工序不存在或无权查看" />
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import { getMyProcessTask, normalizeLongId, type ProcessTask } from '@/api/mobileReport'
import { finishProcessTask, pauseProcessTask, startProcessTask } from '@/api/mobileProcess'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'

const route = useRoute()
const router = useRouter()
const task = ref<ProcessTask>()
const loading = ref(false)
const detailError = ref('')
const actionLoading = ref(false)
const activeAction = ref<'start' | 'resume' | 'pause' | 'finish'>()
const taskId = computed(() => normalizeLongId(route.query.id))
const canFinishTask = computed(() =>
  task.value?.status === 'in_progress' && Number(task.value.progressPercent || 0) >= 100
)
const loadDetail = async () => {
  if (taskId.value === null) {
    showFailToast('缺少工序信息')
    return false
  }
  loading.value = true
  detailError.value = ''
  try {
    const detail = await getMyProcessTask(taskId.value)
    const processTaskId = normalizeLongId(detail.id)
    if (processTaskId === null) throw new Error('工序 ID 无效')
    task.value = { ...detail, id: processTaskId }
    return true
  } catch {
    detailError.value = '工序详情加载失败，请重试'
    return false
  } finally {
    loading.value = false
  }
}

const openReport = () => {
  if (!task.value || task.value.status !== 'in_progress' || actionLoading.value) return
  const processTaskId = normalizeLongId(task.value.id)
  if (processTaskId === null) {
    showFailToast('工序 ID 无效')
    return
  }
  router.push({
    path: '/work-report/create',
    query: {
      processTaskId,
      processName: task.value.processName,
      projectName: task.value.projectName || '',
      progressPercent: task.value.progressPercent || 0
    }
  })
}

const openReports = () => {
  if (!task.value || actionLoading.value) return
  const processTaskId = normalizeLongId(task.value.id)
  if (processTaskId === null) {
    showFailToast('工序 ID 无效')
    return
  }
  router.push({ path: '/work-reports', query: { processTaskId } })
}

const runTaskAction = async (
  action: 'start' | 'resume' | 'pause' | 'finish',
  confirmation: Parameters<typeof confirmProjectAction>[0],
  request: (id: string) => Promise<unknown>,
  nextStatus: string,
  successMessage: string
) => {
  const currentTask = task.value
  if (!currentTask || actionLoading.value) return
  const currentTaskId = normalizeLongId(currentTask.id)
  if (currentTaskId === null) {
    showFailToast('工序 ID 无效')
    return
  }
  actionLoading.value = true
  activeAction.value = action
  try {
    const confirmed = await confirmProjectAction(confirmation)
    if (!confirmed) return
    await request(currentTaskId)
    task.value = { ...currentTask, status: nextStatus }
    const refreshed = await loadDetail()
    if (refreshed) showSuccessToast(successMessage)
  } finally {
    actionLoading.value = false
    activeAction.value = undefined
  }
}

const startTask = async () => {
  const currentTask = task.value
  if (!currentTask || (currentTask.status !== 'pending' && currentTask.status !== 'paused')) return
  const resuming = currentTask.status === 'paused'
  await runTaskAction(
    resuming ? 'resume' : 'start',
    {
      title: resuming ? '确认恢复工序' : '确认开始工序',
      message: resuming
        ? `确认恢复工序“${currentTask.processName}”？恢复后工序将进入进行中，可继续报工和完成。`
        : `确认开始工序“${currentTask.processName}”？开始后工序将进入进行中，可报工并完成。`,
      confirmButtonText: resuming ? '确认恢复' : '确认开始'
    },
    startProcessTask,
    'in_progress',
    resuming ? '工序已恢复' : '工序已开始'
  )
}

const pauseTask = async () => {
  const currentTask = task.value
  if (!currentTask || currentTask.status !== 'in_progress') return
  await runTaskAction(
    'pause',
    {
      title: '确认暂停工序',
      message: `确认暂停工序“${currentTask.processName}”？暂停后将停止当前执行，需恢复后才能继续报工和完成。`,
      confirmButtonText: '确认暂停'
    },
    pauseProcessTask,
    'paused',
    '工序已暂停'
  )
}

const finishTask = async () => {
  const currentTask = task.value
  if (!currentTask || currentTask.status !== 'in_progress') return
  if (Number(currentTask.progressPercent || 0) < 100) {
    showFailToast('完成进度达到100%后才能完成工序')
    return
  }
  await runTaskAction(
    'finish',
    {
      title: '确认完成工序',
      message: `确认完成工序“${currentTask.processName}”？完成后，非末序将提交给下一工序审核；最后一道工序将进入最终验收。请确认本工序已无问题。`,
      confirmButtonText: '确认完成'
    },
    (id) => finishProcessTask({ id, attachmentUrls: [], remark: '' }),
    'finished',
    '工序已完成'
  )
}

const statusText = (status?: string) => {
  const map: Record<string, string> = {
    pending: '待开工',
    in_progress: '进行中',
    paused: '暂停',
    pending_review: '待交接审核',
    finished: '已完工',
    rework: '返工',
    canceled: '已取消'
  }
  return status ? map[status] || '未知状态' : '未设置'
}

const statusTone = (status?: string) => ({
  pending: 'warning',
  in_progress: 'info',
  paused: 'warning',
  pending_review: 'warning',
  finished: 'success',
  rework: 'danger',
  canceled: 'muted'
}[status || ''] || 'muted')

const formatPercent = (value?: string) => {
  if (value === undefined || value === null) return '-'
  return `${formatDisplayNumber(value)}%`
}

const displayPlanDate = (value: unknown) => value == null || value === ''
  ? '未设置' : formatDisplayDate(value, '日期异常')

const formatDateTime = (value: unknown) => value == null || value === ''
  ? '未记录' : formatDisplayDateTime(value, '日期异常')

const displayFinishTime = (currentTask: ProcessTask) => {
  if (currentTask.finishTime != null && currentTask.finishTime !== '') {
    return formatDisplayDateTime(currentTask.finishTime, '日期异常')
  }
  if (currentTask.status === 'pending_review') return '待下道工序审核后记录'
  if (currentTask.status === 'finished') return '完成时间未记录'
  return '尚未完成'
}

onMounted(loadDetail)
</script>

<style scoped>
.process-detail-page {
  padding: calc(72px + env(safe-area-inset-top)) 12px calc(28px + env(safe-area-inset-bottom));
  background:
    linear-gradient(180deg, rgb(255 255 255 / 92%) 0, rgb(244 247 251 / 98%) 280px),
    var(--ui-canvas);
}

.process-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 97%);
}

.page-loading {
  margin-top: 72px;
}

.detail-shell {
  display: grid;
  gap: 12px;
}

.process-hero,
.detail-card,
.action-card,
.state-card {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.process-hero,
.detail-card,
.action-card {
  padding: 16px;
}

.hero-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.hero-copy {
  min-width: 0;
}

.context-label,
.section-heading span {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
}

.hero-copy h1 {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 23px;
  line-height: 1.3;
}

.hero-copy p {
  margin: 6px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.5;
}

.status-pill {
  flex: 0 0 auto;
  min-height: 26px;
  padding: 4px 10px;
  border-radius: 999px;
  color: var(--ui-text-secondary);
  background: var(--ui-canvas);
  font-size: 12px;
  font-weight: 700;
}

.status-pill[data-tone='info'] {
  color: var(--ui-info);
  background: rgb(40 120 232 / 10%);
}

.status-pill[data-tone='warning'] {
  color: var(--ui-warning);
  background: rgb(229 150 34 / 12%);
}

.status-pill[data-tone='success'] {
  color: var(--ui-success);
  background: rgb(31 157 106 / 11%);
}

.status-pill[data-tone='danger'] {
  color: var(--ui-danger);
  background: rgb(227 73 73 / 10%);
}

.progress-summary {
  display: grid;
  grid-template-columns: 112px minmax(0, 1fr);
  align-items: center;
  gap: 18px;
  margin-top: 18px;
  padding: 16px;
  border: 1px solid rgb(40 120 232 / 12%);
  border-radius: var(--ui-radius-md);
  background: rgb(247 250 255 / 96%);
}

.progress-summary :deep(.van-circle__text) {
  color: var(--ui-blue-600);
  font-family: var(--ui-font-number);
  font-size: 23px;
}

.progress-copy span,
.schedule-strip span,
.facts-grid dt,
.timeline-list dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.progress-copy strong {
  display: block;
  margin-top: 6px;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.progress-copy p {
  margin: 7px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.schedule-strip {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 40px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  padding: 12px;
  border-radius: var(--ui-radius-md);
  background: var(--ui-gold-050);
}

.schedule-strip > div:last-child {
  text-align: right;
}

.schedule-strip strong {
  display: block;
  margin-top: 4px;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 13px;
}

.schedule-line {
  height: 1px;
  background: var(--ui-gold-400);
}

.section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.section-heading h2 {
  margin: 4px 0 0;
  color: var(--ui-navy-950);
  font-size: 18px;
  line-height: 1.35;
}

.section-heading > p {
  max-width: 144px;
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.45;
  text-align: right;
}

.facts-grid,
.timeline-list {
  display: grid;
  gap: 8px;
  margin: 14px 0 0;
}

.facts-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.facts-grid div,
.timeline-list div {
  min-width: 0;
  padding: 11px 12px;
  border-left: 3px solid var(--ui-gold-400);
  background: var(--ui-gold-050);
}

.facts-grid dd,
.timeline-list dd {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 13px;
  font-weight: 700;
  line-height: 1.45;
}

.timeline-list {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.remark-panel {
  margin-top: 10px;
  padding: 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  background: rgb(247 250 255 / 96%);
}

.remark-panel strong {
  color: var(--ui-text);
  font-size: 13px;
}

.remark-panel p {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.state-card {
  padding: 16px;
}

.state-card strong {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.state-card p {
  margin: 6px 0 12px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.state-card :deep(.van-button) {
  min-height: 44px;
}

.state-error {
  border-color: rgb(227 73 73 / 30%);
}

.state-error strong {
  color: var(--ui-danger);
}

.state-info {
  border-color: rgb(40 120 232 / 24%);
  background: rgb(247 250 255 / 98%);
}

.action-stack {
  display: grid;
  gap: 10px;
  margin-top: 14px;
}

.action-stack :deep(.van-button) {
  min-height: 48px;
}

.action-hint {
  margin: -2px 2px 2px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
  text-align: center;
}

@media (min-width: 410px) {
  .process-detail-page {
    padding-right: 16px;
    padding-left: 16px;
  }
}

@media (max-width: 374px) {
  .progress-summary {
    grid-template-columns: 112px minmax(0, 1fr);
    gap: 12px;
    padding: 12px;
  }

  .facts-grid,
  .timeline-list {
    grid-template-columns: 1fr;
  }

  .section-heading > p {
    display: none;
  }
}
</style>
