import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => { const file = join(root, path); assert.equal(existsSync(file), true, `缺少PH2-065文件：${path}`); return readFileSync(file, 'utf8') }

test('注册外协列表详情与表单页面', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  assert.ok(pages.includes('pages/outsourcing/index'))
  assert.ok(pages.includes('pages/outsourcing/form'))
})

test('外协API覆盖供应商订单虚拟发出返回与对账', () => {
  const api = read('src/api/outsourcing.ts')
  for (const endpoint of ['/project/outsourcing/vendor', '/project/outsourcing/order', '/project/outsourcing/issue', '/project/outsourcing/receipt', '/project/outsourcing/reconciliation']) assert.ok(api.includes(endpoint), endpoint)
  assert.match(api, /endpoints\[type\]\}\/page/)
  for (const endpoint of ['/create', '/get']) assert.ok(api.includes(endpoint), endpoint)
  assert.match(api, /action: Exclude<OutsourcingAction, 'update'>/)
  assert.match(api, /endpoints\[type\]\}\/\$\{action\}/)
})

test('新外协订单固定维修并使用项目产品数量', () => {
  const form = read('src/pages/outsourcing/form.vue')
  assert.match(read('src/domain/outsourcingForm.ts'), /orderType:\s*'REPAIR'/)
  assert.match(read('src/api/outsourcing.ts'), /project-product/)
  assert.match(form, /送修数量/)
  assert.doesNotMatch(form, /委外加工|投入物料|产出物料/)
})

test('虚拟发出返回不要求仓库并区分修好与未修好', () => {
  const form = read('src/pages/outsourcing/form.vue')
  assert.match(form, /发出数量/)
  assert.match(form, /修好返回数量/)
  assert.match(form, /未修好返回数量/)
  assert.doesNotMatch(form, /sourceWarehouse|targetWarehouse|出库仓库|入库仓库/)
})

test('外协五个入口全部接通且旧历史明确只读', () => {
  const catalog = read('src/domain/businessMenuCatalog.ts')
  for (const type of ['vendor', 'order', 'issue', 'receipt', 'reconciliation']) assert.match(catalog, new RegExp(`pages/outsourcing/index\\?type=${type}`))
  assert.match(read('src/pages/outsourcing/index.vue'), /历史加工单只读/)
})
