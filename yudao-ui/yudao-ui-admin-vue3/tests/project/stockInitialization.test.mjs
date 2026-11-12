import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import { toScaledQuantity } from '../../src/views/project/shared/quantity.mjs'

const root = new URL('../../src/', import.meta.url)
const read = path => { const file = new URL(path, root); assert.ok(existsSync(file), `PH2-035初始化源码尚未实现：${path}`); return readFileSync(file, 'utf8') }
const evaluate = (source, bindings = {}) => {
  const code = ts.transpileModule(source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, ''), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const A = '9223372036854775806', B = '9223372036854775805'
const input = { warehouseId: A, materialId: B, quantity: '3.0000', unitPrice: '1.23456789' }
const response = { ...input, initializationId: '9223372036854775804', batchId: '9223372036854775803', stockLedgerId: '9223372036854775802', amount: '3.703703670000', operatorUserId: '186', operateTime: [2026, 10, 26, 18, 0, 0] }
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { resolve, promise } }
const decimals = () => evaluate(read('utils/stockInitializationDecimal.ts'), { toScaledQuantity })
const api = request => { const helpers = decimals(); return { ...helpers, ...evaluate(read('api/project/warehouse/initialization.ts'), {
  request, ...helpers,
  ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }),
  ...evaluate(read('utils/dateDisplay.ts'))
}) } }
const permissions = ['project:stock-initialization:create', 'project:material:query']
function form(options = {}) {
  const module = api({ post: options.post || (async () => response) })
  const { descriptor } = parse(read('views/project/warehouse/StockInitializationForm.vue'))
  const script = compileScript(descriptor, { id: 'initialization' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'StockInitializationForm.vue', id: 'initialization', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const allowed = new Set(options.permissions || permissions)
  const props = vue.reactive({ warehouseId: A }), events = [], successes = [], confirmations = [], logs = [], unmounts = []
  const MaterialSelect = vue.defineComponent({ setup: () => () => vue.h('div', { 'data-material-select': true }) })
  const scope = vue.effectScope()
  const bindings = {
    ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key))),
    _defineComponent: vue.defineComponent, ...module, MaterialSelect,
    checkPermi: keys => keys.some(key => allowed.has(key)),
    useMessage: () => ({ success: text => successes.push(text), confirm: (...args) => { confirmations.push(args); return options.confirm ? options.confirm(...args) : Promise.resolve('confirm') } }),
    onBeforeUnmount: cb => unmounts.push(cb),
    ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }),
    ...evaluate(read('views/project/warehouse/warehouseError.ts'), { console: { error: (...args) => logs.push(args) } }),
    console: { error: (...args) => logs.push(args) }
  }
  const component = evaluate(script.content, bindings).default
  const state = scope.run(() => component.setup(props, { expose() {}, emit: (...args) => events.push(args) }))
  const rendered = { exports: {} }
  const renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(rendered, rendered.exports, () => vue)
  const render = async () => {
    const app = vue.createSSRApp({ setup: () => state, render: rendered.exports.render })
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    for (const name of ['ElForm', 'ElFormItem', 'ElDescriptions', 'ElDescriptionsItem']) app.component(name, passthrough)
    app.component('Dialog', vue.defineComponent({ props: ['modelValue'], setup: (props, ctx) => () => props.modelValue ? vue.h('section', [...(ctx.slots.default?.() || []), ...(ctx.slots.footer?.() || [])]) : null }))
    app.component('ElButton', vue.defineComponent({ setup: (_, ctx) => () => vue.h('button', ctx.slots.default?.()) }))
    app.component('ElInput', vue.defineComponent({ props: ['modelValue'], setup: props => () => vue.h('input', { value: props.modelValue }) }))
    app.component('ElAlert', vue.defineComponent({ props: ['title'], setup: props => () => vue.h('p', props.title) }))
    app.component('MaterialSelect', MaterialSelect)
    app.directive('loading', {})
    return renderToString(app)
  }
  const fill = () => { Object.assign(state.form, { materialId: B, quantity: '3.0000', unitPrice: '1.23456789' }); state.selectMaterial({ id: B, materialName: '轴承', unit: '个', specModel: 'A型', referencePrice: '999' }) }
  return { state, props, allowed, events, successes, confirmations, logs, render, fill, dispose: () => { unmounts.forEach(cb => cb()); scope.stop() } }
}

test('初始化API只发送四个字符串字段，精确核对返回事实及完整乘积', async () => {
  const calls = []
  const m = api({ post: async request => { calls.push(request); return response } })
  const result = await m.StockInitializationApi.confirm({ ...input, operatorUserId: '999', amount: '1', status: 0 })
  assert.deepEqual(calls, [{ url: '/project/stock-initialization/confirm', data: input, suppressBusinessError: true }])
  assert.deepEqual(result, response)
  assert.equal(m.formatInitializationAmount(response.amount), '3.70')
  assert.equal(m.formatInitializationAmount('3.705000000000'), '3.71')
  assert.equal(m.formatInitializationAmount('0.005000000000'), '0.01')
  assert.equal(m.formatInitializationAmount('0.004999999999'), '0.00')
  assert.equal(m.formatInitializationAmount('999999999999999999999999999999.999999999999'), '1000000000000000000000000000000.00')
})

