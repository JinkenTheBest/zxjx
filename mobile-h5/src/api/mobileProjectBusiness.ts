import { request } from '@/utils/request'
export type BusinessDateValue = string | number | number[] | null
interface PageParam {
  pageNo: number
  pageSize: number
}
export interface PageResult<T> {
  list: T[]
  total: number
}

export interface ProjectBasePageReqVO extends PageParam {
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
  id: string
  projectCode: string
  projectName: string
}

export interface ProjectBaseSaveReqVO {
  id?: string
  projectName: string
  projectType: 'REPAIR' | 'PROCESS'
  customerName?: string
  productName?: string
  specModel?: string
  productQty: string
  productUnit?: string
  status: 'opened'
  contractAmount?: string
  startDate?: string
  planFinishDate?: string
  customData?: Record<string, unknown>
  remark?: string
}

export type ProjectBaseCreateReqVO = Omit<ProjectBaseSaveReqVO, 'id'>
export type ProjectBaseUpdateReqVO = ProjectBaseSaveReqVO & { id: string }

export interface ProjectBaseVO {
  ownerUserName?: string
  ownerDeptName?: string
  contractNo?: string
  id: string
  projectCode: string
  projectName: string
  projectType?: 'REPAIR' | 'PROCESS'
  customerName?: string
  productName?: string
  specModel?: string
  productQty: string
  productUnit?: string
  contractId?: string
  ownerUserId?: string
  ownerDeptId?: string
  status: string
  contractAmount?: string
  receivedAmount?: string
  totalCostAmount?: string
  profitAmount?: string
  profitRate?: string
  progressPercent?: string
  acceptedQualifiedQty?: string
  acceptanceProgressPercent?: string
  totalWorkHours?: string
  startDate?: BusinessDateValue
  planFinishDate?: BusinessDateValue
  finishDate?: BusinessDateValue
  customData?: Record<string, unknown>
  aiResult?: Record<string, unknown>
  remark?: string
  createTime: BusinessDateValue
}

export const ProjectBaseApi = {
  createProject: async (data: ProjectBaseCreateReqVO) => {
    return await request.post<string>({
      url: '/project/base/create',
      data
    })
  },

  updateProject: async (data: ProjectBaseUpdateReqVO) => {
    return await request.put<boolean>({ url: '/project/base/update', data })
  },

  getProjectPage: async (params: ProjectBasePageReqVO) => {
    return await request.get<PageResult<ProjectBaseVO>>({
      url: '/project/base/page',
      params
    })
  },

  getTenantProjectOptionPage: async (params: ProjectBasePageReqVO) => {
    return await request.get<PageResult<ProjectOptionVO>>({
      url: '/project/mobile/project-option/page',
      params
    })
  },

  getProject: async (id: string) => {
    return await request.get<ProjectBaseVO>({
      url: '/project/base/get',
      params: { id }
    })
  }
}

export interface TechnicalDrawingFile {
  url: string
  name: string
}

