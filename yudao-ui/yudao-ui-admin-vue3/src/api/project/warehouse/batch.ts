import request from '@/config/axios'
import { normalizeWarehouseId } from './index'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBatchQuantity, formatBatchPrice, formatBatchAmount } from '@/views/project/warehouse/warehouseBatchDisplay'

// 与现有 stock-page 的完整只读准入一致，不授予其他操作权限。
export const WAREHOUSE_STOCK_PERMISSIONS = [
  'project:warehouse:query', 'project:material:query',
  'project:product-inbound:create', 'project:product-inbound:update',
  'project:material-requisition:create', 'project:material-requisition:update',
  'project:product-outbound:create', 'project:product-outbound:update'
]

export interface WarehouseBatchRow {
  batchId: string
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  materialId: string
  materialCode: string
  materialName: string
  specModel: string | null
  unit: string | null
  sourceType: string
  sourceTypeName: string
  sourceId: string
  sourceDocumentId: string
  sourceDocumentNo: string | null
  sourceBusinessDate: string | null
  inboundTime: string
  inboundQty: string
  consumedQty: string
  remainingQty: string
  originalUnitPrice: string | null
  originalTaxRate?: string | null
  originalNetUnitPrice?: string | null
  effectiveUnitPrice: string | null
  effectiveGrossUnitPrice?: string | null
  effectiveTaxRate?: string | null
  effectiveNetUnitPrice?: string | null
  effectiveAdjustmentId?: string | null
  effectiveRemainingAmount?: string | null
  priceVersion: number
  operatorUserId: string | null
  operatorName: string | null
  operateTime: string | null
}

export interface WarehouseBatchDetail extends WarehouseBatchRow {
  currentStock: string
  availableStock: string
  stockLedgerId: string
  purchasePlanItemId: string | null
  consumptions: Array<{
    consumptionId: string
    stockLedgerId: string
    bizType: string
    bizTypeName: string
    bizId: string
    bizItemId: string
    sourceDocumentNo: string | null
    outboundDate: string | null
    outboundTime: string | null
    qty: string
    unitPrice: string | null
    amount: string | null
    taxRate?: string | null
    netUnitPrice?: string | null
    netAmount?: string | null
    reversal: {
      stockLedgerId: string
      reverseSourceId: string
      qty: string
      unitPrice: string | null
      amount: string | null
      taxRate?: string | null
      netUnitPrice?: string | null
      netAmount?: string | null
      operatorUserId: string | null
      operatorName: string | null
      operateTime: string
    } | null
    priceVersion: number
    operatorUserId: string | null
    operatorName: string | null
    operateTime: string | null
  }>
  priceRevisions: Array<{
    revisionId: string
    version: number
    costAdjustmentId: string
    beforeUnitPrice: string
    afterUnitPrice: string
    beforeGrossUnitPrice?: string | null
    beforeTaxRate?: string | null
    beforeNetUnitPrice?: string | null
    afterGrossUnitPrice?: string | null
    afterTaxRate?: string | null
    afterNetUnitPrice?: string | null
    reason: string | null
    operatorUserId: string | null
    operatorName: string | null
    operateTime: string | null
  }>
}

const requireBatch = (condition: boolean, reason = '返回批次数据格式异常'): void => {
  if (!condition) throw new Error(`库存批次查询失败：${reason}`)
}
const validId = (value: unknown): value is string =>
  typeof value === 'string' && !!normalizeWarehouseId(value)
const record = (value: unknown): Record<string, unknown> => {
  requireBatch(!!value && typeof value === 'object' && !Array.isArray(value))
  return value as Record<string, unknown>
}
const requiredText = (value: unknown): boolean => typeof value === 'string' && !!value.trim()
const nullableText = (value: unknown): boolean => value === null || typeof value === 'string'
const validDate = (value: unknown): boolean => typeof value === 'string'
  && /^\d{4}-\d{2}-\d{2}$/.test(value) && formatDisplayDate(value, '') === value
const validTime = (value: unknown): boolean => typeof value === 'string'
  && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value) && formatDisplayDateTime(value, '') === value
