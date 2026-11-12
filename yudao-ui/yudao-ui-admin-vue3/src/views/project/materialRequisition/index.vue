<template>
  <main class="requisition-page" aria-labelledby="requisition-page-title">
    <header class="page-header">
      <div class="page-header__copy">
        <span class="page-eyebrow">MATERIAL CONTROL · 领用流转</span>
        <div class="page-title-row">
          <span class="page-title-icon" aria-hidden="true"><Icon icon="ep:takeaway-box" :size="24" /></span>
          <div>
            <h1 id="requisition-page-title">领料申请</h1>
            <p>统一管理领料草稿、审批版本与库存扣减来源。</p>
          </div>
        </div>
      </div>
      <div class="page-header__actions">
        <div class="page-header__context">
          <span>库存规则</span>
          <strong>审批通过后扣减</strong>
          <small>历史版本只读留痕</small>
        </div>
        <el-button v-if="canConfigureProcess" @click="processSettingsRef?.open()">
          <Icon class="mr-5px" icon="ep:setting" />审批流程设置
        </el-button>
        <el-button v-hasPermi="['project:material-requisition:create']" type="primary" @click="openForm('create')">
          <Icon class="mr-5px" icon="ep:plus" />新增领料申请
        </el-button>
      </div>
      <div class="business-trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="section-heading">
        <div><span>FILTERS</span><h2>筛选领料申请</h2></div>
        <p>按申请单、项目、申请主体、审批状态和风险等级定位记录</p>
      </div>
      <el-form ref="queryFormRef" class="filter-form -mb-15px" :inline="true" :model="queryParams" label-width="88px" @submit.prevent>
        <el-form-item label="申请单号" prop="requisitionNo">
          <el-input v-model="queryParams.requisitionNo" clearable placeholder="请输入申请单号" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId">
          <ProjectSelect v-model="queryParams.projectId" class="!w-240px" />
        </el-form-item>
        <el-form-item :error="queryErrors.applicantUserId" label="申请人" prop="applicantUserId">
          <FilterUserSelect v-model="queryParams.applicantUserId" />
        </el-form-item>
        <el-form-item :error="queryErrors.applicantDeptId" label="申请部门" prop="applicantDeptId">
          <FilterDeptSelect v-model="queryParams.applicantDeptId" />
        </el-form-item>
        <el-form-item label="审批状态" prop="approvalStatus">
          <el-select v-model="queryParams.approvalStatus" clearable placeholder="全部状态"><el-option v-for="option in approvalStatusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select>
        </el-form-item>
        <el-form-item label="AI 风险" prop="aiRiskLevel">
          <el-select v-model="queryParams.aiRiskLevel" clearable placeholder="全部风险"><el-option label="低" value="low" /><el-option label="中" value="medium" /><el-option label="高" value="high" /></el-select>
        </el-form-item>
        <el-form-item class="filter-form__actions">
          <el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="data-card" :body-style="{ padding: '0' }">
      <div class="data-card__header">
        <div><span>REQUISITION REGISTER</span><h2>领料申请列表</h2><p>草稿可编辑、提交或删除；已出库原单只读，追加领料另建申请。</p></div>
        <div class="result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>

      <section v-if="errorMessage" class="page-state page-state--error" role="alert">
        <span aria-hidden="true"><Icon icon="ep:warning" :size="24" /></span>
        <div><strong>领料申请暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <section v-if="actionErrorMessage" class="page-state page-state--action" role="alert">
        <span aria-hidden="true"><Icon icon="ep:circle-close" :size="24" /></span>
        <div><strong>领料操作未完成</strong><p>{{ actionErrorMessage }}</p></div>
        <el-button v-if="lastAction" plain type="primary" @click="retryAction">重试操作</el-button>
      </section>

      <div v-if="!errorMessage || list.length" class="table-shell">
        <el-table v-loading="loading" class="requisition-table" :data="list">
          <el-table-column label="申请单号" min-width="170" prop="requisitionNo" show-overflow-tooltip />
          <el-table-column label="成本归属" min-width="155" show-overflow-tooltip><template #default="{ row }">{{ row.ownerType === 'COMPANY' ? '公司' : formatBusinessName(row.projectName, row.projectId) }}</template></el-table-column>
          <el-table-column label="领料有效金额" min-width="145" align="right"><template #default="{ row }">{{ getEffectiveAmount(row) }}</template></el-table-column>
          <el-table-column align="center" label="申请人" min-width="145" prop="applicantUserName"><template #default="{ row }">{{ formatBusinessName(row.applicantUserName, row.applicantUserId) }}</template></el-table-column>
          <el-table-column align="center" label="申请部门" min-width="145" prop="applicantDeptName"><template #default="{ row }">{{ formatBusinessName(row.applicantDeptName, row.applicantDeptId) }}</template></el-table-column>
          <el-table-column align="center" label="版本" width="98">
            <template #default="{ row }"><span class="version-mark">V{{ row.versionNo ?? 1 }}</span><el-tag v-if="row.latestFlag !== false" class="ml-4px" size="small">最新</el-tag></template>
          </el-table-column>
          <el-table-column align="center" label="明细数" width="82"><template #default="{ row }">{{ row.itemCount ?? row.items?.length ?? '—' }}</template></el-table-column>
          <el-table-column align="center" label="审批状态" width="112"><template #default="{ row }"><el-tag effect="light" :type="getStatusMeta(row.approvalStatus).type">{{ getStatusMeta(row.approvalStatus).label }}</el-tag></template></el-table-column>
          <el-table-column align="center" label="AI 风险" width="92"><template #default="{ row }">{{ getRiskLabel(row.aiRiskLevel) }}</template></el-table-column>
          <el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => formatDisplayDateTime(row.createTime, row.createTime ? '时间异常' : '—')" />
          <el-table-column align="center" fixed="right" label="操作" width="300">
            <template #default="{ row }">
              <div class="table-actions">
                <el-button link type="primary" @click="openDetail(row.id)">详情 / 版本</el-button>
                <el-button v-if="actionsFor(row).edit" v-hasPermi="['project:material-requisition:update']" :disabled="actionLoadingId !== undefined" link type="primary" @click="openForm('update', asLongString(row.id))">编辑</el-button>
                <el-button v-if="actionsFor(row).submit" v-hasPermi="['project:material-requisition:update']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="success" @click="executeAction(row, 'submit')">提交</el-button>
                <el-button v-if="actionsFor(row).withdraw" v-hasPermi="['project:material-requisition:update']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="warning" @click="executeWithdraw(row)">撤回</el-button>
                <el-button v-if="actionsFor(row).delete" v-hasPermi="['project:material-requisition:delete']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="danger" @click="executeAction(row, 'delete')">删除</el-button>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <div class="empty-state"><span aria-hidden="true"><Icon icon="ep:box" :size="30" /></span><strong>当前没有匹配的领料申请</strong><p>可调整筛选条件，或在具备权限时新建草稿。</p></div>
          </template>
        </el-table>
      </div>

      <div class="pagination-bar">
        <span>共 {{ total }} 条</span>
        <Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" />
      </div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="detail-drawer" destroy-on-close size="min(860px, 100%)" @closed="clearDetail">
      <template #header>
        <div class="drawer-header"><span>业务详情 · 版本留痕</span><strong>{{ detail?.requisitionNo || '正在加载' }}</strong></div>
      </template>
      <div v-loading="detailLoading || versionLoading" class="detail-content">
        <section v-if="detailErrorMessage" class="page-state page-state--error" role="alert">
          <span aria-hidden="true"><Icon icon="ep:warning" :size="24" /></span><div><strong>领料详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试详情</el-button>
        </section>
        <template v-if="detail">
          <div class="detail-summary">
            <article><span>审批状态</span><strong>{{ getStatusMeta(detail.approvalStatus).label }}</strong><small>{{ detail.processInstanceId ? '流程已发起' : '尚未发起流程' }}</small></article>
            <article><span>当前版本</span><strong>V{{ detail.versionNo ?? 1 }}</strong><small>{{ detail.latestFlag !== false ? '最新版本' : '历史版本' }}</small></article>
            <article><span>领料明细</span><strong>{{ detail.items?.length ?? 0 }}</strong><small>条物料记录</small></article>
          </div>
          <section class="detail-section"><header><Icon icon="ep:document" /><h3>申请信息</h3></header><dl class="detail-grid"><div><dt>申请单号</dt><dd>{{ detail.requisitionNo }}</dd></div><div><dt>成本归属</dt><dd>{{ detail.ownerType === 'COMPANY' ? '公司' : formatBusinessName(detail.projectName, detail.projectId) }}</dd></div><div v-if="detail.planApprovalId"><dt>历史关联计划</dt><dd>{{ formatBusinessName(detail.planApprovalNo, detail.planApprovalId) }}</dd></div><div><dt>申请人</dt><dd>{{ formatBusinessName(detail.applicantUserName, detail.applicantUserId) }}</dd></div><div><dt>申请部门</dt><dd>{{ formatBusinessName(detail.applicantDeptName, detail.applicantDeptId) }}</dd></div><div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(detail.createTime, detail.createTime ? '时间异常' : '—') }}</dd></div><div><dt>AI 风险</dt><dd>{{ getRiskLabel(detail.aiRiskLevel) }}</dd></div></dl></section>
          <section class="detail-section"><ProjectApprovalTracePanel business-type="material-requisition" :business-id="detail.id" /></section>
          <ProjectApplicationApprovalActions
            v-if="detail.processInstanceId"
            :application-no="detail.requisitionNo"
            :process-instance-id="detail.processInstanceId"
            @completed="handleDetailApprovalCompleted"
          />
          <section class="detail-section"><header><Icon icon="ep:chat-line-square" /><h3>领料原因</h3></header><p class="detail-copy">{{ detail.reason || '暂无领料原因' }}</p></section>
          <section class="detail-section"><header><Icon icon="ep:list" /><h3>领料明细</h3></header><el-table :data="detail.items ?? []" border empty-text="暂无领料明细" size="small"><el-table-column align="center" label="序号" type="index" width="65" /><el-table-column align="center" label="物料名称" min-width="150" prop="materialName"><template #default="{ row }">{{ formatBusinessName(row.materialName, row.materialId) }}</template></el-table-column><el-table-column label="仓库" min-width="140"><template #default="{ row }">{{ row.warehouseName || '仓库名称未提供' }}</template></el-table-column><el-table-column align="right" label="数量" prop="qty" width="130" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" /><el-table-column label="备注" min-width="190" prop="remark" show-overflow-tooltip /></el-table></section>
          <MaterialRequisitionOutboundResult :key="detail.id" class="detail-section" :requisition-id="detail.id" :active="detailDrawerVisible" />
          <section class="detail-section"><header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header><dl v-if="getCustomFieldEntries(detail.customData).length" class="custom-grid"><div v-for="([name, value], index) in getCustomFieldEntries(detail.customData)" :key="`${name}-${index}`"><dt>{{ name }}</dt><dd>{{ formatCustomFieldValue(value) }}</dd></div></dl><el-empty v-else :image-size="54" description="暂无自定义字段" /></section>
          <section class="detail-section"><ProjectAttachmentPanel object-code="project_material_requisition" :biz-id="asLongString(detail.id)" /></section>
          <ProjectOperationLogPanel :scope="{ type: 'object', projectId: detail.projectId == null ? undefined : asLongString(detail.projectId), objectCode: 'project_material_requisition', bizId: asLongString(detail.id) }" />
        </template>

        <section class="detail-section version-section"><header><Icon icon="ep:share" /><h3>版本链</h3></header><section v-if="versionErrorMessage" class="page-state page-state--error" role="alert"><span aria-hidden="true"><Icon icon="ep:warning" :size="22" /></span><div><strong>版本链暂时无法加载</strong><p>{{ versionErrorMessage }}</p></div><el-button plain size="small" type="primary" @click="retryVersion">重试</el-button></section><el-table v-else :data="versionChain" empty-text="暂无版本记录" size="small"><el-table-column label="申请单号" min-width="170" prop="requisitionNo" show-overflow-tooltip /><el-table-column align="center" label="版本" prop="versionNo" width="80" /><el-table-column align="center" label="最新" width="75"><template #default="{ row }">{{ row.latestFlag === false ? '否' : '是' }}</template></el-table-column><el-table-column align="center" label="审批状态" width="110"><template #default="{ row }">{{ getStatusMeta(row.approvalStatus).label }}</template></el-table-column><el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => formatDisplayDateTime(row.createTime, row.createTime ? '时间异常' : '—')" /></el-table></section>
      </div>
    </el-drawer>

    <ApprovalProcessSettings
      ref="processSettingsRef"
      object-code="project_material_requisition"
      object-name="领料申请"
      @saved="actionErrorMessage = ''; lastAction = undefined"
    />
    <MaterialRequisitionForm ref="formRef" @success="handleFormSuccess" />
  </main>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance } from 'element-plus'
