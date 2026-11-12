import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import * as rules from '../../src/views/project/materialRequisition/materialRequisitionRules.mjs'

const root = new URL('../../src/', import.meta.url)
const read = file => readFileSync(new URL(file, root), 'utf8')
const warehouseA = '9223372036854775806'
const warehouseB = '9223372036854775805'
const materialId = '9223372036854775804'
const warehouses = [{ id: warehouseA, name: '物料库', code: 'WH-01', status: 0 }, { id: warehouseB, name: '备料库', code: 'WH-02', status: 0 }]
const stock = (warehouseId, value = '8.2500', material = materialId) => ({ warehouseId, materialId: material, availableStock: value, currentStock: value, unit: '件' })
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const flush = async () => { await Promise.resolve(); await Promise.resolve(); await vue.nextTick() }

function form({ getWarehouses = async () => warehouses, getStock = async (id, material) => stock(id, '8.2500', material), getDetail = async () => ({}), api = {} } = {}) {
  const { descriptor } = parse(read('views/project/materialRequisition/MaterialRequisitionForm.vue'))
  const script = compileScript(descriptor, { id: 'requisition-warehouse' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'MaterialRequisitionForm.vue', id: 'requisition-warehouse', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const warnings = [], errors = [], successes = [], events = []
  const bindings = {
    ...vue, ...rules, _defineComponent: vue.defineComponent,
    useMessage: () => ({ warning: text => warnings.push(text), success: text => successes.push(text), confirm: async () => undefined }),
    useUserStore: () => ({ getUser: { id: '11', deptId: '12' } }),
    ProjectWarehouseApi: { getWarehouseSimpleList: getWarehouses },
    ProjectWarehouseStockApi: { getStock },
    ProjectMaterialRequisitionApi: { getRequisition: getDetail, ...api },
    ApplicantDeptFields: {}, MaterialSelect: {},
    confirmProjectAction: async confirm => { await confirm(); return true },
    console: { error: (...args) => errors.push(args) }
  }
  const source = script.content.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
  const module = { exports: {} }
  const entries = Object.entries(bindings).filter(([key]) => key !== 'default' && /^[A-Za-z_$][\w$]*$/.test(key))
  new Function('module', 'exports', ...entries.map(([key]) => key), code)(module, module.exports, ...entries.map(([, value]) => value))
  const state = module.exports.default.setup({}, { expose() {}, emit: (...args) => events.push(args) })
  state.formRef.value = { clearValidate() {}, resetFields() {}, validate: async () => true }
  return { state, warnings, errors, successes, events }
}
const fill = state => {
  Object.assign(state.formData, { requisitionNo: 'LL-01', ownerType: 'PROJECT', projectId: '21', reason: '生产领用' })
  Object.assign(state.formData.items[0], { materialId, qty: '2.5000', unitPrice: '3.20', remark: '  领用  ' })
}
const detail = () => ({ id: '501', requisitionNo: 'LL-01', ownerType: 'PROJECT', projectId: '21', applicantUserId: '11', applicantDeptId: '12', items: [
  { id: '601', warehouseId: warehouseA, warehouseName: '物料库', materialId, qty: '1.0000', unitPrice: '3.20' },
  { id: '602', warehouseId: warehouseB, warehouseName: '备料库', materialId, qty: '2.0000', unitPrice: '3.20' }
] })

test('PH2-030 领料两层白名单保留长仓库标识，同物料不同仓不合并', async () => {
  const pure = rules.buildRequisitionItemPayloads(detail().items)
  assert.deepEqual(pure.map(row => row.warehouseId), [warehouseA, warehouseB])
  const calls = []
  const { state } = form({ api: { createRequisition: async data => { calls.push(data); return '501' } } })
  await state.open('create'); fill(state)
  state.formData.items[0].warehouseId = warehouseA
  state.addItem()
  Object.assign(state.formData.items[1], { warehouseId: warehouseB, materialId, qty: '1.0000', unitPrice: '', remark: '', warehouseName: '不得透传', availableStock: '888' })
  await state.submitForm()
  assert.deepEqual(calls[0].items, [
    { materialId, warehouseId: warehouseA, qty: '2.5000', remark: '领用' },
    { materialId, warehouseId: warehouseB, qty: '1.0000', remark: undefined }
  ])
})

test('PH2-030 草稿缺仓不默认首仓，不调用保存；新行也必须独立选仓', async () => {
  let saved = 0
  const { state, warnings } = form({ api: { createRequisition: async () => { saved++; return '1' } } })
  await state.open('create'); fill(state)
  assert.equal(state.formData.items[0].warehouseId, '')
  await state.submitForm(); assert.equal(saved, 0); assert.match(warnings.at(-1), /第 1 条.*仓库/)
  state.formData.items[0].warehouseId = warehouseA; state.addItem()
  Object.assign(state.formData.items[1], { materialId, qty: '1' })
  await state.submitForm(); assert.equal(saved, 0); assert.match(warnings.at(-1), /第 2 条.*仓库/)
})

test('PH2-030 编辑回填每行原仓库与名称，分别查库存并保留到更新请求', async () => {
  const stocks = [], updates = []
  const { state } = form({ getDetail: async () => detail(), getStock: async (...args) => { stocks.push(args); return stock(...args.slice(0, 1)) }, api: { updateRequisition: async data => { updates.push(data); return true } } })
  await state.open('update', '501'); await flush()
  assert.deepEqual(state.formData.items.map(row => [row.warehouseId, row.warehouseName]), [[warehouseA, '物料库'], [warehouseB, '备料库']])
  assert.deepEqual(stocks, [[warehouseA, materialId], [warehouseB, materialId]])
  await state.submitForm()
  assert.deepEqual(updates[0].items.map(row => [row.id, row.warehouseId]), [['601', warehouseA], ['602', warehouseB]])
})

test('PH2-030 清空仓库后的空值归一化，不调用保存并显示中文必选提示', async () => {
  let saves = 0
  const { state, warnings } = form({ api: { createRequisition: async () => { saves++; return '501' } } })
  await state.open('create'); fill(state)
  const row = state.formData.items[0]
  row.warehouseId = warehouseA; await state.onWarehouseSelection(row)
  row.warehouseId = undefined; await state.onWarehouseSelection(row)
  assert.equal(row.warehouseId, '')
  assert.equal(row.availableStock, undefined)
  await state.submitForm()
  assert.equal(saves, 0); assert.match(warnings.at(-1), /第 1 条.*请选择仓库/)
  assert.equal(state.submitErrorMessage.value, '')
})

test('PH2-030 仓库变化立即清旧库存，晚返回的旧仓请求不能覆盖当前仓', async () => {
  const first = deferred(), second = deferred()
  const { state } = form({ getStock: id => id === warehouseA ? first.promise : second.promise })
  await state.open('create'); fill(state)
  const row = state.formData.items[0]
  row.warehouseId = warehouseA; const a = state.onWarehouseSelection(row)
  row.availableStock = '99'; row.warehouseId = warehouseB; const b = state.onWarehouseSelection(row)
  assert.equal(row.availableStock, undefined); assert.equal(row.stockLoading, true)
  second.resolve(stock(warehouseB, '7')); await b
  first.resolve(stock(warehouseA, '100')); await a
  assert.equal(row.availableStock, '7'); assert.equal(row.stockLoading, false); assert.equal(row.stockError, '')
})

test('PH2-030 物料变化重新查询当前仓，旧物料失败不覆盖新物料库存', async () => {
  const old = deferred(), calls = []
  const { state } = form({ getStock: (id, material) => { calls.push([id, material]); return material === materialId ? old.promise : Promise.resolve(stock(id, '4', material)) } })
  await state.open('create'); fill(state)
  const row = state.formData.items[0]; row.warehouseId = warehouseA
  const pending = state.onWarehouseSelection(row)
  row.materialId = '101'; state.onMaterialSelection(row); await flush()
  old.reject(new Error('old request failed')); await pending
  assert.deepEqual(calls, [[warehouseA, materialId], [warehouseA, '101']])
  assert.equal(row.availableStock, '4'); assert.equal(row.stockError, '')
})

test('PH2-030 库存失败显示中文节点并可重试；合法无余额显示0，缺失响应不能冒充0', async () => {
  let count = 0
  const { state } = form({ getStock: async id => { count++; if (count === 1) throw new Error('java.sql failure'); if (count === 2) return stock(id, 0); return {} } })
  await state.open('create'); fill(state)
  const row = state.formData.items[0]; row.warehouseId = warehouseA; row.availableStock = '88'
  await state.onWarehouseSelection(row)
  assert.equal(row.availableStock, undefined); assert.match(row.stockError, /领料.*库存.*失败/); assert.doesNotMatch(row.stockError, /java/)
  await state.loadItemStock(row); assert.equal(row.availableStock, 0); assert.equal(row.stockError, '')
  await state.loadItemStock(row); assert.equal(row.availableStock, undefined); assert.match(row.stockError, /失败/)
})

test('PH2-030 删除行或关闭重开后，旧行库存响应不再写回', async () => {
  const pending = deferred()
  const { state } = form({ getStock: () => pending.promise })
  await state.open('create'); fill(state); state.addItem()
  const row = state.formData.items[0]; row.warehouseId = warehouseA
  const request = state.onWarehouseSelection(row); state.removeItem(0)
  state.dialogVisible.value = false; await state.open('create')
  pending.resolve(stock(warehouseA, '19')); await request
  assert.equal(row.availableStock, undefined); assert.equal(state.formData.items[0].warehouseId, '')
  assert.equal(state.formData.items[0].availableStock, undefined)
})

test('PH2-030 仓库选项失败不静默，重试保留表单输入；失效仓不能保存', async () => {
  let loads = 0, saves = 0
  const { state, warnings } = form({ getWarehouses: async () => { if (++loads === 1) throw new Error('Network Error'); return warehouses }, api: { createRequisition: async () => { saves++; return '1' } } })
  await state.open('create'); fill(state); state.formData.items[0].warehouseId = warehouseA
  assert.match(state.warehouseError.value, /领料.*仓库.*失败/)
  await state.submitForm(); assert.equal(saves, 0)
  await state.loadWarehouses(); assert.equal(state.warehouseError.value, ''); assert.equal(state.formData.reason, '生产领用')
  state.formData.items[0].warehouseId = '101'
  await state.submitForm(); assert.equal(saves, 0); assert.match(warnings.at(-1), /仓库.*不可用|选择.*仓库/)
})

test('PH2-030 旧表单仓库选项晚返回不能覆盖新表单选项', async () => {
  const first = deferred(); let count = 0
  const { state } = form({ getWarehouses: () => ++count === 1 ? first.promise : Promise.resolve([warehouses[1]]) })
  const previous = state.open('create'); await flush()
  state.dialogVisible.value = false; await state.open('create')
  first.resolve([warehouses[0]]); await previous
  assert.deepEqual(state.warehouseOptions.value.map(row => row.id), [warehouseB])
})

test('PH2-030 模板编译通过，仓库选择可搜索且详情显示名称，接口逐行携带仓库', () => {
  for (const file of ['MaterialRequisitionForm.vue', 'index.vue']) {
    const { descriptor } = parse(read(`views/project/materialRequisition/${file}`))
    const script = compileScript(descriptor, { id: file })
    const result = compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings } })
    assert.deepEqual(result.errors, [])
  }
  const source = read('views/project/materialRequisition/MaterialRequisitionForm.vue')
  assert.match(source, /v-model="item.warehouseId"[\s\S]*?filterable/)
  assert.match(source, /@click="loadItemStock\(item\)"/)
  const detailSource = read('views/project/materialRequisition/index.vue')
  assert.match(detailSource, /label="仓库"[\s\S]*?row.warehouseName/)
  const apiSource = read('api/project/materialRequisition/index.ts')
  assert.match(apiSource, /ProjectMaterialRequisitionItemSaveReqVO[\s\S]*?warehouseId: string/)
  assert.match(apiSource, /warehouseName\??: string/)
})


