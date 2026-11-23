<template>
  <div class="project-approval-page">
    <ContentWrap class="approval-hero" :body-style="{ padding: '22px 24px 26px' }">
      <div>
        <span class="approval-hero__eyebrow">PROJECT APPROVAL DESK</span>
        <h1>我的审批</h1>
        <p>仅展示流转到当前用户节点的业务审批；进入详情后核对申请、附件和审批轨迹。</p>
      </div>
      <div class="approval-hero__metric">
        <span>{{ activeTab === 'todo' ? '待我处理' : '我的已办' }}</span>
        <strong>{{ total }}</strong>
        <small>条记录</small>
      </div>
    </ContentWrap>

    <ContentWrap class="approval-filter-card" :body-style="{ padding: '20px 22px' }">
      <div class="approval-card-heading">
        <span>FILTERS</span>
        <h2>筛选审批任务</h2>
      </div>
      <el-form inline :model="queryParams" class="approval-filter">
        <el-form-item label="业务类型">
          <el-select v-model="queryParams.applicationType" clearable placeholder="全部业务" style="width: 220px">
            <el-option label="费用申请" value="cost_apply" />
            <el-option label="领料申请" value="material_requisition" />
            <el-option label="计划 / 采购 / 外协审批" value="plan_approval" />
            <el-option label="入库数量冲销" value="inbound_reversal" />
            <el-option label="成本调整" value="stock_cost_adjustment" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />查询</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="approval-data-card" :body-style="{ padding: '20px 22px' }">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="待我审批" name="todo" />
        <el-tab-pane label="我的已办" name="done" />
      </el-tabs>

      <div v-if="listError" class="approval-list-error" role="alert">
        <el-alert :closable="false" :title="listError" show-icon type="error" />
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </div>

      <el-table v-loading="loading" :data="list" empty-text="暂无审批任务" stripe>
        <el-table-column label="申请单号" min-width="160" prop="applicationNo" show-overflow-tooltip />
        <el-table-column label="业务类型" width="150">
          <template #default="{ row }">{{ applicationTypeLabel(row.applicationType, row.planType) }}</template>
        </el-table-column>
        <el-table-column :label="activeTab === 'done' ? '我的审批节点' : '当前节点'" min-width="150" prop="taskName" />
        <el-table-column label="项目名称" min-width="170">
          <template #default="{ row }">{{ formatBusinessName(row.projectName, row.projectId) }}</template>
        </el-table-column>
        <el-table-column label="申请人" min-width="130">
          <template #default="{ row }">{{ formatBusinessName(row.applicantUserName, row.applicantUserId) }}</template>
        </el-table-column>
        <el-table-column label="申请部门" min-width="140">
          <template #default="{ row }">{{ formatBusinessName(row.applicantDeptName, row.applicantDeptId) }}</template>
        </el-table-column>
        <el-table-column :label="activeTab === 'done' ? '本人结果' : '审批状态'" width="110">
          <template #default="{ row }"><el-tag :type="displayStatusType(row)">{{ displayStatusLabel(row) }}</el-tag></template>
        </el-table-column>
        <el-table-column :label="activeTab === 'done' ? '审批时间' : '到达时间'" min-width="170">
          <template #default="{ row }">{{ formatTaskTime(row) }}</template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="110">
          <template #default="{ row }"><el-button link type="primary" @click="openDetail(row)">查看详情</el-button></template>
        </el-table-column>
      </el-table>
      <Pagination
        v-model:limit="queryParams.pageSize"
        v-model:page="queryParams.pageNo"
        :total="total"
        @pagination="getList"
      />
    </ContentWrap>

    <Dialog
      v-model="detailVisible"
      title="业务审批详情"
      width="min(1120px, calc(100vw - 32px))"
      @close="clearDetail"
    >
      <div v-loading="detailLoading" class="approval-detail">
        <div v-if="detailError" class="approval-detail__error" role="alert">
          <el-alert :closable="false" :title="detailError" show-icon type="error" />
          <el-button plain type="primary" @click="retryDetail">重新加载</el-button>
        </div>

        <template v-else-if="detailApplication && selectedMeta">
          <section v-if="!isStockCostAdjustment" class="approval-detail__summary">
            <div>
              <span>{{ applicationTypeLabel(detailApplication.applicationType, detailApplication.planType) }}</span>
              <h2 :class="{ 'approval-detail__number': isInboundReversal || isStockCostAdjustment }" :title="detailApplication.applicationNo">{{ detailApplication.applicationNo || '申请单号不可用' }}</h2>
              <p>{{ formatBusinessName(detailApplication.projectName, detailApplication.projectId) }}</p>
            </div>
            <el-tag :type="statusType(detailApplication.approvalStatus)">
              {{ statusLabel(detailApplication.approvalStatus) }}
            </el-tag>
          </section>

          <template v-if="isStockCostAdjustment">
            <div v-if="businessDetailError" class="approval-preview-error" role="alert">
              <el-alert :closable="false" :title="businessDetailError" show-icon type="error" />
              <el-button plain @click="retryDetail">重新加载</el-button>
            </div>
            <StockCostAdjustmentDetail v-else-if="detail?.stockCostAdjustment && !detailLoading" :detail="detail.stockCostAdjustment" :active="detailVisible && activeTab === 'todo'" @completed="handleApprovalCompleted" />
          </template>
          <template v-else-if="isInboundReversal">
            <div v-if="businessDetailError" class="approval-preview-error" role="alert">
              <el-alert :closable="false" :title="businessDetailError" show-icon type="error" />
              <el-button plain @click="retryDetail">重新加载</el-button>
            </div>
            <InboundReversalHistory v-else-if="detail?.inboundReversal" :application="detail.inboundReversal.application" :history="detail.inboundReversal.history" :history-tasks="detail.historyTasks" />
          </template>
          <section v-else class="approval-detail__section">
            <header><h3>申请详情</h3><span>业务字段</span></header>
            <div v-if="businessDetailError" class="approval-preview-error" role="alert">
              <el-alert :closable="false" :title="businessDetailError" show-icon type="warning" />
              <el-button plain @click="loadBusinessDetail">重试业务详情</el-button>
            </div>
            <dl v-else class="approval-detail__fields">
              <div v-for="row in businessDetailRows" :key="row.key">
                <dt>{{ row.label }}</dt>
                <dd>{{ row.value }}</dd>
              </div>
            </dl>
          </section>

          <PurchasePricing v-if="businessPurchasePlan?.purchaseItems?.length && !businessDetailError" ref="purchasePricing" :items="businessPurchasePlan.purchaseItems" :task-id="selectedTask?.taskId || ''" :process-instance-id="detailApplication.processInstanceId" :enabled="activeTab === 'todo' && detail?.canPricePurchase === true" :disabled="approvalSubmitting" @refreshed="handlePricingRefreshed" />

          <ProjectApplicationApprovalActions
            v-if="!isStockCostAdjustment && (!isInboundReversal || (!!detail?.inboundReversal && !detailLoading && !businessDetailError))"
            :approve-disabled="!!purchasePricing?.blocked"
            @busy-change="approvalSubmitting = $event"
            :application-no="detailApplication.applicationNo"
            :process-instance-id="detailApplication.processInstanceId"
            @completed="handleApprovalCompleted"
          />

          <section v-if="selectedGenericMeta" class="approval-detail__section">
            <ProjectApprovalTracePanel
              :key="approvalTraceRevision"
              :business-id="String(detailApplication.applicationId)"
              :business-type="selectedGenericMeta.traceType"
            />
          </section>

          <section v-if="selectedGenericMeta" class="approval-detail__section">
            <ProjectAttachmentPanel
              :readonly="selectedGenericMeta.objectCode === 'project_plan_approval'"
              :biz-id="String(detailApplication.applicationId)"
              :object-code="selectedGenericMeta.objectCode"
            />
          </section>

          <ProjectOperationLogPanel
            v-if="selectedGenericMeta"
            :scope="{
              type: 'object',
              projectId: String(detailApplication.projectId || ''),
              objectCode: selectedGenericMeta.objectCode,
              bizId: String(detailApplication.applicationId)
            }"
          />
        </template>
      </div>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import PurchasePricing from './PurchasePricing.vue'
