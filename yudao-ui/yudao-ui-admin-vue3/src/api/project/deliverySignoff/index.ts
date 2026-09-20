import request from '@/config/axios'

export interface ProjectDeliverySignoffPageReqVO extends PageParam {
  signoffNo?: string
  projectId?: string
  outboundId?: string
  status?: 'pending' | 'signed' | 'voided'
}

export interface ProjectDeliverySignoffSaveReqVO {
  id?: string
  signoffNo: string
  projectId: string
  outboundId: string
  customerName?: string
  signoffUser?: string
  signoffDate: string
  warrantyStartDate?: string
  warrantyEndDate?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectDeliverySignoffVO extends ProjectDeliverySignoffSaveReqVO {
  projectName?: string
  outboundNo?: string
  reviewRecords?: ProjectDeliverySignoffReviewRecord[]
  reviewRecordMessage?: string | null
  id: string
  status: 'pending' | 'signed' | 'voided'
}

export interface ProjectDeliverySignoffReviewRecord {
  actionName: string
  status?: string | null
  operatorUserName?: string | null
  operateTime?: string | number[] | null
  reason?: string | null
}

export const ProjectDeliverySignoffApi = {
  getSignoffPage: async (params: ProjectDeliverySignoffPageReqVO) => {
    return await request.get<PageResult<ProjectDeliverySignoffVO[]>>({
      url: '/project/delivery-signoff/page', params
    })
  },

  getSignoff: async (id: string) => {
    return await request.get<ProjectDeliverySignoffVO>({
      url: '/project/delivery-signoff/get', params: { id }
    })
  },

  createSignoff: async (data: ProjectDeliverySignoffSaveReqVO) => {
    return await request.post({ url: '/project/delivery-signoff/create', data })
  },

  updateSignoff: async (data: ProjectDeliverySignoffSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/delivery-signoff/update', data })
  },

  confirmSignoff: async (id: string, reason?: string) => {
    return await request.post<boolean>({ url: '/project/delivery-signoff/confirm', params: { id, reason } })
  },

  cancelSignoff: async (id: string, reason: string) => {
    return await request.post<boolean>({ url: '/project/delivery-signoff/cancel', params: { id, reason } })
  }
}
