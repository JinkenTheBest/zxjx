import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'
import { toScaledQuantity } from '../../src/views/project/shared/quantity.mjs'

const root = new URL('../../src/', import.meta.url)
const read = path => { const file = new URL(path, root); assert.ok(existsSync(file), `PH2-035批次源码尚未实现：${path}`); return readFileSync(file, 'utf8') }
const evaluate = (source, bindings = {}) => {
  const code = ts.transpileModule(source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, ''), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const W = '9223372036854775806', M = '9223372036854775805', B = '9223372036854775804', OTHER = '9223372036854775803'
const row = { batchId: B, warehouseId: W, warehouseCode: 'WH_MATERIAL', warehouseName: '物料库', materialId: M, materialCode: 'MAT-001', materialName: '轴承', specModel: 'A型', unit: '个', sourceType: 'STOCK_INITIALIZATION', sourceTypeName: '首次库存初始化', sourceId: '9223372036854775802', sourceDocumentId: '9223372036854775801', sourceDocumentNo: null, sourceBusinessDate: null, inboundTime: '2026-10-26 13:00:00', inboundQty: '3.0000', consumedQty: '1.0000', remainingQty: '0.0000', originalUnitPrice: '9999999999999999.12345678', effectiveUnitPrice: '1.23456789', priceVersion: 2, operatorUserId: '186', operatorName: '张库管', operateTime: '2026-10-26 14:00:00' }
const consumption = { consumptionId: '9223372036854775800', stockLedgerId: '9223372036854775799', bizType: 'MATERIAL_REQUISITION', bizTypeName: '领料出库', bizId: '9223372036854775798', bizItemId: '9223372036854775797', sourceDocumentNo: 'LL-20261026-001', outboundDate: null, outboundTime: '2026-10-26 15:00:00', qty: '1.0000', unitPrice: '0.00500000', amount: '0.005000000000', priceVersion: 1, operatorUserId: '191', operatorName: '李库管', operateTime: '2026-10-26 15:00:00', reversal: null }
const revision = { revisionId: '9223372036854775796', version: 2, costAdjustmentId: '9223372036854775795', beforeUnitPrice: row.originalUnitPrice, afterUnitPrice: row.effectiveUnitPrice, reason: '核对原价', operatorUserId: null, operatorName: null, operateTime: null }
const detail = { ...row, currentStock: '100.1234', availableStock: '90.1234', stockLedgerId: '9223372036854775794', purchasePlanItemId: null, consumptions: [consumption], priceRevisions: [revision] }
const stock = { warehouseId: W, materialId: M, materialName: '轴承', materialCode: 'MAT-001', warehouseName: '物料库', unit: '个', specModel: 'A型', currentStock: '100.1234', availableStock: '90.1234' }
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { resolve, promise } }
const helpers = (logs = []) => {
  const dependencies = { toScaledQuantity, ...evaluate(read('views/project/warehouse/warehouseError.ts'), { console: { error: (...args) => logs.push(args) } }) }
  return evaluate(read('views/project/warehouse/warehouseBatchDisplay.ts'), { ...dependencies, console: { error: (...args) => logs.push(args) } })
}
const apiModule = request => evaluate(read('api/project/warehouse/batch.ts'), { request, ...helpers(), ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }), ...evaluate(read('utils/dateDisplay.ts')) })
function view(options = {}) {
  const logs = [], calls = [], allowed = vue.reactive(new Set(options.permissions || ['project:warehouse:query']))
  const api = apiModule({ get: async args => { calls.push(args); return options.get ? options.get(args) : args.url.endsWith('batch-page') ? { list: [row], total: 21 } : detail } })
  const path = 'views/project/warehouse/WarehouseBatchDetail.vue'
  const { descriptor } = parse(read(path)), script = compileScript(descriptor, { id: 'batch-detail' })
  const template = compileTemplate({ source: descriptor.template.content, filename: path, id: 'batch-detail', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const props = vue.reactive({ warehouseId: W }), scope = vue.effectScope(), unmounts = []
  const component = evaluate(script.content, { ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key))), _defineComponent: vue.defineComponent, ...api, ...helpers(logs), ...evaluate(read('api/project/warehouse/index.ts'), { request: {} }), ...evaluate(read('utils/dateDisplay.ts')), StockCostAdjustmentForm: {}, checkPermi: keys => keys.some(key => allowed.has(key)), onBeforeUnmount: cb => unmounts.push(cb) }).default
  const state = scope.run(() => component.setup(props, { expose() {}, emit() {} }))
  const renderModule = { exports: {} }, renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(renderModule, renderModule.exports, () => vue)
  const render = () => {
    const app = vue.createSSRApp({ setup: () => state, render: renderModule.exports.render })
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    for (const name of ['ElDescriptions', 'ElTag', 'ElDivider']) app.component(name, passthrough)
    app.component('ElDescriptionsItem', vue.defineComponent({ props: ['label'], setup: (props, ctx) => () => vue.h('div', [props.label, ...(ctx.slots.default?.() || [])]) }))
    app.component('Dialog', vue.defineComponent({ props: ['modelValue'], setup: (props, ctx) => () => props.modelValue ? vue.h('section', [...(ctx.slots.default?.() || []), ...(ctx.slots.footer?.() || [])]) : null }))
    app.component('ElButton', vue.defineComponent({ setup: (_, ctx) => () => vue.h('button', ctx.slots.default?.()) }))
    app.component('ElAlert', vue.defineComponent({ props: ['title', 'description'], setup: props => () => vue.h('p', [props.title, props.description]) }))
    app.component('ElTable', vue.defineComponent({ props: ['data', 'emptyText'], setup: (props, ctx) => { vue.provide('rows', props.data); return () => vue.h('div', props.data?.length ? ctx.slots.default?.() : props.emptyText) } }))
    app.component('ElTableColumn', vue.defineComponent({ props: ['prop', 'label', 'type'], setup: (props, ctx) => { const rows = vue.inject('rows', []); return () => vue.h('div', [props.label, ...rows.flatMap((row, $index) => ctx.slots.default ? ctx.slots.default({ row, $index }) : String(row[props.prop] ?? ''))]) } }))
    app.component('Pagination', passthrough); app.component('Icon', passthrough); app.directive('loading', {})
    return renderToString(app)
  }
  return { state, props, allowed, calls, logs, render, dispose: () => { unmounts.forEach(cb => cb()); scope.stop() } }
}

