import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import * as logController from '../../src/views/project/shared/operationLogPanel.mjs'
import * as attachmentActions from '../../src/views/project/shared/projectAttachmentActions.mjs'
import * as attachmentSession from '../../src/views/project/shared/projectAttachmentListSession.mjs'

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
const businessDisplay = evaluate(read('views/project/shared/businessDisplay.ts'), {})
const planApprovalTypes = evaluate(read('views/project/planApproval/planApprovalTypes.ts'), {})
const printDisplay = evaluate(read('views/project/shared/projectPrintDisplay.ts'), {
  '@/utils/dateDisplay': dateDisplay, './businessDisplay': businessDisplay,
  '../planApproval/planApprovalTypes': planApprovalTypes
})
const host = {
  patchProp: (node, key, _old, value) => { node.props[key] = value },
  insert(node, parent, anchor) {
    if (node.parent) host.remove(node)
    node.parent = parent
    const index = anchor ? parent.children.indexOf(anchor) : -1
    if (index < 0) parent.children.push(node)
    else parent.children.splice(index, 0, node)
  },
  remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null },
  createElement: (type) => ({ type, props: {}, children: [], text: '' }),
  createText: (text) => ({ type: '#text', text, children: [] }),
  createComment: () => ({ type: '#comment', text: '', children: [] }),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  parentNode: (node) => node.parent,
  nextSibling: (node) => node.parent?.children[node.parent.children.indexOf(node) + 1],
  setScopeId() {},
  insertStaticContent() { throw new Error('Unexpected static host operation') }
}
const renderer = Vue.createRenderer(host)
const textOf = (node) => [node.text || '', ...(node.children || []).map(textOf)].join(' ')
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => find(child, predicate))]
const flush = async () => { for (let i = 0; i < 4; i++) { await Promise.resolve(); await Vue.nextTick() } }
const mount = (file, props, imports = {}) => {
  const descriptor = compiler.parse(read(`views/project/shared/${file}.vue`)).descriptor
  // Match the app's Vue auto-imports without replacing component behavior.
  descriptor.scriptSetup.content = `import { ref, reactive, toRefs, computed, watch } from 'vue'\nconst useMessage = () => ({ warning() {}, success() {} })\n${descriptor.scriptSetup.content}`
  const script = compiler.compileScript(descriptor, { id: file, inlineTemplate: true, templateOptions: { compilerOptions: { hoistStatic: false } } })
  const component = evaluate(script.content, {
    vue: Vue,
    '@/utils/dateDisplay': dateDisplay,
    './businessDisplay': businessDisplay,
    './projectPrintDisplay': printDisplay,
    '@/utils/permission': { checkPermi: () => true },
    './operationLogPanel.mjs': logController,
    '@/views/project/shared/projectAttachmentActions.mjs': attachmentActions,
    '@/views/project/shared/projectAttachmentListSession.mjs': attachmentSession,
    'element-plus': { ElMessageBox: {} },
    ...imports
  }).default
  const root = { type: 'root', props: {}, children: [] }
  const app = renderer.createApp(component, props)
  for (const [name, tag] of [['Dialog', 'section'], ['ElButton', 'button'], ['ElLink', 'a'], ['ElForm', 'form'], ['ElFormItem', 'div']]) {
    app.component(name, { setup: (_, { attrs, slots }) => () => Vue.h(tag, attrs, slots.default?.()) })
  }
  for (const name of ['Icon', 'UploadFile', 'Pagination', 'ElSkeleton', 'ElEmpty', 'ElInput', 'ElAlert']) app.component(name, { render: () => null })
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const instance = app.mount(root)
  return { root, instance, app }
}

test('log display uses real names and second-resolution dates without displaying technical keys', async () => {
  const calls = []
  const view = mount('ProjectOperationLogPanel', { projectId: '9007199254740993', objectCode: 'project_work_report', bizId: '9007199254740994' }, {
    '@/api/project/operationLog': { ProjectOperationLogApi: { getPage: async (params) => {
      calls.push(params)
      return { total: 1, list: [{ id: 'hidden-log', bizId: 'hidden-biz', projectId: 'hidden-project', projectName: '装配项目', actionType: 'work_report', actionName: '提交报工', operatorUserId: 'hidden-user', operatorUserName: '张三', operatorDeptId: 'hidden-dept', operatorDeptName: '生产部', operateTime: [2026, 8, 31, 9, 5, 2] }] }
    } } }
  })
  await flush()
  const text = textOf(view.root)
  for (const value of ['张三', '生产部', '装配项目', '提交报工', '2026-08-31 09:05:02']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /hidden-|900719925474099|work_report|2026,8|业务 ID|日志 ID|操作人 ID/)
  assert.equal(calls[0].bizId, '9007199254740994')
  assert.equal(calls[0].projectId, '9007199254740993')
  view.app.unmount()
})

