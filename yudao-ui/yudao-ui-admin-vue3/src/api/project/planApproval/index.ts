import request from '@/config/axios'

export type ProjectPlanApprovalType = string
export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface ProjectPlanApprovalPageReqVO extends PageParam {
  purchaseOnly?: boolean
  excludeFullyInbound?: boolean
  planNo?: string
  projectId?: string
  planType?: ProjectPlanApprovalType
  status?: string
  applicantUserId?: string
  applicantDeptId?: string
}

export interface ProjectPlanPurchaseItem {
  ownerType?: 'PROJECT' | 'COMPANY'
  specModel?: string
  projectId?: string
  projectName?: string
  id?: string
  materialId?: string | null
  materialName?: string
  manualMaterial?: boolean
  unit?: string
  qty: string
  unitPrice?: string | null
}

export interface ProjectPlanApprovalVO {
  purchaseItems?: ProjectPlanPurchaseItem[]
  purchaseOwnershipLabel?: string
  availableActions?: ProjectApplicationAction[]
  projectName?: string
  applicantUserName?: string
  applicantDeptName?: string
  id: string
  planNo: string
  projectId?: string
  sourceId?: string
  planType: string
  supplier?: string
  amount?: string
  amountText?: string
  taxRate?: string | null
  netAmount?: string | null
  effectiveAmount?: string | null
  budget?: string
  budgetText?: string
  budgetTaxRate?: string | null
  netBudget?: string | null
  effectiveBudget?: string | null
  status: string
  processInstanceId?: string
  applicantUserId: string
  applicantDeptId?: string
  submitTime?: string
  approveTime?: string
  content?: string
  reason?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
  createTime: string
}

export interface ProjectPlanApprovalSaveReqVO {
  purchaseItems?: ProjectPlanPurchaseItem[]
  id?: string
  planNo?: string
  projectId?: string
  sourceId?: string
  planType: ProjectPlanApprovalType
  supplier?: string
  amount?: string
  taxRate?: string
  budget?: string
  budgetTaxRate?: string
  content?: string
  reason?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectPlanApprovalSubmitReqVO {
  id: string
  startUserSelectAssignees?: Record<string, number[]>
}

export const ProjectPlanApprovalApi = {
  isGeneralProcessConfigured: () => request.get<boolean>({ url: '/project/plan-approval/general-process-configured' }),
  savePurchasePricing: (data: { taskId: string; items: {
    id: string
    unitPrice: string
    materialName?: string
    specModel?: string
    unit?: string
  }[] }) =>
    request.put<boolean>({ url: '/project/plan-approval/purchase-pricing', data }),

  getPlanPage: async (params: ProjectPlanApprovalPageReqVO) => {
    return await request.get<PageResult<ProjectPlanApprovalVO[]>>({
      url: '/project/plan-approval/page',
      params
    })
  },

  getPlan: async (id: string, suppressBusinessError = false) => {
    return await request.get<ProjectPlanApprovalVO>({
      url: '/project/plan-approval/get',
      params: { id },
      suppressBusinessError
    })
  },

  createPlan: async (data: ProjectPlanApprovalSaveReqVO) => {
    return await request.post<string | number>({ url: '/project/plan-approval/create', data })
  },

  updatePlan: async (data: ProjectPlanApprovalSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/plan-approval/update', data })
  },

  submitPlan: async (data: ProjectPlanApprovalSubmitReqVO) => {
    return await request.post<boolean>({ url: '/project/plan-approval/submit', data })
  },

  deletePlan: async (id: string) => {
    return await request.delete<boolean>({ url: '/project/plan-approval/delete', params: { id } })
  },

  withdrawPlan: async (id: string, reason: string) => {
    return await request.post<boolean>({
      url: '/project/plan-approval/withdraw',
      params: { id, reason }
    })
  }
}
