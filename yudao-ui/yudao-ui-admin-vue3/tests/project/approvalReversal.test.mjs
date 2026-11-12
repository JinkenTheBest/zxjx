import assert from 'node:assert/strict'
import test from 'node:test'
import { A, Vue, application, deferred, moduleAt, sfc, render, reversalApi, warehouse } from './inboundReversalHarness.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'

const stockCostApi = moduleAt('api/project/stockCostAdjustment/index.ts', { '@/config/axios': {}, '@/api/project/warehouse': warehouse, '@/utils/dateDisplay': moduleAt('utils/dateDisplay.ts') })

function center() {
  const calls = [], mounted = [], panelProps = {}, actions = [], current = application()
  const stockPanels = [], stockCompletions = []
  const stockApi = { readStockCostAdjustmentDetail(value, expectedId) { calls.push(['stock-read', value, expectedId]); return stockCostApi.readStockCostAdjustmentDetail(value, expectedId) } }
  const task = { applicationType: 'inbound_reversal', applicationId: A, applicationNo: current.sourceNo, processInstanceId: 'flow-1', taskId: 't1', approvalStatus: 'processing' }
  const api = {
    getTodoPage: async params => { calls.push(['todo', params]); return { list: [task], total: 1 } },
    getDonePage: async params => { calls.push(['done', params]); return { list: [], total: 0 } },
    getDetail: async () => ({ application: task, inboundReversal: { application: current, history: [current] }, historyTasks: [{ id: 't1', name: '实际审批节点', status: 1, reason: '', createTime: '2026-10-27 10:20:00' }], approvalDetail: { todoTask: { id: 't1', name: '实际审批节点' } }, versionChain: [] })
  }
  const forbiddenPanel = (label, props) => Vue.defineComponent({ props, setup(values) { mounted.push(label); panelProps[label] = { ...values }; return () => Vue.h('span', label) } })
  const deps = {
    '@/api/project/stockCostAdjustment': stockApi,
    '@/views/project/stockCostAdjustment/StockCostAdjustmentDetail.vue': Vue.defineComponent({ props: ['detail', 'active'], emits: ['completed'], setup(props, { emit }) { stockPanels.push({ ...props }); stockCompletions.push(() => emit('completed')); return () => Vue.h('div', '成本调整专属详情') } }),
    '@/api/project/material/inboundReversal': reversalApi({}),
    '@/views/project/material/inbound/InboundReversalHistory.vue': sfc('views/project/material/inbound/InboundReversalHistory.vue'),
    '@/api/project/approval': { ProjectApprovalApi: api },
    '@/views/project/shared/ProjectApplicationApprovalActions.vue': Vue.defineComponent({ setup() { actions.push(true); return () => Vue.h('div', '当前节点办理') } }),
    '@/api/project/costApply': { ProjectCostApplyApi: { getCostApply: async () => { calls.push(['cost']); return {} } } },
    '@/api/project/materialRequisition': { ProjectMaterialRequisitionApi: { getRequisition: async () => { calls.push(['requisition']); return {} } } },
    '@/api/project/planApproval': { ProjectPlanApprovalApi: { getPlan: async () => { calls.push(['plan']); return {} } } },
    '../planApproval/purchaseItems': { isUnpricedPurchase: () => false },
    '../planApproval/planApprovalTypes': { getPlanApprovalTypeLabel: () => '计划' },
    '@/utils/numberDisplay': { formatDecimalDisplay: String },
    '@/views/project/shared/ProjectApprovalTracePanel.vue': forbiddenPanel('trace', ['businessId', 'businessType']),
    '@/views/project/shared/ProjectAttachmentPanel.vue': forbiddenPanel('attachment', ['readonly', 'bizId', 'objectCode']),
    '@/views/project/shared/ProjectOperationLogPanel.vue': forbiddenPanel('operation', ['scope'])
  }
  const component = sfc('views/project/approval/index.vue', deps)
  const state = component.setup({}, { expose() {}, emit() {} })
  return { component, state, api, task, calls, mounted, panelProps, actions, stockApi, stockPanels, stockCompletions }
}
test('PH2-036 中心新类型直接用C2详情，不落入plan API且保留中文类型', async () => {
  const h = center(); h.state.selectedTask.value = h.task; h.state.detailVisible.value = true; await h.state.loadDetail()
  assert.equal(h.calls.filter(c => c[0] === 'plan').length, 0)
  assert.equal(h.state.applicationTypeLabel('inbound_reversal'), '入库数量冲销')
  assert.equal(h.state.detail.value.inboundReversal.application.reason, '本次申请原因')
  assert.equal(h.state.businessDetailError.value, '')
})
test('PH2-036 中心新类型真实分支不挂trace、附件、operation，旧三类仍保留', async () => {
  const expected = {
    cost_apply: { objectCode: 'project_cost_apply', traceType: 'cost-apply', detailApi: 'cost' },
    material_requisition: { objectCode: 'project_material_requisition', traceType: 'material-requisition', detailApi: 'requisition' },
    plan_approval: { objectCode: 'project_plan_approval', traceType: 'plan-approval', detailApi: 'plan' }
  }
  for (const type of ['inbound_reversal', 'cost_apply', 'material_requisition', 'plan_approval']) {
    const h = center(); h.task.applicationType = type; h.task.projectId = '11'; h.state.selectedTask.value = h.task; h.state.detailVisible.value = true
    await h.state.loadDetail(); const html = await render(h.component, h.state)
    assert.deepEqual(h.mounted.sort(), type === 'inbound_reversal' ? [] : ['attachment', 'operation', 'trace'])
    assert.deepEqual(h.calls.filter(c => ['cost', 'requisition', 'plan'].includes(c[0])).map(c => c[0]), expected[type] ? [expected[type].detailApi] : [])
    if (type === 'inbound_reversal') {
      assert.deepEqual(h.panelProps, {})
      assert.match(html, /本次申请原因/); assert.match(html, /实际审批节点/)
    } else {
      assert.deepEqual(h.panelProps.trace, { businessId: A, businessType: expected[type].traceType })
      assert.deepEqual(h.panelProps.attachment, { readonly: type === 'plan_approval', bizId: A, objectCode: expected[type].objectCode })
      assert.deepEqual(h.panelProps.operation.scope, { type: 'object', projectId: '11', objectCode: expected[type].objectCode, bizId: A })
    }
  }
})
test('PH2-036 中心缺冲销详情明确失败并阻断办理，不静默显示空业务', async () => {
  const h = center(); h.api.getDetail = async () => ({ application: h.task })
  h.state.selectedTask.value = h.task; await h.state.loadDetail()
  assert.match([h.state.detailError.value, h.state.businessDetailError.value].join(), /冲销.*详情.*失败/)
  assert.equal(h.calls.filter(c => c[0] === 'plan').length, 0)
  await render(h.component, h.state); assert.equal(h.actions.length, 0)
})
test('PH2-036 冲销中心详情未加载完成前不挂审批办理，加载成功才允许核对办理', async () => {
  const h = center(), pending = deferred(), original = await h.api.getDetail()
  h.api.getDetail = () => pending.promise
  h.state.selectedTask.value = h.task; h.state.detailVisible.value = true
  const loading = h.state.loadDetail()
  await render(h.component, h.state); assert.equal(h.actions.length, 0)
  pending.resolve(original); await loading
  await render(h.component, h.state); assert.equal(h.actions.length, 1)
})
test('PH2-036 审批完成刷新同一申请详情和列表', async () => {
  const h = center(); let detailCalls = 0
  const original = h.api.getDetail
  h.api.getDetail = async () => { detailCalls++; return original() }
  h.state.selectedTask.value = h.task; h.state.detailVisible.value = true
  await h.state.handleApprovalCompleted()
  assert.equal(detailCalls, 1); assert.equal(h.calls.filter(c => c[0] === 'todo').length, 2)
  assert.equal(h.calls.filter(c => c[0] === 'plan').length, 0)
})
test('PH2-036 复用真实审批动作与API，批准拒绝只发送当前任务及意见', async () => {
  const requests = [], emitted = [], messages = []
  const api = moduleAt('api/project/approval/index.ts', {
    '@/config/axios': { get: async () => ({ approvalDetail: { todoTask: { id: 't1', name: '经理审批' } } }), put: async request => { requests.push(request); return true } },
    '@/hooks/web/useEmitt': { useEmitt: () => ({ emitter: { emit() {} } }) }
  })
  const component = sfc('views/project/shared/ProjectApplicationApprovalActions.vue', { '@/api/project/approval': api, '@/views/project/shared/confirmProjectAction.mjs': { confirmProjectAction } }, messages)
  const state = component.setup(Vue.reactive({ processInstanceId: 'flow-1', applicationNo: 'RK-001' }), { expose() {}, emit: (...args) => emitted.push(args) })
  await state.loadContext(); state.reason.value = '核对通过'; await state.runAction('approve')
  state.reason.value = '原因不充分'; await state.runAction('reject')
  assert.deepEqual(requests.map(p => [p.url, p.data]), [['/project/approval/task/approve', { id: 't1', reason: '核对通过' }], ['/project/approval/task/reject', { id: 't1', reason: '原因不充分' }]])
  assert.equal(emitted.filter(e => e[0] === 'completed').length, 2)
})

