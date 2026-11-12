import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'


export const validatePurchaseItems = (items: ProjectPlanPurchaseItem[]) => {
  if (!items.length) return '请添加采购物料明细'
  if (items.length > 500) return '采购明细最多 500 行'
  for (const [index, item] of items.entries()) {
    const row = `第 ${index + 1} 行：`
    if (item.ownerType !== 'PROJECT' && item.ownerType !== 'COMPANY') return row + '请选择采购归属类型'
    if (item.ownerType === 'PROJECT' && !/^[1-9]\d*$/.test(String(item.projectId || ''))) return row + '请选择项目'
    if (item.ownerType === 'COMPANY' && item.projectId != null && item.projectId !== '') return row + '公司采购不得关联项目'
    if (!/^[1-9]\d*$/.test(String(item.materialId || ''))) return row + '请选择已有档案物料'
    try {
      if (purchaseQuantity(item.qty) === undefined) return row + '请输入正整数采购数量（最多14位）'
    } catch { return row + '采购数量无效' }
  }
  return ''
}

// 兼容服务端 decimal 数量的零小数尾数，不接受非整数或静默取整。
export const purchaseQuantity = (value: unknown): bigint | undefined => {
  const text = String(value)
  if (!/^\d{1,14}(?:\.0{1,4})?$/.test(text)) return undefined
  const qty = BigInt(text.split('.')[0])
  return qty > 0n ? qty : undefined
}
const MAX_PURCHASE_CENTS = 999999999999999999n
const PRECISION_PER_CENT = 1000000n
const purchaseLinePrecision = (item: ProjectPlanPurchaseItem): bigint | undefined => {
  const qty = purchaseQuantity(item.qty)
  if (qty === undefined || !/^\d{1,16}(?:\.\d{1,8})?$/.test(String(item.unitPrice))) return undefined
  const [whole, fraction = ''] = String(item.unitPrice).split('.')
  const price = BigInt(whole + fraction.padEnd(8, '0'))
  const exact = qty * price
  return price > 0n && exact <= MAX_PURCHASE_CENTS * PRECISION_PER_CENT ? exact : undefined
}
const roundToCents = (exact: bigint) => (exact + PRECISION_PER_CENT / 2n) / PRECISION_PER_CENT
export const purchaseLineCents = (item: ProjectPlanPurchaseItem): bigint | undefined => {
  const exact = purchaseLinePrecision(item)
  return exact === undefined ? undefined : roundToCents(exact)
}
export const purchaseTotalCents = (items: ProjectPlanPurchaseItem[]): bigint | undefined => {
  if (!items.length) return undefined
  let total = 0n
  for (const item of items) {
    const exact = purchaseLinePrecision(item)
    if (exact === undefined) return undefined
    total += exact
    if (total > MAX_PURCHASE_CENTS * PRECISION_PER_CENT) return undefined
  }
  return roundToCents(total)
}
export const validatePurchasePricing = (items: ProjectPlanPurchaseItem[]) => {
  if (!items.length) return '采购定价：没有采购明细'
  for (const [index, item] of items.entries()) {
    if (!item.id) return `采购定价第 ${index + 1} 行：明细标识缺失，请重新加载`
    if (purchaseQuantity(item.qty) === undefined) return `采购定价第 ${index + 1} 行：数量必须为正整数（最多14位）`
    if (purchaseLineCents(item) === undefined) return `采购定价第 ${index + 1} 行：单价须大于0且最多八位小数，行金额不得超过9999999999999999.99元`
  }
  return purchaseTotalCents(items) === undefined ? '采购定价：总金额不得超过9999999999999999.99元' : ''
}
export const formatPurchaseCents = (cents: bigint) => `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
export const purchaseAmount = (items: ProjectPlanPurchaseItem[]) => {
  const cents = purchaseTotalCents(items)
  return cents === undefined ? '待采购定价' : formatPurchaseCents(cents)
}

export const isUnpricedPurchase = (plan: { planType?: string; amount?: string | number | null; purchaseItems?: { unitPrice?: string | null }[] }) => {
  const items = plan.purchaseItems || []
  const purchase = ['purchase', '采购'].includes(plan.planType?.trim() || '') || items.length > 0
  return purchase && (plan.amount == null || plan.amount === '' || items.some(item => item.unitPrice == null || item.unitPrice === ''))
}