test('PH2-032 新建归属默认空，缺失和未知归属均不发保存请求', async () => {
  const calls = []
  const { state } = form({ api: { createRequisition: async data => { calls.push(data); return '501' } } })
  await state.open('create')
  assert.equal(state.formData.ownerType, '')
  let ownerError
  state.formRules.ownerType[0].validator({}, '', error => { ownerError = error })
  assert.match(ownerError.message, /归属/)
  fill(state); state.formData.items[0].warehouseId = warehouseA
  for (const ownerType of ['', 'UNKNOWN']) {
    state.formData.ownerType = ownerType
    await state.submitForm()
    assert.equal(calls.length, 0)
    assert.match(state.submitErrorMessage.value, /归属/)
  }
})

test('PH2-032 项目归属要求有效项目并保留长ID，公司归属切换清除项目且不发送项目', async () => {
  const calls = []
  const { state } = form({ api: { createRequisition: async data => { calls.push(data); return '501' } } })
  await state.open('create'); fill(state); state.formData.items[0].warehouseId = warehouseA
  for (const projectId of ['', undefined, '0', '9223372036854775808']) {
    state.formData.projectId = projectId
    await state.submitForm()
    assert.equal(calls.length, 0)
    assert.match(state.submitErrorMessage.value, /项目/)
  }
  state.formData.projectId = materialId
  await state.submitForm()
  assert.equal(calls[0].ownerType, 'PROJECT'); assert.equal(calls[0].projectId, materialId)
  await state.open('create'); fill(state); state.formData.items[0].warehouseId = warehouseA
  state.onOwnerTypeChange('COMPANY')
  assert.equal(state.formData.projectId, '')
  let projectError
  state.formRules.projectId[0].validator({}, undefined, error => { projectError = error })
  assert.equal(projectError, undefined, '公司归属条件校验不得继续要求项目')
  state.onOwnerTypeChange('PROJECT')
  state.formRules.projectId[0].validator({}, undefined, error => { projectError = error })
  assert.match(projectError.message, /项目/)
  state.onOwnerTypeChange('COMPANY')
  state.formData.projectId = materialId
  await state.submitForm()
  assert.equal(calls[1].ownerType, 'COMPANY'); assert.equal(Object.hasOwn(calls[1], 'projectId'), false)
})

