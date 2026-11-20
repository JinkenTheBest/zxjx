import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import { defineComponent, h } from 'vue'
import { createRouter, createMemoryHistory, createWebHashHistory, RouterView } from 'vue-router'
import { cloneDeep, omit } from 'lodash-es'
import qs from 'qs'
import * as businessMenu from '../../src/store/modules/businessMenu.mjs'

const { filterBusinessMenus, filterBusinessMenuRecords, groupBusinessPermissionMenuRecords, mergeManagedMenuIds } = businessMenu

const root = { id: 7800, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const warehouse = { id: 9901, parentId: 7800, name: '仓库档案', path: 'warehouse', type: 2, component: 'project/warehouse/index', componentName: 'ProjectWarehouse', permission: 'project:warehouse:query', visible: true }
const buttons = [
  { id: 9902, parentId: 9901, name: '仓库新增', path: '', type: 3, permission: 'project:warehouse:create' },
  { id: 9903, parentId: 9901, name: '仓库编辑', path: '', type: 3, permission: 'project:warehouse:update' }
]
const stockCostAdjustment = { id: 9920, parentId: 7800, name: '成本调整', path: 'stock-cost-adjustment', type: 2, component: 'project/stockCostAdjustment/index', componentName: 'ProjectStockCostAdjustment', permission: 'project:stock-cost-adjustment:query', visible: true }

test('后端仓库菜单进入仓库分组并保留真实路径与组件，不凭权限制造入口', () => {
  const input = [{ ...root, children: [warehouse] }], before = structuredClone(input)
  const groups = filterBusinessMenus(input, new Set(['project:warehouse:query']))
  const group = groups.find(item => item.name === '仓库')
  assert.ok(group, '仓库档案菜单不能被前端白名单过滤')
  assert.equal(group.children[0].path, '/project/warehouse')
  assert.equal(group.children[0].component, 'project/warehouse/index')
  assert.equal(group.children[0].componentName, 'ProjectWarehouse')
  assert.deepEqual(input, before)
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], new Set(['*:*:*'])), [])
})

test('授权树保留仓库页面与按钮真实ID，虚拟分组不生成真实授权', () => {
  const records = filterBusinessMenuRecords([root, warehouse, ...buttons])
  assert.deepEqual(records.map(item => item.id), [7800, 9901, 9902, 9903])
  const grouped = groupBusinessPermissionMenuRecords(records)
  const group = grouped.find(item => item.name === '仓库')
  assert.equal(grouped.find(item => item.id === 9901).parentId, group.id)
  assert.equal(grouped.find(item => item.id === 9902).parentId, 9901)
  assert.deepEqual(mergeManagedMenuIds([], grouped.map(item => item.id), [group.id, 9901]), [9901])
})

const actualWarehouses = [
  { id: '9223372036854775806', name: '原料 & 备件?区/#甲', status: 0 },
  { id: '9223372036854775805', name: '停用成品仓', status: 1 }
]
const legacyPages = [
  { id: 9904, parentId: root.id, name: '物料档案', path: 'material', component: 'project/material/index', componentName: 'ProjectMaterial', visible: true },
  { id: 9905, parentId: root.id, name: '物料入库', path: 'product-inbound', component: 'project/material/inbound/index', componentName: 'ProjectProductInbound', visible: true },
  { id: 9906, parentId: root.id, name: '成品出库', path: 'product-outbound', component: 'project/productOutbound/index', componentName: 'ProjectProductOutbound', visible: true },
  { id: 9907, parentId: root.id, name: '库存台账', path: 'stock-ledger', component: 'project/stockLedger/index', componentName: 'ProjectStockLedger', visible: true }
]
const groupedRoutes = () => filterBusinessMenus([{ ...root, children: [warehouse, ...legacyPages] }])
const withNavigation = (routes, warehouses) => {
  assert.equal(typeof businessMenu.withWarehouseNavigation, 'function', 'PH2-035 实际仓库导航函数尚未实现')
  return businessMenu.withWarehouseNavigation(routes, warehouses)
}
const warehouseGroup = routes => routes.find(route => route.componentName === 'ProjectWarehouseGroup')
const dynamicChildren = routes => warehouseGroup(routes).children.filter(route => String(route.id).startsWith('warehouse-navigation-'))

