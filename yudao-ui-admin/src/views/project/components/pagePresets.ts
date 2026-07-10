import type { ProjectColumnConfig, ProjectSearchFieldConfig } from './types'

export const statusOptions = [
  { label: '草稿', value: 'draft' },
  { label: '审批中', value: 'pending' },
  { label: '已通过', value: 'approved' },
  { label: '已驳回', value: 'rejected' },
  { label: '已取消', value: 'canceled' }
]

export const riskOptions = [
  { label: '高风险', value: 'high' },
  { label: '中风险', value: 'medium' },
  { label: '低风险', value: 'low' },
  { label: '正常', value: 'normal' }
]

export const projectColumns: ProjectColumnConfig[] = [
  { prop: 'projectCode', label: '项目编码', minWidth: 150 },
  { prop: 'projectName', label: '项目名称', minWidth: 180 },
  { prop: 'customerName', label: '客户', minWidth: 150 },
  { prop: 'status', label: '状态', type: 'status', width: 110 },
  { prop: 'contractAmount', label: '合同金额', type: 'money', minWidth: 130 },
  { prop: 'receivedAmount', label: '已回款', type: 'money', minWidth: 130 },
  { prop: 'profitRate', label: '利润率', type: 'percent', width: 110 },
  { prop: 'progressPercent', label: '进度', type: 'percent', width: 100 },
  { prop: 'planFinishDate', label: '计划完工', type: 'date', minWidth: 120 }
]

export const projectSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'projectCode', label: '项目编码' },
  { prop: 'projectName', label: '项目名称' },
  { prop: 'customerName', label: '客户' },
  { prop: 'status', label: '状态', type: 'select', options: statusOptions }
]

export const costApplyColumns: ProjectColumnConfig[] = [
  { prop: 'applyNo', label: '申请单号', minWidth: 160 },
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'versionNo', label: '版本', width: 90 },
  { prop: 'costType', label: '费用类型', minWidth: 120 },
  { prop: 'amount', label: '金额', type: 'money', minWidth: 130 },
  { prop: 'occurDate', label: '发生日期', type: 'date', minWidth: 120 },
  { prop: 'approvalStatus', label: '审批状态', type: 'status', width: 120 },
  { prop: 'aiRiskLevel', label: 'AI 风险', type: 'risk', width: 120 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const costApplySearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'applyNo', label: '申请单号' },
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'costType', label: '费用类型' },
  { prop: 'approvalStatus', label: '状态', type: 'select', options: statusOptions },
  { prop: 'aiRiskLevel', label: 'AI 风险', type: 'select', options: riskOptions }
]

export const materialReqColumns: ProjectColumnConfig[] = [
  { prop: 'requisitionNo', label: '领料单号', minWidth: 160 },
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'versionNo', label: '版本', width: 90 },
  { prop: 'reason', label: '申请原因', minWidth: 220 },
  { prop: 'approvalStatus', label: '审批状态', type: 'status', width: 120 },
  { prop: 'aiRiskLevel', label: 'AI 风险', type: 'risk', width: 120 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const materialReqSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'requisitionNo', label: '领料单号' },
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'approvalStatus', label: '状态', type: 'select', options: statusOptions },
  { prop: 'aiRiskLevel', label: 'AI 风险', type: 'select', options: riskOptions }
]

export const materialColumns: ProjectColumnConfig[] = [
  { prop: 'materialCode', label: '物料编码', minWidth: 150 },
  { prop: 'materialName', label: '物料名称', minWidth: 180 },
  { prop: 'specModel', label: '规格型号', minWidth: 160 },
  { prop: 'unit', label: '单位', width: 90 },
  { prop: 'safeStock', label: '安全库存', type: 'number', width: 110 },
  { prop: 'availableStock', label: '可用库存', type: 'number', width: 110 },
  { prop: 'referencePrice', label: '参考价', type: 'money', minWidth: 120 },
  { prop: 'warningLevel', label: '预警', type: 'risk', width: 110 },
  { prop: 'status', label: '状态', type: 'status', width: 100 }
]

export const materialSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'materialCode', label: '物料编码' },
  { prop: 'materialName', label: '物料名称' },
  { prop: 'specModel', label: '规格型号' },
  { prop: 'warningLevel', label: '预警', type: 'select', options: riskOptions }
]

