import { request } from '@/utils/request'
import type { LongId } from '@/api/mobileReport'

export type ReworkStatus =
  | 'pending_rectification'
  | 'rectifying'
  | 'pending_recheck'
  | 'recheck_qualified'
  | 'recheck_unqualified'

export interface ReworkRecordQuery {
  pageNo: number
  pageSize: number
  reworkNo?: string
  projectId?: LongId
  acceptanceId?: LongId
  status?: ReworkStatus
  roundNo?: number
}

export interface ReworkRecord {
  projectName?: string
  id: LongId
  reworkNo: string
  projectId: LongId
  acceptanceId: LongId
  acceptanceNo?: string
  sourceAcceptanceType?: 'initial' | 'reinspection'
  displayName?: string
  roundNo: number
  status: ReworkStatus
  reason: string
  requirement: string
  startTime?: string
  finishTime?: string
  verifyAcceptanceId?: LongId
  verifyAcceptanceNo?: string
  costAmount?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ReworkFinishReq {
  costAmount?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

interface PageResult<T> {
  list: T[]
  records?: T[]
  total: number
}

export const getReworkRecordPage = (params: ReworkRecordQuery) => {
  return request.get<PageResult<ReworkRecord>>({
    url: '/project/mobile/rework-record/page',
    params
  })
}

export const getReworkRecord = (id: LongId) => {
  return request.get<ReworkRecord>({
    url: '/project/mobile/rework-record/get',
    params: { id }
  })
}

export const finishRework = (id: LongId, data: ReworkFinishReq) => {
  return request.post<boolean>({
    url: '/project/mobile/rework-record/finish',
    params: { id },
    data
  })
}
