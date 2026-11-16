<template>
  <main class="plan-approval-page">
    <header class="plan-approval-page__header" aria-labelledby="plan-approval-title">
      <div>
        <p class="plan-approval-page__eyebrow">PROJECT CONTROL / APPROVAL</p>
        <h1 id="plan-approval-title">{{ pageTitle }}</h1>
        <p class="plan-approval-page__description">
          {{ purchase ? '管理项目与公司采购，由采购节点填价后继续审批。' : '管理各类项目计划，从草稿到审批流程保持可追溯。' }}
        </p>
      </div>
      <div class="plan-approval-page__header-actions">
        <div v-if="canConfigureProcess || !purchase" class="plan-approval-page__process-settings">
          <el-button v-if="canConfigureProcess" plain @click="processSettingsRef?.open()">
            <Icon class="mr-5px" icon="ep:setting" />审批流程设置
          </el-button>
          <p v-if="!purchase && (processLoading || processError || !processReady)"
            class="plan-approval-page__process-notice"
            :class="{ 'is-error': processError, 'is-loading': processLoading }"
            role="status">
            {{ processLoading ? '正在查询审批流程配置…' : processError || '审批流程未配置，无法发起审批。' }}
          </p>
        </div>
        <el-button :loading="loading" plain @click="getList(); loadProcessStatus()">
          <Icon class="mr-5px" icon="ep:refresh" />刷新
        </el-button>
        <el-button
          type="primary"
          v-hasPermi="['project:plan-approval:create']"
          @click="openForm('create')"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增{{ pageTitle }}
        </el-button>
      </div>
    </header>

    <section class="plan-approval-page__status-strip" aria-label="审批状态概览">
      <article
        v-for="item in statusSummary"
        :key="item.value"
        class="plan-approval-page__status-card"
      >
        <span class="plan-approval-page__status-card-label">{{ item.label }}</span>
        <strong>{{ item.count }}</strong>
        <span class="plan-approval-page__status-card-caption">当前列表</span>
      </article>
    </section>

    <ContentWrap class="plan-approval-filter-card" :body-style="{ padding: '20px 22px' }">
      <div class="app-filter-heading"><div><span>FILTERS</span><h2>筛选{{ pageTitle }}</h2></div><p>{{ purchase ? '按采购名称、项目和审批状态定位记录' : '按计划名称、项目、计划类型和审批状态定位记录' }}</p></div>
      <el-form
        ref="queryFormRef"
        class="-mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="80px"
      >
        <el-form-item :label="purchase ? '采购名称' : '计划名称'" prop="planNo">
          <el-input
            v-model="queryParams.planNo"
            class="!w-220px"
            clearable
            :placeholder="purchase ? '请输入采购名称' : '请输入计划名称'"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <ProjectSelect
            v-model="queryParams.projectId"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item v-if="!purchase" label="计划类型" prop="planType">
          <el-input
            v-model="queryParams.planType"
            class="!w-180px"
            clearable
            maxlength="50"
            placeholder="请输入计划类型"
          />
        </el-form-item>
        <el-form-item label="审批状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-160px" clearable placeholder="全部状态">
            <el-option
              v-for="option in statusOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="plan-approval-table-card" :aria-busy="loading">
      <div class="plan-approval-table-card__heading">
        <div>
          <span class="plan-approval-table-card__eyebrow">WORK QUEUE</span>
          <h2>{{ pageTitle }}列表</h2>
          <span class="plan-approval-table-card__count">共 {{ total }} 条记录</span>
        </div>
      </div>
      <div v-if="listError" aria-live="polite" class="mb-16px flex items-center gap-12px">
        <el-alert :closable="false" :title="listError" show-icon type="error" />
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </div>
      <template v-else>
        <el-table v-loading="loading" :data="list" :empty-text="`暂无${pageTitle}`">
          <el-table-column fixed="left" :label="purchase ? '采购名称' : '计划名称'" min-width="158" prop="planNo" show-overflow-tooltip />
          <el-table-column align="center" :label="purchase ? '采购归属' : '项目名称'" prop="projectName" width="122" show-overflow-tooltip>
            <template #default="{ row }">{{ purchase ? row.purchaseOwnershipLabel || row.projectName || '采购归属未记录' : formatBusinessName(row.projectName, row.projectId) }}</template>
          </el-table-column>
          <el-table-column v-if="!purchase" label="计划类型" min-width="126" prop="planType">
            <template #default="{ row }">{{ getPlanApprovalTypeLabel(row.planType) }}</template>
          </el-table-column>
          <el-table-column label="供应商" min-width="150" prop="supplier" show-overflow-tooltip>
            <template #default="{ row }">{{ row.supplier || '-' }}</template>
          </el-table-column>
          <el-table-column align="right" label="申请金额" prop="amount" width="126">
            <template #default="{ row }">{{ isUnpricedPurchase(row) ? '待采购定价' : formatDecimalDisplay(row.amount, '-') }}</template>
          </el-table-column>
          <el-table-column align="right" label="预算金额" prop="budget" width="126">
            <template #default="{ row }">{{ row.budget || '-' }}</template>
          </el-table-column>
          <el-table-column align="center" label="附件" width="78">
            <template #default="{ row }">{{ row.attachmentUrls?.length ?? 0 }}</template>
          </el-table-column>
          <el-table-column align="center" label="申请人" prop="applicantUserName" width="100"><template #default="{ row }">{{ formatBusinessName(row.applicantUserName, row.applicantUserId) }}</template></el-table-column>
          <el-table-column align="center" label="状态" prop="status" width="105">
            <template #default="{ row }">
              <el-tag
                :aria-label="`审批状态：${getStatusMeta(row.status).label}`"
                :type="getStatusMeta(row.status).type"
              >
                {{ getStatusMeta(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column align="center" label="提交时间" prop="submitTime" width="180"><template #default="{ row }">{{ formatDisplayDateTime(row.submitTime, row.submitTime ? '时间异常' : '—') }}</template></el-table-column>
          <el-table-column label="备注" min-width="150" prop="remark" show-overflow-tooltip />
          <el-table-column align="center" fixed="right" label="操作" width="235">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
              <el-button
                v-if="isPlanActionAllowed(row, 'edit')"
                :disabled="isActionLoading(row.id)"
                link
                type="primary"
                v-hasPermi="['project:plan-approval:update']"
                @click="openForm('update', row.id)"
              >
                编辑
              </el-button>
              <el-button
                v-if="isPlanActionAllowed(row, 'submit')"
                :disabled="isActionLoading(row.id) || !processReady"
                :loading="isActionLoading(row.id)"
                link
                type="primary"
                v-hasPermi="['project:plan-approval:update']"
                @click="handleSubmit(row)"
              >
                提交
              </el-button>
              <el-button
                v-if="isPlanActionAllowed(row, 'withdraw')"
                :disabled="isActionLoading(row.id)"
                :loading="isActionLoading(row.id)"
                link
                type="danger"
                v-hasPermi="['project:plan-approval:update']"
                @click="openWithdraw(row)"
              >
                撤回
              </el-button>
              <el-button
                v-if="isPlanActionAllowed(row, 'delete')"
                :disabled="isActionLoading(row.id)"
                :loading="isActionLoading(row.id)"
                link
                type="danger"
                v-hasPermi="['project:plan-approval:delete']"
                @click="handleDelete(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </template>
    </ContentWrap>

    <PlanApprovalDetailDialog
      ref="detailRef"
      :get-status-meta="getStatusMeta"
      @completed="getList"
    />

    <Dialog
      v-model="withdrawDialogVisible"
      :before-close="handleWithdrawBeforeClose"
      :close-on-press-escape="!withdrawLoading"
      :title="`撤回${pageTitle}`"
      width="560px"
    >
      <el-alert
        class="mb-16px"
        :closable="false"
        show-icon
        :title="`正在撤回${pageTitle} ${withdrawTarget?.planNo ?? '-'}`"
        type="warning"
      />
      <el-form label-width="90px">
        <el-form-item label="撤回原因" required>
          <el-input
            v-model="withdrawReason"
            :rows="4"
            maxlength="500"
            placeholder="请输入撤回原因"
            show-word-limit
            type="textarea"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="withdrawLoading" @click="closeWithdrawDialog">取消</el-button>
        <el-button
          :disabled="withdrawLoading"
          :loading="withdrawLoading"
          type="danger"
          @click="submitWithdraw"
        >
          确认撤回
        </el-button>
      </template>
    </Dialog>

    <ApprovalProcessSettings
      ref="processSettingsRef"
      :object-code="purchase ? 'project_plan_approval' : 'project_general_plan_approval'"
      :object-name="purchase ? '采购' : '计划'"
      @saved="loadProcessStatus"
    />
    <PlanApprovalForm :purchase="purchase" ref="formRef" @success="getList" />
  </main>
</template>

<script lang="ts" setup>
import { isUnpricedPurchase } from './purchaseItems'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import type { FormInstance } from 'element-plus'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import ApprovalProcessSettings from '@/views/project/shared/ApprovalProcessSettings.vue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import {
  ProjectPlanApprovalApi,
  type ProjectPlanApprovalPageReqVO,
  type ProjectPlanApprovalVO
} from '@/api/project/planApproval'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import PlanApprovalForm from './PlanApprovalForm.vue'
import PlanApprovalDetailDialog from './PlanApprovalDetailDialog.vue'
import {
  createFormSessionGuard,
  isPlanActionAllowed,
  runConfirmedPlanAction,
  runSessionMutation,
  withdrawPlanWithConfirmation
} from './planApprovalActions.mjs'
import { getPlanApprovalTypeLabel } from './planApprovalTypes'

defineOptions({ name: 'ProjectPlanApproval' })
const props = withDefaults(defineProps<{ purchase?: boolean }>(), { purchase: false })
const pageTitle = computed(() => props.purchase ? '采购审批' : '计划审批')
const processReady = ref(props.purchase)
const processError = ref('')
const processLoading = ref(!props.purchase)
let processRequestVersion = 0
let processStatusChecked = false
const loadProcessStatus = async () => {
  if (props.purchase) return
  const version = ++processRequestVersion
  processReady.value = false
  processError.value = ''
  processLoading.value = true
  try {
    const configured = await ProjectPlanApprovalApi.isGeneralProcessConfigured()
    if (version === processRequestVersion) processReady.value = configured
  } catch (error) {
    if (version === processRequestVersion) {
      console.error('计划审批流程配置读取失败', error)
      processError.value = '审批流程配置读取失败，请刷新重试。'
    }
  } finally {
    if (version === processRequestVersion) {
      processLoading.value = false
      processStatusChecked = true
    }
  }
}
onMounted(loadProcessStatus)
onActivated(() => { if (processStatusChecked) void loadProcessStatus() })
onBeforeUnmount(() => { processRequestVersion++ })

type StatusTagType = 'success' | 'warning' | 'danger' | 'info' | 'primary'
const statusOptions = [
  { label: '草稿', value: 'draft', type: 'info' },
  { label: '已提交', value: 'submitted', type: 'primary' },
  { label: '审批中', value: 'processing', type: 'warning' },
  { label: '已通过', value: 'approved', type: 'success' },
  { label: '已确认', value: 'confirmed', type: 'success' },
  { label: '已驳回', value: 'rejected', type: 'danger' },
  { label: '已撤回', value: 'withdrawn', type: 'info' },
  { label: '已取消', value: 'canceled', type: 'info' },
  { label: '已废弃', value: 'superseded', type: 'info' },
  { label: '已作废', value: 'voided', type: 'danger' }
] as const
const getStatusMeta = (status: string): { label: string; type: StatusTagType } => {
  const option = statusOptions.find((item) => item.value === status)
  return option ? { label: option.label, type: option.type } : { label: '未知状态', type: 'info' }
}

const message = useMessage()
const processSettingsRef = ref<InstanceType<typeof ApprovalProcessSettings>>()
const canConfigureProcess = computed(() =>
  checkPermi(['project:object-def:create', 'project:object-def:update']))
const loading = ref(false)
const listError = ref('')
const total = ref(0)
const list = ref<ProjectPlanApprovalVO[]>([])
const statusSummary = computed(() => [
  {
    label: '草稿',
    value: 'draft',
    count: list.value.filter((item) => item.status === 'draft').length
  },
  {
    label: '待审批',
    value: 'pending',
    count: list.value.filter((item) => item.status === 'submitted' || item.status === 'processing')
      .length
  },
  {
    label: '已通过',
    value: 'approved',
    count: list.value.filter((item) => item.status === 'approved' || item.status === 'confirmed')
      .length
  },
  {
    label: '需关注',
    value: 'attention',
    count: list.value.filter((item) => item.status === 'rejected' || item.status === 'voided')
      .length
  }
])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectPlanApprovalPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  planNo: undefined,
  projectId: undefined,
  planType: undefined,
  status: undefined
})
const runLatestListRequest = createLatestRequest()
const MAX_LONG = '9223372036854775807'
const isPositiveLong = (value: string) => {
  if (!/^[1-9]\d*$/.test(value) || value.length > MAX_LONG.length) return false
  return value.length < MAX_LONG.length || value <= MAX_LONG
}

