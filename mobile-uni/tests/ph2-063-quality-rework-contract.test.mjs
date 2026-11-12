import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-063文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册验收列表申请处理与返工页面', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/acceptances/index', 'pages/acceptances/form', 'pages/acceptances/process', 'pages/reworks/index']) {
    assert.ok(pages.includes(path), `pages.json未注册：${path}`)
  }
})

test('质量API覆盖申请记录处理返工复验与工费更正', () => {
  const api = read('src/api/quality.ts')
  for (const endpoint of [
    '/project/acceptance-application/capacity', '/project/acceptance-application/create',
    '/project/acceptance-application/my-page', '/project/acceptance-application/process',
    '/project/mobile/acceptance-record/page', '/project/mobile/acceptance-record/get',
    '/project/mobile/rework-record/page', '/project/mobile/rework-record/finish',
    '/project/mobile/rework-record/revise-cost', '/project/technical-prepare/latest-by-project'
  ]) assert.ok(api.includes(endpoint), `缺少质量接口：${endpoint}`)
})

test('维修可分批申请而加工项目只提示末道自动初验', () => {
  const form = read('src/pages/acceptances/form.vue')
  assert.match(form, /projectType !== 'REPAIR'/)
  assert.match(form, /加工项目在末道工序完成后自动提交初验/)
  assert.match(form, /remainingQty/)
  assert.match(form, /sourceAcceptanceId/)
  assert.match(form, /reworkId/)
})

test('验收处理强校验数量关系和不合格说明', () => {
  const page = read('src/pages/acceptances/process.vue')
  assert.match(page, /qualified \+ unqualified !== batch/)
  assert.match(page, /问题描述和返修要求/)
  assert.match(page, /fullRework/)
  assert.match(page, /latestTechnical/)
})

test('验收申请完成态使用中文状态而不透出后端状态码', () => {
  const page = read('src/pages/acceptances/index.vue')
  assert.match(page, /wait_inbound: '待入库'/)
  assert.match(page, /rework_pending: '待返工'/)
})

test('返工保留完成复验和旧授权更正并接入独立月度工费，不做均摊', () => {
  const page = read('src/pages/reworks/index.vue')
  assert.match(page, /project:rework-record:update/)
  assert.match(page, /feeDate/)
  assert.match(page, /reviseReworkCost/)
  assert.match(page, /sourceAcceptanceId/)
  assert.match(page, /完成返工/)
  assert.match(page, /ReworkLaborRecords/)
  assert.doesNotMatch(page, /跨月分摊|平均分摊/)
})

test('功能目录接通验收申请质量验收和返工入口', () => {
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /pages\/acceptances\/index\?mode=application/)
  assert.match(catalog, /pages\/acceptances\/index\?mode=record/)
  assert.match(catalog, /pages\/reworks\/index/)
})
