import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import ts from 'typescript'

const source = readFileSync(new URL('../../src/views/project/shared/businessDisplay.ts', import.meta.url), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.ESNext } }).outputText
const display = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

test('cost source codes are translated without exposing unknown internal codes', () => {
  assert.equal(display.formatCostSource('work_report'), '报工')
  assert.equal(display.formatCostSource('outsourcing_reconciliation_reverse'), '外协对账冲销')
  assert.equal(display.formatCostSource('unknown_internal_source'), '未知来源')
  assert.equal(display.formatCostSource('constructor'), '未知来源')
  assert.equal(display.formatCostSource(null), '—')
})

test('known cost types are Chinese while user-defined cost categories remain intact', () => {
  assert.equal(display.formatCostType('labor'), '人工')
  assert.equal(display.formatCostType('material'), '材料')
  assert.equal(display.formatCostType('outsourcing_service'), '外协服务费')
  assert.equal(display.formatCostType('现场交通费'), '现场交通费')
  assert.equal(display.formatCostType('Custom category'), 'Custom category')
  assert.equal(display.formatCostType('constructor'), 'constructor')
  assert.equal(display.formatCostType(undefined), '—')
})

test('association labels keep real numeric names and do not leak database identifiers', () => {
  assert.equal(display.formatBusinessName('244', '123'), '244')
  assert.equal(display.formatBusinessName(undefined, '2087123349887102983'), '名称不可用')
  assert.equal(display.formatBusinessName(undefined, null), '—')
})

test('report catalog codes match the existing backend normalization and preserve free dimensions', () => {
  assert.equal(display.normalizeDisplayReportCode('cost-structure'), 'cost_structure')
  assert.equal(display.formatReportItem('cost-structure', '来源类型', 'work_report'), '报工')
  assert.equal(display.formatReportItem('cost_structure', '成本类型', 'labor'), '人工')
  assert.equal(display.formatReportItem('expense', '费用类型', 'labor'), '人工')
  assert.equal(display.formatReportItem('expense', '费用类型', 'Transport'), 'Transport')
  assert.equal(display.formatReportItem('expense', '项目', 'labor'), 'labor')
  assert.equal(display.formatReportItem('cost-structure', undefined, 'work_report'), 'work_report')
  assert.equal(display.formatReportItem('cost-structure', undefined, 'labor'), 'labor')
  assert.equal(display.formatReportItem('expense', undefined, 'labor'), '人工')
  assert.equal(display.formatReportItem('cost-structure', undefined, 'Custom category'), 'Custom category')
  assert.equal(display.formatReportItem('expense', undefined, 'constructor'), 'constructor')
})

test('grouped report names use original dimensions, not code-shaped free text', () => {
  assert.equal(display.formatReportItem('cost-structure', ['成本类型'], 'work_report'), 'work_report')
  assert.equal(display.formatReportItem('cost-structure', ['来源类型'], 'work_report'), '报工')
  assert.equal(display.formatReportItem('cost-structure', ['成本类型'], 'labor'), '人工')
  assert.equal(display.formatReportItem('cost-structure', ['成本类型', '来源类型'], 'work_report'),
    'work_report（成本类型） / 报工（来源类型）')
  assert.equal(display.formatReportItem('cost-structure', [], 'Custom category'), 'Custom category')
})

test('aggregate reports omit inapplicable project and date columns without hiding meaningful metrics', () => {
  for (const code of ['cost-structure', 'warning-list', 'capacity-stats']) {
    assert.equal(display.isBusinessReportColumnVisible(code, 'project_name'), false)
    assert.equal(display.isBusinessReportColumnVisible(code, 'project_code'), false)
    assert.equal(display.isBusinessReportColumnVisible(code, 'biz_date'), false)
    assert.equal(display.isBusinessReportColumnVisible(code, 'projectName'), false)
    assert.equal(display.isBusinessReportColumnVisible(code, 'bizDate'), false)
    assert.equal(display.isBusinessReportColumnVisible(code, 'metric_value'), true)
  }
  assert.equal(display.isBusinessReportColumnVisible('project-progress', 'project_name'), true)
  assert.equal(display.isBusinessReportColumnVisible('receipt-trend', 'biz_date'), true)
})

test('report results hide the repeated report name and present work hours as one readable field', () => {
  for (const code of ['project-rank', 'profit-rank', 'work-hours', 'expense']) {
    assert.equal(display.isBusinessReportColumnVisible(code, 'report_name'), false)
  }
  assert.equal(display.isBusinessReportColumnVisible('work-hours', 'metric_name'), false)
  assert.equal(display.isBusinessReportColumnVisible('work-hours', 'metric_unit'), false)
  assert.equal(display.isBusinessReportColumnVisible('work-hours', 'metric_value'), true)
  assert.equal(display.getBusinessReportColumnTitle('work-hours', 'metric_value', '数值'), '工时（小时）')
  assert.equal(display.getBusinessReportColumnTitle('profit-rank', 'metric_value', '数值'), '数值')
  assert.equal(display.formatBusinessReportValue('work-hours', 'metric_value', '94.0000'), '94')
  assert.equal(display.formatBusinessReportValue('work-hours', 'metric_value', '94.5000'), '94.5')
  assert.equal(display.formatBusinessReportValue('profit-rank', 'metric_value', '94.0000'), '94.0000')
})

test('every report result removes the first column after inapplicable fields are filtered', () => {
  const columns = [
    { fieldCode: 'report_name', title: '报表名称' },
    { fieldCode: 'dimension', title: '维度' },
    { fieldCode: 'project_code', title: '项目编号' },
    { fieldCode: 'project_name', title: '项目名称' }
  ]
  assert.deepEqual(
    display.getVisibleBusinessReportColumns('profit-rank', columns),
    columns.slice(2)
  )

  const aggregateColumns = [
    { fieldCode: 'project_name', title: '项目名称' },
    { fieldCode: 'dimension', title: '维度' },
    { fieldCode: 'metric_value', title: '数值' }
  ]
  assert.deepEqual(
    display.getVisibleBusinessReportColumns('cost-structure', aggregateColumns),
    [aggregateColumns[2]]
  )
})