export const ledgerColumns: ProjectColumnConfig[] = [
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'sourceType', label: '来源类型', minWidth: 130 },
  { prop: 'sourceId', label: '来源 ID', width: 110 },
  { prop: 'costType', label: '成本类型', minWidth: 130 },
  { prop: 'amount', label: '金额', type: 'money', minWidth: 130 },
  { prop: 'occurDate', label: '发生日期', type: 'date', minWidth: 120 },
  { prop: 'remark', label: '备注', minWidth: 180 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const ledgerSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'sourceType', label: '来源类型' },
  { prop: 'costType', label: '成本类型' }
]

export const stockLedgerColumns: ProjectColumnConfig[] = [
  { prop: 'materialId', label: '物料 ID', width: 100 },
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'bizType', label: '业务类型', minWidth: 120 },
  { prop: 'changeQty', label: '变动数量', type: 'number', width: 110 },
  { prop: 'beforeQty', label: '变动前', type: 'number', width: 110 },
  { prop: 'afterQty', label: '变动后', type: 'number', width: 110 },
  { prop: 'unitPrice', label: '单价', type: 'money', minWidth: 120 },
  { prop: 'amount', label: '金额', type: 'money', minWidth: 130 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const stockLedgerSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'materialId', label: '物料 ID' },
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'bizType', label: '业务类型' }
]

export const productInboundColumns: ProjectColumnConfig[] = [
  { prop: 'inboundNo', label: 'Inbound No.', minWidth: 160 },
  { prop: 'projectId', label: 'Project ID', width: 110 },
  { prop: 'deliveryUnit', label: 'Delivery unit', minWidth: 180 },
  { prop: 'inboundDate', label: 'Inbound date', type: 'date', width: 130 },
  { prop: 'status', label: 'Status', type: 'status', width: 110 },
  { prop: 'remark', label: 'Remark', minWidth: 180 },
  { prop: 'createTime', label: 'Created at', type: 'datetime', minWidth: 170 }
]

export const productInboundSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'inboundNo', label: 'Inbound No.' },
  { prop: 'projectId', label: 'Project ID' },
  { prop: 'deliveryUnit', label: 'Delivery unit' },
  { prop: 'status', label: 'Status', type: 'select', options: statusOptions }
]

export const productOutboundColumns: ProjectColumnConfig[] = [
  { prop: 'outboundNo', label: 'Outbound No.', minWidth: 160 },
  { prop: 'projectId', label: 'Project ID', width: 110 },
  { prop: 'customerName', label: 'Customer', minWidth: 180 },
  { prop: 'outboundDate', label: 'Outbound date', type: 'date', width: 130 },
  { prop: 'vehicleNo', label: 'Vehicle No.', minWidth: 130 },
  { prop: 'status', label: 'Status', type: 'status', width: 110 },
  { prop: 'remark', label: 'Remark', minWidth: 180 },
  { prop: 'createTime', label: 'Created at', type: 'datetime', minWidth: 170 }
]

export const productOutboundSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'outboundNo', label: 'Outbound No.' },
  { prop: 'projectId', label: 'Project ID' },
  { prop: 'customerName', label: 'Customer' },
  { prop: 'vehicleNo', label: 'Vehicle No.' },
  { prop: 'status', label: 'Status', type: 'select', options: statusOptions }
]

export const receiptColumns: ProjectColumnConfig[] = [
  { prop: 'receiptNo', label: '回款单号', minWidth: 160 },
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'receiptAmount', label: '回款金额', type: 'money', minWidth: 130 },
  { prop: 'receiptDate', label: '回款日期', type: 'date', width: 120 },
  { prop: 'payerName', label: '付款方', minWidth: 160 },
  { prop: 'approvalStatus', label: '审批状态', type: 'status', width: 120 },
  { prop: 'remark', label: '备注', minWidth: 180 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const receiptSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'receiptNo', label: '回款单号' },
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'payerName', label: '付款方' },
  { prop: 'approvalStatus', label: '状态', type: 'select', options: statusOptions }
]

export const processTemplateColumns: ProjectColumnConfig[] = [
  { prop: 'templateCode', label: '模板编码', minWidth: 150 },
  { prop: 'templateName', label: '模板名称', minWidth: 180 },
  { prop: 'enabled', label: '启用状态', type: 'status', width: 110 },
  { prop: 'remark', label: '备注', minWidth: 220 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const processTemplateSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'templateCode', label: '模板编码' },
  { prop: 'templateName', label: '模板名称' }
]

