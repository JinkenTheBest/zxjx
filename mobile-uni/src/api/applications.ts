import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'
import { mapMaterialOutboundSummary, type MaterialOutboundSummary } from './materialRequisitionOutbound'
import { readStockCostAdjustment, type StockCostAdjustmentDetail } from './stockCostAdjustment'

export type ApplicationKind = 'cost' | 'material' | 'plan' | 'purchase'
export type AttachmentApplicationKind = Extract<ApplicationKind, 'cost' | 'material'>
export const isPurchasePlanType = (value?: string | null): boolean => {
  const type = value?.trim().toLowerCase()
  return type === 'purchase' || type === '采购'
}
export const isOutsourcingPlanType = (value?: string | null): boolean => {
  const type = value?.trim().toLowerCase()
  return type === 'outsourcing' || type === '外协'
}
export type ApprovalMode = 'todo' | 'done'
export type ApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface PageResult<T> { list: T[]; total: number }
type RawPage<T> = { list?: T[]; records?: T[]; total?: number }

const longId = (value: unknown, node: string): string => {
  const result = normalizeLongId(value)
  if (!result) throw new Error(`${node}：服务返回了无效编号`)
  return result
}

export interface ApplicationRow {
  id: string
  kind: ApplicationKind
  number: string
  ownerType?: 'PROJECT' | 'COMPANY'
  outboundSummary?: MaterialOutboundSummary
  projectId?: string
  projectName?: string
  purchaseOwnershipLabel?: string
  applicantUserName?: string
  applicantDeptName?: string
  approvalStatus?: string
  status?: string
  amount?: string
  budget?: string
  taxRate?: string | null
  netAmount?: string | null
  effectiveAmount?: string | null
  costType?: string
  planType?: string
  itemCount?: number
  createTime?: unknown
  availableActions?: ApplicationAction[]
}

export interface ApplicationItem {
  id?: string
  materialId?: string
  warehouseId?: string
  warehouseCode?: string
  warehouseName?: string
  materialName?: string
  specModel?: string
  unit?: string
  manualMaterial?: boolean
  qty?: string
  unitPrice?: string | null
  amount?: string
  ownerType?: 'PROJECT' | 'COMPANY'
  projectId?: string
  projectName?: string
  remark?: string
}

export interface ApplicationDetail extends ApplicationRow {
  applicantUserId?: string
  applicantDeptId?: string
  planApprovalId?: string
  planApprovalNo?: string
  occurDate?: unknown
  description?: string
  reason?: string
  supplier?: string
  budget?: string
  budgetTaxRate?: string | null
  netBudget?: string | null
  effectiveBudget?: string | null
  content?: string
  remark?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  items?: ApplicationItem[]
  purchaseItems?: ApplicationItem[]
}

export interface MaterialOption {
  id: string
  label: string
  materialName: string
  specModel?: string
  unit?: string
}

export interface CostApplicationSave {
  applyNo: string
  projectId: string
  costType: string
  amount: string
  taxRate: string
  occurDate: string
  description?: string
  customData?: Record<string, string>
}

export interface CostApplicationUpdate extends Omit<CostApplicationSave, 'customData'> {
  id: string
  applicantUserId: string
  applicantDeptId: string
  customData?: Record<string, unknown>
}

export interface ApplicationAttachment {
  fileName: string
  fileUrl: string
}

export interface DraftApplicationAttachment extends ApplicationAttachment {
  id: string
}

const attachmentObjectCode = (kind: AttachmentApplicationKind) =>
  kind === 'cost' ? 'project_cost_apply' : 'project_material_requisition'

export const getDraftApplicationAttachments = async (
  kind: AttachmentApplicationKind, applicationId: string
): Promise<DraftApplicationAttachment[]> => {
  const items = await request<Array<ApplicationAttachment & { id: unknown }>>({
    url: '/project/mobile/application-attachment/list',
    query: { objectCode: attachmentObjectCode(kind), bizId: applicationId },
    businessNode: '申请附件读取'
  })
  if (!Array.isArray(items) || items.some(item => typeof item?.fileName !== 'string' || !item.fileName.trim()
      || typeof item.fileUrl !== 'string' || !item.fileUrl.trim())) {
    throw new Error('申请附件读取：服务返回的附件信息无效')
  }
  return items.map(item => ({ ...item, id: longId(item.id, '申请附件读取') }))
}

