import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { JSDOM } from '../../../../mobile-h5/node_modules/jsdom/lib/api.js'
import ts from 'typescript'
import { parse, compileScript } from 'vue/compiler-sfc'

const dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'http://127.0.0.1:5173' })
for (const key of ['window', 'document', 'navigator', 'HTMLElement', 'HTMLInputElement', 'HTMLTextAreaElement', 'Element', 'SVGElement', 'Node', 'NodeFilter', 'MutationObserver', 'Event', 'CustomEvent', 'FocusEvent', 'KeyboardEvent', 'MouseEvent', 'getComputedStyle']) Object.defineProperty(globalThis, key, { value: dom.window[key], configurable: true })
globalThis.requestAnimationFrame = callback => setTimeout(callback, 0)
globalThis.cancelAnimationFrame = clearTimeout
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} }
test.after(() => dom.window.close())
const vue = await import('vue')
const { default: ElementPlus } = await import('element-plus')
const require = createRequire(import.meta.url), root = new URL('../../src/', import.meta.url)
let allowed = true, saved = 0, failing = false, finishResult = true, messageSuccesses = 0, payloads = [], state
const row = { id: '9223372036854775806', reworkId: '8', projectId: '3', costAmount: '200.00', feeDate: '2099-01-01', laborMonth: '2099-01', remark: '当月实际工费', creatorName: '张师傅', createTime: '2099-01-02 10:00:00' }
const api = {
  laborPage: async () => ({ list: [row], total: 1 }),
  createLabor: async (id, data) => { payloads.push({ type: 'create', id, data }); if (failing) throw new Error('SQL stack'); return row.id },
  reviseLabor: async (id, data) => { payloads.push({ type: 'revise', id, data }); return true },
  getReworkPage: async () => ({ list: [{ id: '8', reworkNo: 'RW-008', status: 'rectifying', roundNo: 1, customData: { 工序: '精加工' } }], total: 1 }),
  finishRework: async (id, data) => { payloads.push({ type: 'finish', id, data }); return finishResult }
}
const dependencies = {
  '@/api/project/quality/reworkRecord': { ProjectReworkRecordApi: api },
  '@/utils/permission': { checkPermi: () => allowed },
  '@/utils/numberDisplay': { formatDecimalDisplay: value => String(value ?? '-') },
  '@/views/project/shared/confirmProjectAction.mjs': { confirmProjectAction: async () => true },
  'element-plus/es/locale/lang/zh-cn': { __esModule: true, default: require('element-plus/lib/locale/lang/zh-cn.js').default }
}
function evaluate(source) {
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
  const module = { exports: {} }, names = ['ref', 'reactive', 'computed', 'watch', 'onMounted', 'onBeforeUnmount']
  new Function('require', 'module', 'exports', 'useMessage', ...names, code)(name => dependencies[name] || (name === 'vue' ? vue : require(name)), module, module.exports, () => ({ success() { messageSuccesses++ }, confirm: async () => true }), ...names.map(name => vue[name]))
  return module.exports
}
dependencies['@/utils/dateDisplay'] = evaluate(readFileSync(new URL('utils/dateDisplay.ts', root), 'utf8'))
dependencies['./useReworkCostForm'] = evaluate(readFileSync(new URL('views/project/reworkRecord/useReworkCostForm.ts', root), 'utf8'))
const actual = evaluate(readFileSync(new URL('views/project/reworkRecord/useReworkLabor.ts', root), 'utf8'))
dependencies['./useReworkLabor'] = { useReworkLabor: (...args) => { state = actual.useReworkLabor(...args); return state } }
function component(path) {
  const { descriptor } = parse(readFileSync(new URL(path, root), 'utf8'), { filename: path })
  return evaluate(compileScript(descriptor, { id: path, inlineTemplate: true }).content).default
}
const Monthly = component('views/project/reworkRecord/ReworkLaborRecords.vue')
dependencies['./ReworkLaborRecords.vue'] = { __esModule: true, default: Monthly }
dependencies['./ReworkCostForm.vue'] = { __esModule: true, default: { setup(_, { expose }) { expose({ open() {} }); return () => null } } }
const Page = component('views/project/reworkRecord/index.vue')
const flush = async () => { await vue.nextTick(); await new Promise(resolve => setTimeout(resolve, 0)); await vue.nextTick() }
function configure(app) {
  app.use(ElementPlus)
  app.directive('hasPermi', {})
  app.component('Icon', { setup: () => () => vue.h('span') })
}
function mountPage(target) {
  const app = vue.createApp(Page); configure(app)
  app.component('Dialog', { props: ['modelValue', 'title'], setup: (props, { slots }) => () => props.modelValue ? vue.h('section', { 'data-dialog': props.title }, [slots.default?.(), slots.footer?.()]) : null })
  app.component('ContentWrap', { setup: (_, { slots }) => () => vue.h('section', slots.default?.()) })
  app.component('ProjectSelect', { setup: () => () => null })
  app.component('UploadFile', { props: ['modelValue'], emits: ['update:modelValue'], setup: (props, { emit }) => () => vue.h('button', { type: 'button', 'data-upload': true, onClick: () => emit('update:modelValue', ['https://example.test/rework-proof.pdf']) }, `返工附件上传 ${(props.modelValue || []).join(' ')}`) })
  app.component('CustomFieldsEditor', { setup: () => () => null })
  app.component('Pagination', { setup: () => () => null })
  app.mount(target)
  return app
}
const button = (root, text) => {
  const result = [...root.querySelectorAll('button')].find(element => element.textContent.trim() === text)
  assert.ok(result, `缺少按钮 ${text}`); return result
}
const fill = async (root, label, value) => {
  const item = [...root.querySelectorAll('.el-form-item')].find(element => element.querySelector('label')?.textContent.includes(label))
  const input = item?.querySelector('input,textarea'); assert.ok(input, `缺少输入 ${label}`)
  input.value = value; input.dispatchEvent(new Event('input', { bubbles: true })); await flush()
}

