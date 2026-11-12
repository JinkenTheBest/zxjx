import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'

const load = name => {
  const exports = {}
  const source = readFileSync(new URL(`../src/domain/${name}.ts`, import.meta.url), 'utf8')
  new Function('exports', 'require', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText)(exports, dependency => load(dependency.replace('./', '')))
  return exports
}
const { emptyOutsourcingForm, emptyRepairLine, hydrateOutsourcingForm, repairLinesFromOrder, buildOutsourcingPayload: build } = load('outsourcingForm')
const form = () => ({ ...emptyOutsourcingForm(), vendorCode:'V1', vendorName:'维修商', projectId:'10', planApprovalId:'11', vendorId:'12', orderId:'13', orderNo:'O1', issueNo:'I1', receiptNo:'R1', reconciliationNo:'C1',remark:'返回说明' })
const line = () => ({ ...emptyRepairLine(), orderItemId:'21', outputItemId:'31', quantity:'5', servicePrice:'10.00', taxRate:'13' })
test('供应商名称提交 name；不覆盖启停状态', () => {
  const data = build('vendor', form(), [], 'r')
  assert.equal(data.name, '维修商'); assert.equal(data.vendorName, undefined); assert.equal(data.status, undefined)
})
test('维修订单配对完整；多明细不丢失；产品名称可空', () => {
  const data = build('order', form(), [line(), line()], 'r', '10')
  assert.equal(data.items.length, 4)
  assert.equal(data.orderType, 'REPAIR')
  assert.equal(data.items[1].returnOfItemId, data.items[0].id)
  assert.equal(data.items[3].returnOfItemId, data.items[2].id)
  assert.notEqual(data.items[0].id, data.items[2].id)
  assert.throws(() => build('order', form(), [line(),line()], 'r', '9'), /送修合计/)
  assert.throws(() => build('order', form(), [{...line(),servicePrice:'1.234'}], 'r', '5'), /2位/)
  assert.doesNotThrow(() => build('order', form(), [{...line(),servicePrice:'0'}], 'r', '5'))
})
test('发5好3坏2提交正确类型，不含真实仓库字段', () => {
  assert.deepEqual(build('issue', form(), [{...line(),issueQty:'5'}], 'r').items, [{orderItemId:'21',quantity:'5'}])
  assert.deepEqual(build('receipt', form(), [{...line(),repairedQty:'3',unrepairedQty:'2'}], 'r').items, [{orderItemId:'31',quantity:'3',itemType:'REPAIRED_RETURN'}, {orderItemId:'21',quantity:'2',itemType:'UNUSED_INPUT_RETURN'}])
  assert.throws(()=>build('receipt',{...form(),remark:''},[{...line(),repairedQty:'3'}],'r'),/备注/)
  for (const bad of ['-1','abc','1.00001']) assert.throws(() => build('receipt', form(), [{...line(),repairedQty:'3',unrepairedQty:bad}], 'r'), /数字/)
  assert.throws(() => build('receipt', form(), [{...line(),repairedQty:'4',unrepairedQty:'2'}], 'r'), /超过/)
})
test('回填多明细、日期、非零调整及原因；未知明细显式失败', () => {
  const row = { id:'1', plannedStartDate:[2026,10,12], adjustmentAmount:'-2.00', charges:[{chargeType:'OTHER_ADJUSTMENT',remark:'折让'}] }
  const restored = hydrateOutsourcingForm(row)
  assert.equal(restored.plannedStartDate, '2026-10-12'); assert.equal(restored.adjustmentReason,'折让')
  assert.equal(build('reconciliation', {...form(),...restored,orderId:'13',reconciliationNo:'C1'}, [], 'r').adjustmentAmount,'-2.00')
  assert.throws(() => build('reconciliation', {...form(),adjustmentAmount:'1.00'}, [], 'r'), /调整原因/)
  const order={items:[{id:'21',itemRole:'INPUT',plannedQuantity:'5',taxIncludedUnitPrice:'10'},{id:'22',itemRole:'INPUT',plannedQuantity:'8',taxIncludedUnitPrice:'20'},{id:'31',itemRole:'OUTPUT',returnOfItemId:'21'},{id:'32',itemRole:'OUTPUT',returnOfItemId:'22'}]}
  const lines=repairLinesFromOrder(order,{items:[{orderItemId:'31',itemType:'REPAIRED_RETURN',quantity:'3'},{orderItemId:'22',itemType:'UNUSED_INPUT_RETURN',quantity:'2'}]})
  assert.equal(lines.length,2);assert.equal(lines[0].repairedQty,'3');assert.equal(lines[1].unrepairedQty,'2')
  assert.throws(()=>repairLinesFromOrder(order,{items:[{orderItemId:'99',quantity:'2'}]}),/不匹配/)
  const duplicates=repairLinesFromOrder(order,{items:[{orderItemId:'31',itemType:'REPAIRED_RETURN',quantity:'1'},{orderItemId:'31',itemType:'REPAIRED_RETURN',quantity:'2'}]})
  assert.deepEqual(build('receipt',form(),duplicates,'r').items,[{orderItemId:'31',quantity:'1',itemType:'REPAIRED_RETURN'},{orderItemId:'31',quantity:'2',itemType:'REPAIRED_RETURN'}])
  const overLimit=repairLinesFromOrder(order,{items:[{orderItemId:'31',itemType:'REPAIRED_RETURN',quantity:'3'},{orderItemId:'31',itemType:'REPAIRED_RETURN',quantity:'3'}]})
  assert.throws(()=>build('receipt',form(),overLimit,'r'),/超过/)
})
