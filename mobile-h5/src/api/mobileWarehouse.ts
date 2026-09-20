import { request } from '@/utils/request'
import type { PageResult } from '@/api/mobileReport'
import type {
  ProductInbound,
  ProductInboundReq,
  AcceptanceInboundCapacity
} from '@/api/mobileAcceptance'

export interface Material {
  id?: string
  materialCode: string
  materialName: string
  specModel?: string
  unit: string
  safeStock?: string
  maxStock?: string
  currentStock?: string
  availableStock?: string
  referencePrice?: string
  warningLevel?: string
  status: number
  customData?: Record<string, unknown>
}
export interface StockLedger {
  quantityScope?: 'material' | 'warehouse' | null
  totalBeforeQty?: string | number | null
  totalAfterQty?: string | number | null
  totalBeforeAvailableQty?: string | number | null
  totalAfterAvailableQty?: string | number | null
  scopeChanges?: string | null
  creator?: string | null
  operatorName?: string | null
  beforeAvailableQty?: string | number | null
  afterAvailableQty?: string | number | null
  id: string
  materialId: string
  materialName?: string
  projectId?: string
  projectName?: string
  bizType: string
  bizId: string
  bizNo?: string
  bizDescription?: string
  changeQty: string
  beforeQty: string
  afterQty: string
  unitPrice?: string
  amount?: string
  reverseFlag: boolean
  reverseSourceId?: string
  createTime: string
}
export type InboundSave = ProductInboundReq & { id?: string }
export const materialPage = (params: object) =>
  request.get<PageResult<Material>>({ url: '/project/material/page', params })
export const materialGet = (id: string) =>
  request.get<Material>({ url: '/project/material/get', params: { id } })
export const materialCreate = (data: Material) =>
  request.post<string>({ url: '/project/material/create', data })
export const materialUpdate = (data: Material) =>
  request.put<boolean>({ url: '/project/material/update', data })
export const materialDelete = (id: string, reason: string) =>
  request.delete<boolean>({ url: '/project/material/delete', params: { id, reason } })
export const inboundPage = (params: object) =>
  request.get<PageResult<ProductInbound>>({ url: '/project/product-inbound/page', params })
export const inboundGet = (id: string) =>
  request.get<ProductInbound>({ url: '/project/product-inbound/get', params: { id } })
export const inboundCreate = (data: InboundSave) =>
  request.post<string>({ url: '/project/product-inbound/create', data })
export const inboundUpdate = (data: InboundSave) =>
  request.put<boolean>({ url: '/project/product-inbound/update', data })
export const inboundDelete = (id: string) =>
  request.delete<boolean>({ url: '/project/product-inbound/delete', params: { id } })
export const inboundConfirm = (id: string) =>
  request.post<boolean>({ url: '/project/product-inbound/confirm', params: { id } })
export const inboundReverse = (id: string, reason: string) =>
  request.post<boolean>({ url: '/project/product-inbound/reverse', params: { id, reason } })
export const inboundCapacity = (projectId: string) =>
  request.get<AcceptanceInboundCapacity[]>({
    url: '/project/mobile/acceptance-record/inbound-capacity',
    params: { projectId }
  })
export const stockLedgerPage = (params: object) =>
  request.get<PageResult<StockLedger>>({ url: '/project/stock-ledger/page', params })
export const inboundStatus: Record<string, string> = {
  draft: '草稿',
  confirmed: '已确认',
  reversed: '已冲销'
}
export const stockBusinessTypes: Record<string, string> = {
  MATERIAL_RECONCILIATION: '历史库存补正',
  MATERIAL_INITIAL: '档案期初库存',
  MATERIAL_ADJUSTMENT: '档案库存调整',
  PRODUCT_INBOUND: '成品入库',
  PRODUCT_OUTBOUND: '成品出库',
  MATERIAL_REQUISITION: '领料出库',
  OUTSOURCING_ISSUE: '外协发料',
  OUTSOURCING_RECEIPT: '外协收货',
  OUTSOURCING_RECONCILIATION: '外协对账'
}
