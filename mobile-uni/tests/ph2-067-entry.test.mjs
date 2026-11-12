import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'

const root = resolve(import.meta.dirname, '..')
const source = readFileSync(resolve(root, 'src/domain/businessMenuCatalog.ts'), 'utf8')
const catalog = {}
new Function('exports', ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 }
}).outputText)(catalog)
const reportMenu = [{ visible: true, children: [{ component: '/project/report/index.vue', visible: true }] }]

test('驾驶舱、AI和经营报表注册独立跨端页面且不重复', () => {
  const pages = JSON.parse(readFileSync(resolve(root, 'src/pages.json'), 'utf8')).pages
  for (const path of ['pages/dashboard/index', 'pages/ai-insights/index', 'pages/reports/index']) {
    const matched = pages.filter(page => page.path === path)
    assert.equal(matched.length, 1, path)
    assert.equal(matched[0].style.navigationStyle, 'custom')
  }
})

test('报表入口以真实可见菜单为准，不要求种子主菜单的导出权限', () => {
  assert.equal(typeof catalog.canAccessProjectReports, 'function')
  assert.equal(catalog.canAccessProjectReports(reportMenu), true)
  const entries = catalog.availableRoutedBusinessEntries(reportMenu, [])
  assert.equal(entries.find(item => item.component === 'project/report/index')?.route, '/pages/reports/index')
})

test('权限字符串或通配权限不能替代缺失/隐藏的报表菜单', () => {
  assert.equal(typeof catalog.canAccessProjectReports, 'function')
  for (const menus of [[], [{ component: 'project/report/index', visible: false }], [{ visible: false, children: reportMenu }]]) {
    assert.equal(catalog.canAccessProjectReports(menus), false)
    assert.equal(catalog.availableRoutedBusinessEntries(menus, ['*:*:*', 'project:report:query', 'project:report:export']).some(item => item.route === '/pages/reports/index'), false)
  }
})

test('驾驶舱沿原query权限，AI同时保持原菜单与query限制', () => {
  assert.equal(catalog.availableRoutedBusinessEntries([], []).some(item => item.component === 'project/dashboard/index'), false)
  assert.equal(catalog.availableRoutedBusinessEntries([], ['project:dashboard:query']).find(item => item.component === 'project/dashboard/index')?.route, '/pages/dashboard/index')
  const aiMenu = [{ component: 'project/ai/dashboard' }]
  assert.equal(catalog.availableRoutedBusinessEntries(aiMenu, []).some(item => item.component === 'project/ai/dashboard'), false)
  assert.equal(catalog.availableRoutedBusinessEntries([], ['project:ai:query']).some(item => item.component === 'project/ai/dashboard'), false)
  assert.equal(catalog.availableRoutedBusinessEntries(aiMenu, ['project:ai:query']).find(item => item.component === 'project/ai/dashboard')?.route, '/pages/ai-insights/index')
})

test('其他业务菜单仍要求原操作权限，取消的仓库/成品移动入口不被开放', () => {
  const menus = [{ component: 'project/companycost/index' }, { component: 'project/warehouse/index' }, { component: 'project/productoutbound/index' }]
  assert.equal(catalog.availableRoutedBusinessEntries(menus, []).length, 0)
  const entries = catalog.availableRoutedBusinessEntries(menus, ['project:company-cost:query'])
  assert.deepEqual(entries.map(item => item.route), ['/pages/company-cost/index'])
})
