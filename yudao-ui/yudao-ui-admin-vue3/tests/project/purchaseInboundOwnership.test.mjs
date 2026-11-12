import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import * as vue from 'vue'
import * as quantity from '../../src/views/project/productOutbound/quantity.mjs'

const root = new URL('../../src/', import.meta.url)
const longId = '9223372036854775807'
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const flush = async () => { await vue.nextTick(); await Promise.resolve(); await vue.nextTick() }
function loadTs(path, deps) {
  const source = readFileSync(new URL(path, root), 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: false } }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)(id => { if (!(id in deps)) throw new Error(`Unexpected import: ${id}`); return deps[id] }, module, module.exports)
  return module.exports
}
function component(name, props, deps) {
  const source = readFileSync(new URL(`views/project/material/inbound/${name}.vue`, root), 'utf8')
  const { descriptor } = parse(source)
  const script = compileScript(descriptor, { id: name })
  const template = compileTemplate({ source: descriptor.template.content, filename: name, id: name, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: false } }).outputText
  const module = { exports: {} }
  const scope = vue.effectScope()
  new Function('require', 'module', 'exports', 'ref', 'reactive', 'computed', 'watch', 'useMessage', code)(id => { if (id === 'vue') return vue; if (!(id in deps)) throw new Error(`Unexpected import: ${id}`); return deps[id] }, module, module.exports, vue.ref, vue.reactive, vue.computed, vue.watch, () => ({ success() {}, warning() {} }))
  const state = scope.run(() => module.exports.default.setup(props, { expose() {}, emit() {} }))
  return { state, template, stop: () => scope.stop() }
}
function apiHarness() {
  const calls = []
  const request = { get: async input => { calls.push(input); return request.result }, post: async input => { calls.push(input); return request.result }, put: async input => { calls.push(input); return true }, result: undefined }
  const warehouse = loadTs('api/project/warehouse/index.ts', { '@/config/axios': { default: request } })
  const api = loadTs('api/project/purchaseInbound/index.ts', { '@/config/axios': { default: request }, '@/api/project/warehouse': warehouse }).PurchaseInboundApi
  return { api, calls, request, warehouse }
}
function selector(t, input = {}) {
  const props = vue.reactive({ modelValue: '', ownerType: 'COMPANY', active: true, ...input })
  const calls = []
  const purchase = { companySourcePage: async params => { calls.push(['company', params]); return { list: [{ id: longId, planNo: '公司采购001' }], total: 1 } } }
  const plan = { getPlanPage: async params => { calls.push(['page', params]); return { list: [{ id: '11', planNo: '项目采购001', status: 'approved', planType: 'purchase' }], total: 1 } }, getPlan: async id => { calls.push(['get', id]); return { id, planNo: '原项目采购', status: 'approved', planType: 'purchase' } } }
  const { warehouse } = apiHarness()
  const h = component('PurchasePlanSelect', props, { '@/api/project/planApproval': { ProjectPlanApprovalApi: plan }, '@/api/project/purchaseInbound': { PurchaseInboundApi: purchase }, '@/api/project/warehouse': warehouse })
  t.after(h.stop)
  return { ...h, props, calls, purchase, plan }
}
function formHarness(t) {
  const calls = []
  const api = { planProjects: async (_id, ownerType) => ownerType === 'COMPANY' ? [{ ownerType, projectName: '公司采购' }] : [{ id: '11', ownerType: 'PROJECT', projectName: 'A项目' }], planItems: async (...args) => { calls.push(args); return [{ id: '101', ownerType: args[2], materialName: '钢材', qty: '3', receivedQty: '0', remainingQty: '3' }] }, create: async data => { calls.push({ create: data }); return '123' } }
  const h = component('PurchaseInboundForm', {}, { '@/api/project/purchaseInbound': { PurchaseInboundApi: api }, '@/api/project/warehouse': { ProjectWarehouseApi: { getWarehouseSimpleList: async () => [{ id: '201', name: '物料库', status: 0 }] } }, './PurchasePlanSelect.vue': {}, '@/utils/numberDisplay': { formatDecimalDisplay: String }, '@/utils/dateDisplay': { formatDisplayDate: () => '2026-10-08' }, '@/views/project/productOutbound/quantity.mjs': quantity })
  t.after(h.stop)
  return { ...h, calls }
}
async function prepareForm(h, ownerType) {
  const s = h.state
  await s.open({ warehouseId: '201' })
  s.sourceOwnerType.value = ownerType; s.changeSourceType()
  s.form.planApprovalId = '1'; await s.loadProjects()
  s.selectedOwner.value = ownerType === 'COMPANY' ? 'COMPANY' : 'PROJECT:11'; await s.changeOwner()
  s.form.inboundNo = 'IN-1'; s.rows.value[0].selected = true
}

