import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'
import { RouterView, createMemoryHistory, createRouter } from 'vue-router'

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

const pageFile = path.join(pcRoot, 'src/views/project/quality/acceptanceApplication/index.vue')
const pagePrefix = '\0pc-acceptance-application-page:'
const virtualIds = {
  vue: '@pc-acceptance-application-vue',
  element: '@pc-acceptance-application-element',
  permission: '@pc-acceptance-application-permission',
  api: '@pc-acceptance-application-api',
  upload: '@pc-acceptance-application-upload',
  quantity: '@pc-acceptance-application-quantity',
  utils: '@pc-acceptance-application-utils',
  dateDisplay: '@pc-acceptance-application-date-display',
  technical: '@pc-acceptance-application-technical'
}

const LARGE_ID = '9007199254740993'
const LARGE_PROJECT_ID = '2087123349853548553'
const LARGE_TASK_ID = '2079796188306485253'
const state = {
  permissions: new Set([
    'project:acceptance-application:query',
    'project:acceptance-application:create',
    'project:acceptance-application:process'
  ]),
  pageCalls: [],
  getCalls: [],
  createCalls: [],
  submitCalls: [],
  processCalls: [],
  list: [],
  responseTotal: 0,
  total: 0,
  tableData: [],
  buttons: new Map(),
  fields: new Map(),
  resetFields: 0,
  messages: [],
  alerts: [],
  dialogTitles: [],
  selectOptions: new Map(),
  requestSequence: 0,
  createResponse: LARGE_ID,
  formOpen: false,
  detailOpen: false,
  failures: { list: false, create: false, submit: false, process: false }
}

const initialRow = {
  id: LARGE_ID,
  requestId: 'request-1',
  acceptanceNo: 'AC-2026-0001',
  roundNo: '2',
  projectId: LARGE_PROJECT_ID,
  processTaskId: LARGE_TASK_ID,
  acceptanceType: 'initial',
  applicantUserId: '3001',
  applyTime: '2026-08-22 09:00:00',
  inspectorUserId: '3002',
  inspectTime: '2026-08-22 10:00:00',
  status: 'draft',
  result: undefined,
  batchQty: '12.5000',
  qualifiedQty: undefined,
  unqualifiedQty: undefined,
  problemDesc: undefined,
  fullRework: false,
  attachmentUrls: ['https://files.example/acceptance.pdf'],
  customData: { source: 'qa' },
  remark: '待提交'
}