function stockCenter() {
  const h = center()
  h.task.applicationType = 'stock_cost_adjustment'; h.task.applicationNo = 'CBTZ-001'; h.task.approvalStatus = 'warehouse_pending'
  const stockCostAdjustment = {
    id: A, adjustmentNo: 'CBTZ-001', status: 'warehouse_pending', statusName: '待仓库核对',
    sourceDocumentId: '101', sourceDocumentNo: 'CG-001', sourceItemId: '102', purchasePlanItemId: '103', batchId: '104',
    warehouseId: '201', warehouseCode: 'WL', warehouseName: '物料库', materialId: '301', materialCode: 'M-1', materialName: '钢材', specModel: null, unit: '件',
    inboundQty: '100.0000', originalUnitPrice: '10.00000000', targetUnitPrice: '12.12345678', reason: '正式定价',
    checkedUnitPrice: null, checkerUserId: null, checkerName: null, checkTime: null, checkRound: 0, checkedPriceVersion: null,
    applicantUserId: '194', applicantName: '采购', submitTime: '2026-10-29 17:44:45', createTime: '2026-10-29 17:44:45',
    financeUserId: null, financeName: null, financeTime: null, decisionReason: null, processDefinitionKey: 'stock-flow', processInstanceId: 'flow-1',
    beforeUnitPrice: null, beforeAmount: null, afterAmount: null, differenceAmount: null, remainingQty: null, beforeRemainingAmount: null, afterRemainingAmount: null,
    requestKey: 'request-1', currentUnitPrice: '10.00000000', currentRemainingQty: '40.0000', currentPriceVersion: 0,
    canUpdate: false, canSubmit: false, task: { taskId: 't1', taskName: '仓库核对', taskDefinitionKey: 'stock_cost_warehouse_check', canApprove: true, canReject: true },
    approvalDetail: { todoTask: { id: 't1' } }, nextApprovalNodes: null, vouchers: [], impacts: [], logs: [],
    impactPreview: { beforeInventoryAmount: '400.00', afterInventoryAmount: '484.9382712', inventoryDifferenceAmount: '84.9382712', impacts: [] }
  }
  h.api.getDetail = async () => ({ application: h.task, stockCostAdjustment })
  h.state.selectedTask.value = h.task; h.state.detailVisible.value = true
  return { ...h, stockCostAdjustment }
}

