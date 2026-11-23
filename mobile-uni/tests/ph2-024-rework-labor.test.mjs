import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
const today = '2026-10-21'
const record = () => ({ id: '9007199254740993', projectId: '2', acceptanceId: '3', reworkNo: 'R1', roundNo: 1, status: 'rectifying' })
const labor = () => ({ id: '9007199254740994', reworkId: '9007199254740993', projectId: '2', costAmount: '100.00', feeDate: today, laborMonth: '2026-10', remark: '十月实际工费', createTime: '2026-10-21 12:00:00', creatorName: '张师傅' })

function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = (path) => {
    const file = resolve(root, path)
    assert.ok(existsSync(file), `PH2-024尚未实现：${path}`)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-024-test', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: (tag) => ['view', 'text'].includes(tag) } } }).content
    const exports = {}
    cache.set(file, exports)
    const require = (name) => {
      if (name in mocks) return mocks[name]
      if (name === 'vue') return vue
      if (name.startsWith('@/')) return load(name.slice(2) + (name.endsWith('.vue') ? '' : '.ts'))
      if (name.startsWith('.')) return load(resolve(dirname(file), name) + (name.endsWith('.vue') ? '' : '.ts'))
      throw new Error(`测试未提供依赖：${name}`)
    }
    new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require)
    return exports
  }
  return load
}

function fixture(api = {}) {
  let sequence = 0, changed = 0
  const item = vue.reactive(record())
  const allowed = vue.ref(true)
  const calls = { create: [], revise: [], page: [] }
  const service = {
    getReworkLaborPage: async (query) => { calls.page.push(query); return { list: [labor()], total: 1 } },
    createReworkLabor: async (id, data) => { calls.create.push({ id, data: { ...data } }); return '9007199254740995' },
    reviseReworkLabor: async (id, data) => { calls.revise.push({ id, data: { ...data } }); return true },
    ...api
  }
  const load = loader({ '@/api/quality': service, '@/domain/businessDisplay': { today: () => today, createRequestId: (prefix) => `${prefix}-${++sequence}` } })
  const module = load('pages/reworks/useReworkLabor.ts')
  const state = module.useReworkLabor(() => item, () => allowed.value, () => { changed++ })
  return { module, state, item, calls, service, deny: () => { allowed.value = false }, changed: () => changed }
}

test('金额以精确字符串校验，真实日期只能今天及以后', () => {
  const { module } = fixture()
  for (const amount of ['0', '0.00', '9999999999999999.99999999']) assert.equal(module.validateReworkLabor(amount, today, today), '')
  for (const amount of ['', '-1', '1e3', '1.000000001', '10000000000000000', '1.']) assert.match(module.validateReworkLabor(amount, today, today), /金额/)
  for (const date of ['', '2026-02-30', '2026-10-20', '2026-13-01']) assert.match(module.validateReworkLabor('1', date, today), /日期/)
  assert.equal(module.validateReworkLabor('1', '2026-11-01', today), '')
})

test('新增仅待整改和整改中且需要原修改权限，完成态保留明细更正', async () => {
  const f = fixture()
  Object.assign(f.state.createForm, { costAmount: '0', feeDate: today })
  for (const status of ['pending_recheck', 'recheck_qualified', 'recheck_unqualified', 'unknown']) {
    f.item.status = status
    assert.equal(f.state.canCreate.value, false)
    assert.equal(await f.state.create(), false)
  }
  assert.equal(f.calls.create.length, 0)
  f.item.status = 'pending_recheck'
  f.state.openRevision(labor())
  f.state.revisionForms[labor().id].reason = '核对工费'
  assert.equal(await f.state.revise(labor()), true)
  assert.equal(f.calls.revise[0].id, labor().id)
  for (const status of ['pending_rectification', 'rectifying']) { f.item.status = status; assert.equal(f.state.canCreate.value, true) }
  f.deny()
  assert.equal(f.state.canCreate.value, false)
  assert.equal(await f.state.create(), false)
  f.state.openRevision(labor())
  assert.equal(await f.state.revise(labor()), false)
  assert.equal(f.calls.create.length, 0)
  assert.equal(f.calls.revise.length, 1)
})

test('创建失败保留原表单和完整原载荷，明细被更正后重试仍复用原键', async () => {
  const attempts = []
  const f = fixture({ createReworkLabor: async (id, data) => { attempts.push({ id, data: { ...data } }); throw new Error('返工月度工费上报：网络失败') } })
  Object.assign(f.state.createForm, { costAmount: '9999999999999999.99', feeDate: today, remark: '十月费用' })
  assert.equal(await f.state.create(), false)
  assert.match(f.state.createError.value, /上报.*网络失败/)
  assert.equal(f.state.createForm.costAmount, '9999999999999999.99')
  f.service.getReworkLaborPage = async () => ({ list: [{ ...labor(), costAmount: '1.00', feeDate: '2026-11-01' }], total: 1 })
  await f.state.load()
  assert.equal(await f.state.create(), false)
  assert.deepEqual(attempts[1], attempts[0])
  f.state.createForm.remark = '补充说明'
  await f.state.create()
  assert.notEqual(attempts[2].data.requestId, attempts[0].data.requestId)
  assert.equal(attempts[2].data.costAmount, '9999999999999999.99')
  assert.equal(f.changed(), 0)
})

