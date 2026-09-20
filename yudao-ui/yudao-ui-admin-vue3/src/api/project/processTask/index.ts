import request from '@/config/axios'

export interface ProjectProcessTaskPageReqVO extends PageParam {
  projectId?: string
  processCode?: string
  processName?: string
  status?: string
}

export interface ProjectProcessTaskVO {
  projectName?: string
  id: string
  projectId: string
  templateId?: string
  templateName?: string
  templateItemId?: string
  processCode: string
  processName: string
  sortNo?: number
  weightPercent?: string | number
  ownerDeptId?: string
  ownerDeptName?: string
  ownerUserId?: string
  ownerUserName?: string
  status: string
  progressPercent?: string | number
  startTime?: string
  finishTime?: string
  planStartDate?: string | null
  planFinishDate?: string | null
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectProcessTaskAssignmentReqVO {
  id: string
  ownerDeptId: string
  ownerUserId: string
  reason?: string
}

export interface ProjectProcessTaskWithdrawReqVO {
  id: string
  reason: string
}

export interface ProjectProcessTaskGenerateReqVO {
  projectId: string
  templateId: string
}

export const ProjectProcessTaskApi = {
  generateFromTemplate: async (params: ProjectProcessTaskGenerateReqVO) => {
    return await request.post<boolean>({ url: '/project/process-task/generate-from-template', params })
  },

  getProcessTaskPage: async (params: ProjectProcessTaskPageReqVO) => {
    return await request.get<PageResult<ProjectProcessTaskVO[]>>({
      url: '/project/process-task/page',
      params
    })
  },

  getProcessTask: async (id: string) => {
    return await request.get<ProjectProcessTaskVO>({
      url: '/project/process-task/get',
      params: { id }
    })
  },

  assignProcessTask: async (params: ProjectProcessTaskAssignmentReqVO) => {
    return await request.post({ url: '/project/process-task/assign', params })
  },

  supplementProcessTask: async (params: ProjectProcessTaskAssignmentReqVO) => {
    return await request.post({ url: '/project/process-task/supplement', params })
  },

  withdrawProcessTask: async (params: ProjectProcessTaskWithdrawReqVO) => {
    return await request.post({ url: '/project/process-task/withdraw', params })
  }
}
