import { request } from '@/platform/request'

export const SINGLE_TENANT_ID = '166'

export interface LoginRequest {
  username: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  refreshToken?: string
  expiresTime?: number
  userId?: number | string
}

export interface PermissionMenu {
  id: string | number
  name: string
  path?: string
  component?: string
  visible?: boolean
  children?: PermissionMenu[]
}

export interface PermissionInfoResponse {
  permissions: string[]
  menus?: PermissionMenu[]
}

export interface UserProfileResponse {
  id: string | number
  username: string
  nickname: string
  email?: string
  mobile?: string
  sex?: number
  avatar?: string
  loginIp?: string
  loginDate?: string | number
  createTime?: string | number
  dept?: { id?: string | number; name?: string }
  posts?: Array<{ id?: string | number; name?: string }>
  roles?: Array<{ id?: string | number; name?: string }>
}

export interface LedDeptOption {
  id: string | number
  name: string
}

export const login = (data: LoginRequest) => request<LoginResponse>({
  url: '/system/auth/login',
  method: 'POST',
  data,
  header: { 'tenant-id': SINGLE_TENANT_ID },
  businessNode: '账号登录',
  preventDuplicate: true
})

export const logout = () => request<boolean>({
  url: '/system/auth/logout',
  method: 'POST',
  businessNode: '退出登录',
  preventDuplicate: true
})

export const getPermissionInfo = () => request<PermissionInfoResponse>({
  url: '/system/auth/get-permission-info',
  businessNode: '权限读取'
})

export const getUserProfile = () => request<UserProfileResponse>({
  url: '/system/user/profile/get',
  businessNode: '个人信息读取'
})

export const getMyLedDepartments = () => request<LedDeptOption[]>({
  url: '/system/dept/my-led-simple-list',
  businessNode: '负责部门读取'
})
