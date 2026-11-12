const costSourceLabels: Record<string, string> = {
  project_purchase_inbound: '采购入库',
  project_purchase_inbound_reverse: '采购入库冲销',
  cost_apply: '费用申请',
  material_requisition: '领料申请',
  rework_record: '返工记录',
  process_initial_labor: '工序初始工费',
  process_dispatch_labor: '工序追加工费',
  monthly_manufacturing_allocation: '制造费用分摊',
  monthly_social_insurance_allocation: '五险一金分摊',
  repair_labor: '维修普通工费',
  freight_allocation: '运费分配',
  rework_labor: '返工工费',
  work_report: '报工',
  outsourcing_reconciliation: '外协对账',
  outsourcing_reconciliation_reverse: '外协对账冲销'
}

const costTypeLabels: Record<string, string> = {
  purchase: '采购',
  material: '材料',
  labor: '人工',
  freight: '运费',
  manufacturing: '制造费用',
  social_insurance: '五险一金',
  rework: '返工',
  outsourcing: '外协',
  expense: '费用',
  service: '服务',
  loss: '损耗',
  adjustment: '调整',
  outsourcing_service: '外协服务费',
  outsourcing_loss: '外协损耗',
  outsourcing_adjustment: '外协调整',
  other: '其他'
}

export const costSourceOptions = Object.entries(costSourceLabels).map(([value, label]) => ({ value, label }))
export const costTypeOptions = Object.entries(costTypeLabels).map(([value, label]) => ({ value, label }))

export const formatCostSource = (value: unknown): string => {
  if (value == null || value === '') return '—'
  return Object.prototype.hasOwnProperty.call(costSourceLabels, String(value))
    ? costSourceLabels[String(value)]
    : '未知来源'
}

// 费用申请允许自定义费用类型；只翻译已知内置值，不改写用户自由文本。
export const formatCostType = (value: unknown, sourceType?: unknown): string => {
  if (sourceType === 'rework_record' && value === 'rework') return '人工'
  if (value == null || value === '') return '—'
  return Object.prototype.hasOwnProperty.call(costTypeLabels, String(value))
    ? costTypeLabels[String(value)]
    : String(value)
}

export const formatBusinessName = (name: unknown, id: unknown): string => {
  if (name != null && String(name).trim()) return String(name)
  return id == null || id === '' ? '—' : '名称不可用'
}

// 报表目录允许连字符，服务端查询用下划线规范化；显示逻辑采用同一口径。
export const normalizeDisplayReportCode = (code: string): string => code.trim().toLowerCase().replace(/-/g, '_')

const collapseExactDuplicatePair = (value: unknown): unknown => {
  if (typeof value !== 'string') return value
  const parts = value.trim().split(/\s+/)
  return parts.length === 2 && parts[0] === parts[1] ? parts[0] : value
}

export const formatReportItem = (code: string, dimension: unknown, value: unknown): unknown => {
  const reportCode = normalizeDisplayReportCode(code)
  if (Array.isArray(dimension)) {
    const dimensions = [...new Set(dimension.filter(item => typeof item === 'string' && item))]
    if (dimensions.length === 1) return formatReportItem(code, dimensions[0], value)
    if (dimensions.length > 1) return dimensions
      .map(item => `${formatReportItem(code, item, value)}（${item}）`).join(' / ')
    return value
  }
  if (reportCode === 'cost_structure') {
    if (dimension === '成本类型') return formatCostType(value)
    if (dimension === '来源类型') return formatCostSource(value)
  }
  if (reportCode === 'expense' && (dimension === '费用类型' || dimension == null || dimension === '')) return formatCostType(value)
  if (reportCode === 'capacity_stats') return collapseExactDuplicatePair(value)
  return value
}

export const isBusinessReportColumnVisible = (code: string, field: string): boolean => {
  if (field === 'work_hours' || field === 'workHours') return false
  if (field === 'report_name' || field === 'reportName') return false
  if (normalizeDisplayReportCode(code) === 'work_hours'
    && ['metric_name', 'metric_unit', 'metricName', 'metricUnit'].includes(field)) return false
  const aggregate = ['cost_structure', 'warning_list'].includes(normalizeDisplayReportCode(code))
  return !aggregate || !['project_code', 'project_name', 'biz_date', 'projectCode', 'projectName', 'bizDate'].includes(field)
}

export const getVisibleBusinessReportColumns = <T extends { fieldCode: string }>(
  code: string,
  columns: T[]
): T[] => columns.filter(column => isBusinessReportColumnVisible(code, column.fieldCode)).slice(1)

export const getBusinessReportColumnTitle = (code: string, field: string, fallback: string): string =>
  normalizeDisplayReportCode(code) === 'work_hours'
    && (field === 'metric_value' || field === 'metricValue')
    ? '本组已报量'
    : fallback

const trimDecimalZeros = (value: unknown): unknown => {
  const text = String(value)
  if (!/^[+-]?\d+(?:\.\d+)?$/.test(text)) return value
  return text.includes('.') ? text.replace(/\.0+$/, '').replace(/(\.\d*?[1-9])0+$/, '$1') : text
}

export const formatBusinessReportValue = (code: string, field: string, value: unknown): unknown =>
  normalizeDisplayReportCode(code) === 'work_hours'
    && (field === 'metric_value' || field === 'metricValue')
    ? trimDecimalZeros(value)
    : value
