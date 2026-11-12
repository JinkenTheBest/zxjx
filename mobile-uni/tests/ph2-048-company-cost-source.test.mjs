import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(import.meta.dirname, '../src'), GROUP = '9007199254740994', RECORD = '9007199254740993'
function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = path => {
    const file = resolve(root, path)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-048', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: tag => ['view', 'text', 'scroll-view'].includes(tag) } } }).content
    const exports = {}; cache.set(file, exports)
    const require = name => {
      if (name in mocks) return mocks[name]
      if (name === 'vue') return vue
      if (name.startsWith('@/')) return load(name.slice(2) + (name.endsWith('.vue') ? '' : '.ts'))
      if (name.startsWith('.')) return load(resolve(dirname(file), name) + (name.endsWith('.vue') ? '' : '.ts'))
      throw new Error(`测试依赖未提供：${name}`)
    }
    new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require)
    return exports
  }
  return load
}
const monthly = (amount = '600.00', groupId = GROUP) => ({ groupId, expenseMonth: '2026-10', expenseType: 'manufacturing', version: '2', confirmedTotalAmount: amount, totalBasis: '0.00', projectAmount: '0.00', companyAmount: amount, allocatedTotal: amount, allocations: [] })
const record = () => ({ id: RECORD, groupId: GROUP, expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '300.00', status: 'pending', createTime: '2026-10-29', monthlyTotalAmount: '600.00', allocationVersion: '2' })
const cost = (sourceType = 'MONTHLY_EXPENSE') => ({ id: '10', occurDate: '2026-10-01', costType: sourceType === 'MATERIAL_REQUISITION' ? 'material' : '制造费用', amount: '600.00', sourceType, sourceId: GROUP, sourceDocumentId: GROUP, sourceDocumentNo: 'LL-20261029', sourceExpenseMonth: '2026-10', sourceExpenseType: 'manufacturing', operatorUserId: '188', createTime: '2026-10-29' })
const history = () => ({ list: [{ id: '30', actionName: '修改月度费用', operateTime: '2026-10-29', beforeSnapshot: { monthly: monthly('500.00') }, afterSnapshot: { monthly: monthly() } }], total: 1 })
function harness(options = {}, inline = false) {
  const requests = [], paths = [], callbacks = {}, permissions = new Set(options.permissions || ['project:company-cost:query', 'project:material-requisition:query', 'project:monthly-expense:query', 'project:monthly-expense:update', 'project:monthly-expense:confirm'])
  const storage = new Map()
  globalThis.uni = { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key) }
  const request = async req => { requests.push(req); if (options.request) return options.request(req); if (req.url.endsWith('/group-get')) return monthly(); if (req.url.endsWith('/history-page')) return history(); if (req.url === '/project/monthly-expense/get') return { record: record(), monthly: monthly() }; if (req.url.endsWith('/summary')) return { totalAmount: '600.00', totalCount: 1 }; if (req.url.endsWith('/page')) return { list: [cost()], total: 1 }; return cost() }
  const mocks = { '@/platform/request': { request }, '@/api/auth': { getPermissionInfo: async () => ({ permissions: [...permissions], menus: [] }) }, '@/platform/pageAccess': { requireSession: async () => true }, '@/platform/navigation': { navigateTo: async path => { if (options.navigationError) throw new Error('底层错误'); paths.push(path) }, navigateBack: async () => {} }, '@dcloudio/uni-app': { onLoad: cb => { callbacks.load = cb }, onShow: cb => { callbacks.show = cb }, onUnload: cb => { callbacks.unload = cb } } }
  for (const name of ['BusinessDatePicker', 'BusinessPager', 'BusinessState', 'PageHeader', 'FloatingAction']) mocks[`@/components/${name}.vue`] = { default: { props: ['title', 'description'], setup: props => () => vue.h('aside', props.title + ' ' + (props.description || '')) } }
  const load = loader(mocks, inline)
  load('platform/session.ts').saveSession({ accessToken: 'test-token', tenantId: '166' })
  const permissionStore = load('platform/permissions.ts'), auth = load('stores/auth.ts')
  permissionStore.savePermissions([...permissions])
  const refresh = () => auth.refreshAuth()
  const revoke = async key => { permissions.delete(key); await refresh() }
  const grant = async key => { permissions.add(key); await refresh() }
  return { load, requests, paths, permissions, permissionStore, auth, refresh, revoke, grant, callbacks }
}
const text = node => (node.text || '') + (node.children || []).map(text).join('')
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap(child => find(child, predicate))]
function mount(component) {
  const make = (type, text = '') => ({ type, text, props: {}, children: [], parent: null, tagName: type.toUpperCase(), listeners: {}, addEventListener(name, callback) { this.listeners[name] = callback }, removeEventListener(name) { delete this.listeners[name] } })
  const renderer = vue.createRenderer({ createElement: type => make(type), createText: value => make('#text', value), createComment: value => make('#comment', value), insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) }, remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null }, setText(node, value) { node.text = value }, setElementText(node, value) { node.text = value; node.children = [] }, patchProp(node, key, old, value) { node.props[key] = value }, parentNode: node => node.parent, nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null })
  const host = make('root'), app = renderer.createApp(component); app.mount(host); return { host, app }
}
const tick = async () => { for (let i = 0; i < 8; i++) await Promise.resolve(); await vue.nextTick() }

