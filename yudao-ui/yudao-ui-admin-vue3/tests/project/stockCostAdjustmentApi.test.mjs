import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import ts from 'typescript'
import { getBusinessErrorMessage } from '../../src/config/axios/businessError.mjs'
import * as quantity from '../../src/views/project/shared/quantity.mjs'

const root = new URL('../../src/', import.meta.url)
const longId = '9223372036854775807'
const time = '2026-10-29 17:44:45'
const names = { draft: '草稿', warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账', rejected: '已拒绝' }
function loadTs(path, deps) {
  const location = new URL(path, root)
  assert.ok(existsSync(location), '已批准模块必须存在：' + path)
  const code = ts.transpileModule(readFileSync(location, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: false } }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)(id => { assert.ok(id in deps, 'Unexpected import: ' + id); return deps[id] }, module, module.exports)
  return module.exports
}
function harness() {
  const calls = []
  const request = { result: undefined, get: async input => { calls.push(['get', input]); return request.result }, post: async input => { calls.push(['post', input]); return request.result }, put: async input => { calls.push(['put', input]); return request.result } }
  const warehouse = loadTs('api/project/warehouse/index.ts', { '@/config/axios': { default: request } })
  const date = loadTs('utils/dateDisplay.ts', {})
  const api = loadTs('api/project/stockCostAdjustment/index.ts', { '@/config/axios': { default: request }, '@/api/project/warehouse': warehouse, '@/utils/dateDisplay': date })
  return { api: api.ProjectStockCostAdjustmentApi, read: api.readStockCostAdjustmentDetail, calls, request }
}
function sourceFixture() {
  return { sourceDocumentId: '101', sourceDocumentNo: 'CG-001', sourceItemId: '102', purchasePlanItemId: '103', batchId: longId, warehouseId: '201', warehouseCode: 'WL', warehouseName: '物料库', materialId: '301', materialCode: 'M-1', materialName: '钢材', specModel: null, unit: '件', inboundQty: '100.0000', originalUnitPrice: '10.00000000', currentUnitPrice: '10.00000000', currentRemainingQty: '40.0000', currentPriceVersion: 0 }
}
function summaryFixture(status = 'draft') {
  const { currentUnitPrice, currentRemainingQty, currentPriceVersion, ...source } = sourceFixture()
  return { ...source, id: longId, adjustmentNo: 'SCA-001', targetUnitPrice: '12.12345678', reason: '正式定价', status, statusName: names[status], checkedUnitPrice: null, checkerUserId: null, checkerName: null, checkTime: null, applicantUserId: '194', applicantName: '采购', submitTime: null, financeUserId: null, financeName: null, financeTime: null, decisionReason: null, processDefinitionKey: null, processInstanceId: null, beforeUnitPrice: null, beforeAmount: null, afterAmount: null, differenceAmount: null, remainingQty: null, beforeRemainingAmount: null, afterRemainingAmount: null, createTime: time, checkRound: 0, checkedPriceVersion: null }
}
function detailFixture(status = 'draft') {
  return { ...summaryFixture(status), requestKey: 'request-1', currentUnitPrice: '10.00000000', currentRemainingQty: '40.0000', currentPriceVersion: 0, canUpdate: status === 'draft', canSubmit: status === 'draft', task: null, approvalDetail: null, nextApprovalNodes: null, vouchers: [], impacts: [], logs: [] }
}
function voucherFixture(type = 'RED') {
  return { id: type === 'RED' ? '401' : '402', voucherNo: type + '-001', voucherType: type, sourceDocumentId: '101', sourceDocumentNo: 'CG-001', sourceItemId: '102', batchId: longId, quantity: type === 'RED' ? '-100.0000' : '100.0000', unitPrice: type === 'RED' ? '10.00000000' : '12.00000000', amount: type === 'RED' ? '-1000.000000000000' : '1200.000000000000', operatorUserId: '188', operatorName: '财务', operateTime: time }
}
function impactFixture() {
  return { id: '501', requisitionId: '502', requisitionNo: 'LL-001', ownerType: 'company', projectId: null, projectName: null, costLedgerId: '503', sourceType: 'MATERIAL_REQUISITION', sourceId: '502', occurDate: '2026-09-30', consumedQty: '60.0000', beforeCalculationAmount: '600.000000000000', afterCalculationAmount: '720.000000000000', beforeAmount: '600.00', afterAmount: '720.00', differenceAmount: '120.00', operatorUserId: '188', operatorName: '财务', operateTime: time }
}
function logFixture() {
  return { id: '601', actionType: 'stock_cost_post', actionName: '财务审核入账', reason: '正式定价', operatorUserId: '188', operatorName: '财务', operateTime: time, beforeSnapshot: { price: '10.00000000', checked: true }, afterSnapshot: { affectedRequisitionIds: ['502'], nested: { version: '0', untouched: null } } }
}
const saveFixture = () => ({ requestKey: 'request-1', sourceDocumentId: '101', sourceItemId: '102', warehouseId: '201', targetUnitPrice: '12.12345678', reason: '正式定价' })