test('数量18,4和单价24,8均正数，非法值请求前拒绝且不截断', async () => {
  let calls = 0
  const m = api({ post: async () => { calls++; return response } })
  const invalid = [
    { quantity: '' }, { quantity: '0' }, { quantity: '-1' }, { quantity: '1.00001' }, { quantity: '100000000000000' }, { quantity: 3 },
    { unitPrice: '' }, { unitPrice: '0.00000000' }, { unitPrice: '-1' }, { unitPrice: '1.123456789' }, { unitPrice: '10000000000000000' }, { unitPrice: 1.23456789 }, { unitPrice: '1e3' },
    { warehouseId: '0' }, { warehouseId: '9223372036854775808' }, { materialId: 9223372036854776000 }
  ]
  for (const override of invalid) await assert.rejects(m.StockInitializationApi.confirm({ ...input, ...override }), /首次库存初始化失败/)
  assert.equal(calls, 0)
  assert.deepEqual(m.normalizeInitializationInput({ ...input, quantity: '99999999999999.9999', unitPrice: '9999999999999999.99999999' }), { ...input, quantity: '99999999999999.9999', unitPrice: '9999999999999999.99999999' })
})

test('假成功、丢精度、错误仓物料或数量价格金额及缺失操作者时间全部拒绝', async () => {
  const invalid = [false, null, {}, { ...response, initializationId: 1 }, { ...response, batchId: '' }, { ...response, warehouseId: '1' }, { ...response, materialId: '1' }, { ...response, quantity: '2.0000' }, { ...response, unitPrice: '1.23' }, { ...response, amount: '3.70' }, { ...response, operatorUserId: '' }, { ...response, operateTime: null }]
  for (const result of invalid) {
    const m = api({ post: async () => result })
    await assert.rejects(m.StockInitializationApi.confirm(input), /未确认初始化结果/)
  }
})

test('表单复用物料选择且不套参考价，不让用户输入仓库标识或操作者时间', async () => {
  const view = form()
  view.state.open()
  view.state.form.materialId = B
  view.state.selectMaterial({ id: B, materialName: '轴承', unit: '个', referencePrice: '999.99' })
  assert.equal(view.state.form.unitPrice, '')
  const html = await view.render()
  assert.match(html, /data-material-select/)
  assert.match(html, /初始数量|初始单价/)
  assert.doesNotMatch(html, /9223372036854775806|operatorUserId|operateTime/)
  assert.equal((html.match(/<input/g) || []).length, 2)
  view.dispose()
})

test('初始化独立权限及物料查看权限不互相替代，缺权限不挂载物料查询或提交', async () => {
  for (const allowed of [[], ['project:warehouse:update', 'project:material:query'], ['project:stock-initialization:create']]) {
    let calls = 0
    const view = form({ permissions: allowed, post: async () => { calls++; return response } })
    view.state.open(); view.fill(); await view.state.submitForm()
    assert.equal(calls, 0)
    assert.match(view.state.error.value, /权限/)
    if (!allowed.includes('project:material:query')) assert.doesNotMatch(await view.render(), /data-material-select/)
    view.dispose()
  }
})

test('表单校验失败保留输入，不打开确认或发送请求', async () => {
  let calls = 0
  const view = form({ post: async () => { calls++; return response } })
  view.state.open(); view.fill(); view.state.form.quantity = '0'; await view.state.submitForm()
  assert.match(view.state.error.value, /初始数量/)
  assert.equal(view.state.form.quantity, '0')
  assert.equal(calls, 0); assert.equal(view.confirmations.length, 0)
  view.dispose()
})

test('确认取消或关闭不发请求；确认及提交忙碌期间防重复', async () => {
  for (const reason of ['cancel', 'close']) {
    let calls = 0
    const view = form({ confirm: async () => { throw reason }, post: async () => { calls++; return response } })
    view.state.open(); view.fill(); await view.state.submitForm()
    assert.equal(calls, 0); assert.equal(view.state.saving.value, false)
    assert.equal(view.state.visible.value, true); assert.equal(view.state.form.unitPrice, input.unitPrice)
    assert.deepEqual(view.successes, []); assert.deepEqual(view.events, [])
    view.dispose()
  }
  const confirm = deferred(), posted = deferred(), calls = []
  const view = form({ confirm: () => confirm.promise, post: async data => { calls.push(data); return posted.promise } })
  view.state.open(); view.fill()
  const pending = view.state.submitForm(); await view.state.submitForm()
  assert.equal(view.confirmations.length, 1); assert.equal(calls.length, 0)
  confirm.resolve('confirm'); await new Promise(resolve => setImmediate(resolve)); await view.state.submitForm()
  assert.equal(calls.length, 1); assert.equal(view.state.saving.value, true)
  posted.resolve(response); await pending
  assert.equal(view.state.saving.value, false); assert.equal(view.state.visible.value, false)
  assert.deepEqual(view.events, [['success', A]])
  assert.match(view.successes[0], /首次库存初始化成功/)
  view.dispose()
})