test('公司采购合法容量全量保存，显式公司归属且不提交项目和价额', async t => {
  const h = formHarness(t); await prepareForm(h, 'COMPANY'); await h.state.save()
  assert.deepEqual(h.calls[0], ['1', undefined, 'COMPANY'])
  const saved = h.calls.find(call => call.create).create
  assert.equal(saved.ownerType, 'COMPANY'); assert.ok(!('projectId' in saved))
  assert.deepEqual(saved.items, [{ planItemId: '101', qty: '3', warehouseId: '201' }])
})
test('切回项目后查询保存保留明确项目和全量来源行', async t => {
  const h = formHarness(t); await prepareForm(h, 'COMPANY'); await prepareForm(h, 'PROJECT'); await h.state.save()
  const saved = h.calls.find(call => call.create).create
  assert.equal(saved.ownerType, 'PROJECT'); assert.equal(saved.projectId, '11'); assert.equal(saved.warehouseId, '201')
  assert.deepEqual(saved.items, [{ planItemId: '101', qty: '3', warehouseId: '201' }])
})
for (const owner of ['PROJECT', 'COMPANY']) test(`${owner}缺剩余容量显式拒绝保存`, async t => {
  const h = formHarness(t); await prepareForm(h, owner); h.state.rows.value[0].remainingQty = null; await h.state.save()
  assert.ok(!h.calls.some(call => call.create)); assert.match(h.state.error.value, /剩余数量未返回/)
})
test('模板可编译且接入显式模式和已授权标签', t => {
  const h = formHarness(t)
  assert.match(h.template.code, /owner-type|ownerType/); assert.doesNotMatch(h.template.code, /公司入库功能尚未开放/)
})
test('公司选择器仅专用分页并凭已授权详情标签回显长ID', async t => {
  const h = selector(t, { modelValue: longId, selectedSource: { id: longId, planNo: '已授权公司单' } }); await flush()
  assert.deepEqual(h.state.options.value, [{ id: longId, planNo: '已授权公司单' }]); assert.equal(h.calls.length, 0)
  await h.state.search('公司')
  assert.deepEqual(h.calls, [['company', { pageNo: 1, pageSize: 20, planNo: '公司' }]])
})
test('公司缺合法标签不回退公开get且控件不显示raw长ID', async t => {
  const h = selector(t, { modelValue: longId }); await flush()
  assert.equal(h.calls.length, 0); assert.equal(h.state.displayValue.value, ''); assert.match(h.state.error.value, /已选.*加载失败/)
  assert.match(h.template.code, /"model-value":.*displayValue/)
})
test('项目模式保留双类型公开page和已选get路径', async t => {
  const h = selector(t, { ownerType: 'PROJECT', modelValue: '12' }); await flush(); await h.state.search()
  assert.deepEqual(h.calls.map(call => call[0]), ['get', 'page', 'page'])
  assert.deepEqual(h.calls.slice(1).map(call => call[1].planType), ['purchase', '采购'])
})
test('切模式隔离迟到项目搜索和回显', async t => {
  const h = selector(t, { ownerType: 'PROJECT' }); const old = deferred()
  h.plan.getPlanPage = async () => old.promise
  const pending = h.state.search('旧'); h.props.ownerType = 'COMPANY'; await flush()
  h.plan.getPlanPage = async () => ({ list: [{ id: '11', planNo: '项目原路径' }], total: 1 }); await h.state.search('新'); old.resolve({ list: [{ id: '12', planNo: '旧项目' }], total: 90 }); await pending
  assert.deepEqual(h.state.options.value.map(item => item.planNo), ['公司采购001']); assert.equal(h.state.hasMore.value, false)
})
test('关闭重开隔离旧公司请求', async t => {
  const h = selector(t); const old = deferred(); h.purchase.companySourcePage = async () => old.promise
  const pending = h.state.search('旧'); h.props.active = false; await flush(); h.props.active = true; await flush()
  h.purchase.companySourcePage = async () => ({ list: [{ id: '15', planNo: '新公司' }], total: 1 }); await h.state.search('新')
  old.resolve({ list: [{ id: '16', planNo: '旧公司' }], total: 70 }); await pending
  assert.deepEqual(h.state.options.value, [{ id: '15', planNo: '新公司' }])
})
test('搜索与分页迟到响应隔离且分页错误可原页重试', async t => {
  const h = selector(t); const seen = []; const old = deferred(); let fail = true
  h.purchase.companySourcePage = async p => { seen.push(p); if (p.planNo === '旧' && p.pageNo === 2) return old.promise; if (p.pageNo === 2 && fail) throw new Error('network'); return { list: [{ id: String(p.pageNo), planNo: `${p.planNo}-${p.pageNo}` }], total: 41 } }
  await h.state.search('旧'); const pending = h.state.search('旧', true); await h.state.search('新')
  old.resolve({ list: [{ id: '9', planNo: '旧迟到' }], total: 50 }); await pending
  assert.deepEqual(h.state.options.value.map(item => item.planNo), ['新-1'])
  await h.state.search('新', true); assert.match(h.state.error.value, /采购计划加载失败/); fail = false; await h.state.retry()
  assert.equal(seen.at(-1).pageNo, 2); assert.deepEqual(h.state.options.value.map(item => item.planNo), ['新-1', '新-2'])
})
test('公司错误重试不调用公开接口', async t => {
  const h = selector(t); let fail = true
  h.purchase.companySourcePage = async () => { if (fail) throw new Error('denied'); return { list: [], total: 0 } }
  await h.state.search(); assert.match(h.state.error.value, /采购计划加载失败/); fail = false; await h.state.retry()
  assert.equal(h.state.error.value, ''); assert.equal(h.calls.length, 0)
})
test('API公司来源窄响应安全保留Long ID并剔除其他字段', async () => {
  const h = apiHarness(); h.request.result = { list: [{ id: longId, planNo: '公司采购', amount: '9', purchaseItems: [1] }, { id: 2, planNo: '公司采购2' }], total: 2 }
  const result = await h.api.companySourcePage({ pageNo: 1, pageSize: 20, planNo: '公司' })
  assert.deepEqual(result, { list: [{ id: longId, planNo: '公司采购' }, { id: '2', planNo: '公司采购2' }], total: 2 })
  assert.equal(h.calls[0].url, '/project/purchase-inbound/company-source-page')
  h.request.result = { list: [{ id: Number(longId), planNo: '坏ID' }], total: 1 }
  await assert.rejects(() => h.api.companySourcePage({ pageNo: 1, pageSize: 20 }), /采购.*加载失败/)
})
test('API归属请求显式传模式，项目混合响应只取项目组', async () => {
  const h = apiHarness(); h.request.result = [{ id: 11, ownerType: 'PROJECT', projectName: '项目' }, { id: null, ownerType: 'COMPANY', projectName: '公司采购' }]
  assert.deepEqual(await h.api.planProjects('1', 'PROJECT'), [{ id: '11', ownerType: 'PROJECT', projectName: '项目' }])
  assert.equal(h.calls[0].params.ownerType, 'PROJECT')
})
test('API公司容量不传项目且安全数字数量转字符串，缺容量仍保留null', async () => {
  const h = apiHarness(); h.request.result = [{ id: 101, planItemId: 101, materialId: 31, ownerType: 'COMPANY', projectId: null, qty: 3, receivedQty: 0, remainingQty: null }]
  const rows = await h.api.planItems('1', '999', 'COMPANY')
  assert.deepEqual(h.calls[0].params, { planApprovalId: '1', ownerType: 'COMPANY' })
  assert.equal(rows[0].id, '101'); assert.equal(rows[0].qty, '3'); assert.equal(rows[0].receivedQty, '0'); assert.equal(rows[0].remainingQty, null)
  h.request.result[0].qty = 1.5; await assert.rejects(() => h.api.planItems('1', undefined, 'COMPANY'), /采购.*加载失败/)
})
test('API详情规范数字标识且公司空项目保持空，unsafe ID拒绝', async () => {
  const h = apiHarness(); h.request.result = { id: 1, warehouseId: 201, ownerType: 'COMPANY', projectId: null, planApprovalId: 3, planNo: '公司采购', status: 'draft', batchStatus: 'NOT_CONFIRMED', items: [{ id: 21, planItemId: 101, materialId: 31, warehouseId: 201, qty: 3 }] }
  const result = await h.api.get('1')
  assert.equal(result.id, '1'); assert.equal(result.planApprovalId, '3'); assert.equal(result.projectId, null); assert.equal(result.items[0].qty, '3')
  h.request.result.planApprovalId = Number(longId); await assert.rejects(() => h.api.get('1'), /采购.*加载失败/)
})
const saveData = () => ({ id: '3', warehouseId: longId, inboundNo: 'CG-1', ownerType: 'COMPANY', projectId: '999', planApprovalId: '1', inboundDate: '2026-10-28', remark: '入库', totalQty: '3', items: [{ id: '9', planItemId: longId, warehouseId: longId, qty: '3.0000', unitPrice: '9', amount: '27' }] })
test('API保存白名单不发送公司项目或价额且正整值字符串规范化', async () => {
  const h = apiHarness(); h.request.result = 2; assert.equal(await h.api.create(saveData()), '2')
  assert.deepEqual(h.calls[0].data, { id: '3', warehouseId: longId, inboundNo: 'CG-1', ownerType: 'COMPANY', planApprovalId: '1', inboundDate: '2026-10-28', remark: '入库', items: [{ planItemId: longId, warehouseId: longId, qty: '3' }] })
  await h.api.update({ ...saveData(), ownerType: 'PROJECT', projectId: '11' }); assert.equal(h.calls[1].data.projectId, '11')
})
test('API保存拒绝非整数数量、非字符串Long ID和不明确模式', async () => {
  const h = apiHarness()
  for (const mutate of [d => { d.items[0].qty = '1.5' }, d => { d.items[0].qty = '0' }, d => { d.items[0].qty = '100000000000000' }, d => { d.items[0].planItemId = Number(longId) }, d => { delete d.ownerType }]) {
    const data = saveData(); mutate(data); await assert.rejects(async () => h.api.create(data), /采购入库保存失败/)
  }
  assert.equal(h.calls.length, 0)
})
test('API创建结果拒绝不安全number，不能误报保存成功', async () => {
  const h = apiHarness(); h.request.result = Number(longId)
  await assert.rejects(() => h.api.create(saveData()), /采购入库保存失败/)
})





