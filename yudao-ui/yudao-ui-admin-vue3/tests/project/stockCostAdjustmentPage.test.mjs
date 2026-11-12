import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import * as vue from 'vue'
const displayModule = { exports: {} }
const displayCode = ts.transpileModule(readFileSync(new URL('../../src/views/project/stockCostAdjustment/stockCostAdjustmentDisplay.ts', import.meta.url), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: false } }).outputText
new Function('require', 'module', 'exports', displayCode)(() => ({ formatBatchQuantity: String, formatBatchPrice: String, formatBatchAmount: String }), displayModule, displayModule.exports)
const base = new URL('../../src/views/project/stockCostAdjustment/', import.meta.url)
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const flush = async () => { await vue.nextTick(); await Promise.resolve() }
const source = () => ({ sourceDocumentId: '9223372036854775801', sourceDocumentNo: 'CGRK-1', sourceItemId: '9223372036854775802', purchasePlanItemId: '31', batchId: '41', warehouseId: '9223372036854775803', warehouseCode: 'WL', warehouseName: '物料库', materialId: '51', materialCode: 'CL-1', materialName: '钢材', specModel: 'M1', unit: '件', inboundQty: '3.0000', originalUnitPrice: '1.23456789', currentUnitPrice: '1.23456789', currentRemainingQty: '2.0000', currentPriceVersion: 1 })
const detail = () => ({ ...source(), id: '101', requestKey: 'saved-request', adjustmentNo: 'CBTZ-1', targetUnitPrice: '2.00000001', reason: '正式价', status: 'draft', statusName: '草稿', canUpdate: true, canSubmit: true, approvalDetail: null, vouchers: [], impacts: [], logs: [] })
function harness(t, name = 'StockCostAdjustmentForm', input = {}, granted = ['query', 'create', 'update', 'submit']) {
  const permissions = vue.reactive(new Set(granted)), calls = [], events = [], success = [], confirm = { run: async () => true }
  const api = { getPage: async p => { calls.push(['page', structuredClone(p)]); return { list: [detail()], total: 1 } }, getSourcePage: async p => { calls.push(['source', structuredClone(p)]); return { list: [source()], total: 1 } }, getDetail: async id => { calls.push(['get', id]); return detail() }, create: async data => { calls.push(['create', structuredClone(data)]); return '101' }, update: async data => { calls.push(['update', structuredClone(data)]); return true }, getSubmitPreview: async id => { calls.push(['preview', id]); return { ...detail(), approvalDetail: { activityNodes: [] } } }, submit: async data => { calls.push(['submit', structuredClone(data)]); return 'instance-101' } }
  const { descriptor } = parse(readFileSync(new URL(`${name}.vue`, base), 'utf8'))
  const script = compileScript(descriptor, { id: name })
  const template = compileTemplate({ source: descriptor.template.content, filename: name, id: name, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const compiled = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: false } }).outputText
  const deps = { vue, '@/components/SimpleProcessDesignerV2/src/consts': { CandidateStrategy: { START_USER_SELECT: 35 } }, '@/api/project/stockCostAdjustment': { ProjectStockCostAdjustmentApi: api }, '@/utils/permission': { checkPermi: keys => keys.some(key => permissions.has(key.split(':').at(-1))) }, './stockCostAdjustmentDisplay': displayModule.exports, '@/utils/dateDisplay': { formatDisplayDateTime: v => v || '—' } }
  const module = { exports: {} }, lifecycle = [], scope = vue.effectScope(), props = vue.reactive({ active: true, disabled: false, ...input })
  new Function('require', 'module', 'exports', 'ref', 'reactive', 'computed', 'watch', 'onMounted', 'onBeforeUnmount', 'useMessage', compiled)(id => { if (id.endsWith('.vue')) return {}; if (!(id in deps)) throw new Error(`Unexpected ${id}`); return deps[id] }, module, module.exports, vue.ref, vue.reactive, vue.computed, vue.watch, fn => lifecycle.push(fn), () => {}, () => ({ success: value => success.push(value), confirm: (...args) => confirm.run(...args) }))
  const state = scope.run(() => module.exports.default.setup(props, { expose() {}, emit: (...args) => events.push(args) }))
  t.after(() => scope.stop())
  return { state, api, calls, events, success, permissions, props, confirm, template, lifecycle }
}
async function prepare(h) { await h.state.open(); h.state.selectSource(source()); h.state.form.targetUnitPrice = '2.00000001'; h.state.form.reason = '正式价' }
test('新建以专属来源全批保存，精确字符串和requestKey稳定', async t => {
  const h = harness(t); await prepare(h); assert.ok(h.state.form.requestKey)
  await h.state.save(); const saved = h.calls.find(row => row[0] === 'create')?.[1]
  assert.ok(saved); assert.deepEqual(Object.keys(saved).sort(), ['reason', 'requestKey', 'sourceDocumentId', 'sourceItemId', 'targetUnitPrice', 'warehouseId'].sort())
  assert.equal(saved.targetUnitPrice, '2.00000001'); assert.equal(saved.sourceItemId, source().sourceItemId)
  assert.equal(h.calls.filter(row => row[0] === 'submit').length, 0); assert.equal(h.state.form.id, '101')
})
test('保存失败保留输入和幂等键，重试复用原键', async t => {
  const h = harness(t); await prepare(h); const keys = []
  h.api.create = async data => { keys.push(data.requestKey); if (keys.length === 1) throw new Error('保存暂不可用'); return '101' }
  await h.state.save(); assert.match(h.state.error.value, /失败/); assert.equal(h.state.form.targetUnitPrice, '2.00000001'); assert.equal(h.state.visible.value, true)
  await h.state.save(); assert.equal(keys.length, 2); assert.equal(keys[0], keys[1])
})
for (const price of ['0', '-1', '1e2', '1.123456789', '10000000000000000', 'NaN']) test(`价格${price}拒绝保存`, async t => {
  const h = harness(t); await prepare(h); h.state.form.targetUnitPrice = price; await h.state.save()
  assert.ok(!h.calls.some(row => row[0] === 'create')); assert.match(h.state.error.value, /单价/)
})
test('超长原因拒绝保存且数量只由来源固定', async t => {
  const h = harness(t); await prepare(h); h.state.form.reason = '调'.repeat(501); await h.state.save()
  assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /原因/); assert.doesNotMatch(h.template.code, /vModelText[^\n]*inboundQty/)
})
test('保存busy拒绝重复、关闭和切换来源', async t => {
  const h = harness(t); await prepare(h); const gate = deferred(); h.api.create = async data => { h.calls.push(['create', data]); return gate.promise }
  const pending = h.state.save(); await flush(); await h.state.save(); h.state.close(); h.state.selectSource({ ...source(), sourceItemId: '99' })
  assert.equal(h.calls.length, 1); assert.equal(h.state.visible.value, true); assert.equal(h.state.selectedSource.value.sourceItemId, source().sourceItemId)
  gate.resolve('101'); await pending
})
test('撤销create权限后保存迟到不能报告成功', async t => {
  const h = harness(t); await prepare(h); const gate = deferred(); h.api.create = async () => gate.promise
  const pending = h.state.save(); h.permissions.delete('create'); await flush(); gate.resolve('101'); await pending
  assert.equal(h.success.length, 0); assert.equal(h.events.length, 0); assert.match(h.state.error.value, /权限/)
})
test('编辑专属get回显且不查来源分页，拒绝单不能编辑', async t => {
  const h = harness(t); await h.state.open('101'); assert.deepEqual(h.calls, [['get', '101']]); assert.equal(h.state.form.targetUnitPrice, '2.00000001')
  h.api.getDetail = async () => ({ ...detail(), status: 'rejected', canUpdate: false }); await h.state.open('102'); await h.state.save()
  assert.match(h.state.error.value, /草稿|编辑|拒绝/); assert.equal(h.calls.filter(row => row[0] === 'update').length, 0)
})
test('无query权限编辑不发送get，create-only可新建', async t => {
  const h = harness(t, 'StockCostAdjustmentForm', {}, ['create']); await h.state.open('101'); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /权限/)
  await h.state.open(); assert.equal(h.state.visible.value, true); h.state.selectSource(source()); assert.equal(h.state.selectedSource.value.materialName, '钢材')
})
test('提交取消不写接口，缺配置失败保留草稿', async t => {
  const h = harness(t); await h.state.open('101'); h.confirm.run = async () => { throw 'cancel' }; await h.state.submitDraft(); assert.ok(!h.calls.some(row => row[0] === 'submit'))
  h.confirm.run = async () => true; h.api.submit = async () => { throw new Error('库存成本调整提交失败：独立审批流程尚未启用或配置，请完成配置后提交') }; await h.state.submitDraft()
  assert.match(h.state.error.value, /配置/); assert.equal(h.state.visible.value, true); assert.equal(h.state.form.id, '101')
})
test('提交只发送调整单号，需选择办理人不得猜人', async t => {
  const h = harness(t); await h.state.open('101'); await h.state.submitDraft()
  assert.deepEqual(h.calls.find(row => row[0] === 'submit')?.[1], { adjustmentId: '101' })
})
test('来源专属分页仅业务筛选；搜索迟到及关闭隔离', async t => {
  const h = harness(t, 'StockCostSourceSelect'); h.state.query.sourceDocumentNo = 'CGRK'; h.state.query.materialName = '钢'; await h.state.load()
  assert.deepEqual(h.calls[0], ['source', { pageNo: 1, pageSize: 5, sourceDocumentNo: 'CGRK', materialName: '钢' }]); assert.equal(h.state.list.value[0].materialName, '钢材')
  const gate = deferred(); h.api.getSourcePage = async () => gate.promise; const pending = h.state.load(); h.props.active = false; await flush(); gate.resolve({ list: [{ ...source(), materialName: '旧数据' }], total: 1 }); await pending
  assert.deepEqual(h.state.list.value, [])
})
test('来源无create权限不请求，disabled不选择', async t => {
  const h = harness(t, 'StockCostSourceSelect', {}, []); await h.state.load(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /权限/)
  h.permissions.add('create'); await h.state.load(); h.props.disabled = true; h.state.select(source()); assert.equal(h.events.length, 0)
})
test('列表无query不请求，筛选与分页真实传递', async t => {
  const h = harness(t, 'index', {}, []); await h.state.load(); assert.equal(h.calls.length, 0); assert.match(h.state.error.value, /权限/)
  h.permissions.add('query'); h.state.query.status = 'posted'; h.state.query.pageNo = 2; await h.state.load()
  assert.equal(h.calls[0][1].status, 'posted'); assert.equal(h.calls[0][1].pageNo, 2); assert.equal(h.state.total.value, 1)
})
test('详情关闭隔离迟到响应，操作后刷新失败显性化', async t => {
  const h = harness(t, 'index'); const gate = deferred(); h.api.getDetail = async () => gate.promise
  const pending = h.state.openDetail('101'); h.state.closeDetail(); gate.resolve(detail()); await pending
  assert.equal(h.state.detailOpen.value, false); assert.equal(h.state.detail.value, undefined)
  h.api.getDetail = async () => detail(); await h.state.openDetail('101'); h.api.getDetail = async () => { throw new Error('刷新不可用') }; await h.state.completed()
  assert.match(h.state.detailError.value, /失败/)
})

