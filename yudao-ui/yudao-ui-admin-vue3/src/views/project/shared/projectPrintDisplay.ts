import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName, formatCostSource, formatCostType } from './businessDisplay'
import { getPlanApprovalTypeLabel } from '../planApproval/planApprovalTypes'

interface PrintValueItem { path: string; value: string }
interface PrintPreviewRow { key: string; label: string; value?: string; items?: PrintValueItem[] }
interface PrintPreviewData { objectCode: string; fields: Record<string, unknown>; labels: Record<string, string> }

// Fixed print adapter fields only. Custom fields are deliberately excluded from these rules.
const hiddenFields = new Set(['id', 'bizId', 'tenantId', 'templateId', 'rootId', 'parentId', 'processInstanceId'])
const relations: Record<string, { names: string[]; label: string }> = {
  projectId: { names: ['projectName'], label: '项目名称' },
  applicantUserId: { names: ['applicantUserName'], label: '申请人' },
  applicantDeptId: { names: ['applicantDeptName'], label: '申请部门' },
  processTaskId: { names: ['processTaskName'], label: '工序名称' },
  materialId: { names: ['materialName', 'materialNameSnapshot'], label: '物料名称' },
  vendorId: { names: ['vendorNameSnapshot', 'vendorName'], label: '供应商' },
  planApprovalId: { names: ['planApprovalNo'], label: '计划审批单号' },
  orderId: { names: ['orderNo'], label: '外协订单号' },
  outboundId: { names: ['outboundNo'], label: '出库单号' },
  acceptanceId: { names: ['acceptanceNo'], label: '验收单号' },
  sourceAcceptanceId: { names: ['sourceAcceptanceNo'], label: '来源验收单号' },
  verifyAcceptanceId: { names: ['verifyAcceptanceNo'], label: '复验单号' },
  reworkId: { names: ['reworkNo'], label: '返工单号' },
  inspectorUserId: { names: ['inspectorUserName'], label: '检验人' },
  operatorUserId: { names: ['operatorUserName'], label: '操作人' },
  operatorDeptId: { names: ['operatorDeptName'], label: '操作部门' },
  fromOwnerUserId: { names: ['fromOwnerUserName'], label: '原负责人' },
  fromOwnerDeptId: { names: ['fromOwnerDeptName'], label: '原责任部门' },
  toOwnerUserId: { names: ['toOwnerUserName'], label: '新负责人' },
  toOwnerDeptId: { names: ['toOwnerDeptName'], label: '新责任部门' },
  confirmedBy: { names: ['confirmedByName'], label: '确认人' },
  reversedBy: { names: ['reversedByName'], label: '冲销人' },
  releasedBy: { names: ['releasedByName'], label: '下达人' }
}
const dateFields = new Set(['occurDate', 'acceptanceDate', 'inboundDate', 'outboundDate', 'signoffDate',
  'warrantyStartDate', 'warrantyEndDate', 'plannedStartDate', 'plannedEndDate'])
const timeFields = new Set(['createTime', 'updateTime', 'submitTime', 'approveTime', 'operateTime',
  'startTime', 'finishTime', 'confirmedAt', 'reversedAt', 'releasedAt', 'reconciliationTime'])
