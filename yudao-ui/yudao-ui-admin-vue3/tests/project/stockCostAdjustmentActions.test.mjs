import assert from 'node:assert/strict'
import test from 'node:test'
import { Vue, moduleAt, sfc, render, deferred } from './inboundReversalHarness.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'
import { toScaledQuantity } from '../../src/views/project/shared/quantity.mjs'

const ID = '9007199254740995'
const batchDisplay = moduleAt('views/project/warehouse/warehouseBatchDisplay.ts', {
  '@/views/project/shared/quantity.mjs': { toScaledQuantity },
  './warehouseError': { warehouseError: node => node + '：服务暂不可用，请重试' }
})
const display = moduleAt('views/project/stockCostAdjustment/stockCostAdjustmentDisplay.ts', { '@/views/project/warehouse/warehouseBatchDisplay': batchDisplay })
const detail = (overrides = {}) => ({
  id: ID, requestKey: 'internal-request-key', adjustmentNo: 'TZ-20261029-001',
  sourceDocumentId: '9007199254740994', sourceDocumentNo: 'RK-20261029-001', sourceItemId: '9007199254740993',
  purchasePlanItemId: '9007199254740992', batchId: '9007199254740991', warehouseId: '3', warehouseCode: 'WH-M', warehouseName: '物料库',
  materialId: '9007199254740990', materialCode: 'MAT-1', materialName: '轴承', specModel: 'A型', unit: '个',
  inboundQty: '100.0000', originalUnitPrice: '10.12345678', targetUnitPrice: '12.12345678', reason: '正式价格确认',
  status: 'warehouse_pending', statusName: '待仓库核对', checkRound: 0, checkedPriceVersion: null, checkedUnitPrice: null,
  checkerUserId: null, checkerName: null, checkTime: null, applicantUserId: '194', applicantName: '采购员', submitTime: '2026-10-29 10:00:00',
  financeUserId: null, financeName: null, financeTime: null, decisionReason: null, processDefinitionKey: 'stock-cost-flow', processInstanceId: 'flow-id',
  beforeUnitPrice: null, beforeAmount: null, afterAmount: null, differenceAmount: null, remainingQty: null,
  beforeRemainingAmount: null, afterRemainingAmount: null, createTime: '2026-10-29 09:00:00',
  currentUnitPrice: '10.12345678', currentPriceVersion: 0, currentRemainingQty: '40.0000', canUpdate: false, canSubmit: false,
  task: { taskId: 'task-1', taskName: '仓库核对', taskDefinitionKey: 'stock_cost_warehouse_check', canApprove: true, canReject: true },
  approvalDetail: { todoTask: { id: 'task-1', signEnable: false, reasonRequire: false }, activityNodes: [] },
  nextApprovalNodes: null, vouchers: [], impacts: [], logs: [], ...overrides
})
function actions(options = {}) {
  const calls = [], messages = [], emitted = [], permissions = Vue.reactive(new Set(options.permissions ?? ['project:stock-cost-adjustment:check']))
  const props = Vue.reactive({ detail: options.detail || detail(), active: true })
  const requests = []
  const transport = {
    get: async input => { requests.push(input); return detail({ ...props.detail, nextApprovalNodes: options.nextApprovalNodes || [] }) },
    put: async input => {
      requests.push(input)
      const kind = input.url.endsWith('/approve') ? 'approve' : 'reject'
      calls.push([kind, structuredClone(input.data)])
      return kind === 'reject' ? true : options.approve ? options.approve(input.data) : { status: 'finance_pending', statusName: '待财务审核' }
    }
  }
  const api = moduleAt('api/project/stockCostAdjustment/index.ts', {
    '@/config/axios': transport,
    '@/api/project/warehouse': moduleAt('api/project/warehouse/index.ts', { '@/config/axios': {} }),
    '@/utils/dateDisplay': moduleAt('utils/dateDisplay.ts')
  }).ProjectStockCostAdjustmentApi
  const component = sfc('views/project/stockCostAdjustment/StockCostAdjustmentActions.vue', {
    '@/api/project/stockCostAdjustment': { ProjectStockCostAdjustmentApi: api },
    '@/utils/permission': { checkPermi: keys => keys.some(key => permissions.has(key)) },
    '@/views/project/shared/confirmProjectAction.mjs': { confirmProjectAction: (_confirm, content) => confirmProjectAction(options.confirm || (async () => true), content) },
    '@/components/SimpleProcessDesignerV2/src/consts': { CandidateStrategy: { APPROVE_USER_SELECT: 34, START_USER_SELECT: 35 } },
    './stockCostAdjustmentDisplay': display
  }, messages)
  const scope = Vue.effectScope()
  const state = scope.run(() => component.setup(props, { expose() {}, emit: (...args) => emitted.push(args) }))
  return { component, state, props, permissions, calls, messages, emitted, api, dispose: () => scope.stop() }
}

