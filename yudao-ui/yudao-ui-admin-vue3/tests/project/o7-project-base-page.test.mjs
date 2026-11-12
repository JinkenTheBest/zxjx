import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, inject, nextTick, provide } from 'vue'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const postcss = require('postcss')
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const pageFile = path.join(appRoot, 'src/views/project/base/index.vue')
const pageId = '\0pc-project-base-page:' + pageFile
const virtualIds = {
  vue: '@pc-project-base-vue',
  element: '@pc-project-base-element',
  permission: '@pc-project-base-permission',
  api: '@pc-project-base-api',
  latestRequest: '@pc-project-base-latest-request',
  operationLog: '@pc-project-base-operation-log'
}

const LARGE_PROJECT_ID = '9007199254740993'
const LARGE_OWNER_ID = '9007199254740995'
const state = {
  permissions: new Set(),
  pageCalls: [],
  pageQueue: [],
  detailCalls: [],
  detailQueue: [],
  createCalls: [],
  updateCalls: [],
  list: [],
  detail: undefined,
  messages: [],
  formResetCount: 0
}

const resetState = () => {
  state.permissions = new Set()
  state.pageCalls = []
  state.pageQueue = []
  state.detailCalls = []
  state.detailQueue = []
  state.createCalls = []
  state.updateCalls = []
  state.list = [{
    id: LARGE_PROJECT_ID,
    projectCode: 'PJ-HIGH',
    projectName: '高位项目',
    projectType: 'REPAIR',
    customerName: '客户',
    productName: '液压支架',
    specModel: 'ZY6800',
    productQty: '10.0000',
    productUnit: '台',
    ownerUserId: LARGE_OWNER_ID,
    ownerUserName: '项目负责人甲',
    ownerDeptId: '9007199254740997',
    ownerDeptName: '生产一部',
    status: 'draft',
    contractAmount: '120000.00',
    receivedAmount: '30000.00',
    totalCostAmount: '65000.00',
    profitAmount: '55000.00',
    profitRate: '0.4583',
    progressPercent: '35.5000',
    planFinishDate: '2026-12-31',
    customData: { source: 'fixture' },
    remark: '历史备注',
    createTime: '2026-08-21 10:00:00'
  }]
  state.detail = { ...state.list[0] }
  state.messages = []
  state.formResetCount = 0
}

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/base': virtualIds.api,
    '@/utils/permission': virtualIds.permission,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latestRequest,
    '@/views/project/shared/ProjectOperationLogPanel.vue': virtualIds.operationLog
  })) source = source.replaceAll(`'${from}'`, `'${to}'`)
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const script = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-project-base-page-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(virtualIds).includes(id)) return id
    if (id === '@/utils/dateDisplay') return path.join(appRoot, 'src/utils/dateDisplay.ts').replaceAll('\\', '/')
    if (id === '@/views/project/shared/businessDisplay') return path.join(appRoot, 'src/views/project/shared/businessDisplay.ts').replaceAll('\\', '/')
    if (id.endsWith('/project/base/index.vue')) return pageId
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) return `export const useMessage = () => ({
      success: (message) => globalThis.__projectBase.messages.push(['success', message]),
      warning: (message) => globalThis.__projectBase.messages.push(['warning', message]),
      error: (message) => globalThis.__projectBase.messages.push(['error', message])
    })`
    if (id === virtualIds.permission) return `export const checkPermi = (permissions) => globalThis.__projectBase.permissions.has(permissions[0])`
    if (id === virtualIds.latestRequest) return readFile(path.join(appRoot, 'src/views/project/foundation/latestRequest.mjs'), 'utf8')
    if (id === virtualIds.operationLog) return `export default {}`
    if (id === virtualIds.api) return `export const ProjectBaseApi = {
      getProjectPage: async (params) => {
        const state = globalThis.__projectBase
        state.pageCalls.push({ ...params })
        if (state.pageQueue.length) return await state.pageQueue.shift()
        return { list: state.list, total: state.list.length }
      },
      getProject: async (id) => {
        const state = globalThis.__projectBase
        state.detailCalls.push(id)
        if (state.detailQueue.length) return await state.detailQueue.shift()
        return state.detail
      },
      createProject: async (data) => {
        const state = globalThis.__projectBase
        state.createCalls.push(data)
        return '${LARGE_PROJECT_ID}'
      },
      updateProject: async (data) => {
        const state = globalThis.__projectBase
        state.updateCalls.push(data)
        return true
      }
    }`
    if (id === pageId) return compilePage()
    return undefined
  }
}

