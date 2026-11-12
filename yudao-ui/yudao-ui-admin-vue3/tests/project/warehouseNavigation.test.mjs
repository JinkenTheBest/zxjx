import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import { createPinia, defineStore } from 'pinia'
import { cloneDeep } from 'lodash-es'
import { filterBusinessMenus, withWarehouseNavigation } from '../../src/store/modules/businessMenu.mjs'

const record = { id: '9223372036854775806', name: '真实仓', status: 0 }
const menus = [{ id: 7800, path: '/project', name: '项目', children: [{ id: 99, path: 'warehouse', component: 'project/warehouse/index', componentName: 'ProjectWarehouse', name: '仓库档案', visible: true }] }]
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }
function setup(getWarehouseNavigationList, permissions = new Set(['project:warehouse:query']), roleMenus = menus) {
  let token = 'session-a'
  const registered = [], failures = [], requests = []
  const user = { getPermissions: permissions }
  const source = readFileSync(new URL('../../src/store/modules/permission.ts', import.meta.url), 'utf8').replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const bindings = {
    defineStore, store: createPinia(), cloneDeep, remainingRouter: [], flatMultiLevelRoutes: value => value,
    generateRoute: routes => routes.map(route => ({ ...route, name: route.componentName, children: route.children?.map(child => ({ ...child, name: child.componentName, meta: { title: child.name, hidden: !child.visible } })) })),
    CACHE_KEY: { ROLE_ROUTERS: 'menus' }, useCache: () => ({ wsCache: { get: () => roleMenus } }),
    filterBusinessMenus, withWarehouseNavigation, useUserStoreWithOut: () => user,
    ProjectWarehouseApi: { getWarehouseNavigationList: () => { requests.push('navigation-list'); return getWarehouseNavigationList() } },
    WAREHOUSE_NAVIGATION_PERMISSIONS: ['project:warehouse:query', 'project:product-inbound:query', 'project:product-outbound:query', 'project:material:query'],
    router: { addRoute: route => registered.push(route) }, getAccessToken: () => token,
    ElMessage: { error: message => failures.push(message) }, console: { error() {} }
  }
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  const state = module.exports.usePermissionStore(bindings.store)
  return { state, registered, failures, requests, user, setToken: value => { token = value } }
}
const dynamic = state => state.addRouters.find(route => route.name === 'ProjectWarehouseGroup').children.filter(route => String(route.id).startsWith('warehouse-navigation-'))

test('登录路由读取真实完整目录包含停用仓库，不改写权限', async () => {
  const second = { ...record, id: '2', name: '停用仓', status: 1 }
  const ctx = setup(async () => [record, second])
  await ctx.state.generateRoutes()
  assert.deepEqual(ctx.requests, ['navigation-list'])
  assert.deepEqual(dynamic(ctx.state).map(node => node.meta.title), ['真实仓', '停用仓'])
  assert.deepEqual([...ctx.user.getPermissions], ['project:warehouse:query'])
  assert.equal(ctx.state.addRouters.find(route => route.name === 'ProjectWarehouseGroup').redirect, '/project/warehouse')
})

test('保存后的刷新更新菜单和已注册路由，不累积旧仓名', async () => {
  let name = '旧仓名'
  const ctx = setup(async () => [{ ...record, name }])
  await ctx.state.generateRoutes()
  name = '新仓名'
  await ctx.state.refreshWarehouseNavigation()
  assert.deepEqual(dynamic(ctx.state).map(node => node.meta.title), ['新仓名'])
  assert.equal(ctx.registered.length, 1)
  assert.equal(ctx.registered[0].name, 'ProjectWarehouseGroup')
})

test('目录读取失败显式提示，不退出登录、不把失败冒充空仓成功', async () => {
  const ctx = setup(async () => { throw new Error('Network Error') })
  await ctx.state.generateRoutes()
  assert.match(ctx.state.warehouseNavigationError, /仓库目录加载失败/)
  assert.equal(ctx.failures.length, 1)
  assert.equal(dynamic(ctx.state).length, 0)
  assert.ok(ctx.state.addRouters.some(route => route.name === 'ProjectWarehouseGroup'))
})

test('无目录查看权限不发送请求，旧身份迟到响应不覆盖新身份菜单', async () => {
  const denied = setup(async () => { throw new Error('不应请求') }, new Set())
  await denied.state.generateRoutes()
  assert.equal(denied.requests.length, 0)
  const pending = deferred()
  const ctx = setup(() => pending.promise)
  const run = ctx.state.generateRoutes()
  ctx.setToken('session-b')
  pending.resolve([record]); await run
  assert.deepEqual(ctx.state.addRouters, [])
})

test('只有业务菜单的用户分组跳转到首个真实仓库，保留隐藏的旧业务路径', async () => {
  const roleMenus = [{ ...menus[0], children: [{ id: 21, path: 'product-inbound', component: 'project/material/inbound/index', componentName: 'ProjectProductInbound', name: '入库', visible: true }] }]
  const ctx = setup(async () => [record], new Set(['project:product-inbound:query']), roleMenus)
  await ctx.state.generateRoutes()
  const group = ctx.state.addRouters.find(route => route.name === 'ProjectWarehouseGroup')
  assert.equal(group.redirect, `/project/warehouse/view/${record.id}`)
  assert.ok(group.children.some(route => route.path === '/project/product-inbound' && route.meta.hidden))
  assert.ok(!group.children.some(route => route.path === '/project/warehouse'))
  assert.deepEqual([...ctx.user.getPermissions], ['project:product-inbound:query'])
})
