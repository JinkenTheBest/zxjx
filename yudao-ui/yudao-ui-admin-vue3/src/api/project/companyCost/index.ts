import request from '@/config/axios'

export interface CompanyCostCreate {
  requestId: string
  occurDate: string
  costType: string
  amount: string
  taxRate?: string
  purpose: string
  remark: string
}
export interface CompanyCostVO extends Omit<CompanyCostCreate, 'requestId' | 'taxRate'> {
  id: string | number
  taxRate?: string | null
  netAmount?: string | null
  effectiveAmount?: string | null
  sourceType: string
  sourceId?: string | number
  sourceDocumentId?: string | number
  sourceDocumentNo?: string | null
  sourceExpenseMonth?: string | null
  sourceExpenseType?: string | null
  operatorUserId: string | number
  operatorName?: string
  createTime: string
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
export const CompanyCostApi = {
  create: (data: CompanyCostCreate): Promise<string | number> => request.post({ url: '/project/company-cost/create', data }),
  get: (id: string | number): Promise<CompanyCostVO> => request.get({ url: '/project/company-cost/get', params: { id } }),
  page: (params: CompanyCostQuery): Promise<{ list: CompanyCostVO[]; total: number }> => request.get({ url: '/project/company-cost/page', params }),
  summary: (params: CompanyCostQuery): Promise<CompanyCostSummary> => request.get({ url: '/project/company-cost/summary', params })
}
export const companyCostSourceLabel = (source: string) => source === 'MANUAL' ? '手工登记' : source === 'MATERIAL_REQUISITION' ? '公司领料' : source === 'MONTHLY_EXPENSE' ? '月度费用转入' : '未知来源'
export const companyCostTypeLabel = (record: CompanyCostVO) => record.sourceType === 'MATERIAL_REQUISITION' && record.costType === 'material' ? '材料成本' : record.costType
export const companyCostSourcePermission = (source: string) => source === 'MATERIAL_REQUISITION' ? 'project:material-requisition:query' : source === 'MONTHLY_EXPENSE' ? 'project:monthly-expense:query' : undefined
export const companyCostSourceReference = (record: CompanyCostVO) => {
  if (record.sourceType === 'MANUAL') return '手工登记'
  if (record.sourceType === 'MATERIAL_REQUISITION') return typeof record.sourceDocumentNo === 'string' && record.sourceDocumentNo.trim() || '公司领料来源资料缺失'
  if (record.sourceType === 'MONTHLY_EXPENSE') {
    const type = record.sourceExpenseType === 'manufacturing' ? '制造费用' : record.sourceExpenseType === 'social_insurance' ? '五险一金' : undefined
    return type && /^\d{4}-(0[1-9]|1[0-2])$/.test(record.sourceExpenseMonth || '') ? `${record.sourceExpenseMonth} · ${type}` : '月费来源资料缺失'
  }
  return '未知来源，无法定位'
}
export const companyCostSourceTarget = (record: CompanyCostVO) => {
  const permission = companyCostSourcePermission(record.sourceType), value = record.sourceDocumentId
  if (!permission) throw new Error('公司成本来源打开失败：来源类型无效')
  const id = typeof value === 'string' || typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (!/^[1-9]\d{0,18}$/.test(id) || id.length === 19 && id > '9223372036854775807') throw new Error('公司成本来源打开失败：来源标识缺失或无效')
  const hasReference = record.sourceType === 'MATERIAL_REQUISITION'
    ? typeof record.sourceDocumentNo === 'string' && record.sourceDocumentNo.trim().length > 0
    : typeof record.sourceExpenseMonth === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(record.sourceExpenseMonth)
      && (record.sourceExpenseType === 'manufacturing' || record.sourceExpenseType === 'social_insurance')
  if (!hasReference) throw new Error('公司成本来源打开失败：来源资料缺失，请重新加载')
  return { id, permission, kind: record.sourceType === 'MATERIAL_REQUISITION' ? 'material' : 'monthly' }
}
