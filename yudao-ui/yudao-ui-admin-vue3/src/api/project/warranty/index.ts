import request from '@/config/axios'

export type ProjectWarrantyStatus = 'NOT_STARTED' | 'ACTIVE' | 'EXPIRED'
export type ProjectWarrantyAfterSaleStatus = 'NONE' | 'OPEN' | 'PROCESSING' | 'RESOLVED' | 'CLOSED'

export interface ProjectWarrantyPageReqVO extends PageParam {
  projectId?: string
  signoffId?: string
  warrantyStatus?: ProjectWarrantyStatus
  afterSaleStatus?: ProjectWarrantyAfterSaleStatus
}

export interface ProjectWarrantyVO {
  projectName?: string
  signoffNo?: string
  responsibleUserName?: string
  id: string
  signoffId: string
  projectId: string
  warrantyStartDate: string
  warrantyEndDate: string
  warrantyStatus: ProjectWarrantyStatus
  afterSaleStatus: ProjectWarrantyAfterSaleStatus
  responsibleUserId?: string
  problem?: string
  attachmentRefs: string[]
  handlingRecords: Array<Record<string, unknown>>
  history: Array<Record<string, unknown>>
  version: number
}

export interface ProjectWarrantyCreateReqVO {
  signoffId: string
}

export interface ProjectWarrantyActionReqVO {
  warrantyId: string
  responsibleUserId?: string
  content?: string
  attachmentRefs?: string[]
}

export const ProjectWarrantyApi = {
  getWarrantyPage: async (params: ProjectWarrantyPageReqVO) => {
    return await request.get<PageResult<ProjectWarrantyVO[]>>({
      url: '/project/warranty/page', params
    })
  },

  getWarranty: async (id: string) => {
    return await request.get<ProjectWarrantyVO>({
      url: '/project/warranty/get', params: { id }
    })
  },

  createWarranty: async (data: ProjectWarrantyCreateReqVO) => {
    return await request.post<string>({ url: '/project/warranty/create', data })
  },

  openCase: async (data: ProjectWarrantyActionReqVO) => {
    return await request.post<boolean>({ url: '/project/warranty/open-case', data })
  },

  startHandling: async (data: ProjectWarrantyActionReqVO) => {
    return await request.post<boolean>({ url: '/project/warranty/start-handling', data })
  },

  resolve: async (data: ProjectWarrantyActionReqVO) => {
    return await request.post<boolean>({ url: '/project/warranty/resolve', data })
  },

  close: async (data: ProjectWarrantyActionReqVO) => {
    return await request.post<boolean>({ url: '/project/warranty/close', data })
  }
}