test('详情保留Long、8位价、版本0和未发生null，仅专属get', async () => {
  const h = harness(); h.request.result = detailFixture()
  assert.deepEqual(await h.api.getDetail(longId), h.request.result)
  assert.deepEqual(h.calls, [['get', { url: '/project/stock-cost-adjustment/get', params: { id: longId }, suppressBusinessError: true }]])
})
test('摘要和来源分页独立窄参数且保留空结果', async () => {
  const h = harness(); h.request.result = { list: [summaryFixture()], total: 1 }
  assert.equal((await h.api.getPage({ pageNo: 1, pageSize: 20, status: 'draft', tenantId: '9' })).list[0].id, longId)
  assert.deepEqual(h.calls[0][1].params, { pageNo: 1, pageSize: 20, status: 'draft' })
  h.request.result = { list: [sourceFixture()], total: 1 }
  assert.equal((await h.api.getSourcePage({ pageNo: 1, pageSize: 20 })).list[0].currentPriceVersion, 0)
  h.request.result = { list: [], total: 0 }; assert.deepEqual(await h.api.getPage({ pageNo: 1, pageSize: 20 }), h.request.result)
})
test('提交预览沿专属接口并验证同一调整单', async () => {
  const h = harness(); h.request.result = detailFixture()
  h.request.result.approvalDetail = { activityNodes: [{ id: 'warehouse', name: '仓库核对', candidateStrategy: 35, candidateUsers: [{ id: longId, nickname: '库管' }] }], todoTask: null }
  assert.equal((await h.api.getSubmitPreview(longId)).requestKey, 'request-1')
  assert.equal(h.calls[0][1].url, '/project/stock-cost-adjustment/submit-preview')
})
test('红蓝符号、完整过程精度、公司历史月及快照字符串原样保留', async () => {
  const h = harness(); const detail = detailFixture('posted')
  Object.assign(detail, { beforeUnitPrice: '10', beforeAmount: '1000.000000000000', afterAmount: '1200.000000000000', differenceAmount: '200.000000000000', remainingQty: '40', beforeRemainingAmount: '400', afterRemainingAmount: '480', financeUserId: '188', financeName: '财务', financeTime: time })
  detail.vouchers = [voucherFixture(), voucherFixture('BLUE')]; detail.impacts = [impactFixture()]; detail.logs = [logFixture()]
  assert.deepEqual(h.read(detail, longId), detail)
})
for (const [label, mutate] of [
  ['数字ID', d => { d.id = Number(longId) }], ['错误单号范围', d => { d.id = '3' }], ['数字价格', d => { d.targetUnitPrice = 12 }],
  ['9位价格', d => { d.targetUnitPrice = '1.123456789' }], ['未知状态', d => { d.status = 'unknown' }], ['错误中文状态', d => { d.statusName = '已入账' }],
  ['缺未发生字段', d => { delete d.beforeAmount }], ['非字符串规格', d => { d.specModel = 2 }], ['缺原请求键', d => { delete d.requestKey }],
  ['负版本', d => { d.currentPriceVersion = -1 }], ['数字时间', d => { d.createTime = 1720000000000 }], ['非法日期', d => { d.createTime = '2026-02-30 10:00:00' }],
  ['非布尔资格', d => { d.canSubmit = 1 }], ['坏快照数字', d => { d.logs = [logFixture()]; d.logs[0].afterSnapshot.version = 0 }],
  ['数字候选人ID', d => { d.approvalDetail = { activityNodes: [{ id: 'w', name: '仓库', candidateUsers: [{ id: Number(longId), nickname: '库管' }] }] } }]
]) test('详情拒绝' + label + '且无伪成功', () => {
  const h = harness(); const d = detailFixture(); mutate(d); assert.throws(() => h.read(d, longId), /库存成本调整.*失败/)
})
for (const [type, field, value] of [['RED', 'quantity', '100'], ['RED', 'amount', '1000'], ['BLUE', 'quantity', '-100'], ['BLUE', 'amount', '-1000']]) test(type + '拒绝错误符号' + field, () => {
  const h = harness(); const d = detailFixture('posted'); const v = voucherFixture(type); v[field] = value; d.vouchers = [v]
  assert.throws(() => h.read(d, longId), /库存成本调整.*失败/)
})
test('保存仅发送授权字段且更新使用原请求键', async () => {
  const h = harness(); h.request.result = longId
  const data = { ...saveFixture(), batchId: '9', status: 'posted', targetQuantity: '1', checkedPriceVersion: 8 }
  assert.equal(await h.api.create(data), longId)
  assert.deepEqual(h.calls[0][1].data, saveFixture())
  h.request.result = true; assert.equal(await h.api.update({ ...data, id: longId }), true)
  assert.deepEqual(h.calls[1][1].data, { ...saveFixture(), id: longId })
})
test('提交/审批仅现有选人签名附件协议，返回真实流程和重核状态', async () => {
  const h = harness(); h.request.result = 'flow-instance'
  const submit = { adjustmentId: longId, startUserSelectAssignees: { warehouse: ['191'] } }
  assert.equal(await h.api.submit({ ...submit, variables: { forged: true } }), 'flow-instance')
  assert.deepEqual(h.calls[0][1].data, submit)
  const action = { adjustmentId: longId, taskId: 'task-uuid', reason: '同意', signPicUrl: '/sign.png', attachments: ['/a.pdf'], nextAssignees: { finance: ['188'] } }
  h.request.result = { status: 'warehouse_pending', statusName: '待仓库核对' }
  assert.deepEqual(await h.api.approve({ ...action, variables: { stockCostPostingResult: 'POSTED' }, actorId: '186' }), h.request.result)
  assert.deepEqual(h.calls[1][1].data, action)
  h.request.result = true; assert.equal(await h.api.reject(action), true)
})
for (const method of ['update', 'reject', 'approve']) test(method + '拒绝false响应', async () => {
  const h = harness(); h.request.result = false
  const data = method === 'update' ? { ...saveFixture(), id: longId } : { adjustmentId: longId, taskId: 'task-1', reason: '意见' }
  await assert.rejects(() => h.api[method](data), /库存成本调整.*失败/)
})
test('非法请求不发网络：数值ID、零价、数量精度、负页码和数字办理人', async () => {
  const h = harness()
  await assert.rejects(() => h.api.create({ ...saveFixture(), warehouseId: 201 }), /库存成本调整.*失败/)
  await assert.rejects(() => h.api.create({ ...saveFixture(), targetUnitPrice: '0' }), /库存成本调整.*失败/)
  await assert.rejects(() => h.api.create({ ...saveFixture(), targetUnitPrice: '1.123456789' }), /库存成本调整.*失败/)
  await assert.rejects(() => h.api.getPage({ pageNo: 0, pageSize: 20 }), /库存成本调整.*失败/)
  await assert.rejects(() => h.api.submit({ adjustmentId: longId, startUserSelectAssignees: { warehouse: [191] } }), /库存成本调整.*失败/)
  assert.equal(h.calls.length, 0)
})
function displayHarness() {
  const errors = []
  const warehouseError = loadTs('views/project/warehouse/warehouseError.ts', {})
  const batch = loadTs('views/project/warehouse/warehouseBatchDisplay.ts', { '@/views/project/shared/quantity.mjs': quantity, './warehouseError': warehouseError })
  const display = loadTs('views/project/stockCostAdjustment/stockCostAdjustmentDisplay.ts', { '@/views/project/warehouse/warehouseBatchDisplay': batch })
  return { ...display, errors }
}
test('格式化复用精确工具，null与0不同，红蓝负号保留及大数不失真', () => {
  const h = displayHarness()
  assert.equal(h.formatCostQuantity(null), '—'); assert.equal(h.formatCostQuantity('0'), '0'); assert.equal(h.formatCostQuantity('-100.0000'), '-100')
  assert.equal(h.formatCostPrice('1.23456789'), '1.23456789'); assert.equal(h.formatCostPrice('0'), '0.00000000')
  assert.equal(h.formatCostAmount('-1000.123456789012'), '-1000.12'); assert.equal(h.formatCostAmount('999999999999999999999999999999.99'), '999999999999999999999999999999.99')
  assert.throws(() => h.formatCostPrice(12), /库存成本调整.*失败/)
  assert.throws(() => h.formatCostAmount('NaN'), /库存成本调整.*失败/)
})
test('有限中文原因适配真实axios固定后缀且拒绝技术细节', t => {
  const h = displayHarness(); const errors = []; t.mock.method(console, 'error', (...args) => errors.push(args))
  const cause = getBusinessErrorMessage(new Error('库存成本调整流程失败：审批流程未发布或已停用，请完成配置后提交'), '成本调整提交')
  assert.equal(h.stockCostError('提交失败', cause), '提交失败：审批流程未发布或已停用，请完成配置后提交')
  assert.doesNotMatch(h.stockCostError('加载失败', new Error('SQL password=secret')), /SQL|password|secret/)
  assert.match(h.stockCostError('提交失败', getBusinessErrorMessage(new Error('timeout'), '提交')), /结果.*无法确认|刷新.*核对/)
  assert.equal(errors.length, 3)
})

