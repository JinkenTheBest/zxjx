import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { toScaledQuantity } from '../../src/views/project/shared/quantity.mjs'
import { formatDecimalDisplay } from '../../src/utils/numberDisplay.mjs'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'
import { getBusinessErrorMessage } from '../../src/config/axios/businessError.mjs'
import { validateMaterialDecimal } from '../../src/views/project/material/deleteMaterialWithReason.mjs'

const src = new URL('../../src/', import.meta.url)
const read = path => readFileSync(new URL(path, src), 'utf8')
const evalModule = (source, bindings = {}) => {
  const code = ts.transpileModule(source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, ''), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const A = '9007199254740993', B = '9007199254740994'
const defer = () => { let resolve; const promise = new Promise(r => { resolve = r }); return { resolve, promise } }
function panel(path, api = {}, warehouseId = A, permissions = new Set(), materialRequest = {}) {
  const { descriptor } = parse(read(path))
  const script = compileScript(descriptor, { id: path })
  const template = compileTemplate({ source: descriptor.template.content, filename: path, id: path, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const props = vue.reactive({ warehouseId, embedded: true })
  const effects = [], logs = [], events = [], notices = []
  const initializationDecimals = path === ledgerPath && read(path).includes('stockInitializationDecimal') ? evalModule(read('utils/stockInitializationDecimal.ts'), { toScaledQuantity }) : {}
  const bindings = { ...initializationDecimals,
    ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key))),
    _defineComponent: vue.defineComponent, ProjectWarehouseStockApi: api, ProjectStockLedgerApi: api,
    watch: (getter, cb) => effects.push(cb), onMounted: () => {}, onBeforeUnmount: () => {},
    useRoute: () => ({ query: {} }), createLatestRequest, getBusinessErrorMessage, validateMaterialDecimal,
    useMessage: () => ({ success: message => notices.push(message) }),
    MaterialSelect: {}, LedgerRecordSelect: {}, StockInitializationForm: {}, WarehouseBatchDetail: {}, WarehouseSafeStockForm: {},
    ...evalModule(read('api/project/material/index.ts'), { request: materialRequest }),
    ...evalModule(read('api/project/warehouse/index.ts'), { request: {} }),
    ...evalModule(read('api/project/warehouse/batch.ts'), { request: {} }),
    checkPermi: values => values.some(value => permissions.has(value)), formatBusinessName: value => value || '—',
    formatDecimalDisplay,
    ...evalModule(read('views/project/warehouse/warehouseBatchDisplay.ts'), { toScaledQuantity }),
    console: { error: (...args) => logs.push(args) },
    formatDisplayDateTime: value => String(value || '—'),
    ...evalModule(read('views/project/warehouse/warehouseError.ts'), { console: { error: (...args) => logs.push(args) } })
  }
  const component = evalModule(script.content, bindings).default
  const state = component.setup(props, { expose() {}, emit: (...args) => events.push(args) })
  return { state, props, effects, logs, events, notices }
}
const stockPath = 'views/project/warehouse/WarehouseStock.vue'
const ledgerPath = 'views/project/stockLedger/index.vue'
const safeStockPath = 'views/project/warehouse/WarehouseSafeStockForm.vue'

test('本仓库存将完整长ID和页码交给服务端，保留数量精度及返回总数', async () => {
  const calls = [], row = { warehouseId: A, materialId: B, materialName: '轴承', currentStock: '1.23456789', availableStock: '1.23456789' }
  const { state } = panel(stockPath, { getStockPage: async p => { calls.push(p); return { list: [row], total: 21 } } })
  state.query.pageNo = 2
  await state.getList()
  assert.deepEqual(calls, [{ warehouseId: A, pageNo: 2, pageSize: 10 }])
  assert.equal(state.list.value[0].currentStock, '1.23456789')
  assert.equal(state.total.value, 21)
})

