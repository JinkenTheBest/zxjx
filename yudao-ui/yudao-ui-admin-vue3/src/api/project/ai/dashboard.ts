import request from '@/config/axios'

export type ProjectAiDashboardStatus = 'empty' | 'pending' | 'running' | 'success' | 'partial' | 'failed'
export type ProjectAiDashboardSectionKey =
  | 'project-summary'
  | 'cost-risk'
  | 'inventory-warning'
  | 'expense-anomaly'
  | 'management-advice'

export interface ProjectAiDashboardFindingVO {
  id?: string
  title?: string
  detail?: string
  level?: string
  metrics?: Array<{ label: string; value: string | number }>
  sourceCount?: number
}

export interface ProjectAiDashboardSectionVO {
  key: ProjectAiDashboardSectionKey
  title?: string
  status?: ProjectAiDashboardStatus
  summary?: string
  metrics?: Array<{ label: string; value: string | number }>
  findings?: ProjectAiDashboardFindingVO[]
  sourceCount?: number
}

export interface ProjectAiDashboardVO {
  runId?: string
  id?: string
  status: ProjectAiDashboardStatus
  generatedAt?: string
  scopeLabel?: string
  scope?: string
  ruleVersion?: string
  ruleVersions?: Record<string, string> | string
  errorMessage?: string
  sections?: ProjectAiDashboardSectionVO[]
}

export interface ProjectAiDashboardRunVO extends ProjectAiDashboardVO {
  dashboard?: ProjectAiDashboardVO
}

export interface ProjectAiDashboardSourceVO {
  id: string
  sourceType?: string
  sourceNo?: string
  projectId?: string
  projectCode?: string
  projectName?: string
  label?: string
  value?: string | number
  capturedAt?: string
}

export interface ProjectAiDashboardSourcePageVO {
  list: ProjectAiDashboardSourceVO[]
  total: number
}

export interface ProjectAiDashboardSourcePageQuery {
  runId: string
  sectionKey: ProjectAiDashboardSectionKey
  findingId: string
  pageNo: number
  pageSize: number
}

export const ProjectAiDashboardApi = {
  getLatest: async () => {
    return await request.get<ProjectAiDashboardVO>({
      url: '/project/ai/dashboard/latest'
    })
  },

  refresh: async () => {
    return await request.post<ProjectAiDashboardRunVO | string>({
      url: '/project/ai/dashboard/refresh'
    })
  },

  getRun: async (id: string) => {
    return await request.get<ProjectAiDashboardRunVO>({
      url: '/project/ai/dashboard/run/get',
      params: { id }
    })
  },

  getSources: async (params: ProjectAiDashboardSourcePageQuery) => {
    return await request.get<ProjectAiDashboardSourcePageVO>({
      url: '/project/ai/dashboard/source/page',
      params
    })
  }
}
