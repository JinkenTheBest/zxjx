import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export interface MaterialOutboundSummary {
  resultStatus: 'NOT_POSTED' | 'POSTED' | 'LEGACY_NO_FIFO'
  outboundTime: unknown
  costDate: unknown
  originalBookingAmount: string | null
  effectiveAmount: string | null
}
export interface MaterialOutboundPriceRevision {
  revisionId: string; version: number; costAdjustmentId: string; beforeUnitPrice: string; afterUnitPrice: string
  reason: string; operatorName?: string; operateTime: unknown
}
export interface MaterialOutboundAllocation {
  batchId: string; stockLedgerId: string; qty: string
  consumedUnitPrice: string; consumedAmount: string; consumedPriceVersion: number
  taxRate: string | null; netUnitPrice: string | null; netAmount: string | null
  effectiveUnitPrice: string; effectiveAmount: string; effectivePriceVersion: number
  inboundTime: unknown; sourceType: string; sourceDocumentNo?: string; priceRevisions: MaterialOutboundPriceRevision[]
}
export interface MaterialOutboundItem {
  requisitionItemId: string; materialId: string; materialCode?: string; materialName: string
  specModel?: string; unit?: string; qty: string; allocations: MaterialOutboundAllocation[]
}
export interface MaterialOutboundWarehouse {
  warehouseId: string; warehouseCode: string; warehouseName: string
  originalAmount: string; effectiveAmount: string; items: MaterialOutboundItem[]
}
export interface MaterialRequisitionOutbound {
  requisitionId: string; requisitionNo: string; ownerType: 'PROJECT' | 'COMPANY'
  projectId?: string; projectName?: string; summary: MaterialOutboundSummary; warehouses: MaterialOutboundWarehouse[]
}

export const materialOutboundFailure = (cause: unknown): string => {
  const message = (cause as { message?: unknown })?.message
  return typeof message === 'string' && /^领料/.test(message) && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message)
    ? message : '领料出库查询失败：请核对网络、权限或接口提示后重试'
}
const invalid = (field: string): never => { throw new Error(`领料出库查询失败：服务返回的${field}无效`) }
const object = (value: unknown): Record<string, unknown> => {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return invalid('结果格式')
  return value as Record<string, unknown>
}
const list = (value: unknown): unknown[] => Array.isArray(value) ? value : invalid('明细格式')
const id = (value: unknown): string => normalizeLongId(value) || invalid('编号')
const decimal = (value: unknown): string => typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value) ? value : invalid('数值格式')
const optionalDecimal = (value: unknown): string | null => value == null ? null : decimal(value)
const name = (value: unknown): string => typeof value === 'string' && value.trim() ? value : invalid('名称')
const version = (value: unknown): number => typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 ? value : invalid('价格版本')

export const mapMaterialOutboundSummary = (value: unknown): MaterialOutboundSummary => {
  const raw = object(value)
  if (raw.resultStatus !== 'NOT_POSTED' && raw.resultStatus !== 'POSTED' && raw.resultStatus !== 'LEGACY_NO_FIFO') return invalid('出库状态')
  const posted = raw.resultStatus === 'POSTED'
  if (posted && (!raw.outboundTime || !raw.costDate)) return invalid('出库日期')
  if (!posted && [raw.outboundTime, raw.costDate, raw.originalBookingAmount, raw.effectiveAmount].some(value => value != null)) return invalid('未出库或历史记录金额及日期')
  return { resultStatus: raw.resultStatus, outboundTime: raw.outboundTime, costDate: raw.costDate,
    originalBookingAmount: posted ? decimal(raw.originalBookingAmount) : null, effectiveAmount: posted ? decimal(raw.effectiveAmount) : null }
}

export const materialOutboundSummaryLabel = (summary?: MaterialOutboundSummary): string => {
  if (!summary) return '出库结果未读取'
  if (summary.resultStatus === 'NOT_POSTED') return '未出库'
  if (summary.resultStatus === 'LEGACY_NO_FIFO') return '历史记录无 FIFO 批次'
  return summary.effectiveAmount == null ? '有效成本未读取' : `有效成本 ${summary.effectiveAmount} 元`
}

