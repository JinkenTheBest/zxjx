import assert from 'node:assert/strict'
import test from 'node:test'
import { readFile } from 'node:fs/promises'
import ts from 'typescript'
import * as Vue from 'vue'
import { isPositiveQuantity } from '../../../src/views/project/outsourcing/receipt/quantity.ts'
import { validateReconciliationQuantity } from '../../../src/views/project/outsourcing/reconciliation/calculation.ts'
import { getOrderActions, validateOrderItems } from '../../../src/views/project/outsourcing/order/actions.ts'

test('PH2-039 historical orders expose no write actions while virtual drafts remain editable', () => {
  for (const flag of [false, undefined]) {
    for (const status of ['DRAFT', 'RELEASED', 'RECONCILED']) {
      assert.deepEqual(getOrderActions(status, flag), { edit: false, delete: false, release: false, cancel: false })
    }
  }
  assert.deepEqual(getOrderActions('DRAFT', true), { edit: true, delete: true, release: true, cancel: true })
  assert.deepEqual(getOrderActions('RELEASED', true), { edit: false, delete: false, release: false, cancel: true })
})

test('PH2-040 虚拟对账以修好加未修好闭合，不以损耗补齐', () => {
  const fact = { virtualFlow: true, orderType: 'REPAIR', netIssuedQuantity: '5', netConsumedQuantity: '0', netUnusedReturnQuantity: '2', netRepairedReturnQuantity: '3', companyLossQuantity: '0', vendorLossQuantity: '0' }
  assert.equal(validateReconciliationQuantity(fact), undefined)
  assert.match(validateReconciliationQuantity({ ...fact, netUnusedReturnQuantity: '1', companyLossQuantity: '1' }), /损耗|返回/)
})

test('PH2-039 PC 返回表单准备三好两坏数量，拒绝历史单且不带实仓参数', async () => {
  const source = await readFile(new URL('../../../src/views/project/outsourcing/receipt/useSimpleReceipt.ts', import.meta.url), 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  let historical = false
  const api = { getOrder: async () => ({ virtualFlow: !historical, orderType: 'REPAIR', productNameSnapshot: '项目内产品', items: [
    { id: '10', itemRole: 'INPUT', plannedQuantity: '5' }, { id: '11', itemRole: 'OUTPUT', returnOfItemId: '10', plannedQuantity: '5' }
  ] }) }
  const exports = {}
  new Function('exports', 'require', code)(exports, (name) => {
    if (name === 'vue') return Vue
    if (name === '@/api/project/outsourcing/order') return { ProjectOutsourcingOrderApi: api }
    if (name === './quantity') return { isPositiveQuantity }
    throw new Error(`未配置的模块 ${name}`)
  })
  const renderer = Vue.createRenderer({
    createElement: () => ({ children: [] }), createText: () => ({}), createComment: () => ({}),
    insert: () => {}, remove: () => {}, setText: () => {}, setElementText: () => {},
    parentNode: () => null, nextSibling: () => null, patchProp: () => {}
  })
  let form
  const app = renderer.createApp({ setup() { form = exports.useSimpleReceipt({ orderId: '2', initialItems: [] }); return () => Vue.h('div') } })
  app.mount({}); await new Promise(resolve => setImmediate(resolve))
  assert.equal(form.name('11'), '项目内产品')
  form.receiving.value[0].quantity = '3'; form.returns.value[0].quantity = '2'; form.showReturns.value = true
  assert.deepEqual(form.prepare(), [
    { orderItemId: '11', itemType: 'REPAIRED_RETURN', quantity: '3' },
    { orderItemId: '10', itemType: 'UNUSED_INPUT_RETURN', quantity: '2' }
  ])
  historical = true; await form.load()
  assert.throws(() => form.prepare(), /历史外协单据只读/)
  app.unmount()
})

test('PH2-039 new orders allow only paired repair items', () => {
  const items = [
    { id: 1, itemRole: 'INPUT', materialId: 10, plannedQuantity: '5', taxIncludedUnitPrice: '100', taxRate: '0' },
    { id: 2, itemRole: 'OUTPUT', returnOfItemId: 1, materialId: 10, plannedQuantity: '5', taxIncludedUnitPrice: '0', taxRate: '0' }
  ]
  assert.match(validateOrderItems('PROCESSING', items), /仅支持外协维修/)
  assert.equal(validateOrderItems('REPAIR', items), undefined)
  assert.match(validateOrderItems('REPAIR', [items[0], { ...items[1], materialId: 11 }]), /物料必须一致/)
})
