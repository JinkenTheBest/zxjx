import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export interface CostLedgerRow {
  id: string; projectId: string; projectName?: string; sourceType: string; sourceId: string; sourceDocumentId?: string
  sourceNo?: string; sourceDescription?: string; costType: string; amount: string; occurDate: unknown; createTime?: unknown; remark?: string
}
export interface CostLedgerQuery { pageNo: number; pageSize: number; projectId?: string; sourceType?: string; costType?: string; startDate?: string; endDate?: string }
export const COST_TYPES: Record<string, string> = { material: '材料', labor: '人工', outsourcing: '外协', freight: '运费', manufacturing: '制造费用', social_insurance: '五险一金', expense: '费用' }
export const COST_SOURCES: Record<string, string> = { cost_apply: '费用申请', material_requisition: '领料申请', repair_labor: '维修普通工费', rework_labor: '返工工费', rework_record: '返工记录', process_initial_labor: '工序初始工费', process_dispatch_labor: '工序追加工费', monthly_manufacturing_allocation: '制造费用分摊', monthly_social_insurance_allocation: '五险一金分摊', freight_allocation: '运费分配', outsourcing_reconciliation: '外协对账', outsourcing_reconciliation_reverse: '外协对账冲销' }
const id = (value: unknown): string => { const result = normalizeLongId(value); if (!result) throw new Error('成本明细读取：服务返回的业务编号无效'); return result }
export const getCostLedgerPage = async (input: CostLedgerQuery): Promise<{ list: CostLedgerRow[]; total: number }> => {
  const { startDate, endDate, ...query } = input
  const value = await request<{ list: Array<Omit<CostLedgerRow, 'id' | 'projectId' | 'sourceId' | 'sourceDocumentId' | 'amount'> & { id: unknown; projectId: unknown; sourceId: unknown; sourceDocumentId?: unknown; amount: string | number }>; total: number }>({
    url: '/project/cost-ledger/page', query: { ...query, ...(query.projectId ? { projectId: id(query.projectId) } : {}), ...(startDate && endDate ? { 'occurDate[0]': startDate, 'occurDate[1]': endDate } : {}) }, businessNode: '成本明细读取'
  })
  if (!Array.isArray(value.list) || !Number.isSafeInteger(value.total) || value.total < 0) throw new Error('成本明细读取：服务返回的分页数据无效')
  return { total: value.total, list: value.list.map(row => {
    const amount = String(row.amount)
    if ((typeof row.amount !== 'string' && typeof row.amount !== 'number') || !/^-?\d+(?:\.\d+)?$/.test(amount)) throw new Error('成本明细读取：服务返回的金额格式无效')
    return { ...row, amount, id: id(row.id), projectId: id(row.projectId), sourceId: id(row.sourceId), sourceDocumentId: row.sourceDocumentId == null ? undefined : id(row.sourceDocumentId) }
  }) }
}
export const costSourceTarget = (row: CostLedgerRow): { permission: string; url: string } | undefined => {
  if (!row.sourceDocumentId && !['cost_apply', 'material_requisition', 'repair_labor', 'rework_record'].includes(row.sourceType)) return undefined
  const documentId = row.sourceDocumentId || row.sourceId
  const encoded = encodeURIComponent(documentId)
  if (row.sourceType === 'cost_apply') return { permission: 'project:cost-apply:query', url: `/pages/applications/detail?kind=cost&id=${encoded}&source=cost-ledger` }
  if (row.sourceType === 'material_requisition') return { permission: 'project:material-requisition:query', url: `/pages/applications/detail?kind=material&id=${encoded}&source=cost-ledger` }
  if (row.sourceType === 'repair_labor') return { permission: 'project:base:query', url: `/pages/repair-labor/detail?projectId=${encodeURIComponent(row.projectId)}` }
  if (['rework_labor', 'rework_record'].includes(row.sourceType)) return { permission: 'project:base:query', url: `/pages/reworks/index?id=${encoded}` }
  if (['process_initial_labor', 'process_dispatch_labor'].includes(row.sourceType)) return { permission: 'project:process-task:query', url: `/pages/process-tasks/detail?id=${encoded}` }
  if (row.sourceType.startsWith('monthly_')) return { permission: 'project:monthly-expense:query', url: `/pages/monthly-expense/detail?groupId=${encoded}` }
  if (['outsourcing_reconciliation', 'outsourcing_reconciliation_reverse'].includes(row.sourceType)) return { permission: 'project:outsourcing-reconciliation:query', url: `/pages/outsourcing/detail?type=reconciliation&id=${encoded}` }
  if (row.sourceType === 'freight_allocation') return { permission: 'project:freight:query', url: `/pages/freight/detail?id=${encoded}` }
  return undefined
}
