import { sumScaledQuantities, toScaledQuantity } from '../../shared/quantity.mjs'

export type ReceiptStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'

export const getReceiptActions = (status: ReceiptStatus | string) => ({
  edit: status === 'DRAFT',
  delete: status === 'DRAFT',
  confirm: status === 'DRAFT',
  reverse: status === 'CONFIRMED'
})

export const canSubmitReceiptDraft = (mode: 'create' | 'update', id?: number) =>
  mode === 'create' || (mode === 'update' && !!id)

export const normalizeActionReason = (reason: string) => {
  const normalizedReason = reason.trim()
  if (!normalizedReason) throw new Error('原因不能为空')
  if ([...normalizedReason].length > 500) throw new Error('原因不能超过 500 个字符')
  return normalizedReason
}

export const isPositiveQuantity = (value: string | number) => {
  try {
    return toScaledQuantity(value) > 0n
  } catch {
    return false
  }
}

export const sumReceiptQuantities = (values: (string | number)[]) => {
  const scaledTotal = sumScaledQuantities(values)
  const negative = scaledTotal < 0n
  const digits = (negative ? -scaledTotal : scaledTotal).toString().padStart(5, '0')
  const value = `${digits.slice(0, -4)}.${digits.slice(-4)}`
  return negative ? `-${value}` : value
}

export interface ProcessingReceiptQuantityInput {
  availableOutputQuantity?: string | number
  processedOutputQuantity: string | number
  availableInputQuantity?: string | number
  consumedInputQuantity: string | number
  mappedInputQuantity: string | number
}

export const validateProcessingReceipt = (input: ProcessingReceiptQuantityInput) => {
  try {
    const processedOutputQuantity = toScaledQuantity(input.processedOutputQuantity)
    const availableOutputQuantity =
      input.availableOutputQuantity === undefined
        ? undefined
        : toScaledQuantity(input.availableOutputQuantity)
    if (
      processedOutputQuantity <= 0n ||
      (availableOutputQuantity !== undefined && processedOutputQuantity > availableOutputQuantity)
    ) {
      return '加工产出数量必须大于 0 且不能超过剩余产出数量'
    }

    const consumedInputQuantity = toScaledQuantity(input.consumedInputQuantity)
    const availableInputQuantity =
      input.availableInputQuantity === undefined
        ? undefined
        : toScaledQuantity(input.availableInputQuantity)
    if (
      consumedInputQuantity <= 0n ||
      (availableInputQuantity !== undefined && consumedInputQuantity > availableInputQuantity)
    ) {
      return '投入耗用数量必须大于 0 且不能超过可用投入数量'
    }
    if (toScaledQuantity(input.mappedInputQuantity) !== consumedInputQuantity) {
      return '显式投入映射数量必须等于本次投入耗用数量'
    }
    return undefined
  } catch {
    return '收货数量格式不正确'
  }
}

export interface RepairReceiptQuantityInput {
  receiptItemType: string
  returnOfItemId?: number
  netIssuedQuantity: string | number
  repairedReturnQuantity: string | number
}

export const validateRepairReceipt = (input: RepairReceiptQuantityInput) => {
  if (input.receiptItemType !== 'REPAIRED_RETURN') return '返修收货只能使用返修回厂类型'
  if (!input.returnOfItemId || input.returnOfItemId <= 0) return '返修收货必须选择配对产出明细'
  try {
    const repairedReturnQuantity = toScaledQuantity(input.repairedReturnQuantity)
    const netIssuedQuantity = toScaledQuantity(input.netIssuedQuantity)
    if (repairedReturnQuantity <= 0n || repairedReturnQuantity > netIssuedQuantity) {
      return '返修回厂数量必须大于 0 且不能超过净发料数量'
    }
    return undefined
  } catch {
    return '返修收货数量格式不正确'
  }
}
