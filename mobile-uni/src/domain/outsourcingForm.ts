import type { OutsourcingRow, OutsourcingType } from '@/api/outsourcing'
import { normalizeLongId } from './longId'
import { formatDate } from './businessDisplay'
import { isSavedTaxRateLocked, savedTaxRate, taxRateError } from './taxAmount'

export const emptyOutsourcingForm = () => ({ vendorCode: '', vendorName: '', contactName: '', contactPhone: '', taxNumber: '', orderNo: '', projectId: '', planApprovalId: '', vendorId: '', plannedStartDate: '', plannedEndDate: '', issueNo: '', orderId: '', receiptNo: '', reconciliationNo: '', remark: '', finalPayableAmount: '', finalTaxRate: '0', adjustmentAmount: '0.00', adjustmentReason: '' })
export interface RepairLine { orderItemId: string; outputItemId: string; quantity: string; servicePrice: string; taxRate: string; taxRateLocked: boolean; issueQty: string; repairedQty: string; unrepairedQty: string }
export const emptyRepairLine = (): RepairLine => ({ orderItemId: '', outputItemId: '', quantity: '', servicePrice: '', taxRate: '0', taxRateLocked: false, issueQty: '', repairedQty: '', unrepairedQty: '' })
export type OutsourcingForm = ReturnType<typeof emptyOutsourcingForm>
const decimal = (value: string, scale = 4, signed = false): bigint => {
  const text = value.trim()
  if (!(signed ? new RegExp(`^[+-]?\\d+(?:\\.\\d{1,${scale}})?$`) : new RegExp(`^\\d+(?:\\.\\d{1,${scale}})?$`)).test(text)) throw new Error(`外协保存：请输入有效数字，最多${scale}位小数`)
  const [whole, fraction = ''] = text.replace(/^[+-]/, '').split('.')
  return (text.startsWith('-') ? -1n : 1n) * (BigInt(whole) * 10n ** BigInt(scale) + BigInt(fraction.padEnd(scale, '0')))
}
const id = (value: string, label: string) => { const result = normalizeLongId(value); if (!result) throw new Error(`外协保存：请选择${label}`); return result }
const text = (value: string, label: string) => { const result = value.trim(); if (!result) throw new Error(`外协保存：请填写${label}`); return result }
const rate = (value: string, node: string) => {
  const error = taxRateError(value)
  if (error) throw new Error(`${node}：${error}`)
  return savedTaxRate(value)
}

export function hydrateOutsourcingForm(row: OutsourcingRow): OutsourcingForm {
  const form = emptyOutsourcingForm()
  for (const key of Object.keys(form) as Array<keyof OutsourcingForm>) {
    const value = (row as unknown as Record<string, unknown>)[key]
    if (value != null) form[key] = String(value)
  }
  form.plannedStartDate = row.plannedStartDate ? formatDate(row.plannedStartDate) : ''
  form.plannedEndDate = row.plannedEndDate ? formatDate(row.plannedEndDate) : ''
  form.finalTaxRate = savedTaxRate(row.finalTaxRate)
  form.adjustmentReason = row.charges?.find(item => item.chargeType === 'OTHER_ADJUSTMENT')?.remark || ''
  return form
}

export function repairLinesFromOrder(order: OutsourcingRow, document?: OutsourcingRow): RepairLine[] {
  const inputs = (order.items || []).filter(item => item.itemRole === 'INPUT')
  if (!inputs.length) throw new Error('外协订单读取：没有维修产品明细')
  const lines = inputs.map(item => {
    const output = (order.items || []).find(value => value.itemRole === 'OUTPUT' && String(value.returnOfItemId) === String(item.id))
    return { ...emptyRepairLine(), orderItemId: id(String(item.id || ''), '订单维修明细'), outputItemId: id(String(output?.id || ''), '订单配对返回明细'), quantity: String(item.plannedQuantity || ''), servicePrice: String(item.taxIncludedUnitPrice ?? ''), taxRate: savedTaxRate(item.taxRate), taxRateLocked: isSavedTaxRateLocked(item.taxRate) }
  })
  for (const item of document?.items || []) {
    let line = lines.find(value => (item.itemType === 'REPAIRED_RETURN' ? value.outputItemId : value.orderItemId) === String(item.orderItemId))
    if (!line) throw new Error('外协编辑：单据明细与订单不匹配，请刷新核对')
    const field = item.itemType === 'REPAIRED_RETURN' ? 'repairedQty' : item.itemType === 'UNUSED_INPUT_RETURN' ? 'unrepairedQty' : !item.itemType ? 'issueQty' : undefined
    if (!field) throw new Error('外协编辑：存在无法识别的明细，请核对原单')
    if (line[field]) {
      line = { ...line, issueQty: '', repairedQty: '', unrepairedQty: '' }
      lines.push(line)
    }
    line[field] = String((field === 'issueQty' ? item.quantityText ?? item.quantity : item.quantity) ?? '')
  }
  return lines
}

