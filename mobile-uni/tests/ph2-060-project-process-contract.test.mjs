import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-060文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册项目、技术准备、模板、工序任务和调度记录页面', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of [
    'pages/projects/index',
    'pages/technical/index',
    'pages/process-templates/index',
    'pages/process-tasks/index',
    'pages/dispatch-history/index'
  ]) assert.ok(pages.includes(path), `pages.json未注册：${path}`)
})

test('PH2-060 API复用既有项目与工序接口', () => {
  const api = read('src/api/projectProcess.ts')
  for (const endpoint of [
    '/project/base/page', '/project/base/get', '/project/base/create', '/project/base/update',
    '/project/technical-prepare/page', '/project/technical-prepare/get', '/project/technical-prepare/create', '/project/technical-prepare/update',
    '/project/process-template/page', '/project/process-template/get', '/project/process-template/create', '/project/process-template/update', '/project/process-template/delete',
    '/project/process-task/page', '/project/process-task/get', '/project/process-task/generate-from-template', '/project/process-task/assign', '/project/process-task/supplement', '/project/process-task/withdraw',
    '/project/dispatch-history/page', '/project/dispatch-history/get'
    , '/project/repair-labor/summary', '/project/repair-labor/page', '/project/repair-labor/create'
  ]) assert.ok(api.includes(endpoint), `缺少PH2-060接口：${endpoint}`)
  assert.match(api, /normalizeLongId/)
})

test('功能入口已接通PH2-060五个页面', () => {
  const catalog = read('src/domain/businessMenuCatalog.ts')
  for (const route of [
    '/pages/projects/index', '/pages/technical/index', '/pages/process-templates/index',
    '/pages/process-tasks/index', '/pages/dispatch-history/index'
  ]) assert.ok(catalog.includes(route), `功能入口未接通：${route}`)
})

test('模板与工序页面保留二期数量工费日期和逾期字段', () => {
  const templates = read('src/pages/process-templates/index.vue')
  const tasks = read('src/pages/process-tasks/index.vue')
  for (const field of ['initialLaborAmount', 'targetQty', 'planStartDate', 'planFinishDate']) assert.ok(templates.includes(field), `模板缺少：${field}`)
  for (const field of ['initialLaborAmount', 'targetQty', 'overdue', 'overdueDays']) assert.ok(tasks.includes(field), `工序缺少：${field}`)
})

test('工序模板隐藏排序和权重输入并按行序提交', () => {
  const templates = read('src/pages/process-templates/index.vue')
  assert.doesNotMatch(templates, /<text>权重\(%\)<\/text>/)
  assert.doesNotMatch(templates, /<text>排序<\/text>/)
  assert.match(templates, /sortNo:\s*index \+ 1/)
})

test('页面不实现未确认的跨月工费计算', () => {
  const source = [
    'src/pages/projects/index.vue', 'src/pages/process-templates/index.vue',
    'src/pages/process-tasks/index.vue', 'src/pages/dispatch-history/index.vue'
  ].map(read).join('\n')
  assert.doesNotMatch(source, /monthlyLabor|allocationMonth|跨月计算|分摊金额\s*=/)
})