test('PC 实际月度组件挂载：行内上报失败保留、原键重试和已完成明细更正', { timeout: 20000 }, async () => {
  allowed = true; saved = 0; failing = false; payloads = []
  const props = vue.reactive({ record: { id: '8', status: 'rectifying' } })
  const target = document.createElement('div'); document.body.append(target)
  const app = vue.createApp({ setup: () => () => vue.h(Monthly, { record: props.record, onSaved: () => { saved++ } }) }); configure(app); app.mount(target)
  try {
    await flush(); await flush()
    for (const text of ['2099-01', '200.00', '张师傅', '当月实际工费', '2099-01-02 10:00:00']) assert.ok(target.textContent.includes(text), text)
    assert.ok(!target.textContent.includes(row.id))
    button(target, '上报工费').click(); await flush()
    await fill(target, '实际工费（元）', '9999999999999999.99')
    state.createForm.feeDate = '2099-02-01'; await fill(target, '工费备注', '第二个月实际')
    failing = true; button(target, '保存工费').click(); await flush()
    assert.match(target.textContent, /返工工费上报失败/); assert.doesNotMatch(target.textContent, /SQL/)
    assert.equal(state.createForm.costAmount, '9999999999999999.99'); assert.equal(saved, 0)
    failing = false; button(target, '保存工费').click(); await flush(); await flush()
    assert.deepEqual(payloads[1].data, payloads[0].data); assert.equal(saved, 1)
    props.record.status = 'recheck_qualified'; await flush()
    assert.ok(![...target.querySelectorAll('button')].some(element => element.textContent.trim() === '上报工费'))
    button(target, '更正').click(); await flush()
    await fill(target, '更正后工费（元）', '250.00'); await fill(target, '更正原因', '核准月度实际金额')
    button(target, '保存更正').click(); await flush(); await flush()
    assert.equal(payloads[2].type, 'revise'); assert.equal(payloads[2].id, row.id)
    assert.equal(payloads[2].data.expectedAmount, '200.00'); assert.equal(saved, 2)
  } finally { app.unmount(); target.remove() }
})

