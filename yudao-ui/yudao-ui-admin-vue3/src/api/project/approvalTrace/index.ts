import request from '@/config/axios'

export type ProjectApprovalBusinessType =
  | 'cost-apply'
  | 'material-requisition'
  | 'plan-approval'
  | 'outsourcing-order'

export interface BpmTraceUser {
  id?: string | number
  nickname?: string
}

export interface BpmTraceTask {
  id?: string | number
  status?: number
  ownerUser?: BpmTraceUser
  assigneeUser?: BpmTraceUser
  reason?: string
}

export interface BpmActivityNode {
  id?: string | number
  name?: string
  nodeType?: number
  status?: number
  startTime?: unknown
  endTime?: unknown
  tasks?: BpmTraceTask[]
  candidateUsers?: BpmTraceUser[] | null
}

export interface ProjectApprovalTraceVO {
  started: boolean
  sourceType: string
  sourceNo?: string
  status?: number
  activityNodes: BpmActivityNode[]
}

const traceUrls: Record<ProjectApprovalBusinessType, string> = {
  'cost-apply': '/project/approval/trace/cost-apply',
  'material-requisition': '/project/approval/trace/material-requisition',
  'plan-approval': '/project/approval/trace/plan-approval',
  'outsourcing-order': '/project/approval/trace/outsourcing-order'
}

export const ProjectApprovalTraceApi = {
  getTrace: async (businessType: ProjectApprovalBusinessType, id: string) => {
    return await request.get<ProjectApprovalTraceVO>({ url: traceUrls[businessType], params: { id } })
  }
}
