import { request } from '@/platform/request'
import { normalizeLongId } from '@/domain/longId'

export type ContractLongId = string

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export interface ContractQuery {
  pageNo: number
  pageSize: number
  contractNo?: string
  customerId?: string
  status?: 'active' | 'voided'
}

export interface ContractSaveRequest {
  contractNo: string
  customerId?: string | null
  attachmentUrls?: string[]
  remark?: string
  customData?: Record<string, unknown>
}

export interface Contract {
  id: ContractLongId
  customerName?: string
  contractNo: string
  customerId?: string | null
  contractAmount?: string | number | null
  attachmentUrls?: string[]
  status: 'active' | 'voided'
  remark?: string
  customData?: Record<string, unknown>
  projectIds: ContractLongId[]
  projectNames?: Record<string, string>
  createTime?: string
  updateTime?: string
}

type ContractResponse = Omit<Contract, 'id' | 'projectIds' | 'customerId'> & { customerId?: string | number | null; id: string | number; projectIds?: Array<string | number> }

const normalizeId = (value: unknown): ContractLongId => {
  const id = normalizeLongId(value)
  if (!id) throw new Error('合同读取：服务返回了无效编号')
  return id
}

const normalizeContract = (value: ContractResponse): Contract => ({
  ...value,
  id: normalizeId(value.id),
  customerId: value.customerId == null ? undefined : normalizeId(value.customerId),
  projectIds: (value.projectIds || []).map(normalizeId)
})

export const getContractPage = async (params: ContractQuery): Promise<PageResult<Contract>> => {
  const page = await request<PageResult<ContractResponse>>({ url: '/project/mobile/contract/page', query: { ...params }, businessNode: '合同列表读取' })
  return { ...page, list: page.list?.map(normalizeContract), records: page.records?.map(normalizeContract) }
}

export const getContract = async (id: ContractLongId): Promise<Contract> => normalizeContract(await request<ContractResponse>({
  url: '/project/mobile/contract/get', query: { id }, businessNode: '合同详情读取'
}))

export const createContract = (data: ContractSaveRequest) => request<ContractLongId>({
  url: '/project/mobile/contract/create', method: 'POST', data, businessNode: '合同创建', preventDuplicate: true
})

export const updateContract = (id: ContractLongId, data: ContractSaveRequest) => request<boolean>({
  url: '/project/mobile/contract/update', method: 'PUT', query: { id }, data, businessNode: '合同更新', preventDuplicate: true
})

export const voidContract = (id: ContractLongId) => request<boolean>({
  url: '/project/mobile/contract/void', method: 'PUT', query: { id }, businessNode: '合同作废', preventDuplicate: true
})

export const bindProjectToContract = (contractId: ContractLongId, projectId: ContractLongId) => request<boolean>({
  url: '/project/mobile/contract/bind', method: 'PUT', data: { contractId, projectId }, businessNode: '合同项目归集', preventDuplicate: true
})

export const unbindProjectFromContract = (projectId: ContractLongId, reason: string) => request<boolean>({
  url: '/project/mobile/contract/unbind', method: 'PUT', data: { projectId, reason }, businessNode: '合同项目移出', preventDuplicate: true
})

export const transferProjectContract = (projectId: ContractLongId, targetContractId: ContractLongId, reason: string) => request<boolean>({
  url: '/project/mobile/contract/transfer', method: 'PUT', data: { projectId, targetContractId, reason }, businessNode: '合同项目转移', preventDuplicate: true
})

export interface ProjectOption {
  id: string
  projectCode: string
  projectName: string
}

export const getProjectOptions = async (keyword = ''): Promise<ProjectOption[]> => {
  const page = await request<PageResult<Omit<ProjectOption, 'id'> & { id: string | number }>>({
    url: '/project/mobile/project-option/page',
    query: { pageNo: 1, pageSize: 50, ...(keyword.trim() ? { keyword: keyword.trim() } : {}) },
    businessNode: '项目选项读取'
  })
  return (page.list || page.records || []).map((item) => ({ ...item, id: normalizeId(item.id) }))
}
