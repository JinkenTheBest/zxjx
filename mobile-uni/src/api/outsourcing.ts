import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'
import { requireOutsourcingSuccess, outsourcingActionLabels, type OutsourcingAction } from '@/domain/outsourcingActions'

export type OutsourcingType = 'vendor' | 'order' | 'issue' | 'receipt' | 'reconciliation'
export type OutsourcingDecimal = string | number
export interface OutsourcingRow {
  id: string; status?: string; virtualFlow?: boolean; vendorCode?: string; vendorName?: string; contactName?: string; contactPhone?: string
  orderNo?: string; issueNo?: string; receiptNo?: string; reconciliationNo?: string; projectId?: string; projectName?: string
  vendorNameSnapshot?: string; planApprovalNo?: string; plannedStartDate?: unknown; plannedEndDate?: unknown; createTime?: unknown; remark?: string
  productNameSnapshot?: string; productQtySnapshot?: string; productUnitSnapshot?: string; serviceGrossAmount?: OutsourcingDecimal; payableAmount?: string
  items?: OutsourcingItem[]
  orderId?: string; planApprovalId?: string; vendorId?: string; taxNumber?: string
  serviceNetAmount?: OutsourcingDecimal; serviceTaxAmount?: OutsourcingDecimal; companyLossCost?: OutsourcingDecimal; vendorLossDeduction?: OutsourcingDecimal
  adjustmentAmount?: OutsourcingDecimal; finalPayableAmount?: string | null; finalTaxRate?: OutsourcingDecimal | null
  finalNetPayableAmount?: string | null; effectivePayableAmount?: string | null; charges?: OutsourcingCharge[]
  receiptSnapshots?: OutsourcingReceiptTrace[] | null
}
export interface OutsourcingCharge {
  id?: string; chargeType?: string; settlementBasis?: string; quantity?: string
  taxIncludedUnitPrice?: OutsourcingDecimal; taxRate?: OutsourcingDecimal; grossAmount?: OutsourcingDecimal; netAmount?: OutsourcingDecimal; taxAmount?: OutsourcingDecimal; remark?: string
}
export type ReconciliationAmounts = Pick<OutsourcingRow, 'serviceGrossAmount' | 'serviceNetAmount' | 'serviceTaxAmount' | 'companyLossCost' | 'vendorLossDeduction' | 'adjustmentAmount' | 'finalPayableAmount' | 'finalTaxRate' | 'finalNetPayableAmount' | 'effectivePayableAmount' | 'payableAmount' | 'charges' | 'productUnitSnapshot'>
export interface ReconciliationPreview extends ReconciliationAmounts { reconciliationId: string }
export const getReconciliationPreview = (id: string) => request<ReconciliationPreview>({
  url: '/project/outsourcing/reconciliation/preview', query: { id }, businessNode: '外协对账费用预览'
})
export interface OutsourcingItem { id?: string; returnOfItemId?: string; orderItemId?: string; itemRole?: string; itemType?: string; plannedQuantity?: string; quantity?: string; quantityText?: string; taxIncludedUnitPrice?: OutsourcingDecimal; taxIncludedUnitPriceText?: string | null; taxRate?: OutsourcingDecimal; netUnitPrice?: string | null; materialNameSnapshot?: string; unitSnapshot?: string }
export interface OutsourcingReceiptTrace {
  id: string; receiptNo: string; status: string; remark?: string
  createTime?: unknown; confirmedAt?: unknown; reversedAt?: unknown
  items: Array<{ id: string; orderItemId: string; itemType: string; quantity: string; unitSnapshot?: string }>
}
export interface ReconciliationOrderContext {
  order: OutsourcingRow
  receipts: OutsourcingReceiptTrace[] | null
}
type RawRow = Omit<OutsourcingRow, 'id' | 'projectId'> & { id: unknown; projectId?: unknown }
type RawPage = { list?: RawRow[]; records?: RawRow[]; total?: number }
export interface PageResult { list: OutsourcingRow[]; total: number }