test('新增成功清空新增输入且回读列表，false更正不得伪装成功', async () => {
  const f = fixture({ reviseReworkLabor: async () => false })
  Object.assign(f.state.createForm, { costAmount: '0', feeDate: today, remark: '实际为零' })
  assert.equal(await f.state.create(), true)
  assert.equal(f.calls.create[0].data.costAmount, '0')
  assert.equal(f.state.createForm.costAmount, '')
  assert.equal(f.state.rows.value[0].id, labor().id)
  assert.equal(f.changed(), 1)
  f.state.openRevision(labor())
  f.state.revisionForms[labor().id].reason = '核对'
  assert.equal(await f.state.revise(labor()), false)
  assert.match(f.state.revisionError.value, /未确认/)
  assert.equal(f.state.editingId.value, labor().id)
  assert.equal(f.changed(), 1)
})

test('月明细更正以factid提交，失败保留旧快照和请求键，改内容换键', async () => {
  const attempts = []
  const f = fixture({ reviseReworkLabor: async (id, data) => { attempts.push({ id, data: { ...data } }); throw new Error('返工月度工费更正：冲突') } })
  const row = labor()
  f.state.openRevision(row)
  Object.assign(f.state.revisionForms[row.id], { costAmount: '200.00', feeDate: '2026-11-01', reason: '补计' })
  await f.state.revise(row)
  row.costAmount = '300.00'
  row.feeDate = '2026-12-01'
  f.state.editingId.value = ''
  f.state.openRevision(row)
  await f.state.revise(row)
  assert.deepEqual(attempts[1], attempts[0])
  assert.equal(attempts[0].id, row.id)
  assert.equal(attempts[0].data.expectedAmount, '100.00')
  assert.equal(attempts[0].data.expectedFeeDate, today)
  f.state.revisionForms[row.id].reason = '重新核对'
  await f.state.revise(row)
  assert.notEqual(attempts[2].data.requestId, attempts[0].data.requestId)
})

test('冲突100可原样同键重试，主动放弃并重读120后才使用新基线和新键', async () => {
  const attempts = []
  const latest = { ...labor(), costAmount: '120.00', feeDate: '2026-11-01', laborMonth: '2026-11' }
  const f = fixture({ reviseReworkLabor: async (id, data) => {
    attempts.push({ id, data: { ...data } })
    if (data.expectedAmount !== '120.00') throw new Error('返工月度工费更正：原工费已变化')
    return true
  } })
  const row = labor()
  f.state.openRevision(row)
  Object.assign(f.state.revisionForms[row.id], { costAmount: '150.00', reason: '补计' })
  await f.state.revise(row)
  await f.state.revise(row)
  assert.deepEqual(attempts[1], attempts[0])
  f.service.getReworkLaborPage = async () => ({ list: [latest], total: 1 })
  await f.state.load()
  assert.equal(f.state.revisionForms[row.id].expectedAmount, '100.00')
  assert.equal(f.state.revisionForms[row.id].costAmount, '150.00')
  assert.equal(await f.state.rebaseRevision(row), true)
  assert.deepEqual({ ...f.state.revisionForms[row.id] }, { costAmount: '120.00', taxRate: '0', taxRateLocked: false, feeDate: '2026-11-01', expectedAmount: '120.00', expectedFeeDate: '2026-11-01', reason: '' })
  Object.assign(f.state.revisionForms[row.id], { costAmount: '160.00', reason: '按最新工费核对' })
  assert.equal(await f.state.revise(row), true)
  assert.equal(attempts[2].data.expectedAmount, '120.00')
  assert.equal(attempts[2].data.expectedFeeDate, '2026-11-01')
  assert.notEqual(attempts[2].data.requestId, attempts[0].data.requestId)
})

