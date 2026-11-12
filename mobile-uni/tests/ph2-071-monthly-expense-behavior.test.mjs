import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = (path) => {
    const file = resolve(root, path)
    assert.ok(existsSync(file), `PH2-071尚未实现：${path}`)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-071', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: (tag) => ['view', 'text', 'scroll-view'].includes(tag) } } }).content
    const exports = {}
    cache.set(file, exports)
    const require = (name) => {
      if (name in mocks) return mocks[name]
      if (name === 'vue') return vue
      if (name.startsWith('@/')) return load(name.slice(2) + (name.endsWith('.vue') ? '' : '.ts'))
      if (name.startsWith('.')) return load(resolve(dirname(file), name) + (name.endsWith('.vue') ? '' : '.ts'))
      throw new Error(`未提供测试依赖：${name}`)
    }
    new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require)
    return exports
  }
  return load
}
const record = (amount = '1000.00') => ({ id: '9007199254740993', groupId: '9007199254740994', expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: amount, status: 'pending', creatorName: '财务甲', createTime: '2026-10-21 10:00:00', monthlyTotalAmount: '1500.00', allocationVersion: '2' })
function fixture(overrides = {}) {
  let key = 0
  const allowed = vue.ref(true), saved = [], writes = []
  const api = {
    get: async () => ({ record: record(), monthly: null }),
    create: async (data) => { writes.push(data); return '9007199254740995' },
    update: async (data) => { writes.push(data); return true },
    confirm: async (data) => { writes.push(data); return true },
    historyPage: async () => ({ list: [], total: 0 }), ...overrides
  }
  const load = loader({ '@/api/monthlyExpense': { MonthlyExpenseApi: api }, '@/domain/businessDisplay': { createRequestId: () => `monthly-${++key}` } })
  const module = load('pages/monthly-expense/useMonthlyExpense.ts')
  const state = module.useMonthlyExpense(() => allowed.value, (...args) => saved.push(args))
  return { state, module, api, allowed, saved, writes, load }
}

test('API沿六个既有地址传递字符串金额、ID和expected，不提交额外字段', async () => {
  const requests = []
  const api = loader({ '@/platform/request': { request: async (options) => { requests.push(options); return true } } })('api/monthlyExpense.ts').MonthlyExpenseApi
  await api.page({ pageNo: 1, pageSize: 10, expenseMonth: '2026-10' })
  await api.get('9007199254740993')
  await api.create({ expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '9999999999999999.99', requestId: 'a' })
  await api.update({ id: '9007199254740993', expectedTotalAmount: '1000.00', totalAmount: '1200.00', requestId: 'b' })
  await api.confirm({ id: '9007199254740993', expectedTotalAmount: '1200.00', requestId: 'c' })
  await api.historyPage({ groupId: '9007199254740994', pageNo: 1, pageSize: 10 })
  assert.deepEqual(requests.map((item) => item.url), ['page', 'get', 'create', 'update', 'confirm', 'history-page'].map((path) => `/project/monthly-expense/${path}`))
  assert.deepEqual(requests.map((item) => item.method || 'GET'), ['GET', 'GET', 'POST', 'PUT', 'POST', 'GET'])
  assert.equal(requests[1].query.id, '9007199254740993')
  assert.equal(requests[2].data.totalAmount, '9999999999999999.99')
  assert.equal(requests[3].data.expectedTotalAmount, '1000.00')
  assert.ok(requests.slice(2, 5).every((item) => item.preventDuplicate && item.businessNode.startsWith('月度费用')))
})