test('批次API只发送冻结GET字段，长ID与所有decimal原字符串完整保留', async () => {
  const calls = [], api = apiModule({ get: async args => { calls.push(args); return args.url.endsWith('batch-page') ? { list: [row], total: 21 } : detail } })
  const page = await api.ProjectWarehouseBatchApi.getBatchPage({ warehouseId: W, materialId: M, pageNo: 2, pageSize: 10, projectId: '1' })
  const record = await api.ProjectWarehouseBatchApi.getBatchDetail({ warehouseId: W, batchId: B, materialId: '999' })
  assert.deepEqual(calls, [{ url: '/project/warehouse/batch-page', params: { warehouseId: W, materialId: M, pageNo: 2, pageSize: 10 }, suppressBusinessError: true }, { url: '/project/warehouse/batch-detail', params: { warehouseId: W, batchId: B }, suppressBusinessError: true }])
  assert.deepEqual(page, { list: [row], total: 21 }); assert.deepEqual(record, detail)
  assert.equal(record.consumptions[0].amount, '0.005000000000')
})

test('API非法参数请求前拒绝，数字ID、溢出ID和非分页整数不能通行', async () => {
  let calls = 0; const { ProjectWarehouseBatchApi: api } = apiModule({ get: async () => { calls++; return { list: [], total: 0 } } })
  for (const override of [{ warehouseId: 3 }, { warehouseId: '9223372036854775808' }, { materialId: '' }, { materialId: '0' }, { pageNo: 0 }, { pageNo: 1.5 }, { pageSize: 0 }]) await assert.rejects(api.getBatchPage({ warehouseId: W, materialId: M, pageNo: 1, pageSize: 10, ...override }), /批次/)
  await assert.rejects(api.getBatchDetail({ warehouseId: W, batchId: Number(B) }), /批次/)
  assert.equal(calls, 0)
})