test('主动重填读取失败或未找到本笔时保留失败草稿与同键原样重试', async () => {
  const attempts = []
  const f = fixture({ reviseReworkLabor: async (id, data) => { attempts.push({ id, data: { ...data } }); throw new Error('返工月度工费更正：原工费已变化') } })
  const row = labor()
  f.state.openRevision(row)
  Object.assign(f.state.revisionForms[row.id], { costAmount: '150.00', reason: '原输入' })
  await f.state.revise(row)
  f.service.getReworkLaborPage = async () => { throw new Error('返工月度工费读取：连接失败') }
  assert.equal(await f.state.rebaseRevision(row), false)
  assert.match(f.state.revisionError.value, /读取.*连接失败/)
  await f.state.revise(row)
  assert.deepEqual(attempts[1], attempts[0])
  f.service.getReworkLaborPage = async () => ({ list: [], total: 0 })
  assert.equal(await f.state.rebaseRevision(row), false)
  assert.match(f.state.revisionError.value, /未找到/)
  assert.equal(f.state.revisionForms[row.id].reason, '原输入')
  await f.state.revise(row)
  assert.deepEqual(attempts[2], attempts[0])
  f.deny()
  assert.equal(await f.state.rebaseRevision(row), false)
  assert.match(f.state.revisionError.value, /权限/)
})

test('已打开月费表单后父记录变作废，有权限也不能新增更正或重填，读取继续', async () => {
  const f = fixture()
  const row = labor()
  f.state.openRevision(row)
  Object.assign(f.state.revisionForms[row.id], { costAmount: '150.00', reason: '核对' })
  Object.assign(f.state.createForm, { costAmount: '10.00', feeDate: today })
  f.item.status = 'voided'
  assert.equal(await f.state.revise(row), false)
  assert.match(f.state.revisionError.value, /已作废/)
  assert.equal(await f.state.create(), false)
  assert.match(f.state.createError.value, /已作废/)
  assert.equal(await f.state.rebaseRevision(row), false)
  assert.match(f.state.revisionError.value, /已作废/)
  f.state.openRevision({ ...row, id: '6' })
  assert.equal(f.state.revisionForms['6'], undefined)
  assert.equal(f.calls.create.length, 0)
  assert.equal(f.calls.revise.length, 0)
  assert.equal(f.calls.page.length, 0)
  await f.state.load()
  assert.equal(f.calls.page.length, 1)
  assert.equal(f.state.rows.value[0].id, row.id)
})

test('月费重填查询等待期间父记录变作废，返回最新值也不能恢复编辑或丢弃旧草稿', async () => {
  let resolvePage
  const f = fixture({ getReworkLaborPage: async () => new Promise((resolve) => { resolvePage = resolve }) })
  const row = labor()
  f.state.openRevision(row)
  Object.assign(f.state.revisionForms[row.id], { costAmount: '150.00', reason: '保留原草稿' })
  const pending = f.state.rebaseRevision(row)
  f.item.status = 'voided'
  resolvePage({ list: [{ ...row, costAmount: '120.00' }], total: 1 })
  assert.equal(await pending, false)
  assert.equal(f.state.revisionForms[row.id].costAmount, '150.00')
  assert.equal(f.state.revisionForms[row.id].expectedAmount, '100.00')
  assert.equal(f.state.revisionForms[row.id].reason, '保留原草稿')
  assert.match(f.state.revisionError.value, /已作废/)
})

test('明细分页只在读取成功后切页，读取失败显性报错且不抹掉已有记录', async () => {
  const f = fixture()
  await f.state.load(2)
  assert.equal(f.calls.page[0].id, f.item.id)
  assert.equal(f.calls.page[0].pageNo, 2)
  assert.equal(f.state.pageNo.value, 2)
  f.service.getReworkLaborPage = async () => { throw new Error('返工月度工费读取：连接失败') }
  await f.state.load(3)
  assert.equal(f.state.pageNo.value, 2)
  assert.equal(f.state.rows.value[0].id, labor().id)
  assert.match(f.state.loadError.value, /读取.*连接失败/)
})

test('初始读取未结束时上报成功仍重新查询，迟到的旧列表不能覆盖新结果', { timeout: 5000 }, async () => {
  let initialResolve, reads = 0
  const latest = { ...labor(), id: '5', costAmount: '0' }
  const f = fixture({ getReworkLaborPage: async () => {
    reads++
    if (reads === 1) return new Promise((resolve) => { initialResolve = resolve })
    return { list: [latest], total: 1 }
  } })
  const initial = f.state.load()
  Object.assign(f.state.createForm, { costAmount: '0', feeDate: today })
  await f.state.create()
  initialResolve({ list: [], total: 0 })
  await initial
  assert.equal(reads, 2)
  assert.equal(f.state.rows.value[0].id, latest.id)
})