export const getMaterialRequisitionOutbound = async (requisitionId: string, materialSource = false): Promise<MaterialRequisitionOutbound> => {
  try {
    const selectedId = id(requisitionId)
    const raw = object(await request<unknown>({ url: materialSource ? '/project/material-requisition/outbound' : '/project/mobile/material-requisition/outbound', query: { id: selectedId }, businessNode: '领料出库查询' }))
    if (id(raw.requisitionId) !== selectedId) throw new Error('领料出库查询失败：返回结果与当前领料单不匹配')
    if (raw.ownerType !== 'PROJECT' && raw.ownerType !== 'COMPANY') return invalid('领用归属')
    if (raw.ownerType === 'COMPANY' && raw.projectId != null) return invalid('公司领料项目')
    const summary = mapMaterialOutboundSummary(raw.summary)
    const warehouses = list(raw.warehouses).map(value => {
      const warehouse = object(value)
      return { warehouseId: id(warehouse.warehouseId), warehouseCode: name(warehouse.warehouseCode), warehouseName: name(warehouse.warehouseName),
        originalAmount: decimal(warehouse.originalAmount), effectiveAmount: decimal(warehouse.effectiveAmount), items: list(warehouse.items).map(value => {
          const item = object(value)
          return { requisitionItemId: id(item.requisitionItemId), materialId: id(item.materialId), materialCode: item.materialCode as string | undefined,
            materialName: name(item.materialName), specModel: item.specModel as string | undefined, unit: item.unit as string | undefined, qty: decimal(item.qty),
            allocations: list(item.allocations).map(value => {
              const allocation = object(value)
              return { batchId: id(allocation.batchId), stockLedgerId: id(allocation.stockLedgerId), qty: decimal(allocation.qty),
                consumedUnitPrice: decimal(allocation.consumedUnitPrice), consumedAmount: decimal(allocation.consumedAmount), consumedPriceVersion: version(allocation.consumedPriceVersion),
                taxRate: optionalDecimal(allocation.taxRate), netUnitPrice: optionalDecimal(allocation.netUnitPrice), netAmount: optionalDecimal(allocation.netAmount),
                effectiveUnitPrice: decimal(allocation.effectiveUnitPrice), effectiveAmount: decimal(allocation.effectiveAmount), effectivePriceVersion: version(allocation.effectivePriceVersion),
                inboundTime: allocation.inboundTime, sourceType: name(allocation.sourceType), sourceDocumentNo: allocation.sourceDocumentNo as string | undefined,
                priceRevisions: list(allocation.priceRevisions).map(value => {
                  const revision = object(value)
                  return { revisionId: id(revision.revisionId), version: version(revision.version), costAdjustmentId: id(revision.costAdjustmentId),
                    beforeUnitPrice: decimal(revision.beforeUnitPrice), afterUnitPrice: decimal(revision.afterUnitPrice), reason: name(revision.reason),
                    operatorName: revision.operatorName as string | undefined, operateTime: revision.operateTime }
                }) }
            }) }
        }) }
    })
    if (summary.resultStatus !== 'POSTED' && warehouses.length) return invalid('未出库或历史记录明细')
    if (summary.resultStatus === 'POSTED' && (!warehouses.length || warehouses.some(warehouse => !warehouse.items.length || warehouse.items.some(item => !item.allocations.length)))) return invalid('出库明细')
    return { requisitionId: selectedId, requisitionNo: name(raw.requisitionNo), ownerType: raw.ownerType,
      projectId: raw.ownerType === 'PROJECT' ? id(raw.projectId) : undefined, projectName: raw.projectName as string | undefined, summary, warehouses }
  } catch (cause) { throw new Error(materialOutboundFailure(cause)) }
}
