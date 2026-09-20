import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { test, before, after } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const pageFile = path.join(pcRoot, 'src/views/project/quality/acceptance/index.vue')
const pageId = '@pc-quality-acceptance-page'
const ids = {
  vue: '@pc-quality-acceptance-vue',
  element: '@pc-quality-acceptance-element',
  api: '@pc-quality-acceptance-api',
  rework: '@pc-quality-acceptance-rework',
  confirm: '@pc-quality-acceptance-confirm',
  quantity: '@pc-quality-acceptance-quantity'
}
const state = {
  permissions: new Set(['project:acceptance-record:query', 'project:acceptance-record:create']),
  pageCalls: [],
  capacityCalls: [],
  list: [],
  total: 0,
  failures: { page: false, capacity: false },
  messages: [],
  buttons: new Map(),
  fields: new Map(),
  tableData: []
}
const row = {
  id: '9007199254740993',
  acceptanceNo: 'QA-2026-001',
  projectId: '2087123349853548553',
  processTaskId: '2079796188306485253',
  batchQty: '12.5000',
  qualifiedQty: '12.5000',
  unqualifiedQty: '0.0000',
  acceptanceDate: '2026-08-22',
  status: 'qualified',
  result: 'qualified',
  remark: '首批验收'
}

const compilePage = async () => {
  const source = await readFile(pageFile, 'utf8')
  const replaced = source
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { ref, reactive, onMounted, nextTick, watch } from '${ids.vue}'\nimport { useMessage } from '${ids.element}'`
    )
    .replaceAll("'@/api/project/quality/acceptance'", `'${ids.api}'`)
    .replaceAll("'./reworkDetails.mjs'", `'${ids.rework}'`)
    .replaceAll("'@/views/project/shared/confirmProjectAction.mjs'", `'${ids.confirm}'`)
    .replaceAll("'@/views/project/shared/quantity.mjs'", `'${ids.quantity}'`)
  const descriptor = compiler.parse(replaced, { filename: pageFile }).descriptor
  const script = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext, jsx: ts.JsxEmit.Preserve } }
  ).outputText
}

const virtualPlugin = {
  name: 'mat017c-quality-acceptance-virtuals',
  resolveId(id) {
    if (Object.values(ids).includes(id) || id === pageId) return id
    return undefined
  },
  async load(id) {
    if (id === pageId) return compilePage()
    if (id === ids.vue) return vueBridge
    if (id === ids.element)
      return `export const useMessage = () => ({ success: (message) => globalThis.__qualityAcceptance.messages.push(['success', message]), warning: (message) => globalThis.__qualityAcceptance.messages.push(['warning', message]), error: (message) => globalThis.__qualityAcceptance.messages.push(['error', message]) })`
    if (id === ids.api)
      return `export const ProjectAcceptanceApi = {
        getAcceptancePage: async (params) => { const s = globalThis.__qualityAcceptance; s.pageCalls.push({ ...params }); if (s.failures.page) throw new Error('验收列表加载失败'); return { list: s.list, total: s.total } },
        getAcceptance: async (id) => { const s = globalThis.__qualityAcceptance; return { ...s.list.find((item) => item.id === id) } },
        createAcceptance: async () => true,
        getAcceptanceCapacity: async (projectId) => { const s = globalThis.__qualityAcceptance; s.capacityCalls.push(projectId); if (s.failures.capacity) throw new Error('验收容量加载失败'); return { projectId, productQty: '20.0000', acceptedQty: '12.5000', remainingQty: '7.5000', acceptanceStatus: 'partial' } },
        getInboundCapacity: async () => ({})
      }`
    if (id === ids.rework) return 'export const clearReworkDetailsWhenQualified = () => {}'
    if (id === ids.confirm) return 'export const confirmProjectAction = async (_show, _content) => true'
    if (id === ids.quantity)
      return `export const quantitiesEqual = (left, right) => String(left) === String(right); export const quantityExceeds = () => false`
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element?.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, children: [], parent: null } },
  setText(node, text) { node.text = String(text) },
  setElementText(element, text) { element.text = String(text) },
  parentNode(element) { return element.parent },
  nextSibling() { return null },
  querySelector() { return null },
  setScopeId() {},
  cloneNode(node) { return { ...node } },
  insertStaticContent(content, parent) {
    const match = /^<([\w-]+)([^>]*)>/.exec(content)
    const node = { type: match?.[1] || 'div', props: {}, children: [], parent: null }
    const className = /class="([^"]+)"/.exec(match?.[2] || '')?.[1]
    if (className) node.props.class = className
    node.parent = parent
    parent.children.push(node)
    return [node, node]
  }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const text = context.slots.default?.().map((node) => node.children || '').join('') || ''
      state.buttons.set(String(text).trim(), context.attrs.onClick)
      return h('button', context.attrs, context.slots.default?.())
    }
  }
})
const FieldStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const field = context.attrs['data-field']
      if (field && context.attrs['onUpdate:modelValue']) state.fields.set(String(field), context.attrs['onUpdate:modelValue'])
      return h('input', context.attrs)
    }
  }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () => {
      state.tableData = props.data
      return h('div', context.slots.default?.({ row: props.data[0] }))
    }
  }
})
const ColumnStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => state.tableData[0] ? h('span', context.slots.default?.({ row: state.tableData[0] })) : null } })
const PaginationStub = defineComponent({ props: { total: { type: Number, default: 0 } }, setup() { return () => h('div') } })
const FormStub = defineComponent({ inheritAttrs: false, setup(_props, context) { context.expose({ resetFields() {} }); return () => h('form', context.attrs, context.slots.default?.()) } })
const DialogStub = defineComponent({ props: { modelValue: Boolean }, inheritAttrs: false, setup(props, context) { return () => props.modelValue ? h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()]) : null } })

let server
let renderer
let page
before(async () => {
  server = await createServer({ root: pcRoot, appType: 'custom', mode: 'test', plugins: [virtualPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const resetState = () => {
  state.permissions = new Set(['project:acceptance-record:query', 'project:acceptance-record:create'])
  state.pageCalls = []
  state.capacityCalls = []
  state.list = [structuredClone(row)]
  state.total = 1
  state.failures = { page: false, capacity: false }
  state.messages = []
  state.buttons = new Map()
  state.fields = new Map()
  state.tableData = []
  globalThis.__qualityAcceptance = state
}
const mountPage = () => {
  resetState()
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'el-form-item', 'el-option', 'el-row', 'el-col', 'el-statistic', 'el-tag', 'UploadFile', 'el-alert']) app.component(name, GenericStub)
  app.component('el-form', FormStub)
  app.component('el-input', FieldStub)
  app.component('el-input-number', FieldStub)
  app.component('el-date-picker', FieldStub)
  app.component('el-select', FieldStub)
  app.component('el-button', ButtonStub)
  app.component('el-table', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { root, vm: app.mount(root) }
}
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const nodes = (node, predicate, result = []) => {
  if (!node) return result
  if (predicate(node)) result.push(node)
  for (const child of node.children || []) nodes(child, predicate, result)
  return result
}

test('quality acceptance page exposes the visual state hierarchy and reduced-motion contract', async () => {
  const { root } = mountPage()
  await flush()
  const source = await readFile(pageFile, 'utf8')
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const style = compiler.compileStyle({ source: descriptor.styles[0].content, filename: pageFile, id: 'mat017c-quality-acceptance' })
  assert.equal(style.errors.length, 0)
  assert.match(style.code, /prefers-reduced-motion/)
  assert.match(style.code, /max-width:\s*1023px/)
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.tableData.length, 1)
  assert.ok(nodes(root, (node) => node.props?.class?.includes('quality-page')).length > 0)
  assert.ok(nodes(root, (node) => node.props?.class === 'quality-page__hero').length > 0, JSON.stringify(nodes(root, (node) => Boolean(node.props?.class)).map((node) => node.props.class)))
  assert.ok(nodes(root, (node) => node.props?.class === 'quality-page__data-card').length > 0)
  assert.equal(state.tableData[0].acceptanceNo, 'QA-2026-001')
})

test('quality acceptance page retains old rows and exposes retryable list failure', async () => {
  const { vm, root } = mountPage()
  await flush()
  state.failures.page = true
  await vm.$.setupState.getList()
  await flush()
  assert.equal(state.tableData.length, 1)
  assert.ok(nodes(root, (node) => node.props?.['data-test'] === 'quality-acceptance-retry').length > 0)
  assert.equal(vm.$.setupState.errorMessage, '验收列表加载失败')
})