test('月度API使用移动端独立契约，ID保持字符串且不丢失精度', async () => {
  const calls = []
  const load = loader({ '@/platform/request': { request: async (options) => {
    calls.push(options)
    if (options.url.endsWith('/page')) return { list: [labor()], total: 1 }
    return options.url.endsWith('/create') ? '9007199254740995' : true
  } } })
  const api = load('api/quality.ts')
  assert.equal((await api.getReworkLaborPage({ id: record().id, pageNo: 1, pageSize: 10 })).list[0].id, labor().id)
  assert.equal(await api.createReworkLabor(record().id, { costAmount: '9999999999999999.99', taxRate: '0', feeDate: today, requestId: 'create-1' }), '9007199254740995')
  await api.reviseReworkLabor(labor().id, { costAmount: '1', taxRate: '0', feeDate: today, expectedAmount: '100.00', expectedFeeDate: today, requestId: 'revise-1', reason: '核对' })
  assert.deepEqual(calls.map(({ url, method = 'GET', query }) => ({ url, method, query })), [
    { url: '/project/mobile/rework-record/labor/page', method: 'GET', query: { id: record().id, pageNo: 1, pageSize: 10 } },
    { url: '/project/mobile/rework-record/labor/create', method: 'POST', query: { id: record().id } },
    { url: '/project/mobile/rework-record/labor/revise', method: 'POST', query: { id: labor().id } }
  ])
  assert.equal(calls[1].data.costAmount, '9999999999999999.99')
  assert.equal(calls[1].preventDuplicate, true)
  assert.equal(calls[2].preventDuplicate, true)
})

function pageFixture() {
  const calls = { finish: [], revise: [], toasts: [], shown: [], navigate: [] }
  const item = { ...record(), status: 'pending_recheck', costAmount: '0', feeDate: today }
  const component = {}
  const display = loader()('domain/businessDisplay.ts')
  const mocks = {
    '@/api/quality': { getReworkPage: async () => ({ list: [item], total: 1 }), finishRework: async (id, data) => { calls.finish.push(data); return true }, reviseReworkCost: async (id, data) => { calls.revise.push({ id, data: { ...data } }); throw new Error('返工工费更正：网络失败') } },
    '@dcloudio/uni-app': { onLoad: () => {}, onShow: (callback) => calls.shown.push(callback) },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/permissions': { decidePermission: () => 'allowed' },
    '@/platform/useReadOnlySource': { useReadOnlySource: () => ({ capture: () => () => true }) },
    '@/platform/navigation': { navigateTo: (path) => calls.navigate.push(path) }
  }
  mocks['@/domain/businessDisplay'] = { ...display, today: () => today }
  for (const path of ['BusinessDatePicker', 'AttachmentEditor', 'BusinessState', 'CustomFieldsEditor', 'PageHeader']) mocks[`@/components/${path}.vue`] = { default: component }
  mocks['./ReworkLaborRecords.vue'] = { default: component }
  const load = loader(mocks)
  globalThis.uni = { showModal: ({ success }) => success({ confirm: true }), showToast: (data) => calls.toasts.push(data) }
  const page = load('pages/reworks/index.vue').default.setup({}, { expose: () => {} })
  page.rows.value = [item]
  page.setLaborRef(item.id, { completionBlocker: () => '' })
  return { page, item, calls, service: mocks['@/api/quality'] }
}

test('旧单笔入口仅完成态且金额日期存在，不能把新月度合计当作旧单笔', () => {
  const { module } = fixture()
  for (const status of ['pending_recheck', 'recheck_qualified', 'recheck_unqualified']) assert.equal(module.canCorrectLegacyCost({ ...record(), status, costAmount: '0', feeDate: today }), true)
  for (const row of [{ ...record(), costAmount: '1', feeDate: today }, { ...record(), status: 'pending_recheck', costAmount: '100' }, { ...record(), status: 'unknown', costAmount: '1', feeDate: today }]) assert.equal(module.canCorrectLegacyCost(row), false)
})

test('真实页面完成方法仅提交附件customData备注，保持确认与复验链', async () => {
  const { page, item, calls } = pageFixture()
  item.status = 'rectifying'
  await page.load()
  Object.assign(page.finishForms[item.id], { attachmentUrls: ['https://example.test/a.jpg'], customEntries: [{ key: '检验', value: '通过' }], remark: ' 完成 ' })
  await page.finish(item)
  assert.deepEqual(calls.finish[0], { attachmentUrls: ['https://example.test/a.jpg'], customData: { 检验: '通过' }, remark: '完成' })
  assert.equal(calls.toasts[0].title, '返工已完成')
})

test('真实页面旧工费失败重试复用原载荷和键，取消重开不丢失失败状态', async () => {
  const { page, item, calls } = pageFixture()
  page.openRevision(item)
  Object.assign(page.revisionForms[item.id], { costAmount: '1.00', reason: '核对' })
  await page.revise(item)
  page.editingCostId.value = ''
  page.openRevision(item)
  await page.revise(item)
  assert.deepEqual(calls.revise[1], calls.revise[0])
  assert.equal(page.revisionForms[item.id].reason, '核对')
  assert.equal(calls.toasts.length, 0)
})

test('旧父记录金额回传数值0时，编辑与乐观快照仍规范为金额字符串', async () => {
  const { page, item, calls } = pageFixture()
  item.costAmount = 0
  page.openRevision(item)
  assert.equal(page.revisionForms[item.id].costAmount, '0')
  page.revisionForms[item.id].reason = '核对零值'
  await page.revise(item)
  assert.equal(calls.revise[0].data.expectedAmount, '0')
})