for (const failure of ['network', 'not-approved']) test(`项目已选标签${failure}失败时不把原始ID绑定给控件，重试仍走原get`, async t => {
  const h = selector(t, { ownerType: 'PROJECT' }); let valid = false; const seen = []
  h.plan.getPlan = async id => { seen.push(id); if (!valid && failure === 'network') throw new Error('Network Error'); return { id, planNo: '项目授权标签', status: valid ? 'approved' : 'draft', planType: 'purchase' } }
  h.props.modelValue = longId; await flush()
  assert.equal(h.state.displayValue.value, ''); assert.equal(h.props.modelValue, longId)
  assert.deepEqual(h.state.options.value, []); assert.match(h.state.error.value, /已选.*加载失败/)
  assert.match(h.template.code, /"model-value":.*displayValue/)
  valid = true; await h.state.retry(); await flush()
  assert.deepEqual(seen, [longId, longId]); assert.deepEqual(h.state.options.value, [{ id: longId, planNo: '项目授权标签' }])
  assert.equal(h.state.error.value, ''); assert.equal(h.state.displayValue.value, longId)
  assert.equal(h.calls.length, 0, '已选标签重试不能改为来源分页或公司查询')
})

const recordedDetail = () => ({
  id: '1', warehouseId: '201', ownerType: 'COMPANY', projectId: null,
  planApprovalId: '3', planNo: '公司采购', status: 'confirmed', batchStatus: 'RECORDED',
  items: [{ id: '21', planItemId: '101', materialId: '31', warehouseId: '201', qty: '3',
    unitPrice: 7.5, amount: 22.5, specModel: '当前规格', batchSpecModel: '确认规格',
    batchId: longId, originalUnitPrice: '1.23456789', effectiveUnitPrice: '0', priceVersion: 0 }]
})