test('PH2-034 审批中心新类型只分派专属详情和动作，旧业务查询及面板零调用', async () => {
  const h = stockCenter(); await h.state.loadDetail(); await render(h.component, h.state)
  assert.equal(h.state.applicationTypeLabel('stock_cost_adjustment'), '成本调整')
  assert.deepEqual(['warehouse_pending', 'finance_pending', 'posted'].map(status => h.state.statusLabel(status)), ['待仓库核对', '待财务审核', '已入账'])
  assert.equal(h.state.selectedMeta.value.objectCode, 'project_stock_cost_adjustment')
  assert.equal(h.state.selectedGenericMeta.value, undefined)
  assert.deepEqual(h.calls.filter(call => call[0] === 'stock-read'), [['stock-read', h.stockCostAdjustment, A]])
  assert.deepEqual(h.stockPanels, [{ detail: h.stockCostAdjustment, active: true }])
  assert.deepEqual(h.actions, []); assert.deepEqual(h.mounted, [])
  assert.deepEqual(h.calls.filter(call => ['cost', 'requisition', 'plan'].includes(call[0])), [])
  h.state.activeTab.value = 'done'; await render(h.component, h.state)
  assert.equal(h.stockPanels.at(-1).active, false)
})

for (const invalid of ['missing', 'invalid']) test(`PH2-034 成本调整${invalid}详情明确失败且不挂新旧办理组件`, async () => {
  const h = stockCenter()
  if (invalid === 'missing') h.api.getDetail = async () => ({ application: h.task })
  else h.stockCostAdjustment.targetUnitPrice = 12
  await h.state.loadDetail(); const html = await render(h.component, h.state)
  assert.match(h.state.businessDetailError.value, /成本调整.*详情.*失败/)
  assert.match(html, /成本调整.*详情.*失败/)
  assert.deepEqual(h.stockPanels, []); assert.deepEqual(h.actions, []); assert.deepEqual(h.mounted, [])
  assert.deepEqual(h.calls.filter(call => ['cost', 'requisition', 'plan'].includes(call[0])), [])
})

