import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'

const root = new URL('../../src/', import.meta.url)
const read = (file) => {
  const url = new URL(file, root)
  assert.ok(existsSync(url), `PH2-035 所需源码尚未实现：${file}`)
  return readFileSync(url, 'utf8')
}
function evaluate(source, bindings = {}) {
  const stripped = source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(stripped, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const moduleFrom = (file, bindings) => evaluate(read(file), bindings)
const allPermissions = ['project:warehouse:query', 'project:warehouse:create', 'project:warehouse:update']
const record = { id: '9223372036854775806', code: 'WH-001', name: '原料仓', status: 0, createTime: [2026, 10, 22, 9, 10, 11] }
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }

function page(file, api = {}, permissions = new Set(allPermissions), options = {}) {
  const { descriptor } = parse(read(`views/project/warehouse/${file}.vue`))
  const script = compileScript(descriptor, { id: file })
  const template = compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const events = [], successes = [], confirmations = [], mounted = [], logs = []
  const permissionStore = { warehouseNavigationError: '', refreshWarehouseNavigation: options.refresh || (async () => {}), getRouters: options.routers || [], ...options.permissionStore }
  const route = options.route || vue.reactive({ meta: { query: { warehouseId: record.id } }, params: {} })
  const business = name => vue.defineComponent({ props: { warehouseId: String, embedded: Boolean }, setup: props => () => vue.h('div', { 'data-business': name, 'data-warehouse': props.warehouseId, 'data-embedded': String(props.embedded) }) })
  const bindings = {
    ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key) && key !== 'default')),
    _defineComponent: vue.defineComponent, ProjectWarehouseApi: api,
    ...Object.fromEntries(Object.entries(moduleFrom('api/project/warehouse/index.ts', { request: {} })).filter(([key]) => key !== 'ProjectWarehouseApi')),
    checkPermi: values => permissions.has('*:*:*') || values.some(value => permissions.has(value)),
    useMessage: () => ({ success: value => successes.push(value), confirm: (...args) => { confirmations.push(args); return options.confirm ? options.confirm(...args) : Promise.resolve('confirm') } }), onMounted: fn => mounted.push(fn), onBeforeUnmount: () => {},
    useRoute: () => route, useRouter: () => ({ push: options.push || (() => {}) }),
    usePermissionStore: () => permissionStore,
    ProductInbound: business('inbound'), ProductOutbound: business('outbound'), WarehouseStock: business('stock'), WarehouseLedger: business('ledger'), MaterialRequisitionOutbound: business('requisition-outbound'),
    WarehouseForm: vue.defineComponent({ setup: () => () => null }), ...moduleFrom('utils/dateDisplay.ts'),
    ...moduleFrom('views/project/warehouse/warehouseError.ts', { console: { error: (...args) => logs.push(args) } })
  }
  const component = evaluate(script.content, bindings).default
  const state = component.setup({}, { expose() {}, emit: (...args) => events.push(args) })
  const compiled = { exports: {} }
  const renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(compiled, compiled.exports, () => vue)
  const render = async () => {
    const app = vue.createSSRApp({ setup: () => state, render: compiled.exports.render })
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    for (const name of ['ContentWrap', 'ElForm', 'ElFormItem', 'ElTag', 'ElSelect', 'ElOption', 'ElTabs', 'ElTabPane']) app.component(name, passthrough)
    app.component('ElButton', vue.defineComponent({ setup: (_, ctx) => () => vue.h('button', ctx.slots.default?.()) }))
    app.component('ElInput', vue.defineComponent({ props: ['modelValue'], setup: props => () => vue.h('input', { value: props.modelValue }) }))
    app.component('ElAlert', vue.defineComponent({ props: ['title'], setup: props => () => vue.h('p', props.title) }))
    app.component('Dialog', vue.defineComponent({ setup: (_, ctx) => () => vue.h('div', [...(ctx.slots.default?.() || []), ...(ctx.slots.footer?.() || [])]) }))
    app.component('Icon', vue.defineComponent({ setup: () => () => null }))
    app.component('Pagination', passthrough)
    app.component('WarehouseForm', vue.defineComponent({ setup: () => () => null }))
    app.component('ElTable', vue.defineComponent({ props: ['data'], setup(props, ctx) { vue.provide('rows', props.data); return () => vue.h('div', props.data.length ? ctx.slots.default?.() : ctx.slots.empty?.()) } }))
    app.component('ElTableColumn', vue.defineComponent({ props: ['prop'], setup: (props, ctx) => { const rows = vue.inject('rows'); return () => vue.h('div', rows.map(row => ctx.slots.default?.({ row }) || row[props.prop])) } }))
    app.directive('loading', {})
    return renderToString(app)
  }
  return { state, events, successes, confirmations, mounted, render, permissions, permissionStore, logs, route }
}

