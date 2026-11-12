import { readText, removeStored, STORAGE_KEYS, writeText } from './storage'

export interface SessionSnapshot {
  accessToken: string
  tenantId: string
}

export const getSession = (): SessionSnapshot => ({
  accessToken: readText(STORAGE_KEYS.accessToken),
  tenantId: readText(STORAGE_KEYS.tenantId)
})

export const saveSession = (session: SessionSnapshot): void => {
  if (!session.accessToken) throw new Error('登录会话：访问令牌不能为空')
  writeText(STORAGE_KEYS.accessToken, session.accessToken)
  writeText(STORAGE_KEYS.tenantId, session.tenantId)
}

export const clearSession = (): void => {
  removeStored(STORAGE_KEYS.accessToken)
  removeStored(STORAGE_KEYS.tenantId)
  removeStored(STORAGE_KEYS.permissions)
}

export const hasSession = (): boolean => Boolean(getSession().accessToken)

export const buildSessionHeaders = (): Record<string, string> => {
  const { accessToken, tenantId } = getSession()
  const headers: Record<string, string> = {}
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (tenantId) headers['tenant-id'] = tenantId
  return headers
}