test('log missing names and malformed nonempty time are explicit', async () => {
  const view = mount('ProjectOperationLogPanel', { scope: { type: 'project', projectId: 'project' } }, {
    '@/api/project/operationLog': { ProjectOperationLogApi: { getProjectPage: async () => ({ total: 1, list: [{ id: 'log', operatorUserId: 'user', operatorDeptId: 'dept', projectId: 'project', actionName: '', actionType: 'unmapped', operateTime: 'invalid' }] }) } }
  })
  await flush()
  assert.match(textOf(view.root), /名称不可用/)
  assert.match(textOf(view.root), /日期异常/)
  assert.match(textOf(view.root), /业务操作/)
  assert.doesNotMatch(textOf(view.root), /invalid|unmapped/)
  view.app.unmount()
})

test('every log scope displays actual document number then description without replacing query identifiers', async () => {
  const cases = [
    [{ scope: { type: 'project', projectId: '9007199254740993' } }, 'getProjectPage', { projectId: '9007199254740993' }],
    [{ scope: { type: 'contract', contractId: '9007199254740994' } }, 'getContractPage', { contractId: '9007199254740994' }],
    [{ projectId: '9007199254740993', objectCode: 'project_work_report', bizId: '9007199254740995' }, 'getPage', { projectId: '9007199254740993', objectCode: 'project_work_report', bizId: '9007199254740995' }]
  ]
  for (const [props, method, params] of cases) {
    const calls = []
    const view = mount('ProjectOperationLogPanel', props, {
      '@/api/project/operationLog': { ProjectOperationLogApi: { [method]: async (request) => {
        calls.push(request)
        return { total: 4, list: [
          { id: 'number-row', bizId: 'hidden-number-id', bizNo: 'BG-20260831', bizDescription: '不应覆盖单号的描述' },
          { id: 'description-row', bizId: 'hidden-description-id', bizNo: '', bizDescription: '车床工序报工' },
          { id: 'missing-row', bizId: 'hidden-missing-id', bizNo: null, bizDescription: null },
          { id: 'empty-row', bizId: null }
        ] }
      } } }
    })
    await flush()
    const documentFields = find(view.root, (node) => node.type === 'dt' && textOf(node).trim() === '业务单据')
      .map((node) => textOf(node.parent.children.find((child) => child.type === 'dd')).trim())
    assert.deepEqual(documentFields, ['BG-20260831', '车床工序报工', '名称不可用', '—'])
    assert.doesNotMatch(textOf(view.root), /hidden-|900719925474099|不应覆盖单号的描述/)
    assert.deepEqual(calls, [{ pageNo: 1, pageSize: 20, ...params }])
    view.app.unmount()
  }
})

test('attachment names replace IDs while original file URLs and object query remain intact', async () => {
  const calls = []
  const fileUrl = 'https://example.test/files/opaque-key.pdf'
  const view = mount('ProjectAttachmentPanel', { objectCode: 'project_work_report', bizId: '9007199254740993' }, {
    '@/api/project/attachment': { ProjectAttachmentApi: { list: async (...params) => {
      calls.push(params)
      return [{ id: 'hidden-attachment', bizId: 'hidden-biz', uploadUserId: 'hidden-user', uploadUserName: '李四', fileName: '图纸.pdf', fileUrl, uploadTime: '2026/8/31 10:06:03' }]
    } } }
  })
  await flush()
  const text = textOf(view.root)
  assert.match(text, /李四/)
  assert.match(text, /2026-08-31 10:06:03/)
  assert.doesNotMatch(text, /hidden-|业务 ID|上传人 ID/)
  assert.deepEqual(calls, [['project_work_report', '9007199254740993']])
  const links = find(view.root, (n) => n.type === 'a')
  assert.equal(links.length, 2)
  assert.ok(links.every((n) => n.props.href === fileUrl))
  view.app.unmount()
})

test('attachment invalid upload time is not disguised by a valid create time and absent user names are explicit', async () => {
  const view = mount('ProjectAttachmentPanel', { objectCode: 'project_work_report', bizId: 'document' }, {
    '@/api/project/attachment': { ProjectAttachmentApi: { list: async () => [
      { id: 'one', uploadUserId: 'hidden-user', fileName: '图纸.pdf', fileUrl: '/one.pdf', uploadTime: 'bad-time', createTime: '2026/8/31 10:06:03' },
      { id: 'two', fileName: '清单.pdf', fileUrl: '/two.pdf', uploadTime: null, createTime: [2026, 8, 31, 11, 7, 4] }
    ] } }
  })
  await flush()
  const text = textOf(view.root)
  assert.match(text, /名称不可用/)
  assert.match(text, /日期异常/)
  assert.match(text, /2026-08-31 11:07:04/)
  assert.doesNotMatch(text, /hidden-user|bad-time|10:06:03/)
  view.app.unmount()
})