test('库存切仓后旧请求不能覆盖，失败清除旧仓内容并显示中文节点', async () => {
  const pending = defer()
  const view = panel(stockPath, { getStockPage: p => p.warehouseId === A ? pending.promise : Promise.resolve({ list: [{ warehouseId: B, materialName: '新仓物料' }], total: 1 }) })
  const first = view.state.getList(); view.props.warehouseId = B
  await view.state.getList(); pending.resolve({ list: [{ warehouseId: A, materialName: '旧仓物料' }], total: 10 }); await first
  assert.equal(view.state.list.value[0].materialName, '新仓物料')
  const failed = panel(stockPath, { getStockPage: async () => { throw new Error('java.lang.InternalError') } })
  failed.state.list.value = [{ warehouseId: A }]
  await failed.state.getList()
  assert.deepEqual(failed.state.list.value, [])
  assert.match(failed.state.error.value, /本仓库存加载失败/)
  assert.doesNotMatch(failed.state.error.value, /java\.lang/)
  assert.equal(failed.logs.length, 1)
})

test('库存无有效仓库不能发起全仓请求', async () => {
  let called = false
  for (const id of ['', '0', 'NaN', '9223372036854775808']) {
    const { state } = panel(stockPath, { getStockPage: async () => { called = true } }, id)
    await state.getList(); assert.match(state.error.value, /仓库参数/)
  }
  assert.equal(called, false)
})

test('库存页拒绝不匹配仓库或无分页结构响应，不把异常数据当空库存', async () => {
  for (const data of [{ list: [{ warehouseId: B }], total: 1 }, { list: [], total: undefined }]) {
    const { state } = panel(stockPath, { getStockPage: async () => data })
    await state.getList(); assert.match(state.error.value, /加载失败/); assert.deepEqual(state.list.value, [])
  }
})

test('流水沿原筛选分页但始终加本仓参数，重置也不清除仓范围', async () => {
  const calls = []
  const { state } = panel(ledgerPath, { getStockLedgerPage: async p => { calls.push(p); return { list: [], total: 0 } } })
  state.queryParams.bizType = 'MATERIAL_REQUISITION'
  await state.getList(); assert.equal(calls[0].warehouseId, A); assert.equal(calls[0].bizType, 'MATERIAL_REQUISITION')
  state.resetQuery(); await Promise.resolve(); assert.equal(calls.at(-1).warehouseId, A)
})

test('公司领料与库存初始化允许无项目，其他异常编号仍拒绝', async () => {
  const common = { materialId: '2087123349887102989', bizId: '376', changeQty: '0.0000', beforeQty: '0.0000', afterQty: '0.0000' }
  for (const zero of [0, '0']) {
    const rows = [
      { ...common, id: '2079772178612478006', bizId: '14', bizType: 'material_requisition', projectId: '2087123349853548567', changeQty: '-5.0000', beforeQty: '10.0000', afterQty: '5.0000' },
      { ...common, id: '2079772178612478004', bizId: '4', bizType: 'project_purchase_inbound', projectId: '2087123349853548566', changeQty: '10.0000', afterQty: '10.0000' },
      { ...common, id: '2079772178612478002', bizType: 'STOCK_INITIALIZATION', projectId: zero },
      { ...common, id: '2079772178612478040', bizId: 23, bizNo: 'UI-SAFETY-1111-B', bizType: 'material_requisition', projectId: zero, changeQty: -4, beforeQty: 13, afterQty: 9 }
    ]
    const { state } = panel(ledgerPath, { getStockLedgerPage: async () => ({ list: rows, total: 4 }) })
    await state.getList()
    assert.equal(state.errorMessage.value, '')
    assert.equal(state.total.value, 4)
    assert.equal(state.list.value[2].projectId, undefined)
    assert.equal(state.list.value[3].projectId, undefined)
    assert.equal(state.list.value[3].bizNo, 'UI-SAFETY-1111-B')
    assert.equal(state.list.value[3].changeQty, '-4')
    assert.equal(state.list.value[0].projectId, '2087123349853548567')
    assert.equal(state.list.value[0].changeQty, '-5.0000')
    assert.equal(state.list.value[0].beforeQty, '10.0000'); assert.equal(state.list.value[0].afterQty, '5.0000')
    assert.equal(state.list.value[0].bizId, '14')
    assert.throws(() => state.toStockLedgerRow({ ...rows[1], projectId: zero }), /无效的正整数 ID/)
    assert.throws(() => state.toStockLedgerRow({ ...rows[2], projectId: '-1' }), /无效的正整数 ID/)
    assert.throws(() => state.toStockLedgerRow({ ...rows[3], bizId: zero }), /无效的正整数 ID/)
  }
})