test('API拒绝丢精度、错仓错料、缺关联字段和非法分页响应', async () => {
  for (const data of [null, { list: [], total: undefined }, { list: [row], total: '1' }, ...[{ warehouseId: OTHER }, { materialId: OTHER }, { batchId: Number(B) }, { originalUnitPrice: 1.2 }, { remainingQty: null }, { consumedQty: '1.00001' }, { effectiveUnitPrice: '1.123456789' }, { priceVersion: 1.1 }, { sourceDocumentId: '' }, { inboundTime: null }].map(change => ({ list: [{ ...row, ...change }], total: 1 }))]) {
    const { ProjectWarehouseBatchApi: api } = apiModule({ get: async () => data })
    await assert.rejects(api.getBatchPage({ warehouseId: W, materialId: M, pageNo: 1, pageSize: 10 }), /批次/)
  }
  for (const value of [{ ...detail, batchId: OTHER }, { ...detail, warehouseId: OTHER }, { ...detail, currentStock: 100 }, { ...detail, consumptions: [{ ...consumption, amount: 0.005 }] }, { ...detail, priceRevisions: [{ ...revision, afterUnitPrice: '1e3' }] }, { ...detail, stockLedgerId: '' }]) {
    const { ProjectWarehouseBatchApi: api } = apiModule({ get: async () => value })
    await assert.rejects(api.getBatchDetail({ warehouseId: W, batchId: B }), /批次/)
  }
})

test('批次数字展示允许0，8位单价和HALF_UP两位金额不损失原精度', () => {
  const h = helpers()
  assert.equal(h.formatBatchQuantity('0.0000'), '0'); assert.equal(h.formatBatchQuantity('100.1234'), '100.1234')
  assert.equal(h.formatBatchPrice('0'), '0.00000000'); assert.equal(h.formatBatchPrice(row.originalUnitPrice), row.originalUnitPrice)
  assert.equal(h.formatBatchAmount('0.000000000000'), '0.00'); assert.equal(h.formatBatchAmount('0.005000000000'), '0.01'); assert.equal(h.formatBatchAmount('0.004999999999'), '0.00')
  assert.equal(h.formatBatchAmount('999999999999999999999999999999.999999999999'), '1000000000000000000000000000000.00')
})

test('库存查看完整八项权限逐一可读，仅初始化或仓库修改权限不能读取', async () => {
  const { WAREHOUSE_STOCK_PERMISSIONS } = apiModule({})
  assert.deepEqual(WAREHOUSE_STOCK_PERMISSIONS, ['project:warehouse:query', 'project:material:query', 'project:product-inbound:create', 'project:product-inbound:update', 'project:material-requisition:create', 'project:material-requisition:update', 'project:product-outbound:create', 'project:product-outbound:update'])
  for (const permission of WAREHOUSE_STOCK_PERMISSIONS) { const v = view({ permissions: [permission] }); await v.state.open(stock); assert.equal(v.calls.length, 1); v.dispose() }
  for (const permissions of [[], ['project:stock-initialization:create'], ['project:warehouse:update']]) { const v = view({ permissions }); await v.state.open(stock); assert.equal(v.calls.length, 0); assert.match(v.state.error.value, /权限/); v.dispose() }
})

