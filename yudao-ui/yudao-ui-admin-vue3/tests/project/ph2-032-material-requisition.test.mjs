import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import * as rules from '../../src/views/project/materialRequisition/materialRequisitionRules.mjs'
import { toScaledQuantity } from '../../src/views/project/shared/quantity.mjs'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'

const root = new URL('../../src/', import.meta.url)
const read = path => { const file = new URL(path, root); assert.ok(existsSync(file), `PH2-032未实现：${path}`); return readFileSync(file, 'utf8') }
const evaluate = (source, bindings = {}) => {
  const code = ts.transpileModule(source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, ''), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const W = '9223372036854775806', R = '9223372036854775805', M = '9223372036854775804', OTHER = '9223372036854775803'
const summary = { resultStatus: 'POSTED', outboundTime: '2026-11-02T16:00:00', costDate: '2026-11-02', originalBookingAmount: '0.01', effectiveAmount: '0.00' }
const allocation = { batchId: '9223372036854775802', stockLedgerId: '9223372036854775801', qty: '1.0000', consumedUnitPrice: '0.00500000', consumedAmount: '0.005000000000', consumedPriceVersion: 1, effectiveUnitPrice: '0.00000000', effectiveAmount: '0.000000000000', effectivePriceVersion: 2, inboundTime: '2026-09-30T00:00:00', sourceType: 'stock_initialization', sourceDocumentNo: null, priceRevisions: [] }
const item = { requisitionItemId: '9223372036854775800', materialId: M, materialCode: 'WL-01', materialName: '轴承', specModel: 'A型', unit: '个', qty: '1.0000', allocations: [allocation] }
const warehouse = { warehouseId: W, warehouseCode: 'WH-01', warehouseName: '物料库', originalAmount: '0.005000000000', effectiveAmount: '0.000000000000', items: [item] }
const result = { requisitionId: R, requisitionNo: 'LL-20261031-001', ownerType: 'COMPANY', projectId: null, projectName: null, summary, warehouses: [warehouse] }
const requestParams = { warehouseId: W, pageNo: 1, pageSize: 10 }
const original = { id: R, requisitionNo: result.requisitionNo, ownerType: 'COMPANY', projectId: null, projectName: null, applicantUserId: '186', applicantDeptId: '100', applicantUserName: '王申请人', applicantDeptName: '车间', approvalStatus: 'confirmed', availableActions: ['CHANGE'], createTime: '2026-10-31T08:00:00', planApprovalId: OTHER, planApprovalNo: 'JH-OLD-001', outboundSummary: summary, items: [{ id: item.requisitionItemId, requisitionId: R, materialId: M, materialName: '轴承', warehouseId: W, warehouseName: '物料库', qty: '1.0000', unitPrice: '998877.55', amount: '998877.55' }] }
const noFacts = status => ({ ...result, summary: { resultStatus: status, outboundTime: null, costDate: null, originalBookingAmount: null, effectiveAmount: null }, warehouses: [] })
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { resolve, reject, promise } }
const flush = async () => { await Promise.resolve(); await vue.nextTick(); await new Promise(resolve => setImmediate(resolve)) }
const decimals = () => evaluate(read('views/project/warehouse/warehouseBatchDisplay.ts'), { toScaledQuantity, ...evaluate(read('views/project/warehouse/warehouseError.ts')) })
const apiModule = request => evaluate(read('api/project/materialRequisition/index.ts'), { request, ...rules, ...decimals(), ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }), ...evaluate(read('utils/dateDisplay.ts')) })
const resultPath = 'views/project/materialRequisition/MaterialRequisitionOutboundResult.vue'
const warehousePath = 'views/project/warehouse/MaterialRequisitionOutbound.vue'
const pagePath = 'views/project/materialRequisition/index.vue'
function component(path = resultPath, options = {}) {
  const calls = [], logs = [], exposed = {}, unmounts = [], events = []
  const api = apiModule({ get: async args => { calls.push(args); return options.get ? options.get(args) : args.url.endsWith('/outbound-page') ? { list: [result], total: 21 } : args.url.endsWith('/page') ? { list: [original], total: 1 } : args.url.endsWith('/version-chain') ? [original] : args.url.endsWith('/get') ? original : result } })
  const { descriptor } = parse(read(path)), script = compileScript(descriptor, { id: path })
  const template = compileTemplate({ source: descriptor.template.content, filename: path, id: path, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const props = vue.reactive({ requisitionId: R, warehouseId: options.warehouseId, active: true, ...options.props })
  const plain = vue.defineComponent({ inheritAttrs: false, setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
  const marker = vue.defineComponent({ inheritAttrs: false, setup: () => () => vue.h('section', { 'data-readonly-outbound': true }) })
  const bindings = { ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key))), _defineComponent: vue.defineComponent, ...api, ...rules, ...decimals(), ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }), ...evaluate(read('utils/dateDisplay.ts')), ...evaluate(read('views/project/shared/businessDisplay.ts')), createLatestRequest, formatDecimalDisplay: value => value == null ? '未记录' : String(value), checkPermi: () => true, useMessage: () => ({ success() {}, confirm: async () => undefined, prompt: async () => ({ value: '原因' }) }), confirmProjectAction: async () => true, onBeforeUnmount: cb => unmounts.push(cb), onMounted() {}, ProjectApplicationApprovalActions: plain, ProjectAttachmentPanel: plain, ProjectOperationLogPanel: plain, ProjectApprovalTracePanel: plain, MaterialRequisitionForm: plain, FilterUserSelect: plain, FilterDeptSelect: plain, ApprovalProcessSettings: plain, MaterialRequisitionOutboundResult: marker, console: { error: (...args) => logs.push(args) } }
  Object.assign(bindings, evaluate(read('views/project/materialRequisition/materialRequisitionRules.mjs'), { console: { error: (...args) => logs.push(args) } }))
  const scope = vue.effectScope(), module = evaluate(script.content, bindings).default
  const state = scope.run(() => module.setup(props, { expose: value => Object.assign(exposed, value), emit: (...args) => events.push(args) }))
  const rendered = { exports: {} }, renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(rendered, rendered.exports, () => vue)
  const render = () => {
    const app = vue.createSSRApp({ setup: () => state, render: rendered.exports.render })
    for (const name of ['ContentWrap', 'ElForm', 'ElFormItem', 'ElDescriptions', 'ElTag', 'ElEmpty', 'ElCollapse', 'ElCollapseItem']) app.component(name, plain)
    app.component('ElDescriptionsItem', vue.defineComponent({ props: ['label'], setup: (props, ctx) => () => vue.h('div', [props.label, ...(ctx.slots.default?.() || [])]) }))
    for (const name of ['Dialog', 'ElDrawer']) app.component(name, vue.defineComponent({ props: ['modelValue'], setup: (props, ctx) => () => props.modelValue ? vue.h('section', [...(ctx.slots.header?.() || []), ...(ctx.slots.default?.() || []), ...(ctx.slots.footer?.() || [])]) : null }))
    app.component('ElButton', vue.defineComponent({ setup: (_, ctx) => () => vue.h('button', ctx.slots.default?.()) }))
    app.component('ElAlert', vue.defineComponent({ props: ['title', 'description'], setup: props => () => vue.h('p', [props.title, props.description]) }))
    app.component('ElTable', vue.defineComponent({ props: ['data', 'emptyText'], setup: (props, ctx) => { vue.provide('rows', props.data); return () => vue.h('div', props.data?.length ? ctx.slots.default?.() : props.emptyText) } }))
    app.component('ElTableColumn', vue.defineComponent({ props: ['prop', 'label', 'type', 'formatter'], setup: (props, ctx) => { const rows = vue.inject('rows', []); return () => vue.h('div', [props.label, ...rows.flatMap((row, $index) => ctx.slots.default ? ctx.slots.default({ row, $index }) : props.formatter ? props.formatter(row, {}, row[props.prop]) : String(row[props.prop] ?? ''))]) } }))
    for (const name of ['Pagination', 'Icon', 'ElInput', 'ElSelect', 'ElOption', 'ProjectSelect', 'MaterialRequisitionOutboundResult']) app.component(name, name === 'MaterialRequisitionOutboundResult' ? marker : plain)
    app.directive('loading', {}); app.directive('hasPermi', {})
    return renderToString(app)
  }
  return { state, props, calls, logs, events, exposed, render, dispose: () => { unmounts.forEach(cb => cb()); scope.stop() } }
}