test('PH2-032 真实表单忽略旧计划及报价，不校验或提交计划单价金额', async () => {
  const calls = []
  const { state } = form({ api: { createRequisition: async data => { calls.push(data); return '501' } } })
  await state.open('create'); fill(state); state.formData.items[0].warehouseId = warehouseA
  state.formData.planApprovalId = '无效旧计划'; state.formData.planApprovalNo = 'PLAN-OLD'
  state.formData.items[0].unitPrice = '无效旧报价'; state.formData.items[0].amount = '9999.99'
  await state.submitForm()
  assert.equal(calls.length, 1)
  assert.equal(Object.hasOwn(calls[0], 'planApprovalId'), false); assert.equal(Object.hasOwn(calls[0], 'planApprovalNo'), false)
  assert.equal(Object.hasOwn(calls[0].items[0], 'unitPrice'), false); assert.equal(Object.hasOwn(calls[0].items[0], 'amount'), false)
  assert.equal(calls[0].items[0].qty, '2.5000')
})

test('PH2-032 编辑只回填归属与原物料仓数量，历史计划报价不进入新请求且不改历史对象', async () => {
  const original = { ...detail(), planApprovalId: '801', planApprovalNo: 'PLAN-OLD', items: detail().items.map(row => ({ ...row, amount: '123.45' })) }
  const snapshot = structuredClone(original), calls = []
  const { state } = form({ getDetail: async () => original, api: { updateRequisition: async data => { calls.push(data); return true } } })
  await state.open('update', '501')
  assert.equal(state.formData.ownerType, 'PROJECT')
  assert.equal(Object.hasOwn(state.formData, 'planApprovalId'), false)
  assert.equal(Object.hasOwn(state.formData.items[0], 'unitPrice'), false)
  await state.submitForm()
  assert.equal(Object.hasOwn(calls[0], 'planApprovalId'), false)
  assert.equal(Object.hasOwn(calls[0].items[0], 'unitPrice'), false)
  assert.deepEqual(original, snapshot)
})