test('负金额四舍五入为零不显示负零', () => {
  const h = displayHarness()
  assert.equal(h.formatCostAmount('-0.004'), '0.00')
  assert.equal(h.formatCostAmount('-0.005'), '-0.01')
  assert.equal(h.formatCostAmount('-0'), '0.00')
})

test('来源分页剔除调整单号和调整状态，保留实际来源筛选', async () => {
  const h = harness(); h.request.result = { list: [sourceFixture()], total: 1 }
  await h.api.getSourcePage({ pageNo: 1, pageSize: 20, adjustmentNo: 'SCA-1', status: 'draft', sourceDocumentNo: 'CG', warehouseId: '201', materialName: '钢' })
  assert.deepEqual(h.calls[0][1].params, { pageNo: 1, pageSize: 20, sourceDocumentNo: 'CG', warehouseId: '201', materialName: '钢' })
})
test('下一节点专属查询保留合法空结束且匹配本人任务，不额外调用BPM', async () => {
  const h = harness(); const detail = detailFixture('finance_pending')
  detail.task = { taskId: 'task-uuid', taskName: '财务审核', taskDefinitionKey: 'stock_cost_finance_post', canApprove: true, canReject: true }
  detail.nextApprovalNodes = []; h.request.result = detail
  assert.deepEqual(await h.api.getNextApprovalNodes(longId, 'task-uuid'), detail)
  assert.deepEqual(h.calls, [['get', { url: '/project/stock-cost-adjustment/next-approval-nodes', params: { id: longId, taskId: 'task-uuid' }, suppressBusinessError: true }]])
  h.request.result.nextApprovalNodes = null
  await assert.rejects(() => h.api.getNextApprovalNodes(longId, 'task-uuid'), /库存成本调整.*失败/)
  h.request.result.nextApprovalNodes = []; h.request.result.task.taskId = 'other-task'
  await assert.rejects(() => h.api.getNextApprovalNodes(longId, 'task-uuid'), /库存成本调整.*失败/)
})
test('待配置真实提交前缀与查询业务原因适配axios后缀', t => {
  const h = displayHarness(); t.mock.method(console, 'error', () => {})
  for (const message of ['库存成本调整流程失败：请求幂等键无效，最多64个字符', '库存成本调整提交失败：独立审批流程尚未启用或配置，请完成配置后提交', '库存成本调整查询失败：原仓库核对价格或版本缺失', '库存成本调整查询失败：下一审批节点读取失败，请刷新后重试']) {
    assert.equal(h.stockCostError('成本调整失败', getBusinessErrorMessage(new Error(message), '本次操作')), '成本调整失败：' + message.split('：')[1])
  }
})
test('未发生下一节点必须明确null，不能以缺失伪造未发生', () => {
  const h = harness(); const detail = detailFixture(); delete detail.nextApprovalNodes
  assert.throws(() => h.read(detail, longId), /库存成本调整.*失败/)
})

