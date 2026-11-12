import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { renderToString } from 'vue/server-renderer'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const root = new URL('../../src/', import.meta.url)
function moduleFrom(file, bindings = {}) {
  const source = readFileSync(new URL(file, root), 'utf8')
  const stripped = source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(stripped, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
function page(file, api = {}, permissions = true) {
  const path = new URL(`views/project/customer/${file}.vue`, root)
  assert.ok(existsSync(path), `${file} customer page must exist`)
  const descriptor = compiler.parse(readFileSync(path, 'utf8')).descriptor
  const script = compiler.compileScript(descriptor, { id: file })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const source = script.content.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const pushes = [], events = [], mounted = []
  const bindings = { ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key) && key !== 'default')), _defineComponent: vue.defineComponent, ProjectCustomerApi: api,
    checkPermi: () => permissions, useRouter: () => ({ push: data => pushes.push(data) }), useRoute: () => ({ query: {} }),
    useMessage: () => ({ success() {} }), onMounted: fn => mounted.push(fn), watch: () => {},
    CustomerForm: {}, CustomerDetail: {}, ...moduleFrom('utils/numberDisplay.mjs'),
    ...moduleFrom('utils/dateDisplay.ts'), ...moduleFrom('views/project/customer/customerError.ts'),
    getProjectStatusLabel: s => s, getProjectTypeLabel: s => s }
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  const state = module.exports.default.setup({}, { expose() {}, emit: (...args) => events.push(args) })
  const rendered = { exports: {} }
  const renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(rendered, rendered.exports, () => vue)
  const render = async () => {
    const app = vue.createSSRApp({ setup: () => state, render: rendered.exports.render })
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    const components = ['Dialog', 'ContentWrap', 'Pagination', 'CustomerForm', 'CustomerDetail', 'ElDescriptions', 'ElDescriptionsItem', 'ElAlert', 'ElButton', 'ElForm', 'ElFormItem', 'ElInput', 'ElDatePicker']
    components.forEach(name => app.component(name, passthrough))
    app.component('ElTable', vue.defineComponent({ props: ['data', 'emptyText'], setup: props => () => vue.h('div', props.data.length ? '项目行' : props.emptyText) }))
    app.component('ElTableColumn', passthrough)
    app.directive('loading', {})
    app.directive('hasPermi', {})
    return renderToString(app)
  }
  return { state, pushes, events, mounted, template, render }
}
const empty = { id: '1', customerName: '空客户', customerDate: [2026, 9, 23], projectCount: 0, totalCostAmount: '0', profitAmount: '0' }
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }

