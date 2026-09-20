import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import { renderToString } from 'vue/server-renderer'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const read = (file) => readFileSync(new URL(`../../src/${file}`, import.meta.url), 'utf8')
const evaluate = (source, imports) => {
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)((id) => {
    if (!(id in imports)) throw new Error(`Unexpected import: ${id}`)
    return imports[id]
  }, module, module.exports)
  return module.exports
}
const dateDisplay = evaluate(read('utils/dateDisplay.ts'), {})
const descriptor = compiler.parse(read('views/project/shared/ProjectReviewRecordPanel.vue')).descriptor
const script = compiler.compileScript(descriptor, { id: 'review-record-test', inlineTemplate: true })
const Panel = evaluate(script.content, { vue: Vue, '@/utils/dateDisplay': dateDisplay }).default
const render = (records, title) => renderToString(Vue.createSSRApp({ render: () => Vue.h(Panel, { records, title }) }))

test('renders actual review actors, states, times and reasons in supplied order', async () => {
  const html = await render([
    { key: '9007199254740993', title: '本单确认', status: '已确认', actorName: '张三', occurredAt: [2026, 8, 31, 9, 5, 2], reason: '核对数量无误' },
    { key: '9007199254740994', title: '本单冲销', status: '已冲销', actorName: '李四', occurredAt: '2026/8/31 10:06:03', reason: '退回重新核对' }
  ], '本单审核记录')
  for (const value of ['本单审核记录', '本单确认', '已确认', '张三', '2026-08-31 09:05:02', '核对数量无误', '已冲销', '李四', '2026-08-31 10:06:03']) assert.ok(html.includes(value), value)
  assert.ok(html.indexOf('本单确认') < html.indexOf('本单冲销'))
  assert.doesNotMatch(html, /9007199254740993|9007199254740994/)
})

test('pending actors and missing historical actors stay distinct; no facts are invented', async () => {
  const pending = await render([{ key: 'pending', title: '确认', status: '待确认', pending: true }])
  assert.match(pending, /处理人待确定/)
  assert.doesNotMatch(pending, /未记录审核人/)
  const historical = await render([{ key: 'confirmed', title: '确认', status: '已确认', actorName: '  ', reason: ' ' }])
  for (const value of ['未记录审核人', '未记录时间', '未记录意见']) assert.ok(historical.includes(value), value)
  assert.doesNotMatch(historical, /处理人待确定/)
})

test('empty records, invalid time and caller supplied unknown status are explicit', async () => {
  const empty = await render([])
  assert.match(empty, /审核记录/)
  assert.match(empty, /暂无审核记录/)
  const invalid = await render([{ key: 'invalid', title: '确认', status: '未知状态', occurredAt: 'not-a-date' }])
  assert.match(invalid, /日期异常/)
  assert.match(invalid, /未知状态/)
  assert.doesNotMatch(invalid, /已通过|已确认|not-a-date/)
})

test('rendering a different document never retains the previous records', async () => {
  const first = await render([{ key: 'first', title: '首单确认', status: '已确认', actorName: '张三' }])
  const second = await render([{ key: 'second', title: '次单确认', status: '待确认', pending: true }])
  assert.match(first, /张三/)
  assert.doesNotMatch(second, /首单确认|张三/)
  assert.match(second, /次单确认/)
})

