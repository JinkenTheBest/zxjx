import { defineStore } from 'pinia'

import {
  getPermissionInfo,
  login as loginApi,
  logout as logoutApi,
  type LoginReq,
  type PermissionMenu
} from '@/api/auth'
import { clearPermissions, storePermissions } from '@/utils/permissions'

export const TOKEN_KEY = 'project_mobile_access_token'

export const useAuthStore = defineStore('project-mobile-auth', {
  state: () => ({
    token: window.localStorage.getItem(TOKEN_KEY) || '',
    loginRequestId: 0,
    businessMenus: [] as PermissionMenu[],
    businessPermissions: [] as string[],
    menuOwnerToken: '',
    menuRequestId: 0
  }),
  actions: {
    clearBusinessMenus() {
      this.menuRequestId += 1
      this.businessMenus = []
      this.businessPermissions = []
      this.menuOwnerToken = ''
    },
    async refreshBusinessMenus() {
      const token = window.localStorage.getItem(TOKEN_KEY)
      this.clearBusinessMenus()
      if (!token) throw new Error('登录已过期，请重新登录')
      const requestId = this.menuRequestId
      const info = await getPermissionInfo()
      if (requestId !== this.menuRequestId || token !== window.localStorage.getItem(TOKEN_KEY)) {
        throw new Error('账号已切换，请重新读取菜单')
      }
      if (!Array.isArray(info.menus) || !Array.isArray(info.permissions)) {
        throw new Error('菜单信息不完整，请重新读取')
      }
      this.businessMenus = info.menus
      this.businessPermissions = info.permissions
      this.menuOwnerToken = token
      storePermissions(info.permissions)
    },
    async refreshPermissions() {
      const token = this.token
      if (!this.token) {
        this.clearBusinessMenus()
        clearPermissions()
        return
      }
      try {
        const permissionInfo = await getPermissionInfo()
        if (token !== this.token || token !== window.localStorage.getItem(TOKEN_KEY)) return
        storePermissions(permissionInfo.permissions || [])
        this.clearBusinessMenus()
        if (Array.isArray(permissionInfo.menus)) {
          this.businessMenus = permissionInfo.menus
          this.businessPermissions = permissionInfo.permissions || []
          this.menuOwnerToken = token
        }
      } catch (error) {
        if (token !== this.token || token !== window.localStorage.getItem(TOKEN_KEY)) throw error
        this.clearBusinessMenus()
        this.token = ''
        window.localStorage.removeItem(TOKEN_KEY)
        clearPermissions()
        throw error
      }
    },
    async login(data: LoginReq) {
      const requestId = ++this.loginRequestId
      this.clearBusinessMenus()
      this.token = ''
      window.localStorage.removeItem(TOKEN_KEY)
      clearPermissions()
      const result = await loginApi(data)
      if (requestId !== this.loginRequestId) return
      this.token = result.accessToken
      window.localStorage.setItem(TOKEN_KEY, result.accessToken)
      try {
        await this.refreshPermissions()
        if (requestId !== this.loginRequestId) return
      } catch (error) {
        if (requestId === this.loginRequestId) {
          this.token = ''
          window.localStorage.removeItem(TOKEN_KEY)
          clearPermissions()
        }
        throw error
      }
    },
    async logout() {
      this.loginRequestId += 1
      this.clearBusinessMenus()
      try {
        await logoutApi()
      } finally {
        this.token = ''
        window.localStorage.removeItem(TOKEN_KEY)
        clearPermissions()
      }
    }
  }
})