test('创建只提交名称；修改只提交原仓库标识及名称，不能透传篡改的code/status/id', async () => {
  const calls = []
  const created = page('WarehouseForm', { createWarehouse: async data => { calls.push(data); return record.id } })
  await created.state.open()
  Object.assign(created.state.form, { name: ' 成品仓 ', id: 'tampered', code: 'default', status: 1 })
  await created.state.submitForm()
  assert.deepEqual(calls[0], { name: '成品仓' })
  assert.equal(created.state.visible.value, false)
  assert.deepEqual(created.events, [['success']])
  assert.deepEqual(created.successes, ['仓库保存成功'])
  const edited = page('WarehouseForm', { getWarehouse: async () => record, updateWarehouse: async data => { calls.push(data); return true } })
  await edited.state.open(record.id)
  Object.assign(edited.state.form, { name: '备料仓', id: 'tampered', code: 'default', status: 1 })
  await edited.state.submitForm()
  assert.deepEqual(calls[1], { id: record.id, name: '备料仓' })
})

test('名称为空或超过200字时不请求，200字名称可以提交', async () => {
  const calls = []
  const { state } = page('WarehouseForm', { createWarehouse: async data => { calls.push(data); return '1' } })
  await state.open(); state.form.name = '  '; await state.submitForm()
  assert.match(state.error.value, /仓库保存失败.*名称/)
  state.form.name = '仓'.repeat(201); await state.submitForm(); assert.equal(calls.length, 0)
  state.form.name = '仓'.repeat(200); await state.submitForm(); assert.equal(calls[0].name.length, 200)
})

test('请求失败保留输入、显示中文业务节点且不假成功或暴露堆栈', async () => {
  for (const reason of ['Network Error', 'timeout of 10000ms exceeded', 'java.lang.IllegalStateException: internal trace']) {
    const form = page('WarehouseForm', { createWarehouse: async () => { throw new Error(reason) } })
    await form.state.open(); form.state.form.name = '待保存仓库'; await form.state.submitForm()
    assert.equal(form.state.form.name, '待保存仓库'); assert.equal(form.state.visible.value, true)
    assert.match(form.state.error.value, /仓库保存失败/)
    assert.doesNotMatch(form.state.error.value, /Network Error|java\.lang|internal trace/)
    assert.deepEqual(form.events, []); assert.deepEqual(form.successes, []); assert.equal(form.logs.length, 1)
    assert.equal(form.state.saving.value, false)
  }
})

test('创建未返回有效标识或更新返回false时不能宣告保存成功', async () => {
  for (const response of [undefined, '', false, 0]) {
    const form = page('WarehouseForm', { createWarehouse: async () => response })
    await form.state.open(); form.state.form.name = '备料仓'; await form.state.submitForm()
    assert.equal(form.state.visible.value, true); assert.deepEqual(form.events, []); assert.match(form.state.error.value, /仓库保存失败/)
  }
  const form = page('WarehouseForm', { getWarehouse: async () => record, updateWarehouse: async () => false })
  await form.state.open(record.id); await form.state.submitForm()
  assert.equal(form.state.visible.value, true); assert.deepEqual(form.successes, [])
})

test('统一错误入口转写后的权限与超时提示仍保留可理解的失败原因', async () => {
  const { getBusinessErrorMessage } = moduleFrom('config/axios/businessError.mjs')
  for (const [raw, expected] of [['permission denied', /没有操作权限/], ['timeout', /结果暂时无法确认/]]) {
    const form = page('WarehouseForm', { createWarehouse: async () => { throw new Error(getBusinessErrorMessage(raw)) } })
    await form.state.open(); form.state.form.name = '备料仓'; await form.state.submitForm()
    assert.match(form.state.error.value, expected)
    assert.deepEqual(form.successes, [])
  }
})