const TABLE_ROWS = Symbol('project-base-table-rows')
const hostOperations = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), props: {}, children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, props: {}, children: [], parent: null } },
  setText(node, text) { node.text = String(text) },
  setElementText(element, text) { element.text = String(text) },
  parentNode(element) { return element.parent },
  nextSibling() { return null },
  querySelector() { return null },
  setScopeId() {},
  cloneNode(element) { return { ...element } },
  insertStaticContent() { return [] }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  props: { error: String },
  setup(props, context) {
    return () => h('div', context.attrs, [context.slots.default?.(), props.error ? h('span', { role: 'alert' }, props.error) : null])
  }
})
const DescriptionsItemStub = defineComponent({
  inheritAttrs: false,
  props: { label: String },
  setup(props, context) {
    return () => h('div', { ...context.attrs, 'data-description-label': props.label }, [props.label, context.slots.default?.()])
  }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) { return () => h('button', { ...context.attrs, disabled: props.disabled, loading: props.loading }, context.slots.default?.()) }
})
const InputStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number, Array], default: '' } },
  setup(props, context) { return () => h('input', { ...context.attrs, value: props.modelValue }) }
})
const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      resetFields: () => { globalThis.__projectBase.formResetCount += 1 },
      clearValidate: () => undefined,
      validate: async () => undefined
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const TableStub = defineComponent({
  inheritAttrs: false,
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) { provide(TABLE_ROWS, props); return () => h('div', { class: 'el-table' }, context.slots.default?.()) }
})
const TableColumnStub = defineComponent({
  inheritAttrs: false,
  props: { sortable: { type: [Boolean, String], default: false } },
  setup(props, context) {
    const table = inject(TABLE_ROWS)
    return () => h('div', {
      class: 'el-table-column',
      'data-sortable': props.sortable ? 'true' : 'false'
    }, (table?.data || []).map((row) => context.slots.default?.({ row })))
  }
})
const DialogStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: Boolean, title: String },
  setup(props, context) { return () => props.modelValue ? h('section', { 'data-dialog': props.title }, [context.slots.default?.(), context.slots.footer?.()]) : null }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  props: { title: String },
  setup(props, context) { return () => h('div', { ...context.attrs, role: 'alert' }, props.title) }
})

const findNodes = (node, predicate) => {
  const matches = []
  const walk = (current) => { if (predicate(current)) matches.push(current); for (const child of current.children || []) walk(child) }
  walk(node)
  return matches
}
const findButton = (root, dataTest) => {
  const button = findNodes(root, (node) => node.type === 'button' && node.props['data-test'] === dataTest)[0]
  assert.ok(button, `expected button ${dataTest}`)
  return button
}
const setField = (root, field, value) => {
  const input = findNodes(root, (node) => (node.type === 'input' || node.type === 'select') && node.props['data-field'] === field)[0]
  assert.ok(input, `expected input ${field}`)
  input.props['onUpdate:modelValue']?.(value)
}
const collectText = (node) => {
  const text = []
  const walk = (current) => { if (current.text) text.push(current.text); for (const child of current.children || []) walk(child) }
  walk(node)
  return text.join(' ')
}
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }

let server
let renderer
let page
const mountPage = () => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'el-form-item', 'el-option', 'el-descriptions', 'Pagination', 'Icon', 'el-row', 'el-col']) app.component(name, GenericStub)
  app.component('el-descriptions-item', DescriptionsItemStub)
  for (const name of ['el-alert', 'ElAlert', 'el-tag', 'ElTag']) app.component(name, AlertStub)
  for (const name of ['el-input', 'el-input-number', 'el-select', 'el-date-picker']) app.component(name, InputStub)
  for (const name of ['el-form', 'ElForm']) app.component(name, FormStub)
  for (const name of ['el-table', 'ElTable']) app.component(name, TableStub)
  for (const name of ['el-table-column', 'ElTableColumn']) app.component(name, TableColumnStub)
  for (const name of ['el-button', 'ElButton']) app.component(name, ButtonStub)
  for (const name of ['Dialog', 'el-dialog']) app.component(name, DialogStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  app.config.errorHandler = (error) => { throw error }
  const root = { type: 'root', props: {}, children: [], parent: null }
  app.mount(root)
  return { app, root }
}