import { ProjectMaterialRequisitionApi, type ProjectMaterialRequisitionPageReqVO, type ProjectMaterialRequisitionVO } from '@/api/project/materialRequisition'
import { checkPermi } from '@/utils/permission'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import ProjectApplicationApprovalActions from '@/views/project/shared/ProjectApplicationApprovalActions.vue'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import MaterialRequisitionForm from './MaterialRequisitionForm.vue'
import MaterialRequisitionOutboundResult from './MaterialRequisitionOutboundResult.vue'
import { formatBatchAmount } from '../warehouse/warehouseBatchDisplay'
import FilterUserSelect from '@/views/project/shared/FilterUserSelect.vue'
import FilterDeptSelect from '@/views/project/shared/FilterDeptSelect.vue'
import ApprovalProcessSettings from '@/views/project/shared/ApprovalProcessSettings.vue'
import { createAtomicActionLock, getRequisitionActions } from './materialRequisitionRules.mjs'

defineOptions({ name: 'ProjectMaterialRequisition' })

type StatusTagType = 'success' | 'warning' | 'danger' | 'info'
type FormMode = 'create' | 'update'
type RowActionKind = 'submit' | 'delete'
interface MaterialRequisitionFormExpose { open: (mode: FormMode, id?: string) => Promise<void> }
type QueryParams = Omit<ProjectMaterialRequisitionPageReqVO, 'projectId' | 'applicantUserId' | 'applicantDeptId'> & { projectId?: string; applicantUserId?: string; applicantDeptId?: string }

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const normalizePositiveLong = (value: unknown) => {
  const normalized = String(value ?? '').trim().replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
const asLongString = (value: unknown) => value == null ? '' : String(value)

const approvalStatusOptions: Array<{ label: string; value: string; type: StatusTagType }> = [
  { label: '草稿', value: 'draft', type: 'info' },
  { label: '已提交', value: 'submitted', type: 'warning' },
  { label: '审批中', value: 'processing', type: 'warning' },
  { label: '已通过', value: 'approved', type: 'success' },
  { label: '已确认', value: 'confirmed', type: 'success' },
  { label: '已驳回', value: 'rejected', type: 'danger' },
  { label: '已撤回', value: 'withdrawn', type: 'info' },
  { label: '已取消', value: 'canceled', type: 'info' },
  { label: '已废弃', value: 'superseded', type: 'info' },
  { label: '已作废', value: 'voided', type: 'info' }
]
const getStatusMeta = (status: string) => approvalStatusOptions.find((item) => item.value === status) || { label: '未知状态', value: status, type: 'info' as StatusTagType }
const riskLabels: Record<string, string> = { low: '低', medium: '中', high: '高' }
const getRiskLabel = (risk?: string) => riskLabels[risk || ''] || (risk ? '未知风险' : '未评估')
const actionsFor = (row: ProjectMaterialRequisitionVO) => getRequisitionActions(row)
const getEffectiveAmount = (row: ProjectMaterialRequisitionVO) => {
  const summary = row.outboundSummary
  if (summary?.resultStatus === 'POSTED' && summary.effectiveAmount != null) return formatBatchAmount(summary.effectiveAmount)
  return summary?.resultStatus === 'NOT_POSTED' ? '尚未出库' : summary?.resultStatus === 'LEGACY_NO_FIFO' ? '历史记录无批次' : '出库结果未提供'
}
const getCustomFieldEntries = (value?: Record<string, unknown>) => Object.entries(value || {})
const formatCustomFieldValue = (value: unknown): string => {
  if (value == null || value === '') return '-'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (Array.isArray(value)) return value.map(formatCustomFieldValue).filter((item) => item !== '-').join('、') || '-'
  if (typeof value === 'object') return Object.entries(value as Record<string, unknown>).map(([key, item]) => `${key}：${formatCustomFieldValue(item)}`).join('；') || '-'
  return typeof value === 'number' ? formatDecimalDisplay(value) : String(value)
}

const message = useMessage()
const processSettingsRef = ref<InstanceType<typeof ApprovalProcessSettings>>()
const canConfigureProcess = computed(() =>
  checkPermi(['project:object-def:create', 'project:object-def:update']))
const queryFormRef = ref<FormInstance>()
const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectMaterialRequisitionVO[]>([])
const queryErrors = reactive({ projectId: '', applicantUserId: '', applicantDeptId: '' })
const queryParams = reactive<QueryParams>({ pageNo: 1, pageSize: 10, requisitionNo: undefined, projectId: undefined, applicantUserId: undefined, applicantDeptId: undefined, approvalStatus: undefined, aiRiskLevel: undefined })
const runLatestListRequest = createLatestRequest()
const normalizeQueryLong = (field: 'projectId' | 'applicantUserId' | 'applicantDeptId') => {
  const raw = queryParams[field]
  if (!raw?.trim()) { queryParams[field] = undefined; queryErrors[field] = ''; return true }
  const normalized = normalizePositiveLong(raw)
  queryErrors[field] = normalized ? '' : '请输入有效的正整数 ID'
  if (normalized) queryParams[field] = normalized
  return !!normalized
}
const getList = async () => {
  if (!checkPermi(['project:material-requisition:query'])) { list.value = []; total.value = 0; errorMessage.value = '领料列表查询失败：没有查看权限'; return }
  if (!normalizeQueryLong('projectId') || !normalizeQueryLong('applicantUserId') || !normalizeQueryLong('applicantDeptId')) return
  await runLatestListRequest({
    request: ProjectMaterialRequisitionApi.getRequisitionPage,
    args: [{ ...queryParams }],
    onStart: () => { loading.value = true; errorMessage.value = '' },
    onSuccess: (data: PageResult<ProjectMaterialRequisitionVO[]>) => { if (!checkPermi(['project:material-requisition:query'])) { list.value = []; total.value = 0; errorMessage.value = '领料列表查询失败：没有查看权限'; return }; list.value = data.list; total.value = data.total },
    onError: () => { errorMessage.value = '领料申请列表未更新，已保留当前页面数据。请重新加载。' },
    onFinish: () => { loading.value = false }
  })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); Object.assign(queryErrors, { projectId: '', applicantUserId: '', applicantDeptId: '' }); handleQuery() }