test('金额和月份真实提交校验拒绝非法值，0与16位金额原样提交', async () => {
  const f = fixture()
  await f.state.open('create')
  Object.assign(f.state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing' })
  for (const value of ['', '-1', '1e3', '1.001', '10000000000000000']) {
    f.state.form.totalAmount = value; await f.state.save(); assert.match(f.state.error.value, /金额/)
  }
  f.state.form.totalAmount = '0'
  for (const value of ['', '2026-13', '2026-10-01']) { f.state.form.expenseMonth = value; await f.state.save(); assert.match(f.state.error.value, /月份/) }
  assert.equal(f.writes.length, 0)
  f.state.form.expenseMonth = '2026-10'; await f.state.save()
  assert.equal(f.writes[0].totalAmount, '0')
  await f.state.open('create'); Object.assign(f.state.form, { expenseMonth: '2026-10', expenseType: 'social_insurance', totalAmount: ' 9999999999999999.99 ' }); await f.state.save()
  assert.equal(f.writes[1].totalAmount, '9999999999999999.99')
})

test('失败重试保留完整载荷和请求键，改变金额生成新键', async () => {
  const attempts = [], f = fixture({ create: async (data) => { attempts.push({ ...data }); throw new Error('月度费用录入：网络失败') } })
  await f.state.open('create'); Object.assign(f.state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '1000.00' })
  await f.state.save(); await f.state.save()
  assert.deepEqual(attempts[1], attempts[0]); assert.equal(f.state.form.totalAmount, '1000.00'); assert.equal(f.saved.length, 0)
  f.state.form.totalAmount = '1200.00'; await f.state.save()
  assert.notEqual(attempts[2].requestId, attempts[0].requestId)
})

test('修改读取新基线，失败及重读失败保留草稿，明确重读成功后才换expected', async () => {
  let current = '1000.00', readFail = false
  const attempts = [], f = fixture({ get: async () => { if (readFail) throw new Error('失败'); return { record: record(current), monthly: null } }, update: async (data) => { attempts.push({ ...data }); throw new Error('月度费用修改：原金额已变化') } })
  await f.state.open('update', record().id); f.state.form.totalAmount = '1200.00'; await f.state.save()
  current = '1100.00'; readFail = true; await f.state.restart(); await f.state.save()
  assert.equal(f.state.form.totalAmount, '1200.00'); assert.deepEqual(attempts[1], attempts[0])
  readFail = false; await f.state.restart(); assert.equal(f.state.form.totalAmount, '1100.00')
  f.state.form.totalAmount = '1300.00'; await f.state.save()
  assert.equal(attempts[2].expectedTotalAmount, '1100.00'); assert.notEqual(attempts[2].requestId, attempts[0].requestId)
  assert.deepEqual(Object.keys(attempts[2]).sort(), ['expectedTotalAmount', 'id', 'requestId', 'totalAmount'])
})

test('确认只允许pending，false/null不报成功，重试复用键', async () => {
  const attempts = [], f = fixture({ confirm: async (data) => { attempts.push({ ...data }); return attempts.length === 1 ? false : null } })
  await f.state.open('confirm', record().id); await f.state.save(); await f.state.save()
  assert.deepEqual(attempts[1], attempts[0]); assert.equal(f.saved.length, 0); assert.ok(f.state.error.value)
  f.api.get = async () => ({ record: { ...record(), status: 'confirmed' }, monthly: null })
  await f.state.restart(); await f.state.save(); assert.equal(attempts.length, 2)
})

test('无权限及异步读取后权限撤回均不写，忙碌重复点击只有一个请求', async () => {
  let release
  const f = fixture({ create: async (data) => { f.writes.push(data); return new Promise((resolve) => { release = resolve }) } })
  await f.state.open('create'); Object.assign(f.state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '0' })
  f.allowed.value = false; await f.state.save(); assert.equal(f.writes.length, 0)
  f.allowed.value = true; const first = f.state.save(); await f.state.save(); assert.equal(f.writes.length, 1)
  release('10'); await first; assert.equal(f.saved.length, 1)
  let finishRead; f.api.get = () => new Promise((resolve) => { finishRead = resolve })
  const opening = f.state.open('update', record().id); f.allowed.value = false; finishRead({ record: record(), monthly: null }); await opening
  await f.state.save(); assert.equal(f.writes.length, 1)
})

