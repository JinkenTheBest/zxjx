import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-070文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册维修普通工费列表详情表单并接入功能目录', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/repair-labor/index', 'pages/repair-labor/detail', 'pages/repair-labor/form']) assert.ok(pages.includes(path), `未注册：${path}`)
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /project\/repairlabor\/index[\s\S]*维修普通工费[\s\S]*工序[\s\S]*\/pages\/repair-labor\/index[\s\S]*project:base:query/)
})

test('维修工费API支持分页且复用既有汇总记录新增接口', () => {
  const api = read('src/api/projectProcess.ts')
  for (const endpoint of ['/project/repair-labor/summary', '/project/repair-labor/page', '/project/repair-labor/create']) assert.ok(api.includes(endpoint), `缺少维修工费接口：${endpoint}`)
  assert.match(api, /getRepairLaborPage[\s\S]*pageNo[\s\S]*pageSize/)
  assert.match(api, /normalizeLongId/)
})

test('列表只展示维修项目并保留筛选分页新增和详情按钮', () => {
  const page = read('src/pages/repair-labor/index.vue')
  for (const token of ['projectType: \'REPAIR\'', 'BusinessPager', '维修项目', '新增工费', '查看详情', 'project:base:query', 'project:repair-labor:create']) assert.ok(page.includes(token), `维修工费列表缺少：${token}`)
})

test('详情展示项目累计锁定及完整记录并按权限控制新增', () => {
  const detail = read('src/pages/repair-labor/detail.vue')
  for (const token of ['项目编号', '项目名称', '普通工费累计', '录入状态', '费用日期', '金额（元）', '记录人', '记录时间', 'BusinessPager', '新增工费']) assert.ok(detail.includes(token), `维修工费详情缺少：${token}`)
  assert.match(detail, /project:repair-labor:create/)
  assert.match(detail, /!summary\.value\?\.locked/)
  assert.doesNotMatch(detail, />\s*(修改|作废|删除)\s*</)
})

test('新增表单回显只读项目并校验金额日期和幂等提交', () => {
  const form = read('src/pages/repair-labor/form.vue')
  for (const token of ['项目编号', '项目名称', '工费金额（元）', '费用日期', 'createRepairLabor', 'createRequestId', 'project:repair-labor:create', 'BusinessDatePicker', ':start="today()"']) assert.ok(form.includes(token), `维修工费表单缺少：${token}`)
  assert.match(form, /\^\\d\{1,16\}\(\\\.\\d\{1,2\}\)\?\$/)
  assert.match(form, /feeDate\.value\s*<\s*today\(\)/)
})
