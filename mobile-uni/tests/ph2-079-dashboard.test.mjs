import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
const charts = {}
new Function('exports', ts.transpileModule(readFileSync(new URL('../src/domain/dashboardCharts.ts', import.meta.url), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(charts)

test('金额和数量缺失不默认0，真实0可正常显示', () => {
  assert.equal(charts.dashboardMoney('16419.21'),'¥16,419.21')
  assert.equal(charts.dashboardMoney(0),'¥0.00')
  assert.equal(charts.dashboardCount(0),'0')
  for(const value of [null,undefined,'',' ','错误']) assert.equal(charts.dashboardMoney(value),'—')
})
test('回款成本共用尺度，零值没有假柱，异常值不绘制', () => {
  assert.ok(Math.abs(charts.chartWidth(16419.21,20000)-82.09605)<1e-8)
  assert.equal(charts.chartWidth(0,20000),0)
  assert.equal(charts.chartWidth(null,20000),0)
  assert.equal(charts.chartWidth(2,4),50)
  assert.equal(charts.chartWidth(0,0),0)
  assert.equal(charts.chartWidth(-5,10),0)
})
test('验收环缺失不显示0%，原显示值保留，仅绘制角度限制在0至360', () => {
  assert.deepEqual(charts.progressRing('50'),{label:'50%',first:180,second:0})
  assert.deepEqual(charts.progressRing(75),{label:'75%',first:180,second:90})
  assert.deepEqual(charts.progressRing(0),{label:'0%',first:0,second:0})
  assert.deepEqual(charts.progressRing(120),{label:'120%',first:180,second:180})
  assert.deepEqual(charts.progressRing(null),{label:'—',first:0,second:0})
})
