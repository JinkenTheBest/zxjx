import type { DashboardNumber } from '@/api/dashboard'

const decimal = (value: DashboardNumber): string => {
  const text = typeof value === 'number' || typeof value === 'string' ? String(value).trim() : ''
  if (/^-?\d+(\.\d+)?$/.test(text)) return text
  const parts = /^(-?)(\d+)(?:\.(\d+))?[eE]([+-]?\d+)$/.exec(text)
  if (!parts) return ''
  const exponent = Number(parts[4])
  if (!Number.isSafeInteger(exponent) || Math.abs(exponent) > 1000) return ''
  const digits = parts[2] + (parts[3] || ''), point = parts[2].length + exponent
  const expanded = point <= 0 ? '0.' + '0'.repeat(-point) + digits : point >= digits.length ? digits + '0'.repeat(point - digits.length) : digits.slice(0, point) + '.' + digits.slice(point)
  return parts[1] + expanded
}
export const displayMoney = (value: DashboardNumber): string => {
  const text = decimal(value)
  if (!text) return '—'
  const negative = text.startsWith('-'), [whole, fraction] = text.replace(/^-/, '').split('.')
  return `${negative ? '-' : ''}¥${whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',')}${fraction === undefined ? '.00' : '.' + fraction}`
}
export const displayProfitRate = (value: DashboardNumber): string => {
  const text = decimal(value)
  if (!text) return '—'
  const [whole, fraction = ''] = text.replace(/^-/, '').split('.')
  const shifted = (whole + fraction.padEnd(2, '0').slice(0, 2)).replace(/^0+(?=\d)/, '')
  const remainder = fraction.slice(2).replace(/0+$/, '')
  return `${text.startsWith('-') ? '-' : ''}${shifted}${remainder ? '.' + remainder : ''}%`
}
const statuses: Record<string, string> = { draft: '草稿', opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认', pending_dispatch: '待分派', dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收', reworking: '返修中', pending_inbound: '待入库', partial_inbound: '部分入库', pending_outbound: '待发货', partial_outbound: '部分发货', delivered: '已发货', warranty: '售后/质保中', voided: '已作废', pending: '待审批', approved: '已通过', in_progress: '进行中', completed: '已完成', finished: '已完成', suspended: '已暂停', cancelled: '已取消', rejected: '已退回' }
const costs: Record<string, string> = { purchase: '采购', material: '材料', labor: '人工', freight: '运费', outsourcing: '外协', expense: '费用', rework: '返工', service: '服务', loss: '损耗', adjustment: '调整', outsourcing_service: '外协服务费', outsourcing_loss: '外协损耗', outsourcing_adjustment: '外协调整', manufacturing: '制造费用', social_insurance: '五险一金', other: '其他', unknown: '未知类型', material_requisition: '领料', work_report: '工作汇报', process_labor: '工序工费', repair_labor: '维修工费', rework_labor: '返工工费', monthly_manufacturing_allocation: '制造费用分摊', monthly_social_insurance_allocation: '五险一金分摊', purchase_inbound: '采购入库', stock_cost_adjustment: '库存成本调整' }
const own = (map: Record<string, string>, value: string) => Object.prototype.hasOwnProperty.call(map, value) ? map[value] : ''
const sources: Record<string, string> = { project_purchase_inbound: '采购入库', project_purchase_inbound_reverse: '采购入库冲销', cost_apply: '费用申请', material_requisition: '领料申请', rework_record: '返工记录', repair_labor: '维修普通工费', freight_allocation: '运费分配', rework_labor: '返工工费', work_report: '报工', process_labor: '工序工费', process_initial_labor: '工序初始工费', process_dispatch_labor: '工序追加工费', outsourcing_reconciliation: '外协对账', outsourcing_reconciliation_reverse: '外协对账冲销', monthly_manufacturing_allocation: '制造费用分摊', monthly_social_insurance_allocation: '五险一金分摊' }
export const statusLabel = (value: string): string => own(statuses, value) || '状态待核对'
export const costLabel = (value: string): string => own(costs, value) || (value && value !== 'toString' && value !== '__proto__' ? value : '类型待核对')
export const sourceLabel = (value: string): string => own(sources, value) || '来源待核对'
export const warningLabel = (value: string): string => own({ high: '需立即处理', medium: '请尽快关注', low: '建议关注' }, value) || '预警等级待核对'
export const warningReason = (value: string): string => own({ available_stock_below_safe_stock: '可用库存低于安全库存', available_stock_near_safe_stock: '可用库存接近安全库存', current_stock_below_safe_stock: '当前库存低于安全库存', stock_shortage: '库存不足' }, value) || (value || '未填写原因')
export const barGeometry = (value: DashboardNumber, minimum: number, maximum: number): { left: string; width: string } => {
  const raw = decimal(value), number = Number(raw)
  const range = maximum - minimum
  if (!raw || !Number.isFinite(number) || !Number.isFinite(range) || range <= 0) return { left: '0%', width: '0%' }
  const bounded = Math.max(minimum, Math.min(maximum, number))
  return { left: `${(Math.min(0, bounded) - minimum) / range * 100}%`, width: `${Math.abs(bounded) / range * 100}%` }
}
