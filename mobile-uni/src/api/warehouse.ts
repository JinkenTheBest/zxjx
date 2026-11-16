import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export interface MaterialWarehouseOption {
  id: string
  code: string
  name: string
  status: number
}

export interface MaterialWarehouseStock {
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  materialId: string
  materialName: string
  materialCode?: string
  specModel?: string
  unit: string
  currentStock: number | string
  availableStock: number | string
}

export const warehouseFailure = (cause: unknown, node: string): string => {
  const message = (cause as { message?: unknown })?.message
  return typeof message === 'string' && /^(领料|仓库)/.test(message) && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message)
    ? message : `${node}失败：请核对网络、权限或接口提示后重试`
}

const objectValue = (value: unknown): value is Record<string, unknown> => !!value && typeof value === 'object' && !Array.isArray(value)
const namedValue = (value: unknown): value is string => typeof value === 'string' && !!value.trim()
const stockQuantity = (value: unknown): value is number | string => typeof value === 'number'
  ? Number.isFinite(value) && value >= 0 : typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value)
const requiredId = (value: unknown, node: string): string => {
  const id = normalizeLongId(value)
  if (!id) throw new Error(`${node}失败：仓库或物料编号无效`)
  return id
}

export const getMaterialWarehouseOptions = async (): Promise<MaterialWarehouseOption[]> => {
  const node = '领料仓库读取'
  try {
    const raw = await request<unknown>({ url: '/project/warehouse/simple-list', businessNode: node })
    if (!Array.isArray(raw)) throw new Error(`${node}失败：服务返回的仓库列表格式无效`)
    return raw.map((item) => {
      if (!objectValue(item) || !namedValue(item.code) || !namedValue(item.name) || (item.status !== 0 && item.status !== 1)) {
        throw new Error(`${node}失败：服务返回的仓库资料不完整或无效`)
      }
      return { id: requiredId(item.id, node), code: item.code, name: item.name, status: item.status }
    })
  } catch (cause) { throw new Error(warehouseFailure(cause, node)) }
}

const readStock = (raw: unknown, node: string, warehouseId: string, materialId?: string): MaterialWarehouseStock => {
  if (!objectValue(raw) || !namedValue(raw.warehouseCode) || !namedValue(raw.warehouseName) || !namedValue(raw.materialName)
    || typeof raw.unit !== 'string' || !stockQuantity(raw.currentStock) || !stockQuantity(raw.availableStock)) {
    throw new Error(`${node}失败：服务返回的库存资料不完整或无效`)
  }
  const resultWarehouseId = requiredId(raw.warehouseId, node)
  const resultMaterialId = requiredId(raw.materialId, node)
  if (resultWarehouseId !== warehouseId || (materialId && resultMaterialId !== materialId)) {
    throw new Error(`${node}失败：返回库存与所选仓库或物料不匹配`)
  }
  return { warehouseId: resultWarehouseId, warehouseCode: raw.warehouseCode, warehouseName: raw.warehouseName,
    materialId: resultMaterialId, materialName: raw.materialName, unit: raw.unit,
    materialCode: typeof raw.materialCode === 'string' ? raw.materialCode : undefined,
    specModel: typeof raw.specModel === 'string' ? raw.specModel : undefined,
    currentStock: raw.currentStock, availableStock: raw.availableStock }
}

export const getMaterialWarehouseStock = async (warehouseId: string, materialId: string): Promise<MaterialWarehouseStock> => {
  const node = '领料仓库库存查询'
  const selectedWarehouseId = requiredId(warehouseId, node)
  const selectedMaterialId = requiredId(materialId, node)
  try {
    const raw = await request<unknown>({ url: '/project/warehouse/stock', query: { warehouseId: selectedWarehouseId, materialId: selectedMaterialId, requisition: true }, businessNode: node })
    return readStock(raw, node, selectedWarehouseId, selectedMaterialId)
  } catch (cause) { throw new Error(warehouseFailure(cause, node)) }
}

export const getMaterialWarehouseStockPage = async (warehouseId: string, pageNo: number, keyword: string) => {
  const node = '领料本仓物料查询', selectedWarehouseId = requiredId(warehouseId, node)
  try {
    const raw = await request<unknown>({ url: '/project/warehouse/stock-page',
      query: { warehouseId: selectedWarehouseId, pageNo, pageSize: 20, requisition: true, ...(keyword.trim() ? { keyword: keyword.trim() } : {}) }, businessNode: node })
    if (!objectValue(raw) || !Array.isArray(raw.list) || typeof raw.total !== 'number' || !Number.isSafeInteger(raw.total) || raw.total < 0) {
      throw new Error(`${node}失败：服务返回的物料列表格式无效`)
    }
    return { list: raw.list.map(item => readStock(item, node, selectedWarehouseId)), total: raw.total }
  } catch (cause) { throw new Error(warehouseFailure(cause, node)) }
}
