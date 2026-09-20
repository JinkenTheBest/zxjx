import request from '@/config/axios'

export interface ProjectProductInboundPageReqVO extends PageParam {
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
  materialName?: string
  productName: string
  specModel?: string
  unit?: string
  qty: string
  unitPrice?: string
  amount?: string
  remark?: string
}

export interface ProjectProductInboundSaveReqVO {
  id?: string
  inboundNo: string
  projectId: string
  deliveryUnit?: string
  inboundDate: string
  warehouseCode?: string
  warehouseName?: string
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

export interface ProjectUnifiedInboundVO extends ProjectProductInboundVO {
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
    return await request.get<ProjectProductInboundVO>({ url: '/project/product-inbound/get', params: { id } })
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
