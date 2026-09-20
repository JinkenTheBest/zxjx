import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import { createLatestRequest } from '../../src/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '../../src/views/project/shared/confirmProjectAction.mjs'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const root = new URL('../../src/', import.meta.url)
const read = (file) => readFileSync(new URL(file, root), 'utf8')
const LARGE_ID = '9007199254740993'
const state = { row: {}, calls: [] }
const Generic = Vue.defineComponent({ setup: (_, { slots }) => () => Vue.h('div', slots.default?.()) })
const Dialog = Vue.defineComponent({ props: ['modelValue'], setup: (props, { slots }) => () => props.modelValue ? Vue.h('section', [slots.title?.(), slots.default?.()]) : null })
const Table = Vue.defineComponent({ props: ['data'], setup(props, { slots }) { Vue.provide('rows', props); return () => Vue.h('div', slots.default?.()) } })
const Column = Vue.defineComponent({ props: ['prop', 'formatter', 'type'], setup(props, { slots }) { const table = Vue.inject('rows'); return () => Vue.h('div', { 'data-column': props.prop }, (table?.data || []).map((row, index) => slots.default?.({ row, $index: index }) ?? (props.type === 'index' ? String(index + 1) : props.formatter ? props.formatter(row) : String(row[props.prop] ?? '')))) } })
const noWrite = () => { throw new Error('Display tests must not invoke business writes') }
const api = new Proxy({}, { get: (_, name) => name.startsWith('get') ? async (...args) => { state.calls.push([name, ...args]); return name.endsWith('Page') ? { list: [state.row], total: 1 } : state.row } : noWrite })
const evaluate = (source) => {
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true } }).outputText
  const exports = {}
  const imports = (id) => {
    if (id === 'vue') return Vue
    if (id === '@/utils/dateDisplay') return dates
    if (id === './display') return dispatch
    if (id === '@/utils/permission') return { checkPermi: (values) => !values.some((value) => /operation-log|attachment/.test(value)) }
    if (id === '@/utils') return { generateUUID: () => 'display-only-request' }
    if (id === '@/store/modules/user') return { useUserStore: () => ({ getUser: { id: '45', deptId: '46' } }) }
    if (id === '@/api/system/user') return { getSimpleUserList: async () => [] }
    if (id === '@/api/system/dept') return { getSimpleDeptList: async () => [] }
    if (id.endsWith('latestRequest.mjs')) return { createLatestRequest }
    if (id.endsWith('confirmProjectAction.mjs')) return { confirmProjectAction }
    if (id.endsWith('ProjectReviewRecordPanel.vue')) return { default: loadSfc('views/project/shared/ProjectReviewRecordPanel.vue'), __esModule: true }
    if (id.endsWith('.vue')) return { default: Generic, __esModule: true }
    if (id.startsWith('@/api/project/')) return { ProjectTechnicalPrepareApi: api, ProjectProcessTaskApi: api, ProjectProcessTemplateApi: api, ProjectWorkReportApi: api, ProjectDispatchHistoryApi: api, ProjectProcessHandoverApi: api, ProjectAttachmentApi: api, normalizePositiveLong: (value) => value, getTechnicalDrawings: (row) => row.drawingFiles ?? [] }
    throw new Error(`Unmapped dependency: ${id}`)
  }
  const { ref, reactive, computed, watch, onMounted, nextTick } = Vue
  new Function('require', 'exports', 'ref', 'reactive', 'computed', 'watch', 'onMounted', 'nextTick', 'useMessage', code)(imports, exports, ref, reactive, computed, watch, onMounted, nextTick, () => ({ success() {}, warning() {}, error() {}, confirm: noWrite }))
  return exports
}
const dates = evaluate(read('utils/dateDisplay.ts'))
const dispatch = evaluate(read('views/project/dispatchHistory/display.ts'))
const loadSfc = (file) => {
  const { descriptor } = compiler.parse(read(file), { filename: file })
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
  parentNode: (node) => node.parent, nextSibling: () => null, setScopeId() {},
  insertStaticContent(content, parent) { const node = { type: 'text', text: content.replace(/<[^>]*>/g, ''), children: [], parent }; parent.children.push(node); return [node, node] }
})
const textOf = (node) => [node.text || '', ...(node.children || []).map(textOf)].join(' ')
const findNodes = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => findNodes(child, predicate))]
const mount = async (page, row) => {
  state.row = structuredClone(row); state.calls = []
  const app = renderer.createApp(loadSfc(`views/project/${page}/index.vue`))
  for (const name of ['ContentWrap', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-tag', 'el-button', 'el-alert', 'el-date-picker', 'Pagination', 'ProjectSelect', 'CustomFieldsEditor', 'UploadFile', 'el-link']) app.component(name, Generic)
  app.component('Dialog', Dialog); app.component('el-table', Table); app.component('el-table-column', Column)
  app.directive('loading', {}); app.directive('hasPermi', {})
  const node = { children: [] }; const vm = app.mount(node)
  await new Promise((resolve) => setImmediate(resolve))
  if (page !== 'process/handover') await vm.$.setupState.openDetail(page === 'processTask' ? row : row.id)
  await new Promise((resolve) => setImmediate(resolve)); await Vue.nextTick()
  return { app, node, vm }
}
const base = { id: LARGE_ID, projectId: '9007199254740994', projectName: '转子维修', processTaskId: '9007199254740995', processName: '车削', createTime: [2026, 8, 31, 9, 5, 2] }
const check = (mounted, values) => {
  const text = textOf(mounted.node)
  for (const value of values) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099\d|2026,8,31|internal_unknown/)
  mounted.app.unmount()
}

test('MAT-039/044/045 technical confirmation uses actual actor/time, not the technical owner or ordinary remark', async () => {
  const mounted = await mount('technicalPrepare', { ...base, prepareNo: 'JS-026', technicalOwnerUserId: '9007199254740996', technicalOwnerUserName: '王技术', confirmUserId: '9007199254740997', confirmUserName: '李确认', confirmTime: [2026, 8, 31, 10, 6, 3], status: 'confirmed', remark: '普通备注' })
  const records = mounted.vm.$.setupState.reviewRecords
  assert.equal(records[0].actorName, '李确认')
  assert.equal(records[0].reason, '未提供确认意见')
  check(mounted, ['王技术', '李确认', '2026-08-31 10:06:03', '未提供确认意见', '已确认'])
})

test('MAT-045 technical confirmation renders the exact confirmation reason independently of ordinary remarks', async () => {
  const mounted = await mount('technicalPrepare', { ...base, prepareNo: 'JS-026', status: 'confirmed', confirmUserId: LARGE_ID, confirmUserName: '李确认', confirmTime: [2026, 8, 31, 10, 6, 3], confirmReason: '图纸及工艺核对无误', remark: '普通备注', returnReason: '历史退回说明' })
  assert.equal(mounted.vm.$.setupState.reviewRecords[0].reason, '图纸及工艺核对无误')
  check(mounted, ['图纸及工艺核对无误', '李确认', '2026-08-31 10:06:03'])
})

test('MAT-045 absent confirmation response reason does not assert that history was never recorded', async () => {
  for (const confirmReason of [null, '', '  ']) {
    const mounted = await mount('technicalPrepare', { ...base, prepareNo: 'JS-026', status: 'confirmed', confirmReason, remark: '普通备注' })
    assert.equal(mounted.vm.$.setupState.reviewRecords[0].reason, '未提供确认意见')
    assert.doesNotMatch(textOf(mounted.node), /未记录意见/)
    check(mounted, ['未提供确认意见'])
  }
})

test('MAT-044 technical returned history does not invent the reviewer or confirmation time', async () => {
  const mounted = await mount('technicalPrepare', { ...base, prepareNo: 'JS-026', status: 'returned', returnReason: '补充图纸' })
  check(mounted, ['已退回', '补充图纸', '未记录审核人', '未记录时间'])
})

test('MAT-039/044 process task shows response names and dates without template keys', async () => {
  const mounted = await mount('processTask', { ...base, processCode: 'CUT', status: 'internal_unknown', ownerUserId: '9007199254740996', ownerUserName: '张师傅', ownerDeptId: '9007199254740997', ownerDeptName: '机加工', templateId: '9007199254740998', templateItemId: '9007199254740999', planStartDate: [2026, 8, 31], planFinishDate: '2026/9/1', startTime: 'bad-time', finishTime: null, customData: { 自由内容: 'pending' } })
  assert.ok(state.calls.some(([method, id]) => method === 'getProcessTask' && id === LARGE_ID))
  check(mounted, ['张师傅', '机加工', '2026-08-31', '2026-09-01', '时间异常', '未知状态', 'pending'])
})

test('MAT-039/044 work report never calls a technical key its business number', async () => {
  const mounted = await mount('workReport', { ...base, status: 'normal', reportUserId: '9007199254740996', reportUserName: '王报工', reportDeptId: '9007199254740997', reportDeptName: '生产一部', reportDate: [2026, 8, 31], reportContent: '已完成精加工' })
  assert.doesNotMatch(textOf(mounted.node), /报工单号/)
  check(mounted, ['车削', '王报工', '生产一部', '2026-08-31', '2026-08-31 09:05:02'])
})

test('MAT-039/044/045 handover retains review round, actual reviewer, time and both explanations', async () => {
  const mounted = await mount('process/handover', { ...base, previousTaskId: '9007199254740996', previousTaskName: '车削', nextTaskId: '9007199254740997', nextTaskName: '装配', submittedBy: '9007199254740998', submittedByName: '张师傅', reviewerUserId: '9007199254740999', reviewerUserName: '陈审核', submittedAt: [2026, 8, 31, 8, 0, 1], reviewedAt: [2026, 8, 31, 9, 1, 2], status: 'rejected', reviewRound: 2, reviewRemark: '请复核尺寸', rejectReason: '尺寸超差', attachmentUrls: [] })
  check(mounted, ['车削', '装配', '张师傅', '陈审核', '第 2 轮交接审核', '已驳回', '2026-08-31 09:01:02', '请复核尺寸', '尺寸超差'])
})

test('MAT-044 dispatch snapshots preserve stored names, explicit dates and unknown states without raw keys', async () => {
  const snapshot = { id: LARGE_ID, templateId: LARGE_ID, ownerUserId: '21', ownerDeptId: '22', processName: '车削', status: 'internal_unknown', planStartDate: [2026, 8, 31], startTime: 'not-time', customData: { 自由数组: [2026, 8, 31], 状态原文: 'pending' } }
  const row = { ...base, actionType: 'reassign', fromOwnerUserId: '21', fromOwnerUserName: '原师傅', fromOwnerDeptId: '22', fromOwnerDeptName: '原部门', toOwnerUserId: '23', toOwnerUserName: '新师傅', toOwnerDeptId: '24', toOwnerDeptName: '新部门', operatorUserId: LARGE_ID, operatorUserName: '调度员', operateTime: [2026, 8, 31, 12, 13, 14], beforeSnapshot: snapshot, afterSnapshot: { ...snapshot, ownerUserId: '23', ownerDeptId: '24', status: 'pending' } }
  const entries = dispatch.getSnapshotEntries(snapshot, row, 'before')
  assert.ok(entries.some((entry) => entry.label === '责任人' && entry.value === '原师傅'))
  assert.ok(entries.some((entry) => entry.label === '自定义字段' && entry.value.includes('2026、8、31') && entry.value.includes('pending')))
  const mounted = await mount('dispatchHistory', row)
  check(mounted, ['原师傅', '原部门', '新师傅', '新部门', '调度员', '未知状态', '时间异常', '2026-08-31 12:13:14'])
})

test('MAT-044 supplement snapshot does not replace original owner, and missing names never expose IDs', () => {
  const row = { actionType: 'supplement', fromOwnerUserId: '21', fromOwnerUserName: '主责师傅', toOwnerUserId: '23', toOwnerUserName: '补派师傅' }
  const entries = dispatch.getSnapshotEntries({ ownerUserId: '21', supplementOwnerUserId: '23', mysteryId: LARGE_ID }, row, 'after')
  assert.ok(entries.some((entry) => entry.label === '责任人' && entry.value === '主责师傅'))
  assert.ok(entries.some((entry) => entry.label === '补派责任人' && entry.value === '补派师傅'))
  assert.doesNotMatch(JSON.stringify(entries), /mysteryId|9007199254740993/)
  assert.equal(dispatch.getSnapshotEntries({ ownerUserId: '99' }, row, 'before')[0].value, '名称不可用')
})

test('MAT-044 unknown snapshot keys and malformed scalar fields cannot expose technical records', () => {
  const entries = dispatch.getSnapshotEntries(JSON.parse('{"__proto__":{"id":"9007199254740993"},"status":"constructor","processName":{"id":"9007199254740993"}}'), {}, 'before')
  assert.deepEqual(entries, [
    { key: 'status', label: '任务状态', value: '未知状态' },
    { key: 'processName', label: '工序名称', value: '快照格式异常' }
  ])
})

test('MAT-044 process template relation shows its name or an explicit missing relation value', async () => {
  for (const [templateId, templateName, expected] of [
    [LARGE_ID, '转子维修标准工序', '转子维修标准工序'],
    [LARGE_ID, '  ', '名称不可用'],
    [undefined, undefined, '—']
  ]) {
    const mounted = await mount('processTask', { ...base, status: 'pending', processCode: 'CUT', templateId, templateName })
    const field = findNodes(mounted.node, (node) => node.type === 'dt' && textOf(node).trim() === '工序模板')[0]
    assert.ok(field, '工序模板关联行必须保留')
    assert.equal(textOf(field.parent.children.find((child) => child.type === 'dd')).trim(), expected)
    assert.doesNotMatch(textOf(mounted.node), /9007199254740993/)
    mounted.app.unmount()
  }
})

test('MAT-044 every production project column and detail names missing project relations explicitly', async () => {
  for (const page of ['technicalPrepare', 'processTask', 'workReport', 'dispatchHistory', 'process/handover']) {
    const mounted = await mount(page, { ...base, projectName: '  ', status: 'pending', processCode: 'CUT', prepareNo: 'JS-026', reviewRound: 1, actionType: 'dispatch' })
    const column = findNodes(mounted.node, (node) => node.props?.['data-column'] === 'projectName')[0]
    assert.ok(column, `${page}: project column`)
    assert.equal(textOf(column).trim(), '名称不可用', page)
    if (page === 'technicalPrepare') {
      assert.match(textOf(mounted.node), /项目名称 ·\s*名称不可用/)
    } else if (page !== 'process/handover') {
      const field = findNodes(mounted.node, (node) => node.type === 'dt' && textOf(node).trim() === '项目名称')[0]
      assert.equal(textOf(field.parent.children.find((child) => child.type === 'dd')).trim(), '名称不可用', page)
    }
    mounted.app.unmount()
  }
})

test('MAT-045 review records distinguish a missing name from an absent historical actor', async () => {
  for (const page of ['technicalPrepare', 'process/handover']) {
    for (const actorId of [LARGE_ID, undefined]) {
      const row = { ...base, status: page === 'technicalPrepare' ? 'confirmed' : 'approved', prepareNo: 'JS-026', reviewRound: 1, confirmUserId: actorId, confirmUserName: ' ', reviewerUserId: actorId, reviewerUserName: ' ' }
      const mounted = await mount(page, row)
      const records = page === 'technicalPrepare' ? mounted.vm.$.setupState.reviewRecords : mounted.vm.$.setupState.getReviewRecords(row)
      assert.equal(records[0].actorName, actorId ? '名称不可用' : undefined)
      assert.match(textOf(mounted.node), actorId ? /审核人：\s*名称不可用/ : /审核人：\s*未记录审核人/)
      mounted.app.unmount()
    }
  }
})
