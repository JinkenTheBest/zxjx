import { normalizeReportCode } from './reportCatalog.mjs'

/**
 * @typedef {import('../../../api/project/report').ProjectReportQueryReqVO} ProjectReportQueryReqVO
 * @typedef {import('../../../api/project/report').ProjectReportFilterReqVO} ProjectReportFilterReqVO
 * @typedef {import('../../../api/project/report').ProjectReportSortReqVO} ProjectReportSortReqVO
 */

export const REPORT_FIELD_CODES = [
  'report_name',
  'dimension',
  'project_code',
  'project_name',
  'biz_date',
  'item_name',
  'metric_name',
  'metric_value',
  'metric_unit',
  'remark',
  'status',
  'progress_percent',
  'plan_finish_date',
  'project_count',
  'contract_amount',
  'total_cost_amount',
  'profit_amount',
  'profit_rate',
  'target_qty',
  'group_reported_qty',
  'task_reported_qty',
  'task_progress_percent',
  'report_count',
  'department_name',
  'user_name',
  'material_code',
  'material_name',
  'spec_model',
  'unit',
  'quantity',
  'requisition_count',
  'item_count',
  'cost_type',
  'source_type',
  'amount',
  'apply_count',
  'ledger_count',
  'warning_level',
  'warning_reason',
  'current_stock',
  'available_stock',
  'safe_stock',
  'stock_gap',
  'overdue_days',
  'rework_count',
  'latest_status',
  'rework_cost_amount',
  'process_code',
  'process_name',
  'task_count',
  'finished_task_count',
  'completion_rate',
  'customer_name'
]

const FILTER_OPERATORS = new Set(['=', 'eq', '!=', 'ne', 'contains', 'between', '>', 'gt', '>=', 'ge', '<', 'lt', '<=', 'le'])
const SORT_ORDERS = new Set(['asc', 'desc'])
const CLOSED_REPORT_CODES = new Set(['receipt-trend', 'customer-trend'])

const isBlank = (value) => value === undefined || value === null || String(value).trim() === ''

const assertSupportedField = (fieldCode) => {
  if (!REPORT_FIELD_CODES.includes(fieldCode)) {
    throw new Error(`不支持的报表字段：${fieldCode}`)
  }
}

/**
 * @param {ProjectReportFilterReqVO} filter
 * @returns {ProjectReportFilterReqVO | undefined}
 */
const normalizeFilter = (filter) => {
  const fieldCode = String(filter?.fieldCode ?? '').trim()
  const operator = String(filter?.operator ?? '').trim().toLowerCase()
  if (!fieldCode || !operator || isBlank(filter?.value)) return undefined

  assertSupportedField(fieldCode)
  if (!FILTER_OPERATORS.has(operator)) throw new Error(`不支持的筛选运算符：${operator}`)

  if (operator !== 'between') {
    return {
      fieldCode,
      operator,
      value: typeof filter.value === 'string' ? filter.value.trim() : filter.value
    }
  }

  const range = Array.isArray(filter.value)
    ? filter.value.map((value) => String(value).trim())
    : String(filter.value).split(',').map((value) => value.trim())
  if (range.length !== 2 || range.some(isBlank)) {
    throw new Error('区间条件必须填写两个以逗号分隔的值')
  }
  return { fieldCode, operator, value: range }
}

/**
 * @param {ProjectReportSortReqVO} sort
 * @returns {ProjectReportSortReqVO | undefined}
 */
const normalizeSort = (sort) => {
  const fieldCode = String(sort?.fieldCode ?? '').trim()
  const order = String(sort?.order ?? '').trim().toLowerCase()
  if (!fieldCode || !order) return undefined

  assertSupportedField(fieldCode)
  if (!SORT_ORDERS.has(order)) throw new Error(`不支持的排序方向：${order}`)
  return { fieldCode, order: /** @type {'asc' | 'desc'} */ (order) }
}

/**
 * @param {ProjectReportQueryReqVO} query
 * @returns {ProjectReportQueryReqVO}
 */
export const buildReportQueryRequest = ({ reportCode, filters = [], groupBy = [], sorts = [], asOfDate, startMonth, endMonth, projectId }) => {
  const normalizedReportCode = String(reportCode ?? '').trim()
  if (!normalizedReportCode) throw new Error('请选择报表')
  if (CLOSED_REPORT_CODES.has(normalizeReportCode(normalizedReportCode))) throw new Error('该回款报表已关闭')

  const normalizedFilters = filters.map(normalizeFilter).filter((filter) => filter !== undefined)
  const normalizedGroupBy = [...new Set(groupBy.map((field) => String(field).trim()).filter(Boolean))]
  normalizedGroupBy.forEach(assertSupportedField)
  const normalizedSorts = sorts.map(normalizeSort).filter((sort) => sort !== undefined)

  const request = {
    reportCode: normalizedReportCode,
    filters: normalizedFilters,
    groupBy: normalizedGroupBy,
    sorts: normalizedSorts
  }
  if (!isBlank(projectId)) {
    const id = String(projectId).trim()
    if (!['expense', 'cost-structure'].includes(normalizedReportCode.replaceAll('_', '-')) ||
        !/^[1-9][0-9]{0,18}$/.test(id) || (id.length === 19 && id > '9223372036854775807')) {
      throw new Error('报表项目筛选：请选择有效项目')
    }
    request.projectId = id
  }
  const normalizedAsOfDate = String(asOfDate ?? '').trim()
  if (normalizedAsOfDate) request.asOfDate = normalizedAsOfDate
  if (startMonth || endMonth) {
    if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(startMonth || '') || !/^\d{4}-(0[1-9]|1[0-2])$/.test(endMonth || '')) {
      throw new Error('报表月份筛选：请选择完整的开始月份和结束月份')
    }
    if (startMonth > endMonth) throw new Error('报表月份筛选：开始月份不能晚于结束月份')
    request.startMonth = startMonth
    request.endMonth = endMonth
  }
  return request
}
