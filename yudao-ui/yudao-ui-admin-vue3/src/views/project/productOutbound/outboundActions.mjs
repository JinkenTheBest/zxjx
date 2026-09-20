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

export const assertSafeEditableOutbound = (outbound) => {
  if (typeof outbound.warehouseCode !== 'string' || typeof outbound.warehouseName !== 'string') {
    throw new Error('后端详情缺少仓库字段，无法安全编辑')
  }
}

export const buildOutboundSavePayload = (formData) => ({
  id: formData.id,
  outboundNo: formData.outboundNo.trim(),
  projectId: formData.projectId,
  customerName: trimOptional(formData.customerName),
  outboundDate: formData.outboundDate,
  vehicleNo: trimOptional(formData.vehicleNo),
  warehouseCode: 'default',
  warehouseName: '默认仓库',
  remark: trimOptional(formData.remark),
  items: formData.items.map((item) => ({
    id: item.id,
    materialId: item.materialId,
    productName: item.productName.trim(),
    specModel: trimOptional(item.specModel),
    unit: trimOptional(item.unit),
    qty: item.qty,
    unitPrice: item.unitPrice,
    remark: trimOptional(item.remark)
  }))
})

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
