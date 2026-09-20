import { request } from '@/utils/request'

export interface ApprovalTraceUser {
  id?: string | number
  nickname?: string
}

export interface ApprovalTraceTask {
  id?: string
  status?: number
  reason?: string
  ownerUser?: ApprovalTraceUser
  assigneeUser?: ApprovalTraceUser
  attachments?: string[]
  createTime?: unknown
  endTime?: unknown
}

export interface ApprovalTraceNode {
  id?: string
  name?: string
  nodeType?: number
  status?: number
  startTime?: unknown
  endTime?: unknown
  candidateUsers?: ApprovalTraceUser[]
  tasks?: ApprovalTraceTask[]
}

export interface ApprovalTrace {
  started: boolean
  sourceType?: string
  sourceNo?: string
  status?: number
  activityNodes: ApprovalTraceNode[]
}

export type MyApprovalTraceType = 'cost-apply' | 'material-requisition'

export const getMyApprovalTrace = (businessType: MyApprovalTraceType, id: string) => {
  const urls: Record<MyApprovalTraceType, string> = {
    'cost-apply': '/project/approval/trace/my-cost-apply',
    'material-requisition': '/project/approval/trace/my-material-requisition'
  }
  return request.get<ApprovalTrace>({ url: urls[businessType], params: { id } })
}
