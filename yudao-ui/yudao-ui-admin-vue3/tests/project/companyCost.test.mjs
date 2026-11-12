import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, reactive } from 'vue'
const source = readFileSync(new URL('../../src/views/project/companyCost/useCompanyCostForm.ts', import.meta.url), 'utf8').replace(/^import.*$/gm, '')
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
function harness() {
  const module = { exports: {} }, calls = []
  let permission = true, saved = 0
  const api = { create: async payload => { calls.push(payload); return '77' } }
  new Function('module', 'exports', 'ref', 'reactive', 'CompanyCostApi', code)(module, module.exports, ref, reactive, api)
  const state = module.exports.useCompanyCostForm(() => permission, () => { saved++ })
  state.open()
  return { state, calls, api, deny: () => { permission = false }, saved: () => saved }
}
function valid(state) { Object.assign(state.form, { occurDate: '2020-02-29', costType: '车间水电', amount: '123.45', purpose: '', remark: '' }) }
test('PH2-047 默认本地当天，允许过去日期和自定义类型，不要求附件/项目/用途', async () => {
  const { state, calls, saved } = harness(), today = new Date()
  assert.equal(state.form.occurDate, `${today.getFullYear()}-${String(today.getMonth()+1).padStart(2,'0')}-${String(today.getDate()).padStart(2,'0')}`)
  valid(state); await state.save()
  assert.equal(saved(), 1); assert.equal(state.visible.value, false)
  assert.deepEqual(Object.keys(calls[0]).sort(), ['amount','costType','occurDate','purpose','remark','requestId'])
  assert.equal(calls[0].occurDate, '2020-02-29'); assert.equal(calls[0].costType, '车间水电')
})
test('PH2-047 金额字符串保精度，空类型/非法日期/负数/超精度拒绝', async () => {
  const { state, calls } = harness(); valid(state)
  for (const [field, value] of [['occurDate','2026-02-30'],['occurDate','2026-01-01 00:00'],['costType','  '],['amount','-1'],['amount','0.001'],['amount','10000000000000000']]) {
    valid(state); state.form[field]=value; await state.save(); assert.equal(calls.length,0); assert.ok(state.error.value.startsWith('公司成本提交失败'))
  }
  valid(state); state.form.amount='9999999999999999.99'; await state.save()
  assert.equal(calls[0].amount,'9999999999999999.99')
})
test('PH2-047 失败保留输入与请求键，保存期间无法重开/关闭或重复提交', async () => {
  const { state, api, saved } = harness(); valid(state); const payloads=[]
  api.create=async payload=>{ payloads.push(payload); throw new Error('secret database stack') }
  await state.save(); assert.equal(state.visible.value,true); assert.equal(saved(),0); assert.ok(!state.error.value.includes('stack'))
  let finish; api.create=payload=>{ payloads.push(payload); return new Promise(resolve=>{finish=resolve}) }
  const pending=state.save(); state.open(); let closed=false; state.beforeClose(()=>{closed=true}); await state.save()
  assert.equal(closed,false); assert.equal(payloads.length,2); assert.equal(payloads[0].requestId,payloads[1].requestId); assert.equal(state.form.amount,'123.45')
  finish('8'); await pending; assert.equal(saved(),1)
})
test('PH2-047 无权限不提交，提交成功后下一笔同内容允许使用新请求键', async () => {
  const { state, calls, deny } = harness(); valid(state); await state.save(); state.open(); valid(state); await state.save()
  assert.equal(calls.length,2); assert.notEqual(calls[0].requestId,calls[1].requestId)
  deny(); state.open(); await state.save(); assert.equal(calls.length,2)
})