test('发起预览必须走专属接口，所需办理人未选不能提交', async t => {
  const h = harness(t); await h.state.open('101')
  h.api.getSubmitPreview = async id => { h.calls.push(['preview', id]); return { ...detail(), approvalDetail: { activityNodes: [{ id: 'warehouse-check', name: '仓库核对', candidateStrategy: 35, candidateUsers: [], tasks: [] }] } } }
  await h.state.submitDraft(); assert.ok(h.calls.some(row => row[0] === 'preview')); assert.ok(!h.calls.some(row => row[0] === 'submit')); assert.match(h.state.error.value, /选择.*仓库核对|仓库核对.*选择/)
  h.state.userSelectRef.value = { open: async () => {} }; await h.state.chooseUsers('warehouse-check'); h.state.selectUserConfirm(0, [{ id: 191, nickname: '库管' }]); await h.state.submitDraft()
  assert.deepEqual(h.calls.find(row => row[0] === 'submit')[1], { adjustmentId: '101', startUserSelectAssignees: { 'warehouse-check': ['191'] } })
})
test('专属预览缺配置时不提交，保留草稿输入', async t => {
  const h = harness(t); await h.state.open('101'); h.api.getSubmitPreview = async () => { throw new Error('库存成本调整提交失败：独立审批流程尚未启用或配置，请完成配置后提交') }; await h.state.submitDraft()
  assert.ok(!h.calls.some(row => row[0] === 'submit')); assert.match(h.state.error.value, /配置/); assert.equal(h.state.form.reason, '正式价')
})