test('PH2-032出库API只发冻结GET参数，长ID及原始精确金额保持不变', async () => {
  const calls = [], { ProjectMaterialRequisitionApi: api } = apiModule({ get: async args => { calls.push(args); return args.url.endsWith('outbound-page') ? { list: [result], total: 1 } : result } })
  assert.equal(typeof api.getOutbound, 'function'); assert.equal(typeof api.getOutboundPage, 'function')
  assert.deepEqual(await api.getOutbound(R, W), result)
  assert.deepEqual(await api.getOutboundPage({ ...requestParams, requisitionNo: 'LL-01', projectId: OTHER, applicantDeptId: '99' }), { list: [result], total: 1 })
  assert.deepEqual(calls, [{ url: '/project/material-requisition/outbound', params: { id: R, warehouseId: W }, suppressBusinessError: true }, { url: '/project/material-requisition/outbound-page', params: { ...requestParams, requisitionNo: 'LL-01' }, suppressBusinessError: true }])
  assert.equal(result.warehouses[0].items[0].allocations[0].consumedAmount, '0.005000000000')

  const blankUnit = { ...result, warehouses: [{ ...warehouse, items: [{ ...item, specModel: '', unit: '' }] }] }
  const page = { list: [blankUnit], total: 1 }
  const { ProjectMaterialRequisitionApi: blankUnitApi } = apiModule({ get: async ({ url }) =>
    url.endsWith('/outbound-page') ? page : blankUnit })
  assert.deepEqual(await blankUnitApi.getOutbound(R, W), blankUnit)
  assert.deepEqual(await blankUnitApi.getOutboundPage(requestParams), page)
})