test('PH2-034详情保留原价/当前价及红蓝/影响事实，不裸露内部ID或使用当前价改写历史', async () => {
  const value = detail({ status: 'posted', statusName: '已入账', task: null, checkRound: 2, checkedPriceVersion: 1,
    checkedUnitPrice: '12.12345678', beforeUnitPrice: '10.12345678', beforeAmount: '1012.345678000000', afterAmount: '1212.345678000000', differenceAmount: '200.000000000000',
    remainingQty: '40.0000', beforeRemainingAmount: '404.938271200000', afterRemainingAmount: '484.938271200000',
    checkerName: '王库管', checkTime: '2026-10-29 11:00:00', financeName: '财务员', financeTime: '2026-10-29 12:00:00',
    currentUnitPrice: '19.12345678',
    vouchers: [{ id: '8', voucherNo: 'HZ-001', voucherType: 'RED', sourceDocumentNo: 'RK-20261029-001', quantity: '-100.0000', unitPrice: '10.12345678', amount: '-1012.345678000000', operatorName: '财务员', operateTime: '2026-10-29 12:00:00' }, { id: '9', voucherNo: 'LZ-001', voucherType: 'BLUE', sourceDocumentNo: 'RK-20261029-001', quantity: '100.0000', unitPrice: '12.12345678', amount: '1212.345678000000', operatorName: '财务员', operateTime: '2026-10-29 12:00:00' }],
    impacts: [{ id: '10', requisitionNo: 'LL-公司001', ownerType: 'company', projectName: null, consumedQty: '60.0000', occurDate: '2026-09-05', beforeAmount: '607.41', afterAmount: '727.41', differenceAmount: '120.00', beforeCalculationAmount: '607.407406800000', afterCalculationAmount: '727.407406800000', operatorName: '财务员', operateTime: '2026-10-29 12:00:00' }],
    logs: [{ id: '11', actionName: '完成本轮仓库核对', reason: '核对最新价', operatorName: '王库管', operateTime: '2026-10-29 11:00:00', beforeSnapshot: { checkedUnitPrice: '10.12345678', checkRound: '1', id: ID }, afterSnapshot: { checkedUnitPrice: '12.12345678', checkRound: '2', id: ID } }]
  })
  const component = sfc('views/project/stockCostAdjustment/StockCostAdjustmentDetail.vue', { './stockCostAdjustmentDisplay': display })
  const props = Vue.reactive({ detail: value, active: true })
  const state = component.setup(props, { expose() {}, emit() {} })
  const html = await render(component, state, props)
  for (const expected of ['调整数量', '库存数量', '原入库单价', '正式单价', '差异金额', '审核人', '10.12345678', '12.12345678', '19.12345678', 'HZ-001', 'LZ-001', '-1012.35', 'LL-公司001', '公司', '2026-09-05', '607.41', '727.41', '核对最新价', '王库管', '财务员']) assert.ok(html.includes(expected), expected)
  assert.doesNotMatch(html, /900719925474|internal-request-key/)
})

test('PH2-034本人当前任务与独立阶段权限共同准入，旧审批权限不授权', async () => {
  for (const permissions of [[], ['project:approval:update'], ['project:stock-cost-adjustment:query'], ['project:stock-cost-adjustment:finance']]) {
    const h = actions({ permissions }); await h.state.runAction('approve')
    assert.equal(h.calls.length, 0); h.dispose()
  }
  const h = actions(); h.state.reason.value = '批次核对一致'; await h.state.runAction('approve')
  assert.deepEqual(h.calls, [['approve', { adjustmentId: ID, taskId: 'task-1', reason: '批次核对一致' }]])
  assert.equal(h.emitted.filter(event => event[0] === 'completed').length, 1); h.dispose()
})

