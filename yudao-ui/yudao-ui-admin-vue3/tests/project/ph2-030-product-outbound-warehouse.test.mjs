import assert from 'node:assert/strict'
import test from 'node:test'
import * as actions from '../../src/views/project/productOutbound/outboundActions.mjs'

const WAREHOUSE_A = '9007199254740993'
const WAREHOUSE_B = '9007199254740995'
const MATERIAL = '9007199254740997'
const item = (warehouseId = WAREHOUSE_A) => ({ warehouseId, materialId: MATERIAL, productName: ' 产品 ', qty: '2.0000', unitPrice: '3.20' })
const form = (items) => ({ outboundNo: ' CK-1 ', projectId: MATERIAL, outboundDate: '2026-10-22', items })
const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no }); return { promise, resolve, reject } }
const stock = (warehouseId, availableStock, materialId = MATERIAL) => ({ warehouseId, materialId, availableStock })

test('主单及全部行保存当前仓长编号，同仓同物料分行不合并、展示数据不透传', () => {
  const data = form([{ ...item(), availableStock: '9', warehouseName: '成品一仓' }, item()])
  data.warehouseCode = 'default'; data.warehouseName = '默认仓库'
  const payload = actions.buildOutboundSavePayload(data, WAREHOUSE_A)
  assert.equal(payload.warehouseId, WAREHOUSE_A)
  assert.deepEqual(payload.items.map(row => row.warehouseId), [WAREHOUSE_A, WAREHOUSE_A])
  assert.equal(payload.items.length, 2)
  assert.equal(payload.items[0].productName, '产品')
  assert.equal(payload.items[0].qty, '2.0000')
  assert.equal('warehouseCode' in payload, false)
  assert.equal('warehouseName' in payload, false)
  assert.equal('availableStock' in payload.items[0], false)
  assert.equal('warehouseName' in payload.items[0], false)
})

test('缺仓草稿不能形成保存请求；缺当前仓和混仓均拒绝', () => {
  for (const warehouseId of [undefined, '', '  ', 9007199254740992]) {
    assert.throws(() => actions.buildOutboundSavePayload(form([{ ...item(), warehouseId }]), WAREHOUSE_A), /第 1 行.*仓库/)
    assert.throws(() => actions.buildOutboundSavePayload(form([item()]), warehouseId), /当前.*仓库/)
  }
  assert.throws(() => actions.buildOutboundSavePayload(form([item(), item(WAREHOUSE_B)]), WAREHOUSE_A), /第 2 行.*仓库/)
  assert.throws(() => actions.assertSafeEditableOutbound({ items: [item(WAREHOUSE_B)] }, WAREHOUSE_A), /第 1 行.*仓库/)
  assert.doesNotThrow(() => actions.assertSafeEditableOutbound({ items: [item()] }, WAREHOUSE_A))
})

test('逐行库存请求保留长编号，仓库快速切换时旧响应不覆盖新仓', async () => {
  assert.equal(typeof actions.createOutboundStockLoader, 'function')
  const pending = [], rows = [item()]
  const load = actions.createOutboundStockLoader({ getRows: () => rows, getGeneration: () => 1,
    getStock: (...args) => { const request = deferred(); pending.push({ ...request, args }); return request.promise } })
  const first = load(rows[0]); rows[0].warehouseId = WAREHOUSE_B; const second = load(rows[0])
  assert.equal(rows[0].availableStock, undefined)
  assert.deepEqual(pending.map(request => request.args), [[WAREHOUSE_A, MATERIAL], [WAREHOUSE_B, MATERIAL]])
  pending[1].resolve(stock(WAREHOUSE_B, '12.25')); await second
  pending[0].resolve(stock(WAREHOUSE_A, '99')); await first
  assert.equal(rows[0].availableStock, '12.25')
  assert.equal(rows[0].stockLoading, false)
})

test('已删行、切换物料或重新打开表单，旧库存响应不得回填', async () => {
  assert.equal(typeof actions.createOutboundStockLoader, 'function')
  for (const invalidate of [({ rows }) => rows.splice(0, 1), ({ rows }) => { rows[0].materialId = '8' }, (ctx) => { ctx.generation++ }]) {
    const request = deferred(), ctx = { rows: [item()], generation: 1 }, row = ctx.rows[0]
    const load = actions.createOutboundStockLoader({ getRows: () => ctx.rows, getGeneration: () => ctx.generation, getStock: () => request.promise })
    const loading = load(row); invalidate(ctx); request.resolve(stock(WAREHOUSE_A, '88')); await loading
    assert.equal(row.availableStock, undefined)
  }
})

test('失败清除旧库存并给中文节点提示；重试合法零库存恢复，不暴露技术异常', async () => {
  assert.equal(typeof actions.createOutboundStockLoader, 'function')
  let failing = true
  const rows = [{ ...item(), availableStock: '99' }], logs = []
  const load = actions.createOutboundStockLoader({ getRows: () => rows, getGeneration: () => 1,
    reportError: (...args) => logs.push(args), getStock: async () => { if (failing) throw new Error('java.lang.IllegalStateException: stack'); return stock(WAREHOUSE_A, 0) } })
  await load(rows[0])
  assert.equal(rows[0].availableStock, undefined)
  assert.match(rows[0].stockError, /出库明细库存查询失败/)
  assert.doesNotMatch(rows[0].stockError, /java|stack/)
  assert.equal(logs.length, 1)
  failing = false; await load(rows[0]); assert.equal(rows[0].availableStock, 0); assert.equal(rows[0].stockError, '')
})