export function buildOutsourcingPayload(type: OutsourcingType, form: OutsourcingForm, lines: RepairLine[], requestId: string, productQty?: string, editing = false, legacyReconciliation = false): Record<string, unknown> {
  const remark = type === 'receipt' ? text(form.remark, '返回备注') : form.remark.trim()
  if (type === 'vendor') return { vendorCode: text(form.vendorCode, '供应商编码'), name: text(form.vendorName, '供应商名称'), contactName: form.contactName.trim(), contactPhone: form.contactPhone.trim(), taxNumber: form.taxNumber.trim(), remark }
  if (type === 'order') {
    const orderNo = text(form.orderNo, '外协单号')
    const projectId = id(form.projectId, '项目')
    const planApprovalId = id(form.planApprovalId, '已审批外协计划')
    const vendorId = id(form.vendorId, '供应商')
    if (!productQty) throw new Error('外协保存：项目产品信息尚未加载，请重新选择项目')
    if (!lines.length || lines.length > 25) throw new Error('外协保存：维修明细需保留1至25组')
    let total = 0n
    // 新行的本地配对编号须与本单已保存的明细编号分开。
    const storedIds = new Set(lines.flatMap(line => [line.orderItemId, line.outputItemId]))
    let nextAlias = editing ? 9000000000000000000n : 1n
    const items = lines.flatMap((line, index) => {
      if (!/^\d+(?:\.\d{1,4})?$/.test(line.quantity.trim())) throw new Error(`外协保存第 ${index + 1} 行：送修数量须大于0且最多4位小数`)
      const quantity = decimal(line.quantity)
      if (quantity <= 0n) throw new Error(`外协保存第 ${index + 1} 行：送修数量须大于0且最多4位小数`)
      decimal(line.servicePrice, 2)
      total += quantity
      while (storedIds.has(String(nextAlias))) nextAlias++
      const inputId = line.orderItemId || String(nextAlias++)
      const taxRate = rate(line.taxRate, `外协保存第 ${index + 1} 行`)
      return [
        { id: inputId, itemRole: 'INPUT', materialId: null, plannedQuantity: line.quantity, settlementBasis: 'REPAIRED_RETURN', taxIncludedUnitPrice: line.servicePrice.trim(), taxRate },
        { id: line.outputItemId || undefined, itemRole: 'OUTPUT', returnOfItemId: inputId, materialId: null, plannedQuantity: line.quantity, settlementBasis: 'FIXED', taxIncludedUnitPrice: '0', taxRate: '0' }
      ]
    })
    if (!productQty || total > decimal(String(productQty))) throw new Error('外协保存：送修合计不能超过项目产品数量，请核对项目产品')
    if (form.plannedStartDate && form.plannedEndDate && form.plannedStartDate > form.plannedEndDate) throw new Error('外协保存：计划结束不能早于计划开始')
    return { orderNo, projectId, planApprovalId, vendorId, orderType: 'REPAIR', plannedStartDate: form.plannedStartDate || undefined, plannedEndDate: form.plannedEndDate || undefined, remark, items }
  }
  const common = { orderId: id(form.orderId, '外协订单'), requestId, remark }
  if (type === 'reconciliation') {
    const draft = { ...common, reconciliationNo: text(form.reconciliationNo, '对账单号'), remark: editing ? remark : text(remark, '对账备注') }
    if (!legacyReconciliation) {
      const finalPayableAmount = text(form.finalPayableAmount, '最终含税应付总额')
      if (!/^\d+(?:\.\d{1,2})?$/.test(finalPayableAmount)) throw new Error('外协保存：最终含税应付总额须为非负金额，最多2位小数')
      const integer = finalPayableAmount.split('.')[0].replace(/^0+/, '')
      if (integer.length > 16) throw new Error('外协保存：最终含税应付总额的整数部分最多16位')
      return { ...draft, finalPayableAmount, finalTaxRate: rate(form.finalTaxRate, '外协对账保存') }
    }
    const adjustmentAmount = form.adjustmentAmount.trim() || '0.00'
    const amount = decimal(adjustmentAmount, 2, true)
    return { ...draft, adjustmentAmount, adjustmentReason: amount !== 0n ? text(form.adjustmentReason, '调整原因') : form.adjustmentReason.trim() }
  }
  const items: Array<Record<string, string>> = []
  const totals = new Map<string, bigint>()
  for (const line of lines) {
    const entries = type === 'issue' ? [[line.issueQty, '']] : [[line.repairedQty, 'REPAIRED_RETURN'], [line.unrepairedQty, 'UNUSED_INPUT_RETURN']]
    let total = 0n
    for (const [value, itemType] of entries) {
      const quantity = decimal(value.trim() || '0')
      total += quantity
      if (quantity > 0n) items.push({ orderItemId: id(itemType === 'REPAIRED_RETURN' ? line.outputItemId : line.orderItemId, '订单维修明细'), quantity: value.trim(), ...(itemType ? { itemType } : {}) })
    }
    const aggregate = (totals.get(line.orderItemId) || 0n) + total
    totals.set(line.orderItemId, aggregate)
    if (aggregate > decimal(line.quantity)) throw new Error('外协保存：本次数量不能超过该明细送修数量')
  }
  if (!items.length) throw new Error('外协保存：请至少填写一项大于0的数量')
  return { ...common, ...(type === 'issue' ? { issueNo: text(form.issueNo, '发出单号') } : { receiptNo: text(form.receiptNo, '返回单号') }), items }
}