// Execute the actual read-only setup declarations with Vue refs/computed, without mounting
// the full business page or invoking its load/save actions.
const pageDisplay = (page, names) => {
  const setup = compiler.parse(read(`views/project/outsourcing/${page}/index.vue`)).descriptor.scriptSetup.content
  const file = ts.createSourceFile(`${page}.ts`, setup, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const declarations = file.statements.filter((statement) => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some((declaration) => names.includes(declaration.name.getText(file))))
  assert.equal(declarations.length, names.length, 'all requested display declarations exist')
  return evaluate(`import { ref, computed } from 'vue'\n${declarations.map((statement) => statement.getText(file)).join('\n')}\nexport { ${names.join(', ')} }`, { vue: Vue })
}

test('confirmation and reversal use the actual actors and never use creator or general remark', () => {
  for (const page of ['issue', 'receipt', 'reconciliation']) {
    const view = pageDisplay(page, ['detail', 'reviewRecords'])
    view.detail.value = {
      status: 'REVERSED', confirmedByName: '真实确认人', confirmedAt: '2026-08-31 08:10:00',
      reversedByName: '真实冲销人', reversedAt: '2026-08-31 10:20:00', reverseReason: '真实反冲原因',
      confirmReason: '真实确认意见',
      creator: '禁止冒用的创建人', remark: '不能当作审核意见',
      operationLogs: [{ actionType: 'outsourcing_reconciliation_confirm', actionName: '确认外协对账单', reason: '对账确认意见' }]
    }
    const [confirmed, reversed] = view.reviewRecords.value
    assert.equal(confirmed.actorName, '真实确认人')
    assert.equal(confirmed.occurredAt, '2026-08-31 08:10:00')
    assert.equal(confirmed.reason, page === 'reconciliation' ? '对账确认意见' : '真实确认意见')
    assert.equal(reversed.actorName, '真实冲销人')
    assert.equal(reversed.reason, '真实反冲原因')
    view.detail.value = { status: 'CONFIRMED' }
    assert.equal(view.reviewRecords.value[0].actorName, undefined)
    assert.equal(view.reviewRecords.value[0].pending, false)
    view.detail.value = { status: 'DRAFT' }
    assert.equal(view.reviewRecords.value[0].pending, true)
    view.detail.value = { status: 'UNEXPECTED' }
    assert.equal(view.reviewRecords.value[0].status, '未知状态')
    assert.equal(view.reviewRecords.value[0].pending, false)
  }
})

test('review actors distinguish known personnel with unavailable names from missing personnel', async () => {
  for (const page of ['order', 'issue', 'receipt', 'reconciliation']) {
    const view = pageDisplay(page, ['detail', 'reviewRecords'])
    const fields = page === 'order' ? ['releasedBy'] : ['confirmedBy', 'reversedBy']
    const status = page === 'order' ? 'RELEASED' : 'REVERSED'
    for (const name of [undefined, '', '  ', '000123', '0']) {
      view.detail.value = { status, ...Object.fromEntries(fields.flatMap((field) => [[field, '9007199254740993'], [`${field}Name`, name]])) }
      const expected = name?.trim() || '名称不可用'
      for (const record of view.reviewRecords.value) assert.equal(record.actorName, expected, `${page}: ${name}`)
      const html = await render(view.reviewRecords.value)
      assert.ok(html.includes(expected))
      assert.doesNotMatch(html, /未记录审核人|9007199254740993/)
    }
    view.detail.value = { status }
    for (const record of view.reviewRecords.value) assert.equal(record.actorName, undefined)
    assert.match(await render(view.reviewRecords.value), /未记录审核人/)
  }
})

test('unprovided confirmation reasons are not described as historical omissions or replaced by remarks', async () => {
  for (const page of ['issue', 'receipt']) {
    const view = pageDisplay(page, ['detail', 'reviewRecords'])
    for (const confirmReason of [undefined, null, '']) {
      view.detail.value = { status: 'CONFIRMED', confirmReason, remark: '禁止冒用备注' }
      assert.equal(view.reviewRecords.value[0].reason, '未提供确认意见')
      const html = await render(view.reviewRecords.value)
      assert.match(html, /未提供确认意见/)
      assert.doesNotMatch(html, /未记录意见|禁止冒用备注/)
    }
  }
})

test('reconciliation reasons use stable action types after backend action labels become Chinese', () => {
  const view = pageDisplay('reconciliation', ['detail', 'reviewRecords'])
  view.detail.value = {
    status: 'REVERSED',
    operationLogs: [
      { actionType: 'other', actionName: 'Confirm outsourcing reconciliation', reason: '不可误用的意见' },
      { actionType: 'outsourcing_reconciliation_confirm', actionName: '确认外协对账单', reason: '真实确认日志意见' },
      { actionType: 'outsourcing_reconciliation_reverse', actionName: '冲销外协对账单', reason: '真实冲销日志意见' }
    ]
  }
  assert.equal(view.reviewRecords.value[0].reason, '真实确认日志意见')
  assert.equal(view.reviewRecords.value[1].reason, '真实冲销日志意见')
})

test('receipt links preserve identical source groups and actual receipt item context', () => {
  const view = pageDisplay('receipt', ['detail', 'consumptionMappings', 'outputCostAllocations', 'receiptItemLabel', 'sourceIssueLabel', 'consumptionAllocationLabel'])
  const detail = {
    items: [{ id: '9007199254740993', materialNameSnapshot: '历史产出物料' }],
    consumptionMappings: [{ sourceIssueItemId: '9007199254740994' }, { sourceIssueItemId: '9007199254740995' }, { sourceIssueItemId: '9007199254740994' }],
    outputCostAllocations: [{ consumptionAllocationId: '9007199254740996' }, { consumptionAllocationId: '9007199254740997' }, { consumptionAllocationId: '9007199254740996' }]
  }
  view.detail.value = detail
  assert.equal(view.receiptItemLabel('9007199254740993'), '收货明细第 1 行 · 历史产出物料')
  assert.equal(view.receiptItemLabel('not-returned'), '关联明细不可用')
  assert.equal(view.sourceIssueLabel('9007199254740994'), '发料来源 1')
  assert.equal(view.sourceIssueLabel('9007199254740995'), '发料来源 2')
  assert.equal(view.consumptionAllocationLabel('9007199254740996'), '耗用分配 1')
  assert.equal(detail.items[0].id, '9007199254740993')
  assert.equal(detail.consumptionMappings[2].sourceIssueItemId, '9007199254740994')
})

test('reconciliation keeps loss/order/cost associations by local context without exposing keys', () => {
  const view = pageDisplay('reconciliation', ['detail', 'orderItemIds', 'orderItemLabel', 'lossLabel', 'sourceIssueLabel', 'costSourceLabel'])
  view.detail.value = {
    inputQuantityFacts: [{ orderItemId: 'order-a' }, { orderItemId: 'order-b' }],
    losses: [{ id: 'loss-a', orderItemId: 'order-b' }],
    cancelSnapshots: [{ orderItemId: 'order-b' }],
    costLedgers: [{ id: 'cost-a' }, { id: 'cost-b', reverseSourceId: 'cost-a' }],
    lossAllocations: [{ sourceIssueItemId: 'issue-a' }]
  }
  assert.equal(view.orderItemLabel('order-b'), '订单明细 2')
  assert.equal(view.lossLabel('loss-a'), '损耗第 1 行 · 订单明细 2')
  assert.equal(view.costSourceLabel('cost-a'), '成本台账第 1 行')
  assert.equal(view.sourceIssueLabel('issue-a'), '发料来源 1')
  assert.equal(view.costSourceLabel('missing'), '关联成本流水不在本单记录中')
})

test('order type and item role unknowns are not displayed as processing or output', () => {
  const view = pageDisplay('order', ['orderTypeLabels', 'itemRoleLabels', 'orderTypeLabel', 'itemRoleLabel', 'planName'])
  assert.equal(view.orderTypeLabel('REPAIR'), '返修')
  assert.equal(view.orderTypeLabel('unexpected'), '未知类型')
  assert.equal(view.itemRoleLabel('unexpected'), '未知角色')
  assert.equal(view.planName({ planApprovalId: '9007199254740993', planApprovalNo: 'JH-2026-01' }), 'JH-2026-01')
  assert.equal(view.planName({ planApprovalId: '9007199254740993' }), '计划名称不可用')
})

// Source wiring checks supplement the rendered component assertions; they are not browser evidence.
test('all outsourcing project displays distinguish missing names from absent links and preserve numeric names', () => {
  const { formatBusinessName } = evaluate(read('views/project/shared/businessDisplay.ts'), {})
  for (const page of ['order', 'issue', 'receipt', 'reconciliation']) {
    const source = read(`views/project/outsourcing/${page}/index.vue`)
    const expressions = [...source.matchAll(/formatBusinessName\((?:row|detail)\.projectName, (?:row|detail)\.projectId\)/g)]
    assert.ok(expressions.length >= 2, `${page}: list and detail use the shared name policy`)
    assert.doesNotMatch(source, /projectName\s*\|\|/)
    for (const [expression] of expressions) {
      const display = new Function('formatBusinessName', 'row', 'detail', `return ${expression}`)
      for (const [projectName, projectId, expected] of [
        [undefined, '9007199254740993', '名称不可用'],
        ['', '9007199254740993', '名称不可用'],
        ['  ', '9007199254740993', '名称不可用'],
        [undefined, undefined, '—'],
        ['000123', '9007199254740993', '000123'],
        ['0', '9007199254740993', '0']
      ]) {
        const record = { projectName, projectId }
        assert.equal(display(formatBusinessName, record, record), expected, `${page}: ${expression}`)
        assert.equal(record.projectId, projectId)
      }
    }
  }
})

test('outsourcing pages wire real actors and retain navigation IDs while hiding link keys', () => {
  for (const page of ['issue', 'receipt', 'reconciliation']) {
    const source = read(`views/project/outsourcing/${page}/index.vue`)
    assert.match(source, /ProjectReviewRecordPanel/)
    assert.match(source, /confirmedByName/)
    assert.match(source, /reversedByName/)
    assert.doesNotMatch(source, /\{\{\s*row\.(?:sourceStockLedgerId|targetStockLedgerId|reverseSourceId)\s*\}\}/)
    assert.match(source, /orderNo/)
  }
  const order = read('views/project/outsourcing/order/index.vue')
  assert.match(order, /business-type="outsourcing-order"/)
  assert.match(order, /:business-id="detail.id"/)
  assert.match(order, /planApprovalNo/)
})
