import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-069文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册客户列表表单详情并接入权限功能目录', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/customers/index', 'pages/customers/form', 'pages/customers/detail']) assert.ok(pages.includes(path), `未注册：${path}`)
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /project\/customer\/index[\s\S]*客户管理[\s\S]*\/pages\/customers\/index[\s\S]*project:customer:query/)
})

test('客户API复用PC接口并规范长整型编号', () => {
  const api = read('src/api/customers.ts')
  for (const endpoint of ['/project/customer/page', '/project/customer/get', '/project/customer/project-page', '/project/customer/create', '/project/customer/update']) assert.ok(api.includes(endpoint), `缺少客户接口：${endpoint}`)
  assert.match(api, /normalizeLongId/)
})

test('客户列表保留筛选分页新增编辑详情及权限按钮', () => {
  const page = read('src/pages/customers/index.vue')
  for (const token of ['customerName', 'BusinessPager', '新增客户', '客户创建日期', '详情', '编辑']) assert.ok(page.includes(token), `客户列表缺少：${token}`)
  for (const permission of ['project:customer:query', 'project:customer:create', 'project:customer:update']) assert.ok(page.includes(permission), `客户列表缺少权限：${permission}`)
})

test('客户表单校验名称日期并支持新增编辑', () => {
  const form = read('src/pages/customers/form.vue')
  for (const token of ['客户名称', '客户创建日期', 'createCustomer', 'updateCustomer', 'getCustomer', 'project:customer:create', 'project:customer:update']) assert.ok(form.includes(token), `客户表单缺少：${token}`)
  assert.match(form, /BusinessDatePicker/)
})

test('客户详情展示经营汇总和所属项目完整字段', () => {
  const detail = read('src/pages/customers/detail.vue')
  for (const token of ['订单数（项目数）', '项目成本合计', '项目利润合计', '项目编号', '项目名称', '产品名称', '数量', '成本', '已收', '利润', 'BusinessPager']) assert.ok(detail.includes(token), `客户详情缺少：${token}`)
  assert.match(detail, /pages\/projects\/index/)
})

test('客户详情的查看项目按钮能打开指定项目而非仅进入列表', () => {
  const projects = read('src/pages/projects/index.vue')
  assert.match(projects, /onLoad/)
  assert.match(projects, /query\?\.projectId/)
  assert.match(projects, /openDetail\(projectId\)/)
})
