import test from 'node:test'
import assert from 'node:assert/strict'
import { filterBusinessMenus, filterBusinessMenuRecords } from '../../src/store/modules/businessMenu.mjs'

const root = { id: 7800, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const page = { id: 8006, parentId: 7800, name: '维修工费', path: 'repair-labor', type: 2, component: 'project/repairLabor/index', permission: 'project:repair-labor:create', visible: true }
test('维修工费沿用既有授权并归入工序独立页面', () => {
  const menus = filterBusinessMenus([{ ...root, children: [page] }], new Set(['project:repair-labor:create']))
  const group = menus.find(item => item.name === '工序')
  assert.ok(group)
  assert.equal(group.children[0].path, '/project/repair-labor')
  assert.equal(group.children[0].component, 'project/repairLabor/index')
  assert.deepEqual(filterBusinessMenuRecords([root, page]).map(item => item.id), [7800, 8006])
})
test('无服务端菜单时不自行制造维修工费入口', () => {
  assert.deepEqual(filterBusinessMenus([{ ...root, children: [] }], new Set(['*:*:*'])), [])
})