test('PH2-033流水读取失败显示具体中文原因，不追加未变化或保留数据套话', async () => {
  const { state } = panel(ledgerPath, { getStockLedgerPage: async () => { throw new Error('库存流水查询失败：没有查看本仓的权限') } })
  await state.getList()
  assert.equal(state.errorMessage.value, '库存流水查询失败：没有查看本仓的权限')
})

test('流水来源追溯保持当前仓范围，真实仓名直接显示且不冒充历史仓', async () => {
  const calls = []
  const { state } = panel(ledgerPath, { getStockLedgerPage: async p => { calls.push(p); return { list: [], total: 0 } } })
  await state.openSourceLedger('123')
  assert.equal(calls[0].warehouseId, A)
  assert.equal(state.warehouseLabel({ warehouseCode: 'WH_MATERIAL', warehouseName: '物料库', quantityScope: 'warehouse' }), '物料库')
  assert.equal(state.warehouseLabel({ warehouseCode: 'WH_2', warehouseName: '备件库', quantityScope: 'warehouse' }), '备件库')
})

test('本仓库存API保留warehouseId字符串及分页参数', async () => {
  const calls = []
  const api = evalModule(read('api/project/warehouse/stock.ts'), { request: { get: async params => { calls.push(params); return { list: [], total: 0 } } } })
  await api.ProjectWarehouseStockApi.getStockPage({ warehouseId: A, pageNo: 2, pageSize: 10 })
  assert.equal(calls[0].url, '/project/warehouse/stock-page')
  assert.deepEqual(calls[0].params, { warehouseId: A, pageNo: 2, pageSize: 10 })
})


test('首次初始化入口按独立权限开启，成功只刷新当前仓且刷新失败显性提示', async () => {
  const calls = [], opened = []
  const view = panel(stockPath, { getStockPage: async p => { calls.push(p); return { list: [], total: 0 } } }, A, new Set(['project:stock-initialization:create']))
  assert.equal(typeof view.state.openInitialization, 'function', '首次初始化入口尚未实现')
  view.state.initializationRef.value = { open: () => opened.push(true) }
  view.state.openInitialization(); assert.equal(opened.length, 1)
  await view.state.handleInitialized(B); assert.equal(calls.length, 0)
  await view.state.handleInitialized(A); assert.equal(calls.length, 1); assert.equal(calls[0].warehouseId, A)
  const denied = panel(stockPath, {}, A, new Set(['project:warehouse:update']))
  denied.state.initializationRef.value = { open: () => opened.push(true) }
  denied.state.openInitialization(); assert.equal(opened.length, 1)
  assert.match(denied.state.initializationNotice.value, /权限/)
  const failed = panel(stockPath, { getStockPage: async () => { throw new Error('Network Error') } })
  await failed.state.handleInitialized(A)
  assert.match(failed.state.initializationNotice.value, /初始化已确认.*库存.*失败/)
})

test('首次初始化库存流水显示独立中文业务名称', () => {
  const { state } = panel(ledgerPath)
  assert.equal(state.getBusinessType('STOCK_INITIALIZATION').label, '首次库存初始化')
})


