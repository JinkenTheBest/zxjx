import { defineStore } from 'pinia'
import { store } from '@/store'
import { cloneDeep } from 'lodash-es'
import remainingRouter from '@/router/modules/remaining'
import { flatMultiLevelRoutes, generateRoute } from '@/utils/routerHelper'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import { filterBusinessMenus } from './businessMenu.mjs'
import { useUserStoreWithOut } from './user'

const { wsCache } = useCache()

const PROJECT_DASHBOARD_PERMISSION = 'project:dashboard:query'
const hasPermission = (permissions: Set<string>, permission: string) =>
  permissions.has('*:*:*') || permissions.has(permission)

export interface PermissionState {
  routers: AppRouteRecordRaw[]
  addRouters: AppRouteRecordRaw[]
  menuTabRouters: AppRouteRecordRaw[]
}

export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    routers: [],
    addRouters: [],
    menuTabRouters: []
  }),
  getters: {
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
      // 获得菜单列表，它在登录的时候，setUserInfoAction 方法中已经进行获取
      let res: AppCustomRouteRecordRaw[] = []
      const roleRouters = wsCache.get(CACHE_KEY.ROLE_ROUTERS)
      if (roleRouters) {
        res = roleRouters as AppCustomRouteRecordRaw[]
      }
      const userStore = useUserStoreWithOut()
      const userPermissions = userStore.getPermissions
      const routerMap: AppRouteRecordRaw[] = generateRoute(
        filterBusinessMenus(res, userPermissions)
      )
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
    setMenuTabRouters(routers: AppRouteRecordRaw[]): void {
      this.menuTabRouters = routers
    }
  },
  persist: false
})

export const usePermissionStoreWithOut = () => {
  return usePermissionStore(store)
}
