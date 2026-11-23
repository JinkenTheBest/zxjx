const normalizeRootPath = (path = '') => `/${String(path).replace(/^\/+/, '').split('/')[0]}`

const businessRootNames = new Map([
  ['/project', '项目运营'],
  ['/bpm', '审批与流程'],
  ['/system', '组织与权限']
])

const systemPageSegments = new Set([
  'user',
  'role',
  'menu',
  'tenant',
  'tenant-package',
  'dept',
  'post'
])

const projectPageComponents = new Set([
  'project/approval/index',
  'project/base/index',
  'project/repairlabor/index',
  'project/customer/index',
  'project/freight/index',
  'project/companycost/index',
  'project/monthlyexpense/index',
  'project/contract/index',
  'project/costapply/index',
  'project/costledger/index',
  'project/deliverysignoff/index',
  'project/dispatchhistory/index',
  'project/material/index',
  'project/warehouse/index',
  'project/material/inbound/index',
  'project/materialrequisition/index',
  'project/outsourcing/vendor/index',
  'project/outsourcing/order/index',
  'project/outsourcing/issue/index',
  'project/outsourcing/receipt/index',
  'project/outsourcing/reconciliation/index',
  'project/planapproval/index',
  'project/purchaseapproval/index',
  'project/processtemplate/index',
  'project/processtask/index',
  'project/process/handover/index',
  'project/productoutbound/index',
  'project/quality/acceptance/index',
  'project/quality/acceptanceapplication/index',
  'project/report/index',
  'project/reworkrecord/index',
  'project/stockledger/index',
  'project/stockcostadjustment/index',
  'project/technicalprepare/index',
  'project/workreport/index',
  'project/ai/index',
  'project/ai/rule/index',
  'project/ai/dashboard'
])

const allPermission = '*:*:*'
const hasPermission = (permissions, permission) =>
  permissions.has(allPermission) || permissions.has(permission)

const projectPageDisplayNames = new Map([['plan-approval', '计划申请']])

const projectWorkflowGroupDefinitions = [
  {
    id: -9101,
    path: 'project-business',
    componentName: 'ProjectBusinessGroup',
    name: '项目',
    icon: 'ep:folder-opened',
    pages: new Set(['base', 'contract', 'customer'])
  },
  {
    id: -9102,
    path: 'application',
    componentName: 'ProjectApplicationGroup',
    name: '申请',
    icon: 'ep:tickets',
    pages: new Set([
      'cost-apply',
      'material-requisition',
      'plan-approval',
      'purchase-approval'
    ])
  },
  {
    id: -9103,
    path: 'approval-workbench',
    componentName: 'ProjectApprovalGroup',
    name: '审批',
    icon: 'ep:finished',
    pages: new Set(['approval'])
  },
  {
    id: -9104,
    path: 'process',
    componentName: 'ProjectProcessGroup',
    name: '工序',
    icon: 'ep:set-up',
    pages: new Set([
      'technical-prepare',
      'process-template',
      'process-task',
      'repair-labor',
      'dispatch-history',
      'process-handover',
      'work-report'
    ])
  },
  {
    id: -9105,
    path: 'warehouse',
    componentName: 'ProjectWarehouseGroup',
    name: '仓库',
    icon: 'ep:box',
    pages: new Set(['warehouse', 'material', 'product-inbound', 'product-outbound', 'stock-ledger', 'stock-cost-adjustment'])
  },
  {
    id: -9106,
    path: 'quality',
    componentName: 'ProjectQualityGroup',
    name: '质量',
    icon: 'ep:checked',
    pages: new Set(['acceptance-application', 'acceptance-record', 'rework-record'])
  },
  {
    id: -9107,
    path: 'delivery',
    componentName: 'ProjectDeliveryGroup',
    name: '交付',
    icon: 'ep:finished',
    pages: new Set(['delivery-signoff'])
  },
  {
    id: -9108,
    path: 'finance-report',
    componentName: 'ProjectFinanceReportGroup',
    name: '财务报表',
    icon: 'ep:data-analysis',
    pages: new Set([
      'cost-ledger',
      'freight',
      'company-cost',
      'monthly-expense',
      'report'
    ])
  },
  {
    id: -9109,
    path: 'outsourcing',
    componentName: 'ProjectOutsourcingGroup',
    name: '外协',
    icon: 'ep:connection',
    existingDirectoryPath: 'outsourcing',
    pages: new Set([
      'outsourcing/vendor',
      'outsourcing/order',
      'outsourcing/issue',
      'outsourcing/receipt',
      'outsourcing/reconciliation'
    ])
  },
  {
    id: -9110,
    path: 'ai-management',
    componentName: 'ProjectAiManagementGroup',
    name: 'AI',
    icon: 'ep:setting',
    pages: new Set(['ai', 'ai/rule', 'ai/dashboard'])
  }
]