test('API详情真实批次长ID、8位原价、有效零价与版本0原样保留且仅原get', async () => {
  const h = apiHarness(); h.request.result = recordedDetail()
  const result = await h.api.get(longId)
  assert.equal(result.batchStatus, 'RECORDED')
  assert.deepEqual(result.items[0], h.request.result.items[0])
  assert.equal(result.items[0].batchId, longId)
  assert.equal(result.items[0].originalUnitPrice, '1.23456789')
  assert.equal(result.items[0].effectiveUnitPrice, '0')
  assert.equal(result.items[0].priceVersion, 0)
  assert.equal(result.items[0].unitPrice, 7.5); assert.equal(result.items[0].amount, 22.5)
  assert.deepEqual(h.calls, [{ url: '/project/purchase-inbound/get', params: { id: longId } }])
})

test('API详情16位整数8位小数的批次价格不经Number且最大安全版本保留', async () => {
  const h = apiHarness(); h.request.result = recordedDetail()
  Object.assign(h.request.result.items[0], { originalUnitPrice: '9999999999999999.12345678', effectiveUnitPrice: '0.00000000', priceVersion: Number.MAX_SAFE_INTEGER })
  const item = (await h.api.get('1')).items[0]
  assert.equal(item.originalUnitPrice, '9999999999999999.12345678')
  assert.equal(item.effectiveUnitPrice, '0.00000000')
  assert.equal(item.priceVersion, Number.MAX_SAFE_INTEGER)
})

