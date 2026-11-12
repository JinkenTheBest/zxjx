import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, reactive } from 'vue'

for (const [platform, file] of [
  ['PC', new URL('../../src/views/project/reworkRecord/useReworkCostForm.ts', import.meta.url)],
  ['H5', new URL('../../../../mobile-h5/src/views/rework/useReworkCostForm.ts', import.meta.url)]
]) {
  function harness() {
    const source = readFileSync(file, 'utf8').replace(/^import.*$/gm, '')
    const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
    const module = { exports: {} }
    new Function('module', 'exports', 'ref', 'reactive', code)(module, module.exports, ref, reactive)
    const calls = []; let permission = true, saved = 0
    const api = { send: async () => true }
    const state = module.exports.useReworkCostForm(async (id, data) => { calls.push({ id, data }); return api.send() }, () => permission, () => { saved++ })
    const row = { id: '9223372036854775806', costAmount: '200.00', feeDate: '2099-01-01', status: 'pending_recheck' }
    return { state, row, calls, api, deny: () => { permission = false }, saved: () => saved, utils: module.exports }
  }
  test(`${platform} 更正携带原值、精确金额与费用日期`, async () => {
    const h = harness(); h.state.open(h.row)
    h.state.form.costAmount = '250.00'; h.state.form.feeDate = '2099-02-01'; h.state.form.reason = '调整工费'
    await h.state.save()
    assert.equal(h.calls[0].id, h.row.id)
    assert.deepEqual({ ...h.calls[0].data, requestId: undefined }, { costAmount: '250.00', feeDate: '2099-02-01', expectedAmount: '200.00', expectedFeeDate: '2099-01-01', reason: '调整工费', requestId: undefined })
    assert.equal(h.saved(), 1); assert.equal(h.state.visible.value, false)
  })
  test(`${platform} 过去日期、无效日期、超精度和缺原因拒绝`, async () => {
    const h = harness(); h.state.open(h.row); h.state.form.reason = '调整'
    for (const date of ['2000-01-01', '2099-02-30', '']) { h.state.form.feeDate = date; await h.state.save() }
    h.state.form.feeDate = '2099-01-01'; h.state.form.costAmount = '1.001'; await h.state.save()
    h.state.form.costAmount = '250'; h.state.form.reason = ''; await h.state.save()
    assert.equal(h.calls.length, 0)
  })
  test(`${platform} 数字金额响应可只更正日期且保持原金额`, async () => {
    const h = harness(); h.state.open({ ...h.row, costAmount: 200.5 })
    h.state.form.feeDate = '2099-02-01'; h.state.form.reason = '更正日期'
    await h.state.save()
    assert.equal(h.calls[0].data.costAmount, '200.5')
    assert.equal(h.calls[0].data.expectedAmount, '200.5')
  })
  test(`${platform} 16位整数金额的原值与更正值不经过浮点转换`, async () => {
    const h = harness(); h.state.open({ ...h.row, costAmount: '9999999999999999.98' })
    h.state.form.costAmount = '9999999999999999.99'; h.state.form.reason = '核准工费'
    await h.state.save()
    assert.equal(h.calls[0].data.costAmount, '9999999999999999.99')
    assert.equal(h.calls[0].data.expectedAmount, '9999999999999999.98')
  })
  test(`${platform} 网络失败保留表单，同内容重试沿用请求键`, async () => {
    const h = harness(); h.state.open(h.row); h.state.form.reason = '调整'; h.state.form.costAmount = '250'
    h.api.send = async () => { throw new Error('SQL stack failed') }; await h.state.save()
    assert.equal(h.state.visible.value, true); assert.equal(h.saved(), 0); assert.equal(h.state.form.costAmount, '250')
    assert.ok(!h.state.error.value.includes('SQL'))
    h.api.send = async () => true; await h.state.save()
    assert.equal(h.calls[0].data.requestId, h.calls[1].data.requestId)
  })
  test(`${platform} 失败后更改内容使用新键并保留原版本`, async () => {
    const h = harness(); h.state.open(h.row); h.state.form.reason = '调整'
    h.api.send = async () => { throw new Error('network') }; await h.state.save()
    h.state.form.costAmount = '250'; await h.state.save()
    assert.notEqual(h.calls[0].data.requestId, h.calls[1].data.requestId)
    assert.equal(h.calls[1].data.expectedAmount, '200.00')
  })
  test(`${platform} 无权限及未完成状态无更正入口`, async () => {
    const h = harness(); h.deny(); h.state.open(h.row); assert.equal(h.state.visible.value, false)
    const other = harness(); other.state.open({ ...other.row, status: 'rectifying' }); assert.equal(other.state.visible.value, false)
    other.state.open(other.row); other.deny(); await other.state.save(); assert.equal(other.calls.length, 0)
  })
  test(`${platform} 保存时重复点击只发一次且不能关闭`, async () => {
    const h = harness(); h.state.open(h.row); h.state.form.reason = '调整'
    let release; h.api.send = () => new Promise(resolve => { release = resolve })
    const pending = h.state.save(); await h.state.save(); h.state.close()
    assert.equal(h.calls.length, 1); assert.equal(h.state.visible.value, true)
    release(true); await pending; assert.equal(h.saved(), 1)
  })
}