test('create defaults local date, submits only two fields and preserves edited date', async () => {
  const calls = []
  const { state } = page('CustomerForm', { createCustomer: async data => { calls.push(data); return '1' } })
  await state.open()
  const now = new Date()
  assert.equal(state.form.customerDate, `${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,'0')}-${String(now.getDate()).padStart(2,'0')}`)
  state.form.customerName = ' 客户A '
  state.form.customerDate = '2026-01-01'
  await state.submitForm()
  assert.deepEqual(calls, [{ customerName: ' 客户A ', customerDate: '2026-01-01' }])
  assert.equal(state.visible.value, false)
})
test('duplicate and network failures preserve inputs with Chinese business node', async () => {
  for (const reason of ['客户名称已存在', 'Network Error']) {
    const { state } = page('CustomerForm', { createCustomer: async () => { throw new Error(reason) } })
    await state.open(); state.form.customerName = '客户A'; await state.submitForm()
    assert.equal(state.visible.value, true); assert.equal(state.form.customerName, '客户A')
    assert.match(state.error.value, /客户保存失败/); assert.doesNotMatch(state.error.value, /Network Error/)
    if (reason.includes('已存在')) assert.match(state.error.value, /已存在/)
  }
})
test('failed edit cannot save and old edit response cannot overwrite new customer', async () => {
  let saved = false
  const { state } = page('CustomerForm', { getCustomer: async () => { throw new Error('Network Error') }, updateCustomer: async () => { saved = true } })
  await state.open('1'); state.form.customerName = '客户'; await state.submitForm(); assert.equal(saved, false)
  const first = deferred()
  const newer = page('CustomerForm', { getCustomer: id => id === '1' ? first.promise : Promise.resolve({ ...empty, id: '2', customerName: '新客户' }) }).state
  const old = newer.open('1'); await newer.open('2'); first.resolve(empty); await old
  assert.equal(newer.form.customerName, '新客户'); assert.equal(newer.form.customerDate, '2026-09-23')
})
test('empty customer shows actual zeros, project pagination and long ID navigation stay exact', async () => {
  const calls = []
  const { state, pushes } = page('CustomerDetail', { getCustomer: async () => empty, getCustomerProjectPage: async q => { calls.push(q); return { list: [], total: 0 } } })
  await state.open('1'); assert.equal(state.detail.value.projectCount, 0); assert.equal(state.detail.value.profitAmount, '0')
  assert.deepEqual(state.projects.value, []); state.query.pageNo = 2; await state.loadProjects()
  assert.equal(calls.at(-1).pageNo, 2); assert.equal(calls.at(-1).customerId, '1')
  state.openProject('9223372036854775806')
  assert.deepEqual(pushes[0], { path: '/project/base', query: { projectId: '9223372036854775806' } })
})
test('detail errors never become zero summaries and stale requests cannot replace current customer', async () => {
  const { state } = page('CustomerDetail', { getCustomer: async () => { throw new Error('Network Error') }, getCustomerProjectPage: async () => ({list:[],total:0}) })
  await state.open('1'); assert.equal(state.detail.value, undefined); assert.match(state.error.value, /客户详情加载失败/)
  const first = deferred(), oldProjects = deferred()
  const newer = page('CustomerDetail', { getCustomer: id => id === '1' ? first.promise : Promise.resolve({ ...empty, id: '2' }), getCustomerProjectPage: q => q.customerId === '1' ? oldProjects.promise : Promise.resolve({list:[{id:'20'}],total:1}) }).state
  const old = newer.open('1'); await newer.open('2'); first.resolve(empty); oldProjects.resolve({list:[{id:'10'}],total:1}); await old
  assert.equal(newer.detail.value.id, '2'); assert.equal(newer.projects.value[0].id, '20')
})
test('list filters reset page; pagination retains name; query permission gates data', async () => {
  const calls = []
  const { state } = page('index', { getCustomerPage: async q => { calls.push(q); return {list:[empty],total:1} } })
  state.query.customerName = '客户'; state.query.pageNo = 3; await state.handleQuery()
  assert.equal(calls.at(-1).pageNo, 1); assert.equal(calls.at(-1).customerName, '客户')
  state.query.pageNo = 2; await state.getList(); assert.equal(calls.at(-1).pageNo, 2)
  const denied = page('index', { getCustomerPage: async () => { throw new Error('must not query') } }, false).state
  await denied.getList(); assert.match(denied.error.value, /权限/)
})

test('closing dialogs invalidates outstanding loads and save responses', async () => {
  const pending = deferred()
  const form = page('CustomerForm', { getCustomer: () => pending.promise }).state
  const loading = form.open('1'); form.close(); pending.resolve(empty); await loading
  assert.equal(form.visible.value, false); assert.equal(form.ready.value, false); assert.equal(form.form.customerName, '')
  const detailPending = deferred(), projectsPending = deferred()
  const detail = page('CustomerDetail', { getCustomer: () => detailPending.promise, getCustomerProjectPage: () => projectsPending.promise }).state
  const detailLoad = detail.open('1'); detail.close(); detailPending.resolve(empty); projectsPending.resolve({ list: [{id:'10'}], total: 1 }); await detailLoad
  assert.equal(detail.detail.value, undefined); assert.deepEqual(detail.projects.value, [])
  const saving = deferred()
  const saved = page('CustomerForm', { createCustomer: () => saving.promise })
  await saved.state.open(); saved.state.form.customerName = '甲'; const save = saved.state.submitForm()
  saved.state.close(); await saved.state.open(); saved.state.form.customerName = '乙'; saving.resolve('1'); await save
  assert.equal(saved.state.visible.value, true); assert.equal(saved.state.form.customerName, '乙'); assert.deepEqual(saved.events, [])
})

