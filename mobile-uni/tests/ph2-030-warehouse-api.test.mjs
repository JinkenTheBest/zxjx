import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import test from 'node:test'
import ts from 'typescript'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../src')
function loadApi(path, request) {
  const cache = new Map()
  const load = (name) => {
    const file = resolve(root, name)
    assert.ok(existsSync(file), `PH2-030尚未实现：${name}`)
    if (cache.has(file)) return cache.get(file)
    const exports = {}
    cache.set(file, exports)
    const require = (dependency) => dependency === '@/platform/request' ? { request }
      : dependency.startsWith('@/') ? load(dependency.slice(2) + '.ts')
        : (() => { throw new Error(`未提供依赖：${dependency}`) })()
    const code = ts.transpileModule(readFileSync(file, 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
    new Function('exports', 'require', code)(exports, require)
    return exports
  }
  return load(path)
}
const warehouseId = '9007199254740993'
const materialId = '9007199254740994'
const stock = (extra = {}) => ({ warehouseId, warehouseCode: 'WH_A', warehouseName: '物料库', materialId,
  materialName: '钢板', materialCode: 'M-1', specModel: '10mm', unit: '张', currentStock: '12.34560000', availableStock: '0.00000000', ...extra })
const detail = (items) => ({ id: 8, requisitionNo: 'LL-8', projectId: 9, items, availableActions: ['EDIT'] })

test('仓库选项调用真实路径，保持Long字符串及名称；合法空列表保留', async () => {
  const calls = []
  let response = [{ id: warehouseId, code: 'WH_A', name: '物料库', status: 0 }, { id: 7, code: 'WH_B', name: '成品仓', status: 1 }]
  const api = loadApi('api/warehouse.ts', async (options) => { calls.push(options); return response })
  assert.deepEqual(await api.getMaterialWarehouseOptions(), [response[0], { ...response[1], id: '7' }])
  assert.equal(calls[0].url, '/project/warehouse/simple-list')
  assert.match(calls[0].businessNode, /仓库/)
  response = []
  assert.deepEqual(await api.getMaterialWarehouseOptions(), [])
})

test('无效仓库列表、名称、状态和不安全编号拒绝，不伪装空列表', async () => {
  const valid = { id: warehouseId, code: 'WH_A', name: '物料库', status: 0 }
  for (const response of [null, {}, [null], [{ ...valid, id: 9007199254740992 }], [{ ...valid, name: '' }], [{ ...valid, code: '' }], [{ ...valid, status: 9 }]]) {
    const api = loadApi('api/warehouse.ts', async () => response)
    await assert.rejects(api.getMaterialWarehouseOptions(), /仓库.*(格式|无效|完整)/)
  }
})

test('按所选仓与物料查询，数量精度和合法零库存原样返回', async () => {
  const calls = []
  let response = stock()
  const api = loadApi('api/warehouse.ts', async (options) => { calls.push(options); return response })
  assert.deepEqual(await api.getMaterialWarehouseStock(warehouseId, materialId), response)
  assert.deepEqual(calls[0].query, { warehouseId, materialId, requisition: true })
  assert.equal(calls[0].url, '/project/warehouse/stock')
  response = stock({ warehouseId: 7, materialId: 8, currentStock: 0, availableStock: 0 })
  assert.deepEqual(await api.getMaterialWarehouseStock('7', '8'), { ...response, warehouseId: '7', materialId: '8' })
})

test('查询无效编号在发请求前拒绝', async () => {
  let calls = 0
  const api = loadApi('api/warehouse.ts', async () => { calls++; return stock() })
  for (const pair of [['', materialId], ['0', materialId], [warehouseId, 'bad'], [9007199254740992, materialId]]) {
    await assert.rejects(api.getMaterialWarehouseStock(...pair), /仓库.*编号/)
  }
  assert.equal(calls, 0)
})

test('库存畸形、负数或响应仓物不匹配拒绝，不转换成零', async () => {
  for (const response of [null, {}, stock({ warehouseId: '7' }), stock({ materialId: '8' }), stock({ availableStock: null }),
    stock({ currentStock: -1 }), stock({ availableStock: 'NaN' }), stock({ availableStock: Infinity }), stock({ warehouseName: '' })]) {
    const api = loadApi('api/warehouse.ts', async () => response)
    await assert.rejects(api.getMaterialWarehouseStock(warehouseId, materialId), /仓库.*(无效|不匹配|完整|格式)/)
  }
})

test('查询失败保持中文业务节点，技术异常不透传也不返回库存', async () => {
  const api = loadApi('api/warehouse.ts', async () => { throw new Error('仓库库存查询：仓库已停用') })
  await assert.rejects(api.getMaterialWarehouseStock(warehouseId, materialId), /仓库已停用/)
  const broken = loadApi('api/warehouse.ts', async () => { throw new Error('SQL Exception driver secret') })
  await assert.rejects(broken.getMaterialWarehouseStock(warehouseId, materialId), (error) => /仓库/.test(error.message) && !/SQL|secret|Exception/.test(error.message))
})

test('领料创建及编辑保留同行不同仓，不合并明细', async () => {
  const calls = []
  const api = loadApi('api/applications.ts', async (options) => { calls.push(options); return true })
  const data = { requisitionNo: 'LL-1', projectId: '9', items: [{ materialId, warehouseId, qty: '1' }, { materialId, warehouseId: '7', qty: '2' }] }
  await api.createMaterialApplication(data)
  await api.updateMaterialApplication('8', data)
  assert.deepEqual(calls.map((call) => call.url), ['/project/mobile/material-requisition/create', '/project/mobile/material-requisition/update'])
  assert.deepEqual(calls.map((call) => call.data), [data, data])
  assert.deepEqual(calls[1].query, { id: '8' })
})

test('领料详情仓库及物料ID标准化为字符串，保留快照与明细顺序', async () => {
  const items = [{ id: 1, materialId: 8, warehouseId: 7, warehouseCode: 'WH_A', warehouseName: '历史仓名', qty: '2', remark: '保留' },
    { id: '9007199254740995', materialId, warehouseId, warehouseCode: 'WH_B', warehouseName: '物料库', qty: '3' }]
  const api = loadApi('api/applications.ts', async () => detail(items))
  const result = await api.getApplicationDetail('material', '8')
  assert.deepEqual(result.items, [{ ...items[0], id: '1', materialId: '8', warehouseId: '7' }, items[1]])
  assert.equal(result.id, '8')
})

test('无仓旧领料保留缺失，已有非法仓或物料编号明确失败', async () => {
  const old = loadApi('api/applications.ts', async () => detail([{ materialId: 8, qty: '1' }]))
  const result = await old.getApplicationDetail('material', '8')
  assert.equal(result.items[0].warehouseId, undefined)
  assert.equal(result.items[0].materialId, '8')
  for (const item of [{ materialId: 8, warehouseId: 'bad' }, { materialId: 9007199254740992, warehouseId }, { id: 0, materialId: 8, warehouseId }]) {
    const api = loadApi('api/applications.ts', async () => detail([item]))
    await assert.rejects(api.getApplicationDetail('material', '8'), /领料.*编号/)
  }
})

test('非领料详情不按仓库规则改写，保留其他申请行为', async () => {
  const items = [{ id: 1, materialId: 8, qty: '1' }]
  const api = loadApi('api/applications.ts', async () => ({ id: 8, planNo: '计划', projectId: 9, planType: 'expense', purchaseItems: items }))
  const result = await api.getApplicationDetail('plan', '8')
  assert.deepEqual(result.purchaseItems, items)
  assert.equal(result.kind, 'plan')
})

test('仓库错误显示函数保留明确中文原因，拒绝堆栈原文', () => {
  const api = loadApi('api/warehouse.ts', async () => [])
  assert.equal(api.warehouseFailure(new Error('领料仓库读取：暂无权限'), '领料仓库读取'), '领料仓库读取：暂无权限')
  for (const cause of [new Error('driver secret'), new Error('领料仓库读取：SQL error'), new Error('仓库读取：错误\nat stack'), null]) {
    const message = api.warehouseFailure(cause, '领料仓库读取')
    assert.match(message, /领料仓库读取/)
    assert.doesNotMatch(message, /secret|SQL|stack|\n/)
  }
})
