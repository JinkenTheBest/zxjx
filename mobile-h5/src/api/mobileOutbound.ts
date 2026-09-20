import { request } from '@/utils/request'
import type { LongId } from '@/api/mobileReport'

export interface PageParams {
  pageNo: number
  pageSize: number
}

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export interface ProductOutboundQuery extends PageParams {
  outboundNo?: string
  projectId?: LongId
  customerName?: string
  status?: string
}

export interface ProductOutboundItem {
  id?: LongId
  outboundId?: LongId
  materialId: LongId
  materialName?: string
  productName: string
  specModel?: string
  unit?: string
  qty: string
  unitPrice?: string
  amount?: string
  remark?: string
}

export interface ProductOutbound {
  projectName?: string
  id: LongId
  outboundNo: string
  projectId: LongId
  customerName?: string
  outboundDate: string
  vehicleNo?: string
  warehouseCode?: string
  warehouseName?: string
  status: string
  confirmUserId?: LongId
  confirmUserName?: string
  confirmTime?: string
  customData?: Record<string, unknown>
  remark?: string
  items?: ProductOutboundItem[]
  createTime?: string
}

export interface ProductOutboundSaveReq {
  id?: LongId
  outboundNo: string
  projectId: LongId
  customerName?: string
  outboundDate: string
  vehicleNo?: string
  warehouseCode?: string
  warehouseName?: string
  customData?: Record<string, unknown>
  remark?: string
  items: ProductOutboundItem[]
}

export interface DeliverySignoffQuery extends PageParams {
  signoffNo?: string
  projectId?: LongId
  outboundId?: LongId
  status?: string
}

export type DeliverySignoffStatus = 'pending' | 'signed' | 'voided'

export interface DeliverySignoffReviewRecord {
  actionName: string
  status?: string | null
  operatorUserName?: string | null
  operateTime?: string | null
  reason?: string | null
}

export interface DeliverySignoff {
  projectName?: string
  id: LongId
  signoffNo: string
  projectId: LongId
  outboundId: LongId
  outboundNo?: string
  reviewRecords?: DeliverySignoffReviewRecord[]
  reviewRecordMessage?: string | null
  customerName?: string
  signoffUser?: string
  signoffDate: string
  status: DeliverySignoffStatus
  warrantyStartDate?: string
  warrantyEndDate?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface DeliverySignoffReq {
  signoffNo: string
  projectId: LongId
  outboundId: LongId
  customerName?: string
  signoffUser?: string
  signoffDate: string
  warrantyStartDate?: string
  warrantyEndDate?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface DeliverySignoffUpdateReq extends DeliverySignoffReq {
  id: LongId
}

export const getProductOutboundPage = (params: ProductOutboundQuery) => {
  return request.get<PageResult<ProductOutbound>>({
    url: '/project/product-outbound/page',
    params
  })
}

export const getProductOutbound = (id: LongId) => {
  return request.get<ProductOutbound>({
    url: '/project/product-outbound/get',
    params: { id }
  })
}

export const createProductOutbound = (data: ProductOutboundSaveReq) => {
  return request.post<LongId>({
    url: '/project/product-outbound/create',
    data
  })
}

export const updateProductOutbound = (data: ProductOutboundSaveReq & { id: LongId }) => {
  return request.put<boolean>({
    url: '/project/product-outbound/update',
    data
  })
}

export const confirmProductOutbound = (id: LongId) => {
  return request.post<boolean>({
    url: '/project/product-outbound/confirm',
    params: { id }
  })
}

export const reverseProductOutbound = (id: LongId, reason: string) => {
  return request.post<boolean>({
    url: '/project/product-outbound/reverse',
    params: { id, reason }
  })
}

export const getDeliverySignoffPage = (params: DeliverySignoffQuery) => {
  return request.get<PageResult<DeliverySignoff>>({
    url: '/project/delivery-signoff/page',
    params
  })
}

export const getDeliverySignoff = (id: LongId) => {
  return request.get<DeliverySignoff>({
    url: '/project/delivery-signoff/get',
    params: { id }
  })
}

export const createDeliverySignoff = (data: DeliverySignoffReq) => {
  return request.post<LongId>({
    url: '/project/delivery-signoff/create',
    data
  })
}

export const updateDeliverySignoff = (data: DeliverySignoffUpdateReq) => {
  return request.put<boolean>({
    url: '/project/delivery-signoff/update',
    data
  })
}

export const confirmDeliverySignoff = (id: LongId, reason?: string) => {
  return request.post<boolean>({
    url: '/project/delivery-signoff/confirm',
    params: { id, ...(reason?.trim() ? { reason: reason.trim() } : {}) }
  })
}

export const cancelDeliverySignoff = (id: LongId, reason: string) => {
  return request.post<boolean>({
    url: '/project/delivery-signoff/cancel',
    params: { id, reason: reason.trim() }
  })
}

export const uploadDeliverySignoffAttachment = (file: File, onProgress?: (progress: number) => void) => {
  return request.upload<string>({
    url: '/infra/file/upload',
    file,
    directory: 'project/delivery-signoff',
    onProgress
  })
}
