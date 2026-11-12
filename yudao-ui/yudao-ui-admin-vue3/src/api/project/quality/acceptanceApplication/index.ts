import request from '@/config/axios'

export const ACCEPTANCE_APPLICATION_CHANGED = 'acceptance-application-changed'

export interface ProjectAcceptanceApplicationPageReqVO extends PageParam {
  acceptanceNo?: string
  projectId?: string
  processTaskId?: string
  status?: string
  result?: string
}

export interface ProjectAcceptanceApplicationCreateReqVO {
  projectId: string
  requestId: string
  batchQty: string
  sourceAcceptanceId?: string
  reworkId?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectAcceptanceApplicationCapacityVO {
  projectId: string
  projectType: 'REPAIR' | 'PROCESS'
  productQty: string
  appliedQty: string
  remainingQty: string
}

export interface ProjectAcceptanceApplicationProcessReqVO {
  id: string
  batchQty: string
  qualifiedQty: string
  unqualifiedQty: string
  problemDesc?: string
  reworkRequirement?: string
  fullRework?: boolean
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface AcceptanceProgress {
  inboundStatus: string
  qualifiedQty?: string | number
  inboundQty?: string | number
  reworkStatus: string
}

export interface ProjectAcceptanceApplicationVO {
  currentProgress?: AcceptanceProgress
  projectName?: string
  processName?: string
  sourceAcceptanceNo?: string
  reworkNo?: string
  acceptanceRecordNo?: string
  applicantUserName?: string
  inspectorUserName?: string
  id: string
  requestId?: string
  acceptanceNo?: string
  roundNo?: string
  projectId?: string
  processTaskId?: string
  acceptanceType?: string
  sourceAcceptanceId?: string
  reworkId?: string
  acceptanceRecordId?: string
  applicantUserId?: string
  applyTime?: string
  inspectorUserId?: string
  inspectTime?: string
  status: string
  result?: string
  batchQty: string
  qualifiedQty?: string
  unqualifiedQty?: string
  problemDesc?: string
  fullRework?: boolean
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectAcceptanceReinspectionOptionVO {
  reworkQty: string
  reworkId: string
  reworkNo: string
  sourceAcceptanceId: string
  sourceAcceptanceNo?: string
  sourceAcceptanceType?: string
  projectId: string
  projectName?: string
  displayName?: string
}

export const ProjectAcceptanceApplicationApi = {
  getAcceptanceApplicationCapacity: async (projectId: string) =>
    await request.get<ProjectAcceptanceApplicationCapacityVO>({
      url: '/project/acceptance-application/capacity', params: { projectId }
    }),
  getAcceptanceApplicationPage: async (params: ProjectAcceptanceApplicationPageReqVO) =>
    await request.get<PageResult<ProjectAcceptanceApplicationVO[]>>({
      url: '/project/acceptance-application/page',
      params
    }),

  getAcceptanceApplication: async (id: string) =>
    await request.get<ProjectAcceptanceApplicationVO>({
      url: '/project/acceptance-application/get',
      params: { id }
    }),

  getReinspectionOptionList: async (projectId: string) =>
    await request.get<ProjectAcceptanceReinspectionOptionVO[]>({
      url: '/project/acceptance-application/reinspection-option-list',
      params: { projectId }
    }),

  createAcceptanceApplication: async (data: ProjectAcceptanceApplicationCreateReqVO) =>
    await request.post<string>({ url: '/project/acceptance-application/create', data }),

  submitAcceptanceApplication: async (data: { id: string }) =>
    await request.post<boolean>({ url: '/project/acceptance-application/submit', data }),

  processAcceptanceApplication: async (data: ProjectAcceptanceApplicationProcessReqVO) =>
    await request.post<boolean>({ url: '/project/acceptance-application/process', data })
}
