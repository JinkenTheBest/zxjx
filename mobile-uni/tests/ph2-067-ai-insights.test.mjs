import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse, registerTS } from '@vue/compiler-sfc'

registerTS(() => ts)
const root = resolve(import.meta.dirname, '../src'), RUN = '9007199254740993'
function loader(mocks, inline = false) {
  const cache = new Map()
  const load = path => {
    const file = resolve(root, path)
    if (cache.has(file)) return cache.get(file)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source, { filename: file }).descriptor, { fs: { fileExists: existsSync, readFile: path => readFileSync(path, 'utf8') }, id: 'ph2-067-ai', inlineTemplate: inline, templateOptions: { compilerOptions: { isCustomElement: tag => ['view', 'text', 'scroll-view'].includes(tag) } } }).content
    const exports = {}; cache.set(file, exports)
    const require = name => name in mocks ? mocks[name] : name === 'vue' ? vue : name.startsWith('@/') ? load(name.slice(2) + (name.endsWith('.vue') ? '' : '.ts')) : name.startsWith('.') ? load(resolve(dirname(file), name) + (name.endsWith('.vue') ? '' : '.ts')) : (() => { throw new Error('未提供测试依赖：' + name) })()
    new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, require)
    return exports
  }
  return load
}
const snapshot = (runId = RUN) => ({ runId, status: 'partial', generatedAt: '2026-10-29 13:00:00', scopeLabel: '当前公司', ruleVersions: { 'cost-risk': 'v2' }, sections: [{ key: 'cost-risk', status: 'success', summary: '成本需要关注', metrics: [{ label: 'totalCostAmount', value: '123456789123456.78' }], findings: [{ id: 'profit_rank:0', title: 'REVIEW_COST', detail: '核对实际领用', level: 'high', sourceCount: 1 }], sourceCount: 1 }] })
const source = (id, findingId = 'profit_rank:0', runId = RUN) => ({ id: `${runId}:${findingId}:${id}`, findingId, sourceType: 'material', sourceNo: 'LL-001', projectName: '测试项目', label: '领用金额', value: '123.4500', capturedAt: '2026-10-29 13:00:00' })
function harness(options = {}, inline = false) {
  const storage = new Map(), permissions = new Set(options.permissions ?? ['project:ai:query']), requests = [], callbacks = {}
  globalThis.uni = { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key) }
  const mocks = {
    '@/platform/request': { request: async req => { requests.push(req); return options.request ? options.request(req) : req.url.endsWith('/latest') ? snapshot() : { list: [source('0', req.query.findingId)], total: 1 } } },
    '@/api/auth': { getPermissionInfo: async () => ({ permissions: [...permissions], menus: [] }) },
    '@/platform/pageAccess': { requireSession: async () => true },
    '@dcloudio/uni-app': Object.fromEntries(['Show', 'Hide', 'Unload'].map(event => ['on' + event, cb => { callbacks[event.toLowerCase()] = cb }]))
  }
  for (const name of ['PageHeader', 'BusinessState']) mocks[`@/components/${name}.vue`] = { default: { props: ['title', 'description'], setup: props => () => vue.h('aside', props.title + ' ' + (props.description || '')) } }
  const load = loader(mocks, inline)
  load('platform/session.ts').saveSession({ accessToken: 'test', tenantId: '166' })
  load('platform/permissions.ts').savePermissions([...permissions])
  const auth = load('stores/auth.ts')
  const revoke = async () => { permissions.clear(); await auth.refreshAuth(); await tick() }
  return { load, requests, callbacks, permissions, auth, revoke, storage }
}
const tick = async () => { for (let i = 0; i < 12; i++) await Promise.resolve(); await vue.nextTick() }
const text = node => (node.text || '') + (node.children || []).map(text).join('')
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap(child => find(child, predicate))]
function mount(component, props = {}) {
  const make = (type, text = '') => ({ type, text, props: {}, children: [], parent: null, tagName: type.toUpperCase(), addEventListener() {}, removeEventListener() {} })
  const renderer = vue.createRenderer({ createElement: type => make(type), createText: value => make('#text', value), createComment: value => make('#comment', value), insert(node, parent, anchor = null) { if (node.parent) this.remove(node); node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) }, remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null }, setText(node, value) { node.text = value }, setElementText(node, value) { node.text = value; node.children = [] }, patchProp(node, key, old, value) { node.props[key] = value }, parentNode: node => node.parent, nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null })
  const host = make('root'), app = renderer.createApp(component, props); app.mount(host); return { host, app }
}