test('查询、新增、编辑权限分别阻断请求且保存时再次校验权限', async () => {
  let calls = 0
  const api = { getWarehousePage: async () => { calls++; return { list: [], total: 0 } }, getWarehouse: async () => { calls++; return record }, createWarehouse: async () => { calls++; return '1' }, updateWarehouse: async () => { calls++; return true } }
  const denied = page('index', api, new Set())
  await denied.state.getList(); assert.match(denied.state.error.value, /没有查看权限/)
  const form = page('WarehouseForm', api, new Set())
  await form.state.open(); form.state.form.name = '仓库'; await form.state.submitForm()
  await form.state.open(record.id); await form.state.submitForm(); assert.equal(calls, 0)
  const createOnly = page('WarehouseForm', api, new Set(['project:warehouse:create']))
  await createOnly.state.open(); createOnly.state.form.name = '仓库'; createOnly.permissions.clear(); await createOnly.state.submitForm()
  assert.equal(calls, 0); assert.match(createOnly.state.error.value, /没有操作权限/)
  const updateOnly = page('WarehouseForm', api, new Set(['project:warehouse:update']))
  await updateOnly.state.open(record.id); assert.equal(calls, 0); assert.match(updateOnly.state.error.value, /没有查看权限/)
})

test('失败的编辑加载不可保存；关闭或切换仓库后旧响应不可覆盖当前表单', async () => {
  let saved = false
  const failed = page('WarehouseForm', { getWarehouse: async () => { throw new Error('网络异常') }, updateWarehouse: async () => { saved = true } }).state
  await failed.open(record.id); failed.form.name = '新名称'; await failed.submitForm(); assert.equal(saved, false)
  const first = deferred()
  const form = page('WarehouseForm', { getWarehouse: id => id === '1' ? first.promise : Promise.resolve({ ...record, id: '2', name: '新仓库' }) }).state
  const pending = form.open('1'); await form.open('2'); first.resolve({ ...record, id: '1', name: '旧仓库' }); await pending
  assert.equal(form.form.name, '新仓库')
  const saving = deferred()
  const created = page('WarehouseForm', { createWarehouse: () => saving.promise })
  await created.state.open(); created.state.form.name = '旧仓库'; const save = created.state.submitForm()
  created.state.close(); await created.state.open(); created.state.form.name = '新仓库'; saving.resolve('1'); await save
  assert.equal(created.state.visible.value, true); assert.equal(created.state.form.name, '新仓库'); assert.deepEqual(created.events, [])
})

test('列表初始化与分页使用真实查询条件，搜索及重置回到第一页', async () => {
  const calls = []
  const list = page('index', { getWarehousePage: async query => { calls.push(query); return { list: [record], total: 21 } } })
  await list.mounted[0](); assert.deepEqual(calls[0], { pageNo: 1, pageSize: 10, name: '', status: undefined })
  list.state.query.name = '原料'; list.state.query.status = 0; list.state.query.pageNo = 3
  await list.state.handleQuery(); assert.deepEqual(calls.at(-1), { pageNo: 1, pageSize: 10, name: '原料', status: 0 })
  list.state.query.pageNo = 2; list.state.query.pageSize = 20; await list.state.getList()
  assert.deepEqual(calls.at(-1), { pageNo: 2, pageSize: 20, name: '原料', status: 0 })
  assert.equal(list.state.total.value, 21); assert.equal(list.state.list.value[0].name, '原料仓')
  await list.state.resetQuery(); assert.deepEqual(calls.at(-1), { pageNo: 1, pageSize: 20, name: '', status: undefined })
})

