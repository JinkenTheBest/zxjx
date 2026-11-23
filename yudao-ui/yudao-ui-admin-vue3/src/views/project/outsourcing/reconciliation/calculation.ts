export type ReconciliationStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED' | string

export interface ReconciliationQuantityInput {
  virtualFlow?: boolean
  orderType: 'PROCESSING' | 'REPAIR'
  netIssuedQuantity: string
  netConsumedQuantity: string
  netUnusedReturnQuantity: string
  netRepairedReturnQuantity: string
  companyLossQuantity: string
  vendorLossQuantity: string
}

export interface ReconciliationItemQuantityInput extends Omit<
  ReconciliationQuantityInput,
  'orderType'
> {
  orderItemId: number
}

interface PayableInput {
  serviceGrossAmount: string
  vendorLossDeduction: string
  adjustmentAmount: string
}

export const effectivePayable = (row: {
  effectivePayableAmount?: string | null
  finalNetPayableAmount?: string | null
  finalPayableAmount: string | null
  payableAmount: string
}) => row.effectivePayableAmount ?? row.finalNetPayableAmount ?? row.finalPayableAmount ?? row.payableAmount

const POWERS_OF_TEN = [1n, 10n, 100n, 1000n, 10000n]

const parseScaledDecimal = (value: string, scale: number, field: string, signed = false) => {
  const normalized = String(value).trim()
  const match = /^([+-]?)(\d+)(?:\.(\d+))?$/.exec(normalized)
  if (!match || (!signed && match[1] === '-')) throw new Error(`${field}格式不正确`)

  const fraction = match[3] ?? ''
  const discarded = fraction.slice(scale)
  if (discarded && /[1-9]/.test(discarded)) throw new Error(`${field}最多 ${scale} 位小数`)

  const units = BigInt(match[2]) * POWERS_OF_TEN[scale]
  const decimals = BigInt((fraction.slice(0, scale) + '0'.repeat(scale)).slice(0, scale) || '0')
  return match[1] === '-' ? -(units + decimals) : units + decimals
}

const formatScaledDecimal = (value: bigint, scale: number) => {
  const negative = value < 0n
  const absolute = negative ? -value : value
  const divisor = POWERS_OF_TEN[scale]
  const integer = absolute / divisor
  const fraction = (absolute % divisor).toString().padStart(scale, '0')
  return `${negative ? '-' : ''}${integer}.${fraction}`
}

const divideHalfUp = (dividend: bigint, divisor: bigint) => {
  if (dividend < 0n || divisor <= 0n) throw new Error('仅支持非负数 HALF_UP 计算')
  const quotient = dividend / divisor
  const remainder = dividend % divisor
  return remainder * 2n >= divisor ? quotient + 1n : quotient
}

export const getReconciliationActions = (status: ReconciliationStatus) => ({
  edit: status === 'DRAFT',
  delete: status === 'DRAFT',
  confirm: status === 'DRAFT',
  reverse: status === 'CONFIRMED'
})

export const normalizeActionReason = (reason: string) => {
  const normalized = String(reason ?? '').trim()
  if (!normalized) throw new Error('原因不能为空')
  if ([...normalized].length > 500) throw new Error('原因不能超过 500 个 Unicode 码点')
  return normalized
}

export const createRequestIdScope = (
  generateRequestId: () => string | undefined = () => globalThis.crypto?.randomUUID()
) => {
  let requestId: string | undefined
  return {
    get: () => {
      if (!requestId) {
        const nextRequestId = generateRequestId()?.trim()
        if (!nextRequestId) throw new Error('当前环境无法生成操作请求 ID')
        requestId = nextRequestId
      }
      return requestId
    },
    clear: () => {
      requestId = undefined
    }
  }
}

export const calculateTaxAmounts = (grossAmount: string, taxRate: string) => {
  const grossCents = parseScaledDecimal(grossAmount, 2, '含税金额')
  const rateUnits = parseScaledDecimal(taxRate, 4, '税率')
  const oneHundredPercent = 100n * POWERS_OF_TEN[4]
  if (rateUnits > oneHundredPercent) throw new Error('税率不能超过 100')

  const netCents = divideHalfUp(grossCents * oneHundredPercent, oneHundredPercent + rateUnits)
  return {
    grossAmount: formatScaledDecimal(grossCents, 2),
    netAmount: formatScaledDecimal(netCents, 2),
    taxAmount: formatScaledDecimal(grossCents - netCents, 2)
  }
}

export const calculatePayable = (input: PayableInput) => {
  const serviceGrossAmount = parseScaledDecimal(input.serviceGrossAmount, 2, '服务含税金额')
  const vendorLossDeduction = parseScaledDecimal(input.vendorLossDeduction, 2, '供应商损耗扣款')
  const adjustmentAmount = parseScaledDecimal(input.adjustmentAmount, 2, '调整金额', true)
  const payableAmount = serviceGrossAmount - vendorLossDeduction + adjustmentAmount
  if (payableAmount < 0n) throw new Error('应付金额不能小于 0')
  return formatScaledDecimal(payableAmount, 2)
}

export const validateReconciliationQuantity = (input: ReconciliationQuantityInput) => {
  let netIssuedQuantity: bigint
  let netConsumedQuantity: bigint
  let netUnusedReturnQuantity: bigint
  let netRepairedReturnQuantity: bigint
  let companyLossQuantity: bigint
  let vendorLossQuantity: bigint
  try {
    netIssuedQuantity = parseScaledDecimal(input.netIssuedQuantity, 4, '净发料数量')
    netConsumedQuantity = parseScaledDecimal(input.netConsumedQuantity, 4, '净消耗数量')
    netUnusedReturnQuantity = parseScaledDecimal(input.netUnusedReturnQuantity, 4, '未用退回数量')
    netRepairedReturnQuantity = parseScaledDecimal(
      input.netRepairedReturnQuantity,
      4,
      '返修退回数量'
    )
    companyLossQuantity = parseScaledDecimal(input.companyLossQuantity, 4, '公司损耗数量')
    vendorLossQuantity = parseScaledDecimal(input.vendorLossQuantity, 4, '供应商损耗数量')
  } catch (error) {
    return error instanceof Error ? error.message : '数量格式不正确'
  }

  if (input.virtualFlow === true) {
    if (netConsumedQuantity !== 0n || companyLossQuantity !== 0n || vendorLossQuantity !== 0n)
      return '虚拟维修不登记耗用或损耗，请核对修好与未修好返回数量'
    return netIssuedQuantity === netRepairedReturnQuantity + netUnusedReturnQuantity
      ? undefined : '数量核对失败：发出数量应等于修好返回与未修好返回合计'
  }
  const closedQuantity =
    input.orderType === 'PROCESSING'
      ? netConsumedQuantity + netUnusedReturnQuantity + companyLossQuantity + vendorLossQuantity
      : netRepairedReturnQuantity + companyLossQuantity + vendorLossQuantity
  if (netIssuedQuantity !== closedQuantity) {
    return input.orderType === 'PROCESSING'
      ? '数量守恒不成立：净发料应等于净消耗、未用退回与损耗之和'
      : '数量守恒不成立：净发料应等于返修退回与损耗之和'
  }
  return undefined
}

export const validateReconciliationInputQuantities = (
  orderType: ReconciliationQuantityInput['orderType'],
  inputs: ReconciliationItemQuantityInput[]
) =>
  inputs.flatMap((input) => {
    const error = validateReconciliationQuantity({ orderType, ...input })
    return error ? [`订单项 ${input.orderItemId} ${error}`] : []
  })
