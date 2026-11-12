import request from '@/config/axios'
import { normalizeWarehouseId } from './index'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { StockInitializationValidationError, parseInitializationQuantity, parseInitializationPrice, parseInitializationAmount } from '@/utils/stockInitializationDecimal'

export interface StockInitializationReqVO {
  warehouseId: string
  materialId?: string
  materialName?: string
  specModel?: string
  unit?: string
  quantity: string
  unitPrice?: string
}
export interface StockInitializationRespVO extends Omit<StockInitializationReqVO, 'materialId' | 'unitPrice'> {
  materialId: string
  unitPrice: string | null
  initializationId: string
  batchId: string
  stockLedgerId: string
  amount: string | null
  operatorUserId: string
  operateTime: string | number | number[]
}

export const normalizeInitializationInput = (data: StockInitializationReqVO): StockInitializationReqVO => {
  const warehouseId = typeof data.warehouseId === 'string' ? normalizeWarehouseId(data.warehouseId.trim()) : undefined
  const materialId = typeof data.materialId === 'string' ? normalizeWarehouseId(data.materialId.trim()) : undefined
  if (!warehouseId) throw new StockInitializationValidationError('请选择具体仓库')
  const materialName = typeof data.materialName === 'string' ? data.materialName.trim() : ''
  const specModel = typeof data.specModel === 'string' ? data.specModel.trim() : ''
  const unit = typeof data.unit === 'string' ? data.unit.trim() : ''
  if (data.materialId && !materialId) throw new StockInitializationValidationError('请选择具体物料')
  if (!materialId && !materialName) throw new StockInitializationValidationError('请填写名称')
  if (materialId && materialName) throw new StockInitializationValidationError('名称与物料编号不能同时提交')
  if (materialName.length > 200) throw new StockInitializationValidationError('名称不能超过200个字符')
  if (specModel.length > 200) throw new StockInitializationValidationError('规格不能超过200个字符')
  if (unit.length > 32) throw new StockInitializationValidationError('单位不能超过32个字符')
  parseInitializationQuantity(data.quantity)
  const unitPrice = data.unitPrice?.trim() || undefined
  if (unitPrice !== undefined) parseInitializationPrice(unitPrice)
  return { warehouseId, ...(materialId ? { materialId } : { materialName, specModel, unit }), quantity: data.quantity.trim(), unitPrice }
}

export const StockInitializationApi = {
  confirm: async (data: StockInitializationReqVO): Promise<StockInitializationRespVO> => {
    const payload = normalizeInitializationInput(data)
    const result = await request.post<StockInitializationRespVO>({ url: '/project/stock-initialization/confirm', data: payload, suppressBusinessError: true })
    try {
      if (!result || ['initializationId', 'warehouseId', 'materialId', 'batchId', 'stockLedgerId', 'operatorUserId'].some(key => typeof result[key] !== 'string' || !normalizeWarehouseId(result[key]))) throw new Error('确认标识异常')
      if (result.warehouseId !== payload.warehouseId || (payload.materialId !== undefined && result.materialId !== payload.materialId) || !formatDisplayDateTime(result.operateTime, '')) throw new Error('确认归属或时间异常')
      const quantity = parseInitializationQuantity(result.quantity)
      if (quantity !== parseInitializationQuantity(payload.quantity)) throw new Error('确认数量不一致')
      if (payload.unitPrice === undefined) {
        if (result.unitPrice !== null || result.amount !== null) throw new Error('未填单价的确认结果不一致')
      } else {
        const unitPrice = parseInitializationPrice(result.unitPrice)
        if (unitPrice !== parseInitializationPrice(payload.unitPrice) || parseInitializationAmount(result.amount) !== quantity * unitPrice) throw new Error('确认价格或金额不一致')
      }
    } catch {
      throw new StockInitializationValidationError('未确认初始化结果，请刷新核对后重试')
    }
    return result
  }
}
