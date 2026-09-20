import { request } from '@/utils/request'
import { normalizeLongId, type LongId } from '@/api/mobileReport'

export type ContractLongId = string

export interface ContractQuery {
  pageNo: number
  pageSize: number
  contractNo?: string
  status?: 'active' | 'voided'
}

export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
}

export interface ContractSaveReq {
  contractNo: string
  attachmentUrls?: string[]
  remark?: string
  customData?: Record<string, unknown>
}

export interface Contract {
  id: ContractLongId
  contractNo: string
  attachmentUrls?: string[]
  status: 'active' | 'voided'
  remark?: string
  customData?: Record<string, unknown>
  projectIds: ContractLongId[]
  projectNames?: Record<string, string>
  createTime?: string
  updateTime?: string
}

type ContractResponse = Omit<Contract, 'id' | 'projectIds'> & {
  id: LongId
  projectIds?: LongId[]
}

export interface ContractBindReq {
  contractId: ContractLongId
  projectId: ContractLongId
}

export interface ContractUnbindReq {
  projectId: ContractLongId
  reason: string
}

export interface ContractTransferReq {
  projectId: ContractLongId
  targetContractId: ContractLongId
  reason: string
}

const normalizeContractId = (value: unknown): ContractLongId => {
  const normalized = normalizeLongId(value)
  if (!normalized) throw new Error('合同响应包含无效 Long ID')
  return normalized
}

const normalizeContract = (value: ContractResponse): Contract => ({
  ...value,
  id: normalizeContractId(value.id),
  projectIds: (value.projectIds ?? []).map(normalizeContractId)
})

export const getContractPage = (params: ContractQuery) => {
  return request.get<PageResult<ContractResponse>>({
    url: '/project/mobile/contract/page',
    params
  }).then((page) => ({
    ...page,
    list: page.list?.map(normalizeContract),
    records: page.records?.map(normalizeContract)
  }))
}

export const getContract = (id: ContractLongId) => {
  return request.get<ContractResponse>({
    url: '/project/mobile/contract/get',
    params: { id }
  }).then(normalizeContract)
}

export const createContract = (data: ContractSaveReq) => {
  return request.post<ContractLongId>({
    url: '/project/mobile/contract/create',
    data
  })
}

export const uploadContractAttachment = (file: File, onProgress?: (progress: number) => void) => {
  return request.upload<string>({
    url: '/infra/file/upload',
    file,
    directory: 'project/contract',
    onProgress
  })
}

export const updateContract = (id: ContractLongId, data: ContractSaveReq) => {
  return request.put<boolean>({
    url: '/project/mobile/contract/update',
    params: { id },
    data
  })
}

export const voidContract = (id: ContractLongId) => {
  return request.put<boolean>({
    url: '/project/mobile/contract/void',
    params: { id }
  })
}

export const bindOrderToContract = (data: ContractBindReq) => {
  return request.put<boolean>({
    url: '/project/mobile/contract/bind',
    data
  })
}

export const unbindOrderFromContract = (data: ContractUnbindReq) => {
  return request.put<boolean>({
    url: '/project/mobile/contract/unbind',
    data
  })
}

export const transferOrderContract = (data: ContractTransferReq) => {
  return request.put<boolean>({
    url: '/project/mobile/contract/transfer',
    data
  })
}