test('SFC列表按本仓本物料分页，详情返回保留页码与原列表', async () => {
  const v = view(); await v.state.open(stock); v.state.query.pageNo = 2; await v.state.loadList()
  assert.deepEqual(v.calls.at(-1).params, { warehouseId: W, materialId: M, pageNo: 2, pageSize: 10 })
  await v.state.openDetail(row); assert.equal(v.state.detail.value.currentStock, '100.1234'); assert.equal(v.state.detail.value.consumedQty, '1.0000')
  v.state.backToList(); assert.equal(v.state.detail.value, undefined); assert.equal(v.state.query.pageNo, 2); assert.equal(v.state.rows.value[0].batchId, B); assert.equal(v.calls.length, 3); v.dispose()
})

test('正余额空批次保留真实余额并提示，不制造批次/价格/已耗用事实', async () => {
  const v = view({ get: async () => ({ list: [], total: 0 }) }); await v.state.open(stock)
  const html = await v.render(); assert.match(html, /100.1234/); assert.match(html, /90.1234/); assert.match(html, /暂无已建立的批次记录/)
  assert.doesNotMatch(html, /922337203685477|0.00000000/); assert.equal(stock.currentStock, '100.1234'); v.dispose()
})

test('初始化来源不伪造采购号；源业务日期/入出库时间与操作时间分开，缺事实显示未记录', async () => {
  const v = view(); await v.state.open(stock); const listHtml = await v.render()
  assert.match(listHtml, /首次库存初始化/); assert.match(listHtml, /2026-10-26 13:00:00/); assert.match(listHtml, /9999999999999999.12345678/)
  await v.state.openDetail(row); const html = await v.render()
  assert.match(html, /来源业务日期/); assert.match(html, /入库时间/); assert.match(html, /操作时间/); assert.match(html, /2026-10-26 14:00:00/); assert.match(html, /2026-10-26 15:00:00/)
  assert.match(html, /未记录/); assert.match(html, /张库管/); assert.match(html, /李库管/); assert.match(html, /LL-20261026-001/); assert.match(html, /0.01/)
  assert.doesNotMatch(html, /922337203685477|stock_initialization|STOCK_INITIALIZATION|operatorUserId/)
  assert.equal(v.state.detail.value.consumptions[0].amount, '0.005000000000'); v.dispose()
})

test('批次列表与详情保留未定价初始化及原单未记录的单位', async () => {
  const initialization = { ...row, unit: '', specModel: '', sourceType: 'stock_initialization', inboundQty: '0.0000', consumedQty: '0', remainingQty: '0.0000', originalUnitPrice: null, effectiveUnitPrice: null, priceVersion: 0 }
  const inbound = { ...row, batchId: OTHER, unit: null, sourceType: 'product_inbound', sourceTypeName: '验收入库' }
  const response = { list: [initialization, inbound], total: 2 }
  const inboundDetail = { ...detail, ...inbound, consumptions: [], priceRevisions: [] }
  const { ProjectWarehouseBatchApi: api } = apiModule({ get: async args => args.url.endsWith('batch-page') ? response : inboundDetail })
  assert.deepEqual(await api.getBatchPage({ warehouseId: W, materialId: M, pageNo: 1, pageSize: 10 }), response)
  assert.equal((await api.getBatchDetail({ warehouseId: W, batchId: OTHER })).unit, null)
  const { ProjectWarehouseBatchApi: invalidApi } = apiModule({ get: async () => ({ list: [{ ...inbound, unit: 0 }], total: 1 }) })
  await assert.rejects(invalidApi.getBatchPage({ warehouseId: W, materialId: M, pageNo: 1, pageSize: 10 }), /返回批次数据格式异常/)
})