test('列表失败不显示零条成功结果，较早的查询响应不覆盖当前查询', async () => {
  const failed = page('index', { getWarehousePage: async () => { throw new Error('Network Error') } })
  await failed.state.getList(); assert.match(failed.state.error.value, /仓库列表加载失败/)
  const html = await failed.render(); assert.doesNotMatch(html, /当前条件下暂无仓库|筛选结果/); assert.match(html, /重新加载/)
  const first = deferred()
  const list = page('index', { getWarehousePage: query => query.name === '旧' ? first.promise : Promise.resolve({ list: [record], total: 1 }) }).state
  list.query.name = '旧'; const old = list.getList(); list.query.name = '新'; await list.getList()
  first.resolve({ list: [{ ...record, name: '旧' }], total: 9 }); await old
  assert.equal(list.list.value[0].name, '原料仓'); assert.equal(list.total.value, 1)
})

test('真实编译模板按按钮权限显示操作，只读展示状态且不展示内部标识或伪造库存', async () => {
  const api = { getWarehousePage: async () => ({ list: [record], total: 1 }) }
  const queryOnly = page('index', api, new Set(['project:warehouse:query']))
  await queryOnly.state.getList(); const readOnlyHtml = await queryOnly.render()
  assert.match(readOnlyHtml, /原料仓|可用/); assert.doesNotMatch(readOnlyHtml, />新增仓库<|>编辑<|9223372036854775806|WH-001/)
  const full = page('index', api); await full.state.getList(); const html = await full.render()
  assert.match(html, /新增仓库/); assert.match(html, />编辑</)
  assert.match(html, />停用</)
  assert.doesNotMatch(html, /直接修改库存|初始化|库存数量|>删除</)
  const edit = page('WarehouseForm', { getWarehouse: async () => ({ ...record, status: 1 }) })
  await edit.state.open(record.id); const editHtml = await edit.render()
  assert.match(editHtml, /停用/); assert.doesNotMatch(editHtml, /WH-001|9223372036854775806/)
  assert.equal((editHtml.match(/<input/g) || []).length, 1)
})

test('仓库API发送准确路径及标识，并在请求边界白名单化写入字段', async () => {
  const calls = []
  const request = Object.fromEntries(['get', 'post', 'put'].map(method => [method, async options => { calls.push({ method, ...options }); return true }]))
  const { ProjectWarehouseApi } = moduleFrom('api/project/warehouse/index.ts', { request })
  await ProjectWarehouseApi.getWarehousePage({ pageNo: 2, pageSize: 20, name: '原料', status: 0 })
  await ProjectWarehouseApi.getWarehouse(record.id)
  await ProjectWarehouseApi.getWarehouseSimpleList()
  await ProjectWarehouseApi.createWarehouse({ name: '新仓库', id: '1', code: 'default', status: 1 })
  await ProjectWarehouseApi.updateWarehouse({ id: record.id, name: '新名称', code: 'default', status: 1 })
  assert.deepEqual(calls.map(call => [call.method, call.url]), [['get', '/project/warehouse/page'], ['get', '/project/warehouse/get'], ['get', '/project/warehouse/simple-list'], ['post', '/project/warehouse/create'], ['put', '/project/warehouse/update']])
  assert.deepEqual(calls[0].params, { pageNo: 2, pageSize: 20, name: '原料', status: 0 })
  assert.deepEqual(calls[1].params, { id: record.id })
  assert.deepEqual(calls[3].data, { name: '新仓库' }); assert.deepEqual(calls[4].data, { id: record.id, name: '新名称' })
  assert.ok(calls.every(call => call.suppressBusinessError === true))
})

test('工作台读取真实仓库并只向获授权业务传当前字符串ID', async () => {
  const calls = []
  const view = page('detail', { getWarehouse: async id => { calls.push(id); return record } }, new Set(['project:warehouse:query', 'project:product-inbound:query']))
  await view.state.loadWarehouse()
  assert.ok(calls.every(id => id === record.id))
  assert.equal(view.state.warehouse.value.name, record.name)
  view.state.activeTab.value = 'inbound'
  const html = await view.render()
  assert.match(html, /原料仓/)
  assert.match(html, /data-business="inbound"/)
  assert.match(html, /data-warehouse="9223372036854775806"/)
  assert.match(html, /data-embedded="true"/)
  assert.doesNotMatch(html, /data-business="outbound"|data-business="stock"/)
  view.state.activeTab.value = 'outbound'
  assert.doesNotMatch(await view.render(), /data-business="outbound"/)
})

