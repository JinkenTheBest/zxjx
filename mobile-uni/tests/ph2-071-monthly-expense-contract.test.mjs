import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import { resolve, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
test('PH2-071三页注册自定义导航并有真实源码', () => {
  const pages = JSON.parse(readFileSync(resolve(root, 'pages.json'), 'utf8')).pages
  for (const name of ['index', 'form', 'detail']) {
    assert.ok(existsSync(resolve(root, `pages/monthly-expense/${name}.vue`)), `月费${name}页缺失`)
    assert.equal(pages.find((item) => item.path === `pages/monthly-expense/${name}`)?.style.navigationStyle, 'custom')
  }
})
test('PH2-071财务入口仍须真实菜单component及月费query双授权', () => {
  const exports = {}
  new Function('exports', ts.transpileModule(readFileSync(resolve(root, 'domain/businessMenuCatalog.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(exports)
  const menus = [{ component: 'project/monthlyExpense/index', visible: true }]
  const route = '/pages/monthly-expense/index'
  assert.equal(exports.availableRoutedBusinessEntries(menus, ['project:monthly-expense:query']).find((entry) => entry.route === route)?.group, '财务')
  assert.equal(exports.availableRoutedBusinessEntries([], ['project:monthly-expense:query']).some((entry) => entry.route === route), false)
  assert.equal(exports.availableRoutedBusinessEntries(menus, []).some((entry) => entry.route === route), false)
})