import InboundReversalHistory from '@/views/project/material/inbound/InboundReversalHistory.vue'
import { readInboundReversalDetail } from '@/api/project/material/inboundReversal'
import StockCostAdjustmentDetail from '@/views/project/stockCostAdjustment/StockCostAdjustmentDetail.vue'
import { readStockCostAdjustmentDetail } from '@/api/project/stockCostAdjustment'
import { isUnpricedPurchase } from '../planApproval/purchaseItems'
import { getPlanApprovalBudget } from '../planApproval/planApprovalAmounts'
import { normalizePlanApprovalType } from '../planApproval/planApprovalTypes'
import { getPlanApprovalTypeLabel } from '../planApproval/planApprovalTypes'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatTaxMoney, taxRateText } from '../shared/taxMoney'
import { computed, reactive, ref } from 'vue'
import {
  ProjectApprovalApi,
  type ProjectApprovalApplicationType,
  type ProjectApprovalTaskDetailVO,
  type ProjectApprovalTaskVO
} from '@/api/project/approval'
import { ProjectCostApplyApi, type ProjectCostApplyVO } from '@/api/project/costApply'
import {
  ProjectMaterialRequisitionApi,
  type ProjectMaterialRequisitionVO
} from '@/api/project/materialRequisition'
import { ProjectPlanApprovalApi, type ProjectPlanApprovalVO } from '@/api/project/planApproval'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import ProjectApplicationApprovalActions from '@/views/project/shared/ProjectApplicationApprovalActions.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'

