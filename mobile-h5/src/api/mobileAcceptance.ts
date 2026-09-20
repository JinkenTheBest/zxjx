import { request } from '@/utils/request'

export interface PageParams {
  pageNo: number
  pageSize: number
}

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export interface AcceptanceCapacity {
  projectName?: string
  projectId: string
  productQty: string
  acceptedQty: string
  remainingQty: string
  acceptanceStatus: 'pending' | 'partial' | 'completed'
}

export interface AcceptanceInboundCapacity {
  projectName?: string
  acceptanceRecordId: string
  acceptanceNo: string
  acceptanceType: 'initial' | 'reinspection'
  acceptanceDate?: string
  status?: string
  result?: string
  qualifiedQty: string
  inboundQty: string
  availableQty: string
}

export interface AcceptanceRecordQuery extends PageParams {
  projectId?: string
  processTaskId?: string
  status?: string
  result?: string
}

export interface AcceptanceRecord {
  projectName?: string
  id: string
  acceptanceNo: string
  projectId: string
  processTaskId?: string
  processName?: string
  batchQty: string
  acceptanceType: 'initial' | 'reinspection'
  sourceAcceptanceId?: string
  sourceAcceptanceNo?: string
  reworkId?: string
  reworkNo?: string
  status: string
  result: 'qualified' | 'unqualified' | 'mixed'
  acceptanceDate?: string
  inspectorUserId?: string
  inspectorUserName?: string
  qualifiedQty: string
  unqualifiedQty: string
  attachmentUrls?: string[]
  remark?: string
}

export interface AcceptanceBatchReq {
  acceptanceNo: string
  projectId: string
  batchQty: string
  acceptanceType: 'initial' | 'reinspection'
  sourceAcceptanceId?: string
  reworkId?: string
  acceptanceDate?: string
  qualifiedQty: string
  unqualifiedQty: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
  reworkNo?: string
  reworkReason?: string
  reworkRequirement?: string
}

export interface AcceptanceApplicationQuery extends PageParams {
  acceptanceNo?: string
  projectId?: string
  processTaskId?: string
  status?: string
  result?: string
}

export interface AcceptanceApplicationCreateReq {
  projectId: string
  requestId?: string
  batchQty: string
  sourceAcceptanceId?: string
  reworkId?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export type AcceptanceDecimal = string

export interface AcceptanceApplication {
  projectName?: string
  id: string
  requestId?: string
  acceptanceNo?: string
  roundNo?: number
  projectId?: string
  processTaskId?: string
  processName?: string
  acceptanceType?: 'initial' | 'reinspection'
  sourceAcceptanceId?: string
  sourceAcceptanceNo?: string
  reworkId?: string
  reworkNo?: string
  acceptanceRecordId?: string
  acceptanceRecordNo?: string
  applicantUserId?: string
  applicantUserName?: string
  applyTime?: string
  inspectorUserId?: string
  inspectorUserName?: string
  inspectTime?: string
  status: string
  result?: string
  batchQty: AcceptanceDecimal
  qualifiedQty?: AcceptanceDecimal
  unqualifiedQty?: AcceptanceDecimal
  problemDesc?: string
  fullRework?: boolean
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProductInboundItemReq {
  acceptanceRecordId: string
  materialId: string
  productName: string
  specModel?: string
  unit?: string
  qty: string
  unitPrice?: string
  remark?: string
}

export interface ProductInboundReq {
  inboundNo: string
  projectId: string
  deliveryUnit?: string
  inboundDate: string
  warehouseCode?: string
  warehouseName?: string
  remark?: string
  customData?: Record<string, unknown>
  items: ProductInboundItemReq[]
}

export interface ProductInbound extends Omit<ProductInboundReq, 'items'> {
  projectName?: string
  id: string
  status: 'draft' | 'confirmed' | 'reversed'
  confirmUserId?: string
  confirmUserName?: string
  confirmTime?: string
  items: Array<ProductInboundItemReq & { id?: string; inboundId?: string; materialName?: string; acceptanceNo?: string }>
  createTime?: string
}

export const getAcceptanceCapacity = (projectId: string) => {
  return request.get<AcceptanceCapacity>({
    url: '/project/mobile/acceptance-record/capacity',
    params: { projectId }
  })
}

export const getAcceptanceInboundCapacity = (projectId: string) => {
  return request.get<AcceptanceInboundCapacity[]>({
    url: '/project/mobile/acceptance-record/inbound-capacity',
    params: { projectId }
  })
}

export const getAcceptanceRecordPage = (params: AcceptanceRecordQuery) => {
  return request.get<PageResult<AcceptanceRecord>>({
    url: '/project/mobile/acceptance-record/page',
    params
  })
}

export const getAcceptanceRecord = (id: string) => {
  return request.get<AcceptanceRecord>({
    url: '/project/mobile/acceptance-record/get',
    params: { id }
  })
}

export const getAcceptanceApplicationPage = (params: AcceptanceApplicationQuery) => {
  return request.get<PageResult<AcceptanceApplication>>({
      url: '/project/acceptance-application/my-page',
    params
  })
}

export const createAcceptanceApplication = (data: AcceptanceApplicationCreateReq) => {
  return request.post<string>({
    url: '/project/acceptance-application/create',
    data
  })
}

export const submitAcceptanceApplication = (id: string) => {
  return request.post<boolean>({
    url: '/project/acceptance-application/submit',
    data: { id }
  })
}

export const uploadAcceptanceAttachment = (file: File, onProgress?: (progress: number) => void) => {
  return request.upload<string>({
    url: '/infra/file/upload',
    file,
    directory: 'project/acceptance-application',
    onProgress
  })
}

export const createProductInbound = (data: ProductInboundReq) => {
  return request.post<string>({
    url: '/project/mobile/product-inbound/create',
    data
  })
}

export const getProductInbound = (id: string) => {
  return request.get<ProductInbound>({
    url: '/project/mobile/product-inbound/get',
    params: { id }
  })
}

export const confirmProductInbound = (id: string) => {
  return request.post<boolean>({
    url: '/project/mobile/product-inbound/confirm',
    params: { id }
  })
}
