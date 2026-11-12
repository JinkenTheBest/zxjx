import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { compileScript, parse } from '@vue/compiler-sfc'

const root = resolve(import.meta.dirname, '../src')
function loader(mocks = {}, inlineTemplate = false) {
  const cache = new Map()
  const load = path => {
    const file = resolve(root, path)
    if (cache.has(file)) return cache.get(file)
    assert.ok(existsSync(file), `报表迁移尚未实现：${path}`)
    let source = readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: 'ph2-067-report', inlineTemplate, templateOptions: { compilerOptions: { isCustomElement: tag => ['view', 'text', 'scroll-view', 'input'].includes(tag) } } }).content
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
const definitions = [{ id: '9007199254740993', reportCode: 'cost_structure', reportName: '成本结构', defaultFlag: true }, { id: '2', reportCode: 'profit_rank', reportName: '项目利润' }]
const result = (name = '成本结构', amount = '120.00') => ({ reportCode: 'cost_structure', reportName: name, columns: [{ fieldCode: 'amount', title: '金额' }], rows: [{ amount }], total: 1, summaryCards: [{ title: '成本总额', value: amount, unit: '元' }] })
const makeNode = (type, text = '') => ({ type, text, props: {}, children: [], parent: null, tagName: type.toUpperCase(), addEventListener() {}, removeEventListener() {} })
function mount(component, props = {}) {
  const renderer = vue.createRenderer({ createElement: type => makeNode(type), createText: value => makeNode('#text', value), createComment: value => makeNode('#comment', value), insert(node, parent, anchor) { node.parent = parent; const at = parent.children.indexOf(anchor); parent.children.splice(at < 0 ? parent.children.length : at, 0, node) }, remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1) }, setText(node, value) { node.text = value }, setElementText(node, value) { node.text = value; node.children = [] }, patchProp(node, key, old, value) { node.props[key] = value }, parentNode: node => node.parent, nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1] || null })
  const host = makeNode('root'), app = renderer.createApp(component, props); app.mount(host); return { host, app }
}
const allText = node => (node.text || '') + (node.children || []).map(allText).join('')
const nodes = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap(child => nodes(child, predicate))]
const tick = async () => { for (let i = 0; i < 12; i++) await Promise.resolve(); await vue.nextTick() }
function harness(options = {}) {
  const requests = [], exports = [], callbacks = {}, storage = new Map()
  globalThis.uni = { getStorageSync: key => storage.get(key), setStorageSync: (key, value) => storage.set(key, value), removeStorageSync: key => storage.delete(key) }
  const authState = vue.reactive({ menus: options.noMenu ? [] : [{ component: 'project/report/index', visible: true }], token: 'token', ready: true, permissions: ['project:report:export'] })
  const mocks = { '@/platform/request': { request: async req => { requests.push(req); return options.request ? options.request(req) : req.url.endsWith('/def/page') ? { list: definitions, total: 2 } : result() } }, '@/platform/pageAccess': { requireSession: async () => true }, '@/stores/auth': { authState }, '@/domain/businessMenuCatalog': { canAccessProjectReports: menus => menus.some(menu => menu.component === 'project/report/index' && menu.visible !== false) }, '@/platform/reportExport': { exportProjectReport: async (...args) => { exports.push(args); if (options.exporter) await options.exporter(...args) } }, '@dcloudio/uni-app': { onShow: cb => { callbacks.show = cb }, onHide: cb => { callbacks.hide = cb }, onUnload: cb => { callbacks.unload = cb } } }
  for (const name of ['PageHeader', 'BusinessPicker', 'BusinessDatePicker', 'BusinessState']) mocks[`@/components/${name}.vue`] = { default: { props: ['title', 'description'], setup: props => () => vue.h('aside', `${props.title || ''} ${props.description || ''}`) } }
  const load = loader(mocks), permission = load('platform/permissions.ts'); permission.savePermissions(['project:report:export'])
  return { load, authState, requests, exports, callbacks, permission }
}