test('业务日期存在时列表使用实际来源日期，详情仍保留独立入库及操作时间', async () => {
  const dated = { ...row, sourceType: 'PURCHASE_INBOUND', sourceTypeName: '采购入库', sourceDocumentNo: 'RK-001', sourceBusinessDate: '2026-10-20' }
  const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [dated], total: 1 } : { ...detail, ...dated } }); await v.state.open(stock)
  const html = await v.render(); assert.match(html, /2026-10-20/); assert.match(html, /RK-001/); assert.doesNotMatch(html, /2026-10-26 13:00:00/)
  await v.state.openDetail(dated); assert.match(await v.render(), /2026-10-26 13:00:00/); v.dispose()
})

test('加载失败呈现中文节点与重试，不能伪装空批次或泄露技术异常', async () => {
  const v = view({ get: async () => { throw new Error('java.sql.SQLException internal trace') } }); await v.state.open(stock)
  const html = await v.render(); assert.match(html, /批次列表加载失败/); assert.doesNotMatch(html, /暂无已建立的批次记录|java.sql|internal trace/); assert.match(html, /重新加载/); assert.equal(v.logs.length, 1); v.dispose()
})

test('关闭、切仓、切料与权限撤销后迟到列表响应不能恢复旧内容', async () => {
  for (const change of ['close', 'warehouse', 'material', 'permission']) {
    const pending = deferred(); let first = true
    const v = view({ get: async () => { if (first) { first = false; return pending.promise } return { list: [{ ...row, materialId: OTHER }], total: 1 } } })
    const request = v.state.open(stock)
    if (change === 'close') v.state.close()
    if (change === 'warehouse') v.props.warehouseId = OTHER
    if (change === 'material') await v.state.open({ ...stock, materialId: OTHER, materialName: '新物料' })
    if (change === 'permission') v.allowed.clear()
    await vue.nextTick(); pending.resolve({ list: [row], total: 21 }); await request
    if (change === 'material') assert.equal(v.state.rows.value[0].materialId, OTHER)
    else assert.deepEqual(v.state.rows.value, [])
    if (['close', 'warehouse'].includes(change)) assert.equal(v.state.visible.value, false)
    if (change === 'permission') assert.match(v.state.error.value, /权限/)
    v.dispose()
  }
})

test('详情返回、关闭、切仓、切料或权限失效后迟到详情不能覆盖当前界面', async () => {
  for (const change of ['back', 'close', 'warehouse', 'material', 'permission']) {
    const pending = deferred(); const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [row], total: 1 } : pending.promise })
    await v.state.open(stock); const request = v.state.openDetail(row)
    if (change === 'back') v.state.backToList()
    if (change === 'close') v.state.close()
    if (change === 'warehouse') v.props.warehouseId = OTHER
    if (change === 'material') await v.state.open({ ...stock, materialId: OTHER })
    if (change === 'permission') v.allowed.clear()
    await vue.nextTick(); pending.resolve(detail); await request
    assert.equal(v.state.detail.value, undefined); v.dispose()
  }
})

test('详情接口即使同仓同批次返回其他物料也拒绝，单批失败不破坏返回列表', async () => {
  const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [row], total: 1 } : { ...detail, materialId: OTHER } }); await v.state.open(stock); await v.state.openDetail(row)
  assert.equal(v.state.detail.value, undefined); assert.match(v.state.error.value, /批次详情加载失败/)
  v.state.backToList(); assert.equal(v.state.rows.value.length, 1); assert.equal(v.state.error.value, ''); v.dispose()
})

test('重复点击加载不发重复请求，非法/异仓库存行不发全仓查询', async () => {
  const pending = deferred(); const v = view({ get: () => pending.promise }); const first = v.state.open(stock); await v.state.loadList(); assert.equal(v.calls.length, 1)
  pending.resolve({ list: [], total: 0 }); await first; v.dispose()
  for (const selected of [{ ...stock, warehouseId: OTHER }, { ...stock, materialId: '' }]) { const rejected = view(); await rejected.state.open(selected); assert.equal(rejected.calls.length, 0); assert.match(rejected.state.error.value, /参数|范围/); rejected.dispose() }
})


