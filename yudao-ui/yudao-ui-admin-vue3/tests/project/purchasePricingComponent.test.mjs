import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import ts from 'typescript'
import * as vue from 'vue'
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const load = (file, dependencies = {}) => {
 const descriptor = compiler.parse(readFileSync(new URL('../../src/' + file, import.meta.url), 'utf8')).descriptor
 const script = compiler.compileScript(descriptor, { id: 'pricing-test' })
 const template = compiler.compileTemplate({ source: descriptor.template.content, filename: file, id: 'pricing-test', compilerOptions: { bindingMetadata: script.bindings } })
 assert.deepEqual(template.errors, [])
 const mod = { exports: {} }
 const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
 new Function('require', 'exports', 'useMessage', code)(id => id === 'vue' ? { ...vue, onBeforeUnmount() {} } : dependencies[id] || { __esModule: true, default: {} }, mod.exports, () => ({ warning() {}, confirm: async () => {}, success() {} }))
 return mod.exports.default
}
const pricing = readFileSync(new URL('../../src/views/project/planApproval/purchaseItems.ts', import.meta.url), 'utf8').replace(/^import.*$/gm, '')
const helpers = { exports: {} }
new Function('exports', ts.transpileModule(pricing, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(helpers.exports)
const row = { id: '11', ownerType: 'COMPANY', materialId: '9', qty: '3', unitPrice: '1.23' }
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { promise, resolve } }
function editor(save, get) {
 const component = load('views/project/approval/PurchasePricing.vue', { '@/api/project/planApproval': { ProjectPlanApprovalApi: { savePurchasePricing: save } }, '@/api/project/approval': { ProjectApprovalApi: { getDetail: get } }, '../planApproval/purchaseItems': helpers.exports })
 const props = vue.reactive({ items: [row], taskId: 't1', processInstanceId: 'p1', enabled: true })
 const emitted = []
 const state = component.setup(props, { expose() {}, emit(...args) { emitted.push(args) } })
 return { props, state, emitted }
}
test('PH2-028 PC saves only prices, refreshes detail and isolates task switches', async () => {
 let command
 const refreshed = { application: { amount: '6.00' }, purchaseItems: [{ ...row, unitPrice: '2.00' }] }
 const { state, emitted } = editor(async data => { command = data; return true }, async () => refreshed)
 state.draft.value = [{ ...row, unitPrice: '2.00' }]
 assert.equal(state.blocked.value, true)
 await state.save()
 assert.deepEqual(command, { taskId: 't1', items: [{ id: '11', unitPrice: '2.00' }] })
 assert.deepEqual(emitted, [['refreshed', refreshed]])
 assert.equal(state.blocked.value, false)
 const pending = deferred(); let read = false
 const switched = editor(() => pending.promise, async () => { read = true; return refreshed })
 const save = switched.state.save()
 switched.props.taskId = 't2'; switched.props.items = [{ ...row, id: '22' }]; await vue.nextTick()
 pending.resolve(true); await save
 assert.equal(read, false); assert.deepEqual(switched.emitted, [])
 assert.equal(switched.state.draft.value[0].id, '22')
})
test('PH2-028 PC save failure and invalid prices retain draft and block approval', async () => {
 const { state, emitted } = editor(async () => false, async () => {})
 state.draft.value = [{ ...row, unitPrice: '1.239' }]
 await state.save(); assert.equal(state.draft.value[0].unitPrice, '1.239'); assert.match(state.error.value, /两位/)
 state.draft.value = [{ ...row, unitPrice: '2.00' }]
 await state.save(); assert.equal(state.draft.value[0].unitPrice, '2.00'); assert.match(state.error.value, /保存失败/)
 assert.equal(state.blocked.value, true); assert.deepEqual(emitted, [])
})
test('PH2-028 PC through action checks dirty guard before request and again after confirmation', async () => {
 let calls = 0
 const confirmation = deferred(); let confirmCalls = 0
 const component = load('views/project/shared/ProjectApplicationApprovalActions.vue', { '@/api/project/approval': { ProjectApprovalApi: { getDetail: async () => ({ approvalDetail: { todoTask: { id: 't1' } } }) }, approveApprovalTask: async () => { calls++; return true } }, '@/views/project/shared/confirmProjectAction.mjs': { confirmProjectAction: () => ++confirmCalls === 1 ? Promise.resolve(true) : confirmation.promise } })
 const props = vue.reactive({ processInstanceId: 'p1', approveDisabled: true })
 const state = component.setup(props, { expose() {}, emit() {} }); await Promise.resolve(); await Promise.resolve()
 await state.runAction('approve'); assert.equal(calls, 0)
 confirmCalls = 1
 props.approveDisabled = false
 const action = state.runAction('approve')
 props.approveDisabled = true; confirmation.resolve(true); await action
 assert.equal(calls, 0)
})