const otherProjectWorkflowGroup = {
  id: -9199,
  path: 'other-business',
  componentName: 'ProjectOtherBusinessGroup',
  name: '其他业务',
  icon: 'ep:more-filled'
}

const projectWorkflowGroupByPagePath = new Map(
  projectWorkflowGroupDefinitions.flatMap((group) =>
    [...group.pages].map((pagePath) => [pagePath, group])
  )
)

const getRouteSignature = (route) =>
  `${route.path || ''}/${route.component || ''}`.replaceAll('\\', '/').toLowerCase()

const normalizeComponent = (component = '') =>
  String(component).replaceAll('\\', '/').replace(/^\/+/, '').replace(/\.vue$/i, '').toLowerCase()

const normalizeProjectPath = (path = '') =>
  String(path).replaceAll('\\', '/').replace(/^\/+/, '').replace(/^project\//i, '').toLowerCase()

const projectPageByPath = new Map([
  [
    'acceptance-application',
    {
      name: '验收申请',
      component: 'project/quality/acceptanceApplication/index',
      componentName: 'ProjectAcceptanceApplication'
    }
  ]
])

const getProjectPageMeta = (child) =>
  projectPageByPath.get(normalizeProjectPath(child.path)) ||
  (projectPageComponents.has(normalizeComponent(child.component)) ? {} : undefined)

const addDescendants = (id, childrenByParentId, allowedIds) => {
  if (allowedIds.has(id)) return
  allowedIds.add(id)
  for (const child of childrenByParentId.get(id) || []) {
    addDescendants(child.id, childrenByParentId, allowedIds)
  }
}

const addAncestors = (record, recordsById, rootId, allowedIds) => {
  let current = record
  while (current) {
    allowedIds.add(current.id)
    if (current.id === rootId) return
    current = recordsById.get(current.parentId)
  }
}

const isAllowedSystemPage = (route) => {
  if (normalizeComponent(route.component).startsWith('system/social/')) return false
  const signature = getRouteSignature(route)
  return [...systemPageSegments].some(
    (segment) =>
      signature.includes(`/${segment}`) ||
      signature.includes(`system/${segment}`) ||
      signature.includes(`system/${segment.replace('-', '')}`)
  )
}

const isTenantManagementMenu = (record) => {
  const tenantSegment = /(?:^|\/)tenant(?:-?package)?(?:\/|$)/
  return tenantSegment.test(normalizeComponent(record.path)) ||
    tenantSegment.test(normalizeComponent(record.component))
}

const filterSystemChildren = (children = []) =>
  children.flatMap((child) => {
    const nested = filterSystemChildren(child.children || [])
    if (!isAllowedSystemPage(child) && nested.length === 0) return []
    return [{ ...child, ...(nested.length ? { children: nested } : {}) }]
  })

const filterProjectChildren = (children = [], permissions = new Set()) => {
  const hasDirectAiRulePage = children.some(
    (child) => normalizeComponent(child.component) === 'project/ai/rule/index'
  )
  return children.flatMap((child) => {
    const nested = filterProjectChildren(child.children || [], permissions)
    const component = normalizeComponent(child.component)
    const pageMeta = getProjectPageMeta(child)
    if (!pageMeta && nested.length === 0) return []
    const { children: _children, ...childWithoutChildren } = child
    const page = {
        ...childWithoutChildren,
        name: child.name,
        ...(typeof pageMeta === 'object' && !component
          ? { component: pageMeta.component, componentName: pageMeta.componentName }
          : {}),
        ...(nested.length ? { children: nested } : {})
      }
    if (component === 'project/ai/dashboard' && !hasPermission(permissions, 'project:ai:query')) return []
    if (component === 'project/ai/rule/index') {
      return hasPermission(permissions, 'project:ai-rule:query') ? [page] : []
    }
    if (component !== 'project/ai/index') return [page]
    const canViewCredential = hasPermission(permissions, 'project:ai-credential:query')
    const canViewRule = hasPermission(permissions, 'project:ai-rule:query')
    if (!canViewCredential && !canViewRule) return []
    if (!canViewRule || hasDirectAiRulePage) return canViewCredential ? [page] : []
    const rulePage = {
      id: 'business-project-ai-rule',
      parentId: child.id,
      path: 'ai/rule',
      menuPath: 'ai/rule',
      name: 'AI 规则配置',
      component: 'project/ai/rule/index',
      componentName: 'ProjectAiRule',
      visible: true,
      keepAlive: true,
      alwaysShow: false
    }
    return canViewCredential ? [page, rulePage] : [rulePage]
  })
}

const resolveNestedProjectPath = (parentPath, path) => {
  const rawPath = String(path || '').replaceAll('\\', '/')
  const normalizedPath = normalizeProjectPath(rawPath)
  if (rawPath.startsWith('/project/') || rawPath.startsWith('project/')) return normalizedPath
  return [parentPath, normalizedPath].filter(Boolean).join('/')
}

const flattenProjectPages = (children = [], parentPath = '') =>
  children.flatMap((child) => {
    const pagePath = resolveNestedProjectPath(parentPath, child.path)
    const nested = child.children || []
    if (nested.length) return flattenProjectPages(nested, pagePath)
    const { children: _children, ...page } = child
    return [{ ...page, path: pagePath, menuPath: pagePath }]
  })

const applyProjectPageDisplayName = (page) => {
  const displayName = projectPageDisplayNames.get(normalizeProjectPath(page.path))
  return displayName ? { ...page, name: displayName } : page
}

const toProjectRoutePath = (path = '') => {
  const normalized = String(path).replace(/^\/+/, '')
  return normalized.startsWith('project/') ? `/${normalized}` : `/project/${normalized}`
}

const groupProjectChildren = (children = [], parentId = 0) => {
  const pages = flattenProjectPages(children)
  const groups = projectWorkflowGroupDefinitions.flatMap((group) => {
    const groupedPages = pages
      .filter((page) => group.pages.has(normalizeProjectPath(page.path)))
      .map((page) => {
        const namedPage = applyProjectPageDisplayName(page)
        const path = toProjectRoutePath(namedPage.path)
        if (path === '/project/material') {
          return { ...namedPage, path, menuPath: path, visible: false, redirect: '/project/warehouse' }
        }
        return { ...namedPage, path, menuPath: path }
      })
    if (!groupedPages.length) return []
    return [
      {
        id: group.id,
        parentId,
        path: Number(parentId) === 0 ? `/${group.path}` : group.path,
        componentName: group.componentName,
        name: group.name,
        icon: group.icon,
        visible: true,
        keepAlive: true,
        alwaysShow: true,
        children: groupedPages
      }
    ]
  })
  const remaining = pages.filter(
    (page) => !projectWorkflowGroupByPagePath.has(normalizeProjectPath(page.path))
  )
  if (!remaining.length) return groups
  return [
    ...groups,
    {
      ...otherProjectWorkflowGroup,
      parentId,
      path:
        Number(parentId) === 0
          ? `/${otherProjectWorkflowGroup.path}`
          : otherProjectWorkflowGroup.path,
      visible: true,
      keepAlive: true,
      alwaysShow: true,
      children: remaining.map((page) => {
        const namedPage = applyProjectPageDisplayName(page)
        const path = toProjectRoutePath(namedPage.path)
        return { ...namedPage, path, menuPath: path }
      })
    }
  ]
}

export const filterBusinessMenus = (routes = [], permissions = new Set()) =>
  routes.flatMap((route) => {
    const rootPath = normalizeRootPath(route.path)
    if (rootPath === '/project') {
      const children = filterProjectChildren(route.children || [], permissions)
      return groupProjectChildren(children, 0)
    }
    if (rootPath === '/bpm') {
      return [{ ...route, name: '审批与流程' }]
    }
    if (rootPath === '/system') {
      const children = filterSystemChildren(route.children || [])
      return children.length ? [{ ...route, name: '组织与权限', children }] : []
    }
    return []
  })

/** 在已授权的业务分组中展示真实仓库，不生成菜单权限或单仓授权。 */
export const withWarehouseNavigation = (groupedRoutes = [], warehouses = []) => {
  const managementId = 'warehouse-management-directory'
  const cloneRoute = (route) => ({
    ...route,
    ...(route.children ? { children: route.children.map(cloneRoute) } : {})
  })
  const hiddenPagePaths = new Set(['product-inbound', 'product-outbound', 'stock-ledger'])
  return groupedRoutes.map((route) => {
    const group = cloneRoute(route)
    if (group.componentName !== 'ProjectWarehouseGroup') return group
    const existingPages = (group.children || [])
      .flatMap((page) => page.id === managementId ? page.children || [] : [page])
      .filter((page) => page.id !== 'warehouse-detail-route' && !String(page.id).startsWith('warehouse-navigation-'))
      .map((page) =>
        hiddenPagePaths.has(normalizeProjectPath(page.path)) ? { ...page, visible: false } : page
      )
    const warehousePages = warehouses.map((warehouse) => {
      const path = `/project/warehouse/view/${warehouse.id}`
      return {
        id: `warehouse-navigation-${warehouse.id}`,
        parentId: group.id,
        path,
        menuPath: path,
        name: warehouse.name,
        status: warehouse.status,
        component: `project/warehouse/detail?warehouseId=${warehouse.id}`,
        componentName: `ProjectWarehouse_${warehouse.id}`,
        visible: false,
        keepAlive: true,
        alwaysShow: false
      }
    })
    const detailRoute = {
      id: 'warehouse-detail-route',
      parentId: group.id,
      path: '/project/warehouse/view/:warehouseId',
      name: '仓库详情',
      component: 'project/warehouse/detail',
      componentName: 'ProjectWarehouseDetail',
      visible: false,
      keepAlive: true,
      alwaysShow: false
    }
    const catalog = existingPages.find((page) => normalizeProjectPath(page.path) === 'warehouse')
    const management = catalog
      ? { ...catalog, name: '仓库管理' }
      : {
          id: 'warehouse-navigation-list',
          parentId: group.id,
          path: '/project/warehouse',
          menuPath: '/project/warehouse',
          component: 'project/warehouse/index',
          componentName: 'ProjectWarehouse',
          name: '仓库管理',
          icon: 'ep:box',
          visible: true,
          keepAlive: true,
          alwaysShow: false
        }
    const pages = existingPages.map((page) => page === catalog ? management : page)
    if (!catalog) pages.push(management)
    return {
      ...group,
      children: [
        ...pages.filter((page) => page.visible),
        ...pages.filter((page) => !page.visible),
        ...warehousePages,
        detailRoute
      ]
    }
  })
}

const acceptanceActionPermissions = new Set([
  'project:acceptance-application:create',
  'project:acceptance-application:process',
  'project:acceptance-application:update'
])

const isAcceptanceActionMenu = (record) =>
  record.type === 3 && acceptanceActionPermissions.has(record.permission)

/**
 * 过滤菜单管理与授权页面使用的平面菜单记录。
 * 允许页面的所有下级按钮权限会被保留；BPM 需要支持管理员自由配置，因此保留完整子树。
 */
export const filterBusinessMenuRecords = (
  records = [],
  { roleAssignment = false, includeEmptyBusinessRoots = false } = {}
) => {
  const recordsById = new Map(records.map((record) => [record.id, record]))
  const childrenByParentId = new Map()
  for (const record of records) {
    const children = childrenByParentId.get(record.parentId) || []
    children.push(record)
    childrenByParentId.set(record.parentId, children)
  }

  const allowedIds = new Set()
  const hiddenIds = new Set()
  const roots = records.filter(
    (record) =>
      !recordsById.has(record.parentId) && businessRootNames.has(normalizeRootPath(record.path))
  )

  for (const root of roots) {
    const rootPath = normalizeRootPath(root.path)
    if (rootPath === '/bpm') {
      addDescendants(root.id, childrenByParentId, allowedIds)
      continue
    }

    const descendants = []
    const pending = [...(childrenByParentId.get(root.id) || [])]
    while (pending.length) {
      const record = pending.shift()
      if (roleAssignment && rootPath === '/system' && isTenantManagementMenu(record)) {
        addDescendants(record.id, childrenByParentId, hiddenIds)
        continue
      }
      if (rootPath === '/project' && record.parentId === root.id && isAcceptanceActionMenu(record)) {
        allowedIds.add(root.id)
        allowedIds.add(record.id)
      }
      descendants.push(record)
      pending.push(...(childrenByParentId.get(record.id) || []))
    }

    const pageRecords = descendants.filter((record) =>
      rootPath === '/system'
        ? isAllowedSystemPage(record)
        : Boolean(getProjectPageMeta(record))
    )
    for (const pageRecord of pageRecords) {
      addDescendants(pageRecord.id, childrenByParentId, allowedIds)
      addAncestors(pageRecord, recordsById, root.id, allowedIds)
    }
    if (includeEmptyBusinessRoots && root.parentId === 0 && businessRootNames.has(root.path)) {
      allowedIds.add(root.id)
    }
  }

  const rootNamesById = new Map(roots.map((root) => {
    const rootPath = normalizeRootPath(root.path)
    return [root.id, roleAssignment && rootPath === '/bpm' ? '工作流程' : businessRootNames.get(rootPath)]
  }))
  return records.flatMap((record) => {
    if (!allowedIds.has(record.id) || hiddenIds.has(record.id)) return []
    const rootName = rootNamesById.get(record.id)
    return [{ ...record, ...(rootName ? { name: rootName } : {}) }]
  })
}

const getProjectRecordPath = (record, recordsById, projectRootId) => {
  const pathSegments = []
  let current = record
  while (current && current.id !== projectRootId) {
    const pathSegment = normalizeProjectPath(current.path)
    if (pathSegment) pathSegments.unshift(pathSegment)
    current = recordsById.get(current.parentId)
  }
  return pathSegments.join('/')
}

const createPermissionGroupRecord = (projectRoot, group) => ({
  ...projectRoot,
  id: group.id,
  parentId: projectRoot.id,
  name: group.name,
  path: `business-${group.path}`,
  permission: '',
  type: 1,
  component: null,
  componentName: null
})

const acceptancePermissionGroup = { id: -9111, name: '验收申请', path: 'acceptance-application-permissions' }

/** 仅为角色和租户套餐授权树增加展示分类，不改变真实菜单 ID。 */
export const groupBusinessPermissionMenuRecords = (records = []) => {
  const recordsById = new Map(records.map((record) => [record.id, record]))
  const projectRoot = records.find(
    (record) =>
      normalizeRootPath(record.path) === '/project' && !recordsById.has(record.parentId)
  )
  if (!projectRoot) return records.map((record) => ({ ...record }))

  const classifiedPages = new Map()
  const visibleGroupPaths = new Set()
  const unclassifiedPages = []
  for (const record of records) {
    if (!getProjectPageMeta(record)) continue
    const pagePath = getProjectRecordPath(record, recordsById, projectRoot.id)
    const group = projectWorkflowGroupByPagePath.get(pagePath)
    if (group) {
      classifiedPages.set(record.id, { group, pagePath })
      visibleGroupPaths.add(group.path)
    } else {
      unclassifiedPages.push(record)
    }
  }

  const acceptanceView = records.find((record) =>
    record.permission === 'project:acceptance-application:query' &&
    classifiedPages.get(record.id)?.pagePath === 'acceptance-application'
  )
  const isGroupedAcceptanceAction = (record) => isAcceptanceActionMenu(record) &&
    (record.parentId === projectRoot.id || record.parentId === acceptanceView?.id)
  const hasAcceptancePermissions = Boolean(acceptanceView) || records.some(isGroupedAcceptanceAction)
  if (hasAcceptancePermissions) visibleGroupPaths.add('quality')

  const existingDirectoryByPath = new Map(
    records
      .filter((record) => record.parentId === projectRoot.id && !record.component)
      .map((record) => [normalizeProjectPath(record.path), record])
  )
  const reusedDirectoryIds = new Set()
  const groupNodeIds = new Map()
  const groupRecords = projectWorkflowGroupDefinitions.flatMap((group) => {
    if (!visibleGroupPaths.has(group.path)) return []
    const existingDirectory = group.existingDirectoryPath
      ? existingDirectoryByPath.get(group.existingDirectoryPath)
      : undefined
    if (existingDirectory) {
      reusedDirectoryIds.add(existingDirectory.id)
      groupNodeIds.set(group.path, existingDirectory.id)
      return [{ ...existingDirectory, name: group.name }]
    }
    groupNodeIds.set(group.path, group.id)
    return [createPermissionGroupRecord(projectRoot, group)]
  })
  if (hasAcceptancePermissions) {
    // 分组只用于展示；半选分组不会把查看权限带进提交集合。
    groupRecords.push({
      ...createPermissionGroupRecord(projectRoot, acceptancePermissionGroup),
      parentId: groupNodeIds.get('quality')
    })
  }

  if (unclassifiedPages.length) {
    groupNodeIds.set(otherProjectWorkflowGroup.path, otherProjectWorkflowGroup.id)
    groupRecords.push(createPermissionGroupRecord(projectRoot, otherProjectWorkflowGroup))
    for (const record of unclassifiedPages) {
      classifiedPages.set(record.id, {
        group: otherProjectWorkflowGroup,
        pagePath: getProjectRecordPath(record, recordsById, projectRoot.id)
      })
    }
  }

  const getPermissionRecordDisplayName = (record) => {
    let current = record
    while (current && current.id !== projectRoot.id) {
      if (classifiedPages.get(current.id)?.pagePath === 'plan-approval') {
        return String(record.name || '').replace(/^计划审批/, '计划申请')
      }
      current = recordsById.get(current.parentId)
    }
    return record.name
  }

  return records.flatMap((record) => {
    if (record.id === projectRoot.id) return [{ ...record }, ...groupRecords]
    if (reusedDirectoryIds.has(record.id)) return []
    if (record.id === acceptanceView?.id) {
      return [{ ...record, parentId: acceptancePermissionGroup.id, name: '验收申请查看' }]
    }
    if (isGroupedAcceptanceAction(record)) return [{ ...record, parentId: acceptancePermissionGroup.id }]
    const classification = classifiedPages.get(record.id)
    const inheritedDisplayName = getPermissionRecordDisplayName(record)
    if (!classification) return [{ ...record, name: inheritedDisplayName }]
    const displayName =
      projectPageDisplayNames.get(classification.pagePath) || inheritedDisplayName
    return [
      {
        ...record,
        parentId: groupNodeIds.get(classification.group.path),
        name: displayName
      }
    ]
  })
}

/** 按名称和状态筛选菜单，同时保留命中节点的完整上级路径。 */
export const filterBusinessMenuRecordsByQuery = (records = [], query = {}) => {
  const name = String(query.name || '').trim()
  const hasStatus = query.status !== undefined && query.status !== null && query.status !== ''
  if (!name && !hasStatus) return records.map((record) => ({ ...record }))

  const recordsById = new Map(records.map((record) => [record.id, record]))
  const visibleIds = new Set()
  for (const record of records) {
    const matchesName = !name || String(record.name || '').includes(name)
    const matchesStatus = !hasStatus || record.status === query.status
    if (!matchesName || !matchesStatus) continue
    let current = record
    while (current) {
      visibleIds.add(current.id)
      current = recordsById.get(current.parentId)
    }
  }
  return records.filter((record) => visibleIds.has(record.id)).map((record) => ({ ...record }))
}

/**
 * 保存授权时只替换当前产品可管理范围，保留原来已授权但不在页面展示范围内的菜单。
 */
const isPersistedMenuId = (menuId) => Number.isInteger(menuId) && menuId > 0

export const mergeManagedMenuIds = (
  originalMenuIds = [],
  manageableMenuIds = [],
  selectedMenuIds = []
) => {
  const manageableIds = new Set(manageableMenuIds.filter(isPersistedMenuId))
  const hiddenOriginalIds = originalMenuIds.filter(
    (menuId) => isPersistedMenuId(menuId) && !manageableIds.has(menuId)
  )
  const selectedManagedIds = selectedMenuIds.filter(
    (menuId) => isPersistedMenuId(menuId) && manageableIds.has(menuId)
  )
  return [...new Set([...hiddenOriginalIds, ...selectedManagedIds])]
}

export { filterProjectChildren, filterSystemChildren, groupProjectChildren, normalizeRootPath }
