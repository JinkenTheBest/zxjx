const field = (value, label, type = 'text', options) => ({ value, label, type, options })

const baseProjectFields = [
  field('project_code', '项目编号'),
  field('project_name', '项目名称'),
]

export const REPORT_CATALOG = [
  { category: '项目执行', code: 'project-progress', aliases: ['project-progress', 'project-status', 'project-rank'], name: '项目执行总览', description: '项目做到哪、处于什么状态、是否临近计划完成日。', fields: [...baseProjectFields, field('status', '项目状态', 'enum'), field('progress_percent', '当前进度', 'number'), field('plan_finish_date', '计划完成日', 'date')] },
  { category: '项目执行', code: 'overdue-projects', aliases: ['overdue-projects'], name: '逾期项目', description: '哪些项目已经逾期，以及逾期多久、当前进度多少。', fields: [...baseProjectFields, field('status', '项目状态', 'enum'), field('overdue_days', '逾期天数', 'number'), field('progress_percent', '当前进度', 'number'), field('plan_finish_date', '计划完成日', 'date')] },
  { category: '生产质量', code: 'work-hours', aliases: ['work-hours'], name: '报工统计', description: '按项目、部门和人员分组，逐工序核对目标、报工数量与进度。', fields: [...baseProjectFields, field('dimension', '统计维度', 'enum'), field('department_name', '部门'), field('user_name', '人员'), field('process_code', '工序编码'), field('process_name', '工序名称'), field('target_qty', '工序目标量', 'number'), field('group_reported_qty', '本组已报量', 'number'), field('task_reported_qty', '工序累计已报量', 'number'), field('task_progress_percent', '工序进度', 'number'), field('report_count', '报工次数', 'number')] },
  { category: '生产质量', code: 'capacity-stats', aliases: ['capacity-stats'], name: '工序生产统计', description: '按项目逐道工序查看目标、累计报工数量与进度。', fields: [...baseProjectFields, field('process_code', '工序编码'), field('process_name', '工序名称'), field('target_qty', '工序目标量', 'number'), field('group_reported_qty', '本组已报量', 'number'), field('task_reported_qty', '工序累计已报量', 'number'), field('task_progress_percent', '工序进度', 'number'), field('task_count', '任务数', 'number'), field('finished_task_count', '完工任务', 'number'), field('report_count', '报工次数', 'number')] },
  { category: '生产质量', code: 'rework-stats', aliases: ['rework-stats'], name: '返工质量分析', description: '返工发生在哪些项目、当前状态如何、成本是多少。', fields: [...baseProjectFields, field('latest_status', '返工状态', 'enum'), field('rework_count', '返工次数', 'number'), field('rework_cost_amount', '返工成本', 'number')] },
  { category: '成本与利润', code: 'profit-rank', aliases: ['profit-rank'], name: '项目利润分析', description: '回款利润为已收金额减总成本，利润率按已收金额计算。', fields: [...baseProjectFields, field('contract_amount', '合同金额', 'number'), field('received_amount', '已回款', 'number'), field('total_cost_amount', '成本金额', 'number'), field('profit_amount', '回款利润', 'number'), field('profit_rate', '回款利润率', 'number')] },
  { category: '成本与利润', code: 'material', monthRange: true, aliases: ['material'], name: '领料分析', description: '分别按项目和物料查看已确认领料数量、金额和单据数。', fields: [...baseProjectFields, field('material_code', '物料编码'), field('material_name', '物料名称'), field('quantity', '领料数量', 'number'), field('amount', '领料金额', 'number'), field('requisition_count', '申请单数', 'number')] },
  { category: '成本与利润', code: 'expense', monthRange: true, aliases: ['expense'], name: '项目费用分析', description: '查看项目有效成本的分类与归属，申请单数仅统计费用申请。', fields: [...baseProjectFields, field('cost_type', '费用类型'), field('amount', '费用金额', 'number'), field('apply_count', '申请单数', 'number')] },
  { category: '成本与利润', code: 'cost-structure', monthRange: true, aliases: ['cost-structure'], name: '项目支出分类', description: '分别按成本类型和业务来源查看同一批成本。', fields: [field('dimension', '统计口径', 'enum'), field('cost_type', '成本类型'), field('source_type', '业务来源'), field('amount', '成本金额', 'number'), field('ledger_count', '台账记录', 'number')] },
  { category: '成本与利润', code: 'warning-list', aliases: ['warning-list'], name: '库存预警', description: '哪些物料低于或接近安全库存，以及缺口和原因。', fields: [field('material_code', '物料编码'), field('material_name', '物料名称'), field('warning_level', '预警等级', 'enum'), field('warning_reason', '预警原因'), field('current_stock', '当前库存', 'number'), field('available_stock', '可用库存', 'number'), field('safe_stock', '安全库存', 'number'), field('stock_gap', '库存缺口', 'number')] },
  { category: '回款与经营', code: 'receipt-trend', aliases: ['receipt-trend'], name: '回款趋势', description: '按日期查看已审批回款金额和笔数的变化。', fields: [field('receipt_date', '回款日期', 'date'), field('receipt_amount', '回款金额', 'number'), field('receipt_count', '回款笔数', 'number')] },
  { category: '回款与经营', code: 'customer-trend', aliases: ['customer-trend'], name: '客户回款分析', description: '按客户和日期查看已审批回款金额与笔数。', fields: [field('customer_name', '客户名称'), field('receipt_date', '回款日期', 'date'), field('receipt_amount', '回款金额', 'number'), field('receipt_count', '回款笔数', 'number')] },
  { category: '回款与经营', code: 'monthly-cutoff', aliases: ['monthly-cutoff'], name: '月度经营快照', description: '按截止周期查看订单回款，按自然月查看项目和客户成本。', cutoffDate: true, fields: [field('project_code', '项目编号'), field('project_name', '项目名称'), field('customer_name', '客户名称'), field('amount', '成本金额', 'number'), field('metric_name', '经营指标'), field('metric_value', '指标值', 'number')] }
]

export const normalizeReportCode = (value) => String(value ?? '').trim().toLowerCase().replaceAll('_', '-')

export const buildVisibleReportCatalog = (definitions = []) => REPORT_CATALOG.flatMap((item) => {
  const definition = item.aliases
    .map((alias) => definitions.find((candidate) => normalizeReportCode(candidate.reportCode) === alias))
    .find(Boolean)
  return definition ? [{ ...item, id: definition.id, reportCode: definition.reportCode, defaultFlag: definition.defaultFlag }] : []
})

export const groupReportCatalog = (reports = []) => [...new Set(reports.map((item) => item.category))]
  .map((category) => ({ category, reports: reports.filter((item) => item.category === category) }))

export const getReportCatalogItem = (reports, reportCode) => reports.find((item) => item.reportCode === reportCode)

export const getGroupFieldOptions = (item) => {
  if (!item) return []
  const values = [field('dimension', '统计维度')]
  if (item.fields.some((itemField) => itemField.value === 'project_code')) values.push(...baseProjectFields)
  if (item.fields.some((itemField) => itemField.value === 'receipt_date')) values.push(field('biz_date', '业务日期'))
  if (item.fields.some((itemField) => ['cost_type', 'source_type', 'material_name', 'customer_name'].includes(itemField.value))) values.push(field('item_name', '业务项目'))
  return values
}
