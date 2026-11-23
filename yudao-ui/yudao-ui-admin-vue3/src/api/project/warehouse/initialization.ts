import request from '@/config/axios'
import { normalizeWarehouseId } from './index'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { StockInitializationValidationError, parseInitializationQuantity, parseInitializationPrice, parseInitializationAmount } from '@/utils/stockInitializationDecimal'
import { calculateNetAmount, isTaxRateLocked, taxRateError } from '@/views/project/shared/taxMoney'

export interface StockInitializationReqVO {
  warehouseId: string
  materialId?: string
  materialName?: string
  specModel?: string
  unit?: string
  quantity: string
  unitPrice?: string
  taxRate?: string
}
export interface StockInitializationRespVO extends Omit<StockInitializationReqVO, 'materialId' | 'unitPrice' | 'taxRate'> {
  materialId: string
  unitPrice: string | null
  taxRate?: string | null
  netUnitPrice?: string | null
  netAmount?: string | null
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
  const taxRate = data.taxRate?.trim()
  const rateError = taxRateError(taxRate)
  if (rateError) throw new StockInitializationValidationError(rateError)
  if (unitPrice === undefined && isTaxRateLocked(taxRate)) throw new StockInitializationValidationError('未定价库存不能填写税率')
  return {
    warehouseId,
    ...(materialId ? { materialId } : { materialName, specModel, unit }),
    quantity: data.quantity.trim(),
    unitPrice,
    ...(unitPrice !== undefined && taxRate ? { taxRate } : {})
  }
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
        if (result.unitPrice !== null || result.amount !== null || result.netUnitPrice != null || result.netAmount != null || isTaxRateLocked(result.taxRate)) throw new Error('未填单价的确认结果不一致')
      } else {
        const unitPrice = parseInitializationPrice(result.unitPrice)
        if (unitPrice !== parseInitializationPrice(payload.unitPrice) || parseInitializationAmount(result.amount) !== quantity * unitPrice) throw new Error('确认价格或金额不一致')
        const returnedRate = result.taxRate ?? '0'
        const expectedRate = payload.taxRate ?? '0'
        if (taxRateError(returnedRate) || parseInitializationAmount(returnedRate) !== parseInitializationAmount(expectedRate)) throw new Error('确认税率不一致')
        const netUnitPrice = calculateNetAmount(payload.unitPrice, payload.taxRate)
        if (netUnitPrice === null) {
          if (result.netUnitPrice != null || result.netAmount != null) throw new Error('确认税后价格或金额不一致')
        } else {
          const netPrice = parseInitializationAmount(netUnitPrice) / 10000n
          const exactNetAmount = quantity * netPrice
          const netAmount = ((exactNetAmount + 5000n) / 10000n) * 10000n
          if (parseInitializationAmount(result.netUnitPrice) !== parseInitializationAmount(netUnitPrice) || parseInitializationAmount(result.netAmount) !== netAmount) throw new Error('确认税后价格或金额不一致')
        }
      }
    } catch {
      throw new StockInitializationValidationError('未确认初始化结果，请刷新核对后重试')
    }
    return result
  }
}