const formRef = ref<MaterialRequisitionFormExpose>()
const openForm = (mode: FormMode, id?: string) => void formRef.value?.open(mode, id)
const handleFormSuccess = async () => {
  const id = detailId.value
  await Promise.all([getList(), id ? reloadDetailIfOpen(id) : undefined])
}
const handleDetailApprovalCompleted = async () => {
  const id = detailId.value
  await Promise.all([getList(), id ? reloadDetailIfOpen(id) : undefined])
}

const detailDrawerVisible = ref(false)
const detailId = ref<string>()
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detail = ref<ProjectMaterialRequisitionVO>()
const versionLoading = ref(false)
const versionErrorMessage = ref('')
const versionChain = ref<ProjectMaterialRequisitionVO[]>([])
const runLatestDetailRequest = createLatestRequest()
const runLatestVersionRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  if (!checkPermi(['project:material-requisition:query'])) { detail.value = undefined; detailErrorMessage.value = '领料详情查询失败：没有查看权限'; return }
  return runLatestDetailRequest({ request: ProjectMaterialRequisitionApi.getRequisition, args: [id], onStart: () => { detailLoading.value = true; detailErrorMessage.value = ''; detail.value = undefined }, onSuccess: (data: ProjectMaterialRequisitionVO) => { if (detailDrawerVisible.value && detailId.value === id) { if (!checkPermi(['project:material-requisition:query'])) { detailErrorMessage.value = '领料详情查询失败：没有查看权限'; return }; detail.value = data } }, onError: () => { if (detailDrawerVisible.value && detailId.value === id) detailErrorMessage.value = '领料详情加载失败，请重试详情。' }, onFinish: () => { if (detailId.value === id) detailLoading.value = false } })
}
const loadVersionChain = async (id: string) => {
  if (!checkPermi(['project:material-requisition:query'])) { versionChain.value = []; versionErrorMessage.value = '领料版本查询失败：没有查看权限'; return }
  return runLatestVersionRequest({ request: ProjectMaterialRequisitionApi.getVersionChain, args: [id], onStart: () => { versionLoading.value = true; versionErrorMessage.value = '' }, onSuccess: (data: ProjectMaterialRequisitionVO[]) => { if (!detailDrawerVisible.value || detailId.value !== id) return; if (!checkPermi(['project:material-requisition:query'])) { versionChain.value = []; versionErrorMessage.value = '领料版本查询失败：没有查看权限'; return }; versionChain.value = data }, onError: () => { if (detailDrawerVisible.value && detailId.value === id) versionErrorMessage.value = '版本链未加载，现有版本记录已保留。请重试。' }, onFinish: () => { if (detailId.value === id) versionLoading.value = false } })
}
const openDetail = async (id: string | number) => { detailId.value = asLongString(id); detail.value = undefined; versionChain.value = []; detailErrorMessage.value = ''; versionErrorMessage.value = ''; detailDrawerVisible.value = true; await Promise.all([loadDetail(detailId.value), loadVersionChain(detailId.value)]) }
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const retryVersion = () => { if (detailId.value) void loadVersionChain(detailId.value) }
const clearDetail = () => { detailId.value = undefined; detail.value = undefined; versionChain.value = []; detailErrorMessage.value = ''; versionErrorMessage.value = ''; detailLoading.value = false; versionLoading.value = false }
const reloadDetailIfOpen = async (id: string) => {
  if (!detailDrawerVisible.value || detailId.value !== id) return
  versionChain.value = []
  await Promise.all([loadDetail(id), loadVersionChain(id)])
}

