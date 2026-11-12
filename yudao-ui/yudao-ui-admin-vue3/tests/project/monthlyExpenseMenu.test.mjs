import test from 'node:test'
import assert from 'node:assert/strict'
import {
  filterBusinessMenus,
  filterBusinessMenuRecords,
  groupBusinessPermissionMenuRecords,
  mergeManagedMenuIds
} from '../../src/store/modules/businessMenu.mjs'

const root = { id: 1, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const page = {
  id: 2,
  parentId: 1,
  name: '月度费用',
  path: 'monthly-expense',
  type: 2,
  component: 'project/monthlyExpense/index',
  componentName: 'ProjectMonthlyExpense',
  permission: 'project:monthly-expense:query',
  visible: true
}
const buttons = [
  { id: 3, parentId: 2, name: '月费新增', path: '', type: 3, permission: 'project:monthly-expense:create' },
  { id: 4, parentId: 2, name: '月费修改', path: '', type: 3, permission: 'project:monthly-expense:update' },
  { id: 5, parentId: 2, name: '月费确认', path: '', type: 3, permission: 'project:monthly-expense:confirm' }
]

test('PH2-041 月费菜单归财务报表组并保留服务端组件和真实ID', () => {
  const routes = [{ ...root, children: [page] }]
  const original = structuredClone(routes)
  const groups = filterBusinessMenus(routes, new Set(['project:monthly-expense:query']))

  assert.equal(groups.length, 1)
  assert.equal(groups[0].name, '财务报表')
  assert.deepEqual(groups[0].children, [{
    ...page,
    path: '/project/monthly-expense',
    menuPath: '/project/monthly-expense'
  }])
  assert.deepEqual(routes, original)
})

test('PH2-041 月费页面和三个操作按钮均保留在可管理菜单中', () => {
  const records = [root, page, ...buttons]
  const original = structuredClone(records)
  const filtered = filterBusinessMenuRecords(records)

  assert.deepEqual(filtered.map(row => row.id), [1, 2, 3, 4, 5])
  assert.deepEqual(filtered.filter(row => row.type === 3), buttons)
  assert.equal(filtered.find(row => row.id === page.id).permission, page.permission)
  assert.deepEqual(records, original)
})

test('PH2-041 月费授权树归组不改变真实ID或自动增加授权', () => {
  const records = filterBusinessMenuRecords([root, page, ...buttons])
  const original = structuredClone(records)
  const grouped = groupBusinessPermissionMenuRecords(records)
  const finance = grouped.find(row => row.name === '财务报表')

  assert.ok(finance)
  assert.equal(finance.permission, '')
  assert.deepEqual(grouped.filter(row => row.id > 0).map(row => row.id), [1, 2, 3, 4, 5])
  assert.equal(grouped.find(row => row.id === page.id).parentId, finance.id)
  assert.equal(grouped.find(row => row.id === page.id).permission, page.permission)
  assert.deepEqual(grouped.filter(row => row.type === 3), buttons)
  assert.deepEqual(records, original)

  const originalMenuIds = [999, root.id]
  const manageableMenuIds = grouped.map(row => row.id)
  assert.deepEqual(
    mergeManagedMenuIds(originalMenuIds, manageableMenuIds, [root.id, finance.id]),
    originalMenuIds
  )
  assert.deepEqual(originalMenuIds, [999, root.id])
})

test('PH2-041 服务端没有月费菜单时不凭权限字符串制造入口', () => {
  const permissions = new Set(['*:*:*', 'project:monthly-expense:query'])
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], permissions), [])
})
