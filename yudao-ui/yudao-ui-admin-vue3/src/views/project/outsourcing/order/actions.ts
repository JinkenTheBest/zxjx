export interface OrderActionVisibility {
  edit: boolean
  delete: boolean
  release: boolean
  cancel: boolean
}

export interface OrderItemForValidation {
  id?: number
  itemRole: 'INPUT' | 'OUTPUT'
  returnOfItemId?: number
  materialId: number
  plannedQuantity: string | number
  settlementBasis?: 'FIXED' | 'PROCESSED_OUTPUT' | 'REPAIRED_RETURN'
  taxIncludedUnitPrice: string | number
  taxRate: string | number
  unit?: string
  unitSnapshot?: string
  remark?: string
}

export interface OrderSaveForm {
  id?: number
  orderNo: string
  projectId?: number
  planApprovalId?: number
  vendorId?: number
  orderType: 'PROCESSING' | 'REPAIR'
  plannedStartDate?: string
  plannedEndDate?: string
  remark?: string
  items: OrderItemForValidation[]
}

export const getOrderActions = (status: string, virtualFlow?: boolean): OrderActionVisibility => ({
  edit: virtualFlow === true && status === 'DRAFT',
  delete: virtualFlow === true && status === 'DRAFT',
  release: virtualFlow === true && status === 'DRAFT',
  cancel: virtualFlow === true && (status === 'DRAFT' || status === 'RELEASED')
})

export const normalizeOrderActionReason = (reason: string): string => {
  const normalized = typeof reason === 'string' ? reason.trim() : ''
  if (!normalized) throw new Error('原因不能为空')
  if (Array.from(normalized).length > 500) throw new Error('原因不能超过 500 个字符')
  return normalized
}

export const createOrderActionRequestLifecycle = (
  generateRequestId: () => string | undefined = () => globalThis.crypto?.randomUUID()
) => {
  let requestId: string | undefined
  return {
    begin: () => {
      const nextRequestId = generateRequestId()?.trim()
      if (!nextRequestId) throw new Error('当前环境无法生成操作请求 ID')
      requestId = nextRequestId
      return requestId
    },
    current: () => {
      if (!requestId) throw new Error('操作请求 ID 尚未生成')
      return requestId
    },
    run: async <T>(handler: (currentRequestId: string) => Promise<T> | T): Promise<T> => {
      if (!requestId) throw new Error('操作请求 ID 尚未生成')
      const result = await handler(requestId)
      requestId = undefined
      return result
    },
    finish: () => {
      requestId = undefined
    }
  }
}

interface OrderActionApi {
  deleteOrder: (id: number, reason: string, requestId: string) => Promise<unknown>
  releaseOrder: (id: number, reason: string, requestId: string) => Promise<unknown>
  cancelOrder: (id: number, reason: string, requestId: string) => Promise<unknown>
}

export const submitOrderAction = async (
  api: OrderActionApi,
  lifecycle: ReturnType<typeof createOrderActionRequestLifecycle>,
  action: 'delete' | 'release' | 'cancel',
  id: number,
  reason: string
) => {
  const normalizedReason = normalizeOrderActionReason(reason)
  await lifecycle.run((requestId) => {
    if (action === 'delete') return api.deleteOrder(id, normalizedReason, requestId)
    if (action === 'release') return api.releaseOrder(id, normalizedReason, requestId)
    return api.cancelOrder(id, normalizedReason, requestId)
  })
}

const decimalParts = (value: string | number) => {
  const match = String(value)
    .trim()
    .match(/^(\d+)(?:\.(\d+))?$/)
  if (!match) return undefined
  return {
    integer: match[1].replace(/^0+(?=\d)/, ''),
    fraction: match[2] ?? ''
  }
}

const hasDecimalShape = (value: string | number, integerDigits: number, fractionDigits: number) => {
  const parts = decimalParts(value)
  return !!parts && parts.integer.length <= integerDigits && parts.fraction.length <= fractionDigits
}

const isZero = (value: string | number) => {
  const parts = decimalParts(value)
  return !!parts && /^0+$/.test(parts.integer) && (!parts.fraction || /^0+$/.test(parts.fraction))
}

