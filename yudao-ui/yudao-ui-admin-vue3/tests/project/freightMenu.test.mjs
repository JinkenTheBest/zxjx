import test from 'node:test'
import assert from 'node:assert/strict'
import { filterBusinessMenus, filterBusinessMenuRecords, groupBusinessPermissionMenuRecords } from '../../src/store/modules/businessMenu.mjs'
const root = { id: 1, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const page = { id: 2, parentId: 1, name: '运费管理', path: 'freight', type: 2, component: 'project/freight/index', componentName: 'ProjectFreight', permission: 'project:freight:query', visible: true }
const create = { id: 3, parentId: 2, name: '运费新增', path: '', type: 3, permission: 'project:freight:create' }
test('PH2-050 运费菜单保留在财务报表组，路径与组件可用', () => {
  const groups = filterBusinessMenus([{ ...root, children: [page] }], new Set(['project:freight:query']))
  const group = groups.find(row => row.name === '财务报表')
  assert.ok(group)
  const route = group.children.find(row => row.id === 2)
  assert.equal(route.path, '/project/freight'); assert.equal(route.component, 'project/freight/index')
  assert.equal(route.componentName, 'ProjectFreight')
  const records = filterBusinessMenuRecords([root, page, create])
  assert.deepEqual(records.map(row => row.id), [1, 2, 3])
  assert.equal(groupBusinessPermissionMenuRecords(records).find(row => row.id === 3).parentId, 2)
})
test('PH2-050 服务端没有授权菜单时不凭权限字符串制造入口', () => {
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], new Set(['*:*:*'])), [])
})
