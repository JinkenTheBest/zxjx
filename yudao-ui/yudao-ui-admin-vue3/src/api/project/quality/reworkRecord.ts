import request from '@/config/axios'

export type ProjectReworkStatus =
  | 'pending_rectification'
  | 'rectifying'
  | 'pending_recheck'
  | 'recheck_qualified'
  | 'recheck_unqualified'

export interface ProjectReworkPageReqVO extends PageParam {
  reworkNo?: string
  projectId?: string
  acceptanceId?: string
  status?: ProjectReworkStatus
  roundNo?: number
}

export interface ProjectReworkRecordVO {
  projectName?: string
  id: string
  reworkNo: string
  projectId: string
  acceptanceId: string
  acceptanceNo?: string
  sourceAcceptanceType?: 'initial' | 'reinspection'
  displayName?: string
  roundNo: number
  reworkQty?: string | number
  status: ProjectReworkStatus
  reason: string
  requirement: string
  startTime?: string
  finishTime?: string
  verifyAcceptanceId?: string
  verifyAcceptanceNo?: string
  costAmount?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectReworkFinishReqVO {
  costAmount?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export const ProjectReworkRecordApi = {
  getReworkPage: async (params: ProjectReworkPageReqVO) => {
    return await request.get({ url: '/project/rework-record/page', params })
  },

  getRework: async (id: string) => {
    return await request.get({ url: '/project/rework-record/get', params: { id } })
  },

  finishRework: async (id: string, data: ProjectReworkFinishReqVO) => {
    return await request.post({ url: '/project/rework-record/finish', params: { id }, data })
  }
}
