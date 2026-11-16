export interface RequisitionStockLine { warehouseId: string; materialId: string; qty: string }
export interface RequisitionStockState { loading: boolean; error: string; availableStock: string | number | null; signature: string }

export const normalizeRequisitionQuantity = (value: string): string => {
  const text = value.trim(), match = text.match(/^([+-]?)(\d*)(?:\.\d*)?$/)
  return match && /\d/.test(text) ? `${match[1]}${match[2] || '0'}` : text
}

export const requisitionQuantityError = (value: string): boolean => {
  const text = value.trim()
  if (!/^\+?\d+$/.test(text)) return true
  const digits = text.replace(/^\+?0*/, '')
  return !digits || digits.length > 14
}

const stockQuantity = (value: string | number | null): bigint | undefined => {
  if (value == null) return undefined
  const match = String(value).match(/^(\d+)(?:\.(\d{1,4}))?$/)
  if (!match || match[1].replace(/^0+/, '').length > 14) return undefined
  return BigInt(match[1] + (match[2] || '').padEnd(4, '0'))
}

export const requisitionStockIssue = (rows: RequisitionStockLine[], stockFor: (row: RequisitionStockLine) => RequisitionStockState) => {
  const scopes = new Map<string, { qty: bigint; available: bigint; text: string }>()
  for (const [index, row] of rows.entries()) {
    if (!row.warehouseId || !row.materialId || requisitionQuantityError(row.qty)) continue
    const node = `领料申请第 ${index + 1} 行`, stock = stockFor(row)
    if (stock.loading) return { index, message: `${node}：库存正在读取，请稍后保存` }
    if (stock.error) return { index, message: `${node}：库存读取失败，请重试` }
    if (stock.signature !== `${row.warehouseId}|${row.materialId}`) return { index, message: `${node}：请重新读取所选仓物料库存` }
    const available = stockQuantity(stock.availableStock)
    if (available === undefined) return { index, message: `${node}：库存数据无效，请重新读取` }
    const key = `${row.warehouseId}:${row.materialId}`, previous = scopes.get(key)
    const qty = (previous?.qty || 0n) + BigInt(row.qty.trim()) * 10000n
    const minimum = previous && previous.available < available ? previous.available : available
    const text = previous && previous.available < available ? previous.text : String(stock.availableStock)
    scopes.set(key, { qty, available: minimum, text })
    if (qty > minimum) return { index, message: `${node}库存不足：本仓同物料申请合计 ${qty / 10000n}，可用库存 ${text}` }
  }
}

export const requisitionStockError = (rows: RequisitionStockLine[], stockFor: (row: RequisitionStockLine) => RequisitionStockState): string =>
  requisitionStockIssue(rows, stockFor)?.message ?? ''