test('创建拒绝不安全返回ID，底层异常不展示堆栈，关闭后迟到读取不写状态', async () => {
  const f = fixture({ create: async () => 9007199254740992 })
  await f.state.open('create'); Object.assign(f.state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '10' }); await f.state.save()
  assert.equal(f.saved.length, 0); assert.ok(f.state.error.value)
  f.api.create = async () => { throw new Error('SQL Exception\nstack') }; await f.state.save(); assert.doesNotMatch(f.state.error.value, /SQL|Exception|stack/)
  let finish; f.api.get = () => new Promise((resolve) => { finish = resolve })
  const opening = f.state.open('update', record().id); f.state.dispose(); finish({ record: record(), monthly: null }); await opening
  assert.equal(f.state.target.value, undefined); assert.equal(f.state.visible.value, false)
})

test('比例仅字符串移位显示百分数，保留服务端原值', () => {
  const { module } = fixture()
  for (const [value, result] of [['0.333333333333', '33.33%'], ['1.00000000', '100%'], ['0.0001', '0.01%'], ['0', '0%']]) assert.equal(module.formatMonthlyRatio(value), result)
})

test('中文月份控件取消不提交，清空和确认只产生YYYY-MM或空值', () => {
  const emitted = []
  const page = loader()('components/BusinessMonthPicker.vue').default.setup({ value: '2026-10', disabled: false, title: '选择费用月份' }, { emit: (...args) => emitted.push(args), expose: () => {} })
  page.show(); page.chooseMonth(11); page.cancel(); assert.equal(emitted.length, 0)
  page.show(); assert.equal(page.selected.value, '2026-10'); page.chooseMonth(12); page.confirm()
  assert.deepEqual(emitted[0], ['change', { detail: { value: '2026-12' } }])
  page.show(); page.clear(); page.confirm(); assert.deepEqual(emitted[1], ['change', { detail: { value: '' } }])
})

test('打开修改/确认按各自权限和query拦截GET，跨动作必须重新读取', async () => {
  let reads = 0
  const f = fixture({ get: async () => { reads++; return { record: record(), monthly: null } }, update: async () => { throw new Error('月度费用修改：冲突') } })
  f.allowed.value = false; await f.state.open('update', record().id); assert.equal(reads, 0)
  f.allowed.value = true; await f.state.open('update', record().id); f.state.form.totalAmount = '1200'; await f.state.save()
  await f.state.open('confirm', record().id); assert.equal(reads, 2)
  assert.equal(f.state.form.totalAmount, '1000.00')
  let deniedReads = 0
  const module = loader({ '@/api/monthlyExpense': { MonthlyExpenseApi: { get: () => { deniedReads++ } } } })('pages/monthly-expense/useMonthlyExpense.ts')
  const state = module.useMonthlyExpense((action) => action === 'update', () => {})
  await state.open('update', record().id); assert.equal(deniedReads, 0)
})

test('写入成功但onSaved刷新reject仍标记已成功且不可重复写', async () => {
  let writes = 0
  const module = loader({ '@/api/monthlyExpense': { MonthlyExpenseApi: { create: async () => { writes++; return '99' } } } })('pages/monthly-expense/useMonthlyExpense.ts')
  const state = module.useMonthlyExpense(() => true, async () => { throw new Error('读取失败') })
  await state.open('create'); Object.assign(state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '0' })
  await state.save(); await state.save()
  assert.equal(writes, 1); assert.equal(state.completed.value, true); assert.match(state.notice.value, /已成功.*刷新失败/); assert.equal(state.error.value, '')
})

