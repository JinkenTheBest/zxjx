import request from '@/config/axios'
import { normalizeWarehouseId } from '@/api/project/warehouse'

export interface ProjectProductInboundPageReqVO extends PageParam {
  warehouseId?: string
  inboundNo?: string
  projectId?: string
  deliveryUnit?: string
  status?: string
}

export interface ProjectProductInboundItemVO {
  id?: string
  inboundId?: string
  acceptanceRecordId: string
  acceptanceNo?: string
  materialId: string
  warehouseId: string
  warehouseCode?: string
  warehouseName?: string
  materialName?: string
  productName: string
  specModel?: string
  unit?: string
  qty: string
  unitPrice?: string
  amount?: string
  taxRate?: string | null
  netUnitPrice?: string | null
  netAmount?: string | null
  referencePriceSelected?: boolean
  remark?: string
}

export interface ProjectProductInboundSaveReqVO {
  warehouseId: string
  id?: string
  inboundNo: string
  projectId: string
  deliveryUnit?: string
  inboundDate: string
  customData?: Record<string, unknown>
  remark?: string
  items: ProjectProductInboundItemVO[]
}

export interface ProjectProductInboundVO extends ProjectProductInboundSaveReqVO {
  projectName?: string
  id: string
  status: 'draft' | 'confirmed' | 'reversed'
  confirmUserId?: string
  confirmUserName?: string
  confirmTime?: string
  createTime: string
}

export interface ProjectProductInboundDetailItemVO extends ProjectProductInboundItemVO {
  batchId?: string | null
  batchSpecModel?: string | null
  originalUnitPrice?: string | null
  effectiveUnitPrice?: string | null
  priceVersion?: number | null
}

export interface ProjectProductInboundDetailVO extends ProjectProductInboundVO {
  batchStatus: 'NOT_CONFIRMED' | 'NO_BATCH_RECORD' | 'RECORDED'
  items: ProjectProductInboundDetailItemVO[]
}

const validateDetailBatch = (data: ProjectProductInboundDetailVO) => {
  const node = '验收入库详情查询失败'
  if (!data || !Array.isArray(data.items)) throw new Error(`${node}：返回明细无效`)
  if (!['NOT_CONFIRMED', 'NO_BATCH_RECORD', 'RECORDED'].includes(data.batchStatus)) throw new Error(`${node}：批次状态无效`)
  if (!['draft', 'confirmed', 'reversed'].includes(data.status)) throw new Error(`${node}：原单状态无效`)
  if ((data.status === 'draft') !== (data.batchStatus === 'NOT_CONFIRMED')) throw new Error(`${node}：原单与批次状态不一致`)
  if (data.batchStatus === 'RECORDED' && !data.items.length) throw new Error(`${node}：批次明细不完整`)
  for (const item of data.items) {
    if (!item || typeof item !== 'object' || Array.isArray(item)) throw new Error(`${node}：批次明细无效`)
    if ([item.specModel, item.batchSpecModel].some(value => value != null && typeof value !== 'string')) throw new Error(`${node}：规格格式无效`)
    if (data.batchStatus !== 'RECORDED') {
      if ([item.batchId, item.batchSpecModel, item.originalUnitPrice, item.effectiveUnitPrice, item.priceVersion].some(value => value != null)) throw new Error(`${node}：无批次状态不应包含批次事实`)
      continue
    }
    if (typeof item.batchId !== 'string' || !normalizeWarehouseId(item.batchId)) throw new Error(`${node}：批次标识无效`)
    if ([item.originalUnitPrice, item.effectiveUnitPrice].some(value => typeof value !== 'string' || !/^\d{1,16}(?:\.\d{1,8})?$/.test(value))) throw new Error(`${node}：批次价格格式无效`)
    if (typeof item.priceVersion !== 'number' || !Number.isInteger(item.priceVersion) || item.priceVersion < 0 || item.priceVersion > 2147483647) throw new Error(`${node}：批次价格版本无效`)
  }
}

export interface ProjectUnifiedInboundVO extends Omit<ProjectProductInboundVO, 'projectId'> {
  ownerType?: 'PROJECT' | 'COMPANY'
  projectId: string | null
  inboundType: 'acceptance' | 'purchase'
  planNo?: string
}

export const getUnifiedInboundPage = (params: ProjectProductInboundPageReqVO) =>
  request.get<PageResult<ProjectUnifiedInboundVO[]>>({ url: '/project/inbound/page', params })

export const ProjectProductInboundApi = {
  getInboundPage: async (params: ProjectProductInboundPageReqVO) => {
    return await request.get<PageResult<ProjectProductInboundVO[]>>({ url: '/project/product-inbound/page', params })
  },

  getInbound: async (id: string) => {
    const data = await request.get<ProjectProductInboundDetailVO>({ url: '/project/product-inbound/get', params: { id } })
    validateDetailBatch(data)
    return data
  },

  createInbound: async (data: ProjectProductInboundSaveReqVO) => {
    return await request.post<string>({ url: '/project/product-inbound/create', data })
  },

  updateInbound: async (data: ProjectProductInboundSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/product-inbound/update', data })
  },

  deleteInbound: async (id: string) => {
    return await request.delete<boolean>({ url: '/project/product-inbound/delete', params: { id } })
  },

  confirmInbound: async (id: string) => {
    return await request.post<boolean>({ url: '/project/product-inbound/confirm', params: { id } })
  },

  reverseInbound: async (id: string, reason: string) => {
    return await request.post<boolean>({
      url: '/project/product-inbound/reverse',
      params: { id, reason }
    })
  }
}

