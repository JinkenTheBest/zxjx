<template>
  <div class="handover-page">
    <header class="handover-page__hero">
      <div>
        <span class="handover-page__eyebrow">PROCESS HANDOVER</span>
        <h1>工序交接审核</h1>
        <p>审核上序完工交接，保留下序解锁、驳回整改和每一轮处理记录。</p>
      </div>
      <div class="handover-page__total" aria-label="交接记录总数">
        <span>交接记录</span>
        <strong>{{ total }}</strong>
        <small>条</small>
      </div>
    </header>

    <section class="handover-page__filter app-filter-card" aria-labelledby="handover-filter-title">
      <div class="handover-page__section-heading">
        <div>
          <span class="handover-page__eyebrow">FILTERS</span>
          <h2 id="handover-filter-title">筛选交接记录</h2>
          <p>按项目或审核状态定位交接。</p>
        </div>
      </div>
      <el-form ref="queryFormRef" class="app-filter-form" :inline="true" :model="queryForm" label-position="top">
        <el-form-item label="项目/订单" prop="projectId">
          <ProjectSelect
            v-model="queryForm.projectId"
            class="!w-240px"
            placeholder="请选择或检索项目/订单"
          />
        </el-form-item>
        <el-form-item label="审核状态" prop="status">
          <el-select v-model="queryForm.status" class="!w-220px" clearable placeholder="全部审核状态">
            <el-option label="待审核" value="pending" />
            <el-option label="已通过" value="approved" />
            <el-option label="已驳回" value="rejected" />
          </el-select>
        </el-form-item>
        <el-form-item class="handover-page__filter-actions">
          <el-button type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button @click="resetQuery">
            <Icon class="mr-5px" icon="ep:refresh" />重置
          </el-button>
        </el-form-item>
      </el-form>
    </section>

    <section class="handover-page__data" aria-labelledby="handover-list-title">
      <div class="handover-page__section-heading">
        <div>
          <h2 id="handover-list-title">交接记录</h2>
          <p>宽表可横向滚动查看完整审核信息。</p>
        </div>
        <el-button :disabled="loading" plain type="primary" @click="getList">
          <Icon class="mr-5px" icon="ep:refresh" />刷新
        </el-button>
      </div>

      <el-alert
        class="mb-16px"
        :closable="false"
        show-icon
        title="下序节点审核通过后，订单才会进入下一道工序；同一上序完工提交只产生一条待审记录；驳回整改后重新提交会进入新的审核轮次。"
        type="info"
      />

      <div v-if="errorMessage" class="handover-page__error" role="alert">
        <el-alert :closable="false" :title="errorMessage" show-icon type="error" />
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </div>

      <div class="handover-page__table-wrap">
        <el-table v-loading="loading" :data="list" empty-text="暂无符合条件的工序交接记录">
          <el-table-column align="center" label="序号" type="index" width="70" />
          <el-table-column align="center" label="项目名称" prop="projectName" width="170">
            <template #default="{ row }">{{ row.projectName?.trim() || (row.projectId ? '名称不可用' : '—') }}</template>
          </el-table-column>
          <el-table-column align="center" label="上序工序" prop="previousTaskName" width="170">
            <template #default="{ row }">{{ row.previousTaskName?.trim() || '名称不可用' }}</template>
          </el-table-column>
          <el-table-column align="center" label="下序工序" prop="nextTaskName" width="170">
            <template #default="{ row }">{{ row.nextTaskName?.trim() || '名称不可用' }}</template>
          </el-table-column>
          <el-table-column align="center" label="审核轮次" prop="reviewRound" width="100" />
          <el-table-column align="center" label="状态" prop="status" width="100">
            <template #default="{ row }">
              <el-tag :type="getStatusMeta(row.status).type">
                {{ getStatusMeta(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column align="center" label="提交人" prop="submittedByName" width="120">
            <template #default="{ row }">{{ row.submittedByName?.trim() || '名称不可用' }}</template>
          </el-table-column>
          <el-table-column align="center" label="提交时间" prop="submittedAt" width="180" :formatter="(row) => displayTime(row.submittedAt)" />
          <el-table-column align="center" label="审核人" prop="reviewerUserName" width="120">
            <template #default="{ row }">{{ row.reviewerUserName?.trim() || (row.reviewerUserId ? '名称不可用' : row.status === 'pending' ? '处理人待确定' : '未记录审核人') }}</template>
          </el-table-column>
          <el-table-column align="center" label="审核时间" prop="reviewedAt" width="180" :formatter="(row) => displayTime(row.reviewedAt)" />
          <el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => displayTime(row.createTime)" />
          <el-table-column label="上序说明" min-width="200" prop="remark" show-overflow-tooltip />
          <el-table-column label="审核意见" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              {{ reviewOpinion(row) }}
            </template>
          </el-table-column>
          <el-table-column label="交接附件" min-width="180">
            <template #default="{ row }">
              <div v-if="row.attachmentUrls?.length" class="handover-page__attachments">
                <el-link
                  v-for="(url, index) in row.attachmentUrls"
                  :key="`${row.id}-${index}`"
                  :href="url"
                  rel="noopener noreferrer"
                  target="_blank"
                  type="primary"
                >
                  附件 {{ index + 1 }}
                </el-link>
              </div>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="160">
            <template #default="{ row }">
              <template v-if="row.status === 'pending' && isReviewer(row)">
                <el-button :disabled="actionLoading" link type="success" v-hasPermi="['project:process-handover:update']" @click="handleApprove(row)">
                  通过
                </el-button>
                <el-button :disabled="actionLoading" link type="danger" v-hasPermi="['project:process-handover:update']" @click="openReject(row)">
                  驳回
                </el-button>
              </template>
              <span v-else class="handover-page__processed">{{ row.status === 'pending' ? '待指定审核人处理' : '已处理' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="handover-page__pagination">
        <span>共 {{ total }} 条交接记录</span>
        <Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" />
      </div>
    </section>
  </div>

  <Dialog v-model="rejectDialogVisible" title="驳回工序交接" width="min(560px, calc(100vw - 32px))">
    <div class="handover-reject">
      <div class="handover-reject__intro">
        <Icon icon="ep:warning" />
        <div>
          <h3>退回上序整改</h3>
          <p>驳回后不会解锁下序任务，整改完成后将形成新的审核轮次。</p>
        </div>
      </div>
      <el-form label-position="top">
        <el-form-item label="驳回原因" required>
          <el-input v-model="rejectReason" :maxlength="500" :rows="5" placeholder="请说明上道工序需要修正的问题" show-word-limit type="textarea" />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button :disabled="actionLoading" @click="rejectDialogVisible = false">取消</el-button>
      <el-button :disabled="actionLoading" :loading="actionLoading" type="danger" @click="submitReject">确认驳回</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import { useUserStore } from '@/store/modules/user'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance } from 'element-plus'
import {
  ProjectProcessHandoverApi,
  normalizePositiveLong,
  type ProjectProcessHandoverPageReqVO,
  type ProjectProcessHandoverVO
} from '@/api/project/process/handover'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'

defineOptions({ name: 'ProjectProcessHandover' })

type StatusTagType = 'success' | 'warning' | 'danger' | 'info'

const userStore = useUserStore()
const isReviewer = (row: ProjectProcessHandoverVO) => String(row.reviewerUserId) === String(userStore.getUser.id)
const message = useMessage()
const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectProcessHandoverVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectProcessHandoverPageReqVO>({
  pageNo: 1,
  pageSize: 10
})
const queryForm = reactive({
  projectId: '',
  status: undefined as string | undefined
})

const statusMeta: Record<string, { label: string; type: StatusTagType }> = {
  pending: { label: '待审核', type: 'warning' },
  approved: { label: '已通过', type: 'success' },
  rejected: { label: '已驳回', type: 'danger' }
}

const getStatusMeta = (status: string) =>
  statusMeta[status] ?? { label: '未知状态', type: 'info' as const }

const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '-' : '时间异常')
const reviewOpinion = (row: ProjectProcessHandoverVO) =>
  [row.reviewRemark, row.rejectReason]
    .map((value) => value?.trim())
    .filter(Boolean)
    .join('；') || '—'

const getList = async () => {
  const rawProjectId = queryForm.projectId.trim()
  const projectId = rawProjectId ? normalizePositiveLong(rawProjectId) : undefined
  if (rawProjectId && !projectId) {
    errorMessage.value = '所选项目/订单无效，请重新选择'
    return
  }

  queryForm.projectId = projectId ?? ''
  loading.value = true
  errorMessage.value = ''
  try {
    const requestParams: ProjectProcessHandoverPageReqVO = {
      ...queryParams,
      projectId,
      status: queryForm.status
    }
    const data = await ProjectProcessHandoverApi.getHandoverPage(requestParams)
    list.value = data.list
    total.value = data.total
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '工序交接记录加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const confirmAction = (content: string) =>
  confirmProjectAction((messageContent) => message.confirm(messageContent), content)

const actionLoading = ref(false)

const handleApprove = async (row: ProjectProcessHandoverVO) => {
  if (actionLoading.value) return
  const id = normalizePositiveLong(row.id)
  if (!id) {
    message.error('工序交接记录 ID 无效，无法审核')
    return
  }
  actionLoading.value = true
  try {
    const confirmed = await confirmAction(
      `确认通过工序交接记录 ${id} 吗？通过后将解锁下一道工序。`
    )
    if (!confirmed) return

    await ProjectProcessHandoverApi.approveHandover({ id })
    message.success('工序交接审核已通过')
    await getList()
  } finally {
    actionLoading.value = false
  }
}

const rejectDialogVisible = ref(false)
const rejectTarget = ref<ProjectProcessHandoverVO>()
const rejectReason = ref('')

const openReject = (row: ProjectProcessHandoverVO) => {
  if (actionLoading.value) return
  rejectTarget.value = row
  rejectReason.value = ''
  rejectDialogVisible.value = true
}

const submitReject = async () => {
  if (actionLoading.value) return
  const reason = rejectReason.value.trim()
  if (!reason) {
    message.warning('驳回原因不能为空')
    return
  }
  if (!rejectTarget.value) {
    throw new Error('未选择待驳回的工序交接记录')
  }
  const id = normalizePositiveLong(rejectTarget.value.id)
  if (!id) {
    message.error('工序交接记录 ID 无效，无法驳回')
    return
  }

  actionLoading.value = true
  try {
    const confirmed = await confirmAction(
      `确认驳回工序交接记录 ${id} 吗？驳回后将退回上道工序处理。`
    )
    if (!confirmed) return

    await ProjectProcessHandoverApi.rejectHandover({
      id,
      reason
    })
    message.success('工序交接已驳回')
    rejectDialogVisible.value = false
    await getList()
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>

<style scoped>
.handover-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  min-width: 0;
  gap: 16px;
  padding: 4px 4px 28px;
  color: var(--ui-text);
  background: var(--ui-canvas);
}

.handover-page__hero,
.handover-page__filter,
.handover-page__data {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.handover-page__hero {
  position: relative;
  display: flex;
  min-height: 132px;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  overflow: hidden;
  padding: 22px 24px 26px;
  border-left: 4px solid var(--ui-navy-900);
  border-radius: var(--ui-radius-lg);
  color: var(--ui-navy-950);
}

.handover-page__hero::after {
  position: absolute;
  left: 24px;
  bottom: 8px;
  width: min(420px, 46%);
  height: 1px;
  background: var(--ui-gold-400);
  content: '';
}

.handover-page__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.handover-page__hero h1 {
  margin: 6px 0 4px;
  font-size: 30px;
}

.handover-page__hero p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.handover-page__total {
  z-index: 1;
  display: grid;
  grid-template-columns: auto auto;
  align-items: baseline;
  min-width: 128px;
  padding: 14px 18px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-canvas);
}

.handover-page__total span {
  grid-column: 1 / -1;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.handover-page__total strong {
  margin-top: 4px;
  color: var(--ui-navy-950);
  font-size: 28px;
  font-variant-numeric: tabular-nums;
}

.handover-page__total small {
  margin-left: 5px;
  color: var(--ui-text-secondary);
}

.handover-page__filter,
.handover-page__data {
  padding: 20px 22px;
}

.handover-page__section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.handover-page__section-heading h2 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 17px;
}

.handover-page__filter .handover-page__section-heading {
  margin-bottom: 18px;
  padding-bottom: 0;
  border-bottom: 0;
}

.handover-page__filter .handover-page__section-heading h2 {
  margin-top: 4px;
}

.handover-page__section-heading p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.handover-page__filter :deep(.el-form-item) {
  margin-bottom: 0;
}

.handover-page__filter :deep(.el-form-item__label) {
  color: var(--ui-text);
  font-weight: 600;
}

.handover-page__filter-actions :deep(.el-form-item__content) {
  gap: 8px;
}

.handover-page__error {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.handover-page__error :deep(.el-alert) {
  flex: 1;
}

.handover-page__table-wrap {
  overflow-x: auto;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
}

.handover-page__table-wrap :deep(.el-table__header th) {
  height: 44px;
  background: #f7f9fc;
  color: var(--ui-navy-800);
  font-weight: 700;
}

.handover-page__table-wrap :deep(.el-table__row td) {
  height: 48px;
}

.handover-page__attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
}

.handover-page__processed {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.handover-page__pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 14px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.handover-page__pagination :deep(.pagination-container) {
  margin-top: 0;
}

.handover-reject__intro {
  display: flex;
  gap: 12px;
  margin-bottom: 18px;
  padding: 14px 16px;
  border: 1px solid rgb(227 73 73 / 20%);
  border-radius: var(--ui-radius-md);
  background: rgb(227 73 73 / 5%);
  color: var(--ui-danger);
}

.handover-reject__intro > :first-child {
  flex: 0 0 auto;
  margin-top: 2px;
  font-size: 22px;
}

.handover-reject__intro h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.handover-reject__intro p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.handover-page :deep(.el-input__wrapper:focus-within),
.handover-page :deep(.el-select__wrapper:focus-within),
.handover-page :deep(.el-button:focus-visible),
.handover-page :deep(.el-link:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 20%);
  outline-offset: 2px;
}

@media (max-width: 767px) {
  .handover-page__hero,
  .handover-page__section-heading,
  .handover-page__pagination {
    align-items: flex-start;
    flex-direction: column;
  }

  .handover-page__total {
    width: 100%;
  }

  .handover-page__filter :deep(.el-form),
  .handover-page__filter :deep(.el-form-item),
  .handover-page__filter :deep(.el-input),
  .handover-page__filter :deep(.el-select) {
    width: 100% !important;
  }
}

@media (prefers-reduced-motion: reduce) {
  .handover-page,
  .handover-page :deep(*),
  .handover-reject,
  .handover-reject :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