export const createDraftApplicationAttachment = async (
  kind: AttachmentApplicationKind, applicationId: string, file: ApplicationAttachment
): Promise<string> => {
  const id = await request<unknown>({
    url: '/project/mobile/application-attachment/create', method: 'POST',
    data: { objectCode: attachmentObjectCode(kind), bizId: applicationId, ...file },
    businessNode: '申请附件关联', preventDuplicate: true
  })
  return longId(id, '申请附件关联')
}

export const deleteDraftApplicationAttachment = async (id: string): Promise<void> => {
  const result = await request<boolean>({
    url: '/project/mobile/application-attachment/delete', method: 'DELETE',
    query: { id }, businessNode: '申请附件删除', preventDuplicate: true
  })
  if (result !== true) throw new Error('申请附件删除：服务未确认删除')
}

export interface MaterialApplicationSave {
  requisitionNo: string
  ownerType: 'PROJECT' | 'COMPANY'
  projectId?: string
  reason?: string
  customData?: Record<string, string>
  items: Array<{ materialId: string; warehouseId: string; qty: string; remark?: string }>
}

export interface PurchaseMaterialFields {
  materialName: string
  specModel: string
  unit: string
}

type PurchaseItemSave = { ownerType: 'PROJECT' | 'COMPANY'; projectId?: string; qty: string }
  & ({ materialId: string } | PurchaseMaterialFields)

export interface PlanApplicationSave {
  id?: string
  planNo: string
  projectId?: string
  sourceId?: string
  planType: string
  purchaseItems: PurchaseItemSave[]
  supplier?: string
  amount?: string
  budget?: string
  taxRate?: string
  budgetTaxRate?: string
  content?: string
  reason?: string
  remark?: string
  attachmentUrls?: string[]
  customData?: Record<string, string>
}

type RawApplication = {
  id: unknown
  ownerType?: 'PROJECT' | 'COMPANY'
  outboundSummary?: MaterialOutboundSummary
  projectId?: unknown
  applyNo?: string
  requisitionNo?: string
  planNo?: string
  projectName?: string
  purchaseOwnershipLabel?: string
  applicantUserName?: string
  applicantDeptName?: string
  approvalStatus?: string
  status?: string
  amount?: string
  budget?: string
  budgetText?: string | null
  amountText?: string | null
  taxRate?: string | null
  netAmount?: string | null
  effectiveAmount?: string | null
  costType?: string
  planType?: string
  itemCount?: number
  createTime?: unknown
  availableActions?: ApplicationAction[]
}

const applicationEndpoints: Record<ApplicationKind, string> = {
  cost: '/project/mobile/cost-apply/page',
  material: '/project/mobile/material-requisition/page',
  plan: '/project/plan-approval/my-page',
  purchase: '/project/plan-approval/my-page'
}

const applicationDetailEndpoints: Record<ApplicationKind, string> = {
  cost: '/project/mobile/cost-apply/get',
  material: '/project/mobile/material-requisition/get',
  plan: '/project/plan-approval/my-get',
  purchase: '/project/plan-approval/my-get'
}

const applicationActionEndpoints: Record<ApplicationKind, string> = {
  cost: '/project/mobile/cost-apply',
  material: '/project/mobile/material-requisition',
  plan: '/project/plan-approval',
  purchase: '/project/plan-approval'
}

const mapApplication = (kind: ApplicationKind, value: RawApplication): ApplicationRow => ({
  ...value,
  amount: value.amountText ?? value.amount,
  budget: value.budgetText ?? (value.budget == null ? undefined : String(value.budget)),
  id: longId(value.id, '申请列表读取'),
  kind: (kind === 'plan' || kind === 'purchase') ? (isPurchasePlanType(value.planType) ? 'purchase' : 'plan') : kind,
  number: value.applyNo || value.requisitionNo || value.planNo || '单号不可用',
  projectId: value.projectId == null ? undefined : longId(value.projectId, '申请项目读取'),
  ...(kind === 'material' && value.outboundSummary != null ? { outboundSummary: mapMaterialOutboundSummary(value.outboundSummary) } : {})
})

