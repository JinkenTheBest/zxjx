import request from '@/config/axios'

export interface PageResult<T = any> {
  list: T[]
  total: number
}

export interface ProjectPageQuery {
  pageNo?: number
  pageSize?: number
  [key: string]: any
}

const page = async <T = any>(url: string, params: ProjectPageQuery) => {
  return await request.get<PageResult<T>>({ url, params })
}

export const ProjectApi = {
  getDashboardSummary: async () => await request.get({ url: '/project/dashboard/summary' }),
  getProjectProgress: async () => await request.get({ url: '/project/dashboard/project-progress' }),
  getProjectStatus: async () => await request.get({ url: '/project/dashboard/project-status' }),
  getProjectRank: async () => await request.get({ url: '/project/dashboard/project-rank' }),
  getProfitRank: async () => await request.get({ url: '/project/dashboard/profit-rank' }),
  getCostStructure: async () => await request.get({ url: '/project/dashboard/cost-structure' }),
  getReceiptTrend: async () => await request.get({ url: '/project/dashboard/receipt-trend' }),
  getWarningList: async () => await request.get({ url: '/project/dashboard/warning-list' }),
  getWorkHours: async () => await request.get({ url: '/project/dashboard/work-hours' }),
  getMaterialStats: async () => await request.get({ url: '/project/dashboard/material' }),
  getExpenseStats: async () => await request.get({ url: '/project/dashboard/expense' }),
  getOverdueProjects: async () => await request.get({ url: '/project/dashboard/overdue-projects' }),
  getAiInsights: async () => await request.get({ url: '/project/dashboard/ai-insights' }),

  getPage: async <T = any>(baseUrl: string, params: ProjectPageQuery) => {
    return await page<T>(`${baseUrl}/page`, params)
  },
  getDetail: async <T = any>(baseUrl: string, id: number | string) => {
    return await request.get<T>({ url: `${baseUrl}/get?id=${id}` })
  },
  deleteRow: async (baseUrl: string, id: number | string) => {
    return await request.delete({ url: `${baseUrl}/delete?id=${id}` })
  },

  getApprovalTodoPage: async (params: ProjectPageQuery) => {
    return await page('/project/approval/task/todo-page', params)
  },
  getApprovalDonePage: async (params: ProjectPageQuery) => {
    return await page('/project/approval/task/done-page', params)
  },
  getApprovalDetail: async (processInstanceId: string, taskId?: string) => {
    return await request.get({
      url: '/project/approval/task/detail',
      params: { processInstanceId, taskId }
    })
  },
  approveTask: async (data: { id: string; reason: string }) => {
    return await request.put({ url: '/project/approval/task/approve', data })
  },
  rejectTask: async (data: { id: string; reason: string }) => {
    return await request.put({ url: '/project/approval/task/reject', data })
  },

  getReportDefPage: async (params: ProjectPageQuery) => {
    return await page('/project/report/def/page', params)
  },
  queryReport: async (data: any) => {
    return await request.post({ url: '/project/report/query', data })
  },

  getAiResultPage: async (params: ProjectPageQuery) => {
    return await page('/project/ai/result/page', params)
  },
  getAiTaskPage: async (params: ProjectPageQuery) => {
    return await page('/project/ai/task/page', params)
  },
  submitAiFeedback: async (data: any) => {
    return await request.post({ url: '/project/ai/feedback', data })
  },
  analyzeProject: async (projectId: number, triggerReason = 'PC demo analysis') => {
    return await request.post({
      url: '/project/ai/analyze/project',
      data: { projectId, triggerReason }
    })
  },
  getProgressTimeline: async (projectId: number | string) => {
    return await request.get({ url: '/project/progress-record/timeline', params: { projectId } })
  }
}
