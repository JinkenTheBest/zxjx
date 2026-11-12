import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
const exports = {}
const source = readFileSync(new URL('../src/domain/businessLabels.ts', import.meta.url), 'utf8')
new Function('exports', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(exports)
const display = {}
new Function('exports', ts.transpileModule(readFileSync(new URL('../src/domain/businessDisplay.ts', import.meta.url), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(display)

test('进度展示保留真实百分比，缺失值不冒充0，绘制宽度不越界', () => {
  assert.deepEqual(display.progressPresentation('65.5'), { label:'65.5%', width:65.5, available:true })
  assert.deepEqual(display.progressPresentation(0), { label:'0%', width:0, available:true })
  assert.deepEqual(display.progressPresentation(120), { label:'120%', width:100, available:true })
  assert.deepEqual(display.progressPresentation(-2), { label:'-2%', width:0, available:true })
  for (const value of [undefined,null,'',' ',NaN,Infinity,'未知']) assert.deepEqual(display.progressPresentation(value), { label:'—', width:0, available:false })
})
test('申请状态及业务类型中文化，原中文自定义名称保留', () => {
  assert.equal(exports.businessStatusLabel('approved'),'已通过')
  assert.equal(exports.businessStatusLabel('draft'),'草稿')
  assert.equal(exports.businessStatusLabel('in_progress'),'进行中')
  assert.equal(exports.businessStatusLabel('something_new'),'状态待核对')
  assert.equal(exports.businessStatusLabel('pending','待审批'),'待审批')
  assert.equal(exports.businessStatusLabel('pending'),'待开始')
  assert.equal(exports.businessStatusLabel('superseded'),'已替代')
  assert.equal(exports.businessTypeLabel('outsourcing'),'外协')
  assert.equal(exports.businessTypeLabel('purchase'),'采购')
  assert.equal(exports.businessTypeLabel('material_requisition'),'领料申请')
  assert.equal(exports.businessTypeLabel('维修服务费'),'维修服务费')
})