test('PH2-034拒绝意见必填，已拒绝和非本人任务均不能再次办理', async () => {
  const h = actions(); await h.state.runAction('reject'); assert.equal(h.calls.length, 0)
  h.state.reason.value = '批次信息需重核'; await h.state.runAction('reject')
  assert.equal(h.calls[0][0], 'reject'); assert.equal(h.calls[0][1].reason, '批次信息需重核'); h.dispose()
  for (const override of [{ status: 'rejected', statusName: '已拒绝', task: null }, { task: null }, { task: { ...detail().task, canApprove: false, canReject: false } }]) {
    const blocked = actions({ detail: detail(override) }); await blocked.state.runAction('approve'); assert.equal(blocked.calls.length, 0); blocked.dispose()
  }
})

test('PH2-034财务返回重核状态不能提示已入账，按实际结果刷新', async () => {
  const h = actions({ permissions: ['project:stock-cost-adjustment:finance'], detail: detail({ status: 'finance_pending', statusName: '待财务审核', task: { ...detail().task, taskDefinitionKey: 'stock_cost_finance_post' } }), approve: async () => ({ status: 'warehouse_pending', statusName: '待仓库核对' }) })
  await h.state.runAction('approve')
  assert.match(h.messages.join(), /重新核对/); assert.doesNotMatch(h.messages.join(), /已入账/)
  assert.equal(h.emitted.filter(event => event[0] === 'completed').length, 1); h.dispose()
})

test('PH2-095 Web改价任务失效后停用旧操作并触发状态回读', async () => {
  const h = actions({
    permissions: ['project:stock-cost-adjustment:finance'],
    detail: detail({ status: 'finance_pending', statusName: '待财务审核',
      impactPreview: { beforeInventoryAmount: '404.9382712', afterInventoryAmount: '484.9382712', inventoryDifferenceAmount: '80', impacts: [] },
      task: { ...detail().task, taskDefinitionKey: 'stock_cost_finance_post' } }),
    approve: async () => { throw Object.assign(new Error('流程任务不存在'), { code: 1009005002 }) }
  })
  h.state.reason.value = '核对完成'
  await h.state.runAction('approve')
  assert.equal(h.calls[0]?.[0], 'approve')
  assert.deepEqual(h.emitted, [['completed']])
  assert.equal(h.state.canApprove.value, false)
  assert.equal(h.state.canReject.value, false)
  assert.doesNotMatch(h.messages.join(), /已入账/)
  await h.state.runAction('reject')
  assert.equal(h.calls.length, 1)
  h.dispose()
})

test('PH2-034确认期间忙碌防重，取消不发请求，撤权后确认失效', async () => {
  const pending = deferred(), h = actions({ confirm: () => pending.promise })
  const first = h.state.runAction('approve'); await h.state.runAction('approve')
  assert.equal(h.state.busy.value, true); h.permissions.clear(); pending.resolve(true); await first
  assert.equal(h.calls.length, 0); h.dispose()
  const canceled = actions({ confirm: async () => { throw 'cancel' } }); await canceled.state.runAction('approve')
  assert.equal(canceled.calls.length, 0); assert.equal(canceled.emitted.length, 0); canceled.dispose()
})

test('PH2-034关闭或切单后迟到办理响应不能覆盖当前上下文或报成功', async () => {
  for (const change of [h => { h.props.active = false }, h => { h.props.detail = detail({ id: '9007199254740996' }) }]) {
    const pending = deferred(), h = actions({ approve: () => pending.promise })
    const running = h.state.runAction('approve'); await Vue.nextTick(); change(h); pending.resolve({ status: 'finance_pending', statusName: '待财务审核' }); await running
    assert.equal(h.emitted.length, 0); assert.equal(h.messages.length, 0); h.dispose()
  }
})

test('PH2-034签名沿真实节点要求，失败保留意见不假成功', async () => {
  const h = actions({ detail: detail({ approvalDetail: { todoTask: { id: 'task-1', signEnable: true }, activityNodes: [] } }) })
  await h.state.runAction('approve'); assert.equal(h.calls.length, 0)
  await h.state.openSignature(); h.state.handleSigned('https://files.example/sign.png'); await h.state.runAction('approve')
  assert.equal(h.calls[0][1].signPicUrl, 'https://files.example/sign.png'); h.dispose()
  const failed = actions({ approve: async () => { throw new Error('流程尚未配置') } }); failed.state.reason.value = '已核对'
  await failed.state.runAction('approve'); assert.equal(failed.state.reason.value, '已核对')
  assert.match(failed.state.error.value, /成本调整.*失败/); assert.equal(failed.emitted.length, 0); failed.dispose()
})
test('PH2-034下一办理人只读专属预测，未选不得通过且不传流程变量', async () => {
  const h = actions()
  h.api.getNextApprovalNodes = async () => detail({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [], tasks: [] }] })
  await h.state.runAction('approve')
  assert.equal(h.calls.length, 0)
  assert.match(h.state.error.value, /选择.*办理人/)
  await h.state.openNextUsers(0)
  h.state.handleNextUsers(0, [{ id: '9007199254740997', nickname: '财务员' }])
  await h.state.runAction('approve')
  assert.deepEqual(h.calls[0][1].nextAssignees, { 'finance-step': ['9007199254740997'] })
  assert.equal('variables' in h.calls[0][1], false); h.dispose()
})

