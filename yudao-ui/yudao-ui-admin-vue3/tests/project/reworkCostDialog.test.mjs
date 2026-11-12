import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { JSDOM } from '../../../../mobile-h5/node_modules/jsdom/lib/api.js'
import ts from 'typescript'
import { parse, compileScript } from 'vue/compiler-sfc'
const dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'http://127.0.0.1:5173' })
for (const key of ['window','document','navigator','HTMLElement','HTMLInputElement','HTMLTextAreaElement','Element','SVGElement','Node','NodeFilter','MutationObserver','Event','CustomEvent','FocusEvent','KeyboardEvent','MouseEvent','getComputedStyle']) Object.defineProperty(globalThis, key, { value: dom.window[key], configurable: true })
test.after(() => dom.window.close())
globalThis.requestAnimationFrame = callback => setTimeout(callback, 0)
globalThis.cancelAnimationFrame = clearTimeout
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} }
const vue = await import('vue')
const { default: ElementPlus } = await import('element-plus')
const require = createRequire(import.meta.url), root = new URL('../../src/', import.meta.url)
let state, allowed = true, failing = false, payload, saved = 0
const api = { reviseCost: async (id, data) => { payload = { id, data }; if (failing) throw new Error('SQL stack'); return true } }
const dependencies = {
  '@/utils/is': { isNumber: value => typeof value === 'number' },
  '@/utils/permission': { checkPermi: () => allowed },
  '@/api/project/quality/reworkRecord': { ProjectReworkRecordApi: api }
}
function evaluate(source) {
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
  const module = { exports: {} }, names = ['useSlots','computed','useAttrs','ref','unref','watch','nextTick','reactive']
  new Function('require','module','exports','useMessage',...names,code)(name => dependencies[name] || (name === 'vue' ? vue : require(name)), module, module.exports, () => ({ success() { saved++ } }), ...names.map(name => vue[name]))
  return module.exports
}
dependencies['@/utils/propTypes'] = evaluate(readFileSync(new URL('utils/propTypes.ts', root), 'utf8'))
const actual = evaluate(readFileSync(new URL('views/project/reworkRecord/useReworkCostForm.ts', root), 'utf8'))
dependencies['./useReworkCostForm'] = { ...actual, useReworkCostForm: (...args) => { state = actual.useReworkCostForm(...args); return state } }
function component(path) {
  const { descriptor } = parse(readFileSync(new URL(path, root), 'utf8'), { filename: path })
  return evaluate(compileScript(descriptor, { id: path, inlineTemplate: true }).content).default
}
const Dialog = component('components/Dialog/src/Dialog.vue')
const Form = component('views/project/reworkRecord/ReworkCostForm.vue')
const flush = async () => { await vue.nextTick(); await new Promise(resolve => setTimeout(resolve, 40)); await vue.nextTick() }
test('PC实际更正弹窗：字段、保存保护、失败保留与成功提交原值', async () => {
  const target = document.createElement('div'); document.body.append(target)
  const app = vue.createApp(Form); app.use(ElementPlus); app.component('Dialog', Dialog)
  app.component('Icon', { props: ['icon'], setup: props => () => vue.h('button', { 'data-icon': props.icon }, props.icon) })
  const instance = app.mount(target)
  try {
    const row = { id: '9223372036854775806', status: 'pending_recheck', costAmount: '200.00', feeDate: '2099-01-01' }
    allowed = false; instance.open(row); await flush(); assert.equal(state.visible.value, false)
    allowed = true; instance.open(row); await flush()
    for (const label of ['返工工费', '工费日期', '更正原因']) assert.ok(document.body.textContent.includes(label))
    state.form.costAmount = '250'; state.form.reason = '核准调整'
    state.saving.value = true; await flush()
    document.querySelector('[data-icon="ep:close"]').dispatchEvent(new MouseEvent('click', { bubbles: true }))
    await flush(); assert.equal(state.visible.value, true)
    state.saving.value = false
    state.form.feeDate = '2000-01-01'; await state.save(); assert.equal(payload, undefined)
    state.form.feeDate = '2099-01-01'; failing = true; await state.save(); await flush()
    assert.equal(state.visible.value, true); assert.equal(state.form.costAmount, '250'); assert.equal(saved, 0)
    assert.ok(document.body.textContent.includes('返工工费更正失败')); assert.ok(!document.body.textContent.includes('SQL'))
    failing = false; await state.save()
    assert.equal(payload.data.expectedAmount, '200.00'); assert.equal(payload.data.costAmount, '250')
    assert.equal(payload.data.expectedFeeDate, '2099-01-01'); assert.equal(saved, 1)
    assert.equal(state.visible.value, false)
  } finally { app.unmount(); target.remove() }
})

test('PC旧单笔更正打开后父记录被重新查询为已作废时禁止提交', async () => {
  payload = undefined; saved = 0; failing = false; allowed = true
  const latest = vue.ref({ id: '9223372036854775806', status: 'pending_recheck' })
  const target = document.createElement('div'); document.body.append(target)
  const app = vue.createApp(Form, { canWrite: id => id !== latest.value.id || latest.value.status !== 'voided' })
  app.use(ElementPlus); app.component('Dialog', Dialog)
  app.component('Icon', { props: ['icon'], setup: () => () => vue.h('span') })
  const instance = app.mount(target)
  try {
    instance.open({ ...latest.value, costAmount: '100.00', feeDate: '2099-01-01' }); await flush()
    state.form.costAmount = '120.00'; state.form.reason = '核准'
    latest.value = { ...latest.value, status: 'voided' }; await flush()
    await state.save(); await flush()
    assert.equal(payload, undefined); assert.equal(saved, 0)
    assert.ok(document.body.textContent.includes('已作废'))
  } finally { app.unmount(); target.remove() }
})
