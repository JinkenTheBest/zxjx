<template>
  <main class="page page-with-nav process-list-page" data-motion="page-enter">
    <van-nav-bar fixed title="我的工序" left-arrow left-text="返回" class="process-nav" @click-left="goBack(router)" />

    <section class="screen-intro" aria-labelledby="my-process-title">
      <span class="context-label">生产执行</span>
      <h1 id="my-process-title">我的工序与报工</h1>
      <p>按任务分类、项目或工序查找当前任务，进入详情处理开工、暂停、完工、验收与报工。</p>
      <div class="intro-flow" aria-label="工序处理流程">
        <span>接收任务</span>
        <i aria-hidden="true"></i>
        <span>执行报工</span>
        <i aria-hidden="true"></i>
        <span>交接验收</span>
      </div>
      <StatusCountCards
        v-if="statusQuery !== null"
        :states="processStates"
        :request="{ url: '/project/mobile/process-task/page', params: statusQuery }"
        :refresh-key="statusRefresh"
      />
    </section>

    <nav class="category-switch" aria-label="工序任务分类">
      <button
        v-for="category in taskCategories"
        :key="category.value"
        type="button"
        :class="{ active: activeCategory === category.value }"
        :data-testid="`process-category-${category.value}`"
        :aria-pressed="activeCategory === category.value"
        @click="changeCategory(category.value)"
      >{{ category.label }}</button>
    </nav>

    <section class="filter-panel" aria-labelledby="process-filter-title">
      <div class="section-heading">
        <div>
          <span>任务筛选</span>
          <h2 id="process-filter-title">快速定位工序</h2>
        </div>
        <p>所有条件均可选</p>
      </div>
      <div class="filter-grid">
        <ProjectSelectField
          id="process-filter-projectId"
          v-model="filters.projectId"
          class="filter-field"
          data-testid="process-filter-projectId"
          label="项目"
          placeholder="请选择或检索项目"
        />
        <label class="filter-field" for="process-filter-processCode">
          <span>工序编号</span>
          <input
            id="process-filter-processCode"
            v-model="filters.processCode"
            data-testid="process-filter-processCode"
            autocomplete="off"
            placeholder="请输入工序编号"
          />
        </label>
        <label class="filter-field" for="process-filter-processName">
          <span>工序名称</span>
          <input
            id="process-filter-processName"
            v-model="filters.processName"
            data-testid="process-filter-processName"
            autocomplete="off"
            placeholder="请输入工序名称"
          />
        </label>
      </div>
      <div class="filter-actions">
        <button type="button" class="primary-action" data-testid="process-search" @click="search">查询工序</button>
        <button type="button" class="secondary-action" data-testid="process-reset" @click="resetFilters">重置条件</button>
      </div>
      <p v-if="filterError" class="inline-error" role="alert">{{ filterError }}</p>
    </section>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <van-list
        v-model:loading="loading"
        :finished="finished"
        class="process-list"
        finished-text="没有更多工序"
        @load="loadList"
      >
        <section v-if="list.length > 0" class="task-list" aria-live="polite">
          <article
            v-for="task in list"
            :key="task.id"
            class="process-card"
            role="button"
            tabindex="0"
            :aria-label="`查看工序${task.processName}详情`"
            @click="openDetail(task)"
            @keyup.enter="openDetail(task)"
          >
            <div class="task-header">
              <div class="task-identity">
                <span class="record-label">{{ task.processCode || '未设置工序编号' }}</span>
                <h2>{{ task.processName }}</h2>
                <p>{{ task.projectName || '项目名称不可用' }}</p>
              </div>
              <span class="status-pill" :data-tone="statusTone(task.status)">
                {{ statusText(task.status) }}
              </span>
            </div>

            <div class="progress-block">
              <div class="progress-heading">
                <span>完成进度</span>
                <strong>{{ formatDisplayNumber(task.progressPercent || 0) }}%</strong>
              </div>
              <van-progress
                :percentage="Number(task.progressPercent || 0)"
                stroke-width="8"
                color="#2878e8"
                track-color="#e9eff7"
                :show-pivot="false"
              />
            </div>

            <dl class="task-facts">
              <div>
                <dt>项目编号</dt>
                <dd>{{ task.projectCode || '未设置' }}</dd>
              </div>
              <div>
                <dt>负责部门</dt>
                <dd>{{ task.ownerDeptName || (task.ownerDeptId ? '部门信息不可用' : '未分配') }}</dd>
              </div>
              <div>
                <dt>负责人</dt>
                <dd>{{ task.ownerUserName || (task.ownerUserId ? '负责人信息不可用' : '未分配') }}</dd>
              </div>
              <div>
                <dt>计划完成</dt>
                <dd>{{ displayPlanDate(task.planFinishDate) }}</dd>
              </div>
            </dl>

            <div class="card-actions">
              <van-button
                v-if="task.status === 'in_progress'"
                class="primary-action"
                block
                icon="edit"
                :aria-label="`新增报工（${task.processName}）`"
                @click.stop="openReport(task)"
              >新增报工</van-button>
              <van-button
                class="secondary-action"
                block
                icon="orders-o"
                :aria-label="`查看报工记录（${task.processName}）`"
                @click.stop="openReports(task)"
              >报工记录</van-button>
            </div>
          </article>
        </section>
      </van-list>

      <section v-if="loadError" class="state-card state-error" role="alert">
        <strong>工序列表暂时无法加载</strong>
        <p>{{ loadError }}</p>
        <button type="button" class="secondary-action" data-testid="process-retry" @click="retryLoad">
          重新加载
        </button>
      </section>
      <section v-if="!loading && !loadError && list.length === 0" class="state-card state-empty">
        <strong>暂无分配给你的工序</strong>
        <p>可调整筛选条件，或下拉刷新当前任务列表。</p>
      </section>
    </van-pull-refresh>

    <BottomTabs active="process" />
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast } from 'vant'