test('首次初始化及普通入库流水金额四舍五入两位、单价八位', () => {
  const { state } = panel(ledgerPath)
  assert.equal(typeof state.formatLedgerAmount, 'function', '首次初始化精确展示尚未实现')
  assert.equal(state.formatLedgerAmount({ bizType: 'STOCK_INITIALIZATION', amount: '0.005000000000' }), '0.01')
  assert.equal(state.formatLedgerAmount({ bizType: 'STOCK_INITIALIZATION', amount: '3.703703670000' }), '3.70')
  assert.equal(state.formatLedgerUnitPrice({ bizType: 'STOCK_INITIALIZATION', unitPrice: '1.23456789' }), '1.23456789')
  assert.equal(state.formatLedgerAmount({ bizType: 'PRODUCT_INBOUND', amount: '3.703703670000' }), '3.70')
})


const stockApi = request => evalModule(read('api/project/warehouse/stock.ts'), {
  request, ...evalModule(read('api/project/warehouse/index.ts'), { request: {} })
}).ProjectWarehouseStockApi

test('真实库存API到SFC批次入口接受数字小仓ID和长字符串物料ID，并安全统一两个ID', async () => {
  for (const [warehouseId, materialId] of [[3, B], [3, 42], [A, B]]) {
    const raw = Object.freeze({ warehouseId, materialId, materialName: '轴承', currentStock: '100.1234', availableStock: '90.1234' })
    const response = Object.freeze({ list: Object.freeze([raw]), total: 1 }), requests = [], opened = []
    const api = stockApi({ get: async request => { requests.push(request); return response } })
    const { state } = panel(stockPath, api, String(warehouseId), new Set(['project:warehouse:query']))
    state.batchRef.value = { open: row => opened.push(row) }
    assert.equal(await state.getList(), true)
    state.openBatches(state.list.value[0])
    assert.equal(opened.length, 1, '同仓数字ID响应应可经真实API进入批次详情')
    assert.equal(state.batchNotice.value, '')
    assert.equal(opened[0].warehouseId, String(warehouseId)); assert.equal(opened[0].materialId, String(materialId))
    assert.equal(opened[0].currentStock, '100.1234'); assert.equal(opened[0].availableStock, '90.1234')
    assert.equal(state.total.value, 1)
    assert.deepEqual(requests[0], { url: '/project/warehouse/stock-page', params: { warehouseId: String(warehouseId), pageNo: 1, pageSize: 10 }, suppressBusinessError: true })
    assert.equal(raw.warehouseId, warehouseId); assert.equal(raw.materialId, materialId)
  }
})

test('库存API边界拒绝不安全数字或非法仓物料ID，不能用字符串转换掩盖精度丢失', async () => {
  const invalid = [Number.MAX_SAFE_INTEGER + 1, 0, -1, 1.5, NaN, Infinity, null, undefined, '', '0', '01', '9223372036854775808', {}, true]
  for (const field of ['warehouseId', 'materialId']) for (const value of invalid) {
    const api = stockApi({ get: async () => ({ list: [{ warehouseId: 3, materialId: B, [field]: value }], total: 1 }) })
    await assert.rejects(api.getStockPage({ warehouseId: '3', pageNo: 1, pageSize: 10 }), /本仓库存加载失败.*标识/)
  }
  const api = stockApi({ get: async () => ({ list: [{ warehouseId: 3, materialId: Number.MAX_SAFE_INTEGER + 1 }], total: 1 }) })
  const { state, logs } = panel(stockPath, api, '3', new Set(['project:warehouse:query']))
  assert.equal(await state.getList(), false); assert.deepEqual(state.list.value, [])
  assert.match(state.error.value, /本仓库存加载失败/); assert.equal(logs.length, 1)
})


const stockQuantityText = (state, field, value) => {
  const { descriptor } = parse(read(stockPath))
  const expression = [...descriptor.template.content.matchAll(/{{\s*([^}]+)\s*}}/g)]
    .map(match => match[1]).find(text => text.includes(`row.${field}`))
  assert.ok(expression, `库存数量字段 ${field} 应有实际展示表达式`)
  return new Function('row', ...Object.keys(state), `return ${expression}`)({ [field]: value }, ...Object.values(state))
}

