import request from '@/config/axios'

export interface ProjectBasePageReqVO extends PageParam {
  projectType?: 'REPAIR' | 'PROCESS'
  id?: string
  keyword?: string
  projectCode?: string
  projectName?: string
  customerName?: string
  contractId?: string
  ownerUserId?: string
  ownerDeptId?: string
  status?: string
}

export interface ProjectOptionVO {
  projectType?: 'REPAIR' | 'PROCESS'
  id: string
  projectCode: string
  projectName: string
}

export interface ProjectBaseSaveReqVO {
  id?: string
  projectName: string
  projectType: 'REPAIR' | 'PROCESS'
  customerId: string
  productName?: string
  specModel?: string
  productQty: string
  productUnit?: string
  status: 'opened'
  contractAmount?: string
  taxRate?: string
  startDate?: string
  returnToFactoryDate?: string | null
  planFinishDate?: string
  customData?: Record<string, unknown>
  remark?: string
}

export type ProjectBaseCreateReqVO = Omit<ProjectBaseSaveReqVO, 'id'>
export type ProjectBaseUpdateReqVO = Omit<ProjectBaseSaveReqVO, 'projectType' | 'productQty'> & {
  id: string
  projectType?: ProjectBaseSaveReqVO['projectType']
  productQty?: ProjectBaseSaveReqVO['productQty']
}

export interface ProjectBaseVO {
  processQuantityLocked?: boolean
  ownerUserName?: string
  ownerDeptName?: string
  contractNo?: string
  id: string
  projectCode: string
  projectName: string
  projectType?: 'REPAIR' | 'PROCESS'
  customerName?: string
  customerId?: string
  productName?: string
  specModel?: string
  productQty: string
  productUnit?: string
  contractId?: string
  ownerUserId?: string
  ownerDeptId?: string
  status: string
  contractAmount?: string
  contractAmountText?: string | null
  taxRate?: string
  netAmount?: string | null
  effectiveContractAmount?: string | null
  totalCostAmount?: string
  profitAmount?: string
  profitRate?: string | number | null
  progressPercent?: string
  acceptedQualifiedQty?: string
  acceptanceProgressPercent?: string
  totalWorkHours?: string
  startDate?: string
  returnToFactoryDate?: string | null
  planFinishDate?: string
  finishDate?: string
  customData?: Record<string, unknown>
  aiResult?: Record<string, unknown>
  remark?: string
  createTime: string
}

export const ProjectBaseApi = {
  createProject: async (data: ProjectBaseCreateReqVO) => {
    return await request.post<string>({
      url: '/project/base/create',
      data,
      suppressBusinessError: true
    })
  },

  updateProject: async (data: ProjectBaseUpdateReqVO) => {
    return await request.put<boolean>({ url: '/project/base/update', data })
  },

  getProjectPage: async (params: ProjectBasePageReqVO) => {
    return await request.get<PageResult<ProjectBaseVO[]>>({ url: '/project/base/page', params })
  },

  getTenantProjectOptionPage: async (params: ProjectBasePageReqVO) => {
    return await request.get<PageResult<ProjectOptionVO[]>>({
      url: '/project/mobile/project-option/page',
      params
    })
  },

  getProject: async (id: string, suppressBusinessError = false) => {
    return await request.get<ProjectBaseVO>({ url: '/project/base/get', params: { id }, suppressBusinessError })
  }
}