export const getApplicationPage = async (
  kind: ApplicationKind,
  query: Record<string, string | number | undefined>
): Promise<PageResult<ApplicationRow>> => {
  const raw = await request<RawPage<RawApplication>>({
    url: applicationEndpoints[kind],
    query: { ...query, ...((kind === 'plan' || kind === 'purchase') ? { purchaseOnly: kind === 'purchase' ? 'true' : 'false' } : {}) },
    businessNode: `${kind === 'cost' ? '费用' : kind === 'material' ? '领料' : kind === 'purchase' ? '采购' : '计划'}申请列表读取`
  })
  return {
    list: (raw.list || raw.records || []).map((item) => mapApplication(kind, item)),
    total: Number(raw.total || 0)
  }
}

export const getApplicationDetail = async (kind: ApplicationKind, applicationId: string, sourceContext = false): Promise<ApplicationDetail> => {
  const raw = await request<RawApplication & Omit<ApplicationDetail, keyof ApplicationRow | 'applicantUserId' | 'applicantDeptId'> & {
    applicantUserId?: unknown
    applicantDeptId?: unknown
    budgetText?: string | null
  }>({
    url: sourceContext ? (kind === 'material' ? '/project/material-requisition/get'
      : kind === 'cost' ? '/project/cost-apply/get' : '/project/plan-approval/get')
      : applicationDetailEndpoints[kind], query: { id: applicationId }, businessNode: '申请详情读取'
  })
  const { id: _rawId, projectId: _rawProjectId, applicantUserId, applicantDeptId, ...detailFields } = raw
  if (kind === 'material' && detailFields.items != null) {
    if (!Array.isArray(detailFields.items)) throw new Error('领料详情读取：服务返回的明细格式无效')
    detailFields.items = detailFields.items.map((item) => {
      if (!item || typeof item !== 'object' || Array.isArray(item)) throw new Error('领料详情读取：服务返回的明细格式无效')
      return { ...item,
        ...(item.id == null ? {} : { id: longId(item.id, '领料明细读取') }),
        ...(item.materialId == null ? {} : { materialId: longId(item.materialId, '领料物料读取') }),
        ...(item.warehouseId == null ? {} : { warehouseId: longId(item.warehouseId, '领料仓库读取') }) }
    })
  }
  return { ...detailFields, ...mapApplication(kind, raw),
    budget: raw.budgetText ?? raw.budget,
    ...(kind === 'cost' ? {
      applicantUserId: applicantUserId == null ? undefined : longId(applicantUserId, '申请人读取'),
      applicantDeptId: applicantDeptId == null ? undefined : longId(applicantDeptId, '申请部门读取')
    } : { applicantUserId: undefined, applicantDeptId: undefined }),
    ...(kind === 'material' ? { items: detailFields.items, planApprovalId: detailFields.planApprovalId == null ? undefined : longId(detailFields.planApprovalId, '历史关联计划读取') } : {}) }
}

export const getMaterialOptions = async (): Promise<MaterialOption[]> => {
  const raw = await request<RawPage<{ id: unknown; materialName?: string; materialCode?: string; specModel?: string; unit?: string }>>({
    url: '/project/material/option-page', query: { pageNo: 1, pageSize: 100 }, businessNode: '物料选项读取'
  })
  return (raw.list || raw.records || []).map((item) => {
    const materialId = longId(item.id, '物料选项读取')
    const materialName = item.materialName?.trim()
    if (!materialName) throw new Error('物料选项读取：服务返回了空物料名称')
    return { id: materialId, label: materialName, materialName, specModel: item.specModel, unit: item.unit }
  })
}

export const createCostApplication = (data: CostApplicationSave) => request<string | number>({
  url: '/project/mobile/cost-apply/create', method: 'POST', data, businessNode: '费用申请创建', preventDuplicate: true
})