for (const method of ['create', 'update']) test(method + '请求键64字符允许、65字符拒绝且不发请求', async () => {
  const h = harness(); h.request.result = method === 'create' ? longId : true
  const data = { ...saveFixture(), requestKey: 'a'.repeat(64), ...(method === 'update' ? { id: longId } : {}) }
  await h.api[method](data)
  assert.equal(h.calls[0][1].data.requestKey, 'a'.repeat(64))
  await assert.rejects(() => h.api[method]({ ...data, requestKey: 'a'.repeat(65) }), /请求幂等键无效，最多64个字符/)
  assert.equal(h.calls.length, 1)
})

for (const [method, fixture, endpoint] of [
  ['getSourcePage', sourceFixture, '/source-page'],
  ['getPage', summaryFixture, '/page'],
  ['getDetail', detailFixture, '/get']
]) {
  for (const value of [null, '']) test(method + '保留合法空物料编码及单位：' + (value === null ? 'NULL' : '空串'), async () => {
    const h = harness(); const row = fixture()
    Object.assign(row, { materialCode: value, unit: value, originalUnitPrice: '9999999999999999.12345678', inboundQty: '99999999999999.0000' })
    h.request.result = method === 'getDetail' ? row : { list: [row], total: 1 }
    const params = method === 'getDetail' ? longId : { pageNo: 1, pageSize: 20 }
    const result = await h.api[method](params)
    const actual = method === 'getDetail' ? result : result.list[0]
    assert.deepEqual(actual, row)
    assert.equal(actual.materialCode, value); assert.equal(actual.unit, value)
    assert.equal(actual.batchId, longId); assert.equal(actual.originalUnitPrice, '9999999999999999.12345678')
    assert.equal(actual.inboundQty, '99999999999999.0000')
    assert.deepEqual(h.calls, [['get', { url: '/project/stock-cost-adjustment' + endpoint, params: method === 'getDetail' ? { id: longId } : params, suppressBusinessError: true }]])
  })
  for (const field of ['materialCode', 'unit']) {
    for (const omitted of [true, false]) test(method + '仍拒绝' + field + (omitted ? '缺失' : '数字类型'), async () => {
      const h = harness(); const row = fixture()
      if (omitted) delete row[field]
      else row[field] = 0
      h.request.result = method === 'getDetail' ? row : { list: [row], total: 1 }
      await assert.rejects(() => h.api[method](method === 'getDetail' ? longId : { pageNo: 1, pageSize: 20 }), /库存成本调整失败：返回数据格式异常/)
      assert.equal(h.calls.length, 1)
    })
  }
}
