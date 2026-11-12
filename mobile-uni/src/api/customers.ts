import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

type RawPage<T> = { list?: T[]; records?: T[]; total?: number }
export interface PageResult<T> { list: T[]; total: number }

const id = (value: unknown, node: string): string => {
  const normalized = normalizeLongId(value)
  if (!normalized) throw new Error(`${node}：服务返回了无效编号`)
  return normalized
}
const page = <T>(value: RawPage<T>): PageResult<T> => ({ list: value.list || value.records || [], total: Number(value.total || 0) })

export interface Customer {
  id: string
  customerName: string
  customerDate: unknown
  createTime?: unknown
  projectCount?: number
  totalCostAmount?: string
  profitAmount?: string
}

type RawCustomer = Omit<Customer, 'id'> & { id: unknown }
const customer = (value: RawCustomer): Customer => ({ ...value, id: id(value.id, '客户档案读取') })

export interface CustomerProject {
  id: string
  projectCode: string
  projectName: string
  projectType: string
  status: string
  productName?: string
  productQty?: string
  productUnit?: string
  receivedAmount?: string
  totalCostAmount?: string
  profitAmount?: string
}

type RawCustomerProject = Omit<CustomerProject, 'id'> & { id: unknown }
const customerProject = (value: RawCustomerProject): CustomerProject => ({ ...value, id: id(value.id, '客户所属项目读取') })

export interface CustomerSave { customerName: string; customerDate: string }

export const getCustomerPage = async (query: Record<string, string | number | undefined>) => {
  const result = page(await request<RawPage<RawCustomer>>({ url: '/project/customer/page', query, businessNode: '客户列表读取' }))
  return { ...result, list: result.list.map(customer) }
}

export const getCustomer = async (customerId: string) => customer(await request<RawCustomer>({
  url: '/project/customer/get', query: { id: customerId }, businessNode: '客户详情读取'
}))

export const getCustomerProjectPage = async (query: { customerId: string; pageNo: number; pageSize: number }) => {
  const result = page(await request<RawPage<RawCustomerProject>>({ url: '/project/customer/project-page', query, businessNode: '客户所属项目读取' }))
  return { ...result, list: result.list.map(customerProject) }
}

export const createCustomer = (data: CustomerSave) => request<string>({
  url: '/project/customer/create', method: 'POST', data, businessNode: '客户新增', preventDuplicate: true
})

export const updateCustomer = (data: CustomerSave & { id: string }) => request<boolean>({
  url: '/project/customer/update', method: 'PUT', data, businessNode: '客户修改', preventDuplicate: true
})

export const getCustomerOptions = async (): Promise<Array<{ id: string; customerName: string }>> => {
  const values = await request<Array<{ id: unknown; customerName: string }>>({
    url: '/project/customer/simple-list', businessNode: '客户选择读取'
  })
  if (!Array.isArray(values)) throw new Error('客户选择读取：返回数据格式异常')
  return values.map(value => ({ id: id(value.id, '客户选择读取'), customerName: value.customerName }))
}
