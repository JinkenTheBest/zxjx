import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-073文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册运费列表表单详情并接入权限功能目录', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/freight/index', 'pages/freight/form', 'pages/freight/detail']) assert.ok(pages.includes(path), `未注册：${path}`)
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /project\/freight\/index[\s\S]*运费管理[\s\S]*\/pages\/freight\/index[\s\S]*project:freight:query/)
})

test('运费API复用PC列表详情新增接口并规范全部长整型编号', () => {
  const api = read('src/api/freight.ts')
  for (const endpoint of ['/project/freight/page', '/project/freight/get', '/project/freight/create']) assert.ok(api.includes(endpoint), `缺少运费接口：${endpoint}`)
  assert.match(api, /normalizeLongId/)
})

test('列表覆盖项目方向日期筛选、分页、新增和详情按钮', () => {
  const page = read('src/pages/freight/index.vue')
  for (const token of ['项目', '全部方向', '开始日期', '结束日期', '回厂', '出厂', 'BusinessPager', '新增运费', '查看详情']) assert.ok(page.includes(token), `运费列表缺少：${token}`)
  for (const permission of ['project:freight:query', 'project:freight:create']) assert.ok(page.includes(permission), `运费列表缺少权限：${permission}`)
})

test('表单覆盖日期方向总额附件和多项目手工分配全部动作', () => {
  const form = read('src/pages/freight/form.vue')
  for (const token of ['发生日期', '运费方向', '运费总额', '凭据附件', 'AttachmentEditor', '添加项目', '分配金额', '移除', '已分配', '未分配', '提交运费']) assert.ok(form.includes(token), `运费表单缺少：${token}`)
  for (const token of ['INBOUND', 'OUTBOUND', 'getProjectOptions', 'createFreight', 'createRequestId', 'project:freight:create']) assert.ok(form.includes(token), `运费表单缺少规则：${token}`)
})

test('表单用整数分校验两位金额、项目不重复、附件必填及分配合计', () => {
  const form = read('src/pages/freight/form.vue')
  assert.match(form, /BigInt/)
  assert.match(form, /\^\\d\{1,16\}\(\\\.\\d\{1,2\}\)\?\$/)
  for (const token of ['同一项目不能重复分配', '请上传凭据附件', '项目分配合计必须等于运费总额']) assert.ok(form.includes(token), `运费校验缺少：${token}`)
})

test('详情展示项目承担明细、附件和审计且无修改作废审批按钮', () => {
  const detail = read('src/pages/freight/detail.vue')
  for (const token of ['运费单号', '发生日期', '运费方向', '运费总额', '成本来源', '录入人', '录入时间', '项目编号', '项目名称', '承担金额', '凭据附件', 'AttachmentEditor']) assert.ok(detail.includes(token), `运费详情缺少：${token}`)
  assert.doesNotMatch(detail, />\s*(修改|作废|审批|删除)\s*</)
})