export const getTechnicalDrawings = (value: {
  drawingFiles?: TechnicalDrawingFile[] | null
  drawingUrl?: string
}): TechnicalDrawingFile[] => {
  if (Array.isArray(value.drawingFiles)) return value.drawingFiles
  if (!value.drawingUrl) return []
  const name = value.drawingUrl.split(/[?#]/, 1)[0].split('/').pop() || '图纸文件'
  try {
    return [{ url: value.drawingUrl, name: decodeURIComponent(name) }]
  } catch {
    return [{ url: value.drawingUrl, name }]
  }
}

export interface ProjectTechnicalPreparePageReqVO extends PageParam {
  prepareNo?: string
  projectId?: string
  status?: string
}

export interface ProjectTechnicalPrepareVO {
  projectName?: string
  id: string
  prepareNo: string
  projectId: string
  technicalOwnerUserId?: string
  technicalOwnerUserName?: string
  status: string
  drawingUrl?: string
  drawingFiles?: TechnicalDrawingFile[] | null
  drawingDescription?: string
  processRequirement?: string
  technicalRequirement?: string
  safetyRequirement?: string
  confirmUserId?: string
  confirmUserName?: string
  confirmTime?: BusinessDateValue
  confirmReason?: string | null
  returnReason?: string
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectTechnicalPrepareSaveReqVO {
  id?: string
  prepareNo: string
  projectId: string
  technicalOwnerUserId?: string | null
  drawingUrl?: string
  drawingFiles?: TechnicalDrawingFile[]
  drawingDescription?: string
  processRequirement?: string
  technicalRequirement?: string
  safetyRequirement?: string
  customData?: Record<string, unknown>
  remark?: string
}

export const ProjectTechnicalPrepareApi = {
  getUploadedProjectIds: async (projectIds: string[]) => {
    return await request.get<(string | number)[]>({
      url: '/project/technical-prepare/uploaded-project-ids',
      params: { projectIds: projectIds.join(',') }
    })
  },
  getTechnicalPreparePage: async (params: ProjectTechnicalPreparePageReqVO) => {
    return await request.get<PageResult<ProjectTechnicalPrepareVO>>({
      url: '/project/technical-prepare/page',
      params
    })
  },

  getTechnicalPrepare: async (id: string) => {
    return await request.get<ProjectTechnicalPrepareVO>({
      url: '/project/technical-prepare/get',
      params: { id }
    })
  },

  createTechnicalPrepare: async (data: ProjectTechnicalPrepareSaveReqVO) => {
    return await request.post<string | number>({
      url: '/project/technical-prepare/create',
      data
    })
  },

  updateTechnicalPrepare: async (data: ProjectTechnicalPrepareSaveReqVO) => {
    return await request.put<boolean>({
      url: '/project/technical-prepare/update',
      data
    })
  },

  confirmTechnicalPrepare: async (id: string, reason?: string) => {
    return await request.post<boolean>({
      url: '/project/technical-prepare/confirm',
      params: { id, reason }
    })
  },

  returnTechnicalPrepare: async (id: string, reason: string) => {
    return await request.post<boolean>({
      url: '/project/technical-prepare/return',
      params: { id, reason }
    })
  },

  voidTechnicalPrepare: async (id: string, reason: string) => {
    return await request.post<boolean>({
      url: '/project/technical-prepare/void',
      params: { id, reason }
    })
  }
}

export interface ProjectProcessTemplatePageReqVO extends PageParam {
  templateCode?: string
  templateName?: string
  enabled?: boolean
}

export interface ProjectProcessTemplateVO {
  id: string
  templateCode: string
  templateName: string
  enabled: boolean
  remark?: string
  itemCount?: number
  items?: ProjectProcessTemplateItemVO[]
  createTime?: BusinessDateValue
}

export interface ProjectProcessTemplateItemVO {
  id?: string
  templateId?: string
  processCode: string
  processName: string
  sortNo: number
  weightPercent: string
  defaultOwnerDeptId?: string
  defaultOwnerUserId?: string
  remark?: string
}

export interface ProjectProcessTemplateSaveReqVO {
  id?: string
  templateCode: string
  templateName: string
  enabled: boolean
  remark?: string
  items: ProjectProcessTemplateItemVO[]
}

export const ProjectProcessTemplateApi = {
  getProcessTemplatePage: async (params: ProjectProcessTemplatePageReqVO) => {
    return await request.get<PageResult<ProjectProcessTemplateVO>>({
      url: '/project/process-template/page',
      params
    })
  },

  getProcessTemplate: async (id: string) => {
    return await request.get<ProjectProcessTemplateVO>({
      url: '/project/process-template/get',
      params: { id }
    })
  },

  createProcessTemplate: async (data: ProjectProcessTemplateSaveReqVO) => {
    return await request.post<string | number>({
      url: '/project/process-template/create',
      data
    })
  },

  updateProcessTemplate: async (data: ProjectProcessTemplateSaveReqVO) => {
    return await request.put<boolean>({
      url: '/project/process-template/update',
      data
    })
  },

  deleteProcessTemplate: async (id: string, reason: string) => {
    return await request.delete<boolean>({
      url: '/project/process-template/delete',
      params: { id, reason }
    })
  }
}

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
  startTime?: BusinessDateValue
  finishTime?: BusinessDateValue
  planStartDate?: BusinessDateValue
  planFinishDate?: BusinessDateValue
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
    return await request.post<boolean>({
      url: '/project/process-task/generate-from-template',
      params
    })
  },

  getProcessTaskPage: async (params: ProjectProcessTaskPageReqVO) => {
    return await request.get<PageResult<ProjectProcessTaskVO>>({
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
    return await request.post({
      url: '/project/process-task/supplement',
      params
    })
  },

  withdrawProcessTask: async (params: ProjectProcessTaskWithdrawReqVO) => {
    return await request.post({ url: '/project/process-task/withdraw', params })
  }
}

export interface ProjectDispatchHistoryPageReqVO extends PageParam {
  projectId?: string
  processTaskId?: string
  actionType?: string
}

export interface ProjectDispatchHistoryVO {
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
  operateTime: BusinessDateValue
  customData?: Record<string, unknown>
  beforeSnapshot?: Record<string, unknown>
  afterSnapshot?: Record<string, unknown>
  remark?: string
}

export const ProjectDispatchHistoryApi = {
  getDispatchHistoryPage: async (params: ProjectDispatchHistoryPageReqVO) => {
    return await request.get<PageResult<ProjectDispatchHistoryVO>>({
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