const getList = async () => {
  await runLatestListRequest({
    request: ProjectPlanApprovalApi.getPlanPage,
    args: [{ ...queryParams, purchaseOnly: props.purchase }],
    onStart: () => {
      loading.value = true
      listError.value = ''
    },
    onSuccess: (data: PageResult<ProjectPlanApprovalVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      listError.value = `${pageTitle.value}列表加载失败，请重试`
    },
    onFinish: () => {
      loading.value = false
    }
  })
}

const handleQuery = () => {
  const projectId = queryParams.projectId?.trim()
  if (projectId && !isPositiveLong(projectId)) {
    message.warning('所选项目无效，请重新选择')
    return
  }
  queryParams.pageNo = 1
  void getList()
}

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const formRef = ref<InstanceType<typeof PlanApprovalForm>>()
const openForm = (mode: 'create' | 'update', id?: string) => {
  formRef.value?.open(mode, id)
}

const detailRef = ref<InstanceType<typeof PlanApprovalDetailDialog>>()
const openDetail = (id: string) => detailRef.value?.open(id)

const actionLoadingTokens = ref(new Map<string, number>())
let nextActionLoadingToken = 0
const isActionLoading = (id: string) => actionLoadingTokens.value.has(id)
const startActionLoading = (id: string) => {
  const token = ++nextActionLoadingToken
  const nextTokens = new Map<string, number>(actionLoadingTokens.value)
  nextTokens.set(id, token)
  actionLoadingTokens.value = nextTokens
  return token
}
const finishActionLoading = (id: string, token: number) => {
  if (actionLoadingTokens.value.get(id) !== token) return
  const nextTokens = new Map<string, number>(actionLoadingTokens.value)
  nextTokens.delete(id)
  actionLoadingTokens.value = nextTokens
}

