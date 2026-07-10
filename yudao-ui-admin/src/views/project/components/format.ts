import type { ProjectColumnConfig } from './types'

const statusText: Record<string, string> = {
  draft: '草稿',
  pending: '审批中',
  submitted: '审批中',
  approving: '审批中',
  in_process: '审批中',
  approved: '已通过',
  rejected: '已驳回',
  canceled: '已取消',
  cancelled: '已取消',
  running: '进行中',
  in_progress: '进行中',
  finished: '已完成',
  completed: '已完成',
  paused: '已暂停',
  enabled: '启用',
  disabled: '停用',
  true: '启用',
  false: '停用',
  normal: '正常',
  high: '高风险',
  medium: '中风险',
  low: '低风险'
}

export const getStatusText = (value: any) => {
  if (value === undefined || value === null || value === '') return '-'
  const key = String(value).toLowerCase()
  return statusText[key] || String(value)
}

export const getStatusLevel = (value: any) => {
  const key = String(value ?? '').toLowerCase()
  if (['approved', 'finished', 'completed', 'normal', 'enabled', 'true', 'low'].includes(key)) return 'success'
  if (['pending', 'submitted', 'approving', 'in_process', 'running', 'in_progress', 'medium'].includes(key)) return 'warning'
  if (['rejected', 'canceled', 'cancelled', 'disabled', 'false', 'high'].includes(key)) return 'danger'
  return 'info'
}

export const formatMoney = (value: any) => {
  const amount = Number(value ?? 0)
  return new Intl.NumberFormat('zh-CN', {
    style: 'currency',
    currency: 'CNY',
    maximumFractionDigits: 2
  }).format(Number.isFinite(amount) ? amount : 0)
}

export const formatPercent = (value: any) => {
  const amount = Number(value ?? 0)
  if (!Number.isFinite(amount)) return '-'
  return `${amount.toFixed(amount % 1 === 0 ? 0 : 1)}%`
}

export const formatDateText = (value: any) => {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 19)
}

export const formatCell = (value: any, column?: ProjectColumnConfig) => {
  if (value === undefined || value === null || value === '') return '-'
  switch (column?.type) {
    case 'money':
      return formatMoney(value)
    case 'percent':
      return formatPercent(value)
    case 'status':
    case 'risk':
      return getStatusText(value)
    case 'date':
      return String(value).slice(0, 10)
    case 'datetime':
      return formatDateText(value)
    case 'boolean':
      return value ? '是' : '否'
    case 'json':
      return typeof value === 'string' ? value : JSON.stringify(value)
    default:
      return String(value)
  }
}