test('确认后权限撤销阻断请求，输入在确认后篡改不会改写已确认payload', async () => {
  const confirm = deferred(); let calls = 0
  const revoked = form({ confirm: () => confirm.promise, post: async () => { calls++; return response } })
  revoked.state.open(); revoked.fill(); const pending = revoked.state.submitForm()
  revoked.allowed.delete('project:stock-initialization:create'); confirm.resolve('confirm'); await pending
  assert.equal(calls, 0); assert.match(revoked.state.error.value, /权限/); revoked.dispose()
  const second = deferred(), sent = []
  const view = form({ confirm: () => second.promise, post: async request => { sent.push(request.data); return response } })
  view.state.open(); view.fill(); const next = view.state.submitForm()
  Object.assign(view.state.form, { warehouseId: '1', quantity: '999', unitPrice: '888' })
  second.resolve('confirm'); await next
  assert.deepEqual(sent, [input]); view.dispose()
})

test('切仓清除旧输入并取消待确认，旧提交迟到响应不能关闭新仓表单或触发刷新', async () => {
  const confirm = deferred(); let calls = 0
  const waiting = form({ confirm: () => confirm.promise, post: async () => { calls++; return response } })
  waiting.state.open(); waiting.fill(); const oldConfirm = waiting.state.submitForm()
  waiting.props.warehouseId = B; await vue.nextTick()
  assert.equal(waiting.state.visible.value, false)
  assert.equal(waiting.state.form.materialId, ''); assert.equal(waiting.state.form.unitPrice, '')
  confirm.resolve('confirm'); await oldConfirm; assert.equal(calls, 0); waiting.dispose()
  const post = deferred()
  const view = form({ post: () => post.promise })
  view.state.open(); view.fill(); const oldPost = view.state.submitForm()
  await new Promise(resolve => setImmediate(resolve))
  view.props.warehouseId = B; await vue.nextTick(); view.state.open(); view.state.form.quantity = '2'
  post.resolve(response); await oldPost
  assert.equal(view.state.visible.value, true); assert.equal(view.state.form.quantity, '2')
  assert.deepEqual(view.events, []); assert.deepEqual(view.successes, [])
  view.dispose()
})

test('网络/后端拒绝及错误响应保留输入并中文显示失败，不暴露技术堆栈或假成功', async () => {
  for (const failure of [new Error('Network Error'), new Error('java.lang.IllegalStateException: internal trace'), false]) {
    const view = form({ post: async () => { if (failure instanceof Error) throw failure; return failure } })
    view.state.open(); view.fill(); await view.state.submitForm()
    assert.equal(view.state.visible.value, true); assert.equal(view.state.form.unitPrice, input.unitPrice)
    assert.match(view.state.error.value, /首次库存初始化失败/)
    assert.doesNotMatch(view.state.error.value, /Network Error|java\.lang|internal trace/)
    assert.deepEqual(view.successes, []); assert.deepEqual(view.events, []); assert.equal(view.logs.length, 1)
    view.dispose()
  }
})


test('有限后端业务拒绝经过真实axios业务错误链仍展示明确原因', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  for (const reason of ['所选仓库物料已有库存业务记录，不能重复初始化', '重复确认的数量或单价与首次确认不一致', '初始化来源记录不完整或关联不一致，请核对', '库存余额异常，请核对后再初始化', '库存记录精度与确认金额不一致，请完成初始化精度迁移后重试', '所选仓库已停用']) for (const transform of [false, true]) {
    const view = form({ post: async () => { throw new Error(transform ? getBusinessErrorMessage(`库存初始化失败：${reason}`) : `库存初始化失败：${reason}`) } })
    view.state.open(); view.fill(); await view.state.submitForm()
    assert.equal(view.state.error.value, `首次库存初始化失败：${reason}`)
    assert.equal(view.logs.length, 1); assert.deepEqual(view.events, [])
    view.dispose()
  }
})


test('实际错误链仍拒绝附带技术原文或额外后缀的初始化原因', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  for (const raw of ['库存初始化失败：库存余额异常，请核对后再初始化\n at internal.Service', '库存初始化失败：库存余额异常，请核对后再初始化 当前数据没有变化，请根据提示调整后重试。java.lang.Trace']) {
    const view = form({ post: async () => { throw new Error(getBusinessErrorMessage(raw)) } })
    view.state.open(); view.fill(); await view.state.submitForm()
    assert.equal(view.state.error.value, '首次库存初始化失败：服务暂时不可用，请稍后重试')
    assert.deepEqual(view.events, []); assert.deepEqual(view.successes, [])
    view.dispose()
  }
})
