import request from '@/config/axios'

export interface TechnicalDrawingFile {
  url: string
  name: string
}

export const getTechnicalDrawings = (value: { drawingFiles?: TechnicalDrawingFile[] | null; drawingUrl?: string }): TechnicalDrawingFile[] => {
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
  projectCode?: string
  projectType?: 'REPAIR' | 'PROCESS'
  customerName?: string
  productQty?: string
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
  confirmTime?: string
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
  getLatestByProject: async (projectId: string) => {
    return await request.get<ProjectTechnicalPrepareVO | null>({ url: '/project/technical-prepare/latest-by-project', params: { projectId } })
  },
  getUploadedProjectIds: async (projectIds: string[]) => {
    return await request.get<(string | number)[]>({
      url: '/project/technical-prepare/uploaded-project-ids',
      params: { projectIds: projectIds.join(',') }
    })
  },
  getTechnicalPreparePage: async (params: ProjectTechnicalPreparePageReqVO) => {
    return await request.get<PageResult<ProjectTechnicalPrepareVO[]>>({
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
    return await request.post<string | number>({ url: '/project/technical-prepare/create', data })
  },

  updateTechnicalPrepare: async (data: ProjectTechnicalPrepareSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/technical-prepare/update', data })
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