const isTaxRateInRange = (value: string | number) => {
  const parts = decimalParts(value)
  if (!parts) return false
  if (parts.integer.length < 3) return true
  if (parts.integer.length > 3 || parts.integer > '100') return false
  return parts.integer < '100' || !parts.fraction || /^0+$/.test(parts.fraction)
}

const normalizeDecimal = (value: string | number) => {
  const [integerPart, fractionPart = ''] = String(value).split('.')
  const normalizedInteger = integerPart.replace(/^0+(?=\d)/, '') || '0'
  const normalizedFraction = fractionPart.replace(/0+$/, '')
  return normalizedFraction ? `${normalizedInteger}.${normalizedFraction}` : normalizedInteger
}

export const validateOrderItems = (
  orderType: string,
  items: OrderItemForValidation[]
): string | undefined => {
  if (orderType !== 'REPAIR') return '当前仅支持外协维修'
  if (items.length < 1 || items.length > 50) return '订单明细必须为 1 至 50 条'
  for (const [index, item] of items.entries()) {
    const line = `第 ${index + 1} 条明细`
    if (String(item.plannedQuantity).trim().startsWith('-') || isZero(item.plannedQuantity)) {
      return `${line}计划数量必须大于 0`
    }
    if (!hasDecimalShape(item.plannedQuantity, 14, 4)) return `${line}计划数量应为 DECIMAL(18,4)`
    if (String(item.taxIncludedUnitPrice).trim().startsWith('-')) return `${line}含税单价不能小于 0`
    if (!hasDecimalShape(item.taxIncludedUnitPrice, 14, 2))
      return `${line}含税单价应为 DECIMAL(16,2)`
    if (String(item.taxRate).trim().startsWith('-')) {
      return `${line}税率必须在 0 至 100 之间`
    }
    if (!hasDecimalShape(item.taxRate, 3, 4)) return `${line}税率整数最多 3 位，小数最多 4 位`
    if (!isTaxRateInRange(item.taxRate)) return `${line}税率必须在 0 至 100 之间`
  }
  const inputs = items.filter((item) => item.itemRole === 'INPUT')
  const outputs = items.filter((item) => item.itemRole === 'OUTPUT')
  if (inputs.length === 0) return '至少需要一条投入明细'
  if (outputs.length === 0)
    return orderType === 'REPAIR' ? '返修订单需要返修产出' : '加工订单需要产出明细'


  const pairedInputIds = new Set<number>()
  for (const output of outputs) {
    const input = inputs.find((candidate) => candidate.id === output.returnOfItemId)
    if (!input) return '返修产出必须选择有效的投入配对'
    if (output.returnOfItemId === undefined || pairedInputIds.has(output.returnOfItemId)) {
      return '每条返修投入只能配对一条产出'
    }
    pairedInputIds.add(output.returnOfItemId)
    if (input.materialId !== output.materialId) return '返修配对的投入与产出物料必须一致'
    if (normalizeDecimal(input.plannedQuantity) !== normalizeDecimal(output.plannedQuantity)) {
      return '返修配对的投入与产出数量必须一致'
    }
  }
  if (pairedInputIds.size !== inputs.length) return '每条返修投入都必须配对一条产出'
  return undefined
}

const optionalText = (value?: string) => value?.trim() || undefined

export const buildOrderSaveData = (formData: OrderSaveForm) => {
  if (!formData.projectId || !formData.planApprovalId || !formData.vendorId) {
    throw new Error('订单基础信息不完整')
  }
  return {
    id: formData.id,
    orderNo: formData.orderNo.trim(),
    projectId: formData.projectId,
    planApprovalId: formData.planApprovalId,
    vendorId: formData.vendorId,
    orderType: formData.orderType,
    plannedStartDate: formData.plannedStartDate,
    plannedEndDate: formData.plannedEndDate,
    remark: optionalText(formData.remark),
    items: formData.items.map((item) => ({
      id: item.id,
      itemRole: item.itemRole,
      returnOfItemId: item.returnOfItemId,
      materialId: item.materialId,
      plannedQuantity: String(item.plannedQuantity).trim(),
      settlementBasis: item.settlementBasis,
      taxIncludedUnitPrice: String(item.taxIncludedUnitPrice).trim(),
      taxRate: String(item.taxRate).trim(),
      remark: optionalText(item.remark)
    }))
  }
}
