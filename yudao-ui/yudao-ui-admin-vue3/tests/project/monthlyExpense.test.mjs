import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import ts from 'typescript'
import * as vue from 'vue'

const file = new URL('../../src/views/project/monthlyExpense/useMonthlyExpenseForm.ts', import.meta.url)
const record = (changes = {}) => ({ id: '9223372036854775806', groupId: '8', expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '1000.00', status: 'pending', creatorName: '张会计', createTime: '2026-10-21 12:00:00', monthlyTotalAmount: '500.00', allocationVersion: '1', ...changes })
function harness() {
  assert.ok(existsSync(file), '月费表单行为尚未实现')
  const code = ts.transpileModule(readFileSync(file, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  const calls = [], permissions = { create: true, update: true, confirm: true }, successes = []
  const api = {
    get: async id => ({ record: record({ id }), monthly: null }),
    create: async data => { calls.push({ action: 'create', data }); return '9223372036854775807' },
    update: async data => { calls.push({ action: 'update', data }); return true },
    confirm: async data => { calls.push({ action: 'confirm', data }); return true }
  }
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)(name => name === 'vue' ? vue : { MonthlyExpenseApi: api }, module, module.exports)
  return { state: module.exports.useMonthlyExpenseForm(action => permissions[action], action => successes.push(action)), calls, api, permissions, successes }
}
const fill = state => Object.assign(state.form, { expenseMonth: '2026-10', expenseType: 'manufacturing', totalAmount: '1000.00' })

test('PH2-041 录入当前月份类型与16+2精确金额，不传展示字段', async () => {
  const { state, calls, successes } = harness(); await state.open('create'); fill(state)
  state.form.totalAmount = '9999999999999999.99'; await state.save()
  assert.equal(calls[0].data.totalAmount, '9999999999999999.99')
  assert.deepEqual(Object.keys(calls[0].data).sort(), ['expenseMonth', 'expenseType', 'requestId', 'totalAmount'])
  assert.equal(calls[0].data.expenseMonth, '2026-10'); assert.equal(calls[0].data.expenseType, 'manufacturing')
  assert.equal(state.visible.value, false); assert.deepEqual(successes, ['create'])
})

test('PH2-041 必填、非法月份/类型/负数/三位小数/17位金额拒绝，零合法', async () => {
  const { state, calls } = harness(); await state.open('create'); fill(state)
  for (const [field, value] of [['expenseMonth', ''], ['expenseMonth', '2026-13'], ['expenseType', 'other'], ['totalAmount', ''], ['totalAmount', '-1'], ['totalAmount', '0.001'], ['totalAmount', '10000000000000000']]) {
    fill(state); state.form[field] = value; await state.save(); assert.equal(calls.length, 0); assert.match(state.error.value, /月度费用录入失败/)
  }
  fill(state); state.form.totalAmount = '0.00'; await state.save(); assert.equal(calls[0].data.totalAmount, '0.00')
})

test('PH2-041 录入网络失败保留草稿、同载荷复用键、变更载荷换键', async () => {
  const { state, api, successes } = harness(); const payloads = []
  api.create = async payload => { payloads.push(payload); throw new Error('SQL stack secret') }
  await state.open('create'); fill(state); await state.save(); await state.save()
  assert.deepEqual(payloads[0], payloads[1]); assert.equal(state.form.totalAmount, '1000.00'); assert.equal(state.visible.value, true)
  assert.doesNotMatch(state.error.value, /SQL|stack|secret/); assert.equal(successes.length, 0)
  state.close(); await state.open('create'); await state.save(); assert.deepEqual(payloads[0], payloads[2])
  state.form.totalAmount = '1200.00'; await state.save(); assert.notEqual(payloads[2].requestId, payloads[3].requestId)
})

test('PH2-041 修改只发送金额及原expected，安全长ID不损失', async () => {
  const { state, calls } = harness(); await state.open('update', record().id)
  state.form.totalAmount = '1200.00'; await state.save()
  assert.equal(calls[0].data.id, record().id); assert.equal(calls[0].data.expectedTotalAmount, '1000.00')
  assert.equal(calls[0].data.totalAmount, '1200.00')
  assert.deepEqual(Object.keys(calls[0].data).sort(), ['expectedTotalAmount', 'id', 'requestId', 'totalAmount'])
})

test('PH2-041 修改冲突不自动重读expected，主动重填才换基线和键', async () => {
  const { state, api } = harness(); const payloads = []; let reads = 0
  api.get = async id => { reads++; return { record: record({ id, totalAmount: reads === 1 ? '1000.00' : '1100.00' }), monthly: null } }
  api.update = async data => { payloads.push(data); throw new Error('月度费用修改失败：金额已被修改，请重新核对') }
  await state.open('update', record().id); state.form.totalAmount = '1200.00'; await state.save(); await state.save()
  assert.equal(reads, 1); assert.deepEqual(payloads[0], payloads[1]); assert.equal(state.form.totalAmount, '1200.00')
  state.close(); await state.open('update', record().id); assert.equal(reads, 1); assert.equal(state.form.totalAmount, '1200.00')
  await state.restart(); assert.equal(reads, 2); assert.equal(state.form.totalAmount, '1100.00')
  state.form.totalAmount = '1300.00'; await state.save()
  assert.equal(payloads[2].expectedTotalAmount, '1100.00'); assert.notEqual(payloads[0].requestId, payloads[2].requestId)
})

test('PH2-041 重填查询失败或返回他笔保留原草稿和请求', async () => {
  const { state, api } = harness(); const payloads = []
  api.update = async data => { payloads.push(data); throw new Error('offline') }
  await state.open('update', record().id); state.form.totalAmount = '1200.00'; await state.save()
  api.get = async () => { throw new Error('database') }; await state.restart()
  assert.equal(state.form.totalAmount, '1200.00'); assert.match(state.error.value, /重新填写失败/)
  api.get = async () => ({ record: record({ id: '2', totalAmount: '99.00' }), monthly: null }); await state.restart(); await state.save()
  assert.deepEqual(payloads[0], payloads[1]); assert.equal(state.form.totalAmount, '1200.00')
})

test('PH2-041 确认发送待确认原金额，响应true才成功', async () => {
  const { state, api, calls, successes } = harness(); await state.open('confirm', record().id)
  for (const response of [false, null, undefined, 'true']) {
    api.confirm = async data => { calls.push({ data }); return response }; await state.save()
    assert.equal(state.visible.value, true); assert.equal(successes.length, 0); assert.match(state.error.value, /月度费用确认失败/)
  }
  assert.equal(new Set(calls.map(call => call.data.requestId)).size, 1)
  assert.deepEqual(Object.keys(calls[0].data).sort(), ['expectedTotalAmount', 'id', 'requestId'])
  api.confirm = async () => true; await state.save(); assert.deepEqual(successes, ['confirm'])
})

test('PH2-041 修改false拒绝假成功，录入无真实ID或不安全数字拒绝', async () => {
  const { state, api, successes } = harness(); await state.open('update', record().id); state.form.totalAmount = '1200.00'
  api.update = async () => false; await state.save(); assert.equal(state.visible.value, true); assert.equal(successes.length, 0)
  state.close(); await state.open('create'); fill(state)
  for (const id of [null, '', false, 9007199254740992]) { api.create = async () => id; await state.save(); assert.equal(successes.length, 0); assert.equal(state.visible.value, true) }
})

test('PH2-041 已确认不可再次确认；不安全输入ID不请求', async () => {
  const { state, api, calls } = harness(); let reads = 0
  api.get = async id => { reads++; return { record: record({ id, status: 'confirmed' }), monthly: null } }
  await state.open('confirm', record().id); await state.save(); assert.equal(calls.length, 0); assert.match(state.error.value, /已确认/)
  state.close(); await state.open('update', 9007199254740992); assert.equal(reads, 1); assert.match(state.error.value, /记录标识/)
})

test('PH2-041 三类权限各自在打开与提交时拦截，重填异步后重新核验', async () => {
  for (const action of ['create', 'update', 'confirm']) {
    const { state, calls, permissions } = harness(); permissions[action] = false
    await state.open(action, record().id); assert.match(state.error.value, /没有.*权限/)
    permissions[action] = true; await state.open(action, record().id); if (action === 'create') fill(state)
    permissions[action] = false; await state.save(); assert.equal(calls.length, 0)
  }
  const { state, api, permissions } = harness(); await state.open('update', record().id); state.form.totalAmount = '1200.00'
  let resolve; api.get = () => new Promise(done => { resolve = done }); const pending = state.restart(); permissions.update = false
  resolve({ record: record({ totalAmount: '1100.00' }), monthly: null }); await pending
  assert.equal(state.form.totalAmount, '1200.00'); assert.match(state.error.value, /权限/)
})

test('PH2-041 保存中重复点击、关闭和切换不能丢失会话', async () => {
  const { state, api, calls } = harness(); await state.open('create'); fill(state)
  let resolve; api.create = data => { calls.push(data); return new Promise(done => { resolve = done }) }
  const pending = state.save(); await state.save(); state.close(); await state.open('update', '9')
  assert.equal(calls.length, 1); assert.equal(state.visible.value, true); assert.equal(state.mode.value, 'create')
  resolve('11'); await pending; assert.equal(state.visible.value, false)
})

test('PH2-041 卸载组件后不接受读取中的迟到结果', async () => {
  const { state, api } = harness(); let resolve
  api.get = () => new Promise(done => { resolve = done })
  const pending = state.open('update', record().id); state.dispose()
  resolve({ record: record(), monthly: null }); await pending
  assert.equal(state.visible.value, false); assert.equal(state.form.totalAmount, '')
})