const endpoints: Record<OutsourcingType, string> = {
  vendor: '/project/outsourcing/vendor', order: '/project/outsourcing/order', issue: '/project/outsourcing/issue',
  receipt: '/project/outsourcing/receipt', reconciliation: '/project/outsourcing/reconciliation'
}
const labels: Record<OutsourcingType, string> = { vendor: '供应商', order: '外协订单', issue: '外协发出', receipt: '外协返回', reconciliation: '外协对账' }
const mapRow = (value: RawRow): OutsourcingRow => {
  const id = normalizeLongId(value.id)
  if (!id) throw new Error('外协记录读取：服务返回了无效编号')
  const projectId = value.projectId == null ? undefined : normalizeLongId(value.projectId)
  if (value.projectId != null && !projectId) throw new Error('外协记录读取：服务返回了无效项目编号')
  return { ...value, id, projectId }
}
export const getOutsourcingPage = async (type: OutsourcingType, pageNo = 1, pageSize = 10): Promise<PageResult> => {
  const result = await request<RawPage>({ url: `${endpoints[type]}/page`, query: { pageNo, pageSize }, businessNode: `${labels[type]}列表读取` })
  return { list: (result.list || result.records || []).map(mapRow), total: Number(result.total || 0) }
}
export const getOutsourcingDetail = async (type: OutsourcingType, id: string) => mapRow(await request<RawRow>({ url: `${endpoints[type]}/get`, query: { id }, businessNode: `${labels[type]}详情读取` }))
export const getReconciliationOrderOptions = async (projectId: string, pageNo: number, pageSize: number, orderNo?: string): Promise<PageResult> => {
  const result = await request<RawPage>({
    url: `${endpoints.reconciliation}/order-options`, query: { projectId, pageNo, pageSize, orderNo }, businessNode: '外协对账订单选项读取'
  })
  return { list: (result.list || []).map(mapRow), total: Number(result.total || 0) }
}
export const getReconciliationOrderContext = async (orderId: string): Promise<ReconciliationOrderContext> => {
  const result = await request<{ order: RawRow; receipts: OutsourcingReceiptTrace[] | null }>({
    url: `${endpoints.reconciliation}/order-context`, query: { orderId }, businessNode: '外协对账订单及收货读取'
  })
  return { order: mapRow(result.order), receipts: result.receipts }
}
export const createOutsourcing = (type: OutsourcingType, data: Record<string, unknown>) => request<string | number>({ url: `${endpoints[type]}/create`, method: 'POST', data, businessNode: `${labels[type]}创建`, preventDuplicate: true })
export const updateOutsourcing = async (type: OutsourcingType, data: Record<string, unknown>) => requireOutsourcingSuccess(await request<boolean>({ url: `${endpoints[type]}/update`, method: 'PUT', data, businessNode: `${labels[type]}更新`, preventDuplicate: true }))
export const performOutsourcingAction = async (type: OutsourcingType, action: Exclude<OutsourcingAction, 'update'>, id: string, reason: string, requestId: string) => requireOutsourcingSuccess(await request<boolean>({ url: `${endpoints[type]}/${action}`, method: action === 'delete' ? 'DELETE' : 'POST', query: { id }, data: { reason, requestId }, businessNode: `${labels[type]}${outsourcingActionLabels[action]}`, preventDuplicate: true }))

export const getProjectProduct = (projectId: string) => request<{ productName?: string; productQty: string; productUnit?: string }>({ url: '/project/outsourcing/order/project-product', query: { projectId }, businessNode: '外协项目产品读取' })
export const getVendorOptions = async () => (await getOutsourcingPage('vendor', 1, 100)).list.filter((item) => item.status === 'ACTIVE').map((item) => ({ label: item.vendorName || '名称不可用', value: item.id }))
export const getOrderOptions = async () => (await getOutsourcingPage('order', 1, 100)).list.filter((item) => item.virtualFlow === true && item.status !== 'RECONCILED' && item.status !== 'CANCELLED').map((item) => ({ label: `${item.orderNo || '单号不可用'} · ${item.projectName || '项目不可用'}`, value: item.id }))
export const getPlanOptions = async (projectId: string) => {
  const result = await request<{ list?: Array<{ id: unknown; planNo?: string }>; records?: Array<{ id: unknown; planNo?: string }> }>({ url: '/project/plan-approval/page', query: { pageNo: 1, pageSize: 100, projectId, planType: 'outsourcing', status: 'approved' }, businessNode: '外协计划选项读取' })
  return (result.list || result.records || []).map((item) => {
    const value = normalizeLongId(item.id)
    if (!value) throw new Error('外协计划选项读取：服务返回了无效编号')
    return { label: item.planNo || '计划单号不可用', value }
  })
}
