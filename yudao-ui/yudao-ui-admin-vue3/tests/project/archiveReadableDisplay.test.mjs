import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import { ref } from 'vue'

const read = (path) => readFileSync(new URL(`../../src/${path}`, import.meta.url), 'utf8')
const evaluate = (source, bindings = {}) => {
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const dates = evaluate(read('utils/dateDisplay.ts'))
const names = evaluate(read('views/project/shared/businessDisplay.ts'))
// Execute the actual page's pure display functions; source wiring checks below are supplementary.
const functionsFrom = (page, namesToLoad, bindings = {}) => {
  const script = read(`views/project/${page}/index.vue`).match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
  const file = ts.createSourceFile(`${page}.ts`, script, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const selected = file.statements.filter((statement) => ts.isVariableStatement(statement)
    && statement.declarationList.declarations.some((declaration) => namesToLoad.includes(declaration.name.getText(file))))
  assert.equal(selected.length, namesToLoad.length, `${page}: display functions must exist`)
  return evaluate(`${selected.map((statement) => statement.getText(file)).join('\n')}\nexport { ${namesToLoad.join(',')} }`, { ...dates, ...names, ...bindings })
}

test('archive states never render unknown controlled values as valid terminal states', () => {
  const contract = functionsFrom('contract', ['getContractStatusLabel'])
  assert.equal(contract.getContractStatusLabel('active'), '有效')
  assert.equal(contract.getContractStatusLabel('voided'), '已作废')
  assert.equal(contract.getContractStatusLabel('NEW_INTERNAL_CODE'), '未知状态')
  const material = functionsFrom('material', ['getMaterialStatusLabel', 'warningMeta', 'getWarningMeta'])
  assert.equal(material.getMaterialStatusLabel(0), '启用')
  assert.equal(material.getMaterialStatusLabel(1), '停用')
  assert.equal(material.getMaterialStatusLabel(9), '未知状态')
  assert.equal(material.getWarningMeta('new_code').label, '未知等级')
  const base = functionsFrom('base', ['projectStatusOptions', 'getProjectStatusLabel', 'getProjectTypeLabel'])
  assert.equal(base.getProjectStatusLabel('producing'), '生产中')
  assert.equal(base.getProjectStatusLabel('new_code'), '未知状态')
  assert.equal(base.getProjectTypeLabel('NEW_TYPE'), '未知类型')
})

test('archive dates distinguish absent dates from invalid dates', () => {
  for (const page of ['base', 'deliverySignoff', 'warranty']) {
    const display = functionsFrom(page, ['formatDate'])
    assert.equal(display.formatDate([2026, 8, 31]), '2026-08-31')
    assert.equal(display.formatDate('2026/8/31'), '2026-08-31')
    assert.equal(display.formatDate('2026-02-30'), '日期异常')
    assert.equal(display.formatDate(undefined), '—')
  }
  for (const page of ['base', 'contract', 'stockLedger', 'warranty']) {
    const display = functionsFrom(page, ['formatDateTime'])
    assert.equal(display.formatDateTime([2026, 8, 31, 9, 8, 7]), '2026-08-31 09:08:07')
    assert.equal(display.formatDateTime('invalid'), '日期异常')
    assert.equal(display.formatDateTime(null), '—')
  }
})

test('stock uses actual business descriptions and never falls back to database IDs', () => {
  const display = functionsFrom('stockLedger', ['businessTypeMap', 'getBusinessType', 'getBusinessLabel'])
  assert.equal(display.getBusinessLabel({ bizId: '9007199254740993', bizNo: 'CK-001', bizDescription: '备件出库' }), 'CK-001')
  assert.equal(display.getBusinessLabel({ bizId: '9007199254740993', bizDescription: '备件出库' }), '备件出库')
  assert.equal(display.getBusinessLabel({ bizId: '9007199254740993' }), '业务信息不可用')
  assert.equal(display.getBusinessType('OUTSOURCING_ISSUE').label, '外协发料')
  assert.equal(display.getBusinessType('OUTSOURCING_RECEIPT').label, '外协收货')
  for (const type of ['PRODUCT_INBOUND', 'PRODUCT_OUTBOUND', 'MATERIAL_REQUISITION', 'OUTSOURCING_ISSUE', 'OUTSOURCING_RECEIPT', 'OUTSOURCING_RECONCILIATION']) {
    assert.deepEqual(display.getBusinessType(type.toLowerCase()), display.getBusinessType(type))
  }
  assert.equal(display.getBusinessType('NEW_SOURCE').label, '未知业务')
  assert.equal(display.getBusinessType('__proto__').label, '未知业务')
})

// Match the wire contract: safe Longs and BigDecimals are JSON numbers, large Longs stay strings.
const stockRow = (id) => ({ id, materialId: 41, projectId: 61, bizId: 51, bizType: 'product_inbound', changeQty: 1.25, beforeQty: 0, afterQty: 1.25, unitPrice: 4.5, amount: 5.625, reverseFlag: false, reverseSourceId: null, createTime: '2026-08-31 09:08:07' })
const sourceViewer = (getStockLedgerPage, queryParams = {}) => functionsFrom('stockLedger', [
  'LONG_MAX', 'normalizePositiveLong', 'asResponseDecimal', 'toStockLedgerRow',
  'detailDrawerVisible', 'detail', 'sourceLoading', 'sourceError', 'sourceTargetId', 'sourceRequestId',
  'resetSourceLookup', 'openDetail', 'clearDetail', 'openSourceLedger', 'retrySourceLedger'
], { ref, ProjectStockLedgerApi: { getStockLedgerPage }, queryParams })

test('stock response normalization accepts safe numeric IDs and finite decimal numbers without mutating the response', () => {
  const display = functionsFrom('stockLedger', ['LONG_MAX', 'normalizePositiveLong', 'asResponseDecimal', 'toStockLedgerRow', 'formatDecimal', 'getDirection'])
  const response = Object.freeze({ ...stockRow(1024), reverseSourceId: 90 })
  const row = display.toStockLedgerRow(response)
  assert.deepEqual([row.id, row.materialId, row.projectId, row.bizId, row.reverseSourceId], ['1024', '41', '61', '51', '90'])
  assert.deepEqual([row.changeQty, row.beforeQty, row.afterQty, row.unitPrice, row.amount], ['1.25', '0', '1.25', '4.5', '5.625'])
  assert.equal(display.formatDecimal(row.amount), '5.625')
  assert.equal(display.getDirection(row.beforeQty).label, '无变动')
  assert.equal(display.getDirection(display.asResponseDecimal(-1.25)).label, '出库')
  assert.equal(response.id, 1024)
  assert.equal(response.amount, 5.625)
  assert.equal(display.asResponseDecimal('9007199254740993.1200'), '9007199254740993.1200')
  for (const value of [NaN, Infinity, -Infinity]) {
    assert.throws(() => display.toStockLedgerRow({ ...response, changeQty: value }), /数量或金额/)
  }
})

test('stock response IDs preserve Long strings and reject unsafe numeric or out-of-range IDs', () => {
  const display = functionsFrom('stockLedger', ['LONG_MAX', 'normalizePositiveLong', 'asResponseDecimal', 'toStockLedgerRow'])
  for (const id of [9007199254740990, Number.MAX_SAFE_INTEGER, '9007199254740991', '9007199254740993', '9223372036854775807']) {
    assert.equal(display.toStockLedgerRow(stockRow(id)).id, String(id))
  }
  for (const id of [Number.MAX_SAFE_INTEGER + 1, 9223372036854775807, '9223372036854775808', NaN, Infinity, 1.5, 0, -1]) {
    assert.throws(() => display.toStockLedgerRow(stockRow(id)), /无效的正整数 ID/)
  }
  for (const field of ['materialId', 'projectId', 'bizId', 'reverseSourceId']) {
    assert.throws(() => display.toStockLedgerRow({ ...stockRow(1024), [field]: Number.MAX_SAFE_INTEGER + 1 }), /无效的正整数 ID/)
  }
})

test('source lookup matches safe numeric response IDs to the exact string query', async () => {
  const calls = []
  const view = sourceViewer(async (params) => { calls.push(params); return { list: [stockRow(1024)], total: 1 } })
  await view.openSourceLedger('1024')
  assert.deepEqual(calls, [{ pageNo: 1, pageSize: 1, ledgerId: '1024' }])
  assert.equal(view.detail.value.id, '1024')
  assert.equal(view.detail.value.changeQty, '1.25')
  assert.equal(view.detail.value.beforeQty, '0')
  assert.equal(view.sourceError.value, '')
})

test('source lookup cannot treat an unsafe numeric ID as the exact requested Long', async () => {
  const view = sourceViewer(async () => ({ list: [stockRow(Number.MAX_SAFE_INTEGER + 1)], total: 1 }))
  await view.openSourceLedger('9007199254740992')
  assert.equal(view.detail.value, undefined)
  assert.match(view.sourceError.value, /未找到|不可见/)
})

test('viewing a reversal source queries the exact Long ID without changing current filters', async () => {
  const id = '9007199254740993'
  const filters = Object.freeze({ pageNo: 4, pageSize: 20, materialId: '72', bizType: 'outsourcing_receipt' })
  const calls = []
  const view = sourceViewer(async (params) => { calls.push(params); return { list: [stockRow(id)], total: 1 } }, filters)
  await view.openSourceLedger(id)
  assert.deepEqual(calls, [{ pageNo: 1, pageSize: 1, ledgerId: id }])
  assert.equal(view.detail.value.id, id)
  assert.equal(view.detailDrawerVisible.value, true)
  assert.equal(view.sourceLoading.value, false)
  assert.equal(view.sourceError.value, '')
  assert.deepEqual(filters, { pageNo: 4, pageSize: 20, materialId: '72', bizType: 'outsourcing_receipt' })
})

test('source lookup exposes empty, mismatched and failed results with exact-ID retry', async () => {
  const id = '9007199254740993'
  const replies = [{ list: [], total: 0 }, { list: [stockRow('9007199254740994')], total: 1 }, new Error('network'), { list: [stockRow(id)], total: 1 }]
  const calls = []
  const view = sourceViewer(async (params) => { calls.push(params); const reply = replies.shift(); if (reply instanceof Error) throw reply; return reply })
  await view.openSourceLedger(id)
  assert.match(view.sourceError.value, /未找到|不可见/)
  assert.equal(view.detail.value, undefined)
  await view.retrySourceLedger()
  assert.match(view.sourceError.value, /未找到|不可见/)
  await view.retrySourceLedger()
  assert.match(view.sourceError.value, /加载失败/)
  assert.equal(view.sourceLoading.value, false)
  await view.retrySourceLedger()
  assert.equal(view.detail.value.id, id)
  assert.equal(view.sourceError.value, '')
  assert.equal(calls.length, 4)
  assert.ok(calls.every((params) => params.ledgerId === id))
})

test('late source responses never overwrite a newer lookup, another detail or a closed drawer', async () => {
  const pending = []
  const view = sourceViewer(() => new Promise((resolve, reject) => pending.push({ resolve, reject })))
  const first = view.openSourceLedger('9007199254740993')
  const second = view.openSourceLedger('9007199254740994')
  pending[1].resolve({ list: [stockRow('9007199254740994')], total: 1 })
  await second
  pending[0].resolve({ list: [stockRow('9007199254740993')], total: 1 })
  await first
  assert.equal(view.detail.value.id, '9007199254740994')
  const third = view.openSourceLedger('9007199254740993')
  view.openDetail(view.toStockLedgerRow(stockRow('9007199254740995')))
  pending[2].reject(new Error('late failure'))
  await third
  assert.equal(view.detail.value.id, '9007199254740995')
  assert.equal(view.sourceError.value, '')
  const fourth = view.openSourceLedger('9007199254740993')
  view.clearDetail()
  pending[3].resolve({ list: [stockRow('9007199254740993')], total: 1 })
  await fourth
  assert.equal(view.detail.value, undefined)
  assert.equal(view.sourceLoading.value, false)
  assert.equal(view.sourceError.value, '')
})

test('signoff review mapping uses the historical log actor and state, not the customer signer', () => {
  const display = functionsFrom('deliverySignoff', ['statusOptions', 'statusLabel', 'toReviewRecords'])
  const records = display.toReviewRecords([
    { actionName: '确认客户签收', status: 'signed', operatorUserName: '审核员甲', operateTime: [2026, 8, 31, 9, 8], reason: '凭证完整' },
    { actionName: '历史签收', status: null, operatorUserName: null, operateTime: null, reason: null }
  ])
  assert.equal(records[0].actorName, '审核员甲')
  assert.equal(records[0].status, '已签收')
  assert.equal(records[0].reason, '凭证完整')
  assert.deepEqual(records[0].occurredAt, [2026, 8, 31, 9, 8])
  assert.equal(records[1].status, '未记录状态')
  assert.equal(records[1].actorName, undefined)
  assert.deepEqual(display.toReviewRecords(undefined), [])
})

test('warranty historical fields preserve free content and translate only known business metadata', () => {
  const display = functionsFrom('warranty', ['formatDateTime', 'warrantyStatusOptions', 'afterSaleStatusOptions', 'getWarrantyStatusMeta', 'getAfterSaleStatusMeta', 'recordFieldLabels', 'recordActionLabels', 'getRecordEntries', 'getRecordFieldLabel', 'formatRecordValue'])
  const record = { action: 'OPEN_CASE', operatorUserId: '9007199254740993', operatorUserName: '工程师甲', at: [2026, 8, 31, 9, 8, 7], content: 'OPEN_CASE is the customer note', unknownInternal: 'opaque', warrantyId: '9007199254740994' }
  const entries = display.getRecordEntries(record)
  const output = entries.map(([field, value]) => `${display.getRecordFieldLabel(field)}:${display.formatRecordValue(value, field, record)}`).join('|')
  assert.match(output, /登记售后问题/)
  assert.match(output, /工程师甲/)
  assert.match(output, /2026-08-31 09:08:07/)
  assert.match(output, /OPEN_CASE is the customer note/)
  assert.doesNotMatch(output, /9007199254740993|9007199254740994|unknownInternal|opaque/)
  assert.equal(display.formatRecordValue('NEW_ACTION', 'action', record), '未知动作')
  assert.equal(display.formatRecordValue('ACTIVE', 'warrantyStatus', record), '质保中')
  assert.equal(display.formatRecordValue('CLOSED', 'afterSaleStatus', record), '已关闭')
  assert.equal(display.formatRecordValue('bad', 'at', record), '日期异常')
  const missingActor = { operatorUserId: '9007199254740993', operatorUserName: null }
  assert.equal(display.formatRecordValue(null, 'operatorUserName', missingActor), '名称不可用')
})

test('archive pages retain internal routing and submit IDs but remove read-only key columns', () => {
  const stock = read('views/project/stockLedger/index.vue')
  assert.doesNotMatch(stock, /\{\{\s*(?:detail|row)\.(?:id|materialId|bizId|reverseSourceId)\s*(?:\|\|[^}]*)?\}\}/)
  assert.match(stock, /route\.query\.ledgerId/)
  assert.match(stock, /@click\.stop="openSourceLedger\(row\.reverseSourceId\)"/)
  assert.match(stock, /@click="openSourceLedger\(detail\.reverseSourceId\)"/)
  assert.match(stock, /@close="clearDetail"/)
  assert.match(stock, /onBeforeUnmount\(resetSourceLookup\)/)
  const contract = read('views/project/contract/index.vue')
  assert.match(contract, /query: \{ projectId: String\(projectId\) \}/)
  assert.doesNotMatch(contract, /label="合同 ID" prop="id"|\{\{ detailContract\.id \}\}/)
  const signoff = read('views/project/deliverySignoff/index.vue')
  assert.match(signoff, /:records="toReviewRecords\(detail\.reviewRecords\)"/)
  assert.match(signoff, /reviewRecordMessage/)
  assert.match(signoff, /outboundNo/)
  assert.match(read('views/project/base/index.vue'), /formatBusinessName\(detail\.ownerUserName, detail\.ownerUserId\)/)
})