const handleSubmit = async (row: ProjectPlanApprovalVO) => {
  if (!processReady.value) { message.warning(processError.value || `请先配置${pageTitle.value}流程`); return }
  if (!isPlanActionAllowed(row, 'submit') || isActionLoading(row.id)) return
  const actionToken = startActionLoading(row.id)
  try {
    // only dialog cancel/close is a no-op; request and unknown dialog failures propagate
    const submitted = await runConfirmedPlanAction({
      confirm: (content: string) => message.confirm(content),
      content: `确认提交${pageTitle.value} ${row.planNo} 吗？提交后将进入审批流程，草稿内容不可再编辑。`,
      request: () => ProjectPlanApprovalApi.submitPlan({ id: row.id }),
      onUnsuccessful: () => message.error(`${pageTitle.value}提交未成功，请重试`)
    })
    if (!submitted) return
    message.success(`${pageTitle.value}已提交`)
    await Promise.all([getList(), detailRef.value?.reloadIfOpen(row.id)])
  } finally {
    finishActionLoading(row.id, actionToken)
  }
}

const withdrawDialogVisible = ref(false)
const withdrawTarget = ref<ProjectPlanApprovalVO>()
const withdrawReason = ref('')
const withdrawLoading = computed(() =>
  Boolean(withdrawTarget.value && isActionLoading(withdrawTarget.value.id))
)
const withdrawSessions = createFormSessionGuard()
const withdrawSessionId = ref(0)