const validateAudit = (value: Record<string, unknown>): void => {
  requireBatch(value.operatorUserId === null || validId(value.operatorUserId))
  requireBatch(nullableText(value.operatorName))
  requireBatch(value.operateTime === null || validTime(value.operateTime))
}
const validateDecimals = (value: Record<string, unknown>, fields: string[], format: (value: string) => string): void => {
  for (const field of fields) {
    requireBatch(typeof value[field] === 'string')
    format(value[field] as string)
  }
}
const validateRow = (input: unknown): Record<string, unknown> => {
  const value = record(input)
  requireBatch(['batchId', 'warehouseId', 'materialId', 'sourceId', 'sourceDocumentId'].every(key => validId(value[key])))
  requireBatch(['warehouseCode', 'warehouseName', 'materialCode', 'materialName', 'sourceType', 'sourceTypeName'].every(key => requiredText(value[key])))
  requireBatch(nullableText(value.specModel) && nullableText(value.unit) && nullableText(value.sourceDocumentNo))
  requireBatch(value.sourceBusinessDate === null || validDate(value.sourceBusinessDate))
  requireBatch(validTime(value.inboundTime) && Number.isSafeInteger(value.priceVersion))
  validateAudit(value)
  validateDecimals(value, ['inboundQty', 'consumedQty', 'remainingQty'], formatBatchQuantity)
  if (value.originalUnitPrice === null || value.effectiveUnitPrice === null) {
    requireBatch(value.sourceType === 'stock_initialization' && value.originalUnitPrice === null && value.effectiveUnitPrice === null)
  } else validateDecimals(value, ['originalUnitPrice', 'effectiveUnitPrice'], formatBatchPrice)
  return value
}
const validateDetail = (input: unknown): Record<string, unknown> => {
  const value = validateRow(input)
  requireBatch(validId(value.stockLedgerId) && (value.purchasePlanItemId === null || validId(value.purchasePlanItemId)))
  validateDecimals(value, ['currentStock', 'availableStock'], formatBatchQuantity)
  requireBatch(Array.isArray(value.consumptions) && Array.isArray(value.priceRevisions))
  for (const input of value.consumptions as unknown[]) {
    const item = record(input)
    requireBatch(['consumptionId', 'stockLedgerId', 'bizId', 'bizItemId'].every(key => validId(item[key])))
    requireBatch(requiredText(item.bizType) && requiredText(item.bizTypeName) && nullableText(item.sourceDocumentNo))
    requireBatch(item.outboundDate === null || validDate(item.outboundDate))
    requireBatch(item.outboundTime === null || validTime(item.outboundTime))
    requireBatch(Number.isSafeInteger(item.priceVersion))
    validateAudit(item)
    validateDecimals(item, ['qty'], formatBatchQuantity)
    if (item.unitPrice === null || item.amount === null) {
      requireBatch(value.originalUnitPrice === null && item.bizType === 'product_outbound' && item.unitPrice === null && item.amount === null)
    } else {
      validateDecimals(item, ['unitPrice'], formatBatchPrice)
      validateDecimals(item, ['amount'], formatBatchAmount)
    }
    if (item.reversal !== null) {
      const reversal = record(item.reversal)
      requireBatch(validId(reversal.stockLedgerId) && validId(reversal.reverseSourceId)
        && reversal.reverseSourceId === item.stockLedgerId && reversal.stockLedgerId !== item.stockLedgerId)
      validateAudit(reversal)
      requireBatch(validTime(reversal.operateTime))
      validateDecimals(reversal, ['qty'], formatBatchQuantity)
      requireBatch(formatBatchQuantity(reversal.qty as string) !== '0')
      requireBatch((item.unitPrice === null) === (reversal.unitPrice === null))
      if (reversal.unitPrice === null || reversal.amount === null) {
        requireBatch(item.unitPrice === null && reversal.unitPrice === null && reversal.amount === null)
      } else {
        validateDecimals(reversal, ['unitPrice'], formatBatchPrice)
        validateDecimals(reversal, ['amount'], formatBatchAmount)
      }
    }
  }
  for (const input of value.priceRevisions as unknown[]) {
    const item = record(input)
    requireBatch(validId(item.revisionId) && validId(item.costAdjustmentId) && Number.isSafeInteger(item.version))
    requireBatch(nullableText(item.reason))
    validateAudit(item)
    validateDecimals(item, ['beforeUnitPrice', 'afterUnitPrice'], formatBatchPrice)
  }
  return value
}

export const ProjectWarehouseBatchApi = {
  getBatchPage: async (params: { warehouseId: string; materialId: string; pageNo: number; pageSize: number }): Promise<PageResult<WarehouseBatchRow[]>> => {
    const { warehouseId, materialId, pageNo, pageSize } = params
    requireBatch(validId(warehouseId) && validId(materialId)
      && Number.isSafeInteger(pageNo) && pageNo >= 1 && pageNo <= 2147483647
      && Number.isSafeInteger(pageSize) && pageSize >= 1 && pageSize <= 200, '批次查询参数无效')
    const result = await request.get<PageResult<WarehouseBatchRow[]>>({
      url: '/project/warehouse/batch-page', params: { warehouseId, materialId, pageNo, pageSize }, suppressBusinessError: true
    })
    const data = record(result)
    requireBatch(Array.isArray(data.list) && Number.isSafeInteger(data.total) && (data.total as number) >= 0)
    const list = data.list as unknown[]
    requireBatch(list.length <= pageSize && list.length <= (data.total as number))
    for (const input of list) {
      const row = validateRow(input)
      requireBatch(row.warehouseId === warehouseId && row.materialId === materialId, '返回批次范围不一致')
    }
    return result
  },
  getBatchDetail: async (params: { warehouseId: string; batchId: string }): Promise<WarehouseBatchDetail> => {
    const { warehouseId, batchId } = params
    requireBatch(validId(warehouseId) && validId(batchId), '批次查询参数无效')
    const result = await request.get<WarehouseBatchDetail>({
      url: '/project/warehouse/batch-detail', params: { warehouseId, batchId }, suppressBusinessError: true
    })
    const detail = validateDetail(result)
    requireBatch(detail.warehouseId === warehouseId && detail.batchId === batchId, '返回批次范围不一致')
    return result
  }
}
