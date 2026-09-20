import { request } from '@/utils/request'

import type { ApprovalTrace } from '@/api/approvalTrace'
import type { PageParams, PageResult } from '@/api/mobileReport'

export type PlanApprovalAction = 'EDIT' | 'SUBMIT' | 'DELETE' | 'WITHDRAW' | 'CHANGE'

export interface PlanApprovalQuery extends PageParams {
  planNo?: string
  projectId?: string
  planType?: string
  status?: string
}

export interface PlanPurchaseItem {
  projectId?: string
  projectName?: string
  id?: string
  materialId: string
  materialName?: string
  unit?: string
  qty: string
  unitPrice: string
}
export const isPurchasePlan = (value: string) => value.trim() === 'purchase' || value.trim() === '采购'
export const purchaseItemsError = (items: PlanPurchaseItem[]) => items.length > 500 ? '采购明细最多 500 行' : BigInt(purchaseAmount(items).replace('.', '')) >= 1000000000000000000n ? '采购总金额须小于 10000000000000000 元' : !items.length || items.some(item =>
  !/^[1-9]\d*$/.test(String(item.projectId)) || !/^[1-9]\d*$/.test(String(item.materialId)) || !/^\d{1,14}(?:\.\d{1,4})?$/.test(String(item.qty)) || Number(item.qty) <= 0 ||
  !/^\d{1,16}(?:\.\d{1,2})?$/.test(String(item.unitPrice))
) ? '请选择项目及档案物料，采购数量须大于零且最多四位小数，单价不得小于零且最多两位小数' : ''

export interface PlanApproval {
  availableActions?: PlanApprovalAction[]
  id: string
  planNo: string
  projectId?: string
  projectName?: string
  sourceId?: string
  purchaseItems?: PlanPurchaseItem[]
  planType: string
  supplier?: string
  amount?: string
  budget?: string
  status?: string
  processInstanceId?: string
  applicantUserId?: string
  applicantUserName?: string
  applicantDeptId?: string
  applicantDeptName?: string
  submitTime?: string
  approveTime?: string
  content?: string
  reason?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
  createTime?: string
}

export interface PlanApprovalSaveReq {
  planNo: string
  id?: string
  projectId?: string
  sourceId?: string
  purchaseItems?: PlanPurchaseItem[]
  planType: string
  supplier?: string
  amount?: string
  budget?: string
  content?: string
  reason?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

type CreatedPlanApprovalId = string | number

export const createPlanApproval = (data: PlanApprovalSaveReq) => {
  return request.post<CreatedPlanApprovalId>({
    url: '/project/plan-approval/create',
    data
  })
}

export const updatePlanApproval = (data: PlanApprovalSaveReq & { id: string }) => {
  return request.put<boolean>({
    url: '/project/plan-approval/update',
    data
  })
}

export const submitPlanApproval = (id: string) => {
  return request.post<boolean>({
    url: '/project/plan-approval/submit',
    data: { id }
  })
}

export const getMyPlanApprovalPage = (params: PlanApprovalQuery) => {
  return request.get<PageResult<PlanApproval>>({
    url: '/project/plan-approval/my-page',
    params
  })
}

export const getPlanApproval = (id: string) => {
  return request.get<PlanApproval>({
    url: '/project/plan-approval/get',
    params: { id }
  })
}

export const deletePlanApproval = (id: string) => {
  return request.delete<boolean>({
    url: '/project/plan-approval/delete',
    params: { id }
  })
}

export const withdrawPlanApproval = (id: string, reason: string) => {
  return request.post<boolean>({
    url: '/project/plan-approval/withdraw',
    params: { id, reason }
  })
}

export const getPlanApprovalTrace = (id: string) => {
  return request.get<ApprovalTrace>({
    url: '/project/approval/trace/plan-approval',
    params: { id }
  })
}

export const uploadPlanApprovalAttachment = (file: File, onProgress?: (progress: number) => void) => {
  return request.upload<string>({
    url: '/infra/file/upload',
    file,
    directory: 'project/plan-approval',
    onProgress
  })
}

// 每行四舍五入到分后累加，与后端金额口径一致。
export const purchaseAmount = (items: PlanPurchaseItem[]) => {
  const cents = items.reduce((sum, item) => {
    if (!/^\d{1,14}(?:\.\d{1,4})?$/.test(String(item.qty)) || !/^\d{1,16}(?:\.\d{1,2})?$/.test(String(item.unitPrice))) return sum
    const [qtyWhole, qtyFraction = ''] = String(item.qty).split('.')
    const [priceWhole, priceFraction = ''] = String(item.unitPrice).split('.')
    const qty = BigInt(qtyWhole + qtyFraction.padEnd(4, '0'))
    const price = BigInt(priceWhole + priceFraction.padEnd(2, '0'))
    return sum + (qty * price + 5000n) / 10000n
  }, 0n)
  return `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
}
