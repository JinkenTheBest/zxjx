export const normalizeVendorReason = (reason: string): string => {
  const normalized = typeof reason === 'string' ? reason.trim() : ''
  if (!normalized) throw new Error('原因不能为空')
  if (Array.from(normalized).length > 500) throw new Error('原因不能超过 500 个字符')
  return normalized
}

export const createVendorActionRequestLifecycle = (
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

interface VendorActionApi {
  disableVendor: (id: number, reason: string, requestId: string) => Promise<unknown>
  deleteVendor: (id: number, reason: string, requestId: string) => Promise<unknown>
}

export const submitVendorAction = async (
  api: VendorActionApi,
  lifecycle: ReturnType<typeof createVendorActionRequestLifecycle>,
  action: 'disable' | 'delete',
  id: number,
  reason: string
) => {
  const normalizedReason = normalizeVendorReason(reason)
  await lifecycle.run((requestId) =>
    action === 'disable'
      ? api.disableVendor(id, normalizedReason, requestId)
      : api.deleteVendor(id, normalizedReason, requestId)
  )
}