test('本仓库存实际展示表达式保留四位数量、长精确字符串和零值', () => {
  const { state } = panel(stockPath)
  for (const field of ['currentStock', 'availableStock']) {
    for (const [value, expected] of [['99999999999999.9999', '99999999999999.9999'], ['1.2345', '1.2345'], ['0.0001', '0.0001'], ['12.3400', '12.34'], ['0.0000', '0'], [0, '0'], [1.2345, '1.2345']]) {
      assert.equal(stockQuantityText(state, field, value), expected, `${field}: ${value}`)
    }
  }
})

test('本仓安全库存仅提交非负整数，保留历史展示和请求边界', async () => {
  const permissions = new Set(['project:material:update'])
  const stock = panel(stockPath, {}, A, permissions)
  const stockTemplate = parse(read(stockPath)).descriptor.template.content
  assert.match(stockTemplate, /label="安全库存"/)
  assert.match(stockTemplate, /v-if="canEditSafetyStock"[^>]*@click="openSafetyStock\(row\)"/)
  assert.equal(stockQuantityText(stock.state, 'safeStock', '99999999999999.9999'), '99999999999999.9999')
  assert.equal(stockQuantityText(stock.state, 'safeStock', null), '未记录')
  const calls = [], pending = defer()
  const materialRequest = { put: request => { calls.push(request); return pending.promise } }
  const form = panel(safeStockPath, {}, A, permissions, materialRequest)
  const { state, events, notices } = form
  const row = { warehouseId: A, materialId: B, materialName: '轴承', materialCode: 'M-02', unit: '', safeStock: '3.0000' }
  const historical = panel(safeStockPath, {}, A, permissions, { put: async request => { calls.push(request); return true } })
  historical.state.open({ ...row, safeStock: '2.3456' })
  assert.equal(historical.state.safeStock.value, '2.3456')
  await historical.state.submitForm()
  assert.match(historical.state.error.value, /安全库存.*整数/)
  state.open(row)
  assert.equal(state.safeStock.value, '3')
  for (const value of ['-1', '1.5', '2.0', '100000000000000', '']) {
    state.safeStock.value = value
    await state.submitForm()
    assert.match(state.error.value, /安全库存/)
  }
  permissions.clear()
  state.safeStock.value = '0'
  await state.submitForm()
  assert.match(state.error.value, /权限/)
  assert.equal(calls.length, 0)
  permissions.add('project:material:update')
  const saving = state.submitForm()
  assert.deepEqual(calls[0], { url: '/project/material/update-safe-stock', data: { id: B, safeStock: '0' }, suppressBusinessError: true })
  form.props.warehouseId = B
  form.effects[0]()
  pending.resolve(true)
  await saving
  assert.deepEqual(events, [])
  assert.deepEqual(notices, [])
  const refusal = panel(safeStockPath, {}, A, permissions, { put: async () => false })
  refusal.state.open(row)
  await refusal.state.submitForm()
  assert.match(refusal.state.error.value, /未确认保存结果/)
  assert.deepEqual(refusal.events, [])
  const success = panel(safeStockPath, {}, A, permissions, { put: async request => { calls.push(request); return true } })
  success.state.open(row)
  success.state.safeStock.value = '99999999999999'
  await success.state.submitForm()
  assert.deepEqual(calls.at(-1).data, { id: B, safeStock: '99999999999999' })
  assert.deepEqual(success.events, [['success', A]])
})