watch(
  withdrawDialogVisible,
  (visible) => {
    if (!visible) withdrawSessions.invalidate()
  },
  { flush: 'sync' }
)

const openWithdraw = (row: ProjectPlanApprovalVO) => {
  if (!isPlanActionAllowed(row, 'withdraw') || isActionLoading(row.id)) return
  withdrawSessionId.value = withdrawSessions.startSession()
  withdrawTarget.value = row
  withdrawReason.value = ''
  withdrawDialogVisible.value = true
}

const handleWithdrawBeforeClose = (done: () => void) => {
  if (withdrawLoading.value) return
  done()
}

const closeWithdrawDialog = () => {
  if (withdrawLoading.value) return
  withdrawDialogVisible.value = false
}

const submitWithdraw = async () => {
  const row = withdrawTarget.value
  const sessionId = withdrawSessionId.value
  if (!row || isActionLoading(row.id)) return
  if (!withdrawSessions.isActive(sessionId)) return
  const normalizedReason = withdrawReason.value.trim()

  const actionToken = startActionLoading(row.id)
  try {
    await runSessionMutation({
      sessionGuard: withdrawSessions,
      sessionId,
      request: () =>
        withdrawPlanWithConfirmation({
          plan: row,
          objectName: pageTitle.value,
          reason: normalizedReason,
          warn: (content: string) => message.warning(content),
          confirm: (content: string) => message.confirm(content),
          request: async (id: string, reason: string) => {
            if (!withdrawSessions.isActive(sessionId)) return false
            return await ProjectPlanApprovalApi.withdrawPlan(id, reason)
          },
          onUnsuccessful: () => {
            if (withdrawSessions.isActive(sessionId)) {
              message.error(`${pageTitle.value}撤回未成功，请重试`)
            }
          }
        }),
      isSuccessful: (result: boolean) => result === true,
      onStart: () => undefined,
      onFinish: () => undefined,
      onSuccess: async () => {
        withdrawDialogVisible.value = false
        message.success(`${pageTitle.value}已撤回`)
        await getList()
        await detailRef.value?.reloadIfOpen(row.id)
      }
    })
  } finally {
    finishActionLoading(row.id, actionToken)
  }
}

