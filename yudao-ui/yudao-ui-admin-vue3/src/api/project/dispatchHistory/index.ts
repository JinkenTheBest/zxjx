import request from '@/config/axios'

export interface ProjectDispatchHistoryPageReqVO extends PageParam {
  projectId?: string
  processTaskId?: string
  actionType?: string
}

export interface ProjectDispatchHistoryVO {
  additionalLaborAmount?: string
  grossAdditionalLaborAmount?: string
  taxRate?: string
  netAdditionalLaborAmount?: string | null
  feeDate?: string
  occurDate?: string
  laborMonth?: string
  totalLaborAmount?: string
  projectName?: string
  processName?: string
  id: string
  projectId: string
  processTaskId: string
  actionType: string
  fromOwnerDeptId?: string
  fromOwnerUserId?: string
  fromOwnerDeptName?: string
  fromOwnerUserName?: string
  toOwnerDeptId?: string
  toOwnerUserId?: string
  toOwnerDeptName?: string
  toOwnerUserName?: string
  transferProgress?: string
  reason?: string
  operatorUserId: string
  operatorUserName?: string
  operateTime: string
  customData?: Record<string, unknown>
  beforeSnapshot?: Record<string, unknown>
  afterSnapshot?: Record<string, unknown>
  remark?: string
}

export const ProjectDispatchHistoryApi = {
  getDispatchHistoryPage: async (params: ProjectDispatchHistoryPageReqVO) => {
    return await request.get<PageResult<ProjectDispatchHistoryVO[]>>({
      url: '/project/dispatch-history/page',
      params
    })
  },

  getDispatchHistory: async (id: string) => {
    return await request.get<ProjectDispatchHistoryVO>({
      url: '/project/dispatch-history/get',
      params: { id }
    })
  }
}
