import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-072文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册公司成本列表表单详情并接入权限功能目录', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/company-cost/index', 'pages/company-cost/form', 'pages/company-cost/detail']) assert.ok(pages.includes(path), `未注册：${path}`)
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /project\/companycost\/index[\s\S]*公司成本[\s\S]*\/pages\/company-cost\/index[\s\S]*project:company-cost:query/)
})

test('公司成本API复用PC列表汇总详情新增接口并规范长整型编号', () => {
  const api = read('src/api/companyCost.ts')
  for (const endpoint of ['/project/company-cost/page', '/project/company-cost/summary', '/project/company-cost/get', '/project/company-cost/create']) assert.ok(api.includes(endpoint), `缺少公司成本接口：${endpoint}`)
  assert.match(api, /normalizeLongId/)
})

test('列表覆盖日期类型来源筛选汇总分页及权限按钮', () => {
  const page = read('src/pages/company-cost/index.vue')
  for (const token of ['开始日期', '结束日期', '费用类型', '费用来源', 'MANUAL', 'MATERIAL_REQUISITION', 'MONTHLY_EXPENSE', '筛选合计', 'BusinessPager', '新增费用', '查看详情']) assert.ok(page.includes(token), `公司成本列表缺少：${token}`)
  for (const permission of ['project:company-cost:query', 'project:company-cost:create']) assert.ok(page.includes(permission), `公司成本列表缺少权限：${permission}`)
})

test('新增表单覆盖五项字段、金额校验和幂等提交且允许历史日期', () => {
  const form = read('src/pages/company-cost/form.vue')
  for (const token of ['费用日期', '费用类型', '金额（元）', '用途', '备注', 'createCompanyCost', 'createRequestId', 'project:company-cost:create', 'BusinessDatePicker']) assert.ok(form.includes(token), `公司成本表单缺少：${token}`)
  assert.match(form, /\^\\d\{1,16\}\(\\\.\\d\{1,2\}\)\?\$/)
  assert.doesNotMatch(form, /:start="today\(\)"/)
})

test('详情完整展示来源、审计和文本字段且没有修改作废确认按钮', () => {
  const detail = read('src/pages/company-cost/detail.vue')
  for (const token of ['记录编号', '费用日期', '费用类型', '金额（元）', '费用来源', '来源单据', '录入人', '录入时间', '用途', '备注']) assert.ok(detail.includes(token), `公司成本详情缺少：${token}`)
  assert.match(detail, /project:company-cost:query/)
  assert.doesNotMatch(detail, />\s*(修改|作废|确认|删除)\s*</)
})