test('来源真实ID与metadata保留；领料中文类型不改手工文本', async () => {
  const h = harness(), api = h.load('api/companyCost.ts'), row = await api.getCompanyCost('10')
  assert.equal(row.sourceDocumentId, GROUP); assert.equal(row.sourceExpenseMonth, '2026-10')
  assert.deepEqual(api.companyCostSourceTarget(row), { permission: 'project:monthly-expense:query', url: `/pages/monthly-expense/detail?groupId=${GROUP}` })
  assert.match(api.companyCostSourceTitle(row), /2026年10月.*制造费用/)
  assert.equal(api.companyCostTypeLabel(cost('MATERIAL_REQUISITION')), '材料费')
  assert.equal(api.companyCostTypeLabel({ ...cost('MANUAL'), costType: 'material' }), 'material')
  assert.equal(api.companyCostSourceTarget(cost('MANUAL')), undefined)
  assert.equal(api.companyCostSourceTarget(cost('MATERIAL_REQUISITION')).url, `/pages/applications/detail?kind=material&id=${GROUP}`)
})
for (const bad of [{ sourceDocumentId: 9007199254740992 }, { sourceId: '11' }, { sourceExpenseType: 'bad' }, { sourceExpenseMonth: null }, { sourceType: 'unknown' }]) test('来源解析拒绝错误归属或资料：' + JSON.stringify(bad), async () => {
  const h = harness({ request: async () => ({ ...cost(), ...bad }) })
  await assert.rejects(() => h.load('api/companyCost.ts').getCompanyCost('10'), /公司成本.*来源/)
})
for (const name of ['index', 'detail']) test(`公司成本${name}真实SFC来源动作受权限控制`, async () => {
  const h = harness(), component = h.load(`pages/company-cost/${name}.vue`).default, state = component.setup({}, { expose() {} })
  if (name === 'detail') state.recordId.value = '10'
  await state.load()
  const row = name === 'index' ? state.rows.value[0] : state.detail.value
  await h.revoke('project:monthly-expense:query'); await state.openSource(row)
  assert.equal(h.paths.length, 0); assert.match(state.sourceError.value, /权限/)
  await h.grant('project:monthly-expense:query'); await state.openSource(row)
  assert.equal(h.paths[0], `/pages/monthly-expense/detail?groupId=${GROUP}`)
  await h.revoke('project:company-cost:query'); await state.openSource(row); assert.equal(h.paths.length, 1)
  h.callbacks.unload?.()
})
for (const name of ['index', 'detail']) test(`公司成本${name}真实渲染来源按钮点击与导航错误`, async () => {
  for (const navigationError of [false, true]) {
    const h = harness({ navigationError }, true), mounted = mount(h.load(`pages/company-cost/${name}.vue`).default)
    try {
      if (name === 'detail') h.callbacks.load({ id: '10' }); else h.callbacks.show()
      await tick()
      const button = find(mounted.host, node => node.props['data-action'] === 'source')[0]
      assert.ok(button, '未渲染来源按钮'); await button.props.onClick(); await tick()
      if (navigationError) { assert.equal(h.paths.length, 0); assert.match(text(mounted.host), /公司成本来源打开失败/); assert.doesNotMatch(text(mounted.host), /底层错误/) }
      else assert.equal(h.paths[0], `/pages/monthly-expense/detail?groupId=${GROUP}`)
      await h.revoke('project:company-cost:query'); await tick(); assert.doesNotMatch(text(mounted.host), /600/)
    } finally { h.callbacks.unload(); mounted.app.unmount() }
  }
})
test('group API与record API分开，分组结果没有伪造record，历史原值独立保留', async () => {
  const h = harness(), module = h.load('pages/monthly-expense/useMonthlyExpense.ts'), state = module.useMonthlyExpenseDetail(() => '', () => true, () => GROUP)
  assert.equal(await state.load(), true)
  assert.equal(state.detail.value, undefined); assert.equal(state.group.value.groupId, GROUP); assert.equal(state.group.value.companyAmount, '600.00')
  assert.equal(state.history.value[0].beforeSnapshot.monthly.companyAmount, '500.00')
  assert.deepEqual(h.requests.map(req => [req.url, req.query.groupId]), [['/project/monthly-expense/group-get', GROUP], ['/project/monthly-expense/history-page', GROUP]])
  state.dispose()
})
test('group与record互斥、无query零请求，无效组结构/错组不展示', async () => {
  const h = harness(), module = h.load('pages/monthly-expense/useMonthlyExpense.ts')
  for (const [id, group, allowed] of [[RECORD, GROUP, true], ['', '', true], ['', GROUP, false]]) {
    const state = module.useMonthlyExpenseDetail(() => id, () => allowed, () => group)
    assert.equal(await state.load(), false); assert.ok(state.error.value); state.dispose()
  }
  assert.equal(h.requests.length, 0)
  for (const result of [null, { ...monthly(), groupId: RECORD }, { ...monthly(), allocations: null }]) {
    const f = harness({ request: async () => result }), state = f.load('pages/monthly-expense/useMonthlyExpense.ts').useMonthlyExpenseDetail(() => '', () => true, () => GROUP)
    assert.equal(await state.load(), false); assert.equal(state.group.value, undefined); assert.match(state.error.value, /月度费用/); state.dispose()
  }
})
for (const scenario of ['switch', 'revoke', 'dispose']) test('group迟到响应保护：' + scenario, async () => {
  let release, selected = GROUP, allowed = true
  const h = harness({ request: req => req.url.endsWith('/group-get') ? new Promise(resolve => { release = resolve }) : history() })
  const state = h.load('pages/monthly-expense/useMonthlyExpense.ts').useMonthlyExpenseDetail(() => '', () => allowed, () => selected)
  const pending = state.load(); if (scenario === 'switch') selected = '42'; if (scenario === 'revoke') allowed = false; if (scenario === 'dispose') state.dispose()
  release(monthly()); assert.equal(await pending, false); assert.equal(state.group.value, undefined); assert.equal(h.requests.length, 1)
  if (scenario === 'revoke') assert.match(state.error.value, /权限/)
})
test('组历史归属不匹配明确失败，保留当前有效结果', async () => {
  const h = harness({ request: req => req.url.endsWith('/group-get') ? monthly() : { ...history(), list: [{ ...history().list[0], beforeSnapshot: { monthly: monthly('500', RECORD) } }] } })
  const state = h.load('pages/monthly-expense/useMonthlyExpense.ts').useMonthlyExpenseDetail(() => '', () => true, () => GROUP)
  await state.load(); assert.equal(state.group.value.companyAmount, '600.00'); assert.equal(state.history.value.length, 0); assert.match(state.historyError.value, /历史/); state.dispose()
})
test('真实分组详情渲染当前及旧金额，无编辑确认按钮；普通record仍可编辑', async () => {
  for (const mode of ['group', 'record']) {
    const h = harness({}, true), component = h.load('pages/monthly-expense/detail.vue').default, mounted = mount(component)
    try {
      h.callbacks.load(mode === 'group' ? { groupId: GROUP } : { id: RECORD }); h.callbacks.show(); await tick()
      assert.match(text(mounted.host), /600/); assert.match(text(mounted.host), /500/)
      const edits = find(mounted.host, node => ['edit', 'confirm'].includes(node.props['data-action']))
      if (mode === 'group') { assert.equal(edits.length, 0); assert.doesNotMatch(text(mounted.host), /本笔金额（元）/) }
      else assert.equal(edits.length, 2)
    } finally { h.callbacks.unload(); mounted.app.unmount() }
  }
})
test('详情URL含非法单笔ID和合法groupId仍拒绝，不忽略已有参数', async () => {
  const h = harness(), state = h.load('pages/monthly-expense/detail.vue').default.setup({}, { expose() {} })
  h.callbacks.load({ id: 'bad', groupId: GROUP }); await state.load()
  assert.equal(h.requests.length, 0); assert.match(state.error.value, /有效.*标识/); h.callbacks.unload()
})
test('分组读取之后的历史等待期间撤权，当前及历史都清空', async () => {
  for (const rejects of [false, true]) {
    let allowed = true, finish, started
    const entered = new Promise(resolve => { started = resolve })
    const h = harness({ request: req => req.url.endsWith('/group-get') ? monthly() : new Promise((resolve, reject) => { finish = rejects ? reject : resolve; started() }) })
    const state = h.load('pages/monthly-expense/useMonthlyExpense.ts').useMonthlyExpenseDetail(() => '', () => allowed, () => GROUP)
    const pending = state.load(); await entered; allowed = false; finish(rejects ? new Error('网络失败') : history())
    assert.equal(await pending, false); assert.equal(state.group.value, undefined); assert.equal(state.history.value.length, 0); assert.match(state.error.value, /权限/); state.dispose()
  }
})
test('原公司手工create载荷不新增派生字段', async () => {
  const h = harness({ request: async () => '15' }), api = h.load('api/companyCost.ts')
  const input = { requestId: 'request-a', occurDate: '2026-01-01', costType: 'material', amount: '12.34', purpose: '', remark: '' }
  assert.equal(await api.createCompanyCost(input), '15'); assert.deepEqual(h.requests[0].data, input)
})
for (const name of ['index', 'detail']) test(`真实权限存储与auth刷新：公司${name}来源撤权、清会话、回页`, async () => {
  const h = harness({}, true), mounted = mount(h.load(`pages/company-cost/${name}.vue`).default)
  try {
    if (name === 'detail') h.callbacks.load({ id: '10' }); else h.callbacks.show()
    await tick(); assert.match(text(mounted.host), /600/)
    await h.revoke('project:monthly-expense:query'); await tick()
    assert.match(text(mounted.host), /600/); assert.equal(find(mounted.host, node => node.props['data-action'] === 'source').length, 0)
    await h.grant('project:monthly-expense:query'); await tick()
    assert.equal(find(mounted.host, node => node.props['data-action'] === 'source').length, 1)
    h.permissionStore.savePermissions([]); h.callbacks.show(); await tick()
    assert.doesNotMatch(text(mounted.host), /600/)
    await h.refresh(); h.callbacks.show(); await tick(); assert.match(text(mounted.host), /600/)
    h.auth.clearAuthState(); await tick(); assert.doesNotMatch(text(mounted.host), /600/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})
for (const mode of ['group', 'record']) test(`真实月费${mode}页面auth撤权和清会话隐藏当前及历史，回页重新核权`, async () => {
  const h = harness({}, true), mounted = mount(h.load('pages/monthly-expense/detail.vue').default)
  try {
    h.callbacks.load(mode === 'group' ? { groupId: GROUP } : { id: RECORD }); h.callbacks.show(); await tick()
    assert.match(text(mounted.host), /600/); assert.match(text(mounted.host), /500/)
    await h.revoke('project:monthly-expense:query'); await tick()
    assert.doesNotMatch(text(mounted.host), /600|500/)
    await h.grant('project:monthly-expense:query'); h.callbacks.show(); await tick(); assert.match(text(mounted.host), /500/)
    h.permissionStore.savePermissions([]); h.callbacks.show(); await tick(); assert.doesNotMatch(text(mounted.host), /600|500/)
    await h.refresh(); h.callbacks.show(); await tick(); assert.match(text(mounted.host), /600/)
    h.auth.clearAuthState(); await tick(); assert.doesNotMatch(text(mounted.host), /600|500/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})
for (const page of ['company-cost/detail', 'monthly-expense/detail']) test(`真实权限刷新后迟到响应不能恢复${page}`, async () => {
  let release
  const h = harness({ request: () => new Promise(resolve => { release = resolve }) }, true), mounted = mount(h.load(`pages/${page}.vue`).default)
  try {
    h.callbacks.load(page.startsWith('company') ? { id: '10' } : { groupId: GROUP }); if (page.startsWith('monthly')) h.callbacks.show(); await tick()
    await h.revoke(page.startsWith('company') ? 'project:company-cost:query' : 'project:monthly-expense:query'); await tick()
    release(page.startsWith('company') ? cost() : monthly()); await tick(); assert.doesNotMatch(text(mounted.host), /600|500/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})
