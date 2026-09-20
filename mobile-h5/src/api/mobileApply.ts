import type { PlanPurchaseItem } from './mobilePlanApproval'
import { request } from '@/utils/request'

import type { PageParams, PageResult } from '@/api/mobileReport'

export type ApplyType = 'cost_apply' | 'material_requisition' | 'plan_approval'
export type ProjectApplicationAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface CostApplyQuery extends PageParams {
  applyNo?: string
  projectId?: string
  costType?: string
  approvalStatus?: string
}

export interface CostApplyCreateReq {
  applyNo: string
  projectId: string
  costType: string
  amount: string
  occurDate: string
  description?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
}

export interface CostApply extends Omit<CostApplyCreateReq, 'projectId' | 'amount'> {
  availableActions?: ProjectApplicationAction[]
  projectName?: string
  id: string
  projectId: string
  planApprovalId?: string
  planApprovalNo?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  rootApplyId?: string
  parentApplyId?: string
  amount: string
  versionNo?: number
  latestFlag?: boolean
  processInstanceId?: string
  approvalStatus?: string
  createTime?: string
}

export interface MaterialRequisitionQuery extends PageParams {
  projectId?: string
  approvalStatus?: string
}

export interface MaterialRequisitionItemReq {
  materialId: string
  qty: string
  unitPrice?: string
  remark?: string
}

export interface MaterialRequisitionCreateReq {
  requisitionNo: string
  projectId: string
  reason?: string
  aiRiskLevel?: string
  customData?: Record<string, unknown>
  items: MaterialRequisitionItemReq[]
}

export interface MaterialRequisitionUpdateReq extends MaterialRequisitionCreateReq {
  id: string
}

export interface MaterialRequisitionItem extends MaterialRequisitionItemReq {
  materialName?: string
  id?: string
  requisitionId?: string
  amount?: string
}

export interface MaterialRequisition extends Omit<MaterialRequisitionCreateReq, 'items'> {
  availableActions?: ProjectApplicationAction[]
  projectName?: string
  itemCount?: number
  id: string
  planApprovalId?: string
  planApprovalNo?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  rootApplyId?: string
  parentApplyId?: string
  versionNo?: number
  latestFlag?: boolean
  processInstanceId?: string
  approvalStatus?: string
  createTime?: string
  items?: MaterialRequisitionItem[]
}

export interface ApprovalTaskQuery extends PageParams {
  applicationType?: ApplyType
}

export interface ApprovalTask {
  projectName?: string
  taskId?: string
  taskName?: string
  processInstanceId: string
  taskDefinitionKey?: string
  status?: number
  reason?: string
  createTime?: string
  endTime?: string
  durationInMillis?: string
  applicationType: ApplyType
  applicationId: string
  rootApplicationId?: string
  parentApplicationId?: string
  versionNo?: number
  latestFlag?: boolean
  applicationNo?: string
  projectId?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  approvalStatus?: string
  aiRiskLevel?: string
  amount?: string
}

export interface ApprovalApplicationVersion {
  projectName?: string
  applicationType: ApplyType
  applicationId: string
  rootApplicationId?: string
  parentApplicationId?: string
  versionNo?: number
  latestFlag?: boolean
  applicationNo?: string
  projectId?: string
  approvalStatus?: string
  processInstanceId?: string
  amount?: string
}

export interface ApprovalHistoryTask {
  id?: string
  name?: string
  processInstanceId?: string
  taskDefinitionKey?: string
  status?: number
  reason?: string
  createTime?: string
  endTime?: string
  durationInMillis?: string
}

export interface ApprovalAiResult {
  id?: string
  taskId?: string
  bizType?: string
  bizId?: string
  riskLevel?: string
  summary?: string
  resultJson?: Record<string, unknown>
  evidenceJson?: Record<string, unknown>
  modelName?: string
}