test('真实仓目录保留大ID、名称和停用状态，名称不参与地址或查询参数', () => {
  const input = groupedRoutes(), before = structuredClone(input), catalog = structuredClone(actualWarehouses)
  const result = withNavigation(input, catalog)
  const dynamic = dynamicChildren(result)
  assert.equal(dynamic.length, 2)
  actualWarehouses.forEach((item, index) => {
    const route = dynamic[index]
    assert.equal(route.id, `warehouse-navigation-${item.id}`)
    assert.equal(route.parentId, warehouseGroup(result).id)
    assert.equal(route.path, `/project/warehouse/view/${item.id}`)
    assert.equal(route.menuPath, route.path)
    assert.equal(route.component, `project/warehouse/detail?warehouseId=${item.id}`)
    assert.equal(route.componentName, `ProjectWarehouse_${item.id}`)
    assert.equal(route.name, item.name)
    assert.equal(route.status, item.status)
    assert.equal(route.visible, true)
    assert.equal(route.children, undefined)
    assert.equal(route.permission, undefined)
  })
  assert.deepEqual(input, before)
  assert.deepEqual(catalog, actualWarehouses)
})

test('物料档案转到仓库管理，旧出入库台账只隐藏菜单不丢失真实路由', () => {
  const input = groupedRoutes(), result = withNavigation(input, actualWarehouses)
  const children = warehouseGroup(result).children
  const management = children.find(route => route.path === '/project/warehouse')
  assert.equal(management.component, 'project/warehouse/index')
  assert.equal(management.visible, true)
  const archive = children.find(route => route.path === '/project/material')
  assert.equal(archive.visible, false)
  assert.equal(archive.redirect, '/project/warehouse')
  for (const page of legacyPages.slice(1)) {
    const current = children.find(route => route.id === page.id)
    assert.equal(current.visible, false)
    assert.equal(current.path, `/project/${page.path}`)
    assert.equal(current.component, page.component)
    assert.equal(current.componentName, page.componentName)
  }
  assert.ok(warehouseGroup(input).children.filter(route => route.path !== '/project/material').every(route => route.visible))
})

test('缺少仓库分组时不制造入口或改变其他分组', () => {
  const input = [{ id: 1, componentName: 'ProjectBusinessGroup', path: '/project-business', children: [{ ...warehouse }] }]
  const before = structuredClone(input)
  assert.deepEqual(withNavigation(input, actualWarehouses), before)
  assert.deepEqual(input, before)
  assert.deepEqual(withNavigation([], actualWarehouses), [])
})

test('空目录只展示仓库管理，不产生默认仓或伪仓', () => {
  const result = withNavigation(groupedRoutes(), [])
  assert.equal(dynamicChildren(result).length, 0)
  assert.deepEqual(warehouseGroup(result).children.filter(route => route.visible).map(route => route.path), ['/project/warehouse'])
})

test('重复组装、改名和移除目录均替换原动态项，不累积旧名称或旧仓库', () => {
  const once = withNavigation(groupedRoutes(), actualWarehouses), before = structuredClone(once)
  assert.deepEqual(withNavigation(once, actualWarehouses), once)
  const renamed = [{ ...actualWarehouses[0], name: '新仓名' }]
  const updated = withNavigation(once, renamed)
  assert.equal(dynamicChildren(updated).length, 1)
  assert.equal(dynamicChildren(updated)[0].name, '新仓名')
  assert.equal(dynamicChildren(updated)[0].path, dynamicChildren(once)[0].path)
  assert.equal(dynamicChildren(withNavigation(updated, [])).length, 0)
  assert.deepEqual(once, before)
})

test('实际仓导航的字符串ID不进入真实授权，原授权树过滤不受影响', () => {
  const nodes = dynamicChildren(withNavigation(groupedRoutes(), actualWarehouses))
  assert.deepEqual(mergeManagedMenuIds([], [warehouse.id, ...nodes.map(node => node.id)], [warehouse.id, ...nodes.map(node => node.id)]), [warehouse.id])
  const records = filterBusinessMenuRecords([root, warehouse, ...buttons])
  assert.deepEqual(records.map(record => record.id), [7800, 9901, 9902, 9903])
})

