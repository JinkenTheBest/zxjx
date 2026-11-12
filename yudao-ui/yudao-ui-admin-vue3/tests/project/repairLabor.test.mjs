import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, computed } from 'vue'

const files = [new URL('../../src/views/project/base/useRepairLabor.ts', import.meta.url), new URL('../../../../mobile-h5/src/views/projectBusiness/components/useRepairLabor.ts', import.meta.url)]
const flush = () => new Promise(resolve => setImmediate(resolve))
function harness(file) {
  const source = readFileSync(file, 'utf8').replace(/^import.*$/gm, '')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }, watches = []
  const api = { summary: async () => ({ totalAmount: '300.00', locked: false }), page: async () => ({ list: [], total: 0 }), create: async () => '9223372036854775806' }
  new Function('module', 'exports', 'ref', 'computed', 'watch', 'onBeforeUnmount', 'RepairLaborApi', code)(module, module.exports, ref, computed, (_source, callback, options) => { watches.push(callback); if (options?.immediate) callback() }, () => {}, api)
  let id = '9223372036854775806', permission = true, saved = 0
  const state = module.exports.useRepairLabor(() => id, () => permission, () => { saved++ })
  return { state, api, setId: value => { id = value; watches[0]() }, deny: () => { permission = false }, saved: () => saved }
}
for (const [index, file] of files.entries()) {
  const platform = index ? 'H5' : 'PC'
  test(`${platform} 加载失败不显示零值或允许新增`, async () => {
    const { state: s, api } = harness(file); await flush()
    api.summary = async () => { throw new Error('database stack') }
    await s.load()
    assert.ok(s.error.value.includes('查询')); assert.equal(s.summary.value, undefined); assert.equal(s.canAdd.value, false)
  })
  test(`${platform} 日期金额校验及精确字符串提交`, async () => {
    const { state: s, api } = harness(file); await flush(); s.open()
    let payload; api.create = async value => { payload = value; return '1' }
    s.amount.value = '1.001'; await s.save(); assert.equal(payload, undefined)
    s.amount.value = '9999999999999999.99'; s.feeDate.value = '2000-01-01'; await s.save(); assert.equal(payload, undefined)
    s.feeDate.value = '2099-01-01'; await s.save()
    assert.equal(payload.amount, '9999999999999999.99'); assert.equal(payload.projectId, '9223372036854775806')
  })
  test(`${platform} 网络失败保留输入和同一请求键`, async () => {
    const { state: s, api, saved } = harness(file); await flush(); s.open(); s.amount.value = '100'
    const requests = []; api.create = async value => { requests.push(value); if (requests.length === 1) throw new Error('network'); return '1' }
    await s.save(); assert.equal(s.formOpen.value, true); assert.equal(s.amount.value, '100'); assert.equal(saved(), 0)
    await s.save(); assert.equal(requests[0].requestId, requests[1].requestId); assert.equal(saved(), 1)
  })
  test(`${platform} 无权限及锁定不能打开录入`, async () => {
    const h = harness(file); await flush(); h.deny(); h.state.open(); assert.equal(h.state.formOpen.value, false)
    const other = harness(file); await flush(); other.api.summary = async () => ({ totalAmount: '300', locked: true, lockReason: '全部普通工费已锁定' })
    await other.state.load(); other.state.open(); assert.equal(other.state.formOpen.value, false)
  })
  test(`${platform} 重复点击仅一次请求且成功刷新累计`, async () => {
    const { state: s, api } = harness(file); await flush(); s.open(); s.amount.value = '200'
    let release, calls = 0; api.create = () => { calls++; return new Promise(resolve => { release = resolve }) }
    const saving = s.save(); await s.save(); assert.equal(calls, 1)
    api.summary = async () => ({ totalAmount: '500.00', locked: false }); release('1'); await saving
    assert.equal(s.summary.value.totalAmount, '500.00'); assert.equal(s.formOpen.value, false)
  })
  test(`${platform} 切换项目丢弃旧查询结果`, async () => {
    const h = harness(file); await flush(); let release
    h.api.summary = () => new Promise(resolve => { release = resolve })
    const old = h.state.load(); h.api.summary = async () => ({ totalAmount: '20', locked: false }); h.setId('2'); await flush()
    release({ totalAmount: '999', locked: false }); await old; assert.equal(h.state.summary.value.totalAmount, '20')
  })
}