export interface ApprovalTaskDetail {
  application?: ApprovalTask
  materialItems?: MaterialRequisitionItem[]
  purchaseItems?: PlanPurchaseItem[]
  approvalDetail?: unknown
  historyTasks?: ApprovalHistoryTask[]
  versionChain?: ApprovalApplicationVersion[]
  aiResult?: ApprovalAiResult
}

export interface ApprovalActionReq {
  id: string
  reason: string
}

export const getCostApplyPage = (params: CostApplyQuery) => {
  return request.get<PageResult<CostApply>>({
    url: '/project/mobile/cost-apply/page',
    params
  })
}

export const getCostApply = (id: string) => {
  return request.get<CostApply>({
    url: '/project/mobile/cost-apply/get',
    params: { id }
  })
}

export const createCostApply = (data: CostApplyCreateReq) => {
  return request.post<string>({
    url: '/project/mobile/cost-apply/create',
    data
  })
}

export const submitCostApply = (id: string) => {
  return request.post<boolean>({
    url: '/project/mobile/cost-apply/submit',
    data: { id }
  })
}

export const getCostApplyVersionChain = (id: string) => {
  return request.get<CostApply[]>({
    url: '/project/mobile/cost-apply/version-chain',
    params: { id }
  })
}

export const getMaterialRequisitionPage = (params: MaterialRequisitionQuery) => {
  return request.get<PageResult<MaterialRequisition>>({
    url: '/project/mobile/material-requisition/page',
    params
  })
}

export const getMaterialRequisition = (id: string) => {
  return request.get<MaterialRequisition>({
    url: '/project/mobile/material-requisition/get',
    params: { id }
  })
}

export const createMaterialRequisition = (data: MaterialRequisitionCreateReq) => {
  return request.post<string>({
    url: '/project/mobile/material-requisition/create',
    data
  })
}

export const deleteCostApply = (id: string) => {
  return request.delete<boolean>({ url: '/project/mobile/cost-apply/delete', params: { id } })
}

export const withdrawCostApply = (id: string, reason: string) => {
  return request.post<boolean>({
    url: '/project/mobile/cost-apply/withdraw',
    params: { id, reason }
  })
}

export const updateMaterialRequisition = ({ id, ...data }: MaterialRequisitionUpdateReq) => {
  return request.put<boolean>({
    url: '/project/mobile/material-requisition/update',
    params: { id },
    data
  })
}

export const submitMaterialRequisition = (id: string) => {
  return request.post<boolean>({
    url: '/project/mobile/material-requisition/submit',
    data: { id }
  })
}

export const deleteMaterialRequisition = (id: string) => {
  return request.delete<boolean>({
    url: '/project/mobile/material-requisition/delete',
    params: { id }
  })
}

export const withdrawMaterialRequisition = (id: string, reason: string) => {
  return request.post<boolean>({
    url: '/project/mobile/material-requisition/withdraw',
    params: { id, reason }
  })
}

export const getMaterialRequisitionVersionChain = (id: string) => {
  return request.get<MaterialRequisition[]>({
    url: '/project/mobile/material-requisition/version-chain',
    params: { id }
  })
}

export const getApprovalTodoPage = (params: ApprovalTaskQuery) => {
  return request.get<PageResult<ApprovalTask>>({
    url: '/project/approval/task/todo-page',
    params
  })
}

export const getApprovalDonePage = (params: ApprovalTaskQuery) => {
  return request.get<PageResult<ApprovalTask>>({
    url: '/project/approval/task/done-page',
    params
  })
}

export const getApprovalTaskDetail = (processInstanceId: string, taskId?: string) => {
  return request.get<ApprovalTaskDetail>({
    url: '/project/approval/task/detail',
    params: { processInstanceId, taskId }
  })
}

export const approveApprovalTask = (data: ApprovalActionReq) => {
  return request.put<boolean>({
    url: '/project/approval/task/approve',
    data
  })
}

export const rejectApprovalTask = (data: ApprovalActionReq) => {
  return request.put<boolean>({
    url: '/project/approval/task/reject',
    data
  })
}