const handleDelete = async (row: ProjectPlanApprovalVO) => {
  if (!isPlanActionAllowed(row, 'delete') || isActionLoading(row.id)) return
  const actionToken = startActionLoading(row.id)
  try {
    await message.confirm(`确认删除${pageTitle.value}草稿 ${row.planNo} 吗？删除后不可恢复。`)
    const result = await ProjectPlanApprovalApi.deletePlan(row.id)
    if (result !== true) throw new Error(`${pageTitle.value}草稿删除未成功`)
    message.success(`${pageTitle.value}草稿已删除`)
    await getList()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') throw error
  } finally {
    finishActionLoading(row.id, actionToken)
  }
}

onMounted(getList)
</script>

<style scoped>
.plan-approval-page {
  min-height: 100%;
  color: var(--ui-text);
}

.plan-approval-page__header {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  min-height: 116px;
  margin-bottom: 16px;
  overflow: hidden;
  padding: 20px 24px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background:
    radial-gradient(circle at 82% 8%, rgb(40 120 232 / 8%), transparent 30%),
    var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.plan-approval-page__header::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-400), var(--ui-blue-600) 42%, transparent 78%);
  content: '';
}

.plan-approval-page__eyebrow {
  margin: 0 0 8px;
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

.plan-approval-page__header h1 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 28px;
  line-height: 1.2;
}