function compileModule(source, bindings = {}) {
  const stripped = source.replace(/^import[^\n]*\n/gm, '')
  const code = ts.transpileModule(stripped, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}

function routeGenerator() {
  const source = readFileSync(new URL('../../src/utils/routerHelper.ts', import.meta.url), 'utf8')
  const { isUrl } = compileModule(readFileSync(new URL('../../src/utils/is.ts', import.meta.url), 'utf8'))
  // 替换 Vite 组件目录和布局加载，直接执行实际路由生成与跳转。
  const modules = Object.fromEntries([warehouse.component, stockCostAdjustment.component, ...legacyPages.map(page => page.component), 'project/warehouse/detail'].map(component => [`../views/${component}.vue`, async () => ({ default: {} })]))
  const routableSource = source
    .replace("import.meta.glob('../views/**/*.{vue,tsx}')", 'viewModules')
    .replace("import('@/layout/Layout.vue')", 'Promise.resolve({ default: { render: () => null } })')
  const { generateRoute } = compileModule(routableSource, { viewModules: modules, defineComponent, h, createRouter, createWebHashHistory, RouterView, isUrl, cloneDeep, omit, qs })
  return { generateRoute, modules }
}

test('旧独立物料档案地址进入仓库管理，物料菜单权限仍可配置', async () => {
  const { generateRoute } = routeGenerator()
  const input = filterBusinessMenus([{ ...root, children: [legacyPages[0]] }])
  const routes = generateRoute(withNavigation(input, []))
  const router = createRouter({ history: createMemoryHistory(), routes })

  assert.equal(router.resolve('/project/material').meta.hidden, true)
  await router.push('/project/material')
  assert.equal(router.currentRoute.value.path, '/project/warehouse')
  assert.deepEqual(filterBusinessMenuRecords([root, legacyPages[0]]).map(menu => menu.id), [root.id, legacyPages[0].id])
})

test('真实路由生成器保留两个仓库独立名称和meta.query，隐藏旧路由仍可匹配', () => {
  const { generateRoute, modules } = routeGenerator()
  const input = groupedRoutes(), before = structuredClone(input)
  const routes = generateRoute(withNavigation(input, actualWarehouses))
  const router = createRouter({ history: createMemoryHistory(), routes })
  actualWarehouses.forEach(item => {
    const resolved = router.resolve(`/project/warehouse/view/${item.id}`)
    assert.equal(resolved.name, `ProjectWarehouse_${item.id}`)
    assert.equal(resolved.meta.title, item.name)
    assert.deepEqual(resolved.meta.query, { warehouseId: item.id })
    assert.equal(resolved.meta.hidden, false)
    assert.equal(resolved.matched.at(-1).components.default, modules['../views/project/warehouse/detail.vue'])
  })
  for (const page of legacyPages.slice(1)) {
    const resolved = router.resolve(`/project/${page.path}`)
    assert.equal(resolved.name, page.componentName)
    assert.equal(resolved.meta.hidden, true)
    assert.equal(typeof resolved.matched.at(-1).components.default, 'function')
  }
  assert.deepEqual(input, before)
})

test('仅入库菜单用户的真实生成路由优先排列实际仓库，隐藏入库路由仍保留', () => {
  const input = filterBusinessMenus([{ ...root, children: [legacyPages[1]] }])
  const { generateRoute } = routeGenerator()
  const routes = generateRoute(withNavigation(input, actualWarehouses))
  const group = routes.find(route => route.name === 'ProjectWarehouseGroup')
  assert.equal(group.children[0].path, `/project/warehouse/view/${actualWarehouses[0].id}`)
  assert.equal(group.children[0].meta.hidden, false)
  const inbound = group.children.find(route => route.name === 'ProjectProductInbound')
  assert.equal(inbound.meta.hidden, true)
  assert.equal(inbound.path, '/project/product-inbound')
  const full = warehouseGroup(withNavigation(groupedRoutes(), actualWarehouses)).children
  assert.deepEqual(full.slice(0, 4).map(route => route.path), ['/project/warehouse', '/project/material', ...actualWarehouses.map(item => `/project/warehouse/view/${item.id}`)])
})

test('空目录与未知仓直达匹配隐藏详情路由，重复组装不复制该路由', () => {
  const { generateRoute, modules } = routeGenerator()
  for (const catalog of [[], actualWarehouses]) {
    const input = withNavigation(groupedRoutes(), catalog)
    const fallback = warehouseGroup(input).children.find(route => route.componentName === 'ProjectWarehouseDetail')
    assert.ok(fallback, '应保留隐藏详情路由供目录失败或不存在仓直达')
    assert.equal(fallback.path, '/project/warehouse/view/:warehouseId')
    assert.equal(fallback.component, 'project/warehouse/detail')
    assert.equal(fallback.visible, false)
    assert.equal(typeof fallback.id, 'string')
    assert.equal(fallback.id.startsWith('warehouse-navigation-'), false)
    assert.deepEqual(mergeManagedMenuIds([], [fallback.id], [fallback.id]), [])
    const repeated = withNavigation(input, catalog)
    assert.equal(warehouseGroup(repeated).children.filter(route => route.componentName === 'ProjectWarehouseDetail').length, 1)
    const router = createRouter({ history: createMemoryHistory(), routes: generateRoute(repeated) })
    const id = '9223372036854775804'
    const resolved = router.resolve(`/project/warehouse/view/${id}`)
    assert.equal(resolved.name, 'ProjectWarehouseDetail')
    assert.equal(resolved.params.warehouseId, id)
    assert.equal(resolved.meta.hidden, true)
    assert.equal(resolved.matched.at(-1).components.default, modules['../views/project/warehouse/detail.vue'])
  }
})

test('PH2-034 成本调整真实菜单归仓库分组，保留独立路径和权限且不制造入口', () => {
  const input = [{ ...root, children: [stockCostAdjustment] }], before = structuredClone(input)
  const groups = filterBusinessMenus(input, new Set(['project:stock-cost-adjustment:query']))
  const group = warehouseGroup(groups)
  assert.ok(group)
  assert.deepEqual(group.children, [{ ...stockCostAdjustment, path: '/project/stock-cost-adjustment', menuPath: '/project/stock-cost-adjustment' }])
  assert.deepEqual(input, before)
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], new Set(['project:stock-cost-adjustment:query'])), [])
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], new Set(['*:*:*'])), [])
})

