import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(import.meta.dirname, '../src')
function loader(mocks = {}, inline = false) {
  const cache = new Map()
  const load = path => {
    const file = resolve(root, path)
    assert.ok(existsSync(file), `驾驶舱能力尚未提供：${path}`)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-067-dashboard', inlineTemplate: inline, templateOptions: { compilerOptions: { isCustomElement: tag => ['view', 'text', 'scroll-view', 'button'].includes(tag) } } }).content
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
const summary = () => ({ projectCount: 5, inProgressProjectCount: 3, finishedProjectCount: 2, overdueProjectCount: 1, processTaskCount: 7, inProgressProcessTaskCount: 4, todoApprovalCount: 6, todayWorkReportCount: 8, totalContractAmount: '9999999999999999.99', totalReceivedAmount: '20000.00', unreceivedAmount: '100.00', totalCostAmount: '16419.21', totalProfitAmount: '-20.25', averageProfitRate: '-0.12', averageProgressPercent: '50' })
const project = () => ({ projectId: '9007199254740993', projectCode: 'XM-A', projectName: '检修项目名称很长但要完整显示', status: 'producing', progressPercent: '62.25', planFinishDate: '2026-10-30' })
const fixtures = () => ({
  summary: summary(),
  'project-status': { totalProjectCount: 5, statusDistributionList: [{ status: 'producing', count: 3 }, { status: 'completed', count: 2 }] },
  'project-rank': { rankList: [project()] },
  'receipt-trend': { totalReceiptAmount: '20000.00', totalReceiptCount: 2, trendList: [{ receiptDate: '2026-10-01', receiptAmount: '12000.00', receiptCount: 1 }, { receiptDate: '2026-10-02', receiptAmount: '8000.00', receiptCount: 1 }] },
  'warning-list': { totalWarningCount: 1, highWarningCount: 1, mediumWarningCount: 0, lowWarningCount: 0, warningDistributionList: [{ warningLevel: 'high', count: 1 }], warningList: [{ materialId: '9007199254740994', materialCode: 'WL-A', materialName: '联轴器', specModel: 'M30', unit: '件', warningLevel: 'high', warningReason: '低于安全库存', safeStock: '10', currentStock: '3', availableStock: '2', stockGap: '8' }] },
  'overdue-projects': { overdueCount: 1, overdueProjectList: [{ ...project(), overdueDays: 4 }] },
  'cost-structure': { totalCostAmount: '16419.21', ledgerCount: 24, costTypeStructureList: [{ structureType: 'freight', amount: '500.00', ledgerCount: 1 }, { structureType: 'manufacturing', amount: '100.00', ledgerCount: 2 }, { structureType: 'social_insurance', amount: '20.00', ledgerCount: 1 }], sourceTypeStructureList: [{ structureType: 'monthly_manufacturing_allocation', amount: '-25.00', ledgerCount: 1, workHours: '2.5' }] }
})
function harness(options = {}, inline = false) {
  const requests = [], callbacks = {}, storage = new Map(), grants = new Set(options.grants ?? ['project:dashboard:query'])
  globalThis.uni = { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key) }
  const request = async req => { requests.push(req); return options.request ? options.request(req) : fixtures()[req.url.split('/').at(-1)] }
  const load = loader({ '@/platform/request': { request }, '@/api/auth': { getPermissionInfo: async () => ({ permissions: [...grants], menus: [] }) }, '@/platform/pageAccess': { requireSession: async () => true }, '@/platform/navigation': { navigateBack: async () => {} }, '@dcloudio/uni-app': { onShow: cb => { callbacks.show = cb }, onHide: cb => { callbacks.hide = cb }, onUnload: cb => { callbacks.unload = cb } } }, inline)
  load('platform/session.ts').saveSession({ accessToken: 'test-token', tenantId: '166' })
  const permissionStore = load('platform/permissions.ts'), auth = load('stores/auth.ts')
  permissionStore.savePermissions([...grants])
  const refresh = () => auth.refreshAuth()
  return { load, requests, callbacks, auth, grants, permissionStore, refresh }
}
const tick = async () => { for (let i = 0; i < 20; i++) await Promise.resolve(); await vue.nextTick() }
const text = node => (node.text || '') + (node.children || []).map(text).join('')
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap(child => find(child, predicate))]
function mount(component) {
  const make = (type, text = '') => ({ type, text, props: {}, children: [], parent: null })
  const renderer = vue.createRenderer({ createElement: type => make(type), createText: value => make('#text', value), createComment: value => make('#comment', value), insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) }, remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null }, setText(node, value) { node.text = value }, setElementText(node, value) { node.text = value; node.children = [] }, patchProp(node, key, old, value) { node.props[key] = value }, parentNode: node => node.parent, nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null })
  const host = make('root'), app = renderer.createApp(component); app.mount(host); return { host, app }
}

