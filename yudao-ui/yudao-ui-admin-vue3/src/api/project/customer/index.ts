import request from '@/config/axios'

export interface ProjectCustomerVO {
  id: string
  customerName: string
  customerDate: string | number[]
  createTime?: string
  projectCount: number
  totalCostAmount: string
  profitAmount: string
}

export interface ProjectCustomerProjectVO {
  id: string
  projectCode: string
  projectName: string
  projectType: string
  status: string
  productName?: string
  productQty?: string
  productUnit?: string
  receivedAmount: string
  totalCostAmount: string
  profitAmount: string
}

export interface ProjectCustomerSaveReqVO {
  id?: string
  customerName: string
  customerDate: string
}

export interface ProjectCustomerPageReqVO extends PageParam {
  customerName?: string
}

export interface ProjectCustomerSimpleVO {
  id: string
  customerName: string
}

export const ProjectCustomerApi = {
  getCustomerProjectPage: (params: PageParam & { customerId: string }) =>
    request.get<PageResult<ProjectCustomerProjectVO[]>>({ url: '/project/customer/project-page', params, suppressBusinessError: true }),
  getCustomerPage: (params: ProjectCustomerPageReqVO) =>
    request.get<PageResult<ProjectCustomerVO[]>>({ url: '/project/customer/page', params, suppressBusinessError: true }),

  getCustomer: (id: string) =>
    request.get<ProjectCustomerVO>({ url: '/project/customer/get', params: { id }, suppressBusinessError: true }),

  getCustomerSimpleList: () =>
    request.get<ProjectCustomerSimpleVO[]>({ url: '/project/customer/simple-list' }),

  createCustomer: (data: ProjectCustomerSaveReqVO) =>
    request.post<string | number>({ url: '/project/customer/create', data, suppressBusinessError: true }),

  updateCustomer: (data: ProjectCustomerSaveReqVO) =>
    request.put<boolean>({ url: '/project/customer/update', data, suppressBusinessError: true })
}
