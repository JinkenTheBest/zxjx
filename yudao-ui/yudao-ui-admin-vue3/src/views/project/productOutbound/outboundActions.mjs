const isDialogCancellation = (error) => error === 'cancel' || error === 'close'

const trimOptional = (value) => value?.trim() || undefined

export const createSubmitLock = () => {
  let locked = false

  return async (operation) => {
    if (locked) return false
    locked = true
    try {
      await operation()
      return true
    } finally {
      locked = false
    }
  }
}

export const createOpenSession = () => {
  let openSessionId = 0
  const begin = () => ++openSessionId
  const isCurrent = (sessionId) => sessionId === openSessionId

  const run = async (sessionId, { request, onSuccess, onError = undefined, onFinally }) => {
    try {
      const value = await request()
      if (!isCurrent(sessionId)) return false
      await onSuccess(value)
      return true
    } catch (error) {
      if (!isCurrent(sessionId)) return false
      if (onError) await onError(error)
      throw error
    } finally {
      if (isCurrent(sessionId)) await onFinally()
    }
  }

  return { begin, isCurrent, run }
}

const isWarehouseId = (value) => typeof value === 'string' && /^[1-9]\d{0,18}$/.test(value)
  && (value.length < 19 || value <= '9223372036854775807')

export const assertSafeEditableOutbound = (outbound, warehouseId) => {
  if (!isWarehouseId(warehouseId)) throw new Error('当前出库仓库无效，请先进入具体仓库办理')
  outbound.items.forEach((item, index) => {
    if (!isWarehouseId(item.warehouseId)) throw new Error(`第 ${index + 1} 行出库仓库无效，请核对原单据`)
    if (item.warehouseId !== warehouseId) throw new Error(`第 ${index + 1} 行仓库与当前仓库不一致，不能跨仓办理出库`)
  })
}

export const buildOutboundSavePayload = (formData, warehouseId) => {
  assertSafeEditableOutbound(formData, warehouseId)
  return {
    id: formData.id,
    warehouseId,
    outboundNo: formData.outboundNo.trim(),
    projectId: formData.projectId,
    customerName: trimOptional(formData.customerName),
    outboundDate: formData.outboundDate,
    vehicleNo: trimOptional(formData.vehicleNo),
    remark: trimOptional(formData.remark),
    items: formData.items.map((item) => ({
      id: item.id,
      materialId: item.materialId,
      warehouseId: item.warehouseId,
      productName: item.productName.trim(),
      specModel: trimOptional(item.specModel),
      unit: trimOptional(item.unit),
      qty: item.qty,
      unitPrice: item.unitPrice,
      ...(item.taxRate != null ? { taxRate: item.taxRate.trim() || '0' } : {}),
      remark: trimOptional(item.remark)
    }))
  }
}

export const createOutboundStockLoader = ({ getStock, getRows, getGeneration, reportError = console.error }) => {
  const requests = new WeakMap()
  return async (row) => {
    const token = {}, generation = getGeneration()
    const { warehouseId, materialId } = row
    requests.set(row, token)
    row.availableStock = undefined
    row.stockError = ''
    row.stockLoading = false
    if (!warehouseId || !materialId) return
    const isCurrent = () => requests.get(row) === token && getGeneration() === generation
      && getRows().includes(row) && row.warehouseId === warehouseId && row.materialId === materialId
    row.stockLoading = true
    try {
      const result = await getStock(warehouseId, materialId)
      if (!isCurrent()) return
      if (String(result.warehouseId) !== warehouseId || String(result.materialId) !== materialId
        || !/^-?\d+(\.\d+)?$/.test(String(result.availableStock))) {
        throw new Error('库存响应与所选仓库、物料不一致或数量无效')
      }
      row.availableStock = result.availableStock
    } catch (error) {
      if (!isCurrent()) return
      row.stockError = '出库明细库存查询失败，请重试'
      reportError('出库明细库存查询失败：', error)
    } finally {
      if (isCurrent()) row.stockLoading = false
    }
  }
}

const confirmThenRefresh = async ({ confirm, request, refresh }) => {
  try {
    await confirm()
  } catch (error) {
    if (isDialogCancellation(error)) return false
    throw error
  }

  await request()
  await refresh()
  return true
}

export const normalizeReverseReason = (reason) => {
  const normalizedReason = reason.trim()
  if (!normalizedReason) throw new Error('冲销原因不能为空')
  return normalizedReason
}

export const confirmOutboundThenRefresh = confirmThenRefresh

export const reverseOutboundThenRefresh = ({ reason, confirm, request, refresh }) => {
  const normalizedReason = normalizeReverseReason(reason)
  return confirmThenRefresh({
    confirm,
    request: () => request(normalizedReason),
    refresh
  })
}
