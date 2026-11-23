import request from '@/config/axios'
export interface FreightAllocation {
  id?: string | number
  projectId: string | number
  projectCode?: string
  projectName?: string
  allocatedAmount: string
  taxRate?: string | null
  netAllocatedAmount?: string | null
  effectiveAllocatedAmount?: string | null
}
export interface FreightVO {
  id: string | number
  occurDate: string
  direction: string
  totalAmount: string
  effectiveTotalAmount?: string | null
  attachmentUrls: string[]
  allocations: FreightAllocation[]
  operatorUserId: string | number
  operatorName?: string
  createTime: string
}
export interface FreightCreate {
  requestId: string
  occurDate: string
  direction: string
  totalAmount: string
  attachmentUrls: string[]
  allocations: Pick<FreightAllocation, 'projectId' | 'allocatedAmount' | 'taxRate'>[]
}
export const FreightApi = {
  create: (data: FreightCreate): Promise<string | number> => request.post({ url: '/project/freight/create', data }),
  get: (id: string | number): Promise<FreightVO> => request.get({ url: '/project/freight/get', params: { id } }),
  page: (params: { pageNo: number; pageSize: number; projectId?: string | number; direction?: string; startDate?: string; endDate?: string }): Promise<{ list: FreightVO[]; total: number }> =>
    request.get({ url: '/project/freight/page', params })
}
