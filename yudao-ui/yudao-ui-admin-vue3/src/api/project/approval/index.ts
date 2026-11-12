import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import type { InboundReversalDetail } from '@/api/project/material/inboundReversal'
import type { StockCostAdjustmentDetail } from '@/api/project/stockCostAdjustment'
import request from '@/config/axios'
import { useEmitt } from '@/hooks/web/useEmitt'

export const APPROVAL_TASK_CHANGED = 'project-approval-task-changed'
const { emitter } = useEmitt()

export type ProjectApprovalApplicationType =
  | 'cost_apply'
  | 'material_requisition'
  | 'plan_approval'
  | 'inbound_reversal'
  | 'stock_cost_adjustment'

export interface ProjectApprovalTaskPageReqVO extends PageParam {
  applicationType?: ProjectApprovalApplicationType
}

export interface ProjectApprovalTaskVO {
  taskId?: string
  taskName?: string
  processInstanceId: string
  taskDefinitionKey?: string
  status?: number
  reason?: string
  createTime?: string
  endTime?: string
  applicationType: ProjectApprovalApplicationType
  planType?: string
  applicationId: string
  applicationNo?: string
  projectId?: string
  projectName?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  approvalStatus?: string
  amount?: string
  versionNo?: number
  latestFlag?: boolean
}

export interface ProjectApprovalBpmTaskVO {
  id: string
  name?: string
  status?: number
  reason?: string
  createTime?: string
  endTime?: string
}

export interface ProjectApprovalTaskDetailVO {
  inboundReversal?: InboundReversalDetail
  stockCostAdjustment?: StockCostAdjustmentDetail
  canPricePurchase?: boolean
  purchaseItems?: ProjectPlanPurchaseItem[]
  application?: ProjectApprovalTaskVO
  approvalDetail?: {
    status?: number
    todoTask?: ProjectApprovalBpmTaskVO
  }
  historyTasks?: ProjectApprovalBpmTaskVO[]
  versionChain?: Array<{
    applicationId: string
    applicationNo?: string
    versionNo?: number
    latestFlag?: boolean
    approvalStatus?: string
  }>
}

export interface ProjectApprovalActionReqVO {
  id: string
  reason: string
}

export const ProjectApprovalApi = {
  getTodoPage: async (params: ProjectApprovalTaskPageReqVO) =>
    await request.get<PageResult<ProjectApprovalTaskVO[]>>({
      url: '/project/approval/task/todo-page', params
    }),

  getDonePage: async (params: ProjectApprovalTaskPageReqVO) =>
    await request.get<PageResult<ProjectApprovalTaskVO[]>>({
      url: '/project/approval/task/done-page', params
    }),

  getDetail: async (processInstanceId: string, taskId?: string) =>
    await request.get<ProjectApprovalTaskDetailVO>({
      url: '/project/approval/task/detail', params: { processInstanceId, taskId }
    }),

  approveApprovalTask: async (data: ProjectApprovalActionReqVO) => {
    const result = await request.put<boolean>({ url: '/project/approval/task/approve', data, suppressBusinessError: true })
    if (result) emitter.emit(APPROVAL_TASK_CHANGED)
    return result
  },

  rejectApprovalTask: async (data: ProjectApprovalActionReqVO) => {
    const result = await request.put<boolean>({ url: '/project/approval/task/reject', data, suppressBusinessError: true })
    if (result) emitter.emit(APPROVAL_TASK_CHANGED)
    return result
  }
}

export const approveApprovalTask = ProjectApprovalApi.approveApprovalTask
export const rejectApprovalTask = ProjectApprovalApi.rejectApprovalTask