test('详情无query时GET与历史均零请求，迟到旧ID/旧请求不能覆盖新结果', async () => {
  const f = fixture(), id = vue.ref(record().id)
  const state = f.module.useMonthlyExpenseDetail(() => id.value, () => f.allowed.value)
  let reads = 0, histories = 0
  f.api.get = async () => { reads++; return { record: record(), monthly: null } }
  f.api.historyPage = async () => { histories++; return { list: [], total: 0 } }
  f.allowed.value = false; await state.load(); await state.loadHistory()
  assert.equal(reads, 0); assert.equal(histories, 0)
  f.allowed.value = true
  let firstResolve
  f.api.get = async (value) => value === record().id ? new Promise((resolve) => { firstResolve = resolve }) : ({ record: { ...record('2000.00'), id: value, groupId: '12' }, monthly: null })
  const first = state.load(); id.value = '11'; await state.load()
  firstResolve({ record: record(), monthly: null }); await first
  assert.equal(state.detail.value.record.id, '11'); assert.equal(state.detail.value.record.totalAmount, '2000.00')
  f.api.get = async () => ({ record: { ...record('1700.00'), id: '11', groupId: '12' }, monthly: null })
  await state.load(); assert.equal(state.detail.value.record.totalAmount, '1700.00'); assert.equal(histories, 2)
  state.dispose()
})

const textContent = (node) => (node.text || '') + (node.children || []).map(textContent).join('')
const findNodes = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => findNodes(child, predicate))]
function mountHost(component, props) {
  const makeNode = (type, text = '') => ({ type, text, props: {}, children: [], parent: null })
  const renderer = vue.createRenderer({
    createElement: (type) => makeNode(type), createText: (text) => makeNode('#text', text), createComment: (text) => makeNode('#comment', text),
    insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) },
    remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null },
    setText(node, text) { node.text = text }, setElementText(node, text) { node.text = text; node.children = [] },
    patchProp(node, key, _previous, next) { node.props[key] = next }, parentNode: (node) => node.parent,
    nextSibling: (node) => node.parent?.children[node.parent.children.indexOf(node) + 1] || null
  })
  const host = makeNode('root'), app = renderer.createApp({ render: () => vue.h(component, props) }); app.mount(host)
  return { host, app }
}
const monthly = (amount) => ({ groupId: '20', expenseMonth: '2026-10', expenseType: 'manufacturing', version: '1', confirmedTotalAmount: amount, totalBasis: '300', projectAmount: amount, companyAmount: '0.00', allocatedTotal: amount, allocations: [{ projectId: '90', projectCode: 'P-01', projectName: '加工项目', basis: '300', ratio: '1.0000', unroundedAmount: amount, roundedAmount: amount, tailAdjustment: '-0.01', amount }] })

test('真实Vue分摊组件当前与before/after独立，历史保留旧金额尾差且不显示内部ID', async () => {
  const component = loader({ '@/api/monthlyExpense': { monthlyExpenseTypeLabel: () => '制造费用' } }, true)('pages/monthly-expense/MonthlyExpenseAllocation.vue').default
  const current = vue.reactive({ monthly: monthly('1700.00') }), before = { monthly: monthly('1500.00') }, after = { monthly: monthly('1600.00') }
  const mounted = [current, before, after].map((props) => mountHost(component, props))
  try {
    assert.match(textContent(mounted[0].host), /1700.00/); assert.match(textContent(mounted[1].host), /1500.00/); assert.match(textContent(mounted[2].host), /1600.00/)
    assert.match(textContent(mounted[0].host), /100%/); assert.match(textContent(mounted[1].host), /-0.01/)
    current.monthly = monthly('1800.00'); await vue.nextTick()
    assert.match(textContent(mounted[0].host), /1800.00/); assert.doesNotMatch(textContent(mounted[1].host), /1800.00/)
    assert.equal(findNodes(mounted[0].host, (node) => node.props['data-field'] === 'basis')[0].text, '300')
    assert.doesNotMatch(textContent(mounted[0].host), /projectId|groupId|记录编号/)
  } finally { mounted.forEach(({ app }) => app.unmount()) }
})

test('无符合项目的当前分摊显示公司去向，尚无月度结果单独提示', () => {
  const component = loader({ '@/api/monthlyExpense': { monthlyExpenseTypeLabel: () => '制造费用' } }, true)('pages/monthly-expense/MonthlyExpenseAllocation.vue').default
  const a = mountHost(component, { monthly: { ...monthly('100'), allocations: [], projectAmount: '0', companyAmount: '100' } })
  const b = mountHost(component, { monthly: null })
  try { assert.match(textContent(a.host), /公司成本/); assert.match(textContent(a.host), /100/); assert.match(textContent(b.host), /尚无已确认/); assert.doesNotMatch(textContent(b.host), /100/) }
  finally { a.app.unmount(); b.app.unmount() }
})

