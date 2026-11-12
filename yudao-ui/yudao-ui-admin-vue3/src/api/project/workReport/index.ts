import request from '@/config/axios'

export interface ProjectWorkReportPageReqVO extends PageParam {
  projectId?: string
  processTaskId?: string
  reportUserId?: string
  reportDeptId?: string
  reportDateBegin?: string
  reportDateEnd?: string
  status?: string
}

export interface ProjectWorkReportSaveReqVO {
  id?: string
  requestId?: string
  processTaskId: string
  reportUserId: string
  reportDeptId: string
  reportDate: string
  completedQty: string
  reportContent?: string
  problemDesc?: string
  nextPlan?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
}

export interface ProjectWorkReportVO {
  projectName?: string
  processName?: string
  reportUserName?: string
  reportDeptName?: string
  id: string
  requestId?: string
  projectId: string
  processTaskId: string
  reportUserId: string
  reportDeptId: string
  reportDate: string
  workHours?: string
  completedQty?: string
  processStatus?: string
  currentProgressPercent?: string
  progressPercent?: string
  reportContent?: string
  problemDesc?: string
  nextPlan?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  status: string
  createTime?: string
}

export const ProjectWorkReportApi = {
  getWorkReportPage: async (params: ProjectWorkReportPageReqVO) => {
    return await request.get<PageResult<ProjectWorkReportVO[]>>({
      url: '/project/work-report/page',
      params
    })
  },

  getWorkReport: async (id: string) => {
    return await request.get<ProjectWorkReportVO>({
      url: '/project/work-report/get',
      params: { id }
    })
  },

  createWorkReport: async (data: ProjectWorkReportSaveReqVO) => {
    return await request.post<string>({ url: '/project/work-report/create', data })
  },

  updateWorkReport: async (data: ProjectWorkReportSaveReqVO) => {
    return await request.put<boolean>({ url: '/project/work-report/update', data })
  }
}