for (const omitted of [false, true]) test('API详情已记录批次接受空规格：' + (omitted ? '省略' : 'null'), async () => {
  const h = apiHarness(); h.request.result = recordedDetail()
  for (const field of ['specModel', 'batchSpecModel']) {
    if (omitted) delete h.request.result.items[0][field]
    else h.request.result.items[0][field] = null
  }
  const item = (await h.api.get('1')).items[0]
  for (const field of ['specModel', 'batchSpecModel']) {
    assert.equal(item[field], omitted ? undefined : null)
    assert.equal(Object.hasOwn(item, field), !omitted)
  }
  assert.equal(item.batchId, longId); assert.equal(item.priceVersion, 0)
})

for (const batchStatus of ['NOT_CONFIRMED', 'NO_BATCH_RECORD']) {
  for (const omitted of [false, true]) test('API详情' + batchStatus + '接受无批次字段' + (omitted ? '省略' : 'null') + '且不复制原行价格', async () => {
    const h = apiHarness(); h.request.result = recordedDetail()
    h.request.result.batchStatus = batchStatus
    h.request.result.status = batchStatus === 'NOT_CONFIRMED' ? 'draft' : 'reversed'
    const fields = ['batchId', 'batchSpecModel', 'originalUnitPrice', 'effectiveUnitPrice', 'priceVersion']
    for (const field of fields) {
      if (omitted) delete h.request.result.items[0][field]
      else h.request.result.items[0][field] = null
    }
    const result = await h.api.get('1')
    assert.equal(result.batchStatus, batchStatus)
    assert.equal(result.items[0].specModel, '当前规格')
    assert.equal(result.items[0].unitPrice, 7.5)
    for (const field of fields) {
      assert.equal(result.items[0][field], omitted ? undefined : null)
      assert.equal(Object.hasOwn(result.items[0], field), !omitted)
    }
    assert.deepEqual(h.calls, [{ url: '/project/purchase-inbound/get', params: { id: '1' } }])
  })
}

for (const [label, value] of [['缺失', undefined], ['null', null], ['空串', ''], ['未知', 'UNKNOWN'], ['错误类型', 0]]) test('API详情拒绝' + label + '批次状态', async () => {
  const h = apiHarness(); h.request.result = recordedDetail()
  if (value === undefined) delete h.request.result.batchStatus
  else h.request.result.batchStatus = value
  await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*批次状态/)
  assert.deepEqual(h.calls, [{ url: '/project/purchase-inbound/get', params: { id: '1' } }])
})

for (const field of ['specModel', 'batchSpecModel']) test('API详情拒绝非字符串' + field, async () => {
  const h = apiHarness(); h.request.result = recordedDetail(); h.request.result.items[0][field] = 12
  await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*规格/)
})

for (const field of ['batchId', 'originalUnitPrice', 'effectiveUnitPrice', 'priceVersion']) {
  for (const omitted of [false, true]) test('API详情RECORDED拒绝' + field + (omitted ? '缺失' : 'null'), async () => {
    const h = apiHarness(); h.request.result = recordedDetail()
    if (omitted) delete h.request.result.items[0][field]
    else h.request.result.items[0][field] = null
    await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*批次/)
  })
}

