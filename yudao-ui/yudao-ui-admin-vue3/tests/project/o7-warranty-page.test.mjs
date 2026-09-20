import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const pageFile = path.join(pcRoot, 'src/views/project/warranty/index.vue')
const pageId = '\0pc-warranty-page'
const virtualIds = {
  vue: '@pc-warranty-vue',
  element: '@pc-warranty-element',
  permission: '@pc-warranty-permission',
  api: '@pc-warranty-api',
  latest: '@pc-warranty-latest',
  errors: '@pc-warranty-errors'
}

const LARGE_ID = '9007199254740993'
const LARGE_PROJECT_ID = '2087123349853548553'
const LARGE_SIGNOFF_ID = '9223372036854775000'
const initialRow = {
  id: LARGE_ID,
  signoffId: LARGE_SIGNOFF_ID,
  projectId: LARGE_PROJECT_ID,
  warrantyStartDate: '2026-08-01',
  warrantyEndDate: '2027-07-31',
  warrantyStatus: 'ACTIVE',
  afterSaleStatus: 'OPEN',
  responsibleUserId: '9007199254740993',
  problem: '设备无法启动',
  attachmentRefs: ['file-ref-1'],
  handlingRecords: [{ operatorUserId: '227', content: '已接单', at: '2026-08-20T10:00:00' }],
  history: [{ action: 'OPEN_CASE', operatorUserId: '227', at: '2026-08-20T09:00:00', content: '设备无法启动' }],
  version: 3
}

const state = {
  permissions: new Set(),
  pageCalls: [],
  getCalls: [],
  createCalls: [],
  actionCalls: [],
  pageRows: [],
  currentRow: undefined,
  pageTotal: 0,
  tableData: [],
  paginationTotal: 0,
  fields: new Map(),
  buttons: new Map(),
  alerts: [],
  messages: [],
  resets: 0,
  failures: { page: false, get: false, action: false },
  deferredAction: null,
  actionDialogOpen: false
}

