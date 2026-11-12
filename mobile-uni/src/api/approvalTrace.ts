import type { ApplicationKind, ApprovalNode } from './applications'
import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export interface ApplicationApprovalTrace {
  started: boolean
  sourceType: string
  sourceNo?: string
  status?: number
  activityNodes: ApprovalNode[]
}

const sourceTypes: Record<ApplicationKind, string> = {
  cost: 'cost-apply', material: 'material-requisition', plan: 'plan-approval', purchase: 'plan-approval'
}

export const getApplicationApprovalTrace = async (kind: ApplicationKind, applicationId: string, sourceContext = false): Promise<ApplicationApprovalTrace> => {
  const id = normalizeLongId(applicationId)
  if (!id) throw new Error('审批流程读取：申请编号无效')
  const sourceType = sourceTypes[kind]
  const route = !sourceContext && (kind === 'cost' || kind === 'material') ? `my-${sourceType}` : sourceType
  const result = await request<ApplicationApprovalTrace>({ url: `/project/approval/trace/${route}`, query: { id }, businessNode: '审批流程读取' })
  if (!result || typeof result.started !== 'boolean' || result.sourceType !== sourceType || !Array.isArray(result.activityNodes)
    || result.status != null && typeof result.status !== 'number') throw new Error('审批流程读取：服务返回的流程信息不完整，请重新读取')
  return result
}
