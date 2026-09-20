import { request, TENANT_ID_KEY } from '@/utils/request'

export { TENANT_ID_KEY }

export interface LoginReq {
  username: string
  password: string
}

export const getTenantIdByName = (name: string) => {
  return request.get<number | null>({
    url: `/system/tenant/get-id-by-name?name=${encodeURIComponent(name.trim())}`
  })
}

export interface LoginResp {
  accessToken: string
  refreshToken?: string
  expiresTime?: number
  userId?: number
}

export interface PermissionInfoResp {
  permissions: string[]
  menus?: PermissionMenu[]
}

export interface PermissionMenu {
  id: string | number
  name: string
  path?: string
  component?: string
  visible?: boolean
  children?: PermissionMenu[]
}

export interface UserProfileResp {
  id: string | number
  username: string
  nickname: string
  email?: string
  mobile?: string
  sex?: number
  avatar?: string
  loginIp?: string
  loginDate?: string
  createTime?: string
  dept?: { id?: string | number; name?: string }
  posts?: Array<{ id?: string | number; name?: string }>
  roles?: Array<{ id?: string | number; name?: string }>
}

export const login = (data: LoginReq) => {
  return request.post<LoginResp>({
    url: '/system/auth/login',
    data
  })
}

export const logout = () => {
  return request.post<boolean>({ url: '/system/auth/logout' })
    .finally(() => window.localStorage.removeItem(TENANT_ID_KEY))
}

export const getPermissionInfo = () => {
  return request.get<PermissionInfoResp>({
    url: '/system/auth/get-permission-info'
  })
}

export const getUserProfile = () => {
  return request.get<UserProfileResp>({
    url: '/system/user/profile/get'
  })
}

export interface LedDeptOption {
  id: string | number
  name: string
  parentId: string | number
}

export const getMyLedDepartments = () => {
  return request.get<LedDeptOption[]>({ url: '/system/dept/my-led-simple-list' })
}