test('13目录只匹配服务定义，别名保留原code，旧工时字段不冒充数量', () => {
  const catalog = loader()('domain/reportCatalog.ts')
  assert.equal(catalog.REPORT_CATALOG.length, 13)
  const list = catalog.visibleReports([{ id: '9007199254740993', reportCode: 'project_status' }, { id: '2', reportCode: 'not-visible' }, { id: '3', reportCode: 'work_hours' }])
  assert.deepEqual(list.map(item => item.reportCode), ['project_status', 'work_hours'])
  assert.equal(list[0].id, '9007199254740993'); assert.equal(list[1].name, '报工统计')
  assert.equal(list[1].fields.some(field => field.value === 'work_hours'), false)
})
test('同一个条件构造器保留0、区间、多排序与截止日期；分组去重', () => {
  const { buildReportQuery } = loader()('domain/reportQuery.ts')
  assert.deepEqual(buildReportQuery({ reportCode: 'material', filters: [{ fieldCode: 'quantity', operator: 'between', value: ['0', '3.50000001'] }, { fieldCode: 'amount', operator: 'ge', value: 0 }], groupBy: ['dimension', 'dimension'], sorts: [{ fieldCode: 'amount', order: 'desc' }], asOfDate: '2026-10-29' }), { reportCode: 'material', filters: [{ fieldCode: 'quantity', operator: 'between', value: ['0', '3.50000001'] }, { fieldCode: 'amount', operator: 'ge', value: 0 }], groupBy: ['dimension'], sorts: [{ fieldCode: 'amount', order: 'desc' }], asOfDate: '2026-10-29' })
})
test('既有通用项目计数字段仍接受默认排序，不随目录精简遗漏', () => {
  const { buildReportQuery } = loader()('domain/reportQuery.ts')
  assert.deepEqual(buildReportQuery({ reportCode: 'project_status', sorts: [{ fieldCode: 'project_count', order: 'desc' }] }).sorts, [{ fieldCode: 'project_count', order: 'desc' }])
})
test('非法字段、区间、旧工时和无效日期拒绝发请求', () => {
  const { buildReportQuery } = loader()('domain/reportQuery.ts')
  for (const query of [{ reportCode: '' }, { reportCode: 'material', filters: [{ fieldCode: 'x', operator: 'eq', value: '1' }] }, { reportCode: 'material', filters: [{ fieldCode: 'amount', operator: 'between', value: ['1'] }] }, { reportCode: 'work_hours', sorts: [{ fieldCode: 'work_hours', order: 'asc' }] }, { reportCode: 'monthly_cutoff', asOfDate: '2026-02-30' }]) assert.throws(() => buildReportQuery(query), /报表/)
})
test('API沿真实定义和POST query，不添加aiAnalyze或转数值ID', async () => {
  const h = harness(), api = h.load('api/report.ts')
  const defs = await api.getReportDefinitions(2); assert.equal(defs.list[0].id, '9007199254740993')
  const query = { reportCode: 'material', filters: [], groupBy: [], sorts: [] }; await api.queryProjectReport(query)
  assert.deepEqual(h.requests[0].query, { pageNo: 2, pageSize: 100 }); assert.equal(h.requests[1].method, 'POST'); assert.deepEqual(h.requests[1].data, query)
})
test('没有服务器报表菜单时直链不查询定义/报表', async () => {
  const h = harness({ noMenu: true }), state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} })
  h.callbacks.show(); await tick(); assert.equal(h.requests.length, 0); assert.equal(state.allowed.value, false); assert.match(state.error.value, /权限/); h.callbacks.unload()
})
test('页面读取目录并选默认报表，导出保留当前相同条件', async () => {
  const h = harness(), state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} })
  h.callbacks.show(); await tick(); assert.equal(state.selectedCode.value, 'cost_structure'); assert.equal(state.result.value.rows[0].amount, '120.00')
  state.filters.value = [{ fieldCode: 'amount', operator: 'ge', value: '12.34' }]; await state.runQuery(); await state.exportReport()
  assert.deepEqual(h.exports[0][0], h.requests.at(-1).data); assert.equal(h.exports[0][2](), true)
  h.callbacks.unload(); assert.equal(h.exports[0][2](), false)
})
test('换报表时旧查询晚返回不覆盖当前结果', async () => {
  let finish
  const h = harness({ request: req => req.url.endsWith('/def/page') ? { list: definitions, total: 2 } : req.data.reportCode === 'cost_structure' ? new Promise(resolve => { finish = resolve }) : result('新利润', '88.00') })
  const state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick(); await state.selectReport('profit_rank'); finish(result('旧成本', '999.00')); await tick()
  assert.equal(state.result.value.reportName, '新利润'); assert.equal(state.result.value.rows[0].amount, '88.00'); h.callbacks.unload()
})
test('普通权限存储撤销export不导出；服务器菜单撤销清空已载金额', async () => {
  const h = harness(), state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick()
  h.authState.permissions = []; h.permission.savePermissions([]); await tick(); await state.exportReport(); assert.equal(h.exports.length, 0); assert.match(state.exportError.value, /权限/)
  h.authState.menus = []; await tick(); assert.equal(state.result.value, undefined); assert.equal(state.definitions.value.length, 0); h.callbacks.unload()
})
test('离页等待请求后不显示旧值，回页重新加载', async () => {
  let finish, count = 0
  const h = harness({ request: req => req.url.endsWith('/def/page') ? { list: definitions, total: 2 } : ++count === 1 ? new Promise(resolve => { finish = resolve }) : result('回页新数据') })
  const state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick(); h.callbacks.hide(); finish(result('离页旧值')); await tick(); assert.equal(state.result.value, undefined)
  h.callbacks.show(); await tick(); assert.equal(state.result.value.reportName, '回页新数据'); h.callbacks.unload()
})
test('目录页分页完整加载而非只取前100条', async () => {
  const h = harness({ request: req => req.url.endsWith('/def/page') ? { list: req.query.pageNo === 1 ? Array.from({ length: 100 }, (_, id) => ({ id: String(id), reportCode: 'unlisted-' + id })) : definitions, total: 102 } : result() })
  const state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick(); assert.equal(state.definitions.value.length, 102); assert.equal(state.selectedCode.value, 'cost_structure'); h.callbacks.unload()
})
test('会话替换立即清除旧目录与结果，不能沿用上一账号的金额', async () => {
  const h = harness(), state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick()
  h.authState.token = 'another-account-token'; await tick()
  assert.equal(state.result.value, undefined); assert.equal(state.definitions.value.length, 0); assert.match(state.error.value, /会话.*变更/); h.callbacks.unload()
})
test('新筛选校验失败会使先前未完成的查询失效', async () => {
  let finish
  const h = harness({ request: req => req.url.endsWith('/def/page') ? { list: definitions, total: 2 } : new Promise(resolve => { finish = resolve }) })
  const state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} }); h.callbacks.show(); await tick()
  state.filters.value = [{ fieldCode: 'amount', operator: 'between', value: ['1'] }]; await state.runQuery(); finish(result('过期条件结果')); await tick()
  assert.equal(state.result.value, undefined); assert.match(state.error.value, /区间/); assert.equal(state.loading.value, false); h.callbacks.unload()
})
test('目录及查询失败显示中文节点，不以零值或旧结果伪装成功', async () => {
  const h = harness({ request: () => { throw new Error('java.lang.IllegalStateException: sensitive stack') } }), state = h.load('pages/reports/index.vue').default.setup({}, { expose() {} })
  h.callbacks.show(); await tick(); assert.equal(state.result.value, undefined); assert.match(state.error.value, /报表目录读取/); assert.doesNotMatch(state.error.value, /java|stack/); assert.equal(state.definitionsLoading.value, false); h.callbacks.unload()
})
test('真实筛选组件输入/区间/分组/排序均通过模型事件更新，不修改传入对象', async () => {
  const picker = { props: ['modelValue', 'options', 'title'], emits: ['update:modelValue'], setup: (props, { emit }) => () => vue.h('picker', { title: props.title, options: props.options, onPick: value => emit('update:modelValue', value) }) }
  const load = loader({ '@/components/BusinessPicker.vue': { default: picker }, '@/components/BusinessDatePicker.vue': { default: { setup: () => () => vue.h('date-picker') } } }, true)
  const component = load('pages/reports/ReportCriteria.vue').default, report = load('domain/reportCatalog.ts').REPORT_CATALOG.find(item => item.code === 'material')
  const state = vue.reactive({ filters: [], groupBy: [], sorts: [], asOfDate: '' })
  const mounted = mount({ setup: () => () => vue.h(component, { report, ...state, 'onUpdate:filters': value => { state.filters = value }, 'onUpdate:groupBy': value => { state.groupBy = value }, 'onUpdate:sorts': value => { state.sorts = value } }) })
  try {
    const original = state.filters
    nodes(mounted.host, node => node.type === 'input')[0].props.onInput({ detail: { value: '项目甲' } }); await tick()
    assert.equal(original.length, 0); assert.deepEqual([...state.filters], [{ fieldCode: 'project_code', operator: 'contains', value: '项目甲' }])
    nodes(mounted.host, node => node.type === 'button' && allText(node).includes('展开高级'))[0].props.onClick(); await tick()
    nodes(mounted.host, node => node.type === 'button' && allText(node).includes('添加筛选'))[0].props.onClick(); await tick()
    nodes(mounted.host, node => node.type === 'picker' && node.props.title === '选择筛选字段')[1].props.onPick('quantity'); await tick()
    nodes(mounted.host, node => node.type === 'picker' && node.props.title === '选择运算符')[1].props.onPick('between'); await tick()
    const range = nodes(mounted.host, node => node.type === 'input' && ['起始值', '结束值'].includes(node.props.placeholder))
    range[0].props.onInput({ detail: { value: '0' } }); await tick(); range[1].props.onInput({ detail: { value: '3.50000001' } }); await tick()
    assert.deepEqual([...state.filters[1].value], ['0', '3.50000001'])
    nodes(mounted.host, node => node.type === 'button' && allText(node).trim() === '项目名称')[0].props.onClick(); await tick(); assert.deepEqual([...state.groupBy], ['project_name'])
    nodes(mounted.host, node => node.type === 'button' && allText(node).includes('添加排序'))[0].props.onClick(); await tick()
    nodes(mounted.host, node => node.type === 'picker' && node.props.title === '选择排序字段')[0].props.onPick('amount'); await tick()
    nodes(mounted.host, node => node.type === 'picker' && node.props.title === '选择排序方向')[0].props.onPick('desc'); await tick(); assert.deepEqual([...state.sorts], [{ fieldCode: 'amount', order: 'desc' }])
  } finally { mounted.app.unmount() }
})
test('真实结果组件保留动态分区/列/长名称与精确金额，明确旧工时列移除', async () => {
  const report = { ...result(), sections: [{ sectionCode: 'one', title: '按项目', total: 1, totalUnit: '项', columns: [{ fieldCode: 'project_name', title: '项目' }, { fieldCode: 'amount', title: '金额' }, { fieldCode: 'work_hours', title: '工时' }, { fieldCode: 'custom_value', title: '业务补充' }], rows: [{ project_name: '很长的项目中文名称'.repeat(5), amount: '3.703703670000', work_hours: '999', custom_value: '保留未知业务列' }] }] }
  const component = loader({}, true)('pages/reports/ReportResult.vue').default, mounted = mount(component, { result: report })
  try { const content = allText(mounted.host); assert.match(content, /按项目/); assert.match(content, /3.703703670000/); assert.match(content, /保留未知业务列/); assert.doesNotMatch(content, /999|工时/); assert.match(content, /很长的项目中文名称/) } finally { mounted.app.unmount() }
})
test('真实图表保留负利润及精确数值，不把缺数或另一个维度合并', () => {
  const component = loader({}, true)('pages/reports/ReportChart.vue').default
  const report = { ...result(), reportCode: 'profit_rank', sections: [{ sectionCode: 'project', columns: [{ fieldCode: 'project_name' }, { fieldCode: 'profit_amount' }], rows: [{ dimension: '项目', project_name: '亏损项目', profit_amount: '-100.01' }, { dimension: '项目', project_name: '盈利项目', profit_amount: '300.00' }] }] }
  const mounted = mount(component, { result: report })
  try { assert.match(allText(mounted.host), /-100.01/); assert.equal(nodes(mounted.host, node => node.props['data-negative'] === true).length, 1) } finally { mounted.app.unmount() }
  const missing = mount(component, { result: { ...report, sections: [{ ...report.sections[0], rows: [{ dimension: '项目', project_name: '缺数据', profit_amount: null }] }] } })
  try { assert.match(allText(missing.host), /数据.*不足|数据.*不完整/); assert.equal(nodes(missing.host, node => node.props['data-point']).length, 0) } finally { missing.app.unmount() }
})
test('实际报表来源与分组项保持中文，成本自定义文本和口径说明不丢失', () => {
  const component = loader({}, true)('pages/reports/ReportResult.vue').default
  const report = { ...result(), description: '成本类型与来源两种口径不能相加', columns: [{ fieldCode: 'source_type', title: '业务来源' }, { fieldCode: 'item_name', title: '业务项目' }, { fieldCode: 'cost_type', title: '成本类型' }], rows: [{ dimension: '来源类型', source_type: 'freight_allocation', item_name: 'project_purchase_inbound', cost_type: '用户自定成本' }] }
  const mounted = mount(component, { result: report })
  try { const text = allText(mounted.host); assert.match(text, /运费分配/); assert.match(text, /采购入库/); assert.match(text, /用户自定成本/); assert.match(text, /两种口径不能相加/); assert.doesNotMatch(text, /freight_allocation|project_purchase_inbound/) } finally { mounted.app.unmount() }
})