test('本仓库存真实SFC行入口沿完整库存权限并保留本行长ID，异仓和撤权不能打开', () => {
  const { descriptor } = parse(read('views/project/warehouse/WarehouseStock.vue'))
  const script = compileScript(descriptor, { id: 'stock-batch-entry' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'WarehouseStock.vue', id: 'stock-batch-entry', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const allowed = new Set(['project:product-outbound:update']), opened = []
  const component = evaluate(script.content, { ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key))), _defineComponent: vue.defineComponent, ...apiModule({}), ProjectWarehouseStockApi: {}, StockInitializationForm: {}, WarehouseBatchDetail: {}, WarehouseSafeStockForm: {}, checkPermi: keys => keys.some(key => allowed.has(key)), watch() {}, onBeforeUnmount() {}, formatDecimalDisplay: String, ...evaluate(read('views/project/warehouse/warehouseError.ts')) }).default
  const state = component.setup({ warehouseId: W }, { expose() {}, emit() {} })
  state.batchRef.value = { open: selected => opened.push(selected) }
  state.openBatches(stock); assert.equal(opened.length, 1); assert.equal(opened[0].warehouseId, W); assert.equal(opened[0].materialId, M)
  state.openBatches({ ...stock, warehouseId: OTHER }); assert.equal(opened.length, 1); assert.match(state.batchNotice.value, /当前仓库/)
  allowed.clear(); allowed.add('project:stock-initialization:create'); state.openBatches(stock)
  assert.equal(opened.length, 1); assert.match(state.batchNotice.value, /权限/)
})


test('批次有限中文原因经过真实axios错误转换后仍显性显示', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  for (const reason of ['编号必须为有效正整数', '分页参数不正确', '当前租户信息缺失', '仓库不存在或不属于当前租户', '物料不存在或不属于当前租户', '批次不属于当前仓库', '批次不存在或不属于当前租户', '批次来源记录缺失或关联不一致', '库存余额记录缺失或不完整', '批次事实记录不完整', '库存数据读取失败，请联系管理员', '人员信息读取失败，请联系管理员']) {
    const v = view({ get: async () => { throw new Error(getBusinessErrorMessage(`仓库批次查询失败：${reason}`)) } }); await v.state.open(stock)
    assert.equal(v.state.error.value, `批次列表加载失败：${reason}`); assert.equal(v.logs.length, 1); assert.deepEqual(v.state.rows.value, []); v.dispose()
  }
})

test('真实错误链拒绝白名单原因后的技术全文和额外后缀', async () => {
  const { getBusinessErrorMessage } = evaluate(read('config/axios/businessError.mjs'))
  for (const raw of ['仓库批次查询失败：批次事实记录不完整\n at internal.Service', '仓库批次查询失败：批次事实记录不完整 当前数据没有变化，请根据提示调整后重试。java.lang.Trace']) {
    const v = view({ get: async () => { throw new Error(getBusinessErrorMessage(raw)) } }); await v.state.open(stock)
    assert.equal(v.state.error.value, '批次列表加载失败：服务暂时不可用，请稍后重试'); assert.equal(v.logs.length, 1); v.dispose()
  }
})

const reversedConsumption = {
  ...consumption, consumptionId: '9223372036854775793', stockLedgerId: '9223372036854775792',
  bizType: 'product_outbound', bizTypeName: '成品出库', sourceDocumentNo: 'CK-20261029-001',
  reversal: {
    stockLedgerId: '9223372036854775791', reverseSourceId: '9223372036854775792',
    qty: '1.0000', unitPrice: '0.00500000', amount: '0.005000000000',
    operatorUserId: '192', operatorName: '王库管', operateTime: '2026-10-29 09:30:45'
  }
}

