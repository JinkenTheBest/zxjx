import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { test } from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'
import * as quantity from '../../src/views/project/shared/quantity.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'
import { clearReworkDetailsWhenQualified } from '../../src/views/project/quality/acceptance/reworkDetails.mjs'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const root = new URL('../../', import.meta.url)
const LARGE_ID = '9007199254740993'
const state = { row: {}, calls: [] }
const Generic = Vue.defineComponent({ setup: (_, { slots }) => () => Vue.h('div', slots.default?.()) })
const Dialog = Vue.defineComponent({ props: ['modelValue'], setup: (props, { slots }) => () => props.modelValue ? Vue.h('section', [slots.header?.(), slots.default?.(), slots.footer?.()]) : null })
const Table = Vue.defineComponent({ props: ['data'], setup(props, { slots }) { Vue.provide('rows', props); return () => Vue.h('div', slots.default?.()) } })
const Column = Vue.defineComponent({ props: ['prop', 'formatter', 'type'], setup(props, { slots }) { const table = Vue.inject('rows'); return () => Vue.h('div', (table?.data || []).map((row, index) => slots.default?.({ row, $index: index }) ?? (props.type === 'index' ? String(index + 1) : props.formatter ? props.formatter(row) : String(row[props.prop] ?? '')))) } })
const noWrite = () => { throw new Error('Display tests must not invoke business writes') }
const api = new Proxy({}, { get: (_, name) => name.startsWith('get') ? async (...args) => { state.calls.push([name, ...args]); return name.endsWith('Page') ? { list: [state.row], total: 1 } : state.row } : noWrite })

