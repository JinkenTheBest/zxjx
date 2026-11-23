import { normalizeLongId } from '@/domain/longId'

export interface CostAdjustmentVoucher {
  id: string; voucherNo: string; voucherType: 'RED' | 'BLUE'; quantity: string; unitPrice: string; amount: string
  grossUnitPrice: string | null; taxRate: string | null; netUnitPrice: string | null; netAmount: string | null
}
export interface CostAdjustmentImpact {
  occurDate: string
  batches: CostImpactBatch[]; batchDetailsError: string | null
  id: string; requisitionNo: string; ownerType: string; projectName: string | null; consumedQty: string; beforeAmount: string; afterAmount: string; differenceAmount: string
}
export interface CostImpactBatch {
  batchId: string; sourceDocumentNo: string | null; materialName: string | null; warehouseName: string | null; unit: string | null
  consumedQty: string; adjusted: boolean; beforeUnitPrice: string; afterUnitPrice: string; beforeAmount: string; afterAmount: string; differenceAmount: string
}
export interface CostAdjustmentLog {
  id: string; actionName: string; operatorName: string | null; operateTime: unknown; reason: string | null
  beforeSnapshot: Record<string, unknown>; afterSnapshot: Record<string, unknown>
}
export interface CostImpactPreview {
  beforeInventoryAmount: string; afterInventoryAmount: string; inventoryDifferenceAmount: string
  impacts: (Omit<CostAdjustmentImpact, 'id'> & { requisitionId: string; occurDate: string })[]
}
export interface StockCostAdjustmentDetail {
  id: string; adjustmentNo: string; sourceDocumentNo: string; warehouseName: string; materialName: string; specModel: string | null; unit: string | null
  inboundQty: string; currentRemainingQty: string; originalUnitPrice: string; targetUnitPrice: string; currentUnitPrice: string; currentPriceVersion: number
  taxRate: string | null; netTargetUnitPrice: string | null; effectiveTargetUnitPrice: string
  currentGrossUnitPrice: string | null; currentTaxRate: string | null; currentNetUnitPrice: string | null
  checkedGrossUnitPrice: string | null; checkedTaxRate: string | null; checkedNetUnitPrice: string | null
  beforeGrossUnitPrice: string | null; beforeTaxRate: string | null; beforeNetUnitPrice: string | null
  checkedUnitPrice: string | null; beforeUnitPrice: string | null; beforeAmount: string | null; afterAmount: string | null; differenceAmount: string | null
  remainingQty: string | null; beforeRemainingAmount: string | null; afterRemainingAmount: string | null
  status: string; statusName: string; reason: string; applicantName: string | null; submitTime: unknown
  checkerName: string | null; checkTime: unknown; financeName: string | null; financeTime: unknown; checkRound: number
  task: { taskId: string; taskName: string | null; canApprove: boolean; canReject: boolean } | null
  vouchers: CostAdjustmentVoucher[]; impacts: CostAdjustmentImpact[]; logs: CostAdjustmentLog[]
  impactPreview: CostImpactPreview | null
}
const invalid = (): never => { throw new Error('成本调整审批详情读取：业务信息缺失或格式异常，请刷新后重试') }
const record = (value: unknown): Record<string, unknown> => value && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : invalid()
const text = (value: unknown): string => typeof value === 'string' && value.trim() ? value : invalid()
const nullableText = (value: unknown): string | null => value == null ? null : typeof value === 'string' ? value : invalid()
const id = (value: unknown): string => normalizeLongId(value) || invalid()
const decimal = (value: unknown, signed = false): string => typeof value === 'string' && (signed ? /^-?\d+(?:\.\d+)?$/ : /^\d+(?:\.\d+)?$/).test(value) ? value : invalid()
const optionalDecimal = (value: unknown): string | null => value == null ? null : decimal(value, true)
const integer = (value: unknown): number => typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 ? value : invalid()
const list = (value: unknown): Record<string, unknown>[] => Array.isArray(value) ? value.map(record) : invalid()
const impactBatches = (impact: Record<string, unknown>, targetBatchId: unknown, historical: boolean): Pick<CostAdjustmentImpact, 'batches' | 'batchDetailsError'> => {
  const rows = list(impact.batches)
  if (impact.batchDetailsError !== null) {
    if (!historical || rows.length) return invalid()
    return { batches: [], batchDetailsError: text(impact.batchDetailsError) }
  }
  const seen = new Set<string>(); let adjusted = 0
  const batches = rows.map(row => {
    const batchId = id(row.batchId)
    if (seen.has(batchId) || typeof row.adjusted !== 'boolean' || row.adjusted !== (batchId === id(targetBatchId))) return invalid()
    seen.add(batchId); if (row.adjusted) adjusted++
    const consumedQty = decimal(row.consumedQty)
    if (!/[1-9]/.test(consumedQty)) return invalid()
    return { batchId, adjusted: row.adjusted, sourceDocumentNo: nullableText(row.sourceDocumentNo), materialName: nullableText(row.materialName), warehouseName: nullableText(row.warehouseName), unit: nullableText(row.unit), consumedQty, beforeUnitPrice: decimal(row.beforeUnitPrice), afterUnitPrice: decimal(row.afterUnitPrice), beforeAmount: decimal(row.beforeAmount), afterAmount: decimal(row.afterAmount), differenceAmount: decimal(row.differenceAmount, true) }
  })
  if (adjusted !== 1) return invalid()
  return { batches, batchDetailsError: null }
}