test('PH2-032出库API拒绝无效查询、丢精度、错单错仓与缺失金额，不用零兜底', async () => {
  let calls = 0; const { ProjectMaterialRequisitionApi: api } = apiModule({ get: async () => { calls++; return result } })
  for (const id of ['', '0', '9223372036854775808', Number(R)]) await assert.rejects(api.getOutbound(id, W), /领料出库查询失败/)
  for (const params of [{ ...requestParams, warehouseId: '' }, { ...requestParams, pageNo: 0 }, { ...requestParams, pageSize: 201 }]) await assert.rejects(api.getOutboundPage(params), /领料出库查询失败/)
  assert.equal(calls, 0)
  for (const data of [null, { ...result, requisitionId: OTHER }, { ...result, projectId: '0' }, { ...result, summary: { ...summary, effectiveAmount: 0 } }, { ...result, summary: { ...summary, costDate: null } }, { ...result, warehouses: [{ ...warehouse, warehouseId: OTHER }] }, { ...result, warehouses: [{ ...warehouse, items: [{ ...item, allocations: [{ ...allocation, consumedUnitPrice: 0.005 }] }] }] }]) {
    const { ProjectMaterialRequisitionApi: bad } = apiModule({ get: async () => data }); await assert.rejects(bad.getOutbound(R, W), /领料出库查询失败/)
  }
})