defineOptions({ name: 'ProjectApproval' })

type ApprovalTab = 'todo' | 'done'
const applicationMetas = {
  cost_apply: { objectCode: 'project_cost_apply', traceType: 'cost-apply' },
  material_requisition: { objectCode: 'project_material_requisition', traceType: 'material-requisition' },
  plan_approval: { objectCode: 'project_plan_approval', traceType: 'plan-approval' },
  inbound_reversal: { objectCode: 'project_inbound_reversal', traceType: '' },
  stock_cost_adjustment: { objectCode: 'project_stock_cost_adjustment', traceType: '' }
} as const

const activeTab = ref<ApprovalTab>('todo')
const loading = ref(false)
const listError = ref('')
const list = ref<ProjectApprovalTaskVO[]>([])
const total = ref(0)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  applicationType: undefined as ProjectApprovalApplicationType | undefined
})
let listRequestSequence = 0

const getList = async () => {
  const sequence = ++listRequestSequence
  loading.value = true
  listError.value = ''
  try {
    const request = activeTab.value === 'todo' ? ProjectApprovalApi.getTodoPage : ProjectApprovalApi.getDonePage
    const data = await request({ ...queryParams })
    if (sequence !== listRequestSequence) return
    list.value = data.list
    total.value = data.total
  } catch {
    if (sequence === listRequestSequence) listError.value = '审批列表加载失败，已保留当前页面数据。'
  } finally {
    if (sequence === listRequestSequence) loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  void getList()
}
const resetQuery = () => {
  queryParams.applicationType = undefined
  handleQuery()
}
const handleTabChange = () => handleQuery()

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const businessDetailError = ref('')
const selectedTask = ref<ProjectApprovalTaskVO>()
const detail = ref<ProjectApprovalTaskDetailVO>()
const approvalTraceRevision = ref(0)
type BusinessDetailRow = { key: string; label: string; value: string }
const businessPurchasePlan = ref<ProjectPlanApprovalVO>()
const purchasePricing = ref<InstanceType<typeof PurchasePricing>>()
const approvalSubmitting = ref(false)
const handlePricingRefreshed = (refreshed: ProjectApprovalTaskDetailVO) => {
  detail.value = refreshed
  if (businessPurchasePlan.value) {
    businessPurchasePlan.value = { ...businessPurchasePlan.value, amount: refreshed.application?.amount, purchaseItems: refreshed.purchaseItems }
    businessDetailRows.value = planDetailRows(businessPurchasePlan.value)
  }
}
const businessDetailRows = ref<BusinessDetailRow[]>([])
let detailRequestSequence = 0
let businessDetailRequestSequence = 0

const detailApplication = computed(() => detail.value?.application || selectedTask.value)
const isInboundReversal = computed(() => detailApplication.value?.applicationType === 'inbound_reversal')
const isStockCostAdjustment = computed(() => detailApplication.value?.applicationType === 'stock_cost_adjustment')
const selectedMeta = computed(() => {
  const type = detailApplication.value?.applicationType
  return type ? applicationMetas[type] : undefined
})
const selectedGenericMeta = computed(() => {
  const type = detailApplication.value?.applicationType
  return type && type !== 'inbound_reversal' && type !== 'stock_cost_adjustment' ? applicationMetas[type] : undefined
})
const displayDate = (value: unknown) =>
  formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')
const displayDateTime = (value: unknown) =>
  formatDisplayDateTime(value, value == null || value === '' ? '—' : '时间异常')
const displayAmount = (value: unknown) => value == null || value === '' ? '—' : `${formatTaxMoney(value)} 元`
const textValue = (value: unknown) => value == null || value === '' ? '—' : String(value)
const costDetailRows = (data: ProjectCostApplyVO): BusinessDetailRow[] => [
  { key: 'applyNo', label: '申请单号', value: textValue(data.applyNo) },
  { key: 'project', label: '项目名称', value: formatBusinessName(data.projectName, data.projectId) },
  { key: 'applicant', label: '申请人', value: formatBusinessName(data.applicantUserName, data.applicantUserId) },
  { key: 'department', label: '申请部门', value: formatBusinessName(data.applicantDeptName, data.applicantDeptId) },
  { key: 'costType', label: '费用类型', value: textValue(data.costType) },
  { key: 'amount', label: '费用金额', value: displayAmount(data.effectiveAmount ?? data.netAmount ?? data.amount) },
  { key: 'grossAmount', label: '含税费用金额', value: displayAmount(data.amount) },
  { key: 'taxRate', label: '税率', value: data.taxRate == null || data.taxRate === '' ? '—' : `${taxRateText(data.taxRate)}%` },
  { key: 'netAmount', label: '税后费用金额', value: displayAmount(data.netAmount) },
  { key: 'occurDate', label: '发生日期', value: displayDate(data.occurDate) },
  { key: 'description', label: '费用说明', value: textValue(data.description) },
  { key: 'createTime', label: '创建时间', value: displayDateTime(data.createTime) }
]
const materialDetailRows = (data: ProjectMaterialRequisitionVO): BusinessDetailRow[] => [
  { key: 'requisitionNo', label: '申请单号', value: textValue(data.requisitionNo) },
  { key: 'project', label: '项目名称', value: formatBusinessName(data.projectName, data.projectId) },
  { key: 'applicant', label: '申请人', value: formatBusinessName(data.applicantUserName, data.applicantUserId) },
  { key: 'department', label: '申请部门', value: formatBusinessName(data.applicantDeptName, data.applicantDeptId) },
  { key: 'reason', label: '申请原因', value: textValue(data.reason) },
  {
    key: 'items',
    label: '物料明细',
    value: data.items?.length
      ? data.items.map((item) => `${formatBusinessName(item.materialName, item.materialId)} × ${formatDecimalDisplay(item.qty)}`).join('；')
      : '暂无物料明细'
  },
  { key: 'createTime', label: '创建时间', value: displayDateTime(data.createTime) }
]
const planDetailRows = (data: ProjectPlanApprovalVO): BusinessDetailRow[] => [
  { key: 'planNo', label: '计划单号', value: textValue(data.planNo) },
  { key: 'project', label: '项目名称', value: formatBusinessName(data.projectName, data.projectId) },
  { key: 'applicant', label: '申请人', value: formatBusinessName(data.applicantUserName, data.applicantUserId) },
  { key: 'department', label: '申请部门', value: formatBusinessName(data.applicantDeptName, data.applicantDeptId) },
  { key: 'planType', label: '计划类型', value: getPlanApprovalTypeLabel(data.planType) },
  { key: 'supplier', label: '供应商', value: textValue(data.supplier) },
  ...(normalizePlanApprovalType(data.planType || '') === 'outsourcing' ? [] : [
    { key: 'amount', label: '计划金额', value: isUnpricedPurchase(data) ? '待采购定价' : displayAmount(data.effectiveAmount ?? data.netAmount ?? data.amountText ?? data.amount) }
  ]),
  { key: 'budget', label: '预算金额', value: displayAmount(getPlanApprovalBudget(data)) },
  { key: 'content', label: '计划内容', value: textValue(data.content) },
  { key: 'reason', label: '申请原因', value: textValue(data.reason) },
  { key: 'remark', label: '备注', value: textValue(data.remark) },
  { key: 'submitTime', label: '提交时间', value: displayDateTime(data.submitTime) },
  { key: 'createTime', label: '创建时间', value: displayDateTime(data.createTime) }
]

const loadBusinessDetail = async () => {
  const application = detailApplication.value
  if (!application) return
  const sequence = ++businessDetailRequestSequence
  businessDetailError.value = ''
  businessPurchasePlan.value = undefined
  try {
    let rows: BusinessDetailRow[]
    if (application.applicationType === 'cost_apply') {
      rows = costDetailRows(await ProjectCostApplyApi.getCostApply(application.applicationId))
    } else if (application.applicationType === 'material_requisition') {
      rows = materialDetailRows(await ProjectMaterialRequisitionApi.getRequisition(application.applicationId))
    } else if (application.applicationType === 'plan_approval') {
      const plan = await ProjectPlanApprovalApi.getPlan(application.applicationId)
      rows = planDetailRows(plan)
      if (sequence === businessDetailRequestSequence) businessPurchasePlan.value = plan
    } else if (application.applicationType === 'inbound_reversal') {
      detail.value!.inboundReversal = readInboundReversalDetail(detail.value!.inboundReversal!, String(application.applicationId))
      rows = []
    } else if (application.applicationType === 'stock_cost_adjustment') {
      detail.value!.stockCostAdjustment = readStockCostAdjustmentDetail(detail.value!.stockCostAdjustment, String(application.applicationId))
      rows = []
    } else {
      throw new Error('审批业务类型无效')
    }
    if (sequence === businessDetailRequestSequence) businessDetailRows.value = rows
  } catch (cause) {
    if (sequence !== businessDetailRequestSequence) return
    businessDetailRows.value = []
    if (application.applicationType === 'inbound_reversal') {
      console.error('入库数量冲销审批详情加载失败', cause)
      businessDetailError.value = '入库数量冲销审批详情加载失败，请重新加载后办理。'
    } else if (application.applicationType === 'stock_cost_adjustment') {
      console.error('成本调整审批详情加载失败', cause)
      businessDetailError.value = '成本调整审批详情加载失败，请重新加载后办理。'
    } else businessDetailError.value = '业务详情加载失败，审批轨迹与附件仍可继续查看。'
  }
}

const loadDetail = async () => {
  const task = selectedTask.value
  if (!task) return
  const sequence = ++detailRequestSequence
  detailLoading.value = true
  detailError.value = ''
  businessDetailError.value = ''
  businessPurchasePlan.value = undefined
  detail.value = undefined
  businessDetailRows.value = []
  try {
    const data = await ProjectApprovalApi.getDetail(task.processInstanceId, task.taskId)
    if (sequence !== detailRequestSequence) return
    if (task.applicationType === 'stock_cost_adjustment' && (data.application?.applicationType !== task.applicationType || data.application?.applicationId !== task.applicationId || data.application?.processInstanceId !== task.processInstanceId)) throw new Error('成本调整审批详情与当前申请不一致')
    detail.value = data
    await loadBusinessDetail()
  } catch {
    if (sequence === detailRequestSequence) detailError.value = '审批详情加载失败，请重试。'
  } finally {
    if (sequence === detailRequestSequence) detailLoading.value = false
  }
}

const openDetail = (task: ProjectApprovalTaskVO) => {
  selectedTask.value = task
  detailVisible.value = true
  void loadDetail()
}
const retryDetail = () => void loadDetail()
const clearDetail = () => {
  detailRequestSequence += 1
  businessDetailRequestSequence += 1
  selectedTask.value = undefined
  detail.value = undefined
  businessDetailRows.value = []
  detailError.value = ''
  businessDetailError.value = ''
  businessPurchasePlan.value = undefined
  detailLoading.value = false
}
const handleApprovalCompleted = async () => {
  const task = selectedTask.value
  const sequence = detailRequestSequence
  await getList()
  if (!task || !detailVisible.value || selectedTask.value !== task || sequence !== detailRequestSequence) return
  await loadDetail()
  if (detailVisible.value && selectedTask.value === task && sequence + 1 === detailRequestSequence) {
    approvalTraceRevision.value += 1
  }
}

const applicationTypeLabel = (type?: ProjectApprovalApplicationType, planType?: string) => {
  const subtype = planType?.trim().toLowerCase()
  if (type === 'plan_approval' && (subtype === 'purchase' || subtype === '采购')) return '采购审批'
  return ({
  cost_apply: '费用申请',
  material_requisition: '领料申请',
  plan_approval: '计划 / 外协审批',
  inbound_reversal: '入库数量冲销',
  stock_cost_adjustment: '成本调整'
}[type || ''] || '业务审批')
}
const statusLabel = (status?: string) => ({
  draft: '草稿', submitted: '已提交', processing: '审批中', approved: '已通过',
  confirmed: '已确认', rejected: '已驳回', withdrawn: '已撤回', canceled: '已取消',
  superseded: '已废弃', voided: '已作废',
  warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账'
}[status || ''] || '状态未知')
const statusType = (status?: string) => {
  if (status === 'approved' || status === 'confirmed' || status === 'posted') return 'success'
  if (status === 'rejected' || status === 'voided') return 'danger'
  if (status === 'processing' || status === 'submitted' || status === 'warehouse_pending' || status === 'finance_pending') return 'warning'
  return 'info'
}
const taskStatusLabels: Record<number, string> = {
  [-2]: '已跳过', [-1]: '未开始', [0]: '待审批', [1]: '审批中',
  [2]: '已通过', [3]: '未通过', [4]: '已取消', [5]: '已退回', [7]: '通过中'
}
const taskStatusLabel = (status?: number) => status == null
  ? '状态未知' : taskStatusLabels[status] || '状态未知'
const taskStatusType = (status?: number) => {
  if (status === 2) return 'success'
  if (status === 3) return 'danger'
  if (status === 4 || status === 5 || status === 7) return 'warning'
  return 'info'
}
const displayStatusLabel = (row: ProjectApprovalTaskVO) => activeTab.value === 'done'
  ? taskStatusLabel(row.status) : statusLabel(row.approvalStatus)
const displayStatusType = (row: ProjectApprovalTaskVO) => activeTab.value === 'done'
  ? taskStatusType(row.status) : statusType(row.approvalStatus)
const formatTaskTime = (row: ProjectApprovalTaskVO) => {
  const value = activeTab.value === 'done' ? row.endTime : row.createTime
  return formatDisplayDateTime(value, value ? '时间异常' : '—')
}

void getList()
</script>

<style scoped>
.project-approval-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  min-width: 0;
  gap: 16px;
  padding: 4px 4px 28px;
  color: var(--ui-text);
  background: var(--ui-canvas);
}