const resetState = (permissions = [
  'project:warranty:query',
  'project:warranty:create',
  'project:warranty:update'
]) => {
  state.permissions = new Set(permissions)
  state.pageCalls = []
  state.getCalls = []
  state.createCalls = []
  state.actionCalls = []
  state.pageRows = [structuredClone(initialRow)]
  state.currentRow = undefined
  state.pageTotal = 1
  state.tableData = []
  state.paginationTotal = 0
  state.fields = new Map()
  state.buttons = new Map()
  state.alerts = []
  state.messages = []
  state.resets = 0
  state.failures = { page: false, get: false, action: false }
  state.deferredAction = null
  state.actionDialogOpen = false
  globalThis.__warranty = state
}

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/warranty': virtualIds.api,
    '@/config/axios/businessError.mjs': virtualIds.errors,
    '@/utils/permission': virtualIds.permission,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latest
  })) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const templateResult = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (templateResult.errors.length) throw templateResult.errors[0]
  return ts.transpileModule(
    `${scriptResult.content}\n${templateResult.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
}

const virtualPlugin = {
  name: 'pc-warranty-page-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/views/project/warranty/index.vue')) return pageId
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) return `export const useMessage = () => ({ success: (message) => globalThis.__warranty.messages.push(['success', message]), warning: (message) => globalThis.__warranty.messages.push(['warning', message]), error: (message) => globalThis.__warranty.messages.push(['error', message]) })`
    if (id === virtualIds.permission) return `export const checkPermi = (permissions) => globalThis.__warranty.permissions.has(permissions[0])`
    if (id === virtualIds.errors) return `export const getBusinessErrorMessage = (error, action) => error instanceof Error ? error.message : action + '失败'`
    if (id === virtualIds.latest) return `export const createLatestRequest = () => { let latest = 0; return async ({ request, args, onStart, onSuccess, onError, onFinish }) => { const id = ++latest; onStart(); try { const value = await request(...args); if (id === latest) onSuccess(value) } catch (error) { if (id === latest) onError(error) } finally { if (id === latest) onFinish() } } }`
    if (id === virtualIds.api) return `
      const row = ${JSON.stringify(initialRow)}
      export const ProjectWarrantyApi = {
        getWarrantyPage: async (params) => { const s = globalThis.__warranty; s.pageCalls.push({ ...params }); if (s.failures.page) throw new Error('质保列表加载失败'); return { list: s.pageRows, total: s.pageTotal } },
        getWarranty: async (id) => { const s = globalThis.__warranty; s.getCalls.push(id); if (s.failures.get) throw new Error('质保详情加载失败'); return s.pageRows.find((item) => item.id === id) || row },
        createWarranty: async (data) => { globalThis.__warranty.createCalls.push(data); return '9007199254740994' },
        openCase: async (data) => { const s = globalThis.__warranty; s.actionCalls.push({ action: 'open-case', data }); if (s.deferredAction) await s.deferredAction.promise; if (s.failures.action) throw new Error('开案失败'); return true },
        startHandling: async (data) => { const s = globalThis.__warranty; s.actionCalls.push({ action: 'start-handling', data }); if (s.deferredAction) await s.deferredAction.promise; if (s.failures.action) throw new Error('开始处理失败'); return true },
        resolve: async (data) => { const s = globalThis.__warranty; s.actionCalls.push({ action: 'resolve', data }); if (s.deferredAction) await s.deferredAction.promise; if (s.failures.action) throw new Error('解决失败'); return true },
        close: async (data) => { const s = globalThis.__warranty; s.actionCalls.push({ action: 'close', data }); if (s.deferredAction) await s.deferredAction.promise; if (s.failures.action) throw new Error('关闭失败'); return true }
      }
    `
    if (id === pageId) return compilePage()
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
  insertStaticContent() { return [] }
}

const GenericStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) } })
const AlertStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => { if (context.attrs.title) state.alerts.push(String(context.attrs.title)); return h('div', context.attrs, context.slots.default?.()) } } })
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) state.buttons.set(String(key), { click: context.attrs.onClick, disabled: context.attrs.disabled, text: context.slots.default?.().map((node) => node.children || '').join('') })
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
const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({ resetFields() { state.resets += 1 } })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) { return () => { state.tableData = props.data; return h('div', props.data.map((row) => { state.currentRow = row; return h('div', context.slots.default?.({ row })) })) } }
})
const ColumnStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('span', context.slots.default?.({ row: state.currentRow })) } })
const PaginationStub = defineComponent({ props: { total: { type: Number, default: 0 } }, setup(props) { return () => { state.paginationTotal = props.total; return h('div') } } })
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) { return () => { state.actionDialogOpen = Boolean(props.modelValue && ['登记售后问题', '开始处理售后', '标记售后已解决', '关闭售后记录'].includes(String(context.attrs.title))); return props.modelValue ? h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()]) : null } }
})

let server
let page
let renderer
before(async () => {
  server = await createServer({ root: pcRoot, appType: 'custom', mode: 'test', plugins: [virtualPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const mountPage = (permissions) => {
  resetState(permissions)
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'el-form-item', 'el-option', 'el-tag', 'el-descriptions', 'el-descriptions-item', 'el-link', 'el-empty']) app.component(name, GenericStub)
  app.component('el-alert', AlertStub)
  app.component('el-form', FormStub)
  app.component('el-input', FieldStub)
  app.component('el-select', FieldStub)
  app.component('el-button', ButtonStub)
  app.component('el-table', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { app, root, vm: app.mount(root) }
}

const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const textOf = (node) => node ? `${node.text || ''}${(node.children || []).map(textOf).join('')}` : ''

test('真实质保 SFC 查询、详情字段与高位 Long ID保持原样', async () => {
  const { root } = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10, projectId: undefined, signoffId: undefined, warrantyStatus: undefined, afterSaleStatus: undefined })
  assert.deepEqual(state.tableData, state.pageRows)
  assert.equal(state.paginationTotal, 1)
  await state.buttons.get(`warranty-detail-${LARGE_ID}`).click()
  await flush()
  assert.deepEqual(state.getCalls, [LARGE_ID])
  assert.match(textOf(root), /2026-08-01/)
  assert.match(textOf(root), /9223372036854775000/)
  assert.match(textOf(root), /file-ref-1/)
  assert.match(textOf(root), /OPEN_CASE/)

  state.failures.get = true
  await state.buttons.get(`warranty-detail-${LARGE_ID}`).click()
  await flush()
  assert.equal(state.getCalls.at(-1), LARGE_ID)
  assert.match(textOf(root), /设备无法启动/)
  assert.equal(state.buttons.has('warranty-detail-retry'), true)
  state.failures.get = false
  await state.buttons.get('warranty-detail-retry').click()
  await flush()
  assert.equal(state.getCalls.length, 3)
})

test('质保列表失败保留旧数据并可重试，查询重置调用真实表单', async () => {
  const { vm } = mountPage()
  await flush()
  const calls = state.pageCalls.length
  state.failures.page = true
  await state.buttons.get('warranty-query').click()
  await flush()
  assert.equal(state.pageCalls.length, calls + 1)
  assert.deepEqual(state.tableData, state.pageRows)
  assert.ok(state.alerts.includes('质保列表加载失败'))
  state.failures.page = false
  await state.buttons.get('warranty-list-retry').click()
  await flush()
  assert.equal(state.pageCalls.length, calls + 2)
  await state.buttons.get('warranty-reset').click()
  await flush()
  assert.equal(state.resets, 1)
  assert.equal(vm.$.setupState.queryParams.pageNo, 1)
})

test('列表查询不要求独立操作权限，写操作仍按权限隐藏', async () => {
  mountPage([])
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.buttons.has('warranty-create'), false)
  assert.equal(state.buttons.has(`warranty-start-handling-${LARGE_ID}`), false)
})

test('有新增权限时创建使用精确签收 Long ID且双击仅一请求', async () => {
  mountPage(['project:warranty:create'])
  await flush()
  assert.equal(state.buttons.has('warranty-create'), true)
  await state.buttons.get('warranty-create').click()
  await flush()
  state.fields.get('form-signoffId')?.(LARGE_SIGNOFF_ID)
  await Promise.all([state.buttons.get('warranty-create-submit').click(), state.buttons.get('warranty-create-submit').click()])
  await flush()
  assert.deepEqual(state.createCalls, [{ signoffId: LARGE_SIGNOFF_ID }])
})

test('更新权限按状态展示动作，失败保留表单并可重试，成功关闭并刷新', async () => {
  mountPage()
  await flush()
  const action = state.buttons.get(`warranty-start-handling-${LARGE_ID}`)
  assert.ok(action)
  await action.click()
  await flush()
  state.fields.get('action-responsibleUserId')?.('9007199254740993')
  state.fields.get('action-content')?.('已安排处理')
  state.failures.action = true
  await Promise.all([state.buttons.get('warranty-action-submit').click(), state.buttons.get('warranty-action-submit').click()])
  await flush()
  assert.equal(state.actionCalls.length, 1)
  assert.match(textOf({ children: state.alerts.map((title) => ({ text: title, children: [] })) }), /开始处理失败/)
  assert.equal(state.actionDialogOpen, true)
  assert.equal(state.buttons.has('warranty-action-submit'), true)
  state.failures.action = false
  await state.buttons.get('warranty-action-submit').click()
  await flush()
  assert.equal(state.actionCalls.length, 2)
  assert.equal(state.actionDialogOpen, false)
})