import BottomTabs from '@/views/components/BottomTabs.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import StatusCountCards from '@/components/StatusCountCards.vue'
import { getMyProcessTaskPage, normalizeLongId, type ProcessTask, type ProcessTaskQuery } from '@/api/mobileReport'
import { formatDisplayDate } from '@/utils/dateDisplay'

const router = useRouter()
const list = ref<ProcessTask[]>([])
const pageNo = ref(1)
const loading = ref(false)
const refreshing = ref(false)
const finished = ref(false)
const loadError = ref('')
const filterError = ref('')
const listContextVersion = ref(0)
const requestingContext = ref<number | null>(null)
type ProcessTaskCategory = NonNullable<ProcessTaskQuery['category']>
const taskCategories: Array<{ value: ProcessTaskCategory; label: string }> = [
  { value: 'unfinished', label: '未完工' },
  { value: 'pending', label: '待开始' },
  { value: 'finished', label: '已完工' }
]
const activeCategory = ref<ProcessTaskCategory>('unfinished')
const filters = reactive({
  projectId: '',
  processCode: '',
  processName: ''
})
const submittedFilters = ref({ ...filters })
const statusQuery = ref<Record<string, unknown> | null>(null)
const statusRefresh = ref(0)
const processStatusLabels: Record<string, string> = {
  pending: '待开工',
  in_progress: '进行中',
  paused: '暂停',
  pending_review: '待交接审核',
  finished: '已完工',
  rework: '返工',
  canceled: '已取消'
}
const processStates = Object.entries(processStatusLabels).map(([value, label]) => ({ value, label }))

const normalizeRecords = (data: { list?: ProcessTask[]; records?: ProcessTask[] }) => data.list || data.records || []

const errorMessage = (error: unknown) => error instanceof Error && error.message ? error.message : '工序列表加载失败，请重试'

const buildQuery = (values = submittedFilters.value) => {
  filterError.value = ''
  const query: ProcessTaskQuery = {
    pageNo: pageNo.value,
    pageSize: 10,
    category: activeCategory.value
  }
  if (values.projectId.trim()) {
    const projectId = normalizeLongId(values.projectId)
    if (projectId === null) {
      filterError.value = '所选项目无效，请重新选择'
      showFailToast('所选项目无效，请重新选择')
      return null
    }
    query.projectId = projectId
  }
  if (values.processCode.trim()) query.processCode = values.processCode.trim()
  if (values.processName.trim()) query.processName = values.processName.trim()
  return query
}

