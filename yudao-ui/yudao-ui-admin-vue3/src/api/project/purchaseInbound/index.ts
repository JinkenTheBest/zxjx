import request from '@/config/axios'
import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'

export interface PurchaseCapacity extends ProjectPlanPurchaseItem {
  id: string
  projectId?: string
  projectName?: string
  receivedQty: string
  remainingQty: string
}
export interface PurchaseInboundItem {
  id?: string
  planItemId: string
  projectId?: string
  projectName?: string
  materialId?: string
  materialName?: string
  unit?: string
  qty: string
  unitPrice?: string
}
export interface PurchaseInbound {
  id?: string
  inboundNo: string
  projectId: string
  projectName?: string
  planApprovalId: string
  planNo?: string
  inboundDate: string
  remark?: string
  status?: string
  items: PurchaseInboundItem[]
}
const url = '/project/purchase-inbound'
export const PurchaseInboundApi = {
  page: (params: { pageNo: number; pageSize: number; projectId?: string; inboundNo?: string; status?: string }) => request.get<PageResult<PurchaseInbound[]>>({ url: `${url}/page`, params }),
  get: (id: string) => request.get<PurchaseInbound>({ url: `${url}/get`, params: { id } }),
  planProjects: (planApprovalId: string) => request.get<{ id: string; projectName: string }[]>({ url: `${url}/plan-projects`, params: { planApprovalId } }),
  planItems: (planApprovalId: string, projectId: string) => request.get<PurchaseCapacity[]>({ url: `${url}/plan-items`, params: { planApprovalId, projectId } }),
  create: (data: PurchaseInbound) => request.post<string | number>({ url: `${url}/create`, data }),
  update: (data: PurchaseInbound) => request.put<boolean>({ url: `${url}/update`, data }),
  delete: (id: string) => request.delete<boolean>({ url: `${url}/delete`, params: { id } }),
  confirm: (id: string) => request.post<boolean>({ url: `${url}/confirm`, params: { id } }),
  reverse: (id: string, reason: string) => request.post<boolean>({ url: `${url}/reverse`, params: { id, reason } })
}
