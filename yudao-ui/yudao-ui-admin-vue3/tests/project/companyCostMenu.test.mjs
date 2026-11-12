import test from 'node:test'
import assert from 'node:assert/strict'
import { filterBusinessMenus, filterBusinessMenuRecords } from '../../src/store/modules/businessMenu.mjs'
const root = { id: 1, parentId: 0, name: '项目管理', path: '/project', type: 1 }
const page = { id: 2, parentId: 1, name: '公司成本', path: 'company-cost', type: 2, component: 'project/companyCost/index', componentName: 'ProjectCompanyCost', permission: 'project:company-cost:query', visible: true }
const create = { id: 3, parentId: 2, name: '公司费用新增', path: '', type: 3, permission: 'project:company-cost:create' }
test('PH2-047 公司成本路由/侧栏及授权树均可见', () => {
  const group=filterBusinessMenus([{...root,children:[page]}],new Set(['project:company-cost:query'])).find(row=>row.name==='财务报表')
  assert.ok(group); assert.equal(group.children[0].path,'/project/company-cost'); assert.equal(group.children[0].component,'project/companyCost/index')
  assert.deepEqual(filterBusinessMenuRecords([root,page,create]).map(row=>row.id),[1,2,3])
})
test('PH2-047 无服务端公司成本菜单时不制造越权入口', () => {
  assert.deepEqual(filterBusinessMenus([{...root,children:[]}],new Set(['*:*:*'])),[])
})
