import request from '@/config/axios'

export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface ProjectCostApplyPageReqVO extends PageParam {
  applyNo?: string
  projectId?: string
  applicantUserId?: string
  applicantDeptId?: string
  costType?: string
  approvalStatus?: string
  aiRiskLevel?: string
}

export interface ProjectCostApplySaveReqVO {
  id?: string
  applyNo: string
  projectId: string
  planApprovalId?: string
  applicantUserId: string
  applicantDeptId: string
  costType: string
  amount: string
  taxRate?: string
  occurDate: string
  description?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
}

export interface ProjectCostApplyChangeReqVO extends ProjectCostApplySaveReqVO {
  id: string
  startUserSelectAssignees?: Record<string, string[]>
}

export interface ProjectApplicationSubmitReqVO {
  id: string
  startUserSelectAssignees?: Record<string, string[]>
}

export interface ProjectCostApplyVO extends ProjectCostApplySaveReqVO {
  netAmount?: string | null
  effectiveAmount?: string | null
  availableActions?: ProjectApplicationAction[]
  projectName?: string
  applicantUserName?: string
  applicantDeptName?: string
  planApprovalNo?: string
  id: string
  rootApplyId?: string
  parentApplyId?: string
  versionNo?: number
  latestFlag?: boolean
  processInstanceId?: string
  approvalStatus: string
  createTime: string
}

export const ProjectCostApplyApi = {
  getCostApplyPage: async (params: ProjectCostApplyPageReqVO) => {
    return await request.get<PageResult<ProjectCostApplyVO[]>>({ url: '/project/cost-apply/page', params })
  },

  getCostApply: async (id: string, suppressBusinessError = false) => {
    return await request.get<ProjectCostApplyVO>({ url: '/project/cost-apply/get', params: { id }, suppressBusinessError })
  },

  getCostApplyVersionChain: async (id: string) => {
    return await request.get<ProjectCostApplyVO[]>({
      url: '/project/cost-apply/version-chain', params: { id }
    })
  },

  createCostApply: async (data: ProjectCostApplySaveReqVO) => {
    return await request.post<string>({ url: '/project/cost-apply/create', data })
  },

  updateCostApply: async (data: ProjectCostApplySaveReqVO) => {
    return await request.put<boolean>({ url: '/project/cost-apply/update', data })
  },

  deleteCostApply: async (id: string) => {
    return await request.delete<boolean>({ url: '/project/cost-apply/delete', params: { id } })
  },

  submitCostApply: async (data: ProjectApplicationSubmitReqVO) => {
    return await request.post<boolean>({ url: '/project/cost-apply/submit', data, suppressBusinessError: true })
  },

  withdrawCostApply: async (id: string, reason: string) => {
    return await request.post<boolean>({ url: '/project/cost-apply/withdraw', params: { id, reason } })
  },

  changeCostApply: async (data: ProjectCostApplyChangeReqVO) => {
    return await request.post<string>({ url: '/project/cost-apply/change', data })
  }
}
