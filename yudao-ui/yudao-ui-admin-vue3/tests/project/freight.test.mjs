import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, reactive, computed } from 'vue'
const source = readFileSync(new URL('../../src/views/project/freight/useFreightForm.ts', import.meta.url), 'utf8').replace(/^import.*$/gm, '')
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
function harness() {
  const module = { exports: {} }, calls = []
  let permission = true, saved = 0
  const api = { create: async payload => { calls.push(payload); return '77' } }
  new Function('module', 'exports', 'ref', 'reactive', 'computed', 'FreightApi', code)(module, module.exports, ref, reactive, computed, api)
  const s = module.exports.useFreightForm(() => permission, () => { saved++ })
  s.open()
  Object.assign(s.form, { occurDate: '2026-09-01', direction: 'INBOUND', totalAmount: '100', attachmentUrls: ['/file/bill.pdf'], allocations: [
    { projectId: '9223372036854775806', allocatedAmount: '40' }, { projectId: '2', allocatedAmount: '60' }
  ] })
  return { s, calls, api, deny: () => { permission = false }, saved: () => saved }
}
test('PH2-050 提交当前分配并保留日期、大ID、精确金额', async () => {
  const { s, calls } = harness()
  s.form.allocations[0].allocatedAmount = '30'; s.form.allocations[1].allocatedAmount = '70'
  await s.save()
  assert.equal(calls.length, 1); assert.equal(calls[0].occurDate, '2026-09-01')
  assert.equal(calls[0].allocations[0].allocatedAmount, '30')
  assert.equal(calls[0].allocations[0].projectId, '9223372036854775806')
})
test('PH2-050 金额不平、无附件、日期含时间和无权限拒绝提交', async () => {
  const { s, calls, deny } = harness()
  s.form.allocations[1].allocatedAmount = '50'; await s.save(); assert.equal(calls.length, 0)
  s.form.allocations[1].allocatedAmount = '60'; s.form.attachmentUrls = []; await s.save(); assert.equal(calls.length, 0)
  s.form.attachmentUrls = ['/file/bill.pdf']; s.form.occurDate = '2026-09-01 12:00'; await s.save(); assert.equal(calls.length, 0)
  s.form.occurDate = '2026-09-01'; deny(); await s.save(); assert.equal(calls.length, 0)
})
test('PH2-050 大额计算不丢精度，非法小数和重复项目被拒绝', async () => {
  const { s, calls } = harness()
  s.form.totalAmount = '9999999999999999.99'
  s.form.allocations[0].allocatedAmount = '9999999999999999.98'; s.form.allocations[1].allocatedAmount = '0.01'
  assert.equal(s.remaining.value, '0.00'); await s.save(); assert.equal(calls[0].totalAmount, '9999999999999999.99')
  s.open(); Object.assign(s.form, { occurDate: '2026-09-01', direction: 'INBOUND', totalAmount: '1', attachmentUrls: ['/file/bill.pdf'], allocations: [{ projectId: '1', allocatedAmount: '0.001' }, { projectId: '2', allocatedAmount: '0.999' }] })
  await s.save(); assert.equal(calls.length, 1)
  s.form.allocations = [{ projectId: '1', allocatedAmount: '0.5' }, { projectId: '1', allocatedAmount: '0.5' }]
  await s.save(); assert.equal(calls.length, 1)
})
test('PH2-050 网络失败保留输入和请求键，重复点击仅发一次', async () => {
  const { s, api, saved } = harness(); const payloads = []
  api.create = async payload => { payloads.push(payload); throw new Error('network database stack') }
  await s.save(); assert.equal(saved(), 0); assert.equal(s.visible.value, true)
  assert.equal(s.error.value.includes('stack'), false)
  let finish; api.create = payload => { payloads.push(payload); return new Promise(resolve => { finish = resolve }) }
  const pending = s.save(); await s.save(); assert.equal(payloads.length, 2)
  assert.equal(payloads[0].requestId, payloads[1].requestId)
  finish('9'); await pending; assert.equal(saved(), 1); assert.equal(s.visible.value, false)
})