const evaluate = (source) => {
  const output = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true } }).outputText
  const exports = {}
  const imports = (id) => {
    if (id === 'vue') return Vue
    if (id === 'dayjs') return require('dayjs')
    if (id === '@/utils/dateDisplay') return dateDisplay
    if (id === '@/utils/permission') return { checkPermi: (permissions) => !permissions.some((value) => /attachment|operation-log/.test(value)) }
    if (id === '@/utils') return { generateUUID: () => 'display-only-request' }
    if (id.endsWith('quantity.mjs')) return quantity
    if (id.endsWith('latestRequest.mjs')) return { createLatestRequest }
    if (id.endsWith('confirmProjectAction.mjs')) return { confirmProjectAction }
    if (id.endsWith('reworkDetails.mjs')) return { clearReworkDetailsWhenQualified }
    if (id.endsWith('ProjectReviewRecordPanel.vue')) return { default: loadSfc('src/views/project/shared/ProjectReviewRecordPanel.vue'), __esModule: true }
    if (id.endsWith('.vue')) return { default: Generic, __esModule: true }
    if (id.startsWith('@/api/project/')) return { ProjectAcceptanceApi: api, ProjectAcceptanceApplicationApi: api, ProjectReworkRecordApi: api, ProjectProductInboundApi: api, ProjectProductOutboundApi: api, normalizePositiveLong: (value) => value }
    throw new Error(`Unmapped test dependency: ${id}`)
  }
  const { ref, reactive, computed, watch, onMounted, nextTick } = Vue
  new Function('require', 'exports', 'ref', 'reactive', 'computed', 'watch', 'onMounted', 'nextTick', 'useMessage', output)(imports, exports, ref, reactive, computed, watch, onMounted, nextTick, () => ({ success() {}, warning() {}, error() {}, confirm: noWrite }))
  return exports
}
const dateDisplay = evaluate(readFileSync(new URL('src/utils/dateDisplay.ts', root), 'utf8'))
const loadSfc = (file) => {
  const source = readFileSync(new URL(file, root), 'utf8')
  const { descriptor } = compiler.parse(source, { filename: file })
  const script = compiler.compileScript(descriptor, { id: file, genDefaultAs: '__page' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings, hoistStatic: false } })
  assert.deepEqual(template.errors, [])
  return evaluate(`${script.content}\n${template.code}\n__page.render = render; export default __page`).default
}
const renderer = Vue.createRenderer({
  patchProp(node, key, _old, value) { node.props[key] = value },
  insert(node, parent, anchor = null) { if (node.parent) node.parent.children = node.parent.children.filter((item) => item !== node); node.parent = parent; const index = parent.children.indexOf(anchor); if (index < 0) parent.children.push(node); else parent.children.splice(index, 0, node) },
  remove(node) { if (node.parent) node.parent.children = node.parent.children.filter((item) => item !== node) },
  createElement: (type) => ({ type, props: {}, children: [] }),
  createText: (text) => ({ type: 'text', text, children: [] }),
  createComment: () => ({ type: 'comment', children: [] }),
  setText(node, text) { node.text = text },
  setElementText(node, text) { node.text = text; node.children = [] },
  parentNode: (node) => node.parent,
  nextSibling: () => null,
  setScopeId() {},
  insertStaticContent(content, parent) { const node = { type: 'text', text: content.replace(/<[^>]*>/g, ''), children: [], parent }; parent.children.push(node); return [node, node] }
})
const textOf = (node) => [node.text || '', ...(node.children || []).map(textOf)].join(' ')
const findNode = (node, predicate) => {
  if (predicate(node)) return node
  for (const child of node.children || []) { const result = findNode(child, predicate); if (result) return result }
}
const mount = async (file, row) => {
  state.row = structuredClone(row)
  state.calls = []
  const app = renderer.createApp(loadSfc(`src/views/project/${file}/index.vue`))
  for (const name of ['ContentWrap', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-tag', 'el-button', 'el-alert', 'el-row', 'el-col', 'el-date-picker', 'el-descriptions', 'el-descriptions-item', 'Pagination', 'ProjectSelect', 'CustomFieldsEditor', 'UploadFile', 'el-link', 'el-empty']) app.component(name, Generic)
  app.component('Dialog', Dialog)
  app.component('el-drawer', Dialog)
  app.component('el-table', Table)
  app.component('el-table-column', Column)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const node = { children: [] }
  const vm = app.mount(node)
  await new Promise((resolve) => setImmediate(resolve))
  await vm.$.setupState.openDetail(LARGE_ID)
  await new Promise((resolve) => setImmediate(resolve))
  await Vue.nextTick()
  return { app, node, vm }
}
const base = { id: LARGE_ID, projectId: '9007199254740994', projectName: '转子维修', status: 'qualified', acceptanceNo: 'YS-026', processTaskId: '9007199254740995', processName: '车削', inspectorUserId: '9007199254740996', inspectorUserName: '李检验', batchQty: '2.0000', qualifiedQty: '2.0000', unqualifiedQty: '0.0000', acceptanceType: 'initial', result: 'qualified', acceptanceDate: [2026, 8, 31], remark: '实测合格' }

test('MAT-039/044/045 batch acceptance renders names, source numbers and real inspection facts', async () => {
  const mounted = await mount('quality/acceptance', { ...base, sourceAcceptanceId: '9007199254740997', sourceAcceptanceNo: 'YS-025', reworkId: '9007199254740998', reworkNo: 'FG-025' })
  const text = textOf(mounted.node)
  for (const value of ['车削', '李检验', 'YS-025', 'FG-025', '2026-08-31', '实测合格']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099\d|2026,8,31/)
  assert.ok(state.calls.some(([method, id]) => method === 'getAcceptance' && id === LARGE_ID))
  mounted.app.unmount()
})

test('MAT-045 acceptance application shows actual applicant and inspector times, without BPM', async () => {
  const mounted = await mount('quality/acceptanceApplication', { ...base, status: 'completed', applicantUserId: '9007199254740997', applicantUserName: '王申请', applyTime: [2026, 8, 30, 9, 5, 4], inspectTime: [2026, 8, 31, 10, 6, 7], acceptanceRecordId: '9007199254740998', acceptanceRecordNo: 'YSJL-026', sourceAcceptanceNo: 'SQ-025', reworkNo: 'FG-026' })
  const text = textOf(mounted.node)
  for (const value of ['王申请', '李检验', '2026-08-30 09:05:04', '2026-08-31 10:06:07', 'YSJL-026']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099\d|审批流程|BPM/)
  mounted.app.unmount()
})

for (const [page, field, no] of [['material/inbound', 'inbound', 'RK-026'], ['productOutbound', 'outbound', 'CK-026']]) {
  test(`MAT-039/044/045 ${page} keeps confirmation actor separate from document dates`, async () => {
    const mounted = await mount(page, { id: LARGE_ID, projectId: base.projectId, projectName: base.projectName, [`${field}No`]: no, [`${field}Date`]: [2026, 8, 30], createTime: [2026, 8, 30, 8, 0, 0], status: 'confirmed', confirmUserId: '9007199254740996', confirmUserName: '陈仓管', confirmTime: [2026, 8, 31, 11, 12, 13], items: [{ id: '9007199254740997', materialId: '9007199254740998', materialName: '轴承', productName: '转子', acceptanceRecordId: '9007199254740999', acceptanceNo: 'YS-026', qty: '2.0000' }] })
    const text = textOf(mounted.node)
    for (const value of ['陈仓管', '轴承', '2026-08-30', '2026-08-31 11:12:13']) assert.ok(text.includes(value), value)
    if (field === 'inbound') assert.ok(text.includes('YS-026'))
    assert.doesNotMatch(text, /900719925474099\d|2026,8,3/)
    mounted.app.unmount()
  })
}

test('MAT-039/044 rework renders source numbers and surfaces unknown state and invalid dates', async () => {
  const mounted = await mount('reworkRecord', { id: LARGE_ID, reworkNo: 'FG-026', projectId: base.projectId, projectName: base.projectName, acceptanceId: '9007199254740995', acceptanceNo: 'YS-025', verifyAcceptanceId: '9007199254740996', verifyAcceptanceNo: 'YS-026', status: 'internal_unrecognized', roundNo: 2, startTime: [2026, 8, 30, 9, 1, 2], finishTime: 'bad-date' })
  const text = textOf(mounted.node)
  for (const value of ['YS-025', 'YS-026', '2026-08-30 09:01:02', '日期异常', '未知状态']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099\d|internal_unrecognized/)
  mounted.app.unmount()
})

test('MAT-044 missing associations never fall back to ID and unknown results do not become qualified', async () => {
  const mounted = await mount('quality/acceptance', { ...base, processName: undefined, inspectorUserName: undefined, acceptanceType: 'future_type', result: 'future_result', acceptanceDate: 'invalid' })
  const text = textOf(mounted.node)
  for (const value of ['名称不可用', '未知类型', '未知结果', '日期异常']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099\d|future_type|future_result/)
  mounted.app.unmount()
})

for (const status of ['completed', 'wait_inbound', 'rework_pending']) {
  test(`MAT-045 processed application ${status} explicitly identifies missing inspection history`, async () => {
    const mounted = await mount('quality/acceptanceApplication', { ...base, status, projectName: undefined, inspectorUserId: undefined, inspectorUserName: undefined, inspectTime: undefined, result: undefined, remark: '' })
    const section = findNode(mounted.node, (node) => node.props?.class === 'application-detail__section' && textOf(node).includes('验收处理'))
    assert.ok(section)
    const text = textOf(section)
    for (const value of ['已处理', '未记录检验人', '未记录检验时间', '未记录检验结果', '未提供独立检验意见']) assert.ok(text.includes(value), value)
    assert.ok(textOf(mounted.node).includes('名称不可用'))
    assert.doesNotMatch(text, /待确定|尚未检验|尚无检验意见/)
    mounted.app.unmount()
  })
}

for (const status of ['completed', 'rework_pending']) {
  test(`MAT-045 processed application ${status} preserves real problem description without reclassifying retained applicant remarks`, async () => {
    const remark = '申请人原备注，检验时留空后仍返回'
    const problemDesc = '实测轴径超差 0.12mm'
    const mounted = await mount('quality/acceptanceApplication', { ...base, status, result: 'unqualified', inspectTime: [2026, 8, 31, 10, 6, 7], remark, problemDesc })
    const section = findNode(mounted.node, (node) => node.props?.class === 'application-detail__section' && textOf(node).includes('验收处理'))
    assert.ok(section)
    const text = textOf(section)
    for (const value of ['已处理', '不合格', '李检验', '2026-08-31 10:06:07', '未提供独立检验意见', '问题描述', problemDesc]) assert.ok(text.includes(value), value)
    assert.ok(!text.includes(remark), 'Retained applicant remarks must not appear as inspection opinions')
    const remarkBlock = findNode(mounted.node, (node) => node.props?.class === 'application-detail__block' && textOf(node).includes(remark))
    assert.ok(remarkBlock)
    const label = findNode(remarkBlock, (node) => node.props?.class === 'application-detail__label')
    assert.equal(textOf(label).trim(), '备注')
    assert.ok(textOf(remarkBlock).includes(remark))
    mounted.app.unmount()
  })
}

for (const [status, label] of [['draft', '待提交'], ['submitted', '待检验'], ['processing', '检验处理中']]) {
  test(`MAT-045 pending application ${status} does not relabel applicant remarks as inspection history`, async () => {
    const mounted = await mount('quality/acceptanceApplication', { ...base, status, inspectorUserId: undefined, inspectorUserName: undefined, inspectTime: undefined, result: undefined, remark: '仅申请人填写的说明' })
    const section = findNode(mounted.node, (node) => node.props?.class === 'application-detail__section' && textOf(node).includes('验收处理'))
    assert.ok(section)
    const text = textOf(section)
    for (const value of [label, '检验人待确定', '尚未检验', '尚无检验意见']) assert.ok(text.includes(value), value)
    assert.doesNotMatch(text, /仅申请人填写的说明|已处理|未记录检验人/)
    assert.ok(textOf(mounted.node).includes('仅申请人填写的说明'))
    mounted.app.unmount()
  })
}

test('MAT-045 completed batch acceptance marks absent inspector, date and opinion explicitly', async () => {
  const mounted = await mount('quality/acceptance', { ...base, inspectorUserId: undefined, inspectorUserName: undefined, acceptanceDate: undefined, remark: '' })
  for (const value of ['未记录检验人', '未记录检验日期', '未记录意见']) assert.ok(textOf(mounted.node).includes(value), value)
  mounted.app.unmount()
})

for (const [page, field] of [['material/inbound', 'inbound'], ['productOutbound', 'outbound']]) {
  for (const [status, confirmUserId, actorLabel] of [['confirmed', undefined, '未记录审核人'], ['confirmed', LARGE_ID, '名称不可用'], ['draft', undefined, '处理人待确定']]) {
    test(`MAT-045 ${page} ${status}/${actorLabel} distinguishes missing history from unavailable name`, async () => {
      const mounted = await mount(page, { id: LARGE_ID, projectId: base.projectId, [`${field}No`]: 'WAREHOUSE-026', [`${field}Date`]: '2026-08-31', createTime: '2026-08-31 09:00:00', status, confirmUserId, items: [] })
      const section = findNode(mounted.node, (node) => node.props?.class === 'project-review-record')
      assert.ok(section)
      const text = textOf(section)
      for (const value of [actorLabel, '未记录时间', '未记录意见', status === 'draft' ? '待确认' : confirmUserId ? '已确认' : '确认记录不完整']) assert.ok(text.includes(value), value)
      assert.doesNotMatch(text, /2026-08-31 09:00:00|9007199254740993/)
      assert.ok(textOf(mounted.node).includes('名称不可用'))
      mounted.app.unmount()
    })
  }
}

test('MAT-045 rework distinguishes unfinished action from missing historical finish time', async () => {
  for (const [status, finishLabel, opinionLabel] of [['rectifying', '尚未完成', '尚无完成备注'], ['pending_recheck', '未记录完成时间', '未记录意见']]) {
    const mounted = await mount('reworkRecord', { id: LARGE_ID, reworkNo: 'FG-026', projectId: base.projectId, acceptanceId: '9007199254740995', status, roundNo: 1 })
    for (const value of ['名称不可用', finishLabel, opinionLabel]) assert.ok(textOf(mounted.node).includes(value), value)
    mounted.app.unmount()
  }
})
