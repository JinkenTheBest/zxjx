import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'

const calendar = {}
const source = readFileSync(new URL('../src/domain/businessCalendar.ts', import.meta.url), 'utf8')
new Function('exports', ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText)(calendar)

test('中文日历按周一排列，闰年与跨年日期正确', () => {
  const leap = calendar.calendarMonth(2024, 2)
  assert.equal(leap.length,42)
  assert.equal(leap[0].value,'2024-01-29')
  assert.equal(leap.filter(day=>day.inMonth).length,29)
  assert.equal(calendar.calendarMonth(2025,2).filter(day=>day.inMonth).length,28)
  assert.deepEqual(calendar.shiftMonth(2026,12,1),{year:2027,month:1})
  assert.deepEqual(calendar.shiftMonth(2026,1,-1),{year:2025,month:12})
})
test('日历只接受真实日期并严格保留起止限制', () => {
  assert.equal(calendar.dateAllowed('2026-10-12','2026-10-12','2026-10-22'),true)
  assert.equal(calendar.dateAllowed('2026-10-22','2026-10-12','2026-10-22'),true)
  for(const value of ['2026-10-11','2026-10-23','2026-02-30','']) assert.equal(calendar.dateAllowed(value,'2026-10-12','2026-10-22'),false)
  assert.equal(calendar.dateAllowed('2026-10-12','错误日期'),false)
  assert.equal(calendar.dateAllowed('2026-10-12','2026-10-22','2026-10-12'),false)
  assert.equal(calendar.dateAllowed('2024-02-29'),true)
  assert.equal(calendar.dateAllowed('2025-02-29'),false)
})
