import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

type RawPage<T> = { list?: T[]; records?: T[]; total?: number }
export interface PageResult<T> { list: T[]; total: number }

const id = (value: unknown, node: string): string => {
  const normalized = normalizeLongId(value)
  if (!normalized) throw new Error(`${node}：服务返回了无效编号`)
  return normalized
}

export interface CompanyCost {
  id: string
  occurDate: unknown
  costType: string
  amount: string
  taxRate?: string | null
  netAmount?: string | null
  purpose?: string
  remark?: string
  sourceType: 'MANUAL' | 'MATERIAL_REQUISITION' | 'MONTHLY_EXPENSE' | string
  sourceId?: string
  sourceDocumentId?: string
  sourceDocumentNo?: string | null
  sourceExpenseMonth?: string | null
  sourceExpenseType?: string | null
  operatorUserId: string
  operatorName?: string
  createTime: unknown
}

type RawCompanyCost = Omit<CompanyCost, 'id' | 'sourceId' | 'sourceDocumentId' | 'operatorUserId'> & {
  id: unknown
  sourceId?: unknown
  sourceDocumentId?: unknown
  operatorUserId: unknown
}

export interface CompanyCostQuery {
  pageNo: number
  pageSize: number
  startDate?: string
  endDate?: string
  costType?: string
  sourceType?: string
}

export interface CompanyCostSummary { totalAmount: string; totalCount: number; categories: Array<{ costType: string; totalAmount: string; totalCount: number }> }
const companyCostCategoryLabels: Record<string, string> = { material: '材料', labor: '人工', manufacturing: '制造费用', social_insurance: '五险一金', freight: '运费', outsourcing: '外协', expense: '费用', rework: '返工' }
export const companyCostCategoryLabel = (value: string): string => Object.prototype.hasOwnProperty.call(companyCostCategoryLabels, value) ? companyCostCategoryLabels[value] : value
export interface CompanyCostCreate {
  requestId: string
  occurDate: string
  costType: string
  amount: string
  taxRate: string
  purpose: string
  remark: string
}

const record = (value: RawCompanyCost): CompanyCost => {
  const result = { ...value, id: id(value.id, '公司成本读取'), sourceId: normalizeLongId(value.sourceId), sourceDocumentId: normalizeLongId(value.sourceDocumentId), operatorUserId: normalizeLongId(value.operatorUserId) || String(value.operatorUserId || '') }
  companyCostSourceTarget(result)
  if (result.sourceType === 'MATERIAL_REQUISITION' && (typeof result.sourceDocumentNo !== 'string' || !result.sourceDocumentNo.trim())) throw new Error('公司成本来源读取失败：领料单号缺失')
  if (result.sourceType === 'MONTHLY_EXPENSE' && (typeof result.sourceExpenseMonth !== 'string' || !/^\d{4}-(0[1-9]|1[0-2])$/.test(result.sourceExpenseMonth) || !['manufacturing', 'social_insurance'].includes(result.sourceExpenseType || ''))) throw new Error('公司成本来源读取失败：月费月份或类型无效')
  return result
}

const page = (value: RawPage<RawCompanyCost>): PageResult<CompanyCost> => ({
  list: (value.list || value.records || []).map(record),
  total: Number(value.total || 0)
})

export const companyCostSourceLabel = (source: string): string => ({
  MANUAL: '手工登记',
  MATERIAL_REQUISITION: '公司领料',
  MONTHLY_EXPENSE: '月度费用转入'
})[source] || '未知来源'

export const companyCostTypeLabel = (value: CompanyCost): string => value.sourceType === 'MATERIAL_REQUISITION' && value.costType === 'material' ? '材料费' : value.costType
export const companyCostSourceTitle = (value: CompanyCost): string => value.sourceType === 'MANUAL' ? '手工登记'
  : value.sourceType === 'MATERIAL_REQUISITION' ? value.sourceDocumentNo || '来源单号缺失'
  : value.sourceType === 'MONTHLY_EXPENSE' && value.sourceExpenseMonth ? `${value.sourceExpenseMonth.slice(0, 4)}年${Number(value.sourceExpenseMonth.slice(5))}月 · ${value.sourceExpenseType === 'manufacturing' ? '制造费用' : '五险一金'}` : '来源资料缺失'
export const companyCostSourceTarget = (value: CompanyCost): { permission: string; url: string } | undefined => {
  if (value.sourceType === 'MANUAL') return undefined
  const sourceId = normalizeLongId(value.sourceId), documentId = normalizeLongId(value.sourceDocumentId)
  if (!sourceId || !documentId || sourceId !== documentId) throw new Error('公司成本来源打开失败：来源编号无效或不一致，请重新加载')
  if (value.sourceType === 'MATERIAL_REQUISITION') return { permission: 'project:material-requisition:query', url: `/pages/applications/detail?kind=material&id=${encodeURIComponent(documentId)}&source=company-cost` }
  if (value.sourceType === 'MONTHLY_EXPENSE') return { permission: 'project:monthly-expense:query', url: `/pages/monthly-expense/detail?groupId=${encodeURIComponent(documentId)}` }
  throw new Error('公司成本来源打开失败：来源类型无效')
}

export const getCompanyCostPage = async (query: CompanyCostQuery) => page(await request<RawPage<RawCompanyCost>>({
  url: '/project/company-cost/page', query: { ...query }, businessNode: '公司成本列表读取'
}))

export const getCompanyCostSummary = (query: CompanyCostQuery) => request<CompanyCostSummary>({
  url: '/project/company-cost/summary', query: { ...query }, businessNode: '公司成本合计读取'
})

export const getCompanyCost = async (recordId: string) => record(await request<RawCompanyCost>({
  url: '/project/company-cost/get', query: { id: recordId }, businessNode: '公司成本详情读取'
}))

export const createCompanyCost = async (data: CompanyCostCreate): Promise<string> => id(await request<unknown>({
  url: '/project/company-cost/create', method: 'POST', data, businessNode: '公司成本提交', preventDuplicate: true
}), '公司成本提交')
