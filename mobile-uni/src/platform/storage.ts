export const STORAGE_KEYS = {
  accessToken: 'zxjx-mobile-access-token',
  tenantId: 'zxjx-mobile-tenant-id',
  permissions: 'zxjx-mobile-permissions'
} as const

export const readText = (key: string): string => {
  const value = uni.getStorageSync(key)
  return typeof value === 'string' ? value : ''
}

export const writeText = (key: string, value: string): void => {
  if (!value) {
    uni.removeStorageSync(key)
    return
  }
  uni.setStorageSync(key, value)
}

export const readJson = <T>(key: string): T | undefined => {
  const value = uni.getStorageSync(key)
  if (value === '' || value === null || value === undefined) return undefined
  if (typeof value === 'string') {
    try {
      return JSON.parse(value) as T
    } catch {
      throw new Error(`本地数据读取：${key} 内容格式无效`)
    }
  }
  return value as T
}

export const writeJson = (key: string, value: unknown): void => {
  uni.setStorageSync(key, JSON.stringify(value))
}

export const removeStored = (key: string): void => {
  uni.removeStorageSync(key)
}
