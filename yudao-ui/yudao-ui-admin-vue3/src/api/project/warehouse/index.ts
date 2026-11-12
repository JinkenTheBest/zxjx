import request from '@/config/axios'

// 与仓库 navigation-list/get 的只读准入一致；不授予档案维护或业务写入权限。
export const WAREHOUSE_NAVIGATION_PERMISSIONS = [
  'project:warehouse:query',
  'project:product-inbound:query', 'project:product-inbound:create', 'project:product-inbound:update',
  'project:product-outbound:query', 'project:product-outbound:create', 'project:product-outbound:update',
  'project:material:query', 'project:stock-ledger:query'
]

export const normalizeWarehouseId = (value: unknown): string | undefined => {
  const id = typeof value === 'string' ? value : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  return /^[1-9]\d{0,18}$/.test(id) && (id.length < 19 || id <= '9223372036854775807') ? id : undefined
}

export interface ProjectWarehouseVO {
  id: string
  code: string
  name: string
  status: number
  initialPriceRequired?: boolean
  createTime?: string | number | number[]
}

export interface ProjectWarehousePageReqVO extends PageParam {
  name?: string
  status?: number
}

export interface ProjectWarehouseSaveReqVO {
  name: string
  initialPriceRequired?: boolean
}

export const ProjectWarehouseApi = {
  getWarehousePage: (params: ProjectWarehousePageReqVO) =>
    request.get<PageResult<ProjectWarehouseVO[]>>({ url: '/project/warehouse/page', params, suppressBusinessError: true }),

  getWarehouse: (id: string) =>
    request.get<ProjectWarehouseVO>({ url: '/project/warehouse/get', params: { id }, suppressBusinessError: true }),

  getWarehouseSimpleList: () =>
    request.get<ProjectWarehouseVO[]>({ url: '/project/warehouse/simple-list', suppressBusinessError: true }),

  getWarehouseNavigationList: async (): Promise<ProjectWarehouseVO[]> => {
    const data = await request.get<ProjectWarehouseVO[]>({ url: '/project/warehouse/navigation-list', suppressBusinessError: true })
    if (!Array.isArray(data)) throw new Error('仓库目录加载失败：返回目录格式异常')
    return data.map(warehouse => {
      const id = normalizeWarehouseId(warehouse?.id)
      if (!id || !warehouse.name?.trim() || ![0, 1].includes(warehouse.status)) throw new Error('仓库目录加载失败：仓库基础资料异常')
      return { ...warehouse, id }
    })
  },

  createWarehouse: (data: ProjectWarehouseSaveReqVO) =>
    request.post<string | number>({ url: '/project/warehouse/create', data: { name: data.name, initialPriceRequired: data.initialPriceRequired }, suppressBusinessError: true }),

  updateWarehouse: (data: ProjectWarehouseSaveReqVO & { id: string }) =>
    request.put<boolean>({ url: '/project/warehouse/update', data: { id: data.id, name: data.name, initialPriceRequired: data.initialPriceRequired }, suppressBusinessError: true }),

  updateWarehouseStatus: async (data: { id: string; status: 0 | 1 }): Promise<boolean> => {
    const id = normalizeWarehouseId(data.id)
    if (!id) throw new Error('仓库启停失败：仓库标识无效')
    if (data.status !== 0 && data.status !== 1) throw new Error('仓库启停失败：目标状态必须为可用或停用')
    const result = await request.put<boolean>({ url: '/project/warehouse/update-status', data: { id, status: data.status }, suppressBusinessError: true })
    if (result !== true) throw new Error('仓库启停失败：未确认保存结果')
    return true
  }
}