test('PH2-034 成本调整详情加载中及失败时不挂办理，重试成功才挂专属组件', async () => {
  const h = stockCenter(), pending = deferred(), original = await h.api.getDetail()
  h.api.getDetail = () => pending.promise
  const loading = h.state.loadDetail(); await render(h.component, h.state)
  assert.deepEqual(h.stockPanels, []); assert.deepEqual(h.actions, [])
  pending.reject(new Error('HTTP失败')); await loading; await render(h.component, h.state)
  assert.match(h.state.detailError.value, /审批详情.*失败/)
  assert.deepEqual(h.stockPanels, []); assert.deepEqual(h.actions, [])
  h.api.getDetail = async () => original; await h.state.loadDetail(); await render(h.component, h.state)
  assert.equal(h.stockPanels.length, 1); assert.deepEqual(h.actions, [])
})

test('PH2-034 切单或关闭后迟到的成本调整详情不能覆盖当前会话', async () => {
  for (const close of [false, true]) {
    const h = stockCenter(), pending = deferred(), original = await h.api.getDetail()
    h.api.getDetail = () => pending.promise
    const old = h.state.loadDetail()
    if (close) h.state.clearDetail()
    else {
      h.task = { ...h.task, applicationType: 'cost_apply', applicationId: '11' }
      h.state.selectedTask.value = h.task; h.api.getDetail = async () => ({ application: h.task }); await h.state.loadDetail()
    }
    pending.resolve(original); await old
    assert.equal(h.state.detail.value?.stockCostAdjustment, undefined)
    assert.equal(h.state.detail.value?.application.applicationType, close ? undefined : 'cost_apply')
    assert.deepEqual(h.calls.filter(call => call[0] === 'stock-read'), [])
  }
})

test('PH2-034 专属详情完成事件刷新审批列表和同一申请详情', async () => {
  const h = stockCenter(), detailCalls = []
  const original = h.api.getDetail
  h.api.getDetail = async (...args) => { detailCalls.push(args); return original() }
  await h.state.loadDetail(); await render(h.component, h.state)
  assert.equal(h.stockCompletions.length, 1)
  assert.equal(h.state.detail.value.stockCostAdjustment.task.taskId, 't1')
  h.task.approvalStatus = 'posted'
  Object.assign(h.stockCostAdjustment, {
    status: 'posted', statusName: '已入账', task: null, approvalDetail: { todoTask: null }, impactPreview: null
  })
  const todoCalls = h.calls.filter(call => call[0] === 'todo').length
  h.stockCompletions[0](); await new Promise(resolve => setImmediate(resolve))
  assert.deepEqual(detailCalls, [['flow-1', 't1'], ['flow-1', 't1']])
  assert.equal(h.calls.filter(call => call[0] === 'todo').length, todoCalls + 1)
  assert.equal(h.state.detail.value.stockCostAdjustment.id, A)
  assert.equal(h.state.detail.value.stockCostAdjustment.status, 'posted')
  assert.equal(h.state.detail.value.stockCostAdjustment.task, null)
})

test('PH2-034 返回的原申请关联不符时拒绝办理且不得转入旧业务详情', async () => {
  for (const fields of [{ applicationType: 'plan_approval' }, { applicationId: '12' }, { processInstanceId: 'other-flow' }]) {
    const h = stockCenter(); h.api.getDetail = async () => ({ application: { ...h.task, ...fields }, stockCostAdjustment: h.stockCostAdjustment })
    await h.state.loadDetail(); await render(h.component, h.state)
    assert.match(h.state.detailError.value, /审批详情.*失败/)
    assert.deepEqual(h.actions, []); assert.deepEqual(h.stockPanels, [])
    assert.deepEqual(h.calls.filter(call => ['cost', 'requisition', 'plan'].includes(call[0])), [])
  }
})