test('AI API只读两个端点，精确运行ID与finding绑定分页，不暴露生成接口', async () => {
  const h = harness(), api = h.load('api/aiDashboard.ts').AiDashboardApi
  await api.latest(); await api.sources({ runId: RUN, sectionKey: 'cost-risk', findingId: 'profit_rank:0', pageNo: 2, pageSize: 10 })
  assert.deepEqual(h.requests.map(item => item.url), ['/project/ai/dashboard/latest', '/project/ai/dashboard/source/page'])
  assert.equal(h.requests[1].query.runId, RUN); assert.equal(h.requests[1].query.findingId, 'profit_rank:0'); assert.equal(h.requests[1].query.pageNo, 2)
  assert.equal(api.refresh, undefined)
  await assert.rejects(() => api.sources({ runId: 9007199254740992, sectionKey: 'cost-risk', findingId: 'x', pageNo: 1, pageSize: 10 }), /依据.*标识/)
  assert.equal(h.requests.length, 2)
})
test('无查询权限零请求；真实auth刷新撤权立即清已加载结论，再授权重新读取', async () => {
  const h = harness(), state = h.load('pages/ai-insights/useAiInsights.ts').useAiInsights()
  await state.activate(); assert.equal(state.dashboard.value.runId, RUN)
  await h.revoke(); assert.equal(state.dashboard.value, undefined); assert.equal(state.allowed.value, false)
  await state.load(); assert.equal(h.requests.length, 1)
  h.permissions.add('project:ai:query'); await h.auth.refreshAuth(); await tick(); await state.activate()
  assert.equal(state.dashboard.value.runId, RUN); state.dispose()
})
test('首次进入没有AI查看权限时不请求快照或来源', async () => {
  const h = harness({ permissions: [] }), mod = h.load('pages/ai-insights/useAiInsights.ts'), page = mod.useAiInsights(), evidence = mod.useAiEvidence(() => ({ runId: RUN, sectionKey: 'cost-risk', findingId: 'profit_rank:0' }))
  await page.activate(); await evidence.toggle(); assert.equal(h.requests.length, 0); assert.equal(page.allowed.value, false)
  evidence.dispose(); page.dispose()
})
for (const leave of ['hide', 'revoke', 'dispose']) test(`快照晚响应不能越过${leave}恢复数据`, async () => {
  let release
  const h = harness({ request: () => new Promise(resolve => { release = resolve }) }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiInsights()
  const pending = state.activate(); await tick()
  if (leave === 'hide') state.deactivate(); else if (leave === 'revoke') await h.revoke(); else state.dispose()
  release(snapshot()); await pending; assert.equal(state.dashboard.value, undefined); state.dispose()
})
test('读取失败不显示旧结论或底层堆栈，空结果与失败有区分', async () => {
  let outcome = snapshot()
  const h = harness({ request: async () => { if (outcome instanceof Error) throw outcome; return outcome } }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiInsights()
  await state.activate(); outcome = new Error('SQL StackTrace secret'); await state.load()
  assert.equal(state.dashboard.value, undefined); assert.match(state.error.value, /分析.*失败/); assert.doesNotMatch(state.error.value, /SQL|secret/)
  outcome = null; await state.load(); assert.equal(state.error.value, ''); assert.equal(state.dashboard.value, undefined); state.dispose()
})
test('依据按需分页，失败重试同一页且不重复追加，重复点击只有一请求', async () => {
  let fail = true, release
  const h = harness({ request: req => req.query.pageNo === 1 ? { list: [source('a')], total: 2 } : fail ? Promise.reject(new Error('底层')) : new Promise(resolve => { release = resolve }) })
  const key = { runId: RUN, sectionKey: 'cost-risk', findingId: 'profit_rank:0' }, state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => key)
  assert.equal(h.requests.length, 0); await state.toggle(); assert.equal(state.rows.value.length, 1)
  await state.load(); assert.equal(state.rows.value.length, 1); assert.match(state.error.value, /依据.*失败/)
  fail = false; const pending = state.load(); await state.load(); release({ list: [source('b')], total: 2 }); await pending
  assert.deepEqual(h.requests.map(req => req.query.pageNo), [1, 2, 2]); assert.equal(state.rows.value.length, 2); state.dispose()
})
test('切换快照和证据标识清空原页，并隔离旧请求', async () => {
  let release
  const key = vue.reactive({ runId: RUN, sectionKey: 'cost-risk', findingId: 'cost-risk:summary' })
  const h = harness({ request: () => new Promise(resolve => { release = resolve }) }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => key)
  const pending = state.toggle(); await tick(); key.runId = '9007199254740994'; await tick()
  release({ list: [source('old')], total: 1 }); await pending; assert.equal(state.rows.value.length, 0); assert.equal(state.expanded.value, false); state.dispose()
})
test('已展开依据在真实auth清除时撤去金额且迟到结果不可恢复', async () => {
  const h = harness(), state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => ({ runId: RUN, sectionKey: 'cost-risk', findingId: 'cost-risk:summary' }))
  await state.toggle(); assert.equal(state.rows.value[0].value, '123.4500'); h.auth.clearAuthState(); await tick()
  assert.equal(state.rows.value.length, 0); await state.load(); assert.equal(h.requests.length, 1); state.dispose()
})
for (const leave of ['revoke', 'dispose']) test(`依据晚响应不能越过${leave}恢复数据`, async () => {
  let release
  const h = harness({ request: () => new Promise(resolve => { release = resolve }) }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => ({ runId: RUN, sectionKey: 'cost-risk', findingId: 'profit_rank:0' }))
  const pending = state.toggle(); await tick(); if (leave === 'revoke') await h.revoke(); else state.dispose()
  release({ list: [source('0')], total: 1 }); await pending; assert.equal(state.rows.value.length, 0); state.dispose()
})
for (const result of [{ list: null, total: 0 }, { list: [], total: -1 }, { list: [null], total: 1 }]) test('依据成功响应结构无效不能假装空页：' + JSON.stringify(result), async () => {
  const h = harness({ request: async () => result }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => ({ runId: RUN, sectionKey: 'cost-risk', findingId: 'cost-risk:summary' }))
  await state.toggle(); assert.equal(state.rows.value.length, 0); assert.ok(state.error.value); state.dispose()
})
test('中文展示保留金额精度，隐藏标识，规则版本可读，未知状态不伪装成功', () => {
  const h = harness(), p = h.load('pages/ai-insights/insightPresentation.ts')
  const metrics = p.visibleMetrics([{ label: 'totalCostAmount', value: '123456789123456.78' }, { label: 'projectId', value: RUN }, { label: 'approvalStatus', value: 'approved' }])
  assert.deepEqual(metrics.map(item => item.value), ['123456789123456.78', '已通过']); assert.equal(metrics[0].label, '累计成本')
  assert.match(p.ruleVersionText({ 'cost-risk': 'v2' }), /成本风险.*v2/)
  assert.equal(p.visibleMetrics([{ label: 'costType', value: 'freight' }])[0].value, '运费')
  assert.equal(p.sourceNumber({ sourceNo: RUN }), ''); assert.equal(p.sourceNumber({ sourceNo: 'JH-0b1fb385-3e33-4af3-bfd1-fa32fa5326c5' }), ''); assert.equal(p.sourceNumber({ sourceNo: 'LL-001' }), 'LL-001')
  assert.equal(p.statusLabel('alien'), '状态待核对'); assert.doesNotMatch(p.analysisMessage('java.lang.Exception\nat X'), /Exception|at X/)
})
test('真实SFC呈现五分区与规则，刷新及依据按钮可用，撤权后不残留', async () => {
  const h = harness({}, true), mounted = mount(h.load('pages/ai-insights/index.vue').default)
  try {
    await h.callbacks.show(); await tick()
    for (const title of ['项目经营摘要', '成本风险提醒', '库存预警分析', '费用异常提示', '管理建议']) assert.match(text(mounted.host), new RegExp(title))
    assert.match(text(mounted.host), /当前公司|v2/); assert.match(text(mounted.host), /123456789123456\.78/); assert.doesNotMatch(text(mounted.host), new RegExp(RUN))
    await find(mounted.host, node => node.props['data-action'] === 'refresh')[0].props.onClick(); await tick(); assert.equal(h.requests.filter(req => req.url.endsWith('/latest')).length, 2)
    const evidence = find(mounted.host, node => node.props['data-action'] === 'evidence-toggle')[0]; assert.ok(evidence)
    await evidence.props.onClick(); await tick(); assert.match(text(mounted.host), /LL-001|测试项目/)
    await h.revoke(); assert.doesNotMatch(text(mounted.host), /123456789123456|测试项目/); assert.match(text(mounted.host), /权限/)
  } finally { h.callbacks.unload(); mounted.app.unmount() }
})

for (const row of [source('0', 'cost_structure:1'), source('0', 'profit_rank:0', '9007199254740994')]) test('依据返回其他结论或快照时显性失败，不混入当前页：' + row.id, async () => {
  const h = harness({ request: async () => ({ list: [row], total: 1 }) }), state = h.load('pages/ai-insights/useAiInsights.ts').useAiEvidence(() => ({ runId: RUN, sectionKey: 'cost-risk', findingId: 'profit_rank:0' }))
  await state.toggle(); assert.equal(state.rows.value.length, 0); assert.ok(state.error.value); state.dispose()
})