const preview = (fields, objectCode = 'project_plan_approval', labels = {}) => ({ fields, labels, objectCode })
test('print converts known dates and enums, hides primary keys and resolves only supplied related names', () => {
  const fields = { id: 'hidden-id', bizId: 'hidden-biz', projectId: 'hidden-project', projectName: '装配项目', applicantUserId: 'hidden-user', applicantDeptId: null, submitTime: [2026, 8, 31, 9, 5, 2], approveTime: 'bad-date', status: 'approved', planType: '自由计划', costType: 'labor', sourceType: 'work_report' }
  const original = structuredClone(fields)
  const rows = printDisplay.createPrintPreviewRows(preview(fields))
  const values = JSON.stringify(rows)
  for (const value of ['装配项目', '名称不可用', '2026-08-31 09:05:02', '日期异常', '已通过', '自由计划', '人工', '报工']) assert.ok(values.includes(value), value)
  assert.doesNotMatch(values, /hidden-|bad-date|work_report|\[2026,8,31/)
  assert.equal(rows.filter((row) => row.label === '项目名称').length, 1)
  assert.deepEqual(fields, original)
})

test('nested fixed fields retain semantics while custom fields are never guessed from their names or arrays', () => {
  const rows = printDisplay.createPrintPreviewRows(preview({
    items: [{ id: 'hidden-detail', materialId: 'hidden-material', materialName: '钢板', occurDate: [2026, 8, 31], quantity: '3.5' }],
    'custom.values': [2026, 8, 31],
    'custom.strings': ['2026', '8', '31'],
    'custom.createTime': '2026/8/31',
    'custom.data': { status: 'pending', id: '用户自定义编号' },
    externalBusinessId: '业务编号-01'
  }))
  const values = JSON.stringify(rows)
  assert.match(values, /钢板/)
  assert.match(values, /2026-08-31/)
  assert.doesNotMatch(values, /hidden-detail|hidden-material/)
  assert.deepEqual(rows.find((row) => row.key === 'custom.values').items.map((item) => item.value), ['2026', '8', '31'])
  assert.deepEqual(rows.find((row) => row.key === 'custom.strings').items.map((item) => item.value), ['2026', '8', '31'])
  assert.equal(rows.find((row) => row.key === 'custom.createTime').value, '2026/8/31')
  assert.equal(rows.find((row) => row.key === 'externalBusinessId').value, '业务编号-01')
  assert.match(values, /pending|用户自定义编号/)
})

test('print statuses depend on document semantics and unknown controlled values stay explicit', () => {
  for (const [objectCode, status, expected] of [
    ['project_plan_approval', 'processing', '审批中'], ['project_acceptance_record', 'processing', '验收中'],
    ['project_outsourcing_order', 'RELEASED', '已下达'], ['project_rework_record', 'rectifying', '整改中'],
    ['project_product_inbound', 'mystery', '未知状态']
  ]) assert.equal(printDisplay.createPrintPreviewRows(preview({ status }, objectCode))[0].value, expected)
  assert.equal(printDisplay.createPrintPreviewRows(preview({ planType: 'expense' }))[0].value, '费用')
  assert.equal(printDisplay.createPrintPreviewRows(preview({ planType: 'cost' }))[0].value, 'cost')
})

test('print dialog renders formatted rows and uses the original ID for preview requests', async () => {
  const calls = []
  const view = mount('ProjectPrintPreviewDialog', { objectCode: 'project_plan_approval', bizId: '9007199254740993' }, {
    '@/api/project/printTemplate': { ProjectPrintApi: { preview: async (...params) => { calls.push(params); return { ...preview({ planNo: 'JH-01', submitTime: [2026, 8, 31, 9, 5, 2], applicantUserId: 'hidden-user' }), bizId: '9007199254740993' } } } }
  })
  view.instance.open()
  await flush()
  const text = textOf(view.root)
  assert.match(text, /JH-01/)
  assert.match(text, /2026-08-31 09:05:02/)
  assert.match(text, /名称不可用/)
  assert.doesNotMatch(text, /9007199254740993|hidden-user|业务 ID/)
  assert.deepEqual(calls, [['project_plan_approval', '9007199254740993']])
  view.app.unmount()
})