export const createCostApplicationWithAttachments = (
  requestId: string, application: CostApplicationSave, attachments: ApplicationAttachment[]
) => request<string | number>({
  url: '/project/mobile/application-attachment/create-cost', method: 'POST',
  data: { requestId, application, attachments }, businessNode: '费用申请创建', preventDuplicate: true
})

export const updateCostApplication = (data: CostApplicationUpdate) => request<boolean>({
  url: '/project/cost-apply/update', method: 'PUT', data, businessNode: '费用申请编辑', preventDuplicate: true
})

export const getApplicationAttachments = async (
  kind: AttachmentApplicationKind, applicationId: string
): Promise<ApplicationAttachment[]> => {
  const items = await request<ApplicationAttachment[]>({
    url: '/project/attachment/list',
    query: { objectCode: kind === 'cost' ? 'project_cost_apply' : 'project_material_requisition', bizId: applicationId },
    businessNode: '申请附件读取'
  })
  if (!Array.isArray(items) || items.some(item => typeof item?.fileName !== 'string' || typeof item.fileUrl !== 'string' || !item.fileUrl.trim())) {
    throw new Error('申请附件读取：服务返回的附件信息无效')
  }
  return items
}

const materialSave = (data: MaterialApplicationSave): MaterialApplicationSave => ({
  requisitionNo: data.requisitionNo, ownerType: data.ownerType,
  ...(data.ownerType === 'PROJECT' ? { projectId: data.projectId } : {}),
  reason: data.reason, customData: data.customData,
  items: data.items.map(item => ({ materialId: item.materialId, warehouseId: item.warehouseId, qty: item.qty, remark: item.remark }))
})

export const createMaterialApplication = (data: MaterialApplicationSave) => request<string | number>({
  url: '/project/mobile/material-requisition/create', method: 'POST', data: materialSave(data), businessNode: '领料申请创建', preventDuplicate: true
})

export const createMaterialApplicationWithAttachments = (
  requestId: string, application: MaterialApplicationSave, attachments: ApplicationAttachment[]
) => request<string | number>({
  url: '/project/mobile/application-attachment/create-material', method: 'POST',
  data: { requestId, application: materialSave(application), attachments }, businessNode: '领料申请创建', preventDuplicate: true
})

export const updateMaterialApplication = (applicationId: string, data: MaterialApplicationSave) => request<boolean>({
  url: '/project/mobile/material-requisition/update', method: 'PUT', query: { id: applicationId }, data: materialSave(data), businessNode: '领料申请编辑', preventDuplicate: true
})

export const createPlanApplication = (data: PlanApplicationSave) => request<string | number>({
  url: '/project/plan-approval/create', method: 'POST', data, businessNode: '计划申请创建', preventDuplicate: true
})

export const updatePlanApplication = (data: PlanApplicationSave & { id: string }) => request<boolean>({
  url: '/project/plan-approval/update', method: 'PUT', data, businessNode: '计划申请编辑', preventDuplicate: true
})

export const submitApplication = (kind: ApplicationKind, applicationId: string) => request<boolean>({
  url: `${applicationActionEndpoints[kind]}/submit`, method: 'POST', data: { id: applicationId }, businessNode: '申请提交', preventDuplicate: true
})

export const deleteApplication = (kind: ApplicationKind, applicationId: string) => request<boolean>({
  url: `${applicationActionEndpoints[kind]}/delete`, method: 'DELETE', query: { id: applicationId }, businessNode: '申请删除', preventDuplicate: true
})

export const withdrawApplication = (kind: ApplicationKind, applicationId: string, reason: string) => request<boolean>({
  url: `${applicationActionEndpoints[kind]}/withdraw`, method: 'POST', query: { id: applicationId, reason }, businessNode: '申请撤回', preventDuplicate: true
})

export interface ApprovalTask {
  taskId?: string
  taskName?: string
  status?: number
  processInstanceId: string
  applicationType: 'cost_apply' | 'material_requisition' | 'plan_approval' | 'stock_cost_adjustment' | 'inbound_reversal'
  planType?: string
  applicationId: string
  applicationNo?: string
  projectId?: string
  projectName?: string
  applicantUserName?: string
  applicantDeptName?: string
  approvalStatus?: string
  amount?: string
  amountText?: string | null
  budget?: string | null
  budgetText?: string | null
  createTime?: unknown
  endTime?: unknown
}

