import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'

const source = readFileSync(new URL('../src/domain/outsourcingActions.ts', import.meta.url), 'utf8')
const module = { exports: {} }
new Function('exports', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(module.exports)
const { outsourcingActions, normalizeOutsourcingReason, requireOutsourcingSuccess, outsourcingUpdatePayload } = module.exports
const allowed = () => true
test('历史实仓和未知状态不开放单据写操作', () => {
  for (const type of ['order', 'issue', 'receipt', 'reconciliation']) {
    for (const virtualFlow of [false, undefined]) assert.deepEqual(outsourcingActions(type, { status: 'DRAFT', virtualFlow }, allowed), [])
    assert.deepEqual(outsourcingActions(type, { status: 'UNKNOWN', virtualFlow: true }, allowed), [])
  }
})
test('五类单据的动作与 PC 状态矩阵一致且每项检查权限', () => {
  const row = (status) => ({ status, virtualFlow: true })
  assert.deepEqual(outsourcingActions('order', row('DRAFT'), allowed), ['update', 'delete', 'release', 'cancel'])
  assert.deepEqual(outsourcingActions('order', row('RELEASED'), allowed), ['cancel'])
  for (const type of ['issue', 'receipt', 'reconciliation']) {
    assert.deepEqual(outsourcingActions(type, row('DRAFT'), allowed), ['update', 'delete', 'confirm'])
    assert.deepEqual(outsourcingActions(type, row('CONFIRMED'), allowed), ['reverse'])
    assert.deepEqual(outsourcingActions(type, row('REVERSED'), allowed), [])
    assert.deepEqual(outsourcingActions(type, row('DRAFT'), () => false), [])
  }
  assert.deepEqual(outsourcingActions('vendor', row('ACTIVE'), allowed), ['update', 'delete', 'disable'])
  assert.deepEqual(outsourcingActions('vendor', row('DISABLED'), allowed), ['update', 'delete'])
  assert.deepEqual(outsourcingActions('vendor', row('ACTIVE'), p => p === 'project:outsourcing-vendor:update'), ['update', 'disable'])
})
test('操作原因必须有效，后端 false 不得当成功', () => {
  assert.equal(normalizeOutsourcingReason('  退回重填  '), '退回重填')
  assert.throws(() => normalizeOutsourcingReason(' '), /原因/)
  assert.throws(() => normalizeOutsourcingReason('字'.repeat(501)), /500/)
  for (const result of [false, undefined, null, 1]) assert.throws(() => requireOutsourcingSuccess(result), /未确认/)
  assert.doesNotThrow(() => requireOutsourcingSuccess(true))
})
test('子单更新仅发送允许修改字段，订单更新保留关联和明细', () => {
  const data = { orderId: '100', issueNo: 'I1', receiptNo: 'R1', reconciliationNo: 'C1', requestId: 'req', remark: '说明', items: [{ orderItemId: '200', quantity: '3' }], adjustmentAmount: '2.00', adjustmentReason: '补差' }
  for (const type of ['issue', 'receipt']) assert.deepEqual(outsourcingUpdatePayload(type, '1', data), { id:'1', requestId:'req', remark:'说明', items:data.items })
  assert.deepEqual(outsourcingUpdatePayload('reconciliation', '1', data), { id:'1', requestId:'req', remark:'说明', adjustmentAmount:'2.00', adjustmentReason:'补差' })
  assert.deepEqual(outsourcingUpdatePayload('order', '1', data), { ...data, id:'1' })
})