test('真实列表方法无query不调用page，旧响应不能覆盖最新列表，卸载后不写状态', async () => {
  let allowed = false, reads = 0, unload, resolveOld
  const api = { page: async () => { reads++; return { list: [record()], total: 1 } } }
  const mocks = {
    '@/api/monthlyExpense': { MonthlyExpenseApi: api },
    '@/platform/permissions': { decidePermission: () => allowed ? 'allowed' : 'denied' },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/navigation': { navigateTo: async () => {} },
    '@dcloudio/uni-app': { onShow: () => {}, onUnload: (callback) => { unload = callback } }
  }
  for (const name of ['BusinessMonthPicker', 'BusinessPicker', 'BusinessPager', 'BusinessState', 'FloatingAction', 'PageHeader']) mocks[`@/components/${name}.vue`] = { default: {} }
  const page = loader(mocks)('pages/monthly-expense/index.vue').default.setup({}, { expose: () => {} })
  await page.load(); assert.equal(reads, 0); assert.equal(page.rows.value.length, 0)
  allowed = true
  api.page = async () => { reads++; return reads === 1 ? new Promise((resolve) => { resolveOld = resolve }) : { list: [record('1700.00')], total: 1 } }
  const old = page.load(); await Promise.resolve(); await page.load()
  resolveOld({ list: [record('1500.00')], total: 1 }); await old
  assert.equal(page.rows.value[0].totalAmount, '1700.00')
  api.page = () => new Promise((resolve) => { resolveOld = resolve })
  const pending = page.load(); await Promise.resolve(); unload(); resolveOld({ list: [], total: 0 }); await pending
  assert.equal(page.rows.value[0].totalAmount, '1700.00')
})

test('月费历史接受后端毫秒操作时间并保留快照', async () => {
  const timestamp = new Date(2026, 10, 10, 9, 30, 0).getTime()
  const page = { list: [{ id: '9007199254740996', actionName: '修改月度费用', operateTime: timestamp,
    beforeSnapshot: { record: record('1500.00'), monthly: monthly('1500.00') },
    afterSnapshot: { record: record('1600.00'), monthly: monthly('1600.00') } }], total: 1 }
  const f = fixture({ get: async () => ({ record: { ...record(), status: 'confirmed' }, monthly: monthly('1700.00') }), historyPage: async () => page })
  const state = f.module.useMonthlyExpenseDetail(() => record().id, () => true)
  assert.equal(await state.load(), true)
  assert.equal(state.historyError.value, '')
  assert.equal(state.historyTotal.value, 1)
  assert.deepEqual(state.history.value, page.list)
  assert.equal(state.detail.value.monthly.confirmedTotalAmount, '1700.00')
  const formatDate = loader()('domain/businessDisplay.ts').formatDate
  assert.equal(formatDate(state.history.value[0].operateTime, true), '2026-11-10 09:30')
  state.dispose()
})

test('月费历史时间兼容原格式且不放过非法数字与损坏快照', () => {
  const { assertMonthlyExpenseHistory } = fixture().module
  const page = (time, snapshot = {}) => ({ list: [{ id: '1', actionName: '新增月度费用', operateTime: time, beforeSnapshot: {}, afterSnapshot: snapshot }], total: 1 })
  for (const time of ['2026-11-10 09:30:00', [2026, 11, 10, 9, 30]]) assert.doesNotThrow(() => assertMonthlyExpenseHistory(page(time)))
  for (const time of [null, undefined, NaN, Infinity, 1.5, 8640000000000001, {}]) assert.throws(() => assertMonthlyExpenseHistory(page(time)), /操作记录结构无效/)
  assert.throws(() => assertMonthlyExpenseHistory(page(1794274200000, { monthly: { allocations: null } })), /操作记录结构无效/)
})

