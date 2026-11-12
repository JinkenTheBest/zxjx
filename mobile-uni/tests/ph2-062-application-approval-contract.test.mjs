import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import test from 'node:test'

const root = join(import.meta.dirname, '..')
const read = (path) => {
  const absolute = join(root, path)
  assert.equal(existsSync(absolute), true, `缺少PH2-062文件：${path}`)
  return readFileSync(absolute, 'utf8')
}

test('注册申请中心与审批中心列表页面', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/applications/index', 'pages/approvals/index']) {
    assert.ok(pages.includes(path), `pages.json未注册：${path}`)
  }
})

test('申请与审批API覆盖三类申请和采购节点定价', () => {
  const api = read('src/api/applications.ts')
  for (const endpoint of [
    '/project/mobile/cost-apply/page',
    '/project/mobile/material-requisition/page',
    '/project/plan-approval/my-page',
    '/project/approval/task/todo-page',
    '/project/approval/task/done-page',
    '/project/approval/task/detail',
    '/project/plan-approval/purchase-pricing'
  ]) assert.ok(api.includes(endpoint), `缺少申请审批接口：${endpoint}`)
})

test('列表页区分三种申请和待办已办并显式处理状态', () => {
  const applications = read('src/pages/applications/index.vue')
  const approvals = read('src/pages/approvals/index.vue')
  for (const kind of ['cost', 'material', 'plan']) assert.ok(applications.includes(`'${kind}'`), `缺少申请类型：${kind}`)
  assert.match(approvals, /'todo'/)
  assert.match(approvals, /'done'/)
  assert.match(`${applications}\n${approvals}`, /BusinessState/)
  assert.doesNotMatch(`${applications}\n${approvals}`, /warehouseId|FIFO|八位|跨月返工/)
})

test('申请详情与审批详情已注册并从列表进入', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  for (const path of ['pages/applications/detail', 'pages/approvals/detail']) assert.ok(pages.includes(path), `pages.json未注册：${path}`)
  assert.match(read('src/pages/applications/index.vue'), /pages\/applications\/detail/)
  assert.match(read('src/pages/approvals/index.vue'), /pages\/approvals\/detail/)
})

test('采购节点仅按后端定价权限显示价格并校验后审批', () => {
  const api = read('src/api/applications.ts')
  const page = read('src/pages/approvals/detail.vue')
  for (const endpoint of ['/project/approval/task/approve', '/project/approval/task/reject']) assert.ok(api.includes(endpoint), `缺少审批动作：${endpoint}`)
  assert.match(api, /purchasePricingError/)
  assert.match(page, /detail\.canPricePurchase/)
  assert.match(page, /savePurchasePricing/)
  assert.match(page, /approveApprovalTask/)
  assert.match(page, /rejectApprovalTask/)
  assert.doesNotMatch(page, /Math\.round|toFixed\(/)
})

test('功能目录接通三类申请与我的审批', () => {
  const catalog = read('src/domain/businessMenuCatalog.ts')
  assert.match(catalog, /pages\/applications\/index\?kind=cost/)
  assert.match(catalog, /pages\/applications\/index\?kind=material/)
  assert.match(catalog, /pages\/applications\/index\?kind=plan/)
  assert.match(catalog, /pages\/approvals\/index/)
})

test('三类申请共用创建编辑页并注册路由', () => {
  const pages = JSON.parse(read('src/pages.json')).pages.map((item) => item.path)
  assert.ok(pages.includes('pages/applications/form'), 'pages.json未注册申请表单')
  const list = read('src/pages/applications/index.vue')
  const form = read('src/pages/applications/form.vue')
  assert.match(list, /pages\/applications\/form\?kind=/)
  for (const kind of ['cost', 'material', 'plan']) assert.ok(form.includes(`'${kind}'`), `申请表单缺少类型：${kind}`)
  assert.match(form, /decidePermission/)
  assert.match(form, /AttachmentEditor/)
  assert.match(form, /CustomFieldsEditor/)
})

test('申请保存API覆盖费用领料计划及选项读取', () => {
  const api = read('src/api/applications.ts')
  for (const endpoint of [
    '/project/mobile/cost-apply/create',
    '/project/mobile/material-requisition/create',
    '/project/mobile/material-requisition/update',
    '/project/plan-approval/create',
    '/project/plan-approval/update',
    '/project/material/option-page'
  ]) assert.ok(api.includes(endpoint), `缺少申请表单接口：${endpoint}`)
  assert.match(read('src/pages/applications/form.vue'), /getProjectOptions/)
})

test('采购申请阶段只填归属物料和整数数量且不出现单价输入', () => {
  const form = read('src/pages/applications/form.vue')
  assert.match(form, /ownerType/)
  assert.match(form, /purchaseQuantityError/)
  assert.doesNotMatch(form, /v-model="(?:item|purchaseItem)\.unitPrice"/)
  assert.doesNotMatch(form, /采购单价|参考单价/)
  const purchaseSection = form.slice(form.indexOf('<view v-if="isPlanKind"'), form.indexOf('<view class="form-card zx-card"><text class="form-card__title">补充信息'))
  assert.doesNotMatch(purchaseSection, /warehouseId|FIFO|八位/)
})

test('采购列表详情区分待定价并只读展示定价结果', () => {
  const list = read('src/pages/applications/index.vue')
  const detail = read('src/pages/applications/detail.vue')
  assert.match(list, /待采购定价/)
  assert.match(detail, /待采购定价/)
  assert.match(detail, /item\.unitPrice/)
  assert.match(detail, /purchaseLineAmount/)
})
