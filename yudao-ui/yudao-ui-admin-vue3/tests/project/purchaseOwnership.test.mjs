import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { toScaledQuantity } from '../../src/views/project/productOutbound/quantity.mjs'
const source = readFileSync(new URL('../../src/views/project/planApproval/purchaseItems.ts', import.meta.url), 'utf8').replace(/^import.*$/gm, '')
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
const module = { exports: {} }
new Function('module', 'exports', 'toScaledQuantity', code)(module, module.exports, toScaledQuantity)
const { validatePurchaseItems } = module.exports
const row = (ownerType, projectId) => ({ ownerType, projectId, materialId: '8', qty: '1' })
test('PH2-025 混合项目与公司通过；缺失未知及冲突归属拒绝', () => {
  assert.equal(validatePurchaseItems([row('PROJECT', '1'), row('PROJECT', '2'), row('COMPANY')]), '')
  for (const item of [row(undefined, '1'), row('OTHER', '1'), row('PROJECT'), row('COMPANY', '1')]) assert.notEqual(validatePurchaseItems([item]), '')
})
import { createRequire } from 'node:module'
import { reactive, computed, toRaw } from 'vue'
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
function component(items, readonly = false) {
  const source = readFileSync(new URL('../../src/views/project/planApproval/PurchaseItems.vue', import.meta.url), 'utf8')
  const descriptor = compiler.parse(source).descriptor
  const script = compiler.compileScript(descriptor, { id: 'purchase-test' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: 'PurchaseItems.vue', id: 'purchase-test', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const code = ts.transpileModule(script.content.replace(/^import.*$/gm, ''), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  const mod = { exports: {} }
  new Function('exports', 'computed', 'toRaw', '_defineComponent', 'MaterialSelect', 'ProjectSelect', 'formatDecimalDisplay', 'purchaseAmount', 'purchaseLineCents', 'formatPurchaseCents', code)(mod.exports, computed, toRaw, x => x, {}, {}, String, module.exports.purchaseAmount, module.exports.purchaseLineCents, module.exports.formatPurchaseCents)
  const props = reactive({ modelValue: items, readonly, projectId: '99', projectName: '主项目' })
  const state = mod.exports.default.setup(props, { expose() {}, emit(_event, value) { props.modelValue = value } })
  return { props, state }
}
test('PH2-025 PC 分组不回填主项目，切换公司、追加和删除保持其他项目', () => {
  const { props, state } = component([row('PROJECT', '1'), row('PROJECT', '2'), row('COMPANY')])
  assert.equal(state.groups.value.length, 3)
  assert.equal(state.groups.value[2].ownerType, 'COMPANY')
  state.setOwner([0], 'COMPANY')
  assert.equal(props.modelValue[0].projectId, undefined)
  assert.equal(props.modelValue[1].projectId, '2')
  state.addMaterial('COMPANY')
  assert.equal(props.modelValue.at(-1).ownerType, 'COMPANY')
  state.remove(state.groups.value.find(g => g.ownerType === 'COMPANY').indexes)
  assert.deepEqual(props.modelValue, [row('PROJECT', '2')])
})

test('PH2-025 PC 物料选择回填规格单位，异步旧选择不能覆盖当前行', () => {
  const { props, state } = component([row('COMPANY')])
  state.setMaterial(0, '9')
  state.fillPrice(0, { id: '8', specModel: '错误', referencePrice: '99' })
  assert.equal(props.modelValue[0].specModel, undefined)
  state.fillPrice(0, { id: '9', materialName: '钢板', specModel: 'A-10', unit: '件', referencePrice: '4' })
  assert.equal(props.modelValue[0].specModel, 'A-10')
  assert.equal(props.modelValue[0].unit, '件')
  assert.equal(props.modelValue[0].ownerType, 'COMPANY')
  assert.equal(props.modelValue[0].unitPrice, undefined)
})

test('PH2-025 PC 申请态数量输入旁渲染只读单位与长单位完整提示', async () => {
  const vue = require('vue')
  const { renderToString } = require('vue/server-renderer')
  const source = readFileSync(new URL('../../src/views/project/planApproval/PurchaseItems.vue', import.meta.url), 'utf8')
  const descriptor = compiler.parse(source).descriptor
  const script = compiler.compileScript(descriptor, { id: 'purchase-render', inlineTemplate: true }).content
  const code = ts.transpileModule(script, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
  const mod = { exports: {} }
  new Function('require', 'exports', code)(id => {
    if (id === 'vue') return vue
    if (id === './purchaseItems') return module.exports
    if (id === '@/utils/numberDisplay') return { formatDecimalDisplay: String }
    return { __esModule: true, default: { render: () => vue.h('span') } }
  }, mod.exports)
  const unit = '包装单位很长的测试单位'
  const app = vue.createSSRApp(mod.exports.default, { modelValue: [{ ...row('COMPANY'), unit }], readonly: false })
  const passthrough = { setup: (_, { slots }) => () => vue.h('div', slots.default?.()) }
  for (const name of ['ElButton', 'ElSelect', 'ElOption', 'ElEmpty']) app.component(name, passthrough)
  app.component('ElTable', { props: ['data'], setup(props, { slots }) { vue.provide('rows', props.data); return () => vue.h('div', slots.default?.()) } })
  app.component('ElTableColumn', { props: ['label'], setup(props, { slots }) { const rows = vue.inject('rows'); return () => vue.h('div', { 'data-label': props.label }, rows.flatMap(item => slots.default?.({ row: item }) || [])) } })
  app.component('ElInput', { setup: (_, { slots }) => () => vue.h('div', { class: 'quantity-input' }, [vue.h('input'), slots.suffix?.()]) })
  const html = await renderToString(app)
  assert.doesNotMatch(html, /placeholder="单价"/)
  assert.match(html, /待采购定价/)
  assert.doesNotMatch(html, /0\.00 元/)
  assert.match(html, /class="purchase-unit"/)
  assert.match(html, new RegExp(`title="${unit}">${unit}</span>`))
  assert.match(html, /data-label="采购数量"[^]*?class="quantity-input"[^]*?class="purchase-unit"/)
})

test('PH2-026 无价申请通过，任一行无价时不能显示部分总价', () => {
  assert.equal(validatePurchaseItems([row('COMPANY')]), '')
  assert.equal(module.exports.purchaseAmount([row('COMPANY'), { ...row('COMPANY'), unitPrice: '2' }]), '待采购定价')
  assert.equal(module.exports.purchaseAmount([{ ...row('COMPANY'), unitPrice: '2' }]), '2.00')
})

test('PH2-026 采购父金额为空或明细缺价显示待定，非采购不误判', () => {
  assert.equal(module.exports.isUnpricedPurchase({ planType: 'purchase', amount: null }), true)
  assert.equal(module.exports.isUnpricedPurchase({ planType: 'outsourcing', amount: null }), false)
  assert.equal(module.exports.isUnpricedPurchase({ planType: '采购', amount: '9', purchaseItems: [row('COMPANY')] }), true)
  assert.equal(module.exports.isUnpricedPurchase({ planType: 'purchase', amount: '2', purchaseItems: [{ ...row('COMPANY'), unitPrice: '2' }] }), false)
})

const actions = await import('../../src/views/project/planApproval/planApprovalActions.mjs')
const latest = await import('../../src/views/project/foundation/latestRequest.mjs')
function formComponent() {
  const vue = require('vue')
  const source = readFileSync(new URL('../../src/views/project/planApproval/PlanApprovalForm.vue', import.meta.url), 'utf8')
  const descriptor = compiler.parse(source).descriptor
  const script = compiler.compileScript(descriptor, { id: 'unpriced-form' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: 'PlanApprovalForm.vue', id: 'unpriced-form', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  const mod = { exports: {} }, calls = []
  const globals = { ref: vue.ref, reactive: vue.reactive, computed: vue.computed, watch: vue.watch, nextTick: vue.nextTick, useMessage: () => ({ warning() {}, error() {}, success() {} }) }
  new Function('require', 'exports', ...Object.keys(globals), code)(id => {
    if (id === 'vue') return vue
    if (id === './purchaseItems') return module.exports
    if (id === './planApprovalActions.mjs') return actions
    if (id.includes('latestRequest')) return latest
    if (id === './planApprovalTypes') return { normalizePlanApprovalType: value => value === '采购' ? 'purchase' : value.trim(), planApprovalTypeOptions: [] }
    if (id === '@/api/project/planApproval') return { ProjectPlanApprovalApi: { createPlan: async data => { calls.push(data); return '101' } } }
    return {}
  }, mod.exports, ...Object.values(globals))
  return { state: mod.exports.default.setup({}, { expose() {}, emit() {} }), calls }
}
test('PH2-026 PC实际表单采购载荷白名单排除价格，非采购金额保留', async () => {
  for (const purchase of [true, false]) {
    const { state, calls } = formComponent()
    await state.open('create')
    Object.assign(state.formData, { planNo: '采购测试', projectId: '1', planType: purchase ? 'purchase' : 'outsourcing', amount: '99', purchaseItems: [{ ...row('COMPANY'), unitPrice: '8', amount: '8', unit: '件', specModel: 'A-10' }] })
    await state.submitForm()
    assert.equal(calls.length, 1)
    if (purchase) {
      assert.equal(Object.hasOwn(calls[0], 'amount'), false)
      assert.deepEqual(calls[0].purchaseItems, [row('COMPANY')])
    } else assert.equal(calls[0].amount, '99')
  }
})

test('PH2-026 PC共享审批真实加载采购摘要待定，非采购空金额及已定价保留', async () => {
  const vue = require('vue')
  const source = readFileSync(new URL('../../src/views/project/approval/index.vue', import.meta.url), 'utf8')
  const descriptor = compiler.parse(source).descriptor
  const script = compiler.compileScript(descriptor, { id: 'unpriced-approval' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: 'approval/index.vue', id: 'unpriced-approval', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  for (const [plan, expected] of [
    [{ planType: 'purchase', amount: null, purchaseItems: [row('COMPANY')] }, '待采购定价'],
    [{ planType: 'purchase', amount: '2', purchaseItems: [{ ...row('COMPANY'), unitPrice: '2' }] }, '2 元'],
    [{ planType: 'outsourcing', amount: null }, '—']
  ]) {
    const mod = { exports: {} }, requested = []
    new Function('require', 'exports', code)(id => {
      if (id === 'vue') return vue
      if (id.endsWith('/purchaseItems')) return module.exports
      if (id.endsWith('/planApprovalTypes')) return { getPlanApprovalTypeLabel: String }
      if (id === '@/utils/numberDisplay') return { formatDecimalDisplay: String }
      if (id === '@/utils/dateDisplay') return { formatDisplayDate: () => '—', formatDisplayDateTime: () => '—' }
      if (id.endsWith('/businessDisplay')) return { formatBusinessName: () => '—' }
      if (id === '@/api/project/approval') return { ProjectApprovalApi: { getTodoPage: async () => ({ list: [], total: 0 }) } }
      if (id === '@/api/project/planApproval') return { ProjectPlanApprovalApi: { getPlan: async id => { requested.push(id); return plan } } }
      return {}
    }, mod.exports)
    const state = mod.exports.default.setup({}, { expose() {} })
    state.selectedTask.value = { applicationType: 'plan_approval', applicationId: '101' }
    await state.loadBusinessDetail()
    assert.deepEqual(requested, ['101'])
    assert.equal(state.businessDetailError.value, '')
    assert.equal(state.businessDetailRows.value.find(row => row.key === 'amount').value, expected)
    assert.equal(state.businessDetailRows.value.find(row => row.key === 'budget').value, '—')
  }
})