test('旧单笔已打开后最新rows变作废，旧item快照不能更正或进入复验', async () => {
  const { page, item, calls } = pageFixture()
  const stale = { ...item }
  page.openRevision(stale)
  page.revisionForms[item.id].reason = '核对'
  page.rows.value = [{ ...item, status: 'voided' }]
  await page.revise(stale)
  assert.equal(calls.revise.length, 0)
  assert.match(page.error.value, /已作废/)
  page.openRevision(stale)
  page.enterReinspection(stale)
  assert.equal(calls.navigate.length, 0)
  assert.equal(page.statusLabel('voided'), '已作废')
})

test('返回返工页读取已提交复验单，旧入口不能重复发起且可打开正确申请详情', async () => {
  const { page, item, service, calls } = pageFixture()
  const stale = { ...item }
  const applicationId = '9007199254740995'
  service.getReworkPage = async () => ({ list: [{
    ...item,
    pendingReinspection: true,
    pendingReinspectionApplicationId: applicationId,
    pendingReinspectionApplicationNo: 'YA-RECHECK',
    pendingReinspectionApplicationStatus: 'submitted'
  }], total: 1 })
  await calls.shown[0]()

  page.enterReinspection(stale)
  assert.equal(calls.navigate.length, 0)
  assert.match(page.error.value, /本轮申请已提交/)
  assert.equal(page.pendingReinspectionLabel(page.rows.value[0]), '复验待检验')

  await page.openReinspectionApplication(stale)
  assert.deepEqual(calls.navigate, [`/pages/acceptances/detail?id=${applicationId}&mode=application`])

  service.getReworkPage = async () => ({ list: [{ ...item, pendingReinspection: true }], total: 1 })
  await calls.shown[0]()
  page.enterReinspection(stale)
  await page.openReinspectionApplication(stale)
  assert.equal(calls.navigate.length, 1)
  assert.equal(page.pendingReinspectionLabel(page.rows.value[0]), '复验已提交')
})

test('完成确认等待期间最新rows变作废，确认后不能用旧item快照发完成请求', async () => {
  const { page, item, calls } = pageFixture()
  item.status = 'rectifying'
  await page.load()
  const stale = { ...item }
  let confirm, prompts = 0
  globalThis.uni.showModal = ({ success }) => { confirm = success; prompts++ }
  const pending = page.finish(stale)
  assert.equal(prompts, 1)
  page.rows.value = [{ ...item, status: 'voided' }]
  confirm({ confirm: true })
  await pending
  assert.equal(calls.finish.length, 0)
  assert.equal(calls.toasts.length, 0)
  assert.match(page.error.value, /确认期间状态或权限已变化/)
  await page.finish(stale)
  assert.equal(prompts, 1)
  assert.match(page.error.value, /已作废/)
})

test('父合计并发刷新只接受最新响应，较早查询不能覆盖已更新合计', { timeout: 5000 }, async () => {
  const { page, item, service } = pageFixture()
  await page.load()
  let firstResolve, reads = 0
  service.getReworkPage = async () => {
    reads++
    if (reads === 1) return new Promise((resolve) => { firstResolve = resolve })
    return { list: [{ ...item, costAmount: '200' }], total: 1 }
  }
  const first = page.load(true)
  await Promise.resolve()
  await page.load(true)
  firstResolve({ list: [{ ...item, costAmount: '100' }], total: 1 })
  await first
  assert.equal(page.rows.value[0].costAmount, '200')
})

const textContent = (node) => (node.text || '') + (node.children || []).map(textContent).join('')
const findNodes = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => findNodes(child, predicate))]
function mountHost(component, props) {
  const makeNode = (type, text = '') => ({ type, text, props: {}, children: [], parent: null, value: '', tagName: type.toUpperCase(), listeners: {}, addEventListener(event, callback) { this.listeners[event] = callback } })
  const renderer = vue.createRenderer({
    createElement: (type) => makeNode(type), createText: (text) => makeNode('#text', text), createComment: (text) => makeNode('#comment', text),
    insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) },
    remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null },
    setText(node, text) { node.text = text }, setElementText(node, text) { node.text = text; node.children = [] },
    patchProp(node, key, _previous, next) {
      node.props[key] = next
      if (key === 'value') node.value = next
      if (key === 'onInput') node.listeners.input = next
    }, parentNode: (node) => node.parent,
    nextSibling: (node) => node.parent?.children[node.parent.children.indexOf(node) + 1] || null
  })
  const host = makeNode('root')
  const app = renderer.createApp({ render: () => vue.h(component, props) })
  app.mount(host)
  return { host, app }
}
const flush = async () => { await new Promise(setImmediate); await vue.nextTick() }
const inputValue = async (node, value) => { node.value = value; node.listeners.input({ target: node, detail: { value } }); await vue.nextTick() }