export const approvalAmountLabel = (application?: ApprovalTask): string => {
  const outsourcing = application?.applicationType === 'plan_approval'
    && isOutsourcingPlanType(application.planType)
  const amount = outsourcing ? application?.budgetText ?? application?.budget : application?.amountText ?? application?.amount
  return amount == null || amount === '' ? '—' : `${amount} 元`
}

export interface ApprovalHistoryTask { id?: string; name?: string; status?: number; reason?: string; createTime?: unknown; endTime?: unknown }
export interface ApprovalUser { id?: string | number; nickname?: string; deptName?: string }
export interface ApprovalNode {
  id?: string
  name?: string
  nodeType?: number
  status?: number
  startTime?: unknown
  endTime?: unknown
  tasks?: { id?: string; status?: number; reason?: string; assigneeUser?: ApprovalUser; ownerUser?: ApprovalUser }[]
  candidateUsers?: ApprovalUser[]
}
export interface InboundReversalApplication {
  id: string
  sourceNo?: string
  warehouseName?: string
  reason?: string
  applicantUserName?: string
  submitTime?: unknown
  items?: Array<{ materialName?: string; specModel?: string; unit?: string; quantity?: string | number }>
}

export interface ApprovalTaskDetail {
  inboundReversal?: { application?: InboundReversalApplication }
  stockCostAdjustment?: StockCostAdjustmentDetail
  approvalDetail?: {
    status?: number
    activityNodes?: ApprovalNode[]
    todoTask?: ApprovalHistoryTask & { reasonRequire?: boolean }
  }
  canPricePurchase?: boolean
  application?: ApprovalTask & {
    grossAmount?: string | null
    taxRate?: string | null
    netAmount?: string | null
    budget?: string | null
    budgetTaxRate?: string | null
    netBudget?: string | null
    effectiveBudget?: string | null
  }
  materialItems?: ApplicationItem[]
  purchaseItems?: ApplicationItem[]
  historyTasks?: ApprovalHistoryTask[]
  versionChain?: ApplicationRow[]
  aiResult?: { riskLevel?: string; summary?: string }
}

type RawApprovalTask = Omit<ApprovalTask, 'taskId' | 'processInstanceId' | 'applicationId' | 'projectId'> & {
  taskId?: unknown
  processInstanceId: unknown
  applicationId: unknown
  projectId?: unknown
}

const workflowId = (value: unknown, node: string): string => {
  if (typeof value !== 'string' || !value.trim()) throw new Error(`${node}：服务返回了无效流程标识`)
  return value.trim()
}

const mapApproval = (value: RawApprovalTask): ApprovalTask => ({
  ...value,
  taskId: value.taskId == null ? undefined : workflowId(value.taskId, '审批任务读取'),
  processInstanceId: workflowId(value.processInstanceId, '审批流程读取'),
  applicationId: longId(value.applicationId, '审批申请读取'),
  projectId: value.projectId == null ? undefined : longId(value.projectId, '审批项目读取')
})

export const getApprovalPage = async (
  mode: ApprovalMode,
  query: Record<string, string | number | undefined>
): Promise<PageResult<ApprovalTask>> => {
  const raw = await request<RawPage<RawApprovalTask>>({
    url: mode === 'todo' ? '/project/approval/task/todo-page' : '/project/approval/task/done-page',
    query,
    businessNode: mode === 'todo' ? '待办审批列表读取' : '已办审批列表读取'
  })
  return { list: (raw.list || raw.records || []).map(mapApproval), total: Number(raw.total || 0) }
}

export const getApprovalTaskDetail = async (processInstanceId: string, taskId?: string): Promise<ApprovalTaskDetail> => {
  const detail = await request<ApprovalTaskDetail>({
    url: '/project/approval/task/detail', query: { processInstanceId, taskId }, businessNode: '审批详情读取'
  })
  if (detail.application?.applicationType === 'stock_cost_adjustment') {
    detail.stockCostAdjustment = readStockCostAdjustment(detail.stockCostAdjustment, detail.application.applicationId)
  }
  return detail
}

