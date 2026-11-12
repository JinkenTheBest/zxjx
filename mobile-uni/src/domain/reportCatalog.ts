import type { ReportDefinition } from '@/api/report'

export interface ReportField { value: string; label: string; type: 'text' | 'number' | 'date' | 'enum' }
export interface ReportCatalogItem { code: string; aliases: string[]; name: string; category: string; fields: ReportField[]; cutoffDate?: boolean }
export type VisibleReport = ReportCatalogItem & { id: string; reportCode: string; defaultFlag?: boolean }
const field = (value: string, label: string, type: ReportField['type'] = 'text'): ReportField => ({ value, label, type })
const project = [field('project_code', '项目编号'), field('project_name', '项目名称')]
// 保留既有报表code；数量和进度沿后端逐工序事实展示。
export const REPORT_CATALOG: ReportCatalogItem[] = [
  { category: '项目执行', code: 'project-progress', aliases: ['project-progress', 'project-status', 'project-rank'], name: '项目执行总览', fields: [...project, field('status', '项目状态', 'enum'), field('progress_percent', '当前进度', 'number'), field('plan_finish_date', '计划完成日', 'date')] },
  { category: '项目执行', code: 'overdue-projects', aliases: ['overdue-projects'], name: '逾期项目', fields: [...project, field('status', '项目状态', 'enum'), field('overdue_days', '逾期天数', 'number'), field('progress_percent', '当前进度', 'number'), field('plan_finish_date', '计划完成日', 'date')] },
  { category: '生产质量', code: 'work-hours', aliases: ['work-hours'], name: '报工统计', fields: [...project, field('dimension', '统计维度', 'enum'), field('department_name', '部门'), field('user_name', '人员'), field('process_code', '工序编码'), field('process_name', '工序名称'), field('target_qty', '工序目标量', 'number'), field('group_reported_qty', '本组已报量', 'number'), field('task_reported_qty', '工序累计已报量', 'number'), field('task_progress_percent', '工序进度', 'number'), field('report_count', '报工次数', 'number')] },
  { category: '生产质量', code: 'capacity-stats', aliases: ['capacity-stats'], name: '工序生产统计', fields: [...project, field('process_code', '工序编码'), field('process_name', '工序名称'), field('target_qty', '工序目标量', 'number'), field('group_reported_qty', '本组已报量', 'number'), field('task_reported_qty', '工序累计已报量', 'number'), field('task_progress_percent', '工序进度', 'number'), field('task_count', '任务数', 'number'), field('finished_task_count', '完工任务', 'number'), field('report_count', '报工次数', 'number')] },
  { category: '生产质量', code: 'rework-stats', aliases: ['rework-stats'], name: '返工质量分析', fields: [...project, field('latest_status', '返工状态', 'enum'), field('rework_count', '返工次数', 'number'), field('rework_cost_amount', '返工成本', 'number')] },
  { category: '成本与利润', code: 'profit-rank', aliases: ['profit-rank'], name: '项目利润分析', fields: [...project, field('contract_amount', '合同金额', 'number'), field('received_amount', '已回款', 'number'), field('total_cost_amount', '成本金额', 'number'), field('profit_amount', '回款利润', 'number'), field('profit_rate', '回款利润率', 'number')] },
  { category: '成本与利润', code: 'material', aliases: ['material'], name: '领料分析', fields: [...project, field('material_code', '物料编码'), field('material_name', '物料名称'), field('quantity', '领料数量', 'number'), field('amount', '领料金额', 'number'), field('requisition_count', '申请单数', 'number')] },
  { category: '成本与利润', code: 'expense', aliases: ['expense'], name: '项目费用分析', fields: [...project, field('cost_type', '费用类型'), field('amount', '费用金额', 'number'), field('apply_count', '申请单数', 'number')] },
  { category: '成本与利润', code: 'cost-structure', aliases: ['cost-structure'], name: '项目支出分类', fields: [field('dimension', '统计口径', 'enum'), field('cost_type', '成本类型'), field('source_type', '业务来源'), field('amount', '成本金额', 'number'), field('ledger_count', '台账记录', 'number')] },
  { category: '成本与利润', code: 'warning-list', aliases: ['warning-list'], name: '库存预警', fields: [field('material_code', '物料编码'), field('material_name', '物料名称'), field('warning_level', '预警等级', 'enum'), field('warning_reason', '预警原因'), field('current_stock', '当前库存', 'number'), field('available_stock', '可用库存', 'number'), field('safe_stock', '安全库存', 'number'), field('stock_gap', '库存缺口', 'number')] },
  { category: '回款与经营', code: 'receipt-trend', aliases: ['receipt-trend'], name: '回款趋势', fields: [field('receipt_date', '回款日期', 'date'), field('receipt_amount', '回款金额', 'number'), field('receipt_count', '回款笔数', 'number')] },
  { category: '回款与经营', code: 'customer-trend', aliases: ['customer-trend'], name: '客户回款分析', fields: [field('customer_name', '客户名称'), field('receipt_date', '回款日期', 'date'), field('receipt_amount', '回款金额', 'number'), field('receipt_count', '回款笔数', 'number')] },
  { category: '回款与经营', code: 'monthly-cutoff', aliases: ['monthly-cutoff'], name: '月度经营快照', cutoffDate: true, fields: [field('project_code', '项目编号'), field('project_name', '项目名称'), field('customer_name', '客户名称'), field('amount', '成本金额', 'number'), field('metric_name', '经营指标'), field('metric_value', '指标值', 'number')] }
]
export const normalizeReportCode = (value: string) => value.trim().toLowerCase().replace(/_/g, '-')
export const visibleReports = (definitions: ReportDefinition[]): VisibleReport[] => REPORT_CATALOG.flatMap(item => {
  const definition = item.aliases.map(alias => definitions.find(candidate => normalizeReportCode(candidate.reportCode) === alias)).find(Boolean)
  return definition ? [{ ...item, id: definition.id, reportCode: definition.reportCode, defaultFlag: definition.defaultFlag }] : []
})
export const reportGroupFields = (item?: ReportCatalogItem): ReportField[] => !item ? [] : [field('dimension', '统计维度'), ...(item.fields.some(value => value.value === 'project_code') ? project : []), ...(item.fields.some(value => value.value === 'receipt_date') ? [field('biz_date', '业务日期')] : []), ...(item.fields.some(value => ['cost_type', 'source_type', 'material_name', 'customer_name'].includes(value.value)) ? [field('item_name', '业务项目')] : [])]
