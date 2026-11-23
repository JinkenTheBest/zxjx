import request from '@/config/axios'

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
  createTime?: string
}

export interface ProjectProcessTemplateItemVO {
  initialLaborAmount?: string
  taxRate?: string
  netInitialLaborAmount?: string | null
  targetQty?: string
  planStartDate?: string
  planFinishDate?: string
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
    return await request.get<PageResult<ProjectProcessTemplateVO[]>>({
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
    return await request.post<string | number>({ url: '/project/process-template/create', data })
  },

  updateProcessTemplate: async (data: ProjectProcessTemplateSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/process-template/update', data })
  },

  deleteProcessTemplate: async (id: string, reason: string) => {
    return await request.delete<boolean>({
      url: '/project/process-template/delete',
      params: { id, reason }
    })
  }
}
