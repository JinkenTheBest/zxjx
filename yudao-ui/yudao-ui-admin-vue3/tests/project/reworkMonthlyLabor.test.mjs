import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import ts from 'typescript'
import { ref, reactive, computed } from 'vue'

const sourceRoot = new URL('../../src/', import.meta.url)
function evaluate(path, dependencies = {}, bindings = {}) {
  const file = new URL(path, sourceRoot)
  assert.ok(existsSync(file), `PH2-024 缺少 ${path}`)
  const code = ts.transpileModule(readFileSync(file, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', ...Object.keys(bindings), code)(name => dependencies[name], module, module.exports, ...Object.values(bindings))
  return module.exports
}

test('PC 月度 API 使用返工 ID 查询/新增、明细 ID 更正并保留字符串金额', async () => {
  const calls = []
  const request = { get: async option => { calls.push(option); return { list: [{ id: 12, reworkId: 8, projectId: 3, costAmount: '9999999999999999.99', feeDate: '2099-01-01' }], total: 1 } }, post: async option => { calls.push(option); return option.url.endsWith('/revise') ? true : '12' } }
  const { ProjectReworkRecordApi: api } = evaluate('api/project/quality/reworkRecord.ts', { '@/config/axios': { __esModule: true, default: request } })
  assert.equal(typeof api.laborPage, 'function')
  const page = await api.laborPage('8', 2, 10)
  const payload = { costAmount: '9999999999999999.99', feeDate: '2099-01-01', requestId: 'same-create', remark: '当月实际工费' }
  await api.createLabor('8', payload)
  await api.reviseLabor('12', { ...payload, expectedAmount: '2.00', expectedFeeDate: '2099-01-01', reason: '更正' })
  assert.deepEqual(calls.map(call => [call.url, call.params]), [
    ['/project/rework-record/labor/page', { id: '8', pageNo: 2, pageSize: 10 }],
    ['/project/rework-record/labor/create', { id: '8' }],
    ['/project/rework-record/labor/revise', { id: '12' }]
  ])
  assert.equal(page.list[0].id, '12'); assert.equal(page.list[0].reworkId, '8'); assert.equal(page.list[0].projectId, '3')
  assert.equal(page.list[0].costAmount, '9999999999999999.99')
  assert.deepEqual(calls[1].data, payload)
})

test('PC 月度写接口必须确认有效明细编号或更正成功，不能把空值/false当成功', async () => {
  let result
  const request = { post: async () => result }
  const { ProjectReworkRecordApi: api } = evaluate('api/project/quality/reworkRecord.ts', { '@/config/axios': { __esModule: true, default: request } })
  for (const value of [undefined, null, false, '', 0, '9223372036854775808', 9007199254740992]) {
    result = value
    await assert.rejects(api.createLabor('8', { costAmount: '0', feeDate: '2099-01-01', requestId: 'original' }), /返工工费上报/)
  }
  result = false
  await assert.rejects(api.reviseLabor('12', { costAmount: '0', feeDate: '2099-01-01', expectedAmount: '1', expectedFeeDate: '2099-01-01', requestId: 'revision', reason: '核准' }), /返工工费更正/)
})

function harness() {
  const calls = [], record = reactive({ id: '8', status: 'rectifying', costAmount: '200.00' }), permission = ref(true)
  let saved = 0
  const api = { laborPage: async () => ({ list: [], total: 0 }), createLabor: async (id, data) => { calls.push({ type: 'create', id, data }); return '12' }, reviseLabor: async (id, data) => { calls.push({ type: 'revise', id, data }); return true } }
  const helpers = evaluate('views/project/reworkRecord/useReworkCostForm.ts', { vue: { ref, reactive } })
  const { useReworkLabor } = evaluate('views/project/reworkRecord/useReworkLabor.ts', {
    vue: { ref, reactive, computed, watch() {}, onBeforeUnmount() {} },
    '@/api/project/quality/reworkRecord': { ProjectReworkRecordApi: api },
    './useReworkCostForm': helpers
  })
  const state = useReworkLabor(() => record, () => permission.value, () => { saved++ })
  return { state, record, api, calls, saved: () => saved, deny: () => { permission.value = false } }
}

test('PC 待整改/整改中可上报，完成后不新增仍能更正已有月明细', async () => {
  const h = harness(); await h.state.load()
  for (const status of ['pending_rectification', 'rectifying']) { h.record.status = status; assert.equal(h.state.canAdd.value, true) }
  h.record.status = 'pending_recheck'; assert.equal(h.state.canAdd.value, false)
  h.state.openCreate(); assert.equal(h.state.createOpen.value, false)
  h.state.openRevise({ id: '12', costAmount: '200.00', feeDate: '2099-01-01' })
  h.state.reviseForm.costAmount = '250.00'; h.state.reviseForm.reason = '核准实际金额'
  await h.state.revise()
  assert.equal(h.calls[0].id, '12'); assert.equal(h.calls[0].type, 'revise')
  assert.equal(h.calls[0].data.expectedAmount, '200.00'); assert.equal(h.calls[0].data.expectedFeeDate, '2099-01-01')
  assert.equal(h.record.status, 'pending_recheck'); assert.equal(h.saved(), 1)
  h.deny(); h.state.openRevise({ id: '13', costAmount: '1', feeDate: '2099-01-01' }); assert.equal(h.state.revisionTarget.value, undefined)
})

test('PC 上报精确金额/日期校验且失败同内容沿用完整原创建载荷', async () => {
  const h = harness(); await h.state.load(); h.state.openCreate()
  h.state.createForm.costAmount = '9999999999999999.99'; h.state.createForm.feeDate = '2099-01-01'; h.state.createForm.remark = '本月实际'
  h.api.createLabor = async (id, data) => { h.calls.push({ id, data }); throw new Error('SQL stack') }
  await h.state.create(); const first = h.calls[0].data
  assert.equal(h.state.createOpen.value, true); assert.equal(h.state.createForm.costAmount, '9999999999999999.99')
  assert.match(h.state.createError.value, /返工工费上报失败/); assert.doesNotMatch(h.state.createError.value, /SQL/)
  h.api.laborPage = async () => ({ list: [{ id: '12', costAmount: '1.00', feeDate: '2099-02-01' }], total: 1 })
  await h.state.load(); await h.state.create()
  assert.deepEqual(h.calls[1].data, first); assert.equal(first.costAmount, '9999999999999999.99')
  h.state.createForm.remark = '核准后实际'; await h.state.create()
  assert.notEqual(h.calls[2].data.requestId, first.requestId)
  for (const value of ['-1', '1.001', '10000000000000000']) { h.state.createForm.costAmount = value; await h.state.create() }
  h.state.createForm.costAmount = '0'; h.state.createForm.feeDate = '2000-01-01'; await h.state.create()
  h.state.createForm.feeDate = '2099-02-30'; await h.state.create(); assert.equal(h.calls.length, 3)
})

test('PC 更正失败重试稳定键、重复点击只发一次，权限和当前状态再次校验', async () => {
  const h = harness(); await h.state.load(); h.state.openCreate()
  h.state.createForm.costAmount = '0'; h.state.createForm.feeDate = '2099-01-01'
  h.record.status = 'recheck_qualified'; await h.state.create(); assert.equal(h.calls.length, 0)
  h.state.openRevise({ id: '12', costAmount: '2', feeDate: '2099-01-01' }); h.state.reviseForm.reason = '日期更正'
  h.api.reviseLabor = async (id, data) => { h.calls.push({ id, data }); throw new Error('network') }
  await h.state.revise(); await h.state.revise(); assert.equal(h.calls[0].data.requestId, h.calls[1].data.requestId)
  let release
  h.api.reviseLabor = (id, data) => { h.calls.push({ id, data }); return new Promise(resolve => { release = resolve }) }
  const pending = h.state.revise(); await h.state.revise(); h.state.closeRevise()
  assert.equal(h.calls.length, 3); assert.ok(h.state.revisionTarget.value)
  release(true); await pending; assert.equal(h.state.revisionTarget.value, undefined)
  h.state.openRevise({ id: '12', costAmount: '2', feeDate: '2099-01-01' }); h.state.reviseForm.reason = '更正'; h.deny(); await h.state.revise(); assert.equal(h.calls.length, 3)
})

test('PC 查询失败与无明细空态不同，分页和旧请求不覆盖新记录', async () => {
  const h = harness(); await h.state.load(); assert.deepEqual(h.state.rows.value, []); assert.equal(h.state.error.value, '')
  h.api.laborPage = async () => { throw new Error('SQL stack') }; await h.state.load()
  assert.match(h.state.error.value, /返工工费明细查询失败/); assert.doesNotMatch(h.state.error.value, /SQL/)
  let release
  h.api.laborPage = () => new Promise(resolve => { release = resolve }); const old = h.state.load()
  h.record.id = '9'; h.state.page.value = 2; h.api.laborPage = async (id, page) => { assert.equal(id, '9'); assert.equal(page, 2); return { list: [{ id: '22' }], total: 12 } }
  await h.state.load(); release({ list: [{ id: '11' }], total: 1 }); await old
  assert.equal(h.state.rows.value[0].id, '22'); assert.equal(h.state.total.value, 12)
})

test('PC 月费失败后折叠重开保留原载荷与请求键，成功后才开始新操作', async () => {
  const h = harness(); await h.state.load(); h.state.openCreate()
  h.state.createForm.costAmount = '200.00'; h.state.createForm.feeDate = '2099-01-01'; h.state.createForm.remark = '本月实际'
  h.api.createLabor = async (id, data) => { h.calls.push({ type: 'create', id, data }); throw new Error('network') }
  await h.state.create(); h.state.closeCreate(); h.state.openCreate()
  assert.equal(h.state.createForm.costAmount, '200.00'); await h.state.create()
  assert.deepEqual(h.calls[1].data, h.calls[0].data)
  h.api.createLabor = async (id, data) => { h.calls.push({ type: 'create', id, data }); return '12' }
  await h.state.create(); h.state.openCreate(); assert.equal(h.state.createForm.costAmount, '')
  h.state.openRevise({ id: '12', costAmount: '200.00', feeDate: '2099-01-01' }); h.state.reviseForm.costAmount = '250'; h.state.reviseForm.reason = '核准'
  h.api.reviseLabor = async (id, data) => { h.calls.push({ type: 'revise', id, data }); throw new Error('network') }
  await h.state.revise(); const first = h.calls.at(-1).data
  h.state.closeRevise(); h.state.openRevise({ id: '12', costAmount: '250.00', feeDate: '2099-02-01' }); await h.state.revise()
  assert.deepEqual(h.calls.at(-1).data, first)
})

test('PC 明确放弃本次更正后才读取最新基线，失败原请求仍可原样重试', async () => {
  const h = harness(); await h.state.load()
  h.state.openRevise({ id: '12', costAmount: '100.00', feeDate: '2099-01-01' })
  h.state.reviseForm.costAmount = '130.00'; h.state.reviseForm.reason = '核准'
  h.api.reviseLabor = async (id, data) => { h.calls.push({ id, data }); throw new Error('返工工费更正失败：当前金额已变化，请刷新后重试') }
  await h.state.revise(); const original = h.calls[0].data
  h.api.laborPage = async () => ({ list: [{ id: '12', costAmount: '120.00', feeDate: '2099-02-01' }], total: 1 })
  await h.state.load(); await h.state.revise()
  assert.deepEqual(h.calls[1].data, original)
  assert.equal(typeof h.state.restartRevise, 'function')
  await h.state.restartRevise()
  assert.equal(h.state.reviseForm.costAmount, '120.00'); assert.equal(h.state.reviseForm.feeDate, '2099-02-01')
  assert.equal(h.state.reviseForm.reason, '')
  h.state.reviseForm.costAmount = '130.00'; h.state.reviseForm.reason = '按最新值核准'; await h.state.revise()
  assert.equal(h.calls[2].data.expectedAmount, '120.00'); assert.equal(h.calls[2].data.expectedFeeDate, '2099-02-01')
  assert.notEqual(h.calls[2].data.requestId, original.requestId)
})

test('PC 重填查询失败或当前页无目标时保留草稿和原请求键', async () => {
  const h = harness(); await h.state.load()
  h.state.openRevise({ id: '12', costAmount: '100.00', feeDate: '2099-01-01' })
  h.state.reviseForm.costAmount = '130.00'; h.state.reviseForm.reason = '核准'
  h.api.reviseLabor = async (id, data) => { h.calls.push({ id, data }); throw new Error('network') }
  await h.state.revise(); const original = h.calls[0].data
  h.api.laborPage = async () => { throw new Error('SQL stack') }
  await h.state.restartRevise(); assert.match(h.state.reviseError.value, /未能读取最新工费/)
  assert.equal(h.state.reviseForm.costAmount, '130.00'); assert.equal(h.state.reviseForm.reason, '核准')
  await h.state.revise(); assert.deepEqual(h.calls[1].data, original)
  h.api.laborPage = async () => ({ list: [], total: 0 })
  await h.state.restartRevise(); assert.match(h.state.reviseError.value, /不在当前页/)
  await h.state.revise(); assert.deepEqual(h.calls[2].data, original)
})

test('PC 已作废仍可读取，但不能新增、更正或提交原已打开月费表单', async () => {
  const h = harness()
  h.api.laborPage = async () => ({ list: [{ id: '12', costAmount: '100.00', feeDate: '2099-01-01' }], total: 1 })
  await h.state.load(); h.state.openCreate(); h.state.createForm.costAmount = '100'; h.state.createForm.feeDate = '2099-01-01'
  h.state.openRevise(h.state.rows.value[0]); h.state.reviseForm.reason = '核准'
  h.record.status = 'voided'
  assert.equal(h.state.canAdd.value, false); assert.equal(h.state.canRevise.value, false)
  await h.state.create(); await h.state.revise(); await h.state.restartRevise()
  assert.equal(h.calls.length, 0)
  await h.state.load(); assert.equal(h.state.rows.value.length, 1)
  h.state.closeRevise(); h.state.openRevise(h.state.rows.value[0]); assert.equal(h.state.revisionTarget.value, undefined)
})

test('PC 完成模型/载荷无金额日期，仍保留附件、备注及原确认', () => {
  const page = readFileSync(new URL('views/project/reworkRecord/index.vue', sourceRoot), 'utf8')
  const finishModel = page.match(/interface ProjectReworkFinishForm\s*\{([\s\S]*?)\}/)[1]
  const payload = page.match(/finishRework\(finishTarget\.value\.id,\s*\{([\s\S]*?)\}\)/)[1]
  assert.doesNotMatch(finishModel, /costAmount|feeDate/); assert.doesNotMatch(payload, /costAmount|feeDate/)
  assert.match(payload, /attachmentUrls/); assert.match(payload, /remark/); assert.match(page, /confirmProjectAction/)
  assert.match(page, /ReworkLaborRecords/)
})
