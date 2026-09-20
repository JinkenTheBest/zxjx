import request from '@/config/axios'

export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface ProjectMaterialRequisitionPageReqVO extends PageParam {
  requisitionNo?: string
  projectId?: string
  applicantUserId?: string
  applicantDeptId?: string
  approvalStatus?: string
  aiRiskLevel?: string
}

export interface ProjectMaterialRequisitionItemSaveReqVO {
  id?: string
  materialId: string
  qty: string
  unitPrice?: string
  remark?: string
}

export interface ProjectMaterialRequisitionSaveReqVO {
  id?: string
  requisitionNo: string
  projectId: string
  planApprovalId?: string
  applicantUserId: string
  applicantDeptId: string
  reason?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
  items: ProjectMaterialRequisitionItemSaveReqVO[]
}

export interface ProjectMaterialRequisitionSubmitReqVO {
  id: string
  startUserSelectAssignees?: Record<string, string[]>
}

export interface ProjectMaterialRequisitionUpdateReqVO
  extends ProjectMaterialRequisitionSaveReqVO {
  id: string
}

export interface ProjectMaterialRequisitionChangeReqVO
  extends ProjectMaterialRequisitionSaveReqVO {
  id: string
  startUserSelectAssignees?: Record<string, string[]>
}

export interface ProjectMaterialRequisitionItemVO
  extends ProjectMaterialRequisitionItemSaveReqVO {
  id: string
  materialName?: string
  requisitionId: string
  amount?: string
}

export interface ProjectMaterialRequisitionVO
  extends Omit<ProjectMaterialRequisitionSaveReqVO, 'items'> {
  availableActions?: ProjectApplicationAction[]
  projectName?: string
  applicantUserName?: string
  applicantDeptName?: string
  planApprovalNo?: string
  itemCount?: number
  id: string
  rootApplyId?: string
  parentApplyId?: string
  versionNo?: number
  latestFlag?: boolean
  processInstanceId?: string
  approvalStatus: string
  items?: ProjectMaterialRequisitionItemVO[]
  createTime: string
}

export const ProjectMaterialRequisitionApi = {
  getRequisitionPage: async (params: ProjectMaterialRequisitionPageReqVO) => {
    return await request.get<PageResult<ProjectMaterialRequisitionVO[]>>({
      url: '/project/material-requisition/page',
      params
    })
  },

  getRequisition: async (id: string) => {
    return await request.get<ProjectMaterialRequisitionVO>({
      url: '/project/material-requisition/get',
      params: { id }
    })
  },

  getVersionChain: async (id: string) => {
    return await request.get<ProjectMaterialRequisitionVO[]>({
      url: '/project/material-requisition/version-chain',
      params: { id }
    })
  },

  createRequisition: async (data: ProjectMaterialRequisitionSaveReqVO) => {
    return await request.post<string>({ url: '/project/material-requisition/create', data })
  },

  updateRequisition: async (data: ProjectMaterialRequisitionUpdateReqVO) => {
    return await request.put<boolean>({ url: '/project/material-requisition/update', data })
  },

  deleteRequisition: async (id: string) => {
    return await request.delete<boolean>({
      url: '/project/material-requisition/delete',
      params: { id }
    })
  },

  submitRequisition: async (data: ProjectMaterialRequisitionSubmitReqVO) => {
    return await request.post<boolean>({ url: '/project/material-requisition/submit', data })
  },

  withdrawRequisition: async (id: string, reason: string) => {
    return await request.post<boolean>({
      url: '/project/material-requisition/withdraw',
      params: { id, reason }
    })
  },

  changeRequisition: async (data: ProjectMaterialRequisitionChangeReqVO) => {
    return await request.post<string>({ url: '/project/material-requisition/change', data })
  }
}