const snapshot = (params) => ({
  pageNo: params.pageNo,
  pageSize: params.pageSize,
  acceptanceNo: params.acceptanceNo,
  projectId: params.projectId,
  status: params.status,
  result: params.result
})

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick, watch } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/quality/acceptanceApplication': virtualIds.api,
    '@/utils/permission': virtualIds.permission,
    '@/components/UploadFile/index.vue': virtualIds.upload,
    '@/views/project/shared/quantity.mjs': virtualIds.quantity,
    '@/utils': virtualIds.utils,
    '@/utils/dateDisplay': virtualIds.dateDisplay,
    '@/views/project/shared/ProjectTechnicalFiles.vue': virtualIds.technical
  })) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: pageFile })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts
    .transpileModule(
      `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-acceptance-application-page-test-virtuals',
  resolveId(id) {
    if (id === './useApplicationCapacity') return path.join(pcRoot, 'src/views/project/quality/acceptanceApplication/useApplicationCapacity.ts')
    if (id === 'vue') return virtualIds.vue
    if (id === '@/api/project/quality/acceptanceApplication') return virtualIds.api
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/quality/acceptanceApplication/index.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id.replaceAll('\\', '/').endsWith('/acceptanceApplication/useApplicationCapacity.ts')) {
      const source = (await readFile(id, 'utf8')).replaceAll("'@/api/project/quality/acceptanceApplication'", `'${virtualIds.api}'`).replaceAll("'vue'", `'${virtualIds.vue}'`)
      return ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }).outputText
    }
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.technical) return 'export default { render() { return null } }'
    if (id === virtualIds.element)
      return `export const useMessage = () => ({ success: (message) => globalThis.__acceptanceApplication.messages.push(['success', message]), warning: (message) => globalThis.__acceptanceApplication.messages.push(['warning', message]), error: (message) => globalThis.__acceptanceApplication.messages.push(['error', message]) })`
    if (id === virtualIds.permission)
      return `export const checkPermi = (permissions) => globalThis.__acceptanceApplication.permissions.has(permissions[0])`
    if (id === virtualIds.upload)
      return 'export default { name: "UploadFile", inheritAttrs: false, render() { return null } }'
    if (id === virtualIds.quantity)
      return `const scale = (value) => { const match = /^(\\d+)(?:\\.(\\d{1,4}))?$/.exec(String(value).trim()); if (!match) throw new Error('invalid quantity'); return BigInt(match[1]) * 10000n + BigInt((match[2] || '').padEnd(4, '0') || '0') }
        export const toScaledQuantity = scale
        export const sumScaledQuantities = (values) => values.reduce((total, value) => total + scale(value), 0n)
        export const quantitiesEqual = (left, right) => scale(left) === scale(right)`
    if (id === virtualIds.utils)
      return `export const generateUUID = () => { const state = globalThis.__acceptanceApplication; state.requestSequence += 1; return 'acceptance-request-' + state.requestSequence }`
    if (id === virtualIds.dateDisplay)
      return `export const formatDisplayDateTime = (value, emptyText = '—') => value || emptyText`
    if (id === virtualIds.api)
      return `export const ProjectAcceptanceApplicationApi = {
        getAcceptanceApplicationCapacity: async (id) => { const state = globalThis.__acceptanceApplication; if (state.capacityFailure) throw new Error('数量读取失败'); return state.capacityResponse || { projectId: id, projectType: 'REPAIR', productQty: '100.0000', appliedQty: '40.0000', remainingQty: '60.0000' } },
        getReinspectionOptionList: async () => [],
        getAcceptanceApplicationPage: async (params) => { const state = globalThis.__acceptanceApplication; state.pageCalls.push((${snapshot.toString()})(params)); if (state.failures.list) throw new Error('列表加载失败'); return { list: state.list, total: state.responseTotal } },
        getAcceptanceApplication: async (id) => { const state = globalThis.__acceptanceApplication; state.getCalls.push(id); return state.list.find((row) => row.id === id) ?? ${JSON.stringify(initialRow)} },
        createAcceptanceApplication: async (data) => { const state = globalThis.__acceptanceApplication; state.createCalls.push(data); if (state.failures.create) { const failure = state.failures.create; if (failure === 'once') state.failures.create = false; throw new Error('创建失败') }; return state.createResponse },
        submitAcceptanceApplication: async (data) => { const state = globalThis.__acceptanceApplication; state.submitCalls.push(data); if (state.failures.submit) throw new Error('提交失败'); return true },
        processAcceptanceApplication: async (data) => { const state = globalThis.__acceptanceApplication; state.processCalls.push(data); if (state.failures.process) throw new Error('处理失败'); return true }
      }`
    if (id.startsWith(pagePrefix)) return compilePage()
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

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => { if (context.attrs.title) state.alerts.push(String(context.attrs.title)); return h('div', context.attrs, context.slots.default?.()) } }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) state.buttons.set(String(key), { click: context.attrs.onClick, text: context.slots.default?.().map((node) => node.children || '').join('') })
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
const SelectStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const field = context.attrs['data-field']
      if (field && context.attrs['onUpdate:modelValue']) state.fields.set(String(field), context.attrs['onUpdate:modelValue'])
      if (field) {
        const collectOptions = (nodes) => (nodes || []).flatMap((node) => {
          if (node?.props?.label !== undefined) return [{ label: node.props.label, value: node.props.value }]
          return Array.isArray(node?.children) ? collectOptions(node.children) : []
        })
        state.selectOptions.set(
          String(field),
          collectOptions(context.slots.default?.())
        )
      }
      return h('select', context.attrs, context.slots.default?.())
    }
  }
})
const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({ resetFields() { state.resetFields += 1; const model = context.attrs.model; if (model) Object.assign(model, { acceptanceNo: undefined, projectId: undefined, status: undefined, result: undefined }) } })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) { return () => { state.tableData = props.data; return h('div', props.data.map((row) => { state.currentRow = row; return h('div', context.slots.default?.({ row })) })) } }
})
const ColumnStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('span', context.slots.default?.({ row: state.currentRow })) } })
const PaginationStub = defineComponent({ props: { total: { type: Number, default: 0 } }, setup(props) { return () => { state.total = props.total; return h('div') } } })
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) { return () => { const title = String(context.attrs.title || ''); state.formOpen = Boolean(props.modelValue && (title.includes('新增') || title.includes('处理'))); state.detailOpen = Boolean(props.modelValue && title.includes('详情')); if (props.modelValue) state.dialogTitles.push(title); return props.modelValue ? h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()]) : null } }
})

let server
let page
let renderer
before(async () => {
  server = await createServer({ configFile: false, root: pcRoot, resolve: { alias: { '@': path.join(pcRoot, 'src') } }, appType: 'custom', mode: 'test', plugins: [virtualPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pagePrefix + pageFile)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const resetState = (permissions = ['project:acceptance-application:query', 'project:acceptance-application:create', 'project:acceptance-application:process']) => {
  state.permissions = new Set(permissions)
  state.pageCalls = []
  state.getCalls = []
  state.createCalls = []
  state.submitCalls = []
  state.processCalls = []
  state.list = [structuredClone(initialRow)]
  state.responseTotal = 1
  state.total = 1
  state.tableData = []
  state.buttons = new Map()
  state.fields = new Map()
  state.resetFields = 0
  state.messages = []
  state.alerts = []
  state.dialogTitles = []
  state.selectOptions = new Map()
  state.requestSequence = 0
  state.createResponse = LARGE_ID
  state.capacityResponse = undefined
  state.capacityFailure = false
  state.formOpen = false
  state.detailOpen = false
  state.failures = { list: false, create: false, submit: false, process: false }
  globalThis.__acceptanceApplication = state
}

const mountPage = (permissions) => {
  resetState(permissions)
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'el-form-item', 'el-option', 'el-tag', 'el-descriptions', 'el-descriptions-item', 'el-link', 'el-switch']) app.component(name, GenericStub)
  app.component('el-alert', AlertStub)
  app.component('ElAlert', AlertStub)
  app.component('el-form', FormStub)
  app.component('ElForm', FormStub)
  app.component('el-input', FieldStub)
  app.component('ElInput', FieldStub)
  app.component('ProjectSelect', FieldStub)
  app.component('el-select', SelectStub)
  app.component('ElSelect', SelectStub)
  app.component('el-button', ButtonStub)
  app.component('ElButton', ButtonStub)
  app.component('el-table', TableStub)
  app.component('ElTable', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.component('UploadFile', GenericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { app, root, vm: app.mount(root) }
}

const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const treeText = (node) => {
  if (!node) return ''
  return `${node.text || ''}${(node.children || []).map(treeText).join('')}`
}
const findNodes = (node, predicate, result = []) => {
  if (!node) return result
  if (predicate(node)) result.push(node)
  for (const child of node.children || []) findNodes(child, predicate, result)
  return result
}
let testTail = Promise.resolve()
const serialTest = (name, fn) => test(name, async () => {
  const previous = testTail
  let release
  testTail = new Promise((resolve) => { release = resolve })
  await previous
  try {
    await fn()
  } finally {
    release()
  }
})

serialTest('PH2-020 维修申请读取累计容量且不能超过剩余数量', async () => {
  const { vm, root } = mountPage(); await flush()
  await state.buttons.get('acceptance-application-create').click(); await flush()
  state.fields.get('form-projectId')(LARGE_PROJECT_ID); await flush()
  assert.match(treeText(root), /累计已申请/)
  assert.match(treeText(root), /60\.0000/)
  state.fields.get('form-batchQty')('60.0001')
  await state.buttons.get('acceptance-application-submit').click(); await flush()
  assert.equal(state.createCalls.length, 0)
  assert.match(vm.$.setupState.formErrors.batchQty, /剩余可申请数量/)
  state.fields.get('form-batchQty')('60.0000')
  await state.buttons.get('acceptance-application-submit').click(); await flush()
  assert.equal(state.createCalls[0].batchQty, '60.0000')
})

serialTest('PH2-020 加工手工初验被拦截并引导末道完成', async () => {
  const { root } = mountPage(); await flush()
  state.capacityResponse = { projectId: LARGE_PROJECT_ID, projectType: 'PROCESS', productQty: '100', appliedQty: '0', remainingQty: '100' }
  await state.buttons.get('acceptance-application-create').click(); await flush()
  state.fields.get('form-projectId')(LARGE_PROJECT_ID); await flush()
  state.fields.get('form-batchQty')('100')
  await state.buttons.get('acceptance-application-submit').click(); await flush()
  assert.equal(state.createCalls.length, 0)
  assert.match(treeText(root), /末道工序完成时自动提交/)
})

serialTest('PH2-020 容量读取失败拒绝提交，重试读取成功后可提交', async () => {
  const { vm } = mountPage(); await flush()
  state.capacityFailure = true
  await state.buttons.get('acceptance-application-create').click(); await flush()
  state.fields.get('form-projectId')(LARGE_PROJECT_ID); await flush()
  state.fields.get('form-batchQty')('1')
  await state.buttons.get('acceptance-application-submit').click(); await flush()
  assert.equal(state.createCalls.length, 0)
  assert.match(vm.$.setupState.formErrors.projectId, /数量读取/)
  state.capacityFailure = false
  await state.buttons.get('acceptance-capacity-retry').click(); await flush()
  await state.buttons.get('acceptance-application-submit').click(); await flush()
  assert.equal(state.createCalls.length, 1)
})

serialTest('真实菜单树中的验收申请叶子可按路径保留并解析到页面', async () => {
  const businessMenu = await server.ssrLoadModule('/src/store/modules/businessMenu.mjs')
  const routerHelper = await server.ssrLoadModule('/src/utils/routerHelper.ts')
  const menus = [{ id: 7800, parentId: 0, path: '/project', children: [{ id: 7946, parentId: 7800, path: 'acceptance-application', name: '验收申请', component: '', componentName: '', type: 2, visible: true, alwaysShow: true, children: [{ id: 7947, parentId: 7946, path: '', name: '新增', permission: 'project:acceptance-application:create', type: 3 }, { id: 7948, parentId: 7946, path: '', name: '提交处理', permission: 'project:acceptance-application:update', type: 3 }] }] }]
  const filtered = businessMenu.filterBusinessMenus(menus, new Set(['project:acceptance-application:query']))
  const leaf = filtered.flatMap((group) => group.children || []).find((route) => route.path === '/project/acceptance-application')
  assert.ok(leaf)
  assert.equal(leaf.name, '验收申请')
  assert.equal(leaf.component, 'project/quality/acceptanceApplication/index')
  assert.equal(leaf.componentName, 'ProjectAcceptanceApplication')
  const generatedRoutes = routerHelper.generateRoute(filtered)
  const generatedPage = generatedRoutes.flatMap((group) => group.children || []).find((route) => route.path === '/project/acceptance-application')
  assert.equal(generatedPage?.path, '/project/acceptance-application')
  assert.equal(typeof generatedPage?.component, 'function')
  const router = createRouter({ history: createMemoryHistory(), routes: generatedRoutes })
  const resolved = router.resolve('/project/acceptance-application')
  assert.notEqual(resolved.matched.length, 0)
  assert.ok(resolved.matched.at(-1)?.components?.default)

  resetState()
  const mountedRouter = createRouter({
    history: createMemoryHistory(),
    routes: [{
      ...generatedPage,
      component: () => server.ssrLoadModule(pagePrefix + pageFile).then(({ default: component }) => component),
      children: undefined
    }]
  })
  const app = renderer.createApp({ render: () => h(RouterView) })
  for (const name of ['ContentWrap', 'Icon', 'el-form-item', 'el-option', 'el-tag', 'el-descriptions', 'el-descriptions-item', 'el-link', 'el-switch']) app.component(name, GenericStub)
  app.component('el-alert', AlertStub)
  app.component('ElAlert', AlertStub)
  app.component('el-form', FormStub)
  app.component('ElForm', FormStub)
  app.component('el-input', FieldStub)
  app.component('ElInput', FieldStub)
  app.component('ProjectSelect', FieldStub)
  app.component('el-select', SelectStub)
  app.component('ElSelect', SelectStub)
  app.component('el-button', ButtonStub)
  app.component('ElButton', ButtonStub)
  app.component('el-table', TableStub)
  app.component('ElTable', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.component('UploadFile', GenericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  app.use(mountedRouter)
  const routeRoot = { type: 'root', props: {}, children: [], parent: null }
  app.mount(routeRoot)
  await mountedRouter.push('/project/acceptance-application')
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.pageCalls[0].pageNo, 1)
})

serialTest('创建入口区分初验与复验，复验双来源高位 Long 严格透传', async () => {
  const { vm, root } = mountPage()
  await flush()
  assert.deepEqual(state.selectOptions.get('query-result'), [
    { label: '合格', value: 'qualified' },
    { label: '不合格', value: 'unqualified' },
    { label: '部分合格', value: 'mixed' }
  ])
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  assert.equal(vm.$.setupState.formData.acceptanceType, 'initial')
  assert.ok(state.fields.has('form-acceptanceType'))
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.equal(typeof state.createCalls[0].requestId, 'string')
  assert.equal(state.createCalls[0].sourceAcceptanceId, undefined)
  assert.equal(state.createCalls[0].reworkId, undefined)

  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-acceptanceType')?.('reinspection')
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  state.fields.get('form-sourceAcceptanceId')?.(LARGE_ID)
  state.fields.get('form-reworkId')?.(LARGE_PROJECT_ID)
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.deepEqual(state.createCalls.at(-1), {
    projectId: LARGE_PROJECT_ID,
    requestId: state.createCalls.at(-1).requestId,
    batchQty: '12.5000',
    sourceAcceptanceId: LARGE_ID,
    reworkId: LARGE_PROJECT_ID,
    attachmentUrls: [],
    customData: {},
    remark: undefined
  })

  const callsBeforeMissingSource = state.createCalls.length
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-acceptanceType')?.('reinspection')
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  state.fields.get('form-sourceAcceptanceId')?.(LARGE_ID)
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.equal(state.createCalls.length, callsBeforeMissingSource)
  assert.match(vm.$.setupState.formErrors.reworkId, /复验/)
})

serialTest('同一新建表单失败重试复用冻结 requestId，关闭后重新生成', async () => {
  mountPage()
  await flush()
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  state.failures.create = 'once'
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  const first = state.createCalls[0]
  assert.equal(state.formOpen, true)
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  const second = state.createCalls[1]
  assert.equal(first.requestId, second.requestId)
  assert.equal(typeof first.requestId, 'string')
  assert.equal(state.formOpen, false)

  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.notEqual(state.createCalls.at(-1).requestId, second.requestId)
})

serialTest('创建接口返回数字 ID 时不误报失败或诱导重复创建', async () => {
  mountPage()
  await flush()
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('30')
  state.createResponse = 12345
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(state.formOpen, false)
  assert.ok(state.messages.some(([type, message]) => type === 'success' && message === '验收申请已提交，等待检验'))
  assert.equal(state.messages.some(([type]) => type === 'error'), false)
})

serialTest('处理详情返回数字数量时先归一化为字符串再校验提交', async () => {
  const { vm } = mountPage()
  await flush()
  state.list = [{
    ...structuredClone(initialRow),
    status: 'submitted',
    batchQty: 30,
    qualifiedQty: undefined,
    unqualifiedQty: undefined
  }]
  await vm.$.setupState.getList()
  await flush()
  await state.buttons.get(`acceptance-application-process-${LARGE_ID}`).click()
  await flush()
  assert.equal(vm.$.setupState.formData.batchQty, '30')
  state.fields.get('form-qualifiedQty')?.('30')
  state.fields.get('form-unqualifiedQty')?.('0')
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.equal(state.processCalls.length, 1)
  assert.equal(state.processCalls[0].batchQty, '30')
})

serialTest('真实验收申请页面查询、分页、权限与创建提交行为', async () => {
  const { vm } = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10, acceptanceNo: undefined, projectId: undefined, status: undefined, result: undefined })
  await flush()
  assert.deepEqual(state.tableData, state.list)
  assert.equal(state.total, 1)
  const callsBeforeInvalid = state.pageCalls.length
  state.fields.get('query-projectId')?.('1.2')
  await state.buttons.get('acceptance-application-query').click()
  await flush()
  assert.equal(state.pageCalls.length, callsBeforeInvalid)
  assert.equal(vm.$.setupState.queryErrors.projectId, '请输入有效的正整数 ID')
  state.fields.get('query-projectId')?.(` 000${LARGE_PROJECT_ID} `)
  await state.buttons.get('acceptance-application-query').click()
  await flush()
  assert.equal(state.pageCalls.at(-1).projectId, LARGE_PROJECT_ID)
  await state.buttons.get(`acceptance-application-detail-${LARGE_ID}`).click()
  await flush()
  assert.deepEqual(state.getCalls, [LARGE_ID])
  assert.equal(state.detailOpen, true)
  assert.equal(vm.$.setupState.detail.acceptanceNo, 'AC-2026-0001')
  await state.buttons.get(`acceptance-application-submit-${LARGE_ID}`).click()
  await flush()
  assert.deepEqual(state.submitCalls, [{ id: LARGE_ID }])
  await state.buttons.get('acceptance-application-reset').click()
  await flush()
  assert.equal(state.resetFields, 1)
  assert.equal(state.pageCalls.at(-1).projectId, undefined)
  assert.equal(state.buttons.has('acceptance-application-create'), true)
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  state.fields.get('form-remark')?.('新建验收申请')
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.deepEqual(state.createCalls[0], {
    projectId: LARGE_PROJECT_ID,
    requestId: state.createCalls[0].requestId,
    batchQty: '12.5000',
    attachmentUrls: [],
    customData: {},
    remark: '新建验收申请'
  })
  assert.equal(state.formOpen, false)
  assert.equal(typeof vm, 'object')
})

serialTest('发起与质量处理权限分离，处理动作使用高位 Long/Decimal 字符串且失败可重试', async () => {
  mountPage(['project:acceptance-application:query'])
  await flush()
  assert.equal(state.buttons.has(`acceptance-application-submit-${LARGE_ID}`), false)
  assert.equal(state.buttons.has(`acceptance-application-process-${LARGE_ID}`), false)

  const { app, vm } = mountPage()
  await flush()
  state.list = [{ ...structuredClone(initialRow), status: 'submitted', qualifiedQty: undefined, unqualifiedQty: undefined }]
  await vm.$.setupState.getList()
  await flush()
  assert.equal(state.buttons.has(`acceptance-application-process-${LARGE_ID}`), true)
  state.failures.process = true
  await state.buttons.get(`acceptance-application-process-${LARGE_ID}`).click()
  await flush()
  state.fields.get('form-qualifiedQty')?.('12.5000')
  state.fields.get('form-unqualifiedQty')?.('0.0000')
  const submit = state.buttons.get('acceptance-application-submit')
  await Promise.all([submit.click(), submit.click()])
  await flush()
  assert.equal(state.processCalls.length, 1)
  assert.equal(state.formOpen, true)
  assert.ok(state.messages.some(([type, message]) => type === 'error' && message === '处理失败'))
  state.failures.process = false
  await state.buttons.get('acceptance-application-submit').click()
  await flush()
  assert.deepEqual(state.processCalls.at(-1), {
    id: LARGE_ID,
    batchQty: '12.5000',
    qualifiedQty: '12.5000',
    unqualifiedQty: '0.0000',
    problemDesc: undefined,
    reworkRequirement: undefined,
    fullRework: false,
    attachmentUrls: ['https://files.example/acceptance.pdf'],
    customData: { source: 'qa' },
    remark: '待提交'
  })
  assert.equal(state.formOpen, false)
})

serialTest('无查询权限不请求，列表失败保留旧数据并可重试，提交双击只发一次', async () => {
  const noQuery = mountPage([])
  await flush()
  assert.equal(state.pageCalls.length, 0)
  assert.equal(state.buttons.has('acceptance-application-create'), false)
  const withQuery = mountPage()
  await flush()
  state.failures.list = true
  await state.buttons.get('acceptance-application-query').click()
  await flush()
  assert.deepEqual(state.tableData, state.list)
  state.failures.list = false
  await state.buttons.get('acceptance-application-retry').click()
  await flush()
  await state.buttons.get('acceptance-application-create').click()
  await flush()
  state.fields.get('form-projectId')?.(LARGE_PROJECT_ID)
  await flush()
  state.fields.get('form-batchQty')?.('12.5000')
  state.failures.create = true
  await Promise.all([state.buttons.get('acceptance-application-submit').click(), state.buttons.get('acceptance-application-submit').click()])
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(state.formOpen, true)
  assert.ok(state.messages.some(([type, message]) => type === 'error' && message === '创建失败'))
})

serialTest('验收申请页面挂载新版质量层级并保留列表操作区', async () => {
  const { root } = mountPage()
  await flush()
  const source = await readFile(pageFile, 'utf8')
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const style = compiler.compileStyle({ source: descriptor.styles[0].content, filename: pageFile, id: 'mat017c-acceptance-application' })
  assert.equal(style.errors.length, 0)
  assert.match(style.code, /prefers-reduced-motion/)
  assert.match(style.code, /max-width:\s*1023px/)
  assert.ok(findNodes(root, (node) => node.props?.class?.includes('quality-page')).length > 0)
  assert.ok(findNodes(root, (node) => node.props?.class === 'quality-page__filter-card').length > 0)
  assert.ok(findNodes(root, (node) => node.props?.class === 'quality-page__data-card').length > 0)
  assert.equal(state.tableData[0].acceptanceNo, 'AC-2026-0001')
  assert.equal(state.buttons.has('acceptance-application-create'), true)
})

serialTest('PH2-020 详情保留四位数量并回显整个项目申请容量', async () => {
  const { root } = mountPage(); await flush()
  state.list[0].batchQty = '0.0001'
  await state.buttons.get(`acceptance-application-detail-${LARGE_ID}`).click(); await flush()
  assert.match(treeText(root), /0\.0001/)
  assert.match(treeText(root), /累计已申请/)
  assert.match(treeText(root), /60\.0000/)
})

serialTest('PH2-021 初验详情显示末道来源并保留完整名称提示', async () => {
  const { root } = mountPage(); await flush()
  state.list[0].processTaskId = LARGE_ID
  state.list[0].processName = '末道装配与检验'
  await state.buttons.get(`acceptance-application-detail-${LARGE_ID}`).click(); await flush()
  assert.match(treeText(root), /来源工序/)
  assert.match(treeText(root), /末道装配与检验/)
  assert.ok(findNodes(root, node => node.props?.title === '末道装配与检验').length > 0)
})
