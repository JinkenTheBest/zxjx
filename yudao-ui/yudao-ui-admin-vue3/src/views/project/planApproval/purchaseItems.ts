import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import { toScaledQuantity } from '@/views/project/productOutbound/quantity.mjs'

export const validatePurchaseItems = (items: ProjectPlanPurchaseItem[]) => {
  if (!items.length) return '请添加采购物料明细'
  if (items.length > 500) return '采购明细最多 500 行'
  for (const [index, item] of items.entries()) {
    const row = `第 ${index + 1} 行：`
    if (!/^[1-9]\d*$/.test(String(item.projectId || ''))) return row + '请选择项目'
    if (!/^[1-9]\d*$/.test(String(item.materialId || ''))) return row + '请选择已有档案物料'
    try {
      if (!/^\d{1,14}(\.\d{1,4})?$/.test(String(item.qty)) || toScaledQuantity(item.qty) <= 0n) return row + '请输入大于 0 的采购数量，最多 4 位小数'
    } catch { return row + '采购数量无效' }
    if (!/^\d{1,16}(\.\d{1,2})?$/.test(String(item.unitPrice))) return row + '请输入非负单价，最多 2 位小数'
  }
  if (purchaseTotalCents(items) >= 1000000000000000000n) return '采购总金额最多 16 位整数'
  return ''
}

// 数量以万分之一、单价以分计，逐行 HALF_UP 后累加。
export const purchaseLineCents = (item: ProjectPlanPurchaseItem): bigint | undefined => {
  if (!/^\d{1,14}(\.\d{1,4})?$/.test(String(item.qty)) || !/^\d{1,16}(\.\d{1,2})?$/.test(String(item.unitPrice))) return undefined
  const [whole, fraction = ''] = String(item.unitPrice).split('.')
  const price = BigInt(whole + fraction.padEnd(2, '0'))
  return (toScaledQuantity(item.qty) * price + 5000n) / 10000n
}
export const purchaseTotalCents = (items: ProjectPlanPurchaseItem[]) => items.reduce((sum, item) => sum + (purchaseLineCents(item) ?? 0n), 0n)
export const formatPurchaseCents = (cents: bigint) => `${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`
export const purchaseAmount = (items: ProjectPlanPurchaseItem[]) => formatPurchaseCents(purchaseTotalCents(items))
