import { request } from '@/utils/request'
import type { LongId } from '@/api/mobileReport'

export interface PageParams {
  pageNo: number
  pageSize: number
}

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export interface ProcessTaskFinishReq {
  id: LongId
  attachmentUrls?: string[]
  remark?: string
}

export interface ProcessHandoverQuery extends PageParams {
  projectId?: LongId
  status?: 'pending' | 'approved' | 'rejected'
}

export interface ProcessHandover {
  projectName?: string
  id: LongId
  projectId: LongId
  previousTaskId: LongId
  previousTaskName?: string
  nextTaskId: LongId
  nextTaskName?: string
  reviewRound: number
  status: 'pending' | 'approved' | 'rejected'
  submittedBy?: LongId
  submittedByName?: string
  submittedAt?: string
  reviewerUserId?: LongId
  reviewerUserName?: string
  reviewedAt?: string
  rejectReason?: string
  attachmentUrls?: string[]
  remark?: string
  reviewRemark?: string
  createTime?: string
}

export interface ProcessHandoverApproveReq {
  id: LongId
  remark?: string
}

export interface ProcessHandoverRejectReq {
  id: LongId
  reason: string
}

export const startProcessTask = (id: LongId) => {
  return request.post<boolean>({
    url: '/project/mobile/process-task/start',
    params: { id }
  })
}

export const pauseProcessTask = (id: LongId) => {
  return request.post<boolean>({
    url: '/project/mobile/process-task/pause',
    params: { id }
  })
}

export const finishProcessTask = (data: ProcessTaskFinishReq) => {
  return request.post<boolean>({
    url: '/project/mobile/process-task/finish',
    data
  })
}

export const getProcessHandoverPage = (params: ProcessHandoverQuery) => {
  return request.get<PageResult<ProcessHandover>>({
    url: '/project/mobile/process-handover/page',
    params
  })
}

export const getProcessHandover = (id: LongId) => {
  return request.get<ProcessHandover>({
    url: '/project/mobile/process-handover/get',
    params: { id }
  })
}

export const approveProcessHandover = (data: ProcessHandoverApproveReq) => {
  return request.post<boolean>({
    url: '/project/mobile/process-handover/approve',
    data
  })
}

export const rejectProcessHandover = (data: ProcessHandoverRejectReq) => {
  return request.post<boolean>({
    url: '/project/mobile/process-handover/reject',
    data
  })
}