test('工作台无查看权限和无效仓库参数不调用接口、不挂载业务组件', async () => {
  let calls = 0
  const api = { getWarehouse: async () => { calls++; return record } }
  const denied = page('detail', api, new Set())
  await denied.state.loadWarehouse()
  assert.match(denied.state.error.value, /没有查看权限/)
  for (const id of ['', 'default', '0', '9223372036854775808', ['1'], 9223372036854776000]) {
    const view = page('detail', api, new Set(['project:warehouse:query']), { route: vue.reactive({ meta: {}, params: { warehouseId: id } }) })
    await view.state.loadWarehouse()
    assert.match(view.state.error.value, /仓库参数无效/)
    assert.doesNotMatch(await view.render(), /data-business=/)
  }
  assert.equal(calls, 0)
})

test('工作台失败及响应仓库不匹配不冒充空库存，切仓清空旧内容且迟到响应无效', async () => {
  for (const api of [{ getWarehouse: async () => { throw new Error('Network Error') } }, { getWarehouse: async () => ({ ...record, id: '1' }) }]) {
    const view = page('detail', api)
    await view.state.loadWarehouse()
    assert.match(view.state.error.value, /仓库详情加载失败/)
    assert.equal(view.state.warehouse.value, undefined)
    assert.doesNotMatch(await view.render(), /data-business=|库存为0|暂无库存/)
  }
  const first = deferred()
  const view = page('detail', { getWarehouse: id => id === record.id ? first.promise : Promise.resolve({ ...record, id, name: '另一仓' }) })
  const old = view.state.loadWarehouse()
  view.route.meta.query.warehouseId = '2'
  await view.state.loadWarehouse()
  assert.equal(view.state.warehouse.value.id, '2')
  first.resolve(record); await old
  assert.equal(view.state.warehouse.value.name, '另一仓')
  assert.doesNotMatch(await view.render(), /原料仓/)
})

test('档案进入本仓地址并在保存后同步真实列表和导航', async () => {
  const navigations = [], refreshes = [], lists = []
  const view = page('index', { getWarehousePage: async query => { lists.push(query); return { list: [record], total: 1 } } }, new Set(allPermissions), { push: value => navigations.push(value), refresh: async () => refreshes.push('refresh') })
  await view.state.openWarehouse(record)
  assert.deepEqual(navigations, [`/project/warehouse/view/${record.id}`])
  await view.state.handleSaved()
  assert.equal(lists.length, 1)
  assert.deepEqual(refreshes, ['refresh'])
})

test('业务只读用户可进入自己的工作台，档案查看权限不会转为业务权限', async () => {
  for (const [permission, tab, marker] of [['project:product-inbound:query', 'inbound', 'inbound'], ['project:product-outbound:query', 'outbound', 'outbound']]) {
    const view = page('detail', { getWarehouse: async () => record }, new Set([permission]))
    await view.state.loadWarehouse()
    assert.equal(view.state.activeTab.value, tab)
    assert.match(await view.render(), new RegExp(`data-business="${marker}"`))
    assert.doesNotMatch(await view.render(), /data-business="stock"|data-business="ledger"/)
  }
  const view = page('detail', { getWarehouse: async () => record }, new Set(['project:warehouse:query']))
  await view.state.loadWarehouse()
  assert.match(await view.render(), /data-business="stock"/)
  assert.doesNotMatch(await view.render(), /data-business="inbound"|data-business="outbound"|data-business="ledger"/)
  const onlyRequisition = page('detail', { getWarehouse: async () => { throw new Error('不应请求') } }, new Set(['project:material-requisition:create']))
  await onlyRequisition.state.loadWarehouse()
  assert.match(onlyRequisition.state.error.value, /没有查看权限/)
})

