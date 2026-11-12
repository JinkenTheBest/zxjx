import { reactive } from 'vue'

import { getPermissionInfo, login, logout, SINGLE_TENANT_ID, type LoginRequest, type PermissionMenu } from '@/api/auth'
import { clearPermissions, savePermissions } from '@/platform/permissions'
import { clearSession, getSession, saveSession } from '@/platform/session'

interface AuthState {
  token: string
  menus: PermissionMenu[]
  permissions: string[]
  ready: boolean
  loading: boolean
}

export const authState = reactive<AuthState>({
  token: getSession().accessToken,
  menus: [],
  permissions: [],
  ready: false,
  loading: false
})

let refreshSequence = 0

export const clearAuthState = (): void => {
  refreshSequence += 1
  clearSession()
  clearPermissions()
  authState.token = ''
  authState.menus = []
  authState.permissions = []
  authState.ready = false
  authState.loading = false
}

export const refreshAuth = async (): Promise<void> => {
  const token = getSession().accessToken
  if (!token) {
    clearAuthState()
    throw new Error('权限读取：登录状态已失效，请重新登录')
  }
  const sequence = ++refreshSequence
  authState.loading = true
  try {
    const info = await getPermissionInfo()
    if (sequence !== refreshSequence || token !== getSession().accessToken) {
      throw new Error('权限读取：账号已切换，请重新读取')
    }
    if (!Array.isArray(info.permissions) || !Array.isArray(info.menus)) {
      throw new Error('权限读取：菜单或权限信息不完整')
    }
    authState.token = token
    authState.permissions = [...info.permissions]
    authState.menus = [...info.menus]
    authState.ready = true
    savePermissions(info.permissions)
  } catch (error) {
    if (sequence === refreshSequence) clearAuthState()
    throw error
  } finally {
    if (sequence === refreshSequence) authState.loading = false
  }
}

export const loginAccount = async (credentials: LoginRequest): Promise<void> => {
  clearAuthState()
  const result = await login(credentials)
  if (!result.accessToken) throw new Error('账号登录：服务未返回访问令牌')
  saveSession({ accessToken: result.accessToken, tenantId: SINGLE_TENANT_ID })
  authState.token = result.accessToken
  try {
    await refreshAuth()
  } catch (error) {
    clearAuthState()
    throw error
  }
}

export const logoutAccount = async (): Promise<string> => {
  let warning = ''
  try {
    await logout()
  } catch (error) {
    warning = error instanceof Error ? error.message : '退出登录：服务暂时不可用'
  } finally {
    clearAuthState()
  }
  return warning
}