export const readStockCostAdjustment = (input: unknown, expectedId: unknown): StockCostAdjustmentDetail => {
  const row = record(input)
  if (id(row.id) !== id(expectedId)) return invalid()
  const status = text(row.status)
  const statuses: Record<string, string> = { draft: '草稿', warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账', rejected: '已拒绝' }
  if (!statuses[status]) return invalid()
  let impactPreview: CostImpactPreview | null = null
  if (['draft', 'warehouse_pending', 'finance_pending'].includes(status)) {
    const preview = record(row.impactPreview)
    impactPreview = {
      beforeInventoryAmount: decimal(preview.beforeInventoryAmount), afterInventoryAmount: decimal(preview.afterInventoryAmount), inventoryDifferenceAmount: decimal(preview.inventoryDifferenceAmount, true),
      impacts: list(preview.impacts).map(value => {
        if (!['company', 'project'].includes(String(value.ownerType))) return invalid()
        if (value.ownerType === 'project') id(value.projectId)
        if (typeof value.occurDate !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value.occurDate)) return invalid()
        return { ...impactBatches(value, row.batchId, false), requisitionId: id(value.requisitionId), requisitionNo: text(value.requisitionNo), ownerType: text(value.ownerType), projectName: nullableText(value.projectName), occurDate: value.occurDate, consumedQty: decimal(value.consumedQty), beforeAmount: decimal(value.beforeAmount), afterAmount: decimal(value.afterAmount), differenceAmount: decimal(value.differenceAmount, true) }
      })
    }
  } else if (row.impactPreview !== null) return invalid()
  let task: StockCostAdjustmentDetail['task'] = null
  if (row.task != null) {
    const value = record(row.task)
    if (typeof value.canApprove !== 'boolean' || typeof value.canReject !== 'boolean') return invalid()
    task = { taskId: text(value.taskId), taskName: nullableText(value.taskName), canApprove: value.canApprove, canReject: value.canReject }
  }
  return {
    id: id(row.id), adjustmentNo: text(row.adjustmentNo), sourceDocumentNo: text(row.sourceDocumentNo), warehouseName: text(row.warehouseName), materialName: text(row.materialName), specModel: nullableText(row.specModel), unit: nullableText(row.unit),
    inboundQty: decimal(row.inboundQty), currentRemainingQty: decimal(row.currentRemainingQty), originalUnitPrice: decimal(row.originalUnitPrice), targetUnitPrice: decimal(row.targetUnitPrice), currentUnitPrice: decimal(row.currentUnitPrice), currentPriceVersion: integer(row.currentPriceVersion),
    taxRate: optionalDecimal(row.taxRate),
    netTargetUnitPrice: optionalDecimal(row.netTargetUnitPrice),
    effectiveTargetUnitPrice: decimal(row.effectiveTargetUnitPrice ?? row.netTargetUnitPrice ?? row.targetUnitPrice),
    currentGrossUnitPrice: optionalDecimal(row.currentGrossUnitPrice), currentTaxRate: optionalDecimal(row.currentTaxRate), currentNetUnitPrice: optionalDecimal(row.currentNetUnitPrice),
    checkedGrossUnitPrice: optionalDecimal(row.checkedGrossUnitPrice), checkedTaxRate: optionalDecimal(row.checkedTaxRate), checkedNetUnitPrice: optionalDecimal(row.checkedNetUnitPrice),
    beforeGrossUnitPrice: optionalDecimal(row.beforeGrossUnitPrice), beforeTaxRate: optionalDecimal(row.beforeTaxRate), beforeNetUnitPrice: optionalDecimal(row.beforeNetUnitPrice),
    checkedUnitPrice: optionalDecimal(row.checkedUnitPrice), beforeUnitPrice: optionalDecimal(row.beforeUnitPrice), beforeAmount: optionalDecimal(row.beforeAmount), afterAmount: optionalDecimal(row.afterAmount), differenceAmount: optionalDecimal(row.differenceAmount), remainingQty: optionalDecimal(row.remainingQty), beforeRemainingAmount: optionalDecimal(row.beforeRemainingAmount), afterRemainingAmount: optionalDecimal(row.afterRemainingAmount),
    status, statusName: statuses[status], reason: text(row.reason), applicantName: nullableText(row.applicantName), submitTime: row.submitTime, impactPreview,
    checkerName: nullableText(row.checkerName), checkTime: row.checkTime, financeName: nullableText(row.financeName), financeTime: row.financeTime, checkRound: integer(row.checkRound), task,
    vouchers: list(row.vouchers).map(value => {
      if (value.voucherType !== 'RED' && value.voucherType !== 'BLUE') return invalid()
      return { id: id(value.id), voucherNo: text(value.voucherNo), voucherType: value.voucherType, quantity: decimal(value.quantity, true), unitPrice: decimal(value.unitPrice), amount: decimal(value.amount, true),
        grossUnitPrice: optionalDecimal(value.grossUnitPrice), taxRate: optionalDecimal(value.taxRate), netUnitPrice: optionalDecimal(value.netUnitPrice), netAmount: optionalDecimal(value.netAmount) }
    }),
    impacts: list(row.impacts).map(value => ({ ...impactBatches(value, row.batchId, true), occurDate: text(value.occurDate), id: id(value.id), requisitionNo: text(value.requisitionNo), ownerType: text(value.ownerType), projectName: nullableText(value.projectName), consumedQty: decimal(value.consumedQty), beforeAmount: decimal(value.beforeAmount, true), afterAmount: decimal(value.afterAmount, true), differenceAmount: decimal(value.differenceAmount, true) })),
    logs: list(row.logs).map(value => ({ id: id(value.id), actionName: text(value.actionName), operatorName: nullableText(value.operatorName), operateTime: value.operateTime, reason: nullableText(value.reason), beforeSnapshot: record(value.beforeSnapshot), afterSnapshot: record(value.afterSnapshot) }))
  }
}
