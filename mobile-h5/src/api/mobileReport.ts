import { request } from '@/utils/request'
import { formatDisplayDate } from '@/utils/dateDisplay'

export interface PageParams {
  pageNo: number
  pageSize: number
}

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export type LongId = string

const LONG_MAX = '9223372036854775807'

export const normalizeLongId = (value: unknown): string | null => {
  let text: string
  if (typeof value === 'string') {
    text = value.trim()
  } else if (typeof value === 'number' && isFinite(value) && Math.floor(value) === value
    && value > 0 && value <= 9007199254740991) {
    text = String(value)
  } else {
    return null
  }
  if (!/^\d+$/.test(text)) return null
  text = text.replace(/^0+/, '') || '0'
  if (text === '0' || text.length > LONG_MAX.length ||
    (text.length === LONG_MAX.length && text > LONG_MAX)) return null
  return text
}

export interface ProcessTaskQuery extends PageParams {
  category?: 'unfinished' | 'pending' | 'finished'
  status?: string
  projectId?: LongId
  processCode?: string
  processName?: string
}

export interface ProcessTask {
  id: LongId
  projectId: LongId
  templateId?: LongId
  templateItemId?: LongId
  processCode?: string
  processName: string
  projectCode?: string
  projectName?: string
  status?: string
  ownerDeptId?: LongId
  ownerUserId?: LongId
  ownerDeptName?: string
  ownerUserName?: string
  progressPercent?: string
  weightPercent?: string
  planStartDate?: string
  planFinishDate?: string
  startTime?: string
  finishTime?: string
  remark?: string
}

export interface WorkReportCreateReq {
  requestId?: string
  processTaskId: string
  reportDate: string
  workHours: string
  completedQty?: string
  progressPercent: string
  reportContent: string
  problemDesc?: string
  nextPlan?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
}

export interface WorkReportQuery extends PageParams {
  processTaskId?: string
  projectId?: LongId
  reportDeptId?: LongId
  reportDateBegin?: string
  reportDateEnd?: string
  status?: string
}

export interface WorkReport {
  id: string
  requestId?: string
  projectId: string
  projectName?: string
  projectCode?: string
  processTaskId: string
  processName?: string
  reportUserId?: string
  reportUserName?: string
  reportDeptId?: string
  reportDeptName?: string
  reportDate: string
  rawReportDate?: unknown
  workHours: string
  completedQty?: string
  progressPercent: string
  reportContent: string
  problemDesc?: string
  nextPlan?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  status?: string
}

export const getMyProcessTaskPage = (params: ProcessTaskQuery) => {
  return request.get<PageResult<ProcessTask>>({
    url: '/project/mobile/process-task/page',
    params
  })
}

export const getMyProcessTask = (id: LongId) => {
  return request.get<ProcessTask>({
    url: '/project/mobile/process-task/get',
    params: { id }
  })
}

export const createMyWorkReport = (data: WorkReportCreateReq) => {
  return request.post<string>({
    url: '/project/mobile/work-report/create',
    data
  })
}

export interface WorkReportUpdateReq extends WorkReportCreateReq {
  id: string
  reportUserId: string
  reportDeptId: string
}

export const updateMyWorkReport = (data: WorkReportUpdateReq) => {
  return request.put<boolean>({
    url: '/project/work-report/update',
    data
  })
}

// 编辑值只保留有效日期或空值，原始响应另存供只读展示判定异常。
const normalizeReportDate = (value: unknown): string => {
  if (value == null || value === '') return ''
  return formatDisplayDate(value, '')
}

const normalizeWorkReport = (report: WorkReport): WorkReport => ({
  ...report,
  rawReportDate: report.reportDate,
  reportDate: normalizeReportDate(report.reportDate)
})

export const getMyWorkReportPage = async (params: WorkReportQuery) => {
  const page = await request.get<PageResult<WorkReport>>({
    url: '/project/mobile/work-report/page',
    params
  })
  return {
    ...page,
    list: page.list?.map(normalizeWorkReport),
    records: page.records?.map(normalizeWorkReport)
  }
}

export const getMyWorkReport = async (id: string) => {
  const report = await request.get<WorkReport>({
    url: '/project/mobile/work-report/get',
    params: { id }
  })
  return normalizeWorkReport(report)
}

export const uploadWorkReportPhoto = (file: File, onProgress?: (progress: number) => void) => {
  return request.upload<string>({
    url: '/project/mobile/work-report/photo/upload',
    file,
    onProgress
  })
}
