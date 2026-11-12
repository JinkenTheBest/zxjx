import request from '@/config/axios'

export interface ProjectContractPageReqVO extends PageParam {
  contractNo?: string
  customerId?: string
  status?: 'active' | 'voided'
}

export interface ProjectContractSaveReqVO {
  contractNo: string
  customerId?: string | null
  attachmentUrls?: string[]
  remark?: string
  customData?: Record<string, unknown>
}

export interface ProjectContractVO extends ProjectContractSaveReqVO {
  id: string
  customerName?: string
  status: 'active' | 'voided'
  projectIds: string[]
  projectNames?: Record<string, string>
  readonly contractAmount?: string | number
  createTime: string
  updateTime: string
}

export interface ProjectContractBindReqVO {
  contractId: string
  projectId: string
}

export interface ProjectContractTransferReqVO {
  projectId: string
  targetContractId: string
  reason: string
}

export const ProjectContractApi = {
  getContractPage: async (params: ProjectContractPageReqVO) => {
    return await request.get({ url: '/project/contract/page', params })
  },

  getContract: async (id: string) => {
    return await request.get({ url: '/project/contract/get', params: { id } })
  },

  createContract: async (data: ProjectContractSaveReqVO) => {
    return await request.post({ url: '/project/contract/create', data })
  },

  updateContract: async (id: string, data: ProjectContractSaveReqVO) => {
    return await request.put({ url: '/project/contract/update', params: { id }, data })
  },

  voidContract: async (id: string) => {
    return await request.put({ url: '/project/contract/void', params: { id } })
  },

  bindContract: async (data: ProjectContractBindReqVO) => {
    return await request.put({ url: '/project/contract/bind', data })
  },

  unbindContract: async (projectId: string, reason: string) => {
    return await request.put({
      url: '/project/contract/unbind',
      params: { projectId, reason }
    })
  },

  transferContract: async (data: ProjectContractTransferReqVO) => {
    return await request.put({ url: '/project/contract/transfer', data })
  }
}