test('PH2-032原get/page返回summary而不逐单补请求，历史申请报价与当前成本分别保留', async () => {
  const calls = [], { ProjectMaterialRequisitionApi: api } = apiModule({ get: async args => { calls.push(args); return args.url.endsWith('/page') ? { list: [original], total: 1 } : original } })
  const one = await api.getRequisition(R), page = await api.getRequisitionPage({ pageNo: 1, pageSize: 10 })
  assert.deepEqual(one.outboundSummary, summary); assert.deepEqual(page.list[0].outboundSummary, summary); assert.equal(calls.length, 2)
  assert.equal(one.items[0].amount, '998877.55'); assert.equal(one.planApprovalNo, 'JH-OLD-001'); assert.equal(one.projectId, null)
})

test('PH2-032保存API公司不传项目计划报价，原变更接口彻底移除', async () => {
  const calls = [], { ProjectMaterialRequisitionApi: api } = apiModule({ post: async args => { calls.push(args); return R }, put: async args => { calls.push(args); return true } })
  const input = { id: R, requisitionNo: 'LL-01', ownerType: 'COMPANY', projectId: OTHER, planApprovalId: OTHER, applicantUserId: '186', applicantDeptId: '100', items: [{ id: item.requisitionItemId, materialId: M, warehouseId: W, qty: '1.0000', unitPrice: '999', amount: '999', availableStock: '1' }] }
  await api.createRequisition(input); await api.updateRequisition(input)
  for (const { data } of calls) { assert.equal(data.ownerType, 'COMPANY'); assert.equal(Object.hasOwn(data, 'projectId'), false); assert.equal(Object.hasOwn(data, 'planApprovalId'), false); assert.equal(Object.hasOwn(data.items[0], 'unitPrice'), false); assert.equal(Object.hasOwn(data.items[0], 'amount'), false); assert.equal(data.items[0].warehouseId, W) }
  assert.equal(api.changeRequisition, undefined)
  for (const ownerType of [undefined, '', 'UNKNOWN']) await assert.rejects(api.createRequisition({ ...input, ownerType }), /归属/)
  await assert.rejects(api.createRequisition({ ...input, ownerType: 'PROJECT', projectId: '' }), /项目/)
  assert.equal(calls.length, 2)
})

test('PH2-032只读结果真实SFC显示整单原价/有效0元、分仓批次和入库日，不裸露技术ID', async () => {
  const v = component(); await flush(); assert.deepEqual(v.state.result.value, result)
  const html = await v.render()
  for (const expected of ['LL-20261031-001', '公司', '物料库', '轴承', '2026-11-02', '2026-09-30', '首次库存初始化', '0.01', '0.00', '0.00500000', '0.00000000']) assert.ok(html.includes(expected), expected)
  assert.doesNotMatch(html, /922337203685477|998877.55|确认出库|发货|库存扣减|成本记账/)
  assert.equal(v.calls.length, 1); assert.equal(v.state.result.value.warehouses[0].items[0].allocations[0].consumedAmount, '0.005000000000'); v.dispose()
})

test('PH2-032未出库和历史无FIFO分别明确说明，不能显示假零成本或原报价', async () => {
  for (const [status, expected] of [['NOT_POSTED', /尚未出库/], ['LEGACY_NO_FIFO', /历史.*批次/]]) {
    const v = component(resultPath, { get: async () => noFacts(status) }); await flush()
    const html = await v.render(); assert.match(html, expected); assert.doesNotMatch(html, /0.00|998877.55|2026-11-02/); v.dispose()
  }
})

test('PH2-032只读结果重试失败清除旧单，后端错误不会显示为成功或0元', async () => {
  let fail = false; const v = component(resultPath, { get: async () => { if (fail) throw new Error('java.sql.SQLException private trace'); return result } }); await flush()
  assert.ok(v.state.result.value); fail = true; await v.state.reload()
  assert.equal(v.state.result.value, undefined); const html = await v.render()
  assert.match(html, /领料出库查询失败/); assert.match(html, /重新加载/); assert.doesNotMatch(html, /java.sql|private trace|0.00/); v.dispose()
})