test('PH2-034预测失败不当作无需选人，关闭后迟到预测不能放行', async () => {
  const h = actions(); h.api.getNextApprovalNodes = async () => { throw new Error('预测节点读取失败') }
  await h.state.runAction('approve')
  assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /成本调整.*失败/); h.dispose()
  const pending = deferred(), late = actions()
  late.api.getNextApprovalNodes = () => pending.promise
  const running = late.state.runAction('approve'); late.props.active = false
  pending.resolve(detail({ nextApprovalNodes: [] })); await running
  assert.equal(late.calls.length, 0); late.dispose()
})
test('PH2-034实际API到动作拒绝假成功；确认显示刚读取的最新价', async () => {
  const failed = actions({ approve: async () => false }); await failed.state.runAction('approve')
  assert.equal(failed.emitted.length, 0); assert.match(failed.state.error.value, /成本调整办理失败/); failed.dispose()
  let confirmation = ''
  const h = actions({ confirm: async text => { confirmation = text } })
  h.api.getNextApprovalNodes = async () => detail({ currentUnitPrice: '19.12345678', nextApprovalNodes: [] })
  await h.state.runAction('approve')
  assert.match(confirmation, /19\.12345678/); assert.match(confirmation, /12\.12345678/); h.dispose()
})

test('PH2-034切单后旧签名回传不能写入新申请', async () => {
  const h = actions()
  await h.state.openSignature(); h.props.detail = detail({ id: '9007199254740996' })
  h.state.handleSigned('https://files.example/old-sign.png')
  assert.equal(h.state.signature.value, ''); h.dispose()
})
test('PH2-034选人弹窗晚失败不覆盖新单，日志异常数值显性显示', async () => {
  const h = actions(), pending = deferred()
  h.api.getNextApprovalNodes = async () => detail({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [], tasks: [] }] })
  await h.state.runAction('approve')
  h.state.userSelectRef.value = { open: () => pending.promise }
  const opening = h.state.openNextUsers(0)
  h.props.detail = detail({ id: '9007199254740996' })
  pending.reject(new Error('网络异常')); await opening
  assert.equal(h.state.error.value, ''); h.dispose()
  const component = sfc('views/project/stockCostAdjustment/StockCostAdjustmentDetail.vue', { './stockCostAdjustmentDisplay': display })
  const state = component.setup({ detail: detail(), active: true }, { expose() {}, emit() {} })
  assert.equal(state.snapshotRows({ checkedUnitPrice: 'invalid-price' }, {})[0].before, '记录格式异常，请核对')
})

for (const rawId of [188, '9007199254740997']) {
  test(`PH2-034办理人${typeof rawId} ID经真实选人组件重开确认仍保留，接口只传字符串`, async () => {
    const h = actions()
    h.api.getNextApprovalNodes = async () => detail({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [], tasks: [] }] })
    await h.state.runAction('approve')
    const person = { id: rawId, nickname: '财务员', deptId: 1 }
    const selector = sfc('components/UserSelectForm/index.vue', {
      '@/utils/tree': { defaultProps: {}, handleTree: rows => rows },
      '@/api/system/dept': { getSimpleDeptList: async () => [] },
      '@/api/system/user': { getSimpleUserList: async () => [person] }
    })
    const previousI18n = globalThis.useI18n
    let selectorState
    try {
      globalThis.useI18n = () => ({ t: key => key })
      selectorState = selector.setup({}, { expose() {}, emit(event, index, users) { if (event === 'confirm') h.state.handleNextUsers(index, users) } })
    } finally {
      if (previousI18n === undefined) delete globalThis.useI18n
      else globalThis.useI18n = previousI18n
    }
    const opened = []
    h.state.userSelectRef.value = { open: async (index, selected) => { opened.push({ index, selected }); await selectorState.open(index, selected) } }
    await h.state.openNextUsers(0)
    selectorState.selectedUserIdList.value = [rawId]
    await selectorState.submitForm()
    await h.state.openNextUsers(0)
    await selectorState.submitForm()
    assert.deepEqual(opened[1], { index: 0, selected: [{ id: rawId, nickname: '财务员' }] })
    assert.deepEqual(h.state.selectedUsers.value['finance-step'].map(user => user.id), [String(rawId)])
    await h.state.runAction('approve')
    assert.deepEqual(h.calls[0][1].nextAssignees, { 'finance-step': [String(rawId)] })
    assert.equal(JSON.stringify(h.calls[0][1]).includes('rawId'), false)
    h.dispose()
  })
}

