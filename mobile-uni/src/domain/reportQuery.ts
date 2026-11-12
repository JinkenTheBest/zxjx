import { normalizeLongId } from '@/domain/longId'
import type { ReportFilter, ReportQuery, ReportSort } from '@/api/report'
import { REPORT_CATALOG } from '@/domain/reportCatalog'
import { parseCalendarDate } from '@/domain/businessCalendar'

const fields = new Set(['report_name', 'dimension', 'biz_date', 'item_name', 'metric_name', 'metric_value', 'metric_unit', 'remark', 'spec_model', 'unit', 'project_count', 'item_count', 'completion_rate', ...REPORT_CATALOG.flatMap(item => item.fields.map(field => field.value))])
const operators = new Set(['=', 'eq', '!=', 'ne', 'contains', 'between', '>', 'gt', '>=', 'ge', '<', 'lt', '<=', 'le'])
const blank = (value: unknown) => value == null || typeof value === 'string' && value.trim() === ''
export const isReportField = (field: string) => fields.has(field)
const assertField = (field: string) => { if (!isReportField(field)) throw new Error('报表条件：请选择有效业务字段') }
export const buildReportQuery = (input: ReportQuery): ReportQuery => {
  const reportCode = input.reportCode.trim()
  if (!reportCode) throw new Error('报表查询：请先选择报表')
  const filters: ReportFilter[] = []
  for (const filter of input.filters || []) {
    const fieldCode = filter.fieldCode.trim(), operator = filter.operator.trim().toLowerCase()
    if (!fieldCode || !operator || blank(filter.value)) continue
    assertField(fieldCode)
    if (!operators.has(operator)) throw new Error('报表条件：请选择有效运算符')
    let value = typeof filter.value === 'string' ? filter.value.trim() : filter.value
    if (operator === 'between') {
      const values = Array.isArray(value) ? value.map(String).map(item => item.trim()) : String(value).split(',').map(item => item.trim())
      if (values.length !== 2 || values.some(item => !item)) throw new Error('报表条件：区间必须填写起止两个值')
      value = values
    }
    filters.push({ fieldCode, operator, value })
  }
  const groupBy = [...new Set((input.groupBy || []).map(field => field.trim()).filter(Boolean))]
  groupBy.forEach(assertField)
  const sorts: ReportSort[] = []
  for (const sort of input.sorts || []) {
    if (!sort.fieldCode.trim() || !sort.order) continue
    assertField(sort.fieldCode.trim())
    if (!['asc', 'desc'].includes(sort.order)) throw new Error('报表条件：请选择有效排序方向')
    sorts.push({ fieldCode: sort.fieldCode.trim(), order: sort.order })
  }
  const query: ReportQuery = { reportCode, filters, groupBy, sorts }
  if (input.projectId) {
    const id = normalizeLongId(input.projectId)
    if (!id || !['expense', 'cost-structure'].includes(reportCode.replace(/_/g, '-'))) throw new Error('报表项目筛选：请选择有效项目')
    query.projectId = id
  }
  if (input.asOfDate?.trim()) {
    if (!parseCalendarDate(input.asOfDate.trim())) throw new Error('报表条件：截止日期无效')
    query.asOfDate = input.asOfDate.trim()
  }
  return query
}