test('日期确认点击不冒泡触发父label清空按钮，跨日后仍保留新日期', async () => {
  const load = loader({ '@dcloudio/uni-app': { onHide() {} } }, true)
  const component = load('components/BusinessDatePicker.vue').default
  // 直接执行当前uni-h5的label处理器，避免把label行为简化成普通DOM标签。
  const h5 = readFileSync(new URL('../node_modules/@dcloudio/uni-h5/dist/uni-h5.es.js', import.meta.url), 'utf8')
  const labelSource = h5.slice(h5.indexOf('name: "Label"'), h5.indexOf('function useListeners$1'))
  const labelBody = labelSource.match(/const _onClick = withWebEvent\(\(\$event\) => \{([\s\S]*?)\n    \}\);/)[1]
  const handlers = []
  const labelClick = new Function('handlers', 'props2', '$event', labelBody).bind(null, handlers, { for: '' })
  const props = vue.reactive({ value: '2026-11-10', start: '2026-11-10', onChange: (event) => { props.value = event.detail.value; changes.push(props.value) } })
  const changes = []
  component.components = { 'uni-datetime-picker': vue.defineComponent({
    emits: ['change'], setup(_props, { emit, expose }) {
      expose({ close() {} })
      return () => vue.h('view', { class: 'confirm-date', onClick: () => emit('change', '2026-11-12') }, '确定')
    }
  }), 'uni-icons': vue.defineComponent({ setup: () => () => null }) }
  const { host, app } = mountHost(component, props)
  const allNodes = (node) => [node, ...node.children.flatMap(allNodes)]
  const click = (node) => {
    const event = { target: { tagName: node.type === 'button' ? 'UNI-BUTTON' : 'UNI-VIEW', className: '' }, stopped: false, stopPropagation() { this.stopped = true } }
    for (let current = node; current && !event.stopped; current = current.parent) current.props.onClick?.(event)
    if (!event.stopped) labelClick(event)
  }
  try {
    handlers.push(() => { const clear = allNodes(host).find(node => node.type === 'button'); if (clear) click(clear) })
    props.start = '2026-11-11'
    await vue.nextTick()
    assert.equal(props.value, '2026-11-10', '跨日不能自动覆盖用户输入')
    click(allNodes(host).find(node => node.props.class === 'confirm-date'))
    await vue.nextTick()
    assert.equal(props.value, '2026-11-12')
    assert.deepEqual(changes, ['2026-11-12'])
    click(allNodes(host).find(node => node.type === 'button'))
    await vue.nextTick()
    assert.equal(props.value, '', '主动清空日期仍须可用')
  } finally { app.unmount() }
})

test('真实Vue挂载月度子组件，完成态只有更正，按钮实际提交明细ID且权限即时生效', async () => {
  const calls = { create: [], revise: [], changed: 0 }
  const display = loader()('domain/businessDisplay.ts')
  const load = loader({
    '@/api/quality': {
      getReworkLaborPage: async () => ({ list: [labor()], total: 1 }),
      createReworkLabor: async (id, data) => { calls.create.push({ id, data }); return '4' },
      reviseReworkLabor: async (id, data) => { calls.revise.push({ id, data }); return true }
    },
    '@/domain/businessDisplay': { ...display, today: () => today },
    '@/components/BusinessDatePicker.vue': { default: vue.defineComponent({ props: ['value', 'start', 'disabled'], setup: (props, { slots }) => () => vue.h('date-picker', { value: props.value, start: props.start }, slots.default?.()) }) }
  }, true)
  const props = vue.reactive({ record: { ...record(), status: 'pending_recheck' }, canUpdate: true, onChanged: () => { calls.changed++ } })
  const originalDocument = globalThis.document
  globalThis.document = { activeElement: null }
  globalThis.uni = { showToast: () => {} }
  const { host, app } = mountHost(load('pages/reworks/ReworkLaborRecords.vue').default, props)
  try {
    await flush()
    assert.match(textContent(host), /2026-10 月工费/)
    assert.match(textContent(host), /张师傅/)
    assert.doesNotMatch(textContent(host), /9007199254740994/)
    assert.equal(findNodes(host, (node) => node.type === 'input').length, 0)
    await findNodes(host, (node) => node.type === 'button' && textContent(node) === '更正本笔工费')[0].props.onClick()
    await vue.nextTick()
    await inputValue(findNodes(host, (node) => node.type === 'input')[0], '150.00')
    await inputValue(findNodes(host, (node) => node.type === 'textarea')[0], '核对')
    await findNodes(host, (node) => node.type === 'button' && textContent(node) === '确认更正')[0].props.onClick()
    await flush()
    assert.equal(calls.revise[0].id, labor().id)
    assert.equal(calls.revise[0].data.costAmount, '150.00')
    assert.equal(calls.revise[0].data.reason, '核对')
    props.record.status = 'rectifying'
    props.canUpdate = false
    await vue.nextTick()
    assert.equal(findNodes(host, (node) => node.type === 'input').length, 0)
    props.canUpdate = true
    await vue.nextTick()
    await inputValue(findNodes(host, (node) => node.type === 'input')[0], '0')
    await findNodes(host, (node) => node.type === 'button' && textContent(node) === '上报实际工费')[0].props.onClick()
    await flush()
    assert.equal(calls.create[0].id, record().id)
    assert.equal(calls.create[0].data.costAmount, '0')
    assert.equal(calls.changed, 2)
  } finally { app.unmount(); globalThis.document = originalDocument }
})