const actionLock = createAtomicActionLock()
const actionSessionId = actionLock.startSession()
const actionLoadingId = ref<string>()
const actionErrorMessage = ref('')
const lastAction = ref<{ row: ProjectMaterialRequisitionVO; kind: RowActionKind }>()
const executeAction = async (row: ProjectMaterialRequisitionVO, kind: RowActionKind) => {
  await actionLock.run({
    sessionId: actionSessionId,
    action: async () => {
      const id = asLongString(row.id)
      actionLoadingId.value = id
      actionErrorMessage.value = ''
      lastAction.value = { row, kind }
      try {
        const current = await ProjectMaterialRequisitionApi.getRequisition(id)
        const available = actionsFor(current)
        if (kind === 'submit' ? !available.submit : !available.delete) throw new Error('申请状态已变化，仅最新草稿可以提交或删除')
        const confirmed = await confirmProjectAction(
          (content) => message.confirm(content),
          kind === 'submit' ? `确认提交领料申请 ${current.requisitionNo} 吗？审批通过后将由后端扣减库存。` : `确认删除领料草稿 ${current.requisitionNo} 吗？删除后不可恢复。`
        )
        if (!confirmed) { lastAction.value = undefined; return }
        const result = kind === 'submit' ? await ProjectMaterialRequisitionApi.submitRequisition({ id }) : await ProjectMaterialRequisitionApi.deleteRequisition(id)
        if (result !== true) throw new Error(kind === 'submit' ? '领料申请提交未成功' : '领料草稿删除未成功')
        message.success(kind === 'submit' ? '领料申请已提交审批' : '领料草稿已删除')
        lastAction.value = undefined
        if (kind === 'delete' && detailDrawerVisible.value && detailId.value === id) {
          detailDrawerVisible.value = false
          clearDetail()
        }
        await Promise.all([getList(), kind === 'submit' ? reloadDetailIfOpen(id) : undefined])
      } catch (error) {
        actionErrorMessage.value = error instanceof Error ? error.message : `领料申请${kind === 'submit' ? '提交' : '删除'}失败，页面数据已保留。请重试。`
      } finally {
        actionLoadingId.value = undefined
      }
    }
  })
}
const retryAction = () => { if (lastAction.value) void executeAction(lastAction.value.row, lastAction.value.kind) }