test('PH2-032切单、切仓、关闭及卸载后迟到成功或拒绝都不能复活旧结果', async () => {
  for (const mode of ['id', 'warehouse', 'close', 'unmount']) for (const rejects of [false, true]) {
    const pending = deferred(); let first = true
    const v = component(resultPath, { get: async args => { if (first) { first = false; return pending.promise } return { ...result, requisitionId: args.params.id, warehouses: [{ ...warehouse, warehouseId: args.params.warehouseId || W }] } } })
    await Promise.resolve()
    if (mode === 'id') v.props.requisitionId = OTHER
    if (mode === 'warehouse') v.props.warehouseId = OTHER
    if (mode === 'close') v.props.active = false
    if (mode === 'unmount') v.dispose()
    await flush()
    if (rejects) pending.reject(new Error('Network Error')); else pending.resolve(result)
    await flush()
    if (mode === 'id') assert.equal(v.state.result.value.requisitionId, OTHER)
    else if (mode === 'warehouse') assert.equal(v.state.result.value.warehouses[0].warehouseId, OTHER)
    else assert.equal(v.state.result.value, undefined)
    assert.equal(v.state.error.value, ''); if (mode !== 'unmount') v.dispose()
  }
})

test('PH2-032本仓只读列表分页与详情固定本仓，关闭/切仓清理旧原单', async () => {
  const v = component(warehousePath, { warehouseId: W }); await flush()
  v.state.query.pageNo = 2; v.state.query.requisitionNo = 'LL-01'; await v.state.loadList()
  assert.deepEqual(v.calls.at(-1).params, { warehouseId: W, pageNo: 2, pageSize: 10, requisitionNo: 'LL-01' })
  v.state.openDetail(v.state.rows.value[0]); assert.equal(v.state.selectedId.value, R); assert.equal(v.state.detailVisible.value, true)
  assert.match(await v.render(), /data-readonly-outbound/)
  v.state.closeDetail(); assert.equal(v.state.selectedId.value, undefined)
  v.state.openDetail(result); v.props.warehouseId = OTHER; await flush()
  assert.equal(v.state.selectedId.value, undefined); assert.equal(v.state.detailVisible.value, false); v.dispose()
})

test('PH2-032本仓列表切仓晚响应不能覆盖，失败清空旧列表并显性报错', async () => {
  const pending = deferred(); const v = component(warehousePath, { warehouseId: W, get: async args => args.params.warehouseId === W ? pending.promise : { list: [], total: 0 } })
  v.props.warehouseId = OTHER; await flush(); pending.resolve({ list: [result], total: 1 }); await flush()
  assert.deepEqual(v.state.rows.value, []); assert.equal(v.state.total.value, 0); v.dispose()
  const bad = component(warehousePath, { warehouseId: W, get: async () => { throw new Error('Network Error') } }); await flush()
  assert.deepEqual(bad.state.rows.value, []); assert.match(bad.state.error.value, /领料出库查询失败/); assert.doesNotMatch(await bad.render(), /暂无.*出库记录/); bad.dispose()
})

test('PH2-032原列表详情真实SFC显示summary有效额和归属，历史计划只读且旧报价不冒充成本', async () => {
  const v = component(pagePath); await v.state.getList(); assert.equal(v.state.list.value.length, 1)
  assert.equal(v.state.getEffectiveAmount(original), '0.00'); assert.equal(v.state.getEffectiveAmount({ ...original, outboundSummary: noFacts('NOT_POSTED').summary }), '尚未出库')
  await v.state.openDetail(R); const html = await v.render()
  assert.match(html, /公司/); assert.match(html, /0.00/); assert.match(html, /JH-OLD-001/); assert.match(html, /data-readonly-outbound/)
  assert.doesNotMatch(html, /998877.55|审批中最新版本可发起变更|>变更</)
  assert.equal(v.calls.length, 3, '列表、原详情和版本各一次；summary不得逐行补查')
  v.dispose()
})

