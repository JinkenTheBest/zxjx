import { formatDecimalDisplay, formatGroupedDecimalDisplay } from '../../../utils/numberDisplay.mjs'
const statusLabels = {
  draft: '草稿',
  opened: '已开单',
  technical_preparing: '技术准备中',
  technical_confirmed: '技术已确认',
  pending_dispatch: '待分派',
  dispatched: '已分派',
  producing: '生产中',
  pending_acceptance: '待验收',
  reworking: '返修中',
  pending_inbound: '待入库',
  partial_inbound: '部分入库',
  pending_outbound: '待发货',
  partial_outbound: '部分发货',
  delivered: '已发货',
  warranty: '售后/质保中',
  voided: '已作废',
  pending: '待审批',
  approved: '已通过',
  in_progress: '进行中',
  completed: '已完成',
  finished: '已完成',
  suspended: '已暂停',
  cancelled: '已取消',
  rejected: '已退回'
}

const structureLabels = {
  purchase: '采购',
  material: '材料',
  labor: '人工',
  manufacturing: '制造费用',
  social_insurance: '五险一金',
  freight: '运费',
  outsourcing: '外协',
  expense: '费用',
  rework: '返工',
  service: '服务',
  loss: '损耗',
  adjustment: '调整',
  outsourcing_service: '外协服务费',
  outsourcing_loss: '外协损耗',
  outsourcing_adjustment: '外协调整',
  other: '其他'
}

export const toNumber = (value) => {
  const result = Number(value)
  return Number.isFinite(result) ? result : 0
}

export const formatMoney = (value) => {
  const amount = toNumber(value)
  if (Math.abs(amount) >= 100000000) return `${formatDecimalDisplay(value, '-', -8)}亿`
  if (Math.abs(amount) >= 10000) return `${formatDecimalDisplay(value, '-', -4)}万`
  return formatGroupedDecimalDisplay(value)
}

export const formatPercent = (value, isRate = false) => {
  if (isRate) return `${formatDecimalDisplay(value ?? 0, '-', 2)}%`
  const number = toNumber(value)
  return `${formatDecimalDisplay(number < 0 ? 0 : value ?? 0)}%`
}

export const getStatusLabel = (status) => Object.prototype.hasOwnProperty.call(statusLabels, status) ? statusLabels[status] : '未知状态'
// 成本类型包含费用申请的用户自定义值，不能将自由文本归为未知内部码。
export const getStructureLabel = (type) => Object.prototype.hasOwnProperty.call(structureLabels, type)
  ? structureLabels[type] : type && type !== 'unknown' ? String(type) : '未知类型'

export const getWarningLabel = (level) => {
  if (level === 'high') return '需立即处理'
  if (level === 'medium') return '请尽快关注'
  if (level === 'low') return '建议关注'
  return '未知风险'
}
