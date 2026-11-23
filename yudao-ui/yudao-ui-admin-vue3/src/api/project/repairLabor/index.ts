import request from '@/config/axios'

export interface RepairLaborRow {
  id: string
  projectId: string
  ownerDeptId?: string
  ownerDeptName?: string
  ownerUserId?: string
  ownerUserName?: string
  amount: string
  taxRate?: string
  netAmount?: string | null
  feeDate: string | number[]
  operatorUserId: string
  operatorName?: string
  createTime: string | number[]
}
export interface RepairLaborSummary { totalAmount: string; locked: boolean; lockReason?: string }
export interface RepairLaborCreate { projectId: string; ownerDeptId: string; ownerUserId: string; amount: string; taxRate: string; feeDate: string; requestId: string }
export const RepairLaborApi = {
  summary: (projectId: string) => request.get<RepairLaborSummary>({ url: '/project/repair-labor/summary', params: { projectId }, suppressBusinessError: true }),
  page: (projectId: string, pageNo: number) => request.get<{ list: RepairLaborRow[]; total: number }>({ url: '/project/repair-labor/page', params: { projectId, pageNo, pageSize: 10 }, suppressBusinessError: true }),
  create: (data: RepairLaborCreate) => request.post<string>({ url: '/project/repair-labor/create', data, suppressBusinessError: true })
}
