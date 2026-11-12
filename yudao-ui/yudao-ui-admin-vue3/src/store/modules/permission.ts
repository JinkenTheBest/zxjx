import { defineStore } from 'pinia'
import { store } from '@/store'
import { cloneDeep } from 'lodash-es'
import remainingRouter from '@/router/modules/remaining'
import { flatMultiLevelRoutes, generateRoute } from '@/utils/routerHelper'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import { filterBusinessMenus, withWarehouseNavigation } from './businessMenu.mjs'
import { buildSidebarNavigation } from './sidebarNavigation'
import { useUserStoreWithOut } from './user'
import { ProjectWarehouseApi, WAREHOUSE_NAVIGATION_PERMISSIONS } from '@/api/project/warehouse'
import { getAccessToken } from '@/utils/auth'
import router from '@/router'
import { ElMessage } from 'element-plus'
import type { RouteRecordRaw } from 'vue-router'

const { wsCache } = useCache()

const PROJECT_DASHBOARD_PERMISSION = 'project:dashboard:query'
const hasPermission = (permissions: Set<string>, permission: string) =>
  permissions.has('*:*:*') || permissions.has(permission)

export interface PermissionState {
  routers: AppRouteRecordRaw[]
  addRouters: AppRouteRecordRaw[]
  menuTabRouters: AppRouteRecordRaw[]
  warehouseNavigationError: string
  routeRequestId: number
}

export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    routers: [],
    addRouters: [],
    menuTabRouters: [],
    warehouseNavigationError: '',
    routeRequestId: 0
  }),
  getters: {
    getSidebarRouters(): AppRouteRecordRaw[] {
      return buildSidebarNavigation(this.routers)
    },
    getRouters(): AppRouteRecordRaw[] {
      return this.routers
    },
    getAddRouters(): AppRouteRecordRaw[] {
      return flatMultiLevelRoutes(cloneDeep(this.addRouters))
    },
    getMenuTabRouters(): AppRouteRecordRaw[] {
      return this.menuTabRouters
    },
    getDefaultRoutePath(): string {
      const firstRoute = this.addRouters.find((route) => route.path !== '/:path(.*)*')
      if (!firstRoute) return '/'
      return typeof firstRoute.redirect === 'string' && firstRoute.redirect
        ? firstRoute.redirect
        : firstRoute.path
    }
  },
  actions: {
    async generateRoutes(): Promise<void> {
      const current = ++this.routeRequestId
      const accessToken = getAccessToken()
      // 获得菜单列表，它在登录的时候，setUserInfoAction 方法中已经进行获取
      let res: AppCustomRouteRecordRaw[] = []
      const roleRouters = wsCache.get(CACHE_KEY.ROLE_ROUTERS)
      if (roleRouters) {
        res = roleRouters as AppCustomRouteRecordRaw[]
      }
      const userStore = useUserStoreWithOut()
      const userPermissions = userStore.getPermissions
      let groupedRoutes = filterBusinessMenus(res, userPermissions)
      let navigationError = ''
      if (WAREHOUSE_NAVIGATION_PERMISSIONS.some(permission => hasPermission(userPermissions, permission))) {
        try {
          const warehouses = await ProjectWarehouseApi.getWarehouseNavigationList()
          groupedRoutes = withWarehouseNavigation(groupedRoutes, warehouses)
        } catch (cause) {
          if (current !== this.routeRequestId || getAccessToken() !== accessToken) return
          navigationError = '仓库目录加载失败，请刷新页面重试'
          console.error(navigationError, cause)
          ElMessage.error(navigationError)
          groupedRoutes = withWarehouseNavigation(groupedRoutes, [])
        }
      }
      if (current !== this.routeRequestId || getAccessToken() !== accessToken) return
      this.warehouseNavigationError = navigationError
      const routerMap: AppRouteRecordRaw[] = generateRoute(groupedRoutes)
      const warehouseGroup = routerMap.find(route => route.name === 'ProjectWarehouseGroup')
      const firstWarehousePage = warehouseGroup?.children?.find(route => !route.meta?.hidden)
      if (warehouseGroup && firstWarehousePage) warehouseGroup.redirect = firstWarehousePage.path
      // 动态路由，404一定要放到最后面
      // preschooler：vue-router@4以后已支持静态404路由，此处可不再追加
      this.addRouters = routerMap.concat([
        {
          path: '/:path(.*)*',
          // redirect: '/404',
          component: () => import('@/views/Error/404.vue'),
          name: '404Page',
          meta: {
            hidden: true,
            breadcrumb: false
          }
        }
      ])
      // 渲染菜单的所有路由
      const staticRouters = cloneDeep(remainingRouter)
      this.routers = (
        hasPermission(userPermissions, PROJECT_DASHBOARD_PERMISSION)
          ? staticRouters
          : staticRouters.filter((route) => route.name !== 'Home')
      ).concat(routerMap)
    },
    async refreshWarehouseNavigation(): Promise<void> {
      const accessToken = getAccessToken()
      await this.generateRoutes()
      if (getAccessToken() !== accessToken) return
      const warehouseGroup = this.getAddRouters.find(route => route.name === 'ProjectWarehouseGroup')
      if (warehouseGroup) router.addRoute(warehouseGroup as unknown as RouteRecordRaw)
    },
    setMenuTabRouters(routers: AppRouteRecordRaw[]): void {
      this.menuTabRouters = routers
    }
  },
  persist: false
})

export const usePermissionStoreWithOut = () => {
  return usePermissionStore(store)
}