test('PH2-034 成本调整授权树保留真实ID及独立按钮，不加入旧仓库权限', () => {
  const finance = { id: 9921, parentId: stockCostAdjustment.id, name: '财务审核', path: '', type: 3, permission: 'project:stock-cost-adjustment:finance' }
  const input = [root, stockCostAdjustment, finance], before = structuredClone(input)
  const records = filterBusinessMenuRecords(input)
  assert.deepEqual(records.map(item => item.id), [7800, 9920, 9921])
  const grouped = groupBusinessPermissionMenuRecords(records)
  const group = grouped.find(item => item.name === '仓库')
  assert.ok(group)
  assert.equal(grouped.find(item => item.id === 9920).parentId, group.id)
  assert.equal(grouped.find(item => item.id === 9921).parentId, 9920)
  assert.deepEqual(mergeManagedMenuIds([], grouped.map(item => item.id), [group.id, 9920, 9921]), [9920, 9921])
  assert.deepEqual(grouped.filter(item => item.permission).map(item => item.permission), ['project:stock-cost-adjustment:query', 'project:stock-cost-adjustment:finance'])
  assert.deepEqual(input, before)
})

test('PH2-034 成本调整经实际路由生成器匹配独立组件，仓库导航装配保持可见', () => {
  const input = filterBusinessMenus([{ ...root, children: [stockCostAdjustment, warehouse, ...legacyPages] }])
  const { generateRoute, modules } = routeGenerator()
  const router = createRouter({ history: createMemoryHistory(), routes: generateRoute(withNavigation(input, actualWarehouses)) })
  const resolved = router.resolve('/project/stock-cost-adjustment')
  assert.equal(resolved.name, 'ProjectStockCostAdjustment')
  assert.equal(resolved.meta.title, '成本调整')
  assert.equal(resolved.meta.hidden, false)
  assert.equal(resolved.matched.at(-1).components.default, modules['../views/project/stockCostAdjustment/index.vue'])
})
