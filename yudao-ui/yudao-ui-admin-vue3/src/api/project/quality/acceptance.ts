import request from '@/config/axios'

export interface ProjectAcceptancePageReqVO extends PageParam {
  acceptanceNo?: string
  projectId?: string
  processTaskId?: string
  status?: string
  result?: string
}

export interface ProjectAcceptanceSaveReqVO {
  id?: string
  acceptanceNo: string
  projectId: string
  batchQty: string
  acceptanceType: 'initial' | 'reinspection'
  sourceAcceptanceId?: string
  reworkId?: string
  acceptanceDate?: string
  qualifiedQty: string
  unqualifiedQty: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
  reworkNo?: string
  reworkReason?: string
  reworkRequirement?: string
}

export interface ProjectAcceptanceVO extends ProjectAcceptanceSaveReqVO {
  projectName?: string
  id: string
  processTaskId?: string
  status: string
  result: string
  inspectorUserId: string
  processName?: string
  sourceAcceptanceNo?: string
  inspectorUserName?: string
}

export interface ProjectAcceptanceCapacityVO {
  projectName?: string
  projectId: string
  productQty: string
  acceptedQty: string
  remainingQty: string
  acceptanceStatus: 'pending' | 'partial' | 'completed'
}

export interface ProjectAcceptanceInboundCapacityVO {
  acceptanceRecordId: string
  acceptanceNo: string
  acceptanceType?: 'initial' | 'reinspection'
  acceptanceDate?: string
  status?: string
  result?: string
  qualifiedQty: string
  inboundQty: string
  availableQty: string
}

export const ProjectAcceptanceApi = {
  getAcceptancePage: async (params: ProjectAcceptancePageReqVO) => {
    return await request.get<PageResult<ProjectAcceptanceVO[]>>({
      url: '/project/acceptance-record/page',
      params
    })
  },

  getAcceptance: async (id: string) => {
    return await request.get<ProjectAcceptanceVO>({
      url: '/project/acceptance-record/get',
      params: { id }
    })
  },

  getAcceptanceCapacity: async (projectId: string) => {
    return await request.get<ProjectAcceptanceCapacityVO>({
      url: '/project/mobile/acceptance-record/capacity',
      params: { projectId }
    })
  },

  getInboundCapacity: async (projectId: string) => {
    return await request.get<ProjectAcceptanceInboundCapacityVO[]>({
      url: '/project/mobile/acceptance-record/inbound-capacity',
      params: { projectId }
    })
  }
}