test('历史读取失败不会替换当前结果，重试可恢复原始快照', async () => {
  const f = fixture({ get: async () => ({ record: record(), monthly: monthly('1700.00') }), historyPage: async () => { throw new Error('月度费用历史读取：网络失败') } })
  const state = f.module.useMonthlyExpenseDetail(() => record().id, () => true)
  await state.load()
  assert.equal(state.detail.value.monthly.confirmedTotalAmount, '1700.00'); assert.match(state.historyError.value, /历史读取/)
  assert.equal(state.error.value, '')
  f.api.historyPage = async () => ({ list: [{ id: '1', actionName: '修改月度费用', operateTime: '2026-10-21 10:00:00', beforeSnapshot: { monthly: monthly('1500.00') }, afterSnapshot: { monthly: monthly('1600.00') } }], total: 1 })
  await state.loadHistory(); assert.equal(state.history.value[0].beforeSnapshot.monthly.confirmedTotalAmount, '1500.00'); assert.equal(state.historyError.value, '')
  state.dispose()
})

test('详情拒绝缺少record或allocations的成功响应，不进入可见状态', async () => {
  for (const malformed of [{}, { record: record(), monthly: { ...monthly('100'), allocations: undefined } }]) {
    const f = fixture({ get: async () => malformed })
    const state = f.module.useMonthlyExpenseDetail(() => record().id, () => true)
    assert.equal(await state.load(), false)
    assert.equal(state.detail.value, undefined)
    assert.match(state.error.value, /月度费用详情读取失败/)
    state.dispose()
  }
})

test('历史拒绝list:null、非法total和缺失快照，保留合法当前详情', async () => {
  for (const malformed of [{ list: null, total: 0 }, { list: {}, total: 1 }, { list: [], total: -1 }, { list: [{ id: '1', actionName: '修改', beforeSnapshot: null, afterSnapshot: {} }], total: 1 }]) {
    const f = fixture({ historyPage: async () => malformed })
    const state = f.module.useMonthlyExpenseDetail(() => record().id, () => true)
    await state.load()
    assert.equal(state.detail.value.record.id, record().id)
    assert.deepEqual(state.history.value, [])
    assert.match(state.historyError.value, /月度费用历史读取失败/)
    state.dispose()
  }
})

test('真实列表方法拒绝list:null或对象及非法total，中文失败而非空列表成功', async () => {
  let result
  const mocks = {
    '@/api/monthlyExpense': { MonthlyExpenseApi: { page: async () => result } },
    '@/platform/permissions': { decidePermission: () => 'allowed' },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/navigation': { navigateTo: async () => {} },
    '@dcloudio/uni-app': { onShow: () => {}, onUnload: () => {} }
  }
  for (const name of ['BusinessMonthPicker', 'BusinessPicker', 'BusinessPager', 'BusinessState', 'FloatingAction', 'PageHeader']) mocks[`@/components/${name}.vue`] = { default: {} }
  const page = loader(mocks)('pages/monthly-expense/index.vue').default.setup({}, { expose: () => {} })
  for (result of [{ list: null, total: 0 }, { list: {}, total: 1 }, { list: [], total: -1 }, { list: [record()], total: '1' }]) {
    await page.load(); assert.match(page.error.value, /月度费用列表读取失败/); assert.deepEqual(page.rows.value, [])
  }
})