test('普通流水及原仓库存快照保留四位数量与负数方向，不改写服务端事实', () => {
  const { state } = panel(ledgerPath)
  const raw = Object.freeze({ id: A, materialId: B, bizId: '3', bizType: 'MATERIAL_REQUISITION', changeQty: '-0.0001', beforeQty: '99999999999999.9999', afterQty: '99999999999999.9998', totalBeforeQty: '99999999999999.9999', totalAfterQty: '99999999999999.9998', totalBeforeAvailableQty: '9.8765', totalAfterAvailableQty: '9.8764', unitPrice: '1.23456789', amount: '-0.005000000000', quantityScope: 'warehouse' })
  const row = state.toStockLedgerRow(raw)
  assert.equal(state.formatDecimal(row.changeQty), '-0.0001')
  assert.equal(state.getDirection(row.changeQty).key, 'out')
  assert.equal(state.formatDecimal(row.beforeQty), '99999999999999.9999')
  assert.equal(state.formatDecimal(row.afterQty), '99999999999999.9998')
  assert.equal(state.totalQty(row, 'beforeQty'), '99999999999999.9999')
  assert.equal(state.totalQty(row, 'afterQty'), '99999999999999.9998')
  assert.equal(state.totalQty(row, 'beforeAvailableQty'), '9.8765')
  assert.equal(state.totalQty(row, 'afterAvailableQty'), '9.8764')
  assert.equal(state.totalQty({ quantityScope: 'material', afterQty: '1.2345' }, 'afterQty'), '1.2345')
  assert.equal(state.totalQty({ quantityScope: 'warehouse', afterQty: '1.2345' }, 'afterQty'), '未记录')
  for (const value of [0, '0.0000', '-0.0000']) assert.equal(state.formatDecimal(value), '0')
  assert.equal(state.formatLedgerAmount(row), '-0.01')
  assert.equal(row.amount, raw.amount)
  assert.equal(row.changeQty, raw.changeQty)
})

test('非初始化流水按真实八位单价和最终HALF_UP两位金额展示，支持零与负数', () => {
  const { state } = panel(ledgerPath)
  for (const bizType of ['PRODUCT_INBOUND', 'PROJECT_PURCHASE_INBOUND', 'MATERIAL_REQUISITION']) {
    for (const [unitPrice, expected] of [['1.23456789', '1.23456789'], ['9999999999999999.12345678', '9999999999999999.12345678'], ['0', '0.00000000'], [0, '0.00000000'], ['-1.23456789', '-1.23456789']]) {
      assert.equal(state.formatLedgerUnitPrice({ bizType, unitPrice }), expected)
    }
    for (const [amount, expected] of [['3.703703670000', '3.70'], ['0.004999999999', '0.00'], ['0.005000000000', '0.01'], ['-0.005000000000', '-0.01'], ['-0.004999999999', '0.00'], ['999999999999999999999999999999.995000000000', '1000000000000000000000000000000.00'], ['0', '0.00'], [0, '0.00']]) {
      const row = Object.freeze({ bizType, amount, changeQty: '3', unitPrice: '1.23456789' })
      assert.equal(state.formatLedgerAmount(row), expected)
      assert.equal(row.amount, amount)
    }
  }
})

test('库存与流水缺失值和异常值显性展示，不显示为零或抛出未处理异常', () => {
  const stock = panel(stockPath), ledger = panel(ledgerPath)
  for (const value of [null, undefined, '', '   ']) {
    assert.equal(stockQuantityText(stock.state, 'currentStock', value), '未记录')
    assert.equal(stockQuantityText(stock.state, 'availableStock', value), '未记录')
    assert.equal(ledger.state.formatDecimal(value), '未记录')
    assert.equal(ledger.state.formatLedgerUnitPrice({ bizType: 'PRODUCT_INBOUND', unitPrice: value }), '未记录')
    assert.equal(ledger.state.formatLedgerAmount({ bizType: 'PRODUCT_INBOUND', amount: value }), '未记录')
  }
  assert.equal(stockQuantityText(stock.state, 'currentStock', '1.23456'), '数量异常')
  assert.equal(ledger.state.formatDecimal('1.23456'), '数量异常')
  assert.equal(ledger.state.formatLedgerUnitPrice({ bizType: 'PRODUCT_INBOUND', unitPrice: '1.234567891' }), '单价异常')
  assert.equal(ledger.state.formatLedgerAmount({ bizType: 'PRODUCT_INBOUND', amount: 'not-a-decimal' }), '金额异常')
  assert.equal(stock.logs.length, 1)
  assert.match(stock.logs[0][0], /本仓库存数量展示失败.*数量格式异常/)
  assert.equal(ledger.logs.length, 3)
  assert.ok(ledger.logs.every(([message]) => /库存流水.*展示失败.*格式异常/.test(message)))
})

