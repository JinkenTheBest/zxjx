import { readJson, removeStored, STORAGE_KEYS, writeJson } from './storage'

export interface PermissionSnapshot {
  loaded: boolean
  values: string[]
}

export type PermissionDecision = 'unknown' | 'allowed' | 'denied'

const normalize = (values: string[]): string[] => [...new Set(values.filter(Boolean))].sort()

export const savePermissions = (values: string[]): void => {
  writeJson(STORAGE_KEYS.permissions, normalize(values))
}

export const clearPermissions = (): void => {
  removeStored(STORAGE_KEYS.permissions)
}

export const getPermissions = (): PermissionSnapshot => {
  const values = readJson<unknown>(STORAGE_KEYS.permissions)
  if (values === undefined) return { loaded: false, values: [] }
  if (!Array.isArray(values) || values.some((value) => typeof value !== 'string')) {
    throw new Error('权限校验：本地权限快照格式无效')
  }
  return { loaded: true, values: normalize(values as string[]) }
}

export const decidePermission = (permission?: string): PermissionDecision => {
  if (!permission) return 'allowed'
  const snapshot = getPermissions()
  if (!snapshot.loaded) return 'unknown'
  return snapshot.values.includes(permission) || snapshot.values.includes('*:*:*') ? 'allowed' : 'denied'
}