test('流水同时沿用菜单可达与原查看权限，不从仓库权限推导', async () => {
  const routers = [{ name: 'ProjectWarehouseGroup', children: [{ name: 'ProjectStockLedger' }] }]
  const api = { getWarehouse: async () => record }
  for (const [permissions, routes, allowed] of [[['project:stock-ledger:query'], routers, true], [['project:stock-ledger:query'], [], false], [['project:warehouse:query'], routers, false]]) {
    const view = page('detail', api, new Set(permissions), { routers: routes })
    await view.state.loadWarehouse(); view.state.activeTab.value = 'ledger'
    const html = await view.render()
    assert.equal(html.includes('data-business="ledger"'), allowed)
  }
})

test('目录API使用独立只读端点，保留停用和长ID并拒绝无效或已损失精度的响应', async () => {
  const calls = []
  let response = [{ ...record, status: 1 }]
  const { ProjectWarehouseApi } = moduleFrom('api/project/warehouse/index.ts', { request: { get: async options => { calls.push(options); return response } } })
  assert.deepEqual(await ProjectWarehouseApi.getWarehouseNavigationList(), response)
  assert.deepEqual(calls[0], { url: '/project/warehouse/navigation-list', suppressBusinessError: true })
  for (const invalid of [null, {}, [{ ...record, id: 9223372036854776000 }], [{ ...record, name: '' }]]) {
    response = invalid
    await assert.rejects(ProjectWarehouseApi.getWarehouseNavigationList(), /仓库目录加载失败/)
  }
})


test('启停API仅发送id/status且保留长ID，非Boolean真值不能冒充成功', async () => {
  const calls = []
  let response = true
  const { ProjectWarehouseApi } = moduleFrom('api/project/warehouse/index.ts', { request: { put: async options => { calls.push(options); return response } } })
  assert.equal(typeof ProjectWarehouseApi.updateWarehouseStatus, 'function', '仓库启停API尚未实现')
  assert.equal(await ProjectWarehouseApi.updateWarehouseStatus({ ...record, status: 1, tenantId: '999' }), true)
  assert.deepEqual(calls[0], { url: '/project/warehouse/update-status', data: { id: record.id, status: 1 }, suppressBusinessError: true })
  for (const value of [false, undefined, null, 1, 'true', { success: true }]) {
    response = value
    await assert.rejects(ProjectWarehouseApi.updateWarehouseStatus({ id: record.id, status: 0 }), /未确认保存结果/)
  }
  const count = calls.length
  for (const data of [{ id: record.id, status: 2 }, { id: record.id, status: '0' }, { id: 'default', status: 1 }, { id: 9223372036854776000, status: 1 }]) {
    await assert.rejects(ProjectWarehouseApi.updateWarehouseStatus(data), /仓库启停失败/)
  }
  assert.equal(calls.length, count)
})

test('启停按钮沿修改权限，停用历史仓仍可进入且未知状态不能操作', async () => {
  const rows = [{ ...record }, { ...record, id: '2', name: '历史仓', status: 1 }, { ...record, id: '3', name: '异常仓', status: 2 }]
  const api = { getWarehousePage: async () => ({ list: rows, total: 3 }) }
  const view = page('index', api)
  await view.state.getList()
  const html = await view.render()
  assert.match(html, />停用</)
  assert.match(html, />启用</)
  assert.equal((html.match(/>进入仓库</g) || []).length, 3)
  assert.match(html, /disabled[^>]*>启用</)
  const denied = page('index', api, new Set(['project:warehouse:query']))
  await denied.state.getList()
  assert.doesNotMatch(await denied.render(), /<button[^>]*>(?:启用|停用)<\/button>/)
  assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
  await view.state.handleStatus(rows[2])
  assert.equal(view.confirmations.length, 0)
  assert.match(view.state.statusError.value, /状态未知/)
})

test('取消或关闭中文启停确认不发请求，也不刷新或修改状态', async () => {
  for (const cancel of ['cancel', 'close']) {
    let calls = 0
    const row = { ...record }
    const view = page('index', { updateWarehouseStatus: async () => { calls++; return true } }, new Set(allPermissions), {
      confirm: async () => { throw cancel }, refresh: async () => { calls++ }
    })
    assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
    await view.state.handleStatus(row)
    assert.match(view.confirmations[0][0], /停用.*原料仓.*库存清零.*入库.*领料.*处理完/)
    assert.equal(calls, 0)
    assert.equal(row.status, 0)
    assert.equal(view.state.statusSavingId.value, '')
    assert.equal(view.state.statusError.value, '')
    assert.deepEqual(view.successes, [])
    assert.deepEqual(view.logs, [])
  }
})