test('PH2-033修订1合法JSON小Number经真实流水映射后正常显示8位价格和2位金额', async () => {
  const cases = [
    { unitPrice: 1e-8, amount: 1e-12, price: '0.00000001', plainAmount: '0.000000000001', amountText: '0.00' },
    { unitPrice: -1e-8, amount: -1e-12, price: '-0.00000001', plainAmount: '-0.000000000001', amountText: '0.00' },
    { unitPrice: 1.23e-6, amount: 5e-3, price: '0.00000123', plainAmount: '0.005', amountText: '0.01' },
    { unitPrice: 0, amount: -0, price: '0.00000000', plainAmount: '0', amountText: '0.00' }
  ]
  for (const testCase of cases) {
    const raw = Object.freeze({ id: A, materialId: B, bizId: '3', bizType: 'MATERIAL_REQUISITION', changeQty: -0.0001, beforeQty: 1, afterQty: 0.9999, unitPrice: testCase.unitPrice, amount: testCase.amount })
    const view = panel(ledgerPath, { getStockLedgerPage: async () => ({ list: [raw], total: 1 }) })
    await view.state.getList()
    const row = view.state.list.value[0]
    assert.equal(view.state.formatLedgerUnitPrice(row), testCase.price)
    assert.equal(view.state.formatLedgerAmount(row), testCase.amountText)
    assert.equal(view.state.formatLedgerUnitPrice(raw), testCase.price, '直接数值展示沿同一归一化路径')
    assert.equal(view.state.formatLedgerAmount(raw), testCase.amountText)
    assert.equal(row.amount, testCase.plainAmount)
    assert.doesNotMatch(row.unitPrice, /e/i)
    assert.equal(view.state.formatDecimal(row.changeQty), '-0.0001')
    assert.equal(view.logs.length, 0)
  }
  const { state } = panel(ledgerPath)
  const initialized = state.toStockLedgerRow({ id: A, materialId: B, bizId: '3', bizType: 'STOCK_INITIALIZATION', changeQty: 0.0001, beforeQty: 0, afterQty: 0.0001, unitPrice: 1e-8, amount: 1e-12 })
  assert.equal(state.formatLedgerUnitPrice(initialized), '0.00000001')
  assert.equal(state.formatLedgerAmount(initialized), '0.00')
})

test('PH2-033修订1精确字符串不经浮点转换且非法数值和超精度仍显性拒绝', () => {
  const { state, logs } = panel(ledgerPath)
  const precise = { id: A, materialId: B, bizId: '3', bizType: 'PRODUCT_INBOUND', changeQty: '0.0001', beforeQty: '0', afterQty: '0.0001', unitPrice: '9999999999999999.12345678', amount: '999999999999999999999999999999.995000000000' }
  const row = state.toStockLedgerRow(precise)
  assert.equal(row.unitPrice, precise.unitPrice); assert.equal(row.amount, precise.amount)
  assert.equal(state.formatLedgerUnitPrice(row), precise.unitPrice)
  assert.equal(state.formatLedgerAmount(row), '1000000000000000000000000000000.00')
  for (const value of [NaN, Infinity, -Infinity]) {
    assert.throws(() => state.toStockLedgerRow({ ...precise, unitPrice: value }), /缺少有效的数量或金额/)
    assert.equal(state.formatLedgerUnitPrice({ ...precise, unitPrice: value }), '单价异常')
  }
  assert.equal(state.formatLedgerUnitPrice({ ...precise, unitPrice: 1e-9 }), '单价异常')
  assert.equal(state.formatLedgerAmount({ ...precise, amount: 1e-13 }), '金额异常')
  assert.equal(state.formatLedgerUnitPrice({ ...precise, unitPrice: '1e-8' }), '单价异常', '精确字符串合同不因Number兼容而放宽')
  assert.equal(logs.length, 6)
})