test('PC 实际返工页面完成动作只发送完成事实，保留已有只读自定义字段', { timeout: 20000 }, async () => {
  payloads = []
  const target = document.createElement('div'); document.body.append(target)
  const app = mountPage(target)
  try {
    await flush(); await flush(); button(target, '完成返工').click(); await flush()
    const dialog = target.querySelector('[data-dialog="完成返工"]'); assert.ok(dialog)
    assert.ok(dialog.textContent.includes('返工附件')); assert.ok(dialog.textContent.includes('完成备注'))
    assert.ok(!dialog.querySelector('.el-date-editor'))
    await fill(dialog, '完成备注', '整改完成'); button(dialog, '确认完成').click(); await flush(); await flush()
    const finish = payloads.find(payload => payload.type === 'finish'); assert.ok(finish)
    assert.deepEqual(finish.data, { attachmentUrls: [], customData: { 工序: '精加工' }, remark: '整改完成' })
    assert.equal('costAmount' in finish.data, false); assert.equal('feeDate' in finish.data, false)
  } finally { app.unmount(); target.remove() }
})

for (const response of [false, null]) test(`PC 实际父页完成响应${response}拒绝假成功并保留完成表单`, { timeout: 20000 }, async () => {
  payloads = []; messageSuccesses = 0; finishResult = response
  const target = document.createElement('div'); document.body.append(target)
  const app = mountPage(target)
  try {
    await flush(); await flush(); button(target, '完成返工').click(); await flush()
    const dialog = target.querySelector('[data-dialog="完成返工"]'); assert.ok(dialog)
    dialog.querySelector('[data-upload]').click(); await flush(); await fill(dialog, '完成备注', '保留整改说明')
    button(dialog, '确认完成').click(); await flush(); await flush()
    const retained = target.querySelector('[data-dialog="完成返工"]')
    assert.ok(retained, '服务未确认成功时完成表单应继续显示')
    assert.match(retained.textContent, /返工完成失败/); assert.ok(retained.textContent.includes('rework-proof.pdf'))
    assert.equal(retained.querySelector('textarea').value, '保留整改说明'); assert.equal(messageSuccesses, 0)
    assert.deepEqual(payloads[0].data.customData, { 工序: '精加工' })
    finishResult = true; button(retained, '确认完成').click(); await flush(); await flush()
    assert.deepEqual(payloads[1].data, payloads[0].data); assert.equal(messageSuccesses, 1)
    assert.equal(target.querySelector('[data-dialog="完成返工"]'), null)
  } finally { app.unmount(); target.remove(); finishResult = true }
})

test('PC 实际挂载明确放弃更正动作：100冲突后按最新120重填且使用新键', { timeout: 20000 }, async () => {
  const oldPage = api.laborPage, oldRevise = api.reviseLabor
  let effective = { ...row, costAmount: '100.00' }, changed = 0
  payloads = []; allowed = true
  api.laborPage = async () => ({ list: [{ ...effective }], total: 1 })
  api.reviseLabor = async (id, data) => {
    payloads.push({ id, data })
    if (data.expectedAmount !== effective.costAmount) throw new Error('返工工费更正失败：当前金额已变化，请刷新后重试')
    effective = { ...effective, costAmount: data.costAmount }; return true
  }
  const target = document.createElement('div'); document.body.append(target)
  const app = vue.createApp({ setup: () => () => vue.h(Monthly, { record: { id: '8', status: 'pending_recheck' }, onSaved: () => { changed++ } }) }); configure(app); app.mount(target)
  try {
    await flush(); button(target, '更正').click(); await flush()
    await fill(target, '更正后工费（元）', '130.00'); await fill(target, '更正原因', '核准')
    effective = { ...effective, costAmount: '120.00' }
    button(target, '保存更正').click(); await flush(); const original = payloads[0].data
    assert.match(target.textContent, /当前金额已变化/)
    await state.load(); button(target, '保存更正').click(); await flush()
    assert.deepEqual(payloads[1].data, original)
    button(target, '放弃本次更正，按最新值重新填写').click(); await flush(); await flush()
    assert.equal(state.reviseForm.costAmount, '120.00')
    await fill(target, '更正后工费（元）', '130.00'); await fill(target, '更正原因', '核准最新值')
    button(target, '保存更正').click(); await flush(); await flush()
    assert.equal(payloads[2].data.expectedAmount, '120.00'); assert.notEqual(payloads[2].data.requestId, original.requestId)
    assert.equal(changed, 1)
  } finally { app.unmount(); target.remove(); api.laborPage = oldPage; api.reviseLabor = oldRevise }
})