.approval-hero :deep(.el-card__body),
.approval-detail__summary,
.approval-detail__section > header,
.approval-list-error,
.approval-detail__error,
.approval-preview-error {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.approval-hero,
.approval-filter-card,
.approval-data-card {
  margin-bottom: 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.approval-hero {
  position: relative;
  border-left: 4px solid var(--ui-navy-900);
  border-radius: var(--ui-radius-lg);
}

.approval-hero::after {
  position: absolute;
  bottom: 8px;
  left: 24px;
  width: min(420px, 46%);
  height: 1px;
  background: var(--ui-gold-400);
  content: '';
}

.approval-hero :deep(.el-card__body) {
  min-height: 132px;
  align-items: center;
}

.approval-hero__eyebrow,
.approval-card-heading span {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: .14em;
}

.approval-hero h1 {
  margin: 5px 0;
  color: var(--ui-navy-950);
  font-size: 30px;
}

.approval-hero p,
.approval-hero__metric span,
.approval-hero__metric small {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.approval-hero__metric {
  display: grid;
  min-width: 120px;
  justify-items: end;
}

.approval-hero__metric strong {
  color: var(--ui-navy-950);
  font-size: 34px;
  font-variant-numeric: tabular-nums;
}

.approval-card-heading {
  margin-bottom: 18px;
}

.approval-card-heading h2 {
  margin: 4px 0 0;
  color: var(--ui-navy-900);
  font-size: 17px;
}

.approval-list-error,
.approval-detail__error,
.approval-preview-error {
  margin-bottom: 16px;
}

.approval-list-error :deep(.el-alert),
.approval-detail__error :deep(.el-alert),
.approval-preview-error :deep(.el-alert) {
  flex: 1;
}

.approval-detail {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  min-width: 0;
  max-width: 100%;
  min-height: 180px;
  gap: 16px;
}
.approval-detail > * { min-width: 0; max-width: 100%; box-sizing: border-box; }

.approval-detail__summary,
.approval-detail__section {
  padding: 18px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
}

.approval-detail__summary {
  border-top: 3px solid var(--ui-gold-500);
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface));
}

.approval-detail__summary span,
.approval-detail__section header span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.approval-detail__summary h2,
.approval-detail__section h3 {
  margin: 4px 0;
  color: var(--ui-navy-950);
}

.approval-detail__summary p {
  margin: 0;
  color: var(--ui-text-secondary);
}

.approval-detail__summary > div { min-width: 0; }
.approval-detail__number { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }

.approval-detail__section > header {
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--ui-border);
}