test('PH2-032 旧CHANGE动作不能开启变更表单或发出变更请求', async () => {
  let reads = 0, changes = 0
  const { state, warnings } = form({ getDetail: async () => { reads++; return { ...detail(), approvalStatus: 'confirmed', availableActions: ['CHANGE'] } }, api: { changeRequisition: async () => { changes++; return '2' } } })
  await state.open('change', '501')
  assert.equal(state.dialogVisible.value, false); assert.equal(reads, 0); assert.equal(changes, 0)
  assert.match(warnings.at(-1), /不支持.*变更|另建申请/)
  assert.equal(rules.getRequisitionActions({ availableActions: ['CHANGE'] }).change, false)
})

test('PH2-032 真实表单先占用atomic锁，异步校验期间重复保存只发一次请求', async () => {
  const pending = deferred(), calls = []
  const { state } = form({ api: { createRequisition: async data => { calls.push(data); return '501' } } })
  await state.open('create'); fill(state); state.formData.items[0].warehouseId = warehouseA
  state.formRef.value.validate = () => pending.promise
  const first = state.submitForm(); await state.submitForm()
  assert.equal(state.submitLoading.value, true); assert.equal(calls.length, 0)
  pending.resolve(true); await first
  assert.equal(calls.length, 1); assert.equal(state.submitLoading.value, false)
})

test('PH2-032 表单模板只提供归属项目与数量输入，不提供计划或报价回填入口', () => {
  const { descriptor } = parse(read('views/project/materialRequisition/MaterialRequisitionForm.vue'))
  assert.match(descriptor.template.content, /v-model="formData.ownerType"/)
  assert.match(descriptor.template.content, /@change="onOwnerTypeChange"/)
  assert.match(descriptor.template.content, /v-if="formData.ownerType === 'PROJECT'"/)
  assert.doesNotMatch(descriptor.template.content, /planApproval|unitPrice|amount|onMaterialLoaded|确认变更/)
})