test('PH2-032只读查询实际axios后缀错误链不泄露技术原文', () => {
  assert.equal(typeof rules.formatRequisitionOutboundError, 'function')
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  const known = rules.formatRequisitionOutboundError(new Error(getBusinessErrorMessage('领料出库查询失败：返回领料范围不一致')))
  assert.equal(known, '领料出库查询失败：返回领料范围不一致')
  assert.doesNotMatch(rules.formatRequisitionOutboundError(new Error('java.lang.RuntimeException secret')), /java.lang|secret/)
})


test('PH2-032后端有限中文原因经过真实axios转换和SFC仍显示明确业务原因', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  const reasons = ['来源或仓库参数无效', '来源参数无效', '仓库参数无效', '原单状态与查询快照不一致', '出库事实读取未完成，请重试或联系管理员核对', '原单读取未完成，请重试或联系管理员核对', '未生效原单存在出库事实', '原单明细或出库事实已缺失或删除', '原单明细与出库事实集合不一致', '原单物料或仓库关联异常', '入库批次来源记录异常', '批次当前价格或版本异常', '实际出库时间缺失', '公司成本事实缺失或重复', '公司成本来源或实际日期异常', '项目成本事实缺失或重复', '项目成本来源或实际日期异常', '当前有效成本金额异常', '原单在指定仓库无出库记录', '耗用与流水记录不完整', '库存流水记录重复', '耗用关联记录不完整或重复', '耗用与业务来源记录不一致', '重复业务行的物料、仓库或成本归属不一致', '耗用数量、价格或版本记录异常', '耗用与库存流水记录不一致或精度不足', '重复业务行的数量不一致']
  for (const reason of reasons) {
    const v = component(resultPath, { get: async () => { throw new Error(getBusinessErrorMessage(`领料出库查询失败：${reason}`)) } }); await flush()
    assert.equal(v.state.error.value, `领料出库查询失败：${reason}`); assert.equal(v.state.result.value, undefined); assert.equal(v.logs.length, 1); v.dispose()
  }
})

test('PH2-032有限原因白名单拒绝追加技术栈或非准确后缀', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  for (const raw of ['领料出库查询失败：入库批次来源记录异常\n at internal.Service', '领料出库查询失败：项目成本事实缺失或重复 当前数据没有变化，请根据提示调整后重试。java.lang.Trace']) {
    const v = component(resultPath, { get: async () => { throw new Error(getBusinessErrorMessage(raw)) } }); await flush()
    assert.equal(v.state.error.value, '领料出库查询失败：服务暂时不可用，请稍后重试'); assert.equal(v.logs.length, 1); v.dispose()
  }
})


test('PH2-032 API本地格式拒绝经过真实SFC保留准确中文原因', async () => {
  const invalidResponse = component(resultPath, { get: async () => null }); await flush()
  assert.equal(invalidResponse.state.error.value, '领料出库查询失败：返回数据格式异常')
  assert.equal(invalidResponse.state.result.value, undefined); assert.equal(invalidResponse.logs.length, 1); invalidResponse.dispose()
})

test('PH2-032 API本地分页拒绝经过真实SFC保留准确中文原因', async () => {
  const invalidQuery = component(warehousePath, { warehouseId: W }); await flush()
  assert.equal(invalidQuery.state.rows.value.length, 1); const callCount = invalidQuery.calls.length
  invalidQuery.state.query.pageSize = 201; await invalidQuery.state.loadList()
  assert.equal(invalidQuery.state.error.value, '领料出库查询失败：查询参数无效')
  assert.deepEqual(invalidQuery.state.rows.value, []); assert.equal(invalidQuery.calls.length, callCount); assert.equal(invalidQuery.logs.length, 1); invalidQuery.dispose()
})

