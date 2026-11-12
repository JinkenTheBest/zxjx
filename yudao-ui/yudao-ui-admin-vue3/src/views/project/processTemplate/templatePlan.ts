export interface TemplatePlanFields {
  initialLaborAmount?: string
  targetQty?: string
  planStartDate?: string
  planFinishDate?: string
}
const dateValid = (value?: string) => {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = new Date(`${value}T00:00:00Z`)
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value
}
export function validateTemplatePlan(item: TemplatePlanFields): string {
  if (!/^(?:0|[1-9]\d{0,15})(?:\.\d{1,2})?$/.test(String(item.initialLaborAmount ?? ''))) return '初始工费须为非负金额，最多16位整数和2位小数'
  const qty = String(item.targetQty ?? '')
  if (!/^(?:0|[1-9]\d{0,13})(?:\.\d{1,4})?$/.test(qty) || !/[1-9]/.test(qty)) return '目标产出数量须大于0，最多14位整数和4位小数'
  if (!dateValid(item.planStartDate) || !dateValid(item.planFinishDate)) return '请填写有效的计划开始及结束日期'
  if (item.planStartDate! > item.planFinishDate!) return '计划结束日期不能早于开始日期'
  return ''
}