before(async () => {
  globalThis.__projectBase = state
  server = await createServer({ appType: 'custom', configFile: false, mode: 'test', plugins: [virtualPlugin], root: appRoot, server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server.close() })
beforeEach(() => { resetState() })

test('project create form validates type and amount and submits the complete writable payload', async () => {
  state.permissions = new Set(['project:base:query', 'project:base:create'])
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, 'project-create').props.onClick()
  await flush()
  setField(mounted.root, 'projectName', '维修项目')
  setField(mounted.root, 'customerName', '客户 A')
  setField(mounted.root, 'productName', '液压支架')
  setField(mounted.root, 'specModel', 'ZY6800')
  setField(mounted.root, 'productQty', '10.0000')
  setField(mounted.root, 'productUnit', '台')
  setField(mounted.root, 'contractAmount', '0')
  findButton(mounted.root, 'project-submit').props.onClick()
  await flush()
  assert.equal(state.createCalls.length, 0)
  assert.match(collectText(mounted.root), /请选择项目类型（维修或制作）/)
  assert.match(collectText(mounted.root), /合同金额必须是大于 0 且最多两位小数的正数/)

  setField(mounted.root, 'contractAmount', '1.234')
  findButton(mounted.root, 'project-submit').props.onClick()
  await flush()
  assert.equal(state.createCalls.length, 0)
  assert.match(collectText(mounted.root), /合同金额必须是大于 0 且最多两位小数的正数/)

  setField(mounted.root, 'projectType', 'REPAIR')
  setField(mounted.root, 'contractAmount', '120000.10')
  setField(mounted.root, 'planFinishDate', '2026-12-31')
  setField(mounted.root, 'customData', '{"source":"pc"}')
  setField(mounted.root, 'remark', '项目备注')
  findButton(mounted.root, 'project-submit').props.onClick()
  await flush()
  assert.deepEqual(state.createCalls[0], {
    projectName: '维修项目',
    projectType: 'REPAIR',
    customerName: '客户 A',
    productName: '液压支架',
    specModel: 'ZY6800',
    productQty: '10.0000',
    productUnit: '台',
    status: 'draft',
    startDate: undefined,
    planFinishDate: '2026-12-31',
    contractAmount: '120000.10',
    customData: { source: 'pc' },
    remark: '项目备注'
  })
})

test('project system fields are read-only in the form and visible in detail', async () => {
  state.permissions = new Set(['project:base:query', 'project:base:create'])
  const mounted = mountPage()
  await flush()

  findButton(mounted.root, `project-detail-${LARGE_PROJECT_ID}`).props.onClick()
  await flush()
  const detailText = collectText(mounted.root)
  for (const value of ['项目类型', '维修', '负责人', '项目负责人甲', '所属部门', '生产一部', '创建时间', '2026-08-21 10:00:00']) {
    assert.match(detailText, new RegExp(value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')))
  }
  assert.doesNotMatch(detailText, new RegExp(`${LARGE_OWNER_ID}|9007199254740997`))

  findButton(mounted.root, 'project-create').props.onClick()
  await flush()
  assert.equal(findNodes(mounted.root, (node) => node.type === 'input' && node.props.placeholder === '可留空，由系统自动生成').length, 0)
  assert.equal(findNodes(mounted.root, (node) => node.props['data-field'] === 'status').length, 0)
})

test('project edit keeps high string id and omits system-derived fields from update payload', async () => {
  state.permissions = new Set(['project:base:query', 'project:base:update'])
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, `project-edit-${LARGE_PROJECT_ID}`).props.onClick()
  await flush()
  assert.equal(state.detailCalls.at(-1), LARGE_PROJECT_ID)
  assert.equal(findNodes(mounted.root, (node) => node.type === 'input' && node.props.placeholder === '可留空，由系统自动生成').length, 0)
  assert.equal(findNodes(mounted.root, (node) => node.props['data-field'] === 'status').length, 0)
  setField(mounted.root, 'projectName', '编辑后的项目')
  setField(mounted.root, 'projectType', 'PROCESS')
  setField(mounted.root, 'contractAmount', '1.20')
  findButton(mounted.root, 'project-submit').props.onClick()
  await flush()
  assert.equal(state.updateCalls.length, 1)
  assert.equal(state.updateCalls[0].id, LARGE_PROJECT_ID)
  assert.equal(state.updateCalls[0].projectType, 'PROCESS')
  assert.equal(state.updateCalls[0].contractAmount, '1.20')
  assert.equal(state.updateCalls[0].projectName, '编辑后的项目')
  assert.equal(state.updateCalls[0].status, 'draft')
  assert.equal('projectCode' in state.updateCalls[0], false)
  for (const key of ['receivedAmount', 'totalCostAmount', 'profitAmount', 'profitRate', 'progressPercent']) assert.equal(key in state.updateCalls[0], false)
})

test('project edit normalizes numeric decimal responses before validating and updating', async () => {
  state.permissions = new Set(['project:base:query', 'project:base:update'])
  state.detail = {
    ...state.detail,
    id: LARGE_PROJECT_ID,
    productQty: 10,
    contractAmount: 120000.5
  }
  const mounted = mountPage()
  await flush()
  await findButton(mounted.root, `project-edit-${LARGE_PROJECT_ID}`).props.onClick()
  await flush()

  await assert.doesNotReject(() => findButton(mounted.root, 'project-submit').props.onClick())
  await flush()
  assert.equal(state.updateCalls.length, 1)
  assert.equal(state.updateCalls[0].id, LARGE_PROJECT_ID)
  assert.equal(state.updateCalls[0].productQty, '10')
  assert.equal(state.updateCalls[0].contractAmount, '120000.5')
})

test('project create rejects zero, malformed, exponent, and overflow contract amounts without requesting', async () => {
  state.permissions = new Set(['project:base:query', 'project:base:create'])
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, 'project-create').props.onClick()
  await flush()
  setField(mounted.root, 'projectName', '金额边界项目')
  setField(mounted.root, 'projectType', 'REPAIR')

  for (const invalid of [0, '0', 0.00, '0.00', '1.234', '1e2', '9223372036854775808']) {
    setField(mounted.root, 'contractAmount', invalid)
    await assert.doesNotReject(() => findButton(mounted.root, 'project-submit').props.onClick())
    await flush()
    assert.equal(state.createCalls.length, 0, `非法合同金额 ${String(invalid)} 不得创建`)
    assert.match(collectText(mounted.root), /合同金额必须是大于 0 且最多两位小数的正数/)
  }
})

test('project ledger queries server pagination, preserves filters, and reset re-queries through the real form API', async () => {
  state.permissions = new Set(['project:base:query'])
  const mounted = mountPage()
  await flush()

  assert.deepEqual(state.pageCalls[0], {
    pageNo: 1,
    pageSize: 10,
    projectCode: undefined,
    projectName: undefined,
    customerName: undefined,
    status: undefined
  })
  assert.equal(state.list[0].projectName, '高位项目')

  const projectCodeInput = findNodes(mounted.root, (node) => node.type === 'input' && node.props.placeholder === '请输入项目编号')[0]
  const projectNameInput = findNodes(mounted.root, (node) => node.type === 'input' && node.props.placeholder === '请输入项目名称')[0]
  assert.ok(projectCodeInput)
  assert.ok(projectNameInput)
  projectCodeInput.props['onUpdate:modelValue']?.('PJ-HIGH')
  projectNameInput.props['onUpdate:modelValue']?.('高位项目')
  findNodes(mounted.root, (node) => node.type === 'button' && collectText(node) === '搜索')[0].props.onClick()
  await flush()
  assert.deepEqual(state.pageCalls.at(-1), {
    pageNo: 1,
    pageSize: 10,
    projectCode: 'PJ-HIGH',
    projectName: '高位项目',
    customerName: undefined,
    status: undefined
  })

  findNodes(mounted.root, (node) => node.type === 'button' && collectText(node) === '重置')[0].props.onClick()
  await flush()
  assert.equal(state.formResetCount, 1)
  assert.equal(state.pageCalls.at(-1).pageNo, 1)
  assert.equal(state.pageCalls.length, 3)
})

test('project ledger retains list and detail during refresh failures', async () => {
  state.permissions = new Set(['project:base:query'])
  const mounted = mountPage()
  await flush()

  state.pageQueue.push(Promise.reject(new Error('page refresh failed')))
  findNodes(mounted.root, (node) => node.type === 'button' && collectText(node) === '搜索')[0].props.onClick()
  await flush()
  await flush()
  assert.equal(state.list[0].projectName, '高位项目')
  assert.match(collectText(mounted.root), /项目列表暂未加载/)

  findButton(mounted.root, `project-detail-${LARGE_PROJECT_ID}`).props.onClick()
  await flush()
  assert.match(collectText(mounted.root), /PJ-HIGH/)
  state.detailQueue.push(Promise.reject(new Error('detail refresh failed')))
  findButton(mounted.root, `project-detail-${LARGE_PROJECT_ID}`).props.onClick()
  await flush()
  assert.match(collectText(mounted.root), /高位项目/)
  assert.match(collectText(mounted.root), /项目详情暂未加载/)
})

test('project ledger does not expose current-page sorting controls without a server sort contract', async () => {
  state.permissions = new Set(['project:base:query'])
  const mounted = mountPage()
  await flush()

  assert.equal(findNodes(mounted.root, (node) => node.props['data-sortable'] === 'true').length, 0)
})

test('project ledger compiles a visible table layout contract for populated results', async () => {
  const source = await readFile(pageFile, 'utf8')
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const style = descriptor.styles.find((item) => item.scoped && item.lang === 'scss')
  assert.ok(style, 'project ledger must define a scoped layout style')

  const compiled = compiler.compileStyle({
    filename: pageFile,
    id: 'project-base-layout',
    scoped: true,
    preprocessLang: 'scss',
    source: style.content
  })
  assert.deepEqual(compiled.errors, [])

  const root = postcss.parse(compiled.code)
  const tableRule = root.nodes.find((node) =>
    node.type === 'rule' && node.selectors.some((selector) => selector.includes('.project-base-table'))
  )
  assert.ok(tableRule, 'populated project ledger table must have a compiled layout rule')
  const minHeight = tableRule.nodes.find((node) => node.type === 'decl' && node.prop === 'min-height')
  assert.equal(minHeight?.value, '180px')
})