for (const [label, batchId] of [['安全数字', 1], ['不安全数字', Number(longId)], ['零', '0'], ['负数', '-1'], ['超Long', '9223372036854775808']]) test('API详情拒绝' + label + '批次ID', async () => {
  const h = apiHarness(); h.request.result = recordedDetail(); h.request.result.items[0].batchId = batchId
  await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*批次标识/)
})

for (const field of ['originalUnitPrice', 'effectiveUnitPrice']) {
  for (const [label, price] of [['数字', 0], ['负数', '-1'], ['科学计数', '1e2'], ['17位整数', '10000000000000000'], ['9位小数', '1.123456789'], ['空串', ''], ['前后空格', ' 1 ']]) test('API详情拒绝' + field + label, async () => {
    const h = apiHarness(); h.request.result = recordedDetail(); h.request.result.items[0][field] = price
    await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*批次价格/)
  })
}

for (const [label, version] of [['负数', -1], ['小数', 0.5], ['字符串', '0'], ['不安全整数', Number.MAX_SAFE_INTEGER + 1]]) test('API详情拒绝' + label + '价格版本', async () => {
  const h = apiHarness(); h.request.result = recordedDetail(); h.request.result.items[0].priceVersion = version
  await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*价格版本/)
})

for (const batchStatus of ['NOT_CONFIRMED', 'NO_BATCH_RECORD']) {
  for (const [field, value] of [['batchId', longId], ['batchSpecModel', '确认规格'], ['originalUnitPrice', '1.23456789'], ['effectiveUnitPrice', '0'], ['priceVersion', 0]]) test('API详情' + batchStatus + '拒绝伪造' + field, async () => {
    const h = apiHarness(); h.request.result = recordedDetail(); h.request.result.batchStatus = batchStatus
    h.request.result.status = batchStatus === 'NOT_CONFIRMED' ? 'draft' : 'confirmed'
    for (const key of ['batchId', 'batchSpecModel', 'originalUnitPrice', 'effectiveUnitPrice', 'priceVersion']) delete h.request.result.items[0][key]
    h.request.result.items[0][field] = value
    await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*批次/)
  })
}

test('API创建更新均忽略全部新增详情只读字段且原保存白名单不变', async () => {
  const h = apiHarness(); h.request.result = '2'
  const data = { ...saveData(), batchStatus: 'RECORDED' }
  Object.assign(data.items[0], { specModel: '当前规格', batchSpecModel: '确认规格', batchId: longId, originalUnitPrice: '1.23456789', effectiveUnitPrice: '0', priceVersion: 0 })
  await h.api.create(data); await h.api.update(data)
  const expected = { id: '3', warehouseId: longId, inboundNo: 'CG-1', ownerType: 'COMPANY', planApprovalId: '1', inboundDate: '2026-10-28', remark: '入库', items: [{ planItemId: longId, warehouseId: longId, qty: '3' }] }
  assert.deepEqual(h.calls, [
    { url: '/project/purchase-inbound/create', data: expected },
    { url: '/project/purchase-inbound/update', data: expected }
  ])
})

for (const status of ['draft', 'confirmed', 'reversed']) {
  for (const batchStatus of ['NOT_CONFIRMED', 'RECORDED', 'NO_BATCH_RECORD']) test('API详情状态组合' + status + '/' + batchStatus, async () => {
    const h = apiHarness(); h.request.result = recordedDetail()
    Object.assign(h.request.result, { status, batchStatus })
    if (batchStatus !== 'RECORDED') {
      for (const field of ['batchId', 'batchSpecModel', 'originalUnitPrice', 'effectiveUnitPrice', 'priceVersion']) delete h.request.result.items[0][field]
    }
    if ((status === 'draft') === (batchStatus === 'NOT_CONFIRMED')) {
      const result = await h.api.get('1')
      assert.equal(result.status, status); assert.equal(result.batchStatus, batchStatus)
    } else {
      await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*状态/)
    }
    assert.deepEqual(h.calls, [{ url: '/project/purchase-inbound/get', params: { id: '1' } }])
  })
}
for (const status of [undefined, null, 'UNKNOWN']) test('API详情拒绝缺失或未知原单状态：' + status, async () => {
  const h = apiHarness(); h.request.result = recordedDetail()
  if (status === undefined) delete h.request.result.status
  else h.request.result.status = status
  await assert.rejects(() => h.api.get('1'), /采购入库详情加载失败：.*状态/)
})