test('提交成功关闭后必须可以重新新建，不残留busy锁', async t => {
  const h = harness(t); await h.state.open('101'); await h.state.submitDraft(); assert.equal(h.state.visible.value, false); assert.equal(h.state.busy.value, false)
  await h.state.open(); assert.equal(h.state.visible.value, true); assert.equal(h.state.form.id, '')
})

test('默认列表查询省略空状态，不向API发送非法枚举', async t => {
  const h = harness(t, 'index'); await h.state.load(); assert.equal(h.calls[0][1].status, undefined)
})
test('来源快速搜索隔离上一页迟到数据', async t => {
  const h = harness(t, 'StockCostSourceSelect'), old = deferred()
  h.api.getSourcePage = async p => p.materialName === '旧' ? old.promise : { list: [{ ...source(), materialName: '新物料' }], total: 1 }
  h.state.query.materialName = '旧'; const pending = h.state.load(); h.state.query.materialName = '新'; await h.state.search()
  old.resolve({ list: [{ ...source(), materialName: '旧物料' }], total: 20 }); await pending
  assert.equal(h.state.list.value[0].materialName, '新物料'); assert.equal(h.state.total.value, 1)
})

test('选人弹窗遵守number索引契约，映射真实节点且长人员ID保持字符串', async t => {
  const h = harness(t); await h.state.open('101')
  h.api.getSubmitPreview = async () => ({ ...detail(), approvalDetail: { activityNodes: [{ id: 'warehouse-check', name: '仓库核对', candidateStrategy: 35, candidateUsers: [], tasks: [] }] } })
  await h.state.submitDraft(); const opened = []
  h.state.userSelectRef.value = { open: async (...args) => { opened.push(args) } }
  await h.state.chooseUsers('warehouse-check'); assert.equal(opened[0][0], 0)
  h.state.selectUserConfirm(0, [{ id: '9223372036854775807', nickname: '长编号人员' }]); await h.state.submitDraft()
  assert.deepEqual(h.calls.find(row => row[0] === 'submit')[1].startUserSelectAssignees, { 'warehouse-check': ['9223372036854775807'] })
})
test('旧选人回调在关闭或换预览后不得写入新节点', async t => {
  const h = harness(t); await h.state.open('101')
  h.api.getSubmitPreview = async () => ({ ...detail(), approvalDetail: { activityNodes: [{ id: 'warehouse-check', name: '仓库核对', candidateStrategy: 35, candidateUsers: [], tasks: [] }] } })
  await h.state.submitDraft(); h.state.userSelectRef.value = { open: async () => {} }; await h.state.chooseUsers('warehouse-check')
  h.state.close(); await h.state.open('101'); await h.state.submitDraft(); h.state.selectUserConfirm(0, [{ id: '191', nickname: '旧选择' }]); assert.deepEqual(h.state.selectedUsers.value, {})
  await h.state.chooseUsers('warehouse-check'); await h.state.submitDraft(); h.state.selectUserConfirm(0, [{ id: '191', nickname: '旧预览选择' }]); assert.deepEqual(h.state.selectedUsers.value, {})
})
