import request from '@/config/axios'

export interface ProjectReportDefPageReqVO extends PageParam {
  objectCode?: string
  reportCode?: string
  reportName?: string
  ownerType?: number
  defaultFlag?: boolean
}

export interface ProjectReportDefVO {
  id: number
  objectCode: string
  reportCode: string
  reportName: string
  ownerType: number
  ownerId?: number
  defaultFlag: boolean
  filterConfig?: Record<string, unknown>
  sortConfig?: Record<string, unknown>
  pageSize: number
}

export interface ProjectReportFilterReqVO {
  fieldCode: string
  operator: string
  value?: unknown
}

export interface ProjectReportSortReqVO {
  fieldCode: string
  order: 'asc' | 'desc'
}

export interface ProjectReportQueryReqVO {
  projectId?: string
  reportCode: string
  filters?: ProjectReportFilterReqVO[]
  groupBy?: string[]
  sorts?: ProjectReportSortReqVO[]
  asOfDate?: string
  startMonth?: string
  endMonth?: string
}

export interface ProjectReportColumnVO {
  fieldCode: string
  title: string
  width?: number
  fixed?: 'left' | 'right'
  align?: 'left' | 'center' | 'right'
  sortable?: boolean
  summary?: boolean
}

export interface ProjectReportQueryRespVO {
  reportCode: string
  reportName: string
  description?: string
  totalLabel?: string
  columns: ProjectReportColumnVO[]
  rows: Record<string, unknown>[]
  total: number
  summaryCards?: Array<{ title: string; value: unknown; unit?: string }>
  sections?: Array<{
    sectionCode: string
    title: string
    columns: ProjectReportColumnVO[]
    rows: Record<string, unknown>[]
    total: number
    totalUnit: string
  }>
}

export type ProjectReportExportReqVO = ProjectReportQueryReqVO

export const ProjectReportApi = {
  getReportDefPage: async (params: ProjectReportDefPageReqVO) => {
    return await request.get<PageResult<ProjectReportDefVO[]>>({
      url: '/project/report/def/page',
      params
    })
  },

  queryReport: async (data: ProjectReportQueryReqVO) => {
    return await request.post<ProjectReportQueryRespVO>({ url: '/project/report/query', data })
  },

  exportReport: async (data: ProjectReportExportReqVO) => {
    return await request.download<Blob>({
      url: '/project/report/export',
      method: 'POST',
      data
    })
  }
}