.plan-approval-page__description {
  margin: 8px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.plan-approval-page__header-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: flex-end;
  gap: 10px;
}

.plan-approval-page__process-settings {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}

.plan-approval-page__process-notice {
  margin: 0;
  max-width: 260px;
  color: var(--ui-gold-700);
  font-size: 13px;
  line-height: 1.6;
}
.plan-approval-page__process-notice.is-error { color: var(--ui-danger); }
.plan-approval-page__process-notice.is-loading { color: var(--ui-text-secondary); }

.plan-approval-page__status-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.plan-approval-page__status-card {
  position: relative;
  display: grid;
  min-height: 108px;
  gap: 4px;
  align-content: center;
  overflow: hidden;
  padding: 18px 20px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  transition:
    transform var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out);
}

.plan-approval-page__status-card::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-400), transparent 78%);
  content: '';
}

.plan-approval-page__status-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--ui-shadow-float);
}

.plan-approval-page__status-card-label {
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.plan-approval-page__status-card strong {
  color: var(--ui-navy-950);
  font-size: 28px;
  line-height: 1;
}

.plan-approval-page__status-card-caption {
  color: var(--ui-text-disabled);
  font-size: 12px;
}

.plan-approval-filter-card,
.plan-approval-table-card {
  border-color: var(--ui-border);
  border-radius: var(--ui-radius-lg);
  box-shadow: var(--ui-shadow-card);
}

.plan-approval-table-card__heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 18px;
}

.plan-approval-table-card__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.plan-approval-table-card__heading h2 {
  display: inline;
  margin: 4px 12px 0 0;
  color: var(--ui-navy-950);
  font-size: 18px;
}

.plan-approval-table-card__count {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-table-card :deep(.el-table) {
  --el-table-header-bg-color: var(--ui-canvas);
  --el-table-row-hover-bg-color: var(--ui-gold-050);
}

.plan-approval-table-card :deep(.el-table th.el-table__cell) {
  color: var(--ui-navy-800);
  font-weight: 700;
}

.plan-approval-table-card :deep(.el-table td.el-table__cell),
.plan-approval-table-card :deep(.el-table th.el-table__cell) {
  height: 46px;
}

.plan-approval-table-card :deep(.el-table .cell) {
  font-variant-numeric: tabular-nums;
}

.plan-approval-page :deep(.el-button:focus-visible),
.plan-approval-page :deep(.el-input__wrapper:focus-within),
.plan-approval-page :deep(.el-select__wrapper:focus-within) {
  outline: 3px solid rgb(40 120 232 / 22%);
  outline-offset: 2px;
}

@media (max-width: 1280px) {
  .plan-approval-page__status-strip {
    gap: 12px;
  }

  .plan-approval-page__header {
    padding-inline: 20px;
  }

}

@media (max-width: 900px) {
  .plan-approval-page__header {
    align-items: stretch;
    flex-direction: column;
  }

  .plan-approval-page__header-actions {
    width: 100%;
    justify-content: flex-start;
  }

  .plan-approval-page__status-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .plan-approval-table-card__heading {
    flex-direction: column;
  }

}

@media (prefers-reduced-motion: reduce) {
  .plan-approval-page,
  .plan-approval-page :deep(*) {
    scroll-behavior: auto !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }

  .plan-approval-page__status-card:hover {
    transform: none;
  }
}
</style>
