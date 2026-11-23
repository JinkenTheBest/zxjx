import { request } from '@/platform/request'
import { effectiveAmount, sumTaxAmounts } from '@/domain/taxAmount'

export type MonthlyExpenseType = 'manufacturing' | 'social_insurance'
export type MonthlyExpenseStatus = 'pending' | 'confirmed'
export type MonthlyExpenseAction = 'create' | 'update' | 'confirm'
export interface MonthlyExpenseRecord {
  id: string
  groupId: string
  expenseMonth: string
  expenseType: MonthlyExpenseType
  totalAmount: string
  taxRate?: string | null
  netTotalAmount?: string | null
  status: MonthlyExpenseStatus
  creatorName?: string
  createTime: string
  confirmUserName?: string
  confirmTime?: string
  monthlyTotalAmount: string
  allocationVersion: string
}
export interface MonthlyExpenseAllocation {
  projectId: string
  projectCode: string
  projectName: string
  basis: string
  ratio: string
  unroundedAmount: string
  roundedAmount: string
  tailAdjustment: string
  amount: string
}
export interface MonthlyExpenseMonthly {
  groupId: string
  expenseMonth: string
  expenseType: MonthlyExpenseType
  version: string
  confirmedTotalAmount: string
  totalBasis: string
  projectAmount: string
  companyAmount: string
  allocatedTotal: string
  tailProjectId?: string
  tailProjectCode?: string
  allocations: MonthlyExpenseAllocation[]
}
export interface MonthlyExpensePreview {
  recordAmount: string
  confirmedAmount: string
  totalAmount: string
  totalBasis: string
  projectAmount: string
  companyAmount: string
  allocations: MonthlyExpenseAllocation[]
}
export const assertMonthlyPreview = (value: MonthlyExpensePreview | null | undefined, record: MonthlyExpenseRecord): void => {
  const decimal = (input: unknown, signed = false) => typeof input === 'string' && (signed ? /^-?\d+(\.\d+)?$/ : /^\d+(\.\d+)?$/).test(input)
  const sameAmount = (left: string, right: string | number | null | undefined) => {
    const normalized = sumTaxAmounts([left])
    return normalized !== undefined && normalized === sumTaxAmounts([right])
  }
  if (!value || !sameAmount(value.recordAmount, effectiveAmount(record.totalAmount, record.netTotalAmount))
      || !sameAmount(value.confirmedAmount, record.monthlyTotalAmount)
      || !['recordAmount', 'confirmedAmount', 'totalAmount', 'totalBasis', 'projectAmount', 'companyAmount'].every(key => decimal(value[key as keyof MonthlyExpensePreview]))
      || !Array.isArray(value.allocations) || !value.allocations.every(row => row && typeof row.projectId === 'string' && /^[1-9]\d*$/.test(row.projectId)
        && typeof row.projectCode === 'string' && typeof row.projectName === 'string'
        && ['basis', 'ratio', 'amount', 'roundedAmount', 'unroundedAmount'].every(key => decimal(row[key as keyof MonthlyExpenseAllocation])) && decimal(row.tailAdjustment, true))) {
    throw new Error('月度费用分摊预览读取失败：结果缺失或与本笔金额不一致，请刷新后再确认')
  }
}
export interface MonthlyExpenseDetail { record: MonthlyExpenseRecord; monthly: MonthlyExpenseMonthly | null; preview: MonthlyExpensePreview | null }
export interface MonthlyExpenseSnapshot { record?: MonthlyExpenseRecord | null; monthly?: MonthlyExpenseMonthly | null }
export interface MonthlyExpenseHistory {
  id: string
  actionType: 'monthly_expense_create' | 'monthly_expense_update' | 'monthly_expense_confirm' | 'monthly_expense_recalculate'
  actionName: string
  recordId?: string
  operatorName?: string
  operateTime: string | number | number[]
  reason?: string
  beforeSnapshot: MonthlyExpenseSnapshot
  afterSnapshot: MonthlyExpenseSnapshot
}
export interface MonthlyExpenseQuery { pageNo: number; pageSize: number; expenseMonth?: string; expenseType?: MonthlyExpenseType | ''; status?: MonthlyExpenseStatus | '' }
export interface MonthlyExpenseCreate { expenseMonth: string; expenseType: MonthlyExpenseType; totalAmount: string; taxRate: string; requestId: string }
export interface MonthlyExpenseConfirm { id: string; expectedTotalAmount: string; expectedTaxRate: string; expectedAllocationVersion: string; requestId: string }
export interface MonthlyExpenseUpdate extends MonthlyExpenseConfirm { totalAmount: string; taxRate: string }
export const MonthlyExpenseApi = {
  page: (query: MonthlyExpenseQuery) => request<{ list: MonthlyExpenseRecord[]; total: number }>({ url: '/project/monthly-expense/page', query: { ...query }, businessNode: '月度费用列表读取' }),
  get: (id: string) => request<MonthlyExpenseDetail>({ url: '/project/monthly-expense/get', query: { id }, businessNode: '月度费用详情读取' }),
  getGroup: (groupId: string) => request<MonthlyExpenseMonthly>({ url: '/project/monthly-expense/group-get', query: { groupId }, businessNode: '月度费用分组读取' }),
  create: (data: MonthlyExpenseCreate) => request<string>({ url: '/project/monthly-expense/create', method: 'POST', data, businessNode: '月度费用录入', preventDuplicate: true }),
  update: (data: MonthlyExpenseUpdate) => request<boolean>({ url: '/project/monthly-expense/update', method: 'PUT', data, businessNode: '月度费用修改', preventDuplicate: true }),
  confirm: (data: MonthlyExpenseConfirm) => request<boolean>({ url: '/project/monthly-expense/confirm', method: 'POST', data, businessNode: '月度费用确认', preventDuplicate: true }),
  historyPage: (query: { groupId: string; pageNo: number; pageSize: number }) => request<{ list: MonthlyExpenseHistory[]; total: number }>({ url: '/project/monthly-expense/history-page', query, businessNode: '月度费用历史读取' })
}
export const monthlyExpenseTypeLabel = (value: string) => ({ manufacturing: '制造费用', social_insurance: '五险一金' })[value] || '未知费用类型'
export const monthlyExpenseStatusLabel = (value: string) => ({ pending: '待确认', confirmed: '已确认' })[value] || '未知状态'
