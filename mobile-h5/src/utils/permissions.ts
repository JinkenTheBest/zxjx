export const PERMISSIONS_KEY = 'project_mobile_permissions'

export const storePermissions = (permissions: string[]) => {
  const normalized = [...new Set(permissions.filter((permission) => typeof permission === 'string' && permission))]
    .sort()
  window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(normalized))
}

export const clearPermissions = () => window.localStorage.removeItem(PERMISSIONS_KEY)

export const hasStoredPermissionSnapshot = () => window.localStorage.getItem(PERMISSIONS_KEY) !== null

const readPermissions = () => {
  try {
    const value = JSON.parse(window.localStorage.getItem(PERMISSIONS_KEY) || '[]')
    return Array.isArray(value) && value.every((permission) => typeof permission === 'string')
      ? value as string[]
      : []
  } catch {
    return []
  }
}

export const hasStoredPermission = (permission: string) => {
  const permissions = readPermissions()
  return permissions.includes('*:*:*') || permissions.includes(permission)
}

export const hasAnyStoredPermission = (requiredPermissions: string[]) =>
  requiredPermissions.some((permission) => hasStoredPermission(permission))