test('七类API保持原接口、中文节点及大金额长ID原值', async () => {
  const h = harness(), api = h.load('api/dashboard.ts')
  const names = ['getDashboardSummary', 'getDashboardProjectStatus', 'getDashboardProjectRank', 'getDashboardReceiptTrend', 'getDashboardWarningList', 'getDashboardOverdueProjects', 'getDashboardCostStructure']
  for (const name of names) assert.equal(typeof api[name], 'function', `缺少${name}`)
  const values = await Promise.all(names.map(name => api[name]()))
  assert.deepEqual(h.requests.map(req => req.url), Object.keys(fixtures()).map(key => `/project/dashboard/${key}`))
  assert.ok(h.requests.every(req => /经营|项目|回款|物料|延期|成本/.test(req.businessNode)))
  assert.equal(values[0].totalContractAmount, '9999999999999999.99'); assert.equal(values[2].rankList[0].projectId, '9007199254740993')
})
test('无查看权限零请求；空快照不能伪造经营零值', async () => {
  const h = harness({ grants: [] }), state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try { await state.show(); assert.equal(h.requests.length, 0); assert.equal(state.allowed.value, false); assert.equal(state.states.summary.data, undefined) } finally { state.dispose() }
})
test('七接口并行且分区独立成功；失败仅本区重试、无假零值', async () => {
  let broken = true
  const h = harness({ request: req => { const key = req.url.split('/').at(-1); if (broken && key === 'receipt-trend') throw new Error('SQL Exception sensitive'); return fixtures()[key] } })
  const state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try {
    await state.show(); assert.equal(h.requests.length, 7); assert.equal(state.states.summary.data.totalProfitAmount, '-20.25')
    assert.equal(state.states.receipt.data, undefined); assert.equal(state.states.receipt.status, 'error'); assert.doesNotMatch(state.states.receipt.error, /SQL|sensitive|Exception/)
    assert.match(state.states.receipt.error, /回款/); broken = false; await state.refresh('receipt')
    assert.equal(h.requests.length, 8); assert.equal(state.states.receipt.data.totalReceiptAmount, '20000.00')
  } finally { state.dispose() }
})
test('返回结构损坏独立报错，合法空列表仍为空', async () => {
  const h = harness({ request: req => { const key = req.url.split('/').at(-1); if (key === 'project-rank') return { rankList: null }; if (key === 'cost-structure') return { totalCostAmount: '0.00', ledgerCount: 0, costTypeStructureList: [] }; return fixtures()[key] } })
  const state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try { await state.show(); assert.equal(state.states.rank.status, 'error'); assert.match(state.states.rank.error, /结构/); assert.equal(state.states.cost.status, 'ready'); assert.equal(state.states.cost.data.costTypeStructureList.length, 0) } finally { state.dispose() }
})
test('实际auth权限刷新及清会话清除所有已读值，恢复后可重读', async () => {
  const h = harness(), state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try {
    await state.show(); assert.ok(state.states.summary.data); h.grants.clear(); await h.refresh(); await tick()
    assert.equal(state.allowed.value, false); assert.ok(Object.values(state.states).every(s => s.data === undefined)); assert.equal(h.requests.length, 7)
    h.grants.add('project:dashboard:query'); await h.refresh(); await tick(); assert.ok(state.states.summary.data)
    h.auth.clearAuthState(); await tick(); assert.ok(Object.values(state.states).every(s => s.data === undefined))
  } finally { state.dispose() }
})
for (const boundary of ['hide', 'dispose', 'revoke']) test('等待响应时' + boundary + '不能恢复旧数据', async () => {
  const releases = [], h = harness({ request: req => new Promise(resolve => releases.push(() => resolve(fixtures()[req.url.split('/').at(-1)]))) }), state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try {
    const pending = state.show(); await tick(); assert.equal(releases.length, 7)
    if (boundary === 'revoke') { h.grants.clear(); await h.refresh() } else state[boundary]()
    releases.forEach(release => release()); await pending; await tick(); assert.ok(Object.values(state.states).every(s => s.data === undefined))
  } finally { state.dispose() }
})
test('旧刷新迟到不覆盖新一轮，隐藏后回页重新读取', async () => {
  const releases = []; let old = true
  const h = harness({ request: req => old ? new Promise(resolve => releases.push(() => resolve(fixtures()[req.url.split('/').at(-1)]))) : { ...fixtures()[req.url.split('/').at(-1)], totalContractAmount: '123.45' } }), state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try { const pending = state.show(); await tick(); state.hide(); old = false; await state.show(); releases.forEach(release => release()); await pending; assert.equal(state.states.summary.data.totalContractAmount, '123.45') } finally { state.dispose() }
})