test('PC 实际月费组件作废后保留读取并隐藏已打开新增和更正表单', { timeout: 20000 }, async () => {
  allowed = true; payloads = []
  const props = vue.reactive({ record: { id: '8', status: 'rectifying' } })
  const target = document.createElement('div'); document.body.append(target)
  const app = vue.createApp({ setup: () => () => vue.h(Monthly, { record: props.record }) }); configure(app); app.mount(target)
  try {
    await flush(); button(target, '上报工费').click(); await flush()
    state.createForm.costAmount = '100'; state.createForm.feeDate = '2099-01-01'
    state.openRevise(row); state.reviseForm.reason = '核准'; await flush()
    props.record.status = 'voided'; await flush()
    assert.match(target.textContent, /已作废/); assert.ok(target.textContent.includes('200.00'))
    assert.equal(target.querySelector('form'), null)
    assert.ok(![...target.querySelectorAll('button')].some(element => ['上报工费', '更正', '保存更正'].includes(element.textContent.trim())))
    await state.create(); await state.revise(); assert.equal(payloads.length, 0)
    await state.load(); assert.equal(state.rows.value.length, 1)
  } finally { app.unmount(); target.remove() }
})

for (const moment of ['beforeSubmit', 'duringConfirm']) test(`PC 实际父页已打开完成后作废拦截提交-${moment}`, { timeout: 20000 }, async () => {
  const oldPage = api.getReworkPage, oldConfirm = dependencies['@/views/project/shared/confirmProjectAction.mjs'].confirmProjectAction
  const record = vue.reactive({ id: '8', reworkNo: 'RW-008', status: 'rectifying', roundNo: 1 })
  api.getReworkPage = async () => ({ list: [record], total: 1 }); payloads = []; messageSuccesses = 0
  const target = document.createElement('div'); document.body.append(target); const app = mountPage(target)
  try {
    await flush(); button(target, '完成返工').click(); await flush()
    const submit = button(target.querySelector('[data-dialog="完成返工"]'), '确认完成')
    if (moment === 'beforeSubmit') {
      record.status = 'voided'; await flush()
      assert.match(target.textContent, /已作废/)
      submit.click()
    } else {
      dependencies['@/views/project/shared/confirmProjectAction.mjs'].confirmProjectAction = async () => { record.status = 'voided'; return true }
      submit.click()
    }
    await flush(); await flush()
    assert.equal(payloads.filter(value => value.type === 'finish').length, 0)
    assert.equal(messageSuccesses, 0)
  } finally { app.unmount(); target.remove(); api.getReworkPage = oldPage; dependencies['@/views/project/shared/confirmProjectAction.mjs'].confirmProjectAction = oldConfirm }
})

test('PC 实际父页查询同ID从字符串换为数字后已作废仍拦截旧更正', { timeout: 20000 }, async () => {
  const oldPage = api.getReworkPage, oldRevise = api.reviseCost
  const costModule = dependencies['./useReworkCostForm'], oldCostHook = costModule.useReworkCostForm
  const legacyModule = dependencies['./ReworkCostForm.vue'], oldLegacy = legacyModule.default
  let legacyState, current = { id: '8', reworkNo: 'RW-008', status: 'pending_recheck', costAmount: '100.00', feeDate: '2099-01-01', roundNo: 1 }
  costModule.useReworkCostForm = (...args) => { legacyState = oldCostHook(...args); return legacyState }
  legacyModule.default = component('views/project/reworkRecord/ReworkCostForm.vue')
  api.getReworkPage = async () => ({ list: [{ ...current }], total: 1 })
  api.reviseCost = async (id, data) => { payloads.push({ id, data }); return true }; payloads = []; allowed = true
  const target = document.createElement('div'); document.body.append(target); const app = mountPage(target)
  try {
    await flush(); button(target, '更正工费').click(); await flush()
    const dialog = target.querySelector('[data-dialog="更正返工工费"]'); assert.ok(dialog)
    await fill(dialog, '返工工费', '120.00'); await fill(dialog, '更正原因', '核准')
    current = { ...current, id: 8, status: 'voided' }
    button(target, '搜索').click(); await flush(); await flush()
    await legacyState.save(); await flush()
    assert.equal(payloads.length, 0)
    assert.match(target.querySelector('[data-dialog="更正返工工费"]').textContent, /已作废/)
  } finally {
    app.unmount(); target.remove(); api.getReworkPage = oldPage; api.reviseCost = oldRevise
    costModule.useReworkCostForm = oldCostHook; legacyModule.default = oldLegacy
  }
})
