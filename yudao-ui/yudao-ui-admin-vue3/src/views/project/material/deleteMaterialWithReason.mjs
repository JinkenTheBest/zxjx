const MATERIAL_DECIMAL_PRECISION = 18

export const validateMaterialDecimal = (value, scale) => {
  if (typeof value !== 'string' || !Number.isInteger(scale) || scale < 0) return false
  const match = value.match(/^(-?)(\d+)(?:\.(\d+))?$/)
  if (!match) return false

  const fraction = match[3] ?? ''
  if (fraction.length > scale) return false

  const factor = 10n ** BigInt(scale)
  const scaledInteger =
    BigInt(match[2]) * factor + BigInt(fraction.padEnd(scale, '0') || '0')
  const maximum = 10n ** BigInt(MATERIAL_DECIMAL_PRECISION) - 1n
  return scaledInteger <= maximum
}

export const createMaterialSubmitLock = () => {
  let locked = false

  return {
    run: async (submit) => {
      if (locked) return false
      locked = true
      try {
        await submit()
        return true
      } finally {
        locked = false
      }
    }
  }
}

export const createMaterialFormAccessGuard = ({ isBusy, onBlocked }) => {
  const ensureIdle = () => {
    if (!isBusy()) return true
    onBlocked()
    return false
  }

  return {
    ensureIdle,
    requestClose: (close) => {
      if (!ensureIdle()) return false
      close()
      return true
    }
  }
}

export const buildMaterialSavePayload = (formData) => {
  const payload = {
    ...formData,
    materialCode: formData.materialCode.trim(),
    materialName: formData.materialName.trim(),
    specModel: formData.specModel?.trim(),
    unit: formData.unit.trim()
  }
  delete payload.currentStock
  delete payload.availableStock
  return payload
}

export const createMaterialFormSession = () => {
  let sessionId = 0

  return {
    startSession: () => ++sessionId,
    currentSession: () => sessionId,
    isCurrent: (candidateSessionId) => candidateSessionId === sessionId
  }
}

export const runMaterialSaveForSession = async ({
  formSession,
  sessionId,
  save,
  onCurrentSuccess
}) => {
  await save()
  if (!formSession.isCurrent(sessionId)) return false
  await onCurrentSuccess()
  return true
}

export const deleteMaterialWithReason = async ({
  material,
  promptReason,
  deleteMaterial,
  onInvalidReason,
  onDeleted
}) => {
  let promptResult
  try {
    promptResult = await promptReason(
      `确认删除物料 ${material.materialCode}（${material.materialName}）吗？删除后该物料档案将不可继续查询或用于后续业务，请输入删除原因。`
    )
  } catch (error) {
    if (error === 'cancel' || error === 'close') return false
    throw error
  }

  const reason = promptResult?.value?.trim()
  if (!reason) {
    onInvalidReason('删除原因不能为空')
    return false
  }

  await deleteMaterial(material.id, reason)
  await onDeleted()
  return true
}
