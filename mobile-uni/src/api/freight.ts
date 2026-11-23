import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

type RawPage<T> = { list?: T[]; records?: T[]; total?: number }

const id = (value: unknown, node: string): string => {
  const normalized = normalizeLongId(value)
  if (!normalized) throw new Error(`${node}：服务返回了无效编号`)
  return normalized
}

export interface FreightAllocation {
  id?: string
  projectId: string
  projectCode?: string
  projectName?: string
  allocatedAmount: string
  taxRate?: string | null
  netAllocatedAmount?: string | null
}
export interface Freight {
  id: string
  occurDate: unknown
  direction: 'INBOUND' | 'OUTBOUND' | string
  totalAmount: string
  effectiveTotalAmount?: string | null
  attachmentUrls: string[]
  allocations: FreightAllocation[]
  operatorUserId: string
  operatorName?: string
  createTime: unknown
}
type RawAllocation = Omit<FreightAllocation, 'id' | 'projectId'> & { id?: unknown; projectId: unknown }
type RawFreight = Omit<Freight, 'id' | 'allocations' | 'operatorUserId'> & { id: unknown; allocations?: RawAllocation[]; operatorUserId: unknown }
export interface FreightQuery { pageNo: number; pageSize: number; projectId?: string; direction?: string; startDate?: string; endDate?: string }
export interface FreightCreate { requestId: string; occurDate: string; direction: string; totalAmount: string; attachmentUrls: string[]; allocations: Array<{ projectId: string; allocatedAmount: string; taxRate: string }> }

const allocation = (value: RawAllocation): FreightAllocation => ({ ...value, id: normalizeLongId(value.id), projectId: id(value.projectId, '运费项目分配读取') })
const record = (value: RawFreight): Freight => ({
  ...value,
  id: id(value.id, '运费读取'),
  operatorUserId: normalizeLongId(value.operatorUserId) || String(value.operatorUserId || ''),
  attachmentUrls: value.attachmentUrls || [],
  allocations: (value.allocations || []).map(allocation)
})

export const getFreightPage = async (query: FreightQuery) => {
  const value = await request<RawPage<RawFreight>>({ url: '/project/freight/page', query: { ...query }, businessNode: '运费列表读取' })
  return { list: (value.list || value.records || []).map(record), total: Number(value.total || 0) }
}
export const getFreight = async (freightId: string) => record(await request<RawFreight>({ url: '/project/freight/get', query: { id: freightId }, businessNode: '运费详情读取' }))
export const createFreight = async (data: FreightCreate): Promise<string> => id(await request<unknown>({ url: '/project/freight/create', method: 'POST', data, businessNode: '运费提交', preventDuplicate: true }), '运费提交')
