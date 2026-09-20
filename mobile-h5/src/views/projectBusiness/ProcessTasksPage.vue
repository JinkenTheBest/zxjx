<template>
  <main class="project-business">
    <template v-if="!generateVisible && !assignVisible && !detailVisible">
      <van-nav-bar title="工序任务管理" left-arrow @click-left="goBack(router)" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">生产工作台</span>
            <h1>工序任务管理</h1>
          </div>
          <span class="project-status">业务管理</span>
        </div>
        <p>查看工序执行进度，按项目安排生产任务。</p>
        <StatusCountCards
          :states="Object.entries(statuses).map(([value, label]) => ({ value, label }))"
          :request="{
            url: '/project/process-task/page',
            params: statusQuerySnapshot
          }"
          :refresh-key="statusRefreshKey"
        />
      </header>
      <section class="business-card project-search-card">
        <div class="project-card-heading">
          <div>
            <span class="project-eyebrow">筛选条件</span>
            <h2>工序查询</h2>
          </div>
        </div>
        <ProjectSelectField v-model="projectId" @change="search" />
        <van-search v-model="keyword" placeholder="工序名称" @search="search" />
        <select v-model="status" class="business-select" aria-label="任务状态" @change="search">
          <option value="">全部状态</option>
          <option v-for="(label, key) in statuses" :key="key" :value="key">
            {{ label }}
          </option>
        </select>
        <van-button
          v-if="can('project:process-task:create')"
          block
          type="primary"
          @click="openGenerate"
        >
          从模板生成工序
        </van-button>
      </section>
      <div class="business-list-heading">
        <h2>工序任务列表</h2>
        <span>共 {{ total }} 条</span>
      </div>
      <p v-if="error" class="business-error">
        {{ error }}
        <button @click="load">重试</button>
      </p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <template v-else>
        <article v-for="row in rows" :key="row.id" class="business-card">
          <div class="project-card-heading">
            <h2>{{ row.processName }}</h2>
            <span class="project-status">{{ statuses[row.status] || row.status }}</span>
          </div>
          <p class="project-code">{{ row.projectName || '项目名称暂缺' }}</p>
          <dl class="business-record-facts">
            <div>
              <dt>负责人</dt>
              <dd>{{ row.ownerUserName || '未分配' }}</dd>
            </div>
            <div>
              <dt>负责部门</dt>
              <dd>{{ row.ownerDeptName || '未分配部门' }}</dd>
            </div>
          </dl>
          <div class="project-metrics">
            <div>
              <span>工序进度</span>
              <strong>{{ formatDisplayNumber(row.progressPercent ?? '—') }}%</strong>
            </div>
            <div>
              <span>工序权重</span>
              <strong>{{ formatDisplayNumber(row.weightPercent ?? '—') }}%</strong>
            </div>
          </div>
          <div class="business-actions project-card-actions">
            <van-button size="small" @click="showDetail(row.id)">详情</van-button>
            <template
              v-if="
                can('project:process-task:update') &&
                ['pending', 'in_progress', 'paused'].includes(row.status)
              "
            >
              <van-button size="small" @click="openAssignment(row, 'assign')">派工</van-button>
              <van-button size="small" @click="openAssignment(row, 'supplement')">补派</van-button>
            </template>
            <van-button
              v-if="
                can('project:process-task:update') &&
                row.status === 'pending' &&
                row.ownerDeptId != null &&
                row.ownerUserId != null
              "
              size="small"
              type="danger"
              plain
              @click="openAssignment(row, 'withdraw')"
            >
              撤回派工
            </van-button>
          </div>
        </article>
        <van-empty v-if="!rows.length && !error" description="暂无工序任务" />
        <van-pagination
          v-model="pageNo"
          class="business-pagination"
          :total-items="total"
          :items-per-page="10"
          @change="load"
        />
      </template>
    </template>
    <section v-if="generateVisible" class="business-form-page mobile-business-form-page">
      <van-nav-bar
        title="从模板生成工序"
        left-arrow
        left-text="返回列表"
        @click-left="generateVisible = false"
      />
      <van-form class="business-form" @submit="generate">
        <section class="business-form-card">
          <h2>项目与工序模板</h2>
          <ProjectSelectField v-model="generateProjectId" required />
          <TemplateSelectField v-model="templateId" />
        </section>
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button block type="primary" native-type="submit" :loading="saving">
          生成工序
        </van-button>
      </van-form>
    </section>
    <section v-if="assignVisible" class="business-form-page mobile-business-form-page">
      <van-nav-bar
        :title="actionLabels[action]"
        left-arrow
        left-text="返回列表"
        @click-left="assignVisible = false"
      />
      <section class="business-detail">
        {{ target?.projectName }} · {{ target?.processName }}
      </section>
      <van-form class="business-form" @submit="assign">
        <section class="business-form-card">
          <h2>责任分配</h2>
          <template v-if="action !== 'withdraw'">
            <OwnerSelectField v-model="ownerDeptId" kind="dept" label="负责部门" />
            <OwnerSelectField v-model="ownerUserId" kind="user" label="负责人" />
          </template>
          <van-field
            v-model="reason"
            label="原因"
            type="textarea"
            :required="action === 'withdraw'"
          />
        </section>
        <p v-if="formError" class="business-error">{{ formError }}</p>
        <van-button block type="primary" native-type="submit" :loading="saving">
          确认{{ actionLabels[action] }}
        </van-button>
      </van-form>
    </section>
    <section v-if="detailVisible && detail" class="process-detail-page mobile-business-form-page">
      <van-nav-bar title="工序详情" left-arrow left-text="返回列表" @click-left="detailVisible = false" />
      <header class="project-overview business-card">
        <div class="project-card-heading">
          <div><span class="project-eyebrow">工序任务</span><h1>{{ detail.processName }}</h1></div>
          <span class="project-status">{{ statuses[detail.status] || detail.status }}</span>
        </div>
        <p>{{ detail.projectName || '项目名称暂缺' }}</p>
        <div class="project-metrics">
          <div><span>工序进度</span><strong>{{ detail.progressPercent == null ? '—' : `${formatDisplayNumber(detail.progressPercent)}%` }}</strong></div>
          <div><span>工序权重</span><strong>{{ detail.weightPercent == null ? '—' : `${formatDisplayNumber(detail.weightPercent)}%` }}</strong></div>
        </div>
      </header>
      <section v-for="group in detailGroups" :key="group.title" class="business-form-card">
        <h2>{{ group.title }}</h2>
        <dl class="process-detail-fields">
          <div v-for="(value, label) in group.fields" :key="label">
            <dt>{{ label }}</dt><dd>{{ value == null || value === '' ? '—' : value }}</dd>
          </div>
        </dl>
      </section>
      <section v-if="detail.customData && Object.keys(detail.customData).length" class="business-form-card">
        <h2>扩展信息</h2>
        <dl class="process-detail-fields">
          <div v-for="(value, key) in detail.customData" :key="key"><dt>{{ key }}</dt><dd>{{ value ?? '—' }}</dd></div>
        </dl>
      </section>
    </section>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, ref, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import {
  ProjectProcessTaskApi as api,
  type ProjectProcessTaskVO
} from '@/api/mobileProjectBusiness'
import { hasStoredPermission as can } from '@/utils/permissions'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import OwnerSelectField from './components/OwnerSelectField.vue'
import TemplateSelectField from './components/TemplateSelectField.vue'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import StatusCountCards from '@/components/StatusCountCards.vue'
import './business.css'
const statusRefreshKey = ref(0)
const statusQuerySnapshot = ref<Record<string, unknown>>({})
const appliedQuery = ref<{ processName?: string; projectId?: string; status?: string }>({})
const router = useRouter(),
  rows = ref<ProjectProcessTaskVO[]>([]),
  projectId = ref(''),
  keyword = ref(''),
  status = ref(''),
  pageNo = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref(''),
  formError = ref(''),
  saving = ref(false)