test('PH2-036 E2真实API到SFC保留原耗用及冲销审计，净耗用不重算且不显示技术ID', async () => {
  const response = { ...detail, consumptions: [consumption, reversedConsumption] }
  const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [row], total: 1 } : response })
  await v.state.open(stock)
  assert.match(await v.render(), /净耗用/)
  await v.state.openDetail(row)
  assert.deepEqual(v.state.detail.value.consumptions, [consumption, reversedConsumption])
  assert.equal(v.state.detail.value.consumedQty, '1.0000')
  const html = await v.render()
  assert.match(html, /净耗用数量1/)
  for (const text of ['有效耗用', '已冲销', 'LL-20261026-001', 'CK-20261029-001', '李库管', '王库管', '冲销操作人', '冲销操作时间', '2026-10-26 15:00:00', '2026-10-29 09:30:45', '0.00500000', '原始计算金额：0.005000000000', '0.01']) assert.ok(html.includes(text), text)
  assert.doesNotMatch(html, /922337203685477/)
  assert.deepEqual(v.calls.map(call => call.url), ['/project/warehouse/batch-page', '/project/warehouse/batch-detail'])
  v.dispose()
})

test('PH2-036 E2冲销响应必须显式null或完整事实，缺字段和非法关联/精度不得假作未冲销', async () => {
  const reversal = reversedConsumption.reversal
  const invalid = [undefined, false, [], {},
    ...Object.keys(reversal).map(key => { const value = { ...reversal }; delete value[key]; return value }),
    ...[{ stockLedgerId: Number(B) }, { stockLedgerId: reversal.reverseSourceId }, { reverseSourceId: OTHER },
      { qty: 1 }, { qty: '0.0000' }, { qty: '-1' }, { qty: '1.00001' },
      { unitPrice: 0.005 }, { unitPrice: '-0.005' }, { unitPrice: '0.123456789' },
      { amount: 0.005 }, { amount: '0.0050000000001' }, { operatorUserId: 192 },
      { operatorName: {} }, { operateTime: null }, { operateTime: '2026-02-30 09:30:45' }
    ].map(change => ({ ...reversal, ...change }))]
  for (const value of invalid) {
    const { ProjectWarehouseBatchApi: api } = apiModule({ get: async () => ({ ...detail, consumptions: [{ ...reversedConsumption, reversal: value }] }) })
    await assert.rejects(api.getBatchDetail({ warehouseId: W, batchId: B }), /库存批次查询失败/, '非法冲销事实必须拒绝：' + JSON.stringify(value))
  }
  const missing = { ...consumption }; delete missing.reversal
  const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [row], total: 1 } : { ...detail, consumptions: [missing] } })
  await v.state.open(stock); await v.state.openDetail(row)
  assert.equal(v.state.detail.value, undefined)
  assert.match(v.state.error.value, /批次详情加载失败：返回批次数据格式异常/)
  assert.doesNotMatch(await v.render(), /有效耗用|已冲销/)
  v.dispose()
})

test('PH2-036 E2零价冲销与空人员保留事实，时间不可拿原操作时间代替', async () => {
  const original = { ...reversedConsumption, unitPrice: '0.00000000', amount: '0.000000000000', reversal: { ...reversedConsumption.reversal, unitPrice: '0.00000000', amount: '0.000000000000', operatorUserId: null, operatorName: null } }
  const response = { ...detail, consumedQty: '0.0000', consumptions: [original] }
  const v = view({ get: async args => args.url.endsWith('batch-page') ? { list: [{ ...row, consumedQty: '0.0000' }], total: 1 } : response })
  await v.state.open(stock); await v.state.openDetail(row)
  assert.deepEqual(v.state.detail.value.consumptions[0].reversal, original.reversal)
  const html = await v.render()
  assert.match(html, /净耗用数量0/)
  assert.match(html, /已冲销/)
  assert.match(html, /冲销操作人未记录/)
  assert.match(html, /冲销操作时间2026-10-29 09:30:45/)
  assert.match(html, /0.00000000/); assert.match(html, /0.00/)
  v.dispose()
})
