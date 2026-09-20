import type { NavigationGuard } from 'vue-router'

import { TOKEN_KEY, useAuthStore } from '@/stores/auth'
import { availableBusinessEntries, businessMenuCatalog } from './businessMenuCatalog'
import {
  clearPermissions,
  hasAnyStoredPermission,
  hasStoredPermission,
  hasStoredPermissionSnapshot
} from '@/utils/permissions'

export const mobileNavigationGuard: NavigationGuard = async (to) => {
  const token = window.localStorage.getItem(TOKEN_KEY)
  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!to.meta.public && token && !hasStoredPermissionSnapshot()) {
    window.localStorage.removeItem(TOKEN_KEY)
    clearPermissions()
    return { path: '/login', query: { redirect: to.fullPath, expired: 'permissions' } }
  }
  const permission = typeof to.meta.permission === 'string' ? to.meta.permission : undefined
  if (permission && !hasStoredPermission(permission)) {
    return { path: '/home', query: { denied: permission } }
  }
  const businessEntry = businessMenuCatalog.find((entry) => to.path === entry.path || to.path.startsWith(`${entry.path}/`))
  if (!to.meta.public && businessEntry) {
    const auth = useAuthStore()
    if (auth.menuOwnerToken !== token) {
      try { await auth.refreshBusinessMenus() }
      catch { return { path: '/features', query: { retry: 'menus' } } }
    }
    if (!availableBusinessEntries(auth.businessMenus, auth.businessPermissions).some((entry) => entry.component === businessEntry.component)) {
      return { path: '/features', query: { denied: businessEntry.title } }
    }
  }
  const permissions = Array.isArray(to.meta.permissions)
    ? to.meta.permissions.filter((item): item is string => typeof item === 'string')
    : []
  if (permissions.length > 0 && !hasAnyStoredPermission(permissions)) {
    return { path: '/home', query: { denied: permissions[0] } }
  }
  return true
}
