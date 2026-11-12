import test from 'node:test'
import assert from 'node:assert/strict'
import { getBusinessErrorMessage } from '../../src/config/axios/businessError.mjs'
import { A, D, W, Vue, application, deferred, dialog, render, reversalApi, row, sfc } from './inboundReversalHarness.mjs'

for (const [inboundType, sourceType] of [['purchase', 'project_purchase_inbound'], ['acceptance', 'product_inbound']]) {
  test(`PH2-036 ${inboundType} 真实API及SFC明确映射来源、保留大ID、首次申请仅报已提交`, async () => {
    const h = dialog(); await h.state.open(row({ inboundType })); h.state.reason.value = '  数量录入有误  '
    assert.equal(h.state.canApply.value, true)
    await h.state.submit()
    const request = h.calls.find(c => c[0] === 'submit')[1]
    assert.deepEqual(request.data, { sourceType, sourceDocumentId: D, warehouseId: W, requestKey: 'request-1', reason: '数量录入有误' })
    assert.equal(request.url, '/project/inbound-reversal/submit')
    assert.deepEqual(h.calls[0][1].params, { sourceType, sourceDocumentId: D, warehouseId: W })
    assert.deepEqual(h.messages, ['冲销申请已提交']); assert.equal(h.state.canApply.value, false)
    assert.doesNotMatch(h.messages.join(), /已冲销/)
  })
}
test('PH2-036 缺仓、无查询权限不读历史，无修改权限仅看记录', async () => {
  for (const options of [{ props: { warehouseId: '' } }, { permissions: [] }]) {
    const h = dialog(options); await h.state.open(row()); h.state.reason.value = '原因'; await h.state.submit()
    assert.equal(h.calls.length, 0); assert.match(h.state.historyError.value, /仓库|权限/); assert.equal(h.state.canApply.value, false)
  }
  const h = dialog({ permissions: ['query'] }); await h.state.open(row()); h.state.reason.value = '原因'; await h.state.submit()
  assert.equal(h.calls.filter(c => c[0] === 'submit').length, 0)
  assert.doesNotMatch(await render(h.component, h.state, h.props), /提交冲销申请/)
})
test('PH2-036 提交失败保留原因，相同内容重试同一键，改内容生成新键', async () => {
  const sent = [], h = dialog({ transport: { post: async p => { sent.push(p.data); throw new Error('Network Error') } } })
  await h.state.open(row()); h.state.reason.value = '原原因'
  await h.state.submit(); await h.state.submit(); h.state.reason.value = '修改原因'; await h.state.submit()
  assert.equal(sent.length, 3); assert.equal(sent[0].requestKey, sent[1].requestKey); assert.notEqual(sent[1].requestKey, sent[2].requestKey)
  assert.equal(h.state.reason.value, '修改原因'); assert.match(h.state.submitError.value, /冲销申请提交失败/)
  assert.deepEqual(h.messages, [])
})
test('PH2-036 服务器拒绝原因经实际axios错误转换后可见，不展示底层堆栈', async () => {
  const h = dialog(); await h.state.open(row()); h.state.reason.value = '原因'
  h.transport.post = async () => { throw new Error(getBusinessErrorMessage('入库数量冲销失败：原单已有领用，不能冲销')) }
  await h.state.submit(); assert.match(h.state.submitError.value, /原单已有领用/)
  h.transport.post = async () => { throw new Error('java.lang.Exception SQL stack at file') }
  await h.state.submit(); assert.doesNotMatch(h.state.submitError.value, /java|Exception|SQL|stack/)
})
test('PH2-036 拒绝后新申请使用新键，原拒绝和后续申请全部保留', async () => {
  let records = [], posted = 0
  const sent = [], h = dialog({ transport: { get: async () => records, post: async p => { sent.push(p.data); posted++; records = [application({ approvalStatus: 'rejected', decisionUserId: '31', decisionUserName: '李审核', decisionReason: '请补充原因', decisionTime: '2026-10-27 10:30:00' }), ...(posted > 1 ? [application({ id: '9007199254740996', reason: p.data.reason })] : [])]; return posted === 1 ? A : '9007199254740996' } } })
  await h.state.open(row()); h.state.reason.value = '第一次'; await h.state.submit()
  assert.equal(h.state.canApply.value, true)
  h.state.reason.value = '补充原因后重新申请'; await h.state.submit()
  assert.notEqual(sent[0].requestKey, sent[1].requestKey); assert.equal(h.state.history.value.length, 2)
  assert.deepEqual(h.state.history.value.map(a => a.approvalStatus), ['rejected', 'processing'])
  const html = await render(h.component, h.state, h.props)
  assert.match(html, /李审核/); assert.match(html, /请补充原因/); assert.match(html, /补充原因后重新申请/)
})
for (const scenario of [{ status: 'processing' }, { status: 'approved' }, { original: 'reversed' }]) {
  test(`PH2-036 ${JSON.stringify(scenario)} 只有历史不能再次申请`, async () => {
    const h = dialog({ transport: { get: async () => scenario.status ? [application({ approvalStatus: scenario.status })] : [] } })
    await h.state.open(row({ status: scenario.original || 'confirmed' })); h.state.reason.value = '原因'; await h.state.submit()
    assert.equal(h.state.canApply.value, false); assert.equal(h.calls.filter(c => c[0] === 'submit').length, 0)
    assert.doesNotMatch(await render(h.component, h.state, h.props), /提交冲销申请/)
  })
}
test('PH2-036 历史加载失败或结构异常不视为空历史，重试后才放开申请', async () => {
  for (const response of [undefined, {}, [application({ warehouseId: '2' })], [application({ approvalStatus: 'unknown' })]]) {
    const h = dialog({ transport: { get: async () => response } }); await h.state.open(row())
    assert.equal(h.state.canApply.value, false); assert.match(h.state.historyError.value, /冲销历史加载失败/)
    h.transport.get = async () => []; await h.state.loadHistory(); assert.equal(h.state.canApply.value, true)
  }
  const h = dialog({ transport: { get: async () => { throw new Error('SQL stack') } } }); await h.state.open(row())
  assert.match(h.state.historyError.value, /冲销历史加载失败/); assert.doesNotMatch(h.state.historyError.value, /SQL|stack/)
})
test('PH2-036 历史和提交加载中均阻止重复请求', async () => {
  const pending = deferred(), h = dialog({ transport: { get: () => pending.promise } })
  const opening = h.state.open(row()); h.state.reason.value = '原因'; await h.state.submit(); assert.equal(h.calls.length, 0)
  pending.resolve([]); await opening
  const saving = deferred(); let count = 0
  h.transport.post = () => { count++; return saving.promise }
  const first = h.state.submit(); await h.state.submit(); assert.equal(count, 1)
  saving.resolve(A); await first
})
test('PH2-036 切单及关闭后迟到历史响应不串单', async () => {
  const pending = deferred(), h = dialog({ transport: { get: p => p.params.sourceDocumentId === D ? pending.promise : Promise.resolve([]) } })
  const old = h.state.open(row()); await h.state.open(row({ id: '80', inboundNo: '新单' }))
  pending.resolve([application()]); await old
  assert.equal(h.state.target.value.inboundNo, '新单'); assert.deepEqual(h.state.history.value, []); assert.equal(h.state.canApply.value, true)
  const late = deferred(); h.transport.get = () => late.promise; const loading = h.state.loadHistory()
  h.state.close(); late.resolve([]); await loading; assert.equal(h.state.visible.value, false); assert.equal(h.state.canApply.value, false)
})
test('PH2-036 切仓或切单后旧提交不修改新会话、不错误提示成功', async () => {
  const pending = deferred(), h = dialog({ transport: { post: () => pending.promise } })
  await h.state.open(row()); h.state.reason.value = '原因'; const old = h.state.submit()
  await h.state.open(row({ id: '80', inboundNo: '新单' })); h.state.reason.value = '新原因'
  pending.resolve(A); await old
  assert.equal(h.state.target.value.inboundNo, '新单'); assert.equal(h.state.reason.value, '新原因'); assert.deepEqual(h.messages, [])
  h.props.warehouseId = '3'; await Vue.nextTick(); assert.equal(h.state.visible.value, false)
})
for (const failure of ['history', 'list']) {
  test(`PH2-036 提交成功后${failure}刷新失败保留成功状态，只查询重试不重提`, async () => {
    const h = dialog(); await h.state.open(row()); h.state.reason.value = '原因'
    if (failure === 'history') h.transport.get = async () => { throw new Error('network') }
    else h.props.refreshList = async () => false
    await h.state.submit(); await h.state.submit()
    assert.equal(h.calls.filter(c => c[0] === 'submit').length, 1); assert.deepEqual(h.messages, ['冲销申请已提交'])
    assert.equal(h.state.canApply.value, false)
    assert.match([h.state.notice.value, h.state.historyError.value, h.state.refreshError.value].join(), /已提交/)
    h.transport.get = async () => [application()]; h.props.refreshList = async () => true
    await h.state.retryRefresh(); await h.state.submit()
    assert.equal(h.calls.filter(c => c[0] === 'submit').length, 1); assert.equal(h.state.history.value.length, 1)
  })
}
test('PH2-036 申请成功必须有效ID，空原因、超长原因和非确认原单不发提交', async () => {
  const h = dialog(); await h.state.open(row())
  for (const reason of ['', ' '.repeat(4), '中'.repeat(501)]) { h.state.reason.value = reason; await h.state.submit() }
  assert.equal(h.calls.filter(c => c[0] === 'submit').length, 0)
  h.state.reason.value = '原因'; h.transport.post = async () => true; await h.state.submit()
  assert.deepEqual(h.messages, []); assert.match(h.state.submitError.value, /冲销申请提交失败/)
  await h.state.open(row({ status: 'draft' })); h.state.reason.value = '原因'; await h.state.submit(); assert.equal(h.state.canApply.value, false)
})
test('PH2-036 API get与历史保留合同，拒绝不安全数字ID和超范围ID', async () => {
  const calls = [], api = reversalApi({ get: async p => { calls.push(p); return { application: application(), history: [application()] } } }).InboundReversalApi
  const detail = await api.get(A, W); assert.equal(detail.application.id, A); assert.equal(calls[0].url, '/project/inbound-reversal/get'); assert.deepEqual(calls[0].params, { id: A, warehouseId: W })
  for (const invalid of [Number.MAX_SAFE_INTEGER + 1, '9223372036854775808', '', '0']) await assert.rejects(api.get(invalid, W))
  assert.equal(calls.length, 1)
})
test('PH2-036 历史真实模板展示名称/时间/多行原因，BPM只显示真实字段且不漏技术ID', async () => {
  const api = reversalApi({}), current = application({ approvalStatus: 'rejected', reason: '第一行\n第二行', decisionUserId: '31', decisionUserName: '李审核', decisionReason: '需补充', decisionTime: '2026-10-27 12:00:00' })
  const component = sfc('views/project/material/inbound/InboundReversalHistory.vue', { '@/api/project/material/inboundReversal': api })
  const props = { application: current, history: [current], historyTasks: [{ id: 'technical-task-id', name: '经理审核', status: 3, reason: '不同意', endTime: '2026-10-27 12:00:00' }] }
  const state = component.setup(props, { expose() {}, emit() {} }), html = await render(component, state, props)
  for (const text of ['物料库', '王库管', '李审核', '第一行', '第二行', '经理审核', '不同意', '2026-10-27']) assert.ok(html.includes(text), text)
  assert.doesNotMatch(html, /technical-task-id|custom-flow|flow-1|900719925474099[345]|处理人待确定|未记录审核人/)
})
