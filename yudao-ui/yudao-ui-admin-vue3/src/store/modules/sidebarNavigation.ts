/** 仅整理已授权路由的导航展示，不参与路由注册或权限分配。 */
const sections = [
  { key: 'projects', title: '项目经营', icon: 'ep:folder-opened', groups: ['ProjectBusinessGroup', 'ProjectDeliveryGroup'] },
  { key: 'approvals', title: '申请审批', icon: 'ep:finished', groups: ['ProjectApprovalGroup', 'ProjectApplicationGroup'] },
  { key: 'production', title: '生产协作', icon: 'ep:set-up', groups: ['ProjectProcessGroup', 'ProjectQualityGroup', 'ProjectOutsourcingGroup'], nested: true },
  { key: 'warehouse', title: '仓库库存', icon: 'ep:box', groups: ['ProjectWarehouseGroup'] },
  { key: 'finance', title: '财务成本', icon: 'ep:data-analysis', groups: ['ProjectFinanceReportGroup'] },
  { key: 'settings', title: '系统设置', icon: 'ep:setting', groups: ['/system', '/bpm', 'ProjectAiManagementGroup'], nested: true }
]

const absolutePath = (parent: string, path: string) => {
  if (!path) return parent || '/'
  return /^(?:\/|https?:\/\/)/i.test(path) ? path : `${parent.replace(/\/$/, '')}/${path}`
}

const visibleNavigation = (routes: AppRouteRecordRaw[], parent = ''): AppRouteRecordRaw[] =>
  routes.flatMap((route) => {
    const path = absolutePath(parent, route.path)
    if (route.meta?.hidden || path === '/project/material' || path === '/system/tenant') return []
    const children = route.children ? visibleNavigation(route.children, path) : undefined
    if (route.children?.length && !children?.length) return []
    return [{ ...route, path, meta: { ...route.meta, menuPath: route.meta?.menuPath || path }, ...(children ? { children } : {}) }]
  })

export const buildSidebarNavigation = (routes: AppRouteRecordRaw[]): AppRouteRecordRaw[] => {
  // 相对地址先按原父级展开，重新分组后仍指向原页面。
  const visible = visibleNavigation(routes)
  const used = new Set<AppRouteRecordRaw>()
  const groups = sections.flatMap((section) => {
    const sources = section.groups.flatMap((key) => visible.filter((route) => route.name === key || route.path === key))
    if (!sources.length) return []
    sources.forEach((route) => used.add(route))
    const children = section.nested
      ? sources.map((route) => route.name === 'ProjectAiManagementGroup'
        ? { ...route, meta: { ...route.meta, title: '智能配置' } } : route)
      : sources.flatMap((route) => route.children || [route])
    return [{
      path: `/navigation/${section.key}`,
      name: `Sidebar_${section.key}`,
      meta: {
        title: section.title, icon: section.icon, alwaysShow: true,
        approvalBadge: sources.some((route) => route.name === 'ProjectApprovalGroup')
      },
      children
    }]
  })
  const home = visible.filter((route) => route.name === 'Home')
  const remaining = visible.filter((route) => !used.has(route) && route.name !== 'Home')
  return [...home, ...groups, ...remaining]
}

export const findSidebarGroup = (routes: AppRouteRecordRaw[], path: string) => {
  const contains = (route: AppRouteRecordRaw): boolean =>
    route.path === path || Boolean(route.children?.some(contains))
  return routes.find(contains)
}

export const findFirstSidebarPage = (routes: AppRouteRecordRaw[]): string | undefined => {
  for (const route of routes) {
    if (route.children?.length) {
      const child = findFirstSidebarPage(route.children)
      if (child) return child
      continue
    }
    if (
      route.component &&
      route.path.startsWith('/') &&
      !route.path.startsWith('//') &&
      !route.path.includes(':')
    ) {
      return route.path
    }
  }
}
