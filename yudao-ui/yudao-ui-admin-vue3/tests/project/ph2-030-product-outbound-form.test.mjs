import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import * as actions from '../../src/views/project/productOutbound/outboundActions.mjs'
import * as quantity from '../../src/views/project/productOutbound/quantity.mjs'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'

const root = new URL('../../src/', import.meta.url)
const read = file => readFileSync(new URL(file, root), 'utf8')
const W1 = '9007199254740993', W2 = '9007199254740995', M1 = '9007199254740997'
const warehouses = [{ id: W1, name: '成品一仓', code: 'WH1', status: 0 }, { id: W2, name: '成品二仓', code: 'WH2', status: 0 }]
function evaluate(source, bindings = {}) {
  const stripped = source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(stripped, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
function setup(overrides = {}, filename = 'ProductOutboundForm') {
  const { descriptor } = parse(read(`views/project/productOutbound/${filename}.vue`))
  const script = compileScript(descriptor, { id: 'outbound' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'ProductOutboundForm.vue', id: 'outbound', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const calls = [], stockCalls = [], logs = [], events = [], errors = []
  const empty = vue.defineComponent({ setup: () => () => null })
  const bindings = { ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key) && key !== 'default')), _defineComponent: vue.defineComponent, ...actions, ...quantity,
    onMounted() {}, createLatestRequest, confirmProjectAction,
    ProjectTechnicalFiles: empty, ProjectReviewRecordPanel: empty, ProjectAttachmentPanel: empty, ProjectOperationLogPanel: empty, ProductOutboundForm: empty,
    ...evaluate(read('api/project/productOutbound/index.ts'), { request: {} }),
    formatDisplayDate: value => value || '',
    formatDisplayDateTime: value => value || '', formatDecimalDisplay: value => String(value ?? '—'),
    ProjectBaseApi: { getProject: async () => ({ createTime: '2026-10-22' }) },
    ProjectWarehouseApi: { getWarehouseSimpleList: async () => warehouses, ...overrides.warehouse },
    ProjectWarehouseStockApi: { getStock: async (...args) => { stockCalls.push(args); return { warehouseId: args[0], materialId: args[1], availableStock: '7.5' } }, ...overrides.stock },
    useMessage: () => ({ success() {}, error: value => errors.push(value) }),
    console: { error: (...args) => logs.push(args) }
  }
  bindings.ProjectProductOutboundApi = {
    getOutboundPage: async () => ({ list: [], total: 0 }),
    createOutbound: async data => { calls.push(data); return '10' }, updateOutbound: async data => { calls.push(data); return true },
    getOutbound: async () => ({ id: '10', outboundNo: 'CK-1', projectId: '20', outboundDate: '2026-10-22', items: [{ materialId: M1, warehouseId: W1, warehouseName: '成品一仓', productName: '产品', qty: '2' }] }), ...overrides.api
  }
  const scope = vue.effectScope()
  const component = evaluate(script.content, bindings).default
  const props = vue.reactive({ ...overrides.props })
  const state = scope.run(() => component.setup(props, { expose() {}, emit: (...args) => events.push(args) }))
  state.formRef.value = { validate: async () => true, clearValidate() {} }
  const renderModule = { exports: {} }
  const renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(renderModule, renderModule.exports, () => vue)
  const render = async () => {
    const app = vue.createSSRApp({ props: component.props, setup: () => state, render: renderModule.exports.render }, props)
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    for (const name of ['ElForm', 'ElFormItem', 'ElOption', 'ProjectSelect', 'MaterialSelect', 'CustomFieldsEditor', 'ElDatePicker', 'ElTag', 'ContentWrap', 'Pagination', 'ElEmpty', 'ElDialog']) app.component(name, passthrough)
    app.component('ElSelect', vue.defineComponent({ props: ['modelValue'], setup: (props, ctx) => () => vue.h('select', { value: props.modelValue }, ctx.slots.default?.()) }))
    app.component('ElInput', vue.defineComponent({ props: ['modelValue'], setup: props => () => vue.h('input', { value: props.modelValue }) }))
    app.component('ElButton', vue.defineComponent({ setup: (_, ctx) => () => vue.h('button', ctx.slots.default?.()) }))
    app.component('ElAlert', vue.defineComponent({ props: ['title'], setup: (props, ctx) => () => vue.h('p', [props.title, ctx.slots.default?.()]) }))
    app.component('Dialog', vue.defineComponent({ setup: (_, ctx) => () => vue.h('div', [...(ctx.slots.default?.() || []), ...(ctx.slots.footer?.() || [])]) }))
    app.component('Icon', vue.defineComponent({ setup: () => () => null }))
    app.component('ElTable', vue.defineComponent({ props: ['data'], setup(props, ctx) { vue.provide('rows', props.data); return () => vue.h('table', ctx.slots.default?.()) } }))
    app.component('ElTableColumn', vue.defineComponent({ props: ['prop', 'label'], setup: (props, ctx) => { const rows = vue.inject('rows'); return () => vue.h('tr', [vue.h('th', props.label), ...rows.map((row, $index) => vue.h('td', ctx.slots.default?.({ row, $index }) || row[props.prop]))]) } }))
    app.directive('loading', {})
    app.directive('hasPermi', {})
    return renderToString(app)
  }
  return { state, props, calls, stockCalls, logs, events, errors, render, stop: () => scope.stop() }
}
const fill = state => { Object.assign(state.formData, { outboundNo: 'CK-1', projectId: '20', outboundDate: '2026-10-22' }); Object.assign(state.formData.items[0], { materialId: M1, productName: '产品', qty: '2' }) }

test('真实出库表单缺当前仓不能办理，不回落首仓', async t => {
  const page = setup(); t.after(page.stop); await page.state.open({ mode: 'create' }); fill(page.state)
  assert.equal(page.state.dialogVisible.value, false)
  await page.state.submitForm(); assert.equal(page.calls.length, 0)
  assert.match(page.errors.join(' '), /进入.*仓库/)
  assert.deepEqual(page.stockCalls, [])
})

test('真实出库表单新建及新增行固定当前仓，提交主单和全部行仓库', async t => {
  const page = setup(); t.after(page.stop); await page.state.open({ mode: 'create', warehouseId: W2 }); fill(page.state)
  assert.equal(page.state.formData.items[0].warehouseId, W2)
  page.state.appendItem(); Object.assign(page.state.formData.items[1], { materialId: M1, productName: '产品', qty: '3' })
  assert.equal(page.state.formData.items[1].warehouseId, W2)
  await page.state.submitForm(); assert.deepEqual(page.calls[0].items.map(item => item.warehouseId), [W2, W2])
  assert.equal(page.calls[0].warehouseId, W2)
  assert.equal('warehouseCode' in page.calls[0], false)
})

test('真实出库编辑回填只读仓名，物料改变只查当前仓库存', async t => {
  const page = setup(); t.after(page.stop); await page.state.open({ mode: 'update', id: '10', warehouseId: W1 }); await vue.nextTick()
  const row = page.state.formData.items[0]
  assert.equal(row.warehouseId, W1); assert.equal(row.warehouseName, '成品一仓')
  assert.deepEqual(page.stockCalls[0], [W1, M1])
  await page.state.handleMaterialIdChange(row, '30')
  assert.deepEqual(page.stockCalls.slice(-2), [[W1, M1], [W1, '30']])
  const html = await page.render()
  assert.match(html, /出库仓库/); assert.match(html, /可用库存/); assert.doesNotMatch(html, /默认仓库/)
  assert.match(html, /成品一仓/); assert.doesNotMatch(html, /<select|成品二仓/)
})

test('停用当前仓保留历史名称但不能保存或查询其他仓库存', async t => {
  const page = setup({ warehouse: { getWarehouseSimpleList: async () => [warehouses[1]] } }); t.after(page.stop)
  await page.state.open({ mode: 'update', id: '10', warehouseId: W1 }); await page.state.submitForm()
  assert.equal(page.calls.length, 0); assert.match(page.state.warehouseError.value, /仓库.*不可用|仓库.*停用/)
  assert.match(await page.render(), /成品一仓/)
  assert.deepEqual(page.stockCalls, [])
})

test('混仓、缺仓或其他仓草稿显式拒绝，不改写原行、不读取错误仓库存', async t => {
  for (const ids of [[W1, W2], [W2], ['']]) {
    const original = { id: '10', outboundNo: 'CK-OLD', projectId: '20', outboundDate: '2026-10-22', items: ids.map(warehouseId => ({ materialId: M1, warehouseId, productName: '产品', qty: '2' })) }
    const snapshot = structuredClone(original)
    const page = setup({ api: { getOutbound: async () => structuredClone(original) } }); t.after(page.stop)
    await page.state.open({ mode: 'update', id: '10', warehouseId: W1 })
    assert.match(page.state.detailErrorMessage.value, /仓库/)
    assert.deepEqual(page.state.formData.items.map(row => row.warehouseId), ids)
    await page.state.submitForm(); assert.deepEqual(page.calls, [])
    assert.deepEqual(page.stockCalls, [])
    assert.deepEqual(original, snapshot)
  }
})

test('保存前再次拒绝缺仓或被改成其他仓的明细', async t => {
  for (const warehouseId of ['', W2]) {
    const page = setup(); t.after(page.stop); await page.state.open({ mode: 'create', warehouseId: W1 }); fill(page.state)
    const row = page.state.formData.items[0]; row.warehouseId = warehouseId
    await page.state.submitForm(); assert.deepEqual(page.calls, [])
    assert.match(row.warehouseError, /仓库/)
    await page.state.loadRowStock(row); assert.deepEqual(page.stockCalls, [])
  }
})

test('仓库选项加载失败可重试；库存错误显示中文与重试，合法零正常显示', async t => {
  let fail = true
  t.mock.method(console, 'error', () => {})
  const page = setup({ warehouse: { getWarehouseSimpleList: async () => { if (fail) throw new Error('Network Error'); return warehouses } },
    stock: { getStock: async (warehouseId, materialId) => { if (fail) throw new Error('SQL stack'); return { warehouseId, materialId, availableStock: 0 } } } }); t.after(page.stop)
  await page.state.open({ mode: 'update', id: '10', warehouseId: W1 }); assert.match(page.state.warehouseError.value, /出库仓库加载失败/)
  assert.match(await page.render(), /重新加载仓库/)
  fail = false; await page.state.loadWarehouses(); fail = true; await page.state.loadRowStock(page.state.formData.items[0])
  const html = await page.render(); assert.match(html, /出库明细库存查询失败/); assert.match(html, /重试库存/); assert.doesNotMatch(html, /SQL stack/)
  fail = false; await page.state.loadRowStock(page.state.formData.items[0]); assert.equal(page.state.formData.items[0].availableStock, 0)
})

test('真实表单关闭重开后，前一表单的延迟库存请求不回填', async t => {
  let resolve
  const pending = new Promise(yes => { resolve = yes })
  const page = setup({ stock: { getStock: () => pending } }); t.after(page.stop)
  await page.state.open({ mode: 'update', id: '10', warehouseId: W1 })
  const oldRow = page.state.formData.items[0]
  assert.equal(oldRow.stockLoading, true)
  page.state.dialogVisible.value = false
  await page.state.open({ mode: 'create', warehouseId: W2 })
  resolve({ warehouseId: W1, materialId: M1, availableStock: '99' }); await vue.nextTick()
  assert.equal(oldRow.availableStock, undefined)
  assert.equal(page.state.formData.items[0].warehouseId, W2)
  assert.equal(page.state.formData.items[0].availableStock, undefined)
})

test('真实详情模板逐行显示仓库名，不显示头仓或技术编号', async t => {
  const page = setup({ props: { warehouseId: W1 }, api: { getOutbound: async () => ({ id: '10', outboundNo: 'CK-1', projectId: '20', outboundDate: '2026-10-22', status: 'draft', warehouseName: '默认仓库', items: [
    { materialId: M1, materialName: '产品', warehouseId: W1, warehouseName: '成品一仓', productName: '产品', qty: '2' },
    { materialId: M1, materialName: '产品', warehouseId: W2, warehouseName: '成品二仓', productName: '产品', qty: '3' }
  ] }) } }, 'index'); t.after(page.stop)
  await page.state.openDetail('10')
  const html = await page.render()
  assert.match(html, /成品一仓/); assert.match(html, /成品二仓/)
  assert.doesNotMatch(html, new RegExp(`${W1}|${W2}|默认仓库`))
})

test('PH2-080 编辑关闭后再新建只调用创建接口，原草稿不被写入', async t => {
  const original = { id: '10', outboundNo: 'CK-OLD', projectId: '20', outboundDate: '2026-10-22', items: [{ id: '101', materialId: M1, warehouseId: W1, warehouseName: '成品一仓', productName: '原产品', qty: '1' }] }
  const snapshot = structuredClone(original), creates = [], updates = []
  const page = setup({ api: {
    getOutbound: async () => structuredClone(original),
    createOutbound: async data => { creates.push(data); return '11' },
    updateOutbound: async data => { updates.push(data); Object.assign(original, data); return true }
  } }); t.after(page.stop)
  await page.state.open({ mode: 'update', id: '10', warehouseId: W1 })
  assert.equal(page.state.formData.id, '10')
  page.state.dialogVisible.value = false
  await page.state.open({ mode: 'create', warehouseId: W2 }); fill(page.state)
  page.state.formData.outboundNo = 'CK-NEW'
  page.state.formData.items[0].warehouseId = W2
  await page.state.submitForm()
  assert.deepEqual(updates, [])
  assert.equal(creates.length, 1)
  assert.equal(creates[0].id, undefined)
  assert.equal(Object.hasOwn(JSON.parse(JSON.stringify(creates[0])), 'id'), false)
  assert.equal(creates[0].items[0].id, undefined)
  assert.equal(creates[0].outboundNo, 'CK-NEW')
  assert.equal(creates[0].items[0].warehouseId, W2)
  assert.deepEqual(original, snapshot)
})

test('PH2-080 编辑仍调用更新接口并携带原单据编号', async t => {
  const creates = [], updates = []
  const page = setup({ api: {
    createOutbound: async data => { creates.push(data); return '11' },
    updateOutbound: async data => { updates.push(data); return true }
  } }); t.after(page.stop)
  await page.state.open({ mode: 'update', id: '10', warehouseId: W1 })
  page.state.formData.items[0].qty = '3'
  await page.state.submitForm()
  assert.deepEqual(creates, [])
  assert.equal(updates.length, 1)
  assert.equal(updates[0].id, '10')
  assert.equal(updates[0].items[0].qty, '3')
})

test('PH2-080 新建关闭再新建不保留前次输入或单据编号', async t => {
  const creates = [], updates = []
  const page = setup({ api: {
    createOutbound: async data => { creates.push(data); return '11' },
    updateOutbound: async data => { updates.push(data); return true }
  } }); t.after(page.stop)
  await page.state.open({ mode: 'create', warehouseId: W1 }); fill(page.state)
  page.state.formData.outboundNo = 'CK-CANCELLED'
  page.state.formData.items[0].warehouseId = W1
  page.state.dialogVisible.value = false
  await page.state.open({ mode: 'create', warehouseId: W2 })
  assert.equal(page.state.formData.id, undefined)
  assert.equal(page.state.formData.outboundNo, '')
  assert.equal(page.state.formData.items[0].warehouseId, W2)
  fill(page.state); page.state.formData.outboundNo = 'CK-FRESH'
  page.state.formData.items[0].warehouseId = W2
  await page.state.submitForm()
  assert.deepEqual(updates, [])
  assert.equal(creates.length, 1)
  assert.equal(creates[0].id, undefined)
  assert.equal(creates[0].outboundNo, 'CK-FRESH')
  assert.equal(creates[0].items[0].warehouseId, W2)
})

test('仓内出库列表按当前仓请求，嵌入隐藏重复页头并保留新增按钮', async t => {
  const requests = [], opens = []
  const page = setup({ props: { warehouseId: W2, embedded: true }, api: {
    getOutboundPage: async params => { requests.push(structuredClone(vue.toRaw(params))); return { list: [{ id: '10', outboundNo: 'CK-1', status: 'draft', warehouseName: '成品二仓' }], total: 1 } }
  } }, 'index'); t.after(page.stop)
  page.state.formRef.value = { open: args => opens.push(args) }
  await page.state.getList()
  page.state.openForm('create'); page.state.openForm('update', '10')
  assert.equal(requests.at(-1).warehouseId, W2)
  assert.deepEqual(opens, [{ mode: 'create', id: undefined, warehouseId: W2 }, { mode: 'update', id: '10', warehouseId: W2 }])
  const html = await page.render()
  assert.doesNotMatch(html, /class="outbound-hero"|默认仓库/)
  assert.match(html, /新增出库草稿/); assert.match(html, /成品二仓/)
})

test('独立出库页无当前仓不发全仓请求、不打开新建', async t => {
  const requests = [], opens = []
  const page = setup({ api: { getOutboundPage: async params => { requests.push(params); return { list: [], total: 0 } } } }, 'index'); t.after(page.stop)
  page.state.formRef.value = { open: args => opens.push(args) }
  await page.state.getList(); page.state.openForm('create')
  assert.deepEqual(requests, []); assert.deepEqual(opens, [])
  assert.match(page.errors.join(' ') + page.state.errorMessage.value, /进入.*仓库/)
})

test('仓内列表切换到无仓或其他仓，旧列表和详情响应均不能覆盖', async t => {
  const pending = [], detailPending = []
  const page = setup({ props: { warehouseId: W1 }, api: {
    getOutboundPage: params => new Promise(resolve => pending.push({ warehouseId: params.warehouseId, resolve })),
    getOutbound: id => new Promise(resolve => detailPending.push({ id, resolve }))
  } }, 'index'); t.after(page.stop)
  const first = page.state.getList(), detailFirst = page.state.openDetail('10')
  page.props.warehouseId = undefined; await vue.nextTick()
  pending[0].resolve({ list: [{ id: '10', outboundNo: '旧仓出库' }], total: 1 })
  detailPending[0].resolve({ id: '10', items: [] })
  await first; await detailFirst
  assert.deepEqual(page.state.list.value, []); assert.equal(page.state.total.value, 0)
  assert.equal(page.state.detail.value, undefined); assert.equal(page.state.detailVisible.value, false)
  page.props.warehouseId = W2; await vue.nextTick()
  assert.equal(pending.at(-1).warehouseId, W2)
  pending.at(-1).resolve({ list: [{ id: '20', outboundNo: '当前仓出库' }], total: 1 }); await vue.nextTick(); await vue.nextTick()
  assert.equal(page.state.list.value[0].id, '20')
})