test('PH2-034保留选人原ID后关闭或撤权仍拒绝旧确认回调', async () => {
  for (const invalidate of [h => { h.props.active = false }, h => h.permissions.clear()]) {
    const h = actions()
    h.api.getNextApprovalNodes = async () => detail({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [], tasks: [] }] })
    await h.state.runAction('approve'); await h.state.openNextUsers(0)
    invalidate(h)
    h.state.handleNextUsers(0, [{ id: 188, nickname: '财务员' }])
    assert.deepEqual(h.state.selectedUsers.value, {})
    await h.state.runAction('approve'); assert.equal(h.calls.length, 0); h.dispose()
  }
})


for (const stored of [true, false]) {
  test('PH2-034策略34候选人只读原样提交：' + (stored ? '已保存map' : 'ASSIGN_EMPTY指定'), async () => {
    // 依据真实BpmTaskServiceImpl 726–748：已存map不覆盖，未存map必须由请求提供人员。
    const assigned = stored ? { 'finance-step': ['188'] } : {}
    const approveProtocol = async data => {
      if (!assigned['finance-step']?.length) {
        const ids = data.nextAssignees?.['finance-step']
        if (!ids?.length) throw new Error('下一节点审批人未配置')
        assigned['finance-step'] = [...ids]
      }
      return { status: 'finance_pending', statusName: '待财务审核' }
    }
    const probe = actions({ approve: approveProtocol })
    if (stored) {
      await probe.api.approve({ adjustmentId: ID, taskId: 'task-1', nextAssignees: { 'finance-step': ['189'] } })
      assert.deepEqual(assigned['finance-step'], ['188'])
    } else {
      await assert.rejects(() => probe.api.approve({ adjustmentId: ID, taskId: 'task-1' }), /下一节点审批人未配置/)
      assert.deepEqual(assigned, {})
    }
    probe.dispose()
    const h = actions({
      nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [{ id: '188', nickname: '财务员' }], tasks: [] }],
      approve: approveProtocol
    })
    let opened = 0
    h.state.userSelectRef.value = { open: async () => { opened++ } }
    await h.state.runAction('approve')
    await h.state.openNextUsers(0)
    h.state.handleNextUsers(0, [{ id: 189, nickname: '其他人' }])
    assert.equal(h.state.error.value, '')
    assert.equal(h.state.selectionNodes.value.length, 1)
    assert.equal(opened, 0)
    assert.deepEqual(assigned['finance-step'], ['188'])
    assert.deepEqual(h.calls, [['approve', { adjustmentId: ID, taskId: 'task-1', reason: '', nextAssignees: { 'finance-step': ['188'] } }]])
    const html = await render(h.component, h.state, h.props)
    assert.match(html, /财务员/); assert.doesNotMatch(html, /选择办理人|其他人/)
    assert.equal(h.emitted.filter(event => event[0] === 'completed').length, 1)
    h.dispose()
  })
}

test('PH2-034无候选人34仍必选，35已有任务仍沿原节点约束', async () => {
  const h = actions({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 34, candidateUsers: [], tasks: [] }] })
  await h.state.runAction('approve')
  assert.equal(h.calls.length, 0); assert.equal(h.state.selectionNodes.value.length, 1)
  assert.match(h.state.error.value, /选择.*办理人/); h.dispose()
  const assigned = actions({ nextApprovalNodes: [{ id: 'finance-step', name: '财务办理人', candidateStrategy: 35, candidateUsers: [], tasks: [{ id: 'existing-task' }] }] })
  await assigned.state.runAction('approve')
  assert.equal(assigned.state.selectionNodes.value.length, 0)
  assert.equal('nextAssignees' in assigned.calls[0][1], false); assigned.dispose()
})