test('255-character customer name is preserved; missing fields cannot submit; edit keeps long ID', async () => {
  const calls = []
  const form = page('CustomerForm', { createCustomer: async p => { calls.push(p); return '1' } }).state
  await form.open(); await form.submitForm(); assert.equal(calls.length, 0)
  form.form.customerName = '客'.repeat(255); await form.submitForm(); assert.equal(calls[0].customerName.length, 255)
  const id = '9223372036854775806'
  const edit = page('CustomerForm', { getCustomer: async () => ({...empty,id}), updateCustomer: async p => {calls.push(p); return true} }).state
  await edit.open(id); await edit.submitForm(); assert.equal(calls.at(-1).id, id)
  assert.deepEqual(Object.keys(calls.at(-1)).sort(), ['customerDate','customerName','id'])
})

test('real compiled detail template renders empty customer metrics and does not render metrics on failure', async () => {
  const successful = page('CustomerDetail', { getCustomer: async () => empty, getCustomerProjectPage: async () => ({list:[],total:0}) })
  await successful.state.open('1'); const html = await successful.render()
  assert.match(html, /空客户/); assert.match(html, /订单数（项目数）/); assert.match(html, /<strong>0<\/strong>/); assert.match(html, /暂无项目/)
  const failed = page('CustomerDetail', { getCustomer: async () => {throw new Error('Network Error')}, getCustomerProjectPage: async () => {throw new Error('Network Error')} })
  await failed.state.open('1'); const errorHtml = await failed.render()
  assert.doesNotMatch(errorHtml, /<strong>0<\/strong>|暂无项目/)
})

test('customer view permission includes finance and denied view never fetches either resource', async () => {
  let calls = 0
  const denied = page('CustomerDetail', { getCustomer: async () => {calls++}, getCustomerProjectPage: async () => {calls++} }, false)
  await denied.state.open('1'); assert.equal(calls, 0); assert.match(denied.state.error.value, /没有查看权限/)
  assert.doesNotMatch(await denied.render(), /项目成本合计|项目利润合计/)
})

test('base route handler opens consecutive long project IDs unchanged; customer reverse route also stays exact', async () => {
  const source = readFileSync(new URL('views/project/base/index.vue', root), 'utf8').match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
  const file = ts.createSourceFile('base.ts', source, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const names = ['openRouteProject', 'openCustomer']
  const selected = file.statements.filter(s => (ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(file))))
    || (ts.isExpressionStatement(s) && s.getText(file).startsWith('watch(() => route.query.projectId,')))
  assert.equal(selected.length, 3)
  const code = ts.transpileModule(selected.map(s => s.getText(file)).join('\n') + '\nexport { openRouteProject, openCustomer }', {compilerOptions:{module:ts.ModuleKind.CommonJS}}).outputText
  const calls = [], pushes = [], route = vue.reactive({query:{projectId:'9223372036854775806'}}), module = {exports:{}}
  new Function('module','exports','route','openDetail','router','watch',code)(module,module.exports,route,id => calls.push(id),{push: p => pushes.push(p)},vue.watch)
  module.exports.openRouteProject(); route.query.projectId = '9223372036854775805'; await vue.nextTick()
  assert.deepEqual(calls, ['9223372036854775806','9223372036854775805'])
  module.exports.openCustomer('9223372036854775804'); assert.deepEqual(pushes[0],{path:'/project/customer',query:{customerId:'9223372036854775804'}})
})

test('customer project API sends stable customer ID and page controls; amounts render without Number conversion', async () => {
  const calls = []
  const { ProjectCustomerApi } = moduleFrom('api/project/customer/index.ts', { request: {get: async options => { calls.push(options); return { list: [], total: 0 } }} })
  await ProjectCustomerApi.getCustomerProjectPage({customerId:'9223372036854775806',pageNo:2,pageSize:20})
  assert.equal(calls[0].url, '/project/customer/project-page')
  assert.deepEqual(calls[0].params,{customerId:'9223372036854775806',pageNo:2,pageSize:20})
  const successful = page('CustomerDetail', {getCustomer:async () => ({...empty,totalCostAmount:'9007199254740993.12',profitAmount:'-9007199254740993.12'}),getCustomerProjectPage:async () => ({list:[],total:0})})
  await successful.state.open('1'); const html = await successful.render()
  assert.match(html, /9007199254740993\.12/); assert.match(html, /-9007199254740993\.12/)
})