test('PH2-032类型补修分页缺参或非数字仍在请求前拒绝，合法边界不填默认值', async () => {
  const calls = [], { ProjectMaterialRequisitionApi: api } = apiModule({ get: async args => { calls.push(args); return { list: [], total: 0 } } })
  for (const field of ['pageNo', 'pageSize']) for (const value of [undefined, null, '1', NaN, Infinity, 1.5]) {
    const params = { ...requestParams, [field]: value }
    if (value === undefined) delete params[field]
    await assert.rejects(api.getOutboundPage(params), { message: '领料出库查询失败：查询参数无效' })
  }
  assert.equal(calls.length, 0)
  for (const params of [{ warehouseId: W, pageNo: 1, pageSize: 1 }, { warehouseId: W, pageNo: 2147483647, pageSize: 200 }]) {
    assert.deepEqual(await api.getOutboundPage(params), { list: [], total: 0 })
    assert.deepEqual(calls.at(-1).params, params)
  }
  assert.equal(calls.length, 2)
})

test('PH2-032类型补修active未提供仍可读，关闭重开后的旧成功或错误不干扰新请求', async () => {
  for (const rejects of [false, true]) {
    const old = deferred(), current = deferred(); let requests = 0
    const initialProps = { active: false }
    const v = component(resultPath, { props: initialProps, get: () => ++requests === 1 ? old.promise : current.promise })
    await flush(); assert.equal(v.calls.length, 0); assert.equal(v.state.loading.value, false)
    v.props.active = undefined; await flush()
    assert.equal(v.calls.length, 1); assert.equal(v.state.loading.value, true)
    v.props.active = false; await flush()
    assert.equal(v.state.result.value, undefined); assert.equal(v.state.loading.value, false)
    v.props.active = true; await flush()
    assert.equal(v.calls.length, 2); assert.equal(v.state.loading.value, true)
    if (rejects) old.reject(new Error('Network Error')); else old.resolve(result)
    await flush()
    assert.equal(v.state.result.value, undefined); assert.equal(v.state.error.value, '')
    assert.equal(v.state.loading.value, true, '旧请求结束不能解除新请求的加载状态')
    assert.equal(v.logs.length, 0)
    current.resolve({ ...result, requisitionNo: '重开后的新结果' }); await flush()
    assert.equal(v.state.result.value.requisitionNo, '重开后的新结果'); assert.equal(v.state.loading.value, false)
    v.dispose()
  }
})

test('PH2-033两批来源单号逐批展示，原金额60与当前70保持后台事实而不重算', async () => {
  const data = structuredClone(result)
  Object.assign(data.summary, { originalBookingAmount: '60.00', effectiveAmount: '70.00' })
  Object.assign(data.warehouses[0], { originalAmount: '60.000000000000', effectiveAmount: '70.000000000000' })
  data.warehouses[0].items[0].qty = '30.0000'
  data.warehouses[0].items[0].allocations = [
    { ...allocation, qty: '20.0000', consumedUnitPrice: '1.50000000', consumedAmount: '30.000000000000', effectiveUnitPrice: '1.50000000', effectiveAmount: '30.000000000000', effectivePriceVersion: 1, sourceType: 'project_purchase_inbound', sourceDocumentNo: 'RK-033-A', priceRevisions: [] },
    { ...allocation, batchId: '9223372036854775799', stockLedgerId: '9223372036854775798', qty: '10.0000', consumedUnitPrice: '3.00000000', consumedAmount: '30.000000000000', effectiveUnitPrice: '4.00000000', effectiveAmount: '40.000000000000', sourceType: 'product_inbound', sourceDocumentNo: 'RK-033-B', priceRevisions: [] }
  ]
  const v = component(resultPath, { get: async () => data }); await flush()
  const html = await v.render()
  for (const expected of ['来源入库单号', 'RK-033-A', 'RK-033-B', '1.50000000', '3.00000000', '4.00000000', '60.00', '70.00']) assert.ok(html.includes(expected), expected)
  assert.deepEqual(v.state.result.value, data)
  assert.equal(v.calls.length, 1, '只使用原领料授权接口，不额外查询库存或采购')
  assert.doesNotMatch(html, /922337203685477|确认出库|成本记账/)
  v.dispose()
})
const priceRevision = { revisionId: '9223372036854775797', version: 2, costAdjustmentId: '9223372036854775796', beforeUnitPrice: '0.00500000', afterUnitPrice: '0.00000000', reason: '正式价核对', operatorUserId: '186', operatorName: '王财务', operateTime: '2026-11-03 09:30:00' }
const withAllocation = value => ({ ...result, warehouses: [{ ...warehouse, items: [{ ...item, allocations: [value] }] }] })