test('启停入口及确认后再次校验修改权限，未授权不能发送更新', async () => {
  let calls = 0
  const api = { updateWarehouseStatus: async () => { calls++; return true } }
  const denied = page('index', api, new Set(['project:warehouse:query']))
  assert.equal(typeof denied.state.handleStatus, 'function', '仓库启停行为尚未实现')
  await denied.state.handleStatus({ ...record })
  assert.equal(denied.confirmations.length, 0)
  assert.match(denied.state.statusError.value, /没有操作权限/)
  const confirmation = deferred()
  const revoked = page('index', api, new Set(allPermissions), { confirm: () => confirmation.promise })
  const pending = revoked.state.handleStatus({ ...record })
  revoked.permissions.delete('project:warehouse:update')
  confirmation.resolve('confirm')
  await pending
  assert.equal(calls, 0)
  assert.match(revoked.state.statusError.value, /没有操作权限/)
  assert.deepEqual(revoked.successes, [])
})

test('启停确认和请求期间均防重复，响应前不乐观改状态', async () => {
  const confirmation = deferred(), update = deferred(), calls = []
  const row = { ...record }
  const view = page('index', {
    getWarehousePage: async () => ({ list: [row], total: 1 }),
    updateWarehouseStatus: async data => { calls.push(data); return update.promise }
  }, new Set(allPermissions), { confirm: () => confirmation.promise })
  await view.state.getList()
  assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
  const pending = view.state.handleStatus(row)
  await view.state.handleStatus(row)
  assert.equal(view.confirmations.length, 1)
  assert.equal(calls.length, 0)
  assert.equal(view.state.statusSavingId.value, row.id)
  assert.match(await view.render(), /disabled[^>]*>停用</)
  confirmation.resolve('confirm')
  await new Promise(resolve => setImmediate(resolve))
  await view.state.handleStatus(row)
  assert.equal(calls.length, 1)
  assert.equal(row.status, 0)
  update.resolve(true)
  await pending
  assert.equal(view.state.statusSavingId.value, '')
})

test('库存或未完单据经真实axios业务错误转换后仍保留原状态并展示有限中文原因', async () => {
  const { getBusinessErrorMessage } = moduleFrom('config/axios/businessError.mjs')
  const reasons = [
    '库存余额字段缺失，不能确认库存已清零', '库存尚未清零',
    '采购入库单尚未处理完', '验收入库单尚未处理完', '领料单尚未处理完',
    '采购入库单状态未知', '验收入库单状态未知', '领料单状态未知', '仓库当前状态未知'
  ]
  for (const reason of reasons) for (const transform of [false, true]) {
    const row = { ...record }
    let refreshes = 0
    const view = page('index', {
      getWarehousePage: async () => ({ list: [row], total: 1 }),
      updateWarehouseStatus: async () => { throw new Error(transform ? getBusinessErrorMessage(`仓库停用失败：${reason}`) : `仓库停用失败：${reason}`) }
    }, new Set(allPermissions), { refresh: async () => { refreshes++ } })
    await view.state.getList()
    assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
    await view.state.handleStatus(row)
    assert.equal(row.status, 0)
    assert.equal(view.state.list.value[0].status, 0)
    assert.equal(view.state.statusError.value, `仓库停用失败：${reason}`)
    assert.match(await view.render(), new RegExp(reason))
    assert.equal(refreshes, 0)
    assert.deepEqual(view.successes, [])
    assert.equal(view.logs.length, 1)
  }
})

test('启停网络错误、技术异常与假成功都显性失败，不能展示堆栈', async () => {
  for (const response of [false, undefined, new Error('Network Error'), new Error('java.lang.IllegalStateException: 库存尚未清零\n at internal.Service')]) {
    const row = { ...record }
    let refreshed = false
    const view = page('index', { updateWarehouseStatus: async () => { if (response instanceof Error) throw response; return response } }, new Set(allPermissions), { refresh: async () => { refreshed = true } })
    assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
    await view.state.handleStatus(row)
    assert.match(view.state.statusError.value, /仓库停用失败/)
    assert.doesNotMatch(view.state.statusError.value, /java\.lang|internal\.Service|Network Error/)
    assert.equal(row.status, 0)
    assert.equal(refreshed, false)
    assert.deepEqual(view.successes, [])
    assert.equal(view.logs.length, 1)
  }
})

