import request from '@/config/axios'
import { normalizeWarehouseId } from './index'

export interface ProjectWarehouseStockVO {
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  materialId: string
  materialCode?: string
  materialName: string
  specModel?: string
  unit: string
  currentStock: number | string
  availableStock: number | string
  safeStock?: string | null
}

export const ProjectWarehouseStockApi = {
  getStockPage: async (params: PageParam & { warehouseId: string; keyword?: string; requisition?: boolean }): Promise<PageResult<ProjectWarehouseStockVO[]>> => {
    const result = await request.get<PageResult<ProjectWarehouseStockVO[]>>({
      url: '/project/warehouse/stock-page', params, suppressBusinessError: true
    })
    if (!Array.isArray(result?.list)) throw new Error('本仓库存加载失败：返回库存列表格式异常')
    const list = result.list.map(row => {
      const warehouseId = normalizeWarehouseId(row?.warehouseId)
      const materialId = normalizeWarehouseId(row?.materialId)
      if (!warehouseId || !materialId) throw new Error('本仓库存加载失败：仓库或物料标识无效，请刷新后重试')
      return { ...row, warehouseId, materialId }
    })
    return { ...result, list }
  },
  getStock: async (warehouseId: string, materialId: string, requisition = false): Promise<ProjectWarehouseStockVO> => {
    const result = await request.get<ProjectWarehouseStockVO>({
      url: '/project/warehouse/stock',
      params: { warehouseId, materialId, ...(requisition ? { requisition } : {}) },
      suppressBusinessError: true
    })
    return { ...result, warehouseId: String(result.warehouseId), materialId: String(result.materialId) }
  }
}