test('真实Vue按钮保留冲突原键，刷新不换草稿，明确放弃重填后提交最新120基线', async () => {
  let effective = labor()
  const attempts = []
  const display = loader()('domain/businessDisplay.ts')
  const load = loader({
    '@/api/quality': {
      getReworkLaborPage: async () => ({ list: [{ ...effective }], total: 1 }),
      reviseReworkLabor: async (id, data) => {
        attempts.push({ id, data: { ...data } })
        if (data.expectedAmount !== effective.costAmount) throw new Error('返工月度工费更正：原工费已变化')
        return true
      }
    },
    '@/domain/businessDisplay': { ...display, today: () => today },
    '@/components/BusinessDatePicker.vue': { default: vue.defineComponent({ props: ['value', 'start', 'disabled'], setup: (props, { slots }) => () => vue.h('date-picker', { value: props.value, start: props.start }, slots.default?.()) }) }
  }, true)
  const originalDocument = globalThis.document
  globalThis.document = { activeElement: null }
  globalThis.uni = { showToast: () => {} }
  const { host, app } = mountHost(load('pages/reworks/ReworkLaborRecords.vue').default, { record: { ...record(), status: 'pending_recheck' }, canUpdate: true })
  const button = (title) => findNodes(host, (node) => node.type === 'button' && textContent(node) === title)[0]
  try {
    await flush()
    await button('更正本笔工费').props.onClick()
    await vue.nextTick()
    await inputValue(findNodes(host, (node) => node.type === 'input')[0], '150.00')
    await inputValue(findNodes(host, (node) => node.type === 'textarea')[0], '补计')
    effective = { ...effective, costAmount: '120.00' }
    await button('确认更正').props.onClick()
    await button('确认更正').props.onClick()
    assert.deepEqual(attempts[1], attempts[0])
    await button('刷新明细').props.onClick()
    await flush()
    assert.equal(findNodes(host, (node) => node.type === 'input')[0].value, '150.00')
    const recovery = button('放弃本次更正，按最新值重新填写')
    assert.ok(recovery, '缺少明确放弃失败草稿并重新读取最新有效值的按钮')
    await recovery.props.onClick()
    await flush()
    assert.equal(findNodes(host, (node) => node.type === 'input')[0].value, '120.00')
    assert.equal(findNodes(host, (node) => node.type === 'textarea')[0].value, '')
    await inputValue(findNodes(host, (node) => node.type === 'input')[0], '160.00')
    await inputValue(findNodes(host, (node) => node.type === 'textarea')[0], '按最新值核对')
    await button('确认更正').props.onClick()
    assert.equal(attempts[2].data.expectedAmount, '120.00')
    assert.notEqual(attempts[2].data.requestId, attempts[0].data.requestId)
  } finally { app.unmount(); globalThis.document = originalDocument }
})