test('启用和停用成功后按当前条件刷新列表与导航，长ID不转换数字', async () => {
  for (const status of [0, 1]) {
    const row = { ...record, status }, calls = [], queries = [], navigations = []
    let resultStatus = status, refreshes = 0
    const view = page('index', {
      getWarehousePage: async query => { queries.push(query); return { list: [{ ...row, status: resultStatus }], total: 1 } },
      updateWarehouseStatus: async data => { calls.push(data); resultStatus = data.status; return true }
    }, new Set(allPermissions), { refresh: async () => { refreshes++ }, push: path => navigations.push(path) })
    view.state.query.name = '原料'; view.state.query.pageNo = 2
    await view.state.getList()
    assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
    await view.state.handleStatus(row)
    assert.deepEqual(calls, [{ id: record.id, status: status === 0 ? 1 : 0 }])
    assert.equal(queries.length, 2)
    assert.deepEqual(queries[1], queries[0])
    assert.equal(refreshes, 1)
    assert.equal(view.state.list.value[0].status, status === 0 ? 1 : 0)
    assert.deepEqual(view.successes, [status === 0 ? '仓库停用成功' : '仓库启用成功'])
    assert.equal(view.state.statusError.value, '')
    await view.state.openWarehouse(view.state.list.value[0])
    assert.deepEqual(navigations, [`/project/warehouse/view/${record.id}`])
  }
})

test('更新成功但列表或导航刷新失败必须说明已更新及刷新原因，不报全成功', async () => {
  for (const failure of ['list', 'navigation-reject', 'navigation-state']) {
    let listCalls = 0, refreshes = 0
    const view = page('index', {
      getWarehousePage: async () => { listCalls++; if (listCalls > 1 && failure === 'list') throw new Error('Network Error'); return { list: [{ ...record, status: listCalls > 1 ? 1 : 0 }], total: 1 } },
      updateWarehouseStatus: async () => true
    }, new Set(allPermissions), { refresh: async () => {
      refreshes++
      if (failure === 'navigation-reject') throw new Error('Network Error')
      if (failure === 'navigation-state') view.permissionStore.warehouseNavigationError = '仓库目录加载失败，请刷新页面重试'
    } })
    await view.state.getList()
    assert.equal(typeof view.state.handleStatus, 'function', '仓库启停行为尚未实现')
    await view.state.handleStatus({ ...record })
    assert.equal(listCalls, 2)
    assert.equal(refreshes, 1)
    assert.match(view.state.statusError.value, /仓库已停用/)
    assert.match(view.state.statusError.value, failure === 'list' ? /列表.*失败.*网络/ : /目录.*失败/)
    assert.match(await view.render(), /仓库已停用/)
    assert.deepEqual(view.successes, [])
    assert.equal(view.state.statusSavingId.value, '')
  }
})


test('真实业务错误转换链不把带技术原文或非固定后缀当作可信停用原因', async () => {
  const { getBusinessErrorMessage } = moduleFrom('config/axios/businessError.mjs')
  for (const raw of ['仓库停用失败：库存尚未清零\n at internal.Service', '仓库停用失败：库存尚未清零 当前数据没有变化，请根据提示调整后重试。java.lang.Trace', '仓库停用失败：库存尚未清零 当前数据没有变化，请根据提示调整后重试。\n at internal.Service']) {
    const row = { ...record }
    const view = page('index', { updateWarehouseStatus: async () => { throw new Error(getBusinessErrorMessage(raw)) } })
    await view.state.handleStatus(row)
    assert.equal(view.state.statusError.value, '仓库停用失败：服务暂时不可用，请稍后重试')
    assert.equal(row.status, 0)
    assert.deepEqual(view.successes, [])
    assert.doesNotMatch(view.state.statusError.value, /internal|java\.lang/)
  }
})