export const approveApprovalTask = (data: { id: string; reason: string }) => request<boolean>({
  url: '/project/approval/task/approve', method: 'PUT', data, businessNode: '提交审批', preventDuplicate: true
})

export const rejectApprovalTask = (data: { id: string; reason: string }) => request<boolean>({
  url: '/project/approval/task/reject', method: 'PUT', data, businessNode: '审批拒绝', preventDuplicate: true
})

const purchaseQuantity = (value: unknown): bigint | undefined => {
  const text = String(value ?? '')
  if (!/^\d{1,14}(?:\.0{1,4})?$/.test(text)) return undefined
  const result = BigInt(text.split('.')[0])
  return result > 0n ? result : undefined
}

export const purchaseMaterialFields = (item: Partial<PurchaseMaterialFields>): PurchaseMaterialFields => ({
  materialName: item.materialName?.trim() || '',
  specModel: item.specModel?.trim() || '',
  unit: item.unit?.trim() || ''
})

export const purchaseMaterialError = (item: Partial<PurchaseMaterialFields>): string => {
  const { materialName, specModel, unit } = purchaseMaterialFields(item)
  if (!materialName || materialName.length > 200) return '请填写不超过200个字符的物料名称'
  if (!specModel || specModel.length > 200) return '请填写不超过200个字符的规格型号'
  if (!unit || unit.length > 32) return '请填写不超过32个字符的单位'
  return ''
}

const purchasePricePrecision = (value: unknown): bigint | undefined => {
  const text = String(value ?? '')
  if (!/^\d{1,16}(?:\.\d{1,8})?$/.test(text)) return undefined
  const [whole, fraction = ''] = text.split('.')
  const result = BigInt(whole + fraction.padEnd(8, '0'))
  return result > 0n ? result : undefined
}

export const purchaseLineAmount = (item: ApplicationItem, precision: 2 | 8 = 2): string => {
  const qty = purchaseQuantity(item.qty)
  const price = purchasePricePrecision(item.unitPrice)
  if (qty === undefined || price === undefined) return '待填写'
  const exact = qty * price
  const scaled = precision === 8 ? exact : (exact + 500000n) / 1000000n
  const digits = scaled.toString().padStart(precision + 1, '0')
  return `${digits.slice(0, -precision)}.${digits.slice(-precision)}`
}

export const purchasePricingError = (items: ApplicationItem[]): string => {
  if (!items.length) return '采购定价：没有采购明细'
  let total = 0n
  const max = 999999999999999999000000n
  for (const [index, item] of items.entries()) {
    if (!item.id) return `采购定价第 ${index + 1} 行：明细标识缺失，请重新加载`
    if (purchaseQuantity(item.qty) === undefined) return `采购定价第 ${index + 1} 行：数量必须为正整数`
    const price = purchasePricePrecision(item.unitPrice)
    if (price === undefined) return `采购定价第 ${index + 1} 行：单价须大于0且最多八位小数`
    total += purchaseQuantity(item.qty)! * price
    if (total > max) return '采购定价：总金额不得超过9999999999999999.99元'
  }
  return ''
}

export const purchaseTotalAmount = (items: ApplicationItem[]): string => {
  if (purchasePricingError(items)) return '待填写'
  const exact = items.reduce((total, item) => total + purchaseQuantity(item.qty)! * purchasePricePrecision(item.unitPrice)!, 0n)
  const cents = (exact + 500000n) / 1000000n
  return `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
}

export const savePurchasePricing = (data: { taskId: string; items: Array<{ id: string; unitPrice: string } & Partial<PurchaseMaterialFields>> }) => request<boolean>({
  url: '/project/plan-approval/purchase-pricing', method: 'PUT', data, businessNode: '采购节点定价', preventDuplicate: true
})


export const isGeneralPlanProcessConfigured = () => request<boolean>({ url: '/project/plan-approval/general-process-configured', businessNode: '计划流程配置读取' })