test('HTTP会话失效仅清普通session时，也立即清空其他成功分区', async () => {
  let release
  const h = harness({ request: req => req.url.endsWith('receipt-trend') ? new Promise(resolve => { release = () => resolve(fixtures()['receipt-trend']) }) : fixtures()[req.url.split('/').at(-1)] })
  const state = h.load('pages/dashboard/useDashboard.ts').useDashboard()
  try {
    const pending = state.show(); await tick(); assert.ok(state.states.summary.data)
    h.load('platform/session.ts').clearSession(); release(); await pending
    assert.equal(state.allowed.value, false); assert.ok(Object.values(state.states).every(s => s.data === undefined))
  } finally { state.dispose() }
})
test('格式保留金额小数和负数；几何缺值与中文标签不伪造', () => {
  const h = harness(), p = h.load('pages/dashboard/dashboardPresentation.ts')
  assert.equal(p.displayMoney('9999999999999999.99'), '¥9,999,999,999,999,999.99'); assert.equal(p.displayMoney('-20.25'), '-¥20.25')
  assert.equal(p.displayMoney(null), '—'); assert.equal(p.displayMoney('bad'), '—')
  assert.equal(p.displayMoney(0.0000001), '¥0.0000001'); assert.equal(p.displayMoney('1.23456789e3'), '¥1,234.56789')
  assert.equal(p.displayProfitRate(0.0000001), '0.00001%'); assert.deepEqual(p.barGeometry(0.0000001, 0, 0.000001), { left: '0%', width: '10%' })
  assert.equal(p.displayProfitRate('0.4583'), '45.83%'); assert.equal(p.displayProfitRate('-0.12'), '-12%'); assert.equal(p.displayProfitRate(null), '—')
  assert.equal(p.costLabel('freight'), '运费'); assert.equal(p.costLabel('manufacturing'), '制造费用'); assert.equal(p.costLabel('social_insurance'), '五险一金'); assert.equal(p.costLabel('手工费用'), '手工费用')
  assert.equal(p.sourceLabel('process_initial_labor'), '工序初始工费'); assert.equal(p.sourceLabel('process_dispatch_labor'), '工序追加工费')
  assert.equal(p.warningReason('available_stock_near_safe_stock'), '可用库存接近安全库存')
  assert.equal(p.statusLabel('producing'), '生产中'); assert.equal(p.statusLabel('toString'), '状态待核对')
  assert.deepEqual(p.barGeometry('95', -5, 95), { left: '5%', width: '95%' })
  assert.deepEqual(p.barGeometry('-5', -5, 95), { left: '0%', width: '5%' })
  assert.deepEqual(p.barGeometry('-5', -5, 0), { left: '0%', width: '100%' })
  assert.deepEqual(p.barGeometry(null, 0, 10), { left: '0%', width: '0%' })
})
test('真实页面渲染最新三条验收进度及其他区域，刷新撤权不留金额/图形', async () => {
  const data = fixtures()
  data['project-rank'].rankList = [
    { ...project(), projectId: '2087123349853548572', projectName: '较早的高进度项目', progressPercent: '100' },
    { ...project(), projectId: '2087123349853548575', projectName: '最新项目' },
    { ...project(), projectId: '2087123349853548573', projectName: '第三新项目' },
    { ...project(), projectId: '2087123349853548574', projectName: '第二新项目' }
  ]
  const h = harness({ request: req => data[req.url.split('/').at(-1)] }, true), mounted = mount(h.load('pages/dashboard/index.vue').default)
  try {
    await h.callbacks.show(); await tick()
    const rankCards = find(mounted.host, n => n.props.class === 'record').map(text)
    assert.equal(rankCards.length, 3)
    assert.ok(rankCards[0].includes('最新项目') && rankCards[1].includes('第二新项目') && rankCards[2].includes('第三新项目'))
    assert.match(text(mounted.host), /五险一金/)
    find(mounted.host, n => n.type === 'button' && text(n) === '业务来源')[0].props.onClick()
    await tick(); const content = text(mounted.host)
    for (const value of ['9,999,999,999,999,999.99', '-12%', '生产中', '62.25%', '2026-10-01', '联轴器', 'M30', '安全库存', '当前库存', '可用库存', '低于安全库存', '4 天', '24', '按业务来源', '制造费用分摊', '-¥25.00', '右端为零，左侧为负值']) assert.ok(content.includes(value), `页面缺${value}`)
    assert.doesNotMatch(content, /已记录工时|工时 2.5/)
    assert.doesNotMatch(content, /9007199254740993|freight|social_insurance/)
    assert.ok(find(mounted.host, n => n.props['data-chart'] === 'bars').length >= 3)
    h.grants.clear(); await h.refresh(); await tick(); assert.doesNotMatch(text(mounted.host), /9,999,999|联轴器/); assert.match(text(mounted.host), /查看权限/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})
test('真实页面分区失败显示错误按钮并只重试该区', async () => {
  let bad = true
  const h = harness({ request: req => { const key = req.url.split('/').at(-1); if (key === 'cost-structure' && bad) throw new Error('经营驾驶舱成本构成：SQLException 表结构错误\nstack'); return fixtures()[key] } }, true), mounted = mount(h.load('pages/dashboard/index.vue').default)
  try {
    await h.callbacks.show(); await tick(); assert.match(text(mounted.host), /成本构成.*失败/); assert.doesNotMatch(text(mounted.host), /全部.*就绪|SQL|Exception|stack|表结构/)
    const retry = find(mounted.host, n => n.props['data-retry'] === 'cost')[0]; assert.ok(retry); bad = false; await retry.props.onClick(); await tick()
    assert.equal(h.requests.length, 8); assert.match(text(mounted.host), /运费/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})