test('真实Vue已开新增及更正表单转作废后隐藏写入口，捕获的旧按钮也不能提交而刷新仍可读', async () => {
  const calls = { create: 0, revise: 0, page: 0 }
  const display = loader()('domain/businessDisplay.ts')
  const load = loader({
    '@/api/quality': {
      getReworkLaborPage: async () => { calls.page++; return { list: [labor()], total: 1 } },
      createReworkLabor: async () => { calls.create++; return '4' },
      reviseReworkLabor: async () => { calls.revise++; throw new Error('返工月度工费更正：不可提交') }
    },
    '@/domain/businessDisplay': { ...display, today: () => today },
    '@/components/BusinessDatePicker.vue': { default: vue.defineComponent({ props: ['value', 'start', 'disabled'], setup: (props, { slots }) => () => vue.h('date-picker', { value: props.value, start: props.start }, slots.default?.()) }) }
  }, true)
  const props = vue.reactive({ record: record(), canUpdate: true })
  const originalDocument = globalThis.document
  globalThis.document = { activeElement: null }
  globalThis.uni = { showToast: () => {} }
  const { host, app } = mountHost(load('pages/reworks/ReworkLaborRecords.vue').default, props)
  const button = (title) => findNodes(host, (node) => node.type === 'button' && textContent(node) === title)[0]
  try {
    await flush()
    await button('更正本笔工费').props.onClick()
    await vue.nextTick()
    await inputValue(findNodes(host, (node) => node.type === 'input')[0], '150.00')
    await inputValue(findNodes(host, (node) => node.type === 'textarea')[0], '核对')
    await inputValue(findNodes(host, (node) => node.type === 'input' && node.props['aria-label'] === '含税工费（元）*')[1], '10.00')
    const oldCreate = button('上报实际工费').props.onClick
    const oldRevise = button('确认更正').props.onClick
    const oldRebase = button('放弃本次更正，按最新值重新填写').props.onClick
    props.record = { ...props.record, status: 'voided' }
    await vue.nextTick()
    assert.equal(findNodes(host, (node) => ['input', 'textarea'].includes(node.type)).length, 0)
    for (const label of ['上报实际工费', '更正本笔工费', '确认更正', '放弃本次更正，按最新值重新填写']) assert.equal(button(label), undefined)
    await oldCreate()
    await oldRevise()
    await oldRebase()
    assert.equal(calls.create, 0)
    assert.equal(calls.revise, 0)
    assert.equal(calls.page, 1)
    await button('刷新明细').props.onClick()
    await flush()
    assert.equal(calls.page, 2)
    assert.match(textContent(host), /张师傅/)
    assert.match(textContent(host), /已作废/)
  } finally { app.unmount(); globalThis.document = originalDocument }
})

test('真实父页面完成另一张卡后仍保留失败工费的输入、完整载荷和原请求键', async () => {
  const attempts = [], shown = []
  const items = [record(), { ...record(), id: '21', reworkNo: 'R2' }]
  const display = loader()('domain/businessDisplay.ts')
  const placeholder = { default: vue.defineComponent({ setup: (_props, { expose }) => { expose({ busy: false, valid: true }); return () => vue.h('placeholder') } }) }
  const mocks = {
    '@/api/quality': {
      getReworkPage: async () => ({ list: [...items], total: 2 }),
      getReworkLaborPage: async () => ({ list: [], total: 0 }),
      createReworkLabor: async (id, data) => { attempts.push({ id, data: { ...data } }); throw new Error('返工月度工费上报：响应丢失') },
      finishRework: async (id) => { items.find((item) => item.id === id).status = 'pending_recheck'; return true }
    },
    '@/domain/businessDisplay': { ...display, today: () => today },
    '@dcloudio/uni-app': { onLoad: () => {}, onShow: (callback) => shown.push(callback) },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/permissions': { decidePermission: () => 'allowed' },
    '@/platform/useReadOnlySource': { useReadOnlySource: () => ({ capture: () => () => true }) },
    '@/platform/navigation': { navigateTo: () => {} },
    '@/components/BusinessDatePicker.vue': { default: vue.defineComponent({ props: ['value', 'start', 'disabled'], setup: (props, { slots }) => () => vue.h('date-picker', { value: props.value, start: props.start }, slots.default?.()) }) }
  }
  for (const name of ['AttachmentEditor', 'BusinessState', 'CustomFieldsEditor', 'PageHeader']) mocks[`@/components/${name}.vue`] = placeholder
  const originalDocument = globalThis.document
  globalThis.document = { activeElement: null }
  globalThis.uni = { showModal: ({ success }) => success({ confirm: true }), showToast: () => {} }
  const { host, app } = mountHost(loader(mocks, true)('pages/reworks/index.vue').default, {})
  const card = (number) => findNodes(host, (node) => node.type === 'view' && node.props.class === 'rework-group' && textContent(node).includes(number))[0]
  const button = (node, title) => findNodes(node, (entry) => entry.type === 'button' && textContent(entry) === title)[0]
  try {
    await shown[0]()
    await flush()
    await inputValue(findNodes(card('R1'), (node) => node.type === 'input')[0], '10.00')
    await button(card('R1'), '上报实际工费').props.onClick()
    await flush()
    assert.equal(attempts.length, 1)
    await button(card('R2'), '完成返工').props.onClick()
    await flush()
    assert.equal(findNodes(card('R1'), (node) => node.type === 'input')[0].value, '10.00')
    await button(card('R1'), '上报实际工费').props.onClick()
    await flush()
    assert.deepEqual(attempts[1], attempts[0])
    items[0] = { ...items[0], status: 'voided' }
    await shown[0]()
    await flush()
    assert.match(textContent(card('R1')), /已作废/)
    assert.equal(findNodes(card('R1'), (node) => ['input', 'textarea'].includes(node.type)).length, 0)
    assert.equal(button(card('R1'), '完成返工'), undefined)
    assert.equal(button(card('R1'), '更正旧单笔工费'), undefined)
    assert.ok(button(card('R1'), '刷新明细'))
  } finally { app.unmount(); globalThis.document = originalDocument }
})