const fieldLabels: Record<string, string> = {
  planNo: '计划审批单号', projectNo: '项目编号', orderNo: '外协订单号', acceptanceNo: '验收单号',
  reworkNo: '返工单号', inboundNo: '入库单号', outboundNo: '出库单号', signoffNo: '签收单号',
  issueNo: '发料单号', receiptNo: '收货单号', reconciliationNo: '对账单号', status: '状态',
  planType: '计划类型', costType: '费用类型', sourceType: '来源类型', orderType: '订单类型',
  actionType: '操作类型', acceptanceType: '验收类型', result: '验收结果', signoffStatus: '签收状态',
  submitTime: '提交时间', approveTime: '审批时间', createTime: '创建时间', updateTime: '更新时间',
  operateTime: '操作时间', startTime: '开始时间', finishTime: '完成时间', confirmedAt: '确认时间',
  reversedAt: '冲销时间', releasedAt: '下达时间', reconciliationTime: '对账时间',
  occurDate: '发生日期', acceptanceDate: '验收日期', inboundDate: '入库日期', outboundDate: '出库日期',
  signoffDate: '签收日期', warrantyStartDate: '质保开始日期', warrantyEndDate: '质保结束日期',
  plannedStartDate: '计划开始日期', plannedEndDate: '计划结束日期', items: '明细', quantity: '数量',
  materialName: '物料名称', remark: '备注', reason: '原因', attachmentUrls: '附件'
}
const approvalStatuses = { draft: '草稿', submitted: '已提交', processing: '审批中', approved: '已通过', confirmed: '已确认', rejected: '已驳回', withdrawn: '已撤回', canceled: '已取消', superseded: '已废弃', voided: '已作废' }
const warehouseStatuses = { draft: '草稿', confirmed: '已确认', reversed: '已冲销', voided: '已作废' }
const outsourcingStatuses = { DRAFT: '草稿', CONFIRMED: '已确认', REVERSED: '已冲销' }
const statusLabels: Record<string, Record<string, string>> = {
  project_plan_approval: approvalStatuses,
  project_product_inbound: { ...warehouseStatuses, partial_inbound: '部分入库' },
  project_product_outbound: { ...warehouseStatuses, partial_outbound: '部分发货', delivered: '已送达', signed: '已签收' },
  project_delivery_signoff: { pending: '待签收', signed: '已签收', voided: '已作废' },
  project_acceptance_record: { pending: '待验收', processing: '验收中', qualified: '验收合格', unqualified: '验收不合格', mixed: '部分合格', voided: '已作废' },
  project_rework_record: { pending_rectification: '待整改', rectifying: '整改中', pending_recheck: '待复验', recheck_qualified: '复验合格', recheck_unqualified: '复验不合格', voided: '已作废' },
  project_outsourcing_order: { DRAFT: '草稿', RELEASED: '已下达', IN_PROGRESS: '进行中', PARTIALLY_RECEIVED: '部分收货', PENDING_RECONCILIATION: '待对账', RECONCILED: '已对账', CANCELLED: '已取消' },
  project_outsourcing_issue: outsourcingStatuses,
  project_outsourcing_receipt: outsourcingStatuses,
  project_outsourcing_reconciliation: outsourcingStatuses
}
const enumLabels: Record<string, Record<string, string>> = {
  orderType: { PROCESSING: '委外加工', REPAIR: '委外维修' },
  acceptanceType: { initial: '初验', reinspection: '复验' },
  result: { qualified: '合格', unqualified: '不合格', mixed: '部分合格' },
  actionType: { dispatch: '派工', supplement: '补派', reassign: '改派', withdraw: '撤回' },
  signoffStatus: { pending: '待签收', signed: '已签收', voided: '已作废' }
}
const isEmpty = (value: unknown) => value == null || value === ''
const plainValue = (value: unknown) => isEmpty(value) ? '—' : String(value)
const isStructured = (value: unknown): value is Record<string, unknown> | unknown[] =>
  typeof value === 'object' && value !== null

const fixedValue = (key: string, value: unknown, fields: Record<string, unknown>, objectCode: string): string | undefined => {
  const relation = relations[key]
  if (relation) {
    const name = relation.names.map((nameKey) => fields[nameKey]).find((item) => item != null && String(item).trim())
    return formatBusinessName(name, value)
  }
  if (dateFields.has(key)) return formatDisplayDate(value, isEmpty(value) ? '—' : '日期异常')
  if (timeFields.has(key)) return formatDisplayDateTime(value, isEmpty(value) ? '—' : '日期异常')
  if (key === 'status') return isEmpty(value) ? '—' : statusLabels[objectCode]?.[String(value)] || '未知状态'
  if (key === 'costType') return formatCostType(value)
  if (key === 'sourceType') return formatCostSource(value)
  if (key === 'planType') return isEmpty(value) ? '—' : getPlanApprovalTypeLabel(String(value))
  if (enumLabels[key]) return isEmpty(value) ? '—' : enumLabels[key][String(value)] || '未知类型'
  return undefined
}

const visibleEntries = (fields: Record<string, unknown>, custom: boolean) => Object.entries(fields).filter(([key]) => {
  if (custom || key.startsWith('custom.')) return true
  if (hiddenFields.has(key)) return false
  return !Object.entries(relations).some(([idKey, relation]) => idKey in fields && relation.names.includes(key))
})

const flatten = (value: unknown, objectCode: string, custom: boolean, prefix = ''): PrintValueItem[] => {
  if (!isStructured(value)) return [{ path: prefix, value: plainValue(value) }]
  const entries = Array.isArray(value)
    ? value.map((item, index) => [`第 ${index + 1} 项`, item] as const)
    : visibleEntries(value, custom)
  if (!entries.length) return [{ path: prefix, value: '—' }]
  return entries.flatMap(([key, item]) => {
    const childCustom = custom || key === 'customData' || key.startsWith('custom.')
    const label = Array.isArray(value) ? key : childCustom ? key : relations[key]?.label || fieldLabels[key] || '其他信息'
    const path = prefix ? `${prefix} / ${label}` : label
    const formatted = childCustom || Array.isArray(value) ? undefined : fixedValue(key, item, value, objectCode)
    return formatted !== undefined ? [{ path, value: formatted }]
      : isStructured(item) ? flatten(item, objectCode, childCustom, path) : [{ path, value: plainValue(item) }]
  })
}

export const createPrintPreviewRows = (preview: PrintPreviewData): PrintPreviewRow[] =>
  visibleEntries(preview.fields, false).map(([key, value]) => {
    const custom = key.startsWith('custom.') || key === 'customData'
    const label = !custom && relations[key] ? relations[key].label : preview.labels[key] || fieldLabels[key] || '其他信息'
    const formatted = custom ? undefined : fixedValue(key, value, preview.fields, preview.objectCode)
    return formatted !== undefined ? { key, label, value: formatted }
      : isStructured(value) ? { key, label, items: flatten(value, preview.objectCode, custom) }
        : { key, label, value: plainValue(value) }
  })