const executeWithdraw = async (row: ProjectMaterialRequisitionVO) => {
  await actionLock.run({
    sessionId: actionSessionId,
    action: async () => {
      const id = asLongString(row.id)
      actionLoadingId.value = id
      actionErrorMessage.value = ''
      lastAction.value = undefined
      try {
        const current = await ProjectMaterialRequisitionApi.getRequisition(id)
        if (!actionsFor(current).withdraw) throw new Error('审批节点已处理，当前申请不能撤回')
        const { value } = await message.prompt('请输入撤回原因', `撤回领料申请 ${current.requisitionNo}`)
        const reason = String(value || '').trim()
        if (!reason) throw new Error('撤回原因不能为空')
        const result = await ProjectMaterialRequisitionApi.withdrawRequisition(id, reason)
        if (result !== true) throw new Error('领料申请撤回未成功')
        message.success('领料申请已撤回')
        await Promise.all([getList(), reloadDetailIfOpen(id)])
      } catch (error) {
        if (error !== 'cancel' && error !== 'close') {
          actionErrorMessage.value = error instanceof Error ? error.message : '领料申请撤回失败，页面数据已保留。'
        }
      } finally {
        actionLoadingId.value = undefined
      }
    }
  })
}

onMounted(() => {
  const route = useRoute()
  // AppView 按 fullPath 缓存：同名不同来源属于不同实例。
  const sourceFullPath = route.fullPath
  let stopSourceWatch: (() => void) | undefined
  const activateSource = () => {
    if (stopSourceWatch || route.fullPath !== sourceFullPath) return
    stopSourceWatch = watch(() => route.query.id, async value => {
      if (route.fullPath !== sourceFullPath || value == null) return
      clearDetail(); detailDrawerVisible.value = true
      if (!checkPermi(['project:material-requisition:query'])) { detailErrorMessage.value = '领料来源查询失败：没有查看权限'; return }
      if (typeof value !== 'string' || !normalizePositiveLong(value)) { detailErrorMessage.value = '领料来源查询失败：来源标识无效'; return }
      await openDetail(value)
    }, { immediate: true })
  }
  const deactivateSource = () => {
    stopSourceWatch?.(); stopSourceWatch = undefined
    // 关闭并清空原 id，使离开后的详情/版本响应失效；返回时重新查询。
    detailDrawerVisible.value = false
    clearDetail()
  }
  onActivated(activateSource)
  onDeactivated(deactivateSource)
  onBeforeUnmount(deactivateSource)
  activateSource()
  void getList()
})
</script>

