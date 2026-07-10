import { defineStore } from 'pinia'
import { store } from '@/store'
import { cloneDeep } from 'lodash-es'
import remainingRouter from '@/router/modules/remaining'
import { flatMultiLevelRoutes, generateRoute } from '@/utils/routerHelper'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'

const { wsCache } = useCache()
const projectDemoMenuOnly = import.meta.env.VITE_PROJECT_DEMO_MENU_ONLY === 'true'
const projectDemoRootTitles = new Set(['项目管理', '工作流程'])
const projectDemoChildTitles: Record<string, string> = {
  dashboard: '项目看板',
  approval: '审批中心',
  base: '项目档案',
  'cost-apply': '费用申请',
  'material-requisition': '领料申请',
  report: '项目报表',
  'cost-ledger': '成本台账',
  'stock-ledger': '库存台账',
  'receipt-record': '回款记录',
  'process-template': '工序模板',
  'process-task': '项目工序',
  'progress-record': '进度记录',
  'work-report': '项目报工',
  material: '物料档案',
  ai: 'AI 洞察'
}
const projectDemoVisibleChildPaths = new Set(Object.keys(projectDemoChildTitles))

const getRoutePathKey = (route: AppRouteRecordRaw) => {
  const path = String(route.path || '').replace(/^\/+/, '')
  const parts = path.split('/').filter(Boolean)
  return parts[parts.length - 1] || path
}

const normalizeProjectDemoRouters = (routers: AppRouteRecordRaw[]): AppRouteRecordRaw[] => {
  if (!projectDemoMenuOnly) return routers
  return routers.map((route) => {
    const pathKey = getRoutePathKey(route)
    const title = projectDemoChildTitles[pathKey]
    const nextRoute: AppRouteRecordRaw = {
      ...route,
      meta: {
        ...route.meta,
        ...(title ? { title } : {})
      }
    }
    if (route.children?.length) {
      const normalizedChildren = normalizeProjectDemoRouters(route.children)
      nextRoute.children =
        String(route.path || '').replace(/^\/+/, '') === 'project'
          ? normalizedChildren.filter((child) =>
              projectDemoVisibleChildPaths.has(getRoutePathKey(child))
            )
          : normalizedChildren
    }
    return nextRoute
  })
}

const filterProjectDemoRouters = (routers: AppRouteRecordRaw[]) => {
  if (!projectDemoMenuOnly) return routers
  return routers.filter((route) => {
    const title = String(route.meta?.title || '')
    return Boolean(route.meta?.hidden) || projectDemoRootTitles.has(title)
  })
}

export interface PermissionState {
  routers: AppRouteRecordRaw[]
  addRouters: AppRouteRecordRaw[]
  menuTabRouters: AppRouteRecordRaw[]
  menuRootPath: string
}

export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    routers: [],
    addRouters: [],
    menuTabRouters: [],
    menuRootPath: ''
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
    getMenuRootPath(): string {
      return this.menuRootPath
    }
  },
  actions: {
    async generateRoutes(): Promise<unknown> {
      return new Promise<void>(async (resolve) => {
        // 获得菜单列表，它在登录的时候，setUserInfoAction 方法中已经进行获取
        let res: AppCustomRouteRecordRaw[] = []
        const roleRouters = wsCache.get(CACHE_KEY.ROLE_ROUTERS)
        if (roleRouters) {
          res = roleRouters as AppCustomRouteRecordRaw[]
        }
        const routerMap: AppRouteRecordRaw[] = normalizeProjectDemoRouters(generateRoute(res))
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
        this.routers = cloneDeep(remainingRouter).concat(filterProjectDemoRouters(routerMap))
        resolve()
      })
    },
    setMenuTabRouters(routers: AppRouteRecordRaw[]): void {
      this.menuTabRouters = routers
    },
    setMenuRootPath(path: string): void {
      this.menuRootPath = path
    }
  },
  persist: false
})

export const usePermissionStoreWithOut = () => {
  return usePermissionStore(store)
}