.approval-detail__section h3 {
  font-size: 16px;
}

.approval-detail__fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  overflow: hidden;
  margin: 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
}

.approval-detail__fields > div {
  display: grid;
  grid-template-columns: minmax(110px, .7fr) minmax(0, 1.3fr);
  min-width: 0;
  border-bottom: 1px solid var(--ui-border);
}

.approval-detail__fields > div:nth-child(odd) {
  border-right: 1px solid var(--ui-border);
}

.approval-detail__fields dt,
.approval-detail__fields dd {
  margin: 0;
  padding: 11px 12px;
}

.approval-detail__fields dt {
  background: var(--ui-canvas);
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.approval-detail__fields dd {
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-size: 13px;
}

.approval-detail__fields dd p {
  margin: 0 0 7px;
}

.approval-detail__fields dd p span {
  margin-right: 8px;
  color: var(--ui-text-secondary);
}

@media (max-width: 760px) {
  .approval-hero :deep(.el-card__body),
  .approval-detail__summary {
    flex-direction: column;
  }

  .approval-hero__metric {
    justify-items: start;
  }

  .approval-detail__fields {
    grid-template-columns: minmax(0, 1fr);
  }

  .approval-detail__fields > div:nth-child(odd) {
    border-right: 0;
  }
}
</style>