const loadList = async () => {
  const contextVersion = listContextVersion.value
  if (requestingContext.value === contextVersion) return
  const query = buildQuery()
  if (!query) {
    finished.value = true
    loading.value = false
    return
  }
  requestingContext.value = contextVersion
  loadError.value = ''
  try {
    const data = await getMyProcessTaskPage(query)
    if (contextVersion !== listContextVersion.value) return
    if (query.pageNo === 1) {
      statusQuery.value = {
        projectId: query.projectId,
        processCode: query.processCode,
        processName: query.processName
      }
      statusRefresh.value++
    }
    const records = normalizeRecords(data)
    list.value.push(...records)
    finished.value = list.value.length >= data.total || records.length === 0
    pageNo.value += 1
  } catch (error) {
    if (contextVersion === listContextVersion.value) {
      loadError.value = errorMessage(error)
      finished.value = true
    }
  } finally {
    if (requestingContext.value === contextVersion) requestingContext.value = null
    if (contextVersion === listContextVersion.value) {
      loading.value = false
      refreshing.value = false
    }
  }
}

const reload = () => {
  listContextVersion.value += 1
  list.value = []
  pageNo.value = 1
  finished.value = false
  loadError.value = ''
  loading.value = true
  void loadList()
}

const search = () => {
  if (!buildQuery(filters)) return
  submittedFilters.value = { ...filters }
  reload()
}

const changeCategory = (category: ProcessTaskCategory) => {
  if (activeCategory.value === category) return
  activeCategory.value = category
  reload()
}

const resetFilters = () => {
  filters.projectId = ''
  filters.processCode = ''
  filters.processName = ''
  filterError.value = ''
  search()
}

const retryLoad = () => {
  loadError.value = ''
  finished.value = false
  loading.value = true
  void loadList()
}

const onRefresh = () => {
  reload()
}

const routeLongId = (value: unknown) => {
  return normalizeLongId(value)
}

const openDetail = (task: ProcessTask) => {
  const id = routeLongId(task.id)
  if (id === null) {
    showFailToast('工序 ID 无效')
    return
  }
  router.push({ path: '/processes/detail', query: { id } })
}

const openReport = (task: ProcessTask) => {
  if (task.status !== 'in_progress') {
    showFailToast('当前工序需先开始或恢复后才能报工')
    return
  }
  const processTaskId = routeLongId(task.id)
  if (processTaskId === null) {
    showFailToast('工序 ID 无效')
    return
  }
  router.push({
    path: '/work-report/create',
    query: {
      processTaskId,
      processName: task.processName,
      projectName: task.projectName || '',
      progressPercent: task.progressPercent || 0
    }
  })
}

const openReports = (task: ProcessTask) => {
  const processTaskId = routeLongId(task.id)
  if (processTaskId === null) {
    showFailToast('工序 ID 无效')
    return
  }
  router.push({ path: '/work-reports', query: { processTaskId } })
}

const statusText = (status?: string) => {
  return status ? processStatusLabels[status] || '未知状态' : '未设置'
}

const displayPlanDate = (value: unknown) => value == null || value === ''
  ? '未设置' : formatDisplayDate(value, '日期异常')

const statusTone = (status?: string) => ({
  pending: 'warning',
  in_progress: 'info',
  paused: 'warning',
  pending_review: 'warning',
  finished: 'success',
  rework: 'danger',
  canceled: 'muted'
}[status || ''] || 'muted')
</script>

<style scoped>
.process-list-page {
  padding: calc(72px + env(safe-area-inset-top)) 12px calc(96px + env(safe-area-inset-bottom));
  background:
    linear-gradient(180deg, rgb(255 255 255 / 92%) 0, rgb(244 247 251 / 98%) 300px),
    var(--ui-canvas);
}

.process-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 97%);
}

