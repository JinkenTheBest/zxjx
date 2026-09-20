import type { PlanPurchaseItem } from './mobilePlanApproval'
import { request } from '@/utils/request'
import type { PageResult } from '@/api/mobileReport'
import type {
  ProjectApplicationAction,
  MaterialRequisitionItem,
} from '@/api/mobileApply'
import type {
  AcceptanceApplication,
  AcceptanceRecord,
} from '@/api/mobileAcceptance'
import type { ApprovalTrace } from '@/api/approvalTrace'

export type ApplicationKind = 'cost' | 'material' | 'plan'
export const applicationDefinitions = {
  cost: {
    title: '费用申请',
    endpoint: 'cost-apply',
    path: '/business/cost-applications',
    numberKey: 'applyNo',
  },
  material: {
    title: '领料申请',
    endpoint: 'material-requisition',
    path: '/business/material-applications',
    numberKey: 'requisitionNo',
  },
  plan: {
    title: '计划申请',
    endpoint: 'plan-approval',
    path: '/business/plan-applications',
    numberKey: 'planNo',
  },
} as const

export interface BusinessApplication {
  id: string
  projectId?: string
  projectName?: string
  applyNo?: string
  requisitionNo?: string
  planNo?: string
  planApprovalId?: string
  planApprovalNo?: string
  sourceId?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  availableActions?: ProjectApplicationAction[]
  approvalStatus?: string
  status?: string
  versionNo?: number
  latestFlag?: boolean
  costType?: string
  amount?: string
  occurDate?: string
  description?: string
  reason?: string
  purchaseItems?: PlanPurchaseItem[]
  planType?: string
  supplier?: string
  budget?: string
  content?: string
  remark?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  aiRiskLevel?: string
  items?: MaterialRequisitionItem[]
  createTime?: string
}

const base = (kind: ApplicationKind) =>
  `/project/${applicationDefinitions[kind].endpoint}`
export const getBusinessApplications = (
  kind: ApplicationKind,
  params: object,
) =>
  request.get<PageResult<BusinessApplication>>({
    url: `${base(kind)}/page`,
    params,
  })
export const getBusinessApplication = (kind: ApplicationKind, id: string) =>
  request.get<BusinessApplication>({
    url: `${base(kind)}/get`,
    params: { id },
  })
export const getBusinessApplicationTrace = (
  kind: ApplicationKind,
  id: string,
) =>
  request.get<ApprovalTrace>({
    url: `/project/approval/trace/${applicationDefinitions[kind].endpoint}`,
    params: { id },
  })
export const getBusinessApplicationVersions = (
  kind: Exclude<ApplicationKind, 'plan'>,
  id: string,
) =>
  request.get<BusinessApplication[]>({
    url: `${base(kind)}/version-chain`,
    params: { id },
  })
export const saveBusinessApplication = (
  kind: ApplicationKind,
  mode: 'create' | 'update' | 'change',
  data: object,
) => {
  if (mode === 'update')
    return request.put<boolean>({ url: `${base(kind)}/update`, data })
  return request.post<string | number>({ url: `${base(kind)}/${mode}`, data })
}
export const submitBusinessApplication = (kind: ApplicationKind, id: string) =>
  request.post<boolean>({ url: `${base(kind)}/submit`, data: { id } })
export const deleteBusinessApplication = (kind: ApplicationKind, id: string) =>
  request.delete<boolean>({ url: `${base(kind)}/delete`, params: { id } })
export const withdrawBusinessApplication = (
  kind: ApplicationKind,
  id: string,
  reason: string,
) =>
  request.post<boolean>({
    url: `${base(kind)}/withdraw`,
    params: { id, reason },
  })

export const getBusinessAcceptanceApplication = (id: string) =>
  request.get<AcceptanceApplication>({
    url: '/project/acceptance-application/get',
    params: { id },
  })
export interface AcceptanceProcessRequest {
  id: string
  batchQty: string
  qualifiedQty: string
  unqualifiedQty: string
  problemDesc?: string
  reworkRequirement?: string
  fullRework?: boolean
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}
export const processBusinessAcceptanceApplication = (
  data: AcceptanceProcessRequest,
) =>
  request.post<boolean>({
    url: '/project/acceptance-application/process',
    data,
  })
export const getBusinessAcceptanceRecords = (params: object) =>
  request.get<PageResult<AcceptanceRecord>>({
    url: '/project/acceptance-record/page',
    params,
  })
export const getBusinessAcceptanceRecord = (id: string) =>
  request.get<AcceptanceRecord>({
    url: '/project/acceptance-record/get',
    params: { id },
  })
