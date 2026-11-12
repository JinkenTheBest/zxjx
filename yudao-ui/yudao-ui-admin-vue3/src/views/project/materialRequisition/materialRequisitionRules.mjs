const DECIMAL_PATTERN = /^[+-]?\d+(?:\.\d+)?$/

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
    change: false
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
  }
  return undefined
}

export const buildRequisitionItemPayloads = (items) =>
  items.map((item) => ({
    id: item.id,
    materialId: item.materialId,
    warehouseId: item.warehouseId,
    qty: item.qty,
    remark: item.remark?.trim() || undefined
  }))

// 以表单会话、行对象和本次请求共同确认归属，防止换仓、换物料或重开表单后写回旧库存。
export const createRequisitionStockLoader = ({ request, getItems, getSessionId, isOpen }) => {
  const requests = new WeakMap()
  return async (item) => {
    const token = Symbol('stock')
    requests.set(item, token)
    const sessionId = getSessionId()
    const { warehouseId, materialId } = item
    const isCurrent = () => isOpen() && getSessionId() === sessionId && getItems().includes(item)
      && requests.get(item) === token && item.warehouseId === warehouseId && item.materialId === materialId
    item.availableStock = undefined
    item.stockUnit = ''
    item.stockError = ''
    item.stockLoading = false
    if (!warehouseId || !materialId) return
    item.stockLoading = true
    try {
      const stock = await request(warehouseId, materialId)
      if (!isCurrent()) return
      if (!stock || stock.availableStock == null || String(stock.warehouseId) !== warehouseId || String(stock.materialId) !== materialId) {
        throw new Error('所选仓库或物料的库存返回数据不完整')
      }
      item.availableStock = stock.availableStock
      item.stockUnit = stock.unit || ''
    } catch (error) {
      if (isCurrent()) {
        item.stockError = '领料明细库存查询失败，请重试。'
        console.error('领料明细库存查询失败：', error)
      }
    } finally {
      if (isCurrent()) item.stockLoading = false
    }
  }
}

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


// 只读出库查询的有限中文原因；技术原文仅保留到日志。
export const formatRequisitionOutboundError = (cause) => {
  const message = typeof cause === 'string' ? cause : cause instanceof Error ? cause.message : ''
  let reason = [
    '返回数据格式异常', '返回领料范围不一致', '查询参数无效',
    '来源或仓库参数无效', '来源参数无效', '仓库参数无效', '原单状态与查询快照不一致',
    '出库事实读取未完成，请重试或联系管理员核对', '原单读取未完成，请重试或联系管理员核对',
    '未生效原单存在出库事实', '原单明细或出库事实已缺失或删除', '原单明细与出库事实集合不一致',
    '原单物料或仓库关联异常', '入库批次来源记录异常', '批次当前价格或版本异常', '实际出库时间缺失',
    '公司成本事实缺失或重复', '公司成本来源或实际日期异常',
    '项目成本事实缺失或重复', '项目成本来源或实际日期异常', '当前有效成本金额异常',
    '原单在指定仓库无出库记录', '耗用与流水记录不完整', '库存流水记录重复',
    '耗用关联记录不完整或重复', '耗用与业务来源记录不一致',
    '重复业务行的物料、仓库或成本归属不一致', '耗用数量、价格或版本记录异常',
    '耗用与库存流水记录不一致或精度不足', '重复业务行的数量不一致'
  ].find(reason =>
    message === `领料出库查询失败：${reason}`
    || message === `领料出库查询失败：${reason} 当前数据没有变化，请根据提示调整后重试。`)
  if (!reason) {
    if (/无权限|没有权限|没有操作权限|暂时不能进行|开通相应权限|permission|403/i.test(message)) reason = '没有领料查看权限，请联系管理员'
    else if (/不存在/.test(message)) reason = '原领料申请不存在或不可见，请刷新后重试'
    else if (/network|failed to fetch|网络/i.test(message)) reason = '网络异常，请检查连接后重试'
    else if (/timeout|超时|等待时间过长/i.test(message)) reason = '查询超时，请稍后重试'
    else reason = '服务暂时不可用，请稍后重试'
  }
  console.error(`领料出库查询失败：${reason}`, cause)
  return `领料出库查询失败：${reason}`
}