<style lang="scss" scoped>
.requisition-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.page-header { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.page-header::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.page-header__copy, .page-title-row, .page-header__actions { display: flex; }.page-header__copy { flex-direction: column; gap: 8px; }.page-eyebrow, .section-heading > div > span, .data-card__header > div:first-child > span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }.page-title-row { align-items: center; gap: 14px; }.page-title-icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }.page-header h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }.page-header p { margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.page-header__actions { flex: 0 0 auto; align-items: center; gap: 16px; }.page-header__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }.page-header__context span, .page-header__context small { color: var(--ui-text-secondary); font-size: 11px; }.page-header__context strong { color: var(--ui-navy-800); font-size: 14px; }.business-trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }.business-trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }.business-trail i:nth-child(1) { left: 0; }.business-trail i:nth-child(2) { left: 48%; }.business-trail i:nth-child(3) { right: 0; }
.filter-card, .data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.section-heading, .data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }.section-heading { margin-bottom: 18px; }.section-heading h2, .data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 18px; }.section-heading p, .data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }.filter-form__actions { margin-left: auto; }.data-card { margin-top: 16px; overflow: hidden; }.data-card__header { padding: 20px 22px 17px; border-bottom: 1px solid var(--ui-border); }.result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 20px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); }.result-count strong { color: var(--ui-blue-600); font-family: 'DIN Alternate', sans-serif; font-size: 28px; }.result-count span, .result-count small { font-size: 11px; }
.table-actions { display: flex; align-items: center; justify-content: center; white-space: nowrap; }
.table-actions :deep(.el-button + .el-button) { margin-left: 12px; }
.table-shell { min-width: 0; overflow: hidden; }.table-shell :deep(.el-table th.el-table__cell) { color: var(--ui-navy-800); font-weight: 700; }.table-shell :deep(.el-table td.el-table__cell), .table-shell :deep(.el-table th.el-table__cell) { height: 48px; }.version-mark { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-weight: 700; }.page-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 13px; margin: 16px 22px; padding: 14px 16px; border: 1px solid color-mix(in srgb, var(--ui-danger) 30%, transparent); border-radius: var(--ui-radius-md); background: color-mix(in srgb, var(--ui-danger) 7%, transparent); }.page-state--action { border-color: color-mix(in srgb, var(--ui-warning) 35%, transparent); background: color-mix(in srgb, var(--ui-warning) 9%, transparent); }.page-state > span { display: inline-flex; color: var(--ui-danger); }.page-state--action > span { color: var(--ui-warning); }.page-state strong, .page-state p { margin: 0; }.page-state p { margin-top: 3px; color: var(--ui-text-secondary); font-size: 12px; }.empty-state { display: grid; justify-items: center; gap: 7px; padding: 36px; color: var(--ui-text-secondary); }.empty-state span { display: inline-flex; color: var(--ui-blue-500); }.empty-state strong { color: var(--ui-navy-800); }.empty-state p { margin: 0; font-size: 12px; }.pagination-bar { display: flex; min-height: 66px; align-items: center; justify-content: space-between; gap: 16px; padding: 8px 22px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.drawer-header { display: grid; gap: 4px; }.drawer-header span { color: var(--ui-text-secondary); font-size: 12px; }.drawer-header strong { color: var(--ui-navy-950); font-size: 20px; }.detail-content { padding: 0 4px 24px; }.detail-summary { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }.detail-summary article { padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }.detail-summary span, .detail-summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; }.detail-summary strong { display: block; margin: 7px 0 4px; color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 20px; }.detail-summary small { overflow-wrap: anywhere; }.detail-section { margin-top: 20px; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }.detail-section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 14px; color: var(--ui-blue-600); }.detail-section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }.detail-grid, .custom-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }.detail-grid > div, .custom-grid > div { display: grid; grid-template-columns: 130px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }.detail-grid dt, .detail-grid dd, .custom-grid dt, .custom-grid dd { min-width: 0; margin: 0; overflow-wrap: anywhere; }.detail-grid dt, .custom-grid dt { color: var(--ui-text-secondary); font-size: 12px; }.detail-grid dd, .custom-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }.detail-copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }.version-section { border: 0; padding: 0; background: transparent; }.detail-content :deep(.project-attachment-panel), .detail-content :deep(.operation-log-panel) { margin-top: 20px; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }.detail-content :deep(.page-state) { margin: 0 0 14px; }.requisition-page :deep(.el-button:focus-visible), .requisition-page :deep(.el-input__wrapper:focus-within), .requisition-page :deep(.el-select:focus-within), .requisition-page :deep(.el-link:focus-visible) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .requisition-page { padding: 0 0 24px; }.page-header { gap: 20px; }.page-header__context { display: none; } }
@media (max-width: 960px) { .page-header, .section-heading, .data-card__header, .pagination-bar { align-items: flex-start; flex-direction: column; }.page-header__actions { width: 100%; justify-content: space-between; }.filter-form__actions { margin-left: 0; }.result-count { padding-left: 0; border-left: 0; }.pagination-bar :deep(.pagination-container) { width: 100%; justify-content: flex-start; } }
@media (max-width: 767px) { .page-header__actions, .page-state { align-items: stretch; flex-direction: column; }.page-header { padding: 18px 18px 24px; }.page-header h1 { font-size: 26px; }.page-state { display: flex; }.detail-summary, .detail-grid, .custom-grid { grid-template-columns: 1fr; }.detail-grid > div, .custom-grid > div { grid-template-columns: 1fr; gap: 5px; }.pagination-bar { padding: 12px 16px; }.detail-section { padding: 15px; } }
@media (prefers-reduced-motion: reduce) { .requisition-page *, .requisition-page *::before, .requisition-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>