.screen-intro,
.filter-panel,
.process-card,
.state-card {
  border: 1px solid var(--ui-border);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.screen-intro,
.filter-panel,
.process-card {
  border-radius: var(--ui-radius-lg);
}

.screen-intro {
  padding: 18px 16px 16px;
}

.context-label,
.section-heading span,
.record-label {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
}

.screen-intro h1 {
  margin: 6px 0 0;
  color: var(--ui-navy-950);
  font-size: 23px;
  line-height: 1.3;
}

.screen-intro p {
  margin: 8px 0 0;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.65;
}

.intro-flow {
  display: grid;
  grid-template-columns: auto 1fr auto 1fr auto;
  align-items: center;
  gap: 7px;
  margin-top: 15px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.intro-flow i {
  height: 1px;
  background: var(--ui-gold-400);
}

.filter-panel {
  margin: 12px 0;
  padding: 16px;
}

.category-switch {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 4px;
  margin: 12px 0;
  padding: 4px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: rgb(255 255 255 / 96%);
  box-shadow: var(--ui-shadow-card);
}

.category-switch button {
  min-height: 42px;
  padding: 0 8px;
  border: 0;
  border-radius: calc(var(--ui-radius-md) - 3px);
  color: var(--ui-text-secondary);
  background: transparent;
  font: inherit;
  font-size: 14px;
  font-weight: 700;
}

.category-switch button.active {
  color: #fff;
  background: linear-gradient(135deg, var(--ui-blue-500), var(--ui-blue-600));
  box-shadow: 0 5px 14px rgb(40 120 232 / 22%);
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

.section-heading p {
  margin: 2px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.filter-grid {
  display: grid;
  gap: 9px;
  margin-top: 14px;
}

.filter-field {
  display: grid;
  gap: 5px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.filter-field input,
.filter-field select {
  width: 100%;
  min-height: 46px;
  padding: 0 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-text);
  background: rgb(247 250 255 / 96%);
  font: inherit;
}

.filter-field input:focus,
.filter-field select:focus {
  border-color: var(--ui-blue-600);
  background: var(--ui-surface);
}

.filter-actions {
  display: grid;
  gap: 10px;
  margin-top: 14px;
}

.filter-actions button,
.state-card button {
  min-height: 46px;
  border-radius: var(--ui-radius-sm);
  font: inherit;
  font-weight: 700;
}

.inline-error {
  margin: 9px 0 0;
  color: var(--ui-danger);
  font-size: 13px;
}

.process-list {
  min-height: 120px;
}

.task-list {
  display: grid;
  gap: 12px;
}

.process-card {
  overflow: hidden;
  padding: 16px;
  cursor: pointer;
}

.process-card:focus-visible {
  outline: 2px solid var(--ui-blue-600);
  outline-offset: 2px;
}

.task-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.task-identity {
  min-width: 0;
}

.task-identity h2 {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 18px;
  line-height: 1.35;
}

.task-identity p {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text-secondary);
  font-size: 13px;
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

.progress-block {
  margin-top: 14px;
  padding: 12px;
  border: 1px solid rgb(40 120 232 / 12%);
  border-radius: var(--ui-radius-md);
  background: rgb(247 250 255 / 96%);
}

.progress-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.progress-heading strong {
  color: var(--ui-blue-600);
  font-family: var(--ui-font-number);
  font-size: 16px;
}

.task-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin: 12px 0 0;
}

.task-facts div {
  min-width: 0;
  padding: 10px 11px;
  border-left: 3px solid var(--ui-gold-400);
  background: var(--ui-gold-050);
}

.task-facts dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.task-facts dd {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 13px;
  font-weight: 700;
  line-height: 1.45;
}

.card-actions {
  display: grid;
  gap: 10px;
  margin-top: 14px;
}

.card-actions :deep(.van-button) {
  min-height: 48px;
}

.state-card {
  margin-top: 12px;
  padding: 16px;
  border-radius: var(--ui-radius-md);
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

.state-card button {
  min-width: 116px;
  padding: 0 14px;
}

.state-error {
  border-color: rgb(227 73 73 / 30%);
}

.state-error strong {
  color: var(--ui-danger);
}

.state-empty {
  text-align: center;
}

.state-empty p {
  margin-bottom: 0;
}

@media (min-width: 410px) {
  .process-list-page {
    padding-right: 16px;
    padding-left: 16px;
  }
}

@media (max-width: 374px) {
  .task-facts {
    grid-template-columns: 1fr;
  }

  .intro-flow {
    gap: 5px;
    font-size: 11px;
  }
}
</style>