test('月份中文展示保持原始YYYY-MM，项目编号与名称均有完整查看', async () => {
  const { module } = fixture()
  assert.equal(module.formatMonthlyMonth('2026-01'), '2026年1月')
  assert.equal(module.formatMonthlyMonth('2026-10'), '2026年10月')
  const component = loader({ '@/api/monthlyExpense': { monthlyExpenseTypeLabel: () => '制造费用' } }, true)('pages/monthly-expense/MonthlyExpenseAllocation.vue').default
  const data = monthly('1.00'), calls = []
  data.allocations[0].projectCode = '制造项目业务编号-012345678901234567890'
  globalThis.uni = { showModal: (value) => calls.push(value) }
  const { host, app } = mountHost(component, { monthly: data })
  try {
    const code = findNodes(host, (node) => node.text === data.allocations[0].projectCode)[0]
    assert.equal(typeof code.props.onClick, 'function'); code.props.onClick()
    const name = findNodes(host, (node) => node.text === data.allocations[0].projectName)[0]
    assert.equal(typeof name.props.onClick, 'function'); name.props.onClick()
    assert.equal(calls[0].content, data.allocations[0].projectCode); assert.equal(calls[1].content, data.allocations[0].projectName)
  } finally { app.unmount() }
})

for (const outcome of ['resolve', 'reject']) {
test(`详情历史等待期间撤回query（${outcome}），清敏感数据且顶层错误可见，完整刷新返回false`, async () => {
  let finish
  const f = fixture({ get: async () => ({ record: record(), monthly: monthly('1700.00') }), historyPage: () => new Promise((resolve, reject) => {
    finish = outcome === 'reject' ? () => reject(new Error('月度费用历史读取：网络失败')) : () => resolve({ list: [], total: 0 })
  }) })
  const state = f.module.useMonthlyExpenseDetail(() => record().id, () => f.allowed.value)
  const pending = state.load(); await Promise.resolve()
  assert.equal(state.detail.value.monthly.confirmedTotalAmount, '1700.00')
  f.allowed.value = false; finish()
  assert.equal(await pending, false); assert.equal(state.detail.value, undefined); assert.match(state.error.value, /没有查看权限/)
  assert.deepEqual(state.history.value, []); assert.equal(state.historyTotal.value, 0)
  state.dispose()
})

test(`真实Vue详情历史等待撤权（${outcome}）后渲染顶层中文错误，当前及历史区域均清除`, async () => {
  let permission = true, finish, loaded, shown
  const placeholder = { default: vue.defineComponent({ setup: () => () => vue.h('placeholder') }) }
  const mocks = {
    '@/api/monthlyExpense': { MonthlyExpenseApi: { get: async () => ({ record: record(), monthly: monthly('1700.00') }), historyPage: () => new Promise((resolve, reject) => {
      finish = outcome === 'reject' ? () => reject(new Error('月度费用历史读取：网络失败')) : () => resolve({ list: [], total: 0 })
    }) }, monthlyExpenseStatusLabel: () => '待确认', monthlyExpenseTypeLabel: () => '制造费用' },
    '@/platform/permissions': { decidePermission: () => permission ? 'allowed' : 'denied' },
    '@/stores/auth': { authState: vue.reactive({ permissions: [], token: 'test-token', ready: true }) },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@/platform/navigation': { navigateBack: async () => {}, navigateTo: async () => {} },
    '@dcloudio/uni-app': { onLoad: (callback) => { loaded = callback }, onShow: (callback) => { shown = callback }, onUnload: () => {} },
    '@/components/BusinessState.vue': { default: vue.defineComponent({ props: ['title', 'description'], setup: (props) => () => vue.h('business-state', null, `${props.title} ${props.description || ''}`) }) },
    '@/components/PageHeader.vue': placeholder, '@/components/BusinessPager.vue': placeholder
  }
  const { host, app } = mountHost(loader(mocks, true)('pages/monthly-expense/detail.vue').default, {})
  try {
    loaded({ id: record().id }); shown(); await new Promise(setImmediate)
    assert.equal(typeof finish, 'function'); permission = false; finish(); await new Promise(setImmediate); await vue.nextTick()
    assert.match(textContent(host), /月度费用详情读取失败：没有查看权限/)
    assert.equal(findNodes(host, (node) => node.props['data-section'] === 'current' || node.props['data-section'] === 'history').length, 0)
    assert.doesNotMatch(textContent(host), /1700\.00|加工项目/)
  } finally { app.unmount() }
})
}