export const processTaskColumns: ProjectColumnConfig[] = [
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'processCode', label: '工序编码', minWidth: 140 },
  { prop: 'processName', label: '工序名称', minWidth: 170 },
  { prop: 'sortNo', label: '排序', width: 90 },
  { prop: 'weightPercent', label: '权重', type: 'percent', width: 100 },
  { prop: 'status', label: '状态', type: 'status', width: 110 },
  { prop: 'progressPercent', label: '进度', type: 'percent', width: 100 },
  { prop: 'startTime', label: '开工时间', type: 'datetime', minWidth: 170 },
  { prop: 'finishTime', label: '完工时间', type: 'datetime', minWidth: 170 }
]

export const processTaskSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'processCode', label: '工序编码' },
  { prop: 'processName', label: '工序名称' },
  { prop: 'status', label: '状态', type: 'select', options: statusOptions }
]

export const workReportColumns: ProjectColumnConfig[] = [
  { prop: 'projectId', label: '项目 ID', width: 100 },
  { prop: 'processTaskId', label: '工序 ID', width: 100 },
  { prop: 'reportUserId', label: '报工人', width: 100 },
  { prop: 'reportDate', label: '报工日期', type: 'date', width: 120 },
  { prop: 'workHours', label: '工时', type: 'number', width: 100 },
  { prop: 'progressPercent', label: '本次进度', type: 'percent', width: 120 },
  { prop: 'status', label: '状态', type: 'status', width: 110 },
  { prop: 'reportContent', label: '工作内容', minWidth: 240 }
]

export const workReportSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'projectId', label: '项目 ID' },
  { prop: 'processTaskId', label: '工序 ID' },
  { prop: 'reportUserId', label: '报工人' },
  { prop: 'status', label: '状态', type: 'select', options: statusOptions }
]

export const reportDefColumns: ProjectColumnConfig[] = [
  { prop: 'reportCode', label: '报表编码', minWidth: 160 },
  { prop: 'reportName', label: '报表名称', minWidth: 180 },
  { prop: 'sourceObjectCode', label: '数据对象', minWidth: 150 },
  { prop: 'enabled', label: '启用状态', type: 'status', width: 110 },
  { prop: 'remark', label: '备注', minWidth: 220 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const reportDefSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'reportCode', label: '报表编码' },
  { prop: 'reportName', label: '报表名称' },
  { prop: 'sourceObjectCode', label: '数据对象' }
]

export const aiResultColumns: ProjectColumnConfig[] = [
  { prop: 'bizType', label: '业务类型', minWidth: 130 },
  { prop: 'bizId', label: '业务 ID', width: 110 },
  { prop: 'riskLevel', label: '风险等级', type: 'risk', width: 120 },
  { prop: 'summary', label: '摘要', minWidth: 260 },
  { prop: 'confidenceScore', label: '置信度', type: 'percent', width: 110 },
  { prop: 'status', label: '状态', type: 'status', width: 110 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const aiResultSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'bizType', label: '业务类型' },
  { prop: 'bizId', label: '业务 ID' },
  { prop: 'riskLevel', label: '风险等级', type: 'select', options: riskOptions }
]

export const simpleConfigColumns: ProjectColumnConfig[] = [
  { prop: 'id', label: 'ID', width: 90 },
  { prop: 'objectCode', label: '对象编码', minWidth: 150 },
  { prop: 'fieldCode', label: '字段编码', minWidth: 150 },
  { prop: 'formCode', label: '表单编码', minWidth: 150 },
  { prop: 'viewCode', label: '视图编码', minWidth: 150 },
  { prop: 'fieldName', label: '字段名称', minWidth: 150 },
  { prop: 'formName', label: '表单名称', minWidth: 150 },
  { prop: 'viewName', label: '视图名称', minWidth: 150 },
  { prop: 'status', label: '状态', type: 'status', width: 110 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

export const configSearchFields: ProjectSearchFieldConfig[] = [
  { prop: 'objectCode', label: '对象编码' },
  { prop: 'fieldCode', label: '字段编码' },
  { prop: 'formCode', label: '表单编码' },
  { prop: 'viewCode', label: '视图编码' }
]
