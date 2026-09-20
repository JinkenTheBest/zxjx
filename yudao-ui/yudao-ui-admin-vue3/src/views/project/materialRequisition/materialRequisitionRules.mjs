const DECIMAL_PATTERN = /^[+-]?\d+(?:\.\d+)?$/
const MAX_DECIMAL_18_2_SCALED = 10n ** 18n - 1n

const inspectDecimal = (value, precision, scale) => {
  const text = String(value)
  if (!DECIMAL_PATTERN.test(text)) throw new TypeError('decimal must be a finite number')

  const negative = text.startsWith('-')
  const unsigned = text.replace(/^[+-]/, '')
  const [integerPart, fractionPart = ''] = unsigned.split('.')
  const significantInteger = integerPart.replace(/^0+/, '') || '0'
  const overflow = fractionPart.length > scale || significantInteger.length > precision - scale
  const scaled = BigInt(`${integerPart}${fractionPart.padEnd(scale, '0')}`)
  return { overflow, scaled: negative ? -scaled : scaled }
}

/**
 * @param {{ approvalStatus: string, latestFlag?: boolean }} requisition
 */
export const getRequisitionActions = (requisition) => {
  const availableActions = requisition.availableActions || []
  return {
    edit: availableActions.includes('EDIT'),
    delete: availableActions.includes('DELETE'),
    submit: availableActions.includes('SUBMIT'),
    withdraw: availableActions.includes('WITHDRAW'),
    change: availableActions.includes('CHANGE')
  }
}

export const validateRequisitionItems = (items) => {
  if (!Array.isArray(items) || items.length === 0) return '至少需要一条领料明细'

  for (const [index, item] of items.entries()) {
    const row = index + 1
    if (!Number.isInteger(Number(item.materialId)) || Number(item.materialId) <= 0) {
      return `第 ${row} 条明细请选择物料`
    }
    let quantity
    try {
      quantity = inspectDecimal(item.qty, 18, 4)
    } catch (error) {
      if (error instanceof TypeError || error instanceof SyntaxError) {
        return `第 ${row} 条明细的数量格式不正确`
      }
      throw error
    }
    if (quantity.overflow) return `第 ${row} 条明细的数量超出 DECIMAL(18,4) 范围`
    if (quantity.scaled <= 0n) return `第 ${row} 条明细的数量必须大于 0`
    if (item.unitPrice !== undefined && item.unitPrice !== null && item.unitPrice !== '') {
      let unitPrice
      try {
        unitPrice = inspectDecimal(item.unitPrice, 18, 2)
      } catch (error) {
        if (error instanceof TypeError || error instanceof SyntaxError) {
          return `第 ${row} 条明细的单价格式不正确`
        }
        throw error
      }
      if (unitPrice.overflow) return `第 ${row} 条明细的单价超出 DECIMAL(18,2) 范围`
      if (unitPrice.scaled < 0n) return `第 ${row} 条明细的单价不能小于 0`
      const roundedAmount = (quantity.scaled * unitPrice.scaled + 5000n) / 10000n
      if (roundedAmount > MAX_DECIMAL_18_2_SCALED) {
        return `第 ${row} 条明细的金额超出 DECIMAL(18,2) 范围`
      }
    }
  }
  return undefined
}

export const buildRequisitionItemPayloads = (items) =>
  items.map((item) => ({
    id: item.id,
    materialId: item.materialId,
    qty: item.qty,
    unitPrice: item.unitPrice === '' ? undefined : item.unitPrice,
    remark: item.remark?.trim() || undefined
  }))

export const createAtomicActionLock = () => {
  let activeSessionId = 0
  let activeToken

  return {
    startSession: () => {
      activeSessionId += 1
      activeToken = undefined
      return activeSessionId
    },
    isCurrent: (sessionId) => sessionId === activeSessionId,
    run: async ({ sessionId, action }) => {
      if (sessionId !== activeSessionId || activeToken) return { started: false }
      const token = Symbol('action')
      activeToken = token
      try {
        const value = await action()
        return { started: true, current: sessionId === activeSessionId, value }
      } catch (error) {
        if (sessionId !== activeSessionId) {
          return { started: true, current: false, error }
        }
        throw error
      } finally {
        if (sessionId === activeSessionId && activeToken === token) activeToken = undefined
      }
    }
  }
}

export const createDetailSession = () => {
  let activeSessionId = 0

  return {
    start: () => ++activeSessionId,
    run: async ({ sessionId, request, onStart, onSuccess, onError, onFinish }) => {
      if (sessionId !== activeSessionId) return
      onStart()

      let outcome
      try {
        outcome = { success: true, value: await request() }
      } catch (error) {
        outcome = { success: false, error }
      }
      if (sessionId !== activeSessionId) return

      try {
        if (outcome.success) onSuccess(outcome.value)
        else onError(outcome.error)
      } finally {
        if (sessionId === activeSessionId) onFinish()
      }
    }
  }
}
