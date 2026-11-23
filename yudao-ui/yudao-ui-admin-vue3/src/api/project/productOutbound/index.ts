import request from '@/config/axios'

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/

export const normalizePositiveLong = (value: unknown) => {
  const text = typeof value === 'string' ? value.trim() : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  const normalized = text.replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}

export interface ProjectProductOutboundPageReqVO extends PageParam {
  warehouseId?: string
  outboundNo?: string
  projectId?: string
  customerName?: string
  status?: 'draft' | 'confirmed' | 'reversed' | 'delivered' | 'signed'
}

export interface ProjectProductOutboundSaveItemVO {
  id?: string
  materialId: string
  warehouseId: string
  productName: string
  specModel?: string
  unit?: string
  qty: number | string
  unitPrice?: string
  taxRate?: string
  remark?: string
}

export interface ProjectProductOutboundRespItemVO extends Omit<ProjectProductOutboundSaveItemVO, 'taxRate'> {
  outboundId: string
  warehouseCode?: string
  warehouseName?: string
  materialName?: string
  amount?: string
  taxRate?: string | null
  netUnitPrice?: string | null
  netAmount?: string | null
}

export interface ProjectProductOutboundSaveReqVO {
  id?: string
  warehouseId: string
  outboundNo: string
  projectId: string
  customerName?: string
  outboundDate: string
  vehicleNo?: string
  customData?: Record<string, unknown>
  remark?: string
  items: ProjectProductOutboundSaveItemVO[]
}

export type ProjectProductOutboundVO = Omit<ProjectProductOutboundSaveReqVO, 'id' | 'warehouseId' | 'items'> & {
  id: string
  warehouseId?: string
  projectName?: string
  warehouseCode?: string | null
  warehouseName?: string | null
  totalQty?: string
  confirmUserId?: string
  confirmUserName?: string
  confirmTime?: string
  status: 'draft' | 'confirmed' | 'reversed' | 'delivered' | 'signed'
  items: ProjectProductOutboundRespItemVO[]
  createTime: string
}

export const ProjectProductOutboundApi = {
  getOutboundPage: async (params: ProjectProductOutboundPageReqVO) => {
    return await request.get<PageResult<ProjectProductOutboundVO[]>>({
      url: '/project/product-outbound/page', params
    })
  },

  getOutbound: async (id: string, suppressBusinessError = false) => {
    return await request.get<ProjectProductOutboundVO>({
      url: '/project/product-outbound/get', params: { id }, suppressBusinessError
    })
  },

  createOutbound: async (data: ProjectProductOutboundSaveReqVO) => {
    return await request.post<string>({ url: '/project/product-outbound/create', data, suppressBusinessError: true })
  },

  updateOutbound: async (data: ProjectProductOutboundSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/product-outbound/update', data, suppressBusinessError: true })
  },

  deleteOutbound: async (id: string) => {
    return await request.delete<boolean>({ url: '/project/product-outbound/delete', params: { id } })
  },

  confirmOutbound: async (id: string) => {
    return await request.post<boolean>({ url: '/project/product-outbound/confirm', params: { id } })
  },

  reverseOutbound: async (id: string, reason: string) => {
    return await request.post<boolean>({ url: '/project/product-outbound/reverse', params: { id, reason } })
  }
}
