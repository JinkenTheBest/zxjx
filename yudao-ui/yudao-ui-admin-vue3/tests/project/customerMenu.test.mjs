import assert from 'node:assert/strict'
import { test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import { createMemoryHistory, createRouter } from 'vue-router'
import {
  filterBusinessMenus,
  filterBusinessMenuRecords,
  groupBusinessPermissionMenuRecords,
  mergeManagedMenuIds
} from '../../src/store/modules/businessMenu.mjs'

const root = { id: 7800, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const customer = {
  id: 8003, parentId: 7800, name: '客户管理', path: 'customer', type: 2,
  component: 'project/customer/index', componentName: 'ProjectCustomer',
  permission: 'project:customer:query', visible: true, keepAlive: true
}
const buttons = [
  { id: 8004, parentId: 8003, name: '客户新增', path: '', type: 3, permission: 'project:customer:create' },
  { id: 8005, parentId: 8003, name: '客户编辑', path: '', type: 3, permission: 'project:customer:update' }
]

test('后端返回的客户菜单保留在项目分组且保持页面路由与组件', () => {
  const input = [{ ...root, children: [customer] }]
  const before = structuredClone(input)
  const result = filterBusinessMenus(input, new Set(['project:customer:query']))
  const group = result.find((item) => item.name === '项目')
  assert.ok(group, '客户菜单不能被前端白名单删除')
  const page = group.children.find((item) => item.id === customer.id)
  assert.ok(page)
  assert.equal(page.path, '/project/customer')
  assert.equal(page.component, 'project/customer/index')
  assert.equal(page.componentName, 'ProjectCustomer')
  assert.equal(page.visible, true)
  assert.deepEqual(input, before)
})

test('菜单管理和授权树保留客户页面及两个按钮的真实ID', () => {
  const filtered = filterBusinessMenuRecords([root, customer, ...buttons])
  assert.deepEqual(filtered.map((item) => item.id), [7800, 8003, 8004, 8005])
  const grouped = groupBusinessPermissionMenuRecords(filtered)
  const group = grouped.find((item) => item.name === '项目')
  assert.ok(group)
  assert.equal(grouped.find((item) => item.id === 8003).parentId, group.id)
  assert.equal(grouped.find((item) => item.id === 8004).parentId, 8003)
  assert.equal(grouped.find((item) => item.id === 8005).parentId, 8003)
  assert.deepEqual(mergeManagedMenuIds([], grouped.map((item) => item.id), [group.id, 8003]), [8003])
})

test('服务端没有返回客户菜单时不凭权限字符串创建入口', () => {
  const result = filterBusinessMenus([{ ...root, children: [] }], new Set(['*:*:*']))
  assert.deepEqual(result, [])
})

test('客户菜单经实际路由生成器注册后可匹配客户页面组件', async () => {
  const server = await createServer({
    root: fileURLToPath(new URL('../../', import.meta.url)),
    appType: 'custom', mode: 'test',
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  try {
    const { generateRoute } = await server.ssrLoadModule('/src/utils/routerHelper.ts')
    const routes = generateRoute(filterBusinessMenus([{ ...root, children: [customer] }]))
    const router = createRouter({ history: createMemoryHistory(), routes })
    const resolved = router.resolve('/project/customer')
    assert.equal(resolved.name, 'ProjectCustomer')
    assert.equal(resolved.matched.at(-1).path, '/project/customer')
    assert.equal(typeof resolved.matched.at(-1).components.default, 'function')
    assert.equal(resolved.meta.hidden, false)
  } finally {
    await server.close()
  }
})