const statuses: Record<string, string> = {
  pending: '待开工',
  in_progress: '进行中',
  paused: '已暂停',
  pending_review: '待交接审核',
  finished: '已完工',
  rework: '返工',
  canceled: '已取消'
}
const generateVisible = ref(false),
  generateProjectId = ref(''),
  templateId = ref(''),
  assignVisible = ref(false),
  ownerDeptId = ref(''),
  ownerUserId = ref(''),
  reason = ref(''),
  target = ref<ProjectProcessTaskVO>(),
  action = ref<'assign' | 'supplement' | 'withdraw'>('assign'),
  actionLabels = { assign: '派工', supplement: '补派', withdraw: '撤回派工' }
const detailVisible = ref(false),
  detail = ref<ProjectProcessTaskVO>()
async function load() {
  await queryList(appliedQuery.value)
}
async function queryList(filters: typeof appliedQuery.value) {
  const query = { ...filters }
  loading.value = true
  error.value = ''
  try {
    const data = await api.getProcessTaskPage({ ...query, pageNo: pageNo.value, pageSize: 10 })
    rows.value = data.list
    total.value = data.total
    appliedQuery.value = query
    statusQuerySnapshot.value = { processName: query.processName, projectId: query.projectId }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '列表加载失败'
  } finally {
    loading.value = false
  }
}
function search() {
  pageNo.value = 1
  void queryList({
    processName: keyword.value || undefined,
    projectId: projectId.value || undefined,
    status: status.value || undefined
  })
}
function openGenerate() {
  generateProjectId.value = projectId.value
  templateId.value = ''
  formError.value = ''
  generateVisible.value = true
}
async function generate() {
  if (saving.value || !can('project:process-task:create')) return
  if (!generateProjectId.value || !templateId.value) {
    formError.value = '请选择项目和模板'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await api.generateFromTemplate({
      projectId: generateProjectId.value,
      templateId: templateId.value
    })
    showSuccessToast('工序已生成')
    generateVisible.value = false
    statusRefreshKey.value += 1
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '生成失败'
  } finally {
    saving.value = false
  }
}
function openAssignment(row: ProjectProcessTaskVO, mode: typeof action.value) {
  target.value = row
  action.value = mode
  ownerDeptId.value = String(row.ownerDeptId || '')
  ownerUserId.value = String(row.ownerUserId || '')
  reason.value = ''
  formError.value = ''
  assignVisible.value = true
}
async function assign() {
  if (saving.value || !target.value || !can('project:process-task:update')) return
  if (
    action.value === 'withdraw' ? !reason.value.trim() : !ownerDeptId.value || !ownerUserId.value
  ) {
    formError.value = action.value === 'withdraw' ? '请填写撤回原因' : '请选择部门和负责人'
    return
  }
  if (action.value === 'withdraw') {
    try {
      await showConfirmDialog({
        title: '撤回派工',
        message: '确认撤回当前工序的派工？'
      })
    } catch {
      return
    }
  }
  saving.value = true
  formError.value = ''
  try {
    const params = {
      id: target.value.id,
      ownerDeptId: ownerDeptId.value,
      ownerUserId: ownerUserId.value,
      reason: reason.value.trim()
    }
    if (action.value === 'withdraw') await api.withdrawProcessTask(params)
    else if (action.value === 'supplement') await api.supplementProcessTask(params)
    else await api.assignProcessTask(params)
    showSuccessToast('操作成功')
    assignVisible.value = false
    statusRefreshKey.value += 1
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    saving.value = false
  }
}
async function showDetail(id: string) {
  try {
    detail.value = await api.getProcessTask(id)
    detailVisible.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : '详情读取失败'
  }
}
const detailGroups = computed(() => {
  const d = detail.value
  return d
    ? [
        { title: '工序信息', fields: { 工序编码: d.processCode, 模板: d.templateName, 排序: d.sortNo } },
        { title: '责任分配', fields: { 负责部门: d.ownerDeptName, 负责人: d.ownerUserName } },
        { title: '时间安排', fields: {
          计划开始: formatDisplayDate(d.planStartDate), 计划完成: formatDisplayDate(d.planFinishDate),
          实际开始: formatDisplayDateTime(d.startTime), 实际完成: formatDisplayDateTime(d.finishTime)
        } },
        { title: '补充说明', fields: { 备注: d.remark } }
      ]
    : []
})
let listScrollTop = 0
watch(
  () => generateVisible.value || assignVisible.value || detailVisible.value,
  async (showForm) => {
    if (showForm) listScrollTop = window.scrollY
    await nextTick()
    window.scrollTo({ top: showForm ? 0 : listScrollTop, behavior: 'instant' })
  }
)
onMounted(load)
</script>
<style scoped>
.process-detail-fields { margin: 0; border: 1px solid var(--ui-border); border-radius: 12px; overflow: hidden; }
.process-detail-fields > div { display: grid; grid-template-columns: 92px minmax(0, 1fr); gap: 12px; padding: 14px 12px; border-bottom: 1px solid var(--ui-border); }
.process-detail-fields > div:last-child { border-bottom: 0; }
.process-detail-fields dt { color: var(--ui-text-secondary); font-size: 13px; overflow-wrap: anywhere; }
.process-detail-fields dd { margin: 0; color: var(--ui-text); font-size: 14px; line-height: 1.6; white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