test('PH2-033实际价格版本历史保留八位价及审计时间，不反推未保存历史金额', async () => {
  const data = withAllocation({ ...allocation, priceRevisions: [priceRevision] })
  const v = component(resultPath, { get: async () => data }); await flush()
  const html = await v.render()
  for (const text of ['价格修订记录', '修订前单价', '修订后单价', '0.00500000', '0.00000000', '正式价核对', '王财务', '2026-11-03 09:30:00', '未提供逐次历史金额']) assert.ok(html.includes(text), text)
  assert.doesNotMatch(html, /922337203685477|调整差额|历史金额 0.00/)
  assert.deepEqual(v.state.result.value.warehouses[0].items[0].allocations[0].priceRevisions, [priceRevision])
  assert.equal(v.calls.length, 1); v.dispose()
})

test('PH2-033初始化无来源单号不冒用技术ID，成功空历史明确显示', async () => {
  const v = component(); await flush(); const html = await v.render()
  assert.match(html, /首次库存初始化/); assert.match(html, /无来源入库单号/); assert.match(html, /暂无已记录的价格修订/)
  assert.doesNotMatch(html, /922337203685477/); v.dispose()
})

test('PH2-033来源与价格历史缺失或非法必须API拒绝，不能降为空历史成功', async () => {
  const missingSource = { ...allocation }; delete missingSource.sourceDocumentNo
  const missingHistory = { ...allocation }; delete missingHistory.priceRevisions
  const invalid = [missingSource, missingHistory, { ...allocation, sourceDocumentNo: 123 }, { ...allocation, sourceDocumentNo: '伪造初始化单号' }, { ...allocation, sourceType: 'project_purchase_inbound', sourceDocumentNo: '' }, { ...allocation, priceRevisions: null }, { ...allocation, priceRevisions: {} }]
  for (const change of [{ revisionId: Number(priceRevision.revisionId) }, { costAdjustmentId: '' }, { version: -1 }, { version: 1.2 }, { beforeUnitPrice: 0.005 }, { afterUnitPrice: '1.123456789' }, { operateTime: '2026-02-30 09:30:00' }, { operatorUserId: 186 }, { reason: undefined }, { operatorName: undefined }]) invalid.push({ ...allocation, priceRevisions: [{ ...priceRevision, ...change }] })
  for (const value of invalid) {
    const { ProjectMaterialRequisitionApi: api } = apiModule({ get: async () => withAllocation(value) })
    await assert.rejects(api.getOutbound(R, W), /领料出库查询失败：返回数据格式异常/)
  }
  const v = component(resultPath, { get: async () => withAllocation(missingHistory) }); await flush()
  assert.equal(v.state.result.value, undefined); assert.match(v.state.error.value, /返回数据格式异常/)
  assert.doesNotMatch(await v.render(), /暂无已记录的价格修订/); v.dispose()
})

test('PH2-033历史读取实际axios失败链清除旧历史且保留明确失败', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  let failed = false
  const v = component(resultPath, { get: async () => { if (failed) throw new Error(getBusinessErrorMessage('领料出库查询失败：出库事实读取未完成，请重试或联系管理员核对')); return withAllocation({ ...allocation, priceRevisions: [priceRevision] }) } }); await flush()
  assert.match(await v.render(), /正式价核对/)
  failed = true; await v.state.reload()
  assert.equal(v.state.result.value, undefined); assert.equal(v.state.error.value, '领料出库查询失败：出库事实读取未完成，请重试或联系管理员核对')
  const html = await v.render(); assert.match(html, /重新加载/); assert.doesNotMatch(html, /正式价核对|暂无已记录的价格修订/); v.dispose()
})