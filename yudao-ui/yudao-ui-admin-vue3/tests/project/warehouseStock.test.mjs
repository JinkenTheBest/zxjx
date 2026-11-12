import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'

const file = new URL('../../src/api/project/warehouse/stock.ts', import.meta.url)
function api(request) {
  assert.ok(existsSync(file), 'PH2-030 选仓库存 API 尚未实现')
  const source = readFileSync(file, 'utf8').replace(/^import.*$/gm, '')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', 'request', code)(module, module.exports, request)
  return module.exports.ProjectWarehouseStockApi
}

test('选仓查询保持大整数 ID 字符串并原样返回数量精度', async () => {
  const calls = []
  const record = { warehouseId: '9223372036854775806', warehouseCode: 'A', warehouseName: '原料仓',
    materialId: '9223372036854775805', materialName: '钢板', currentStock: '10.12500000', availableStock: '8.50000000', unit: '张' }
  const query = api({ get: async req => { calls.push(req); return record } })
  const result = await query.getStock(record.warehouseId, record.materialId)
  assert.deepEqual(calls, [{ url: '/project/warehouse/stock', params: { warehouseId: record.warehouseId, materialId: record.materialId }, suppressBusinessError: true }])
  assert.deepEqual(result, record)
  assert.equal(result.availableStock, '8.50000000')
})

test('后端安全范围内数字 ID 在 API 边界转换为字符串', async () => {
  const query = api({ get: async () => ({ warehouseId: 7, materialId: 20, currentStock: 10, availableStock: 9 }) })
  const result = await query.getStock('7', '20')
  assert.equal(result.warehouseId, '7')
  assert.equal(result.materialId, '20')
  assert.equal(result.currentStock, 10)
})

test('接口失败继续拒绝，不把仓库非法或网络错误转为零库存', async () => {
  const failure = new Error('仓库库存查询失败：仓库已停用')
  const query = api({ get: async () => { throw failure } })
  await assert.rejects(query.getStock('7', '20'), error => error === failure)
})

test('查询响应字段约定 ID 为 string，数量同时允许 number 和 string', () => {
  assert.ok(existsSync(file), 'PH2-030 选仓库存 API 尚未实现')
  const source = ts.createSourceFile('stock.ts', readFileSync(file, 'utf8'), ts.ScriptTarget.Latest, true)
  const declaration = source.statements.find(node => ts.isInterfaceDeclaration(node) && node.name.text === 'ProjectWarehouseStockVO')
  assert.ok(declaration)
  const types = Object.fromEntries(declaration.members.map(member => [member.name.getText(source), member.type.getText(source)]))
  assert.equal(types.warehouseId, 'string')
  assert.equal(types.materialId, 'string')
  assert.equal(types.currentStock, 'number | string')
  assert.equal(types.availableStock, 'number | string')
})
