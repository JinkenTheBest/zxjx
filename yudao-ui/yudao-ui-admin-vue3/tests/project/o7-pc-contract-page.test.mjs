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
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const pageFile = path.join(appRoot, 'src/views/project/contract/index.vue')
const pageId = '\0pc-project-contract-page:' + pageFile
const virtualIds = {
  vue: '@pc-project-contract-vue',
  router: '@pc-project-contract-router',
  element: '@pc-project-contract-element',
  permission: '@pc-project-contract-permission',
  formatTime: '@pc-project-contract-format-time',
  confirm: '@pc-project-contract-confirm',
  api: '@pc-project-contract-api',
  operationLog: '@pc-project-contract-operation-log'
}

const HIGH_CONTRACT_ID = '9007199254740993'
const HIGH_PROJECT_ID = '9007199254740995'
const HIGH_TARGET_CONTRACT_ID = '9007199254740997'

const state = {
  permissions: new Set(),
  list: [],
  details: new Map(),
  pageCalls: [],
  detailCalls: [],
  detailQueue: [],
  createCalls: [],
  updateCalls: [],
  voidCalls: [],
  bindCalls: [],
  unbindCalls: [],
  transferCalls: [],
  createQueue: [],
  bindQueue: [],
  transferQueue: [],
  messages: [],
  confirmMessages: [],
  events: [],
  confirmResult: true,
  formResetCount: 0
}

const resetState = () => {
  state.permissions = new Set()
  state.list = [{
    id: HIGH_CONTRACT_ID,
    contractNo: 'HT-HIGH-001',
    projectIds: [HIGH_PROJECT_ID],
    attachmentUrls: ['https://example.test/contract.pdf'],
    status: 'active',
    customData: { source: 'fixture' },
    remark: '合同备注',
    createTime: '2026-08-21 10:00:00',
    updateTime: '2026-08-21 10:00:00'
  }]
  state.details = new Map([[HIGH_CONTRACT_ID, { ...state.list[0] }]])
  for (const key of ['pageCalls', 'detailCalls', 'detailQueue', 'createCalls', 'updateCalls', 'voidCalls', 'bindCalls', 'unbindCalls', 'transferCalls', 'createQueue', 'bindQueue', 'transferQueue', 'messages', 'confirmMessages', 'events']) state[key] = []
  state.confirmResult = true
  state.formResetCount = 0
}

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    'vue-router': virtualIds.router,
    '@/api/project/contract': virtualIds.api,
    '@/utils/formatTime': virtualIds.formatTime,
    '@/utils/permission': virtualIds.permission,
    '@/views/project/shared/confirmProjectAction.mjs': virtualIds.confirm,
    '@/views/project/shared/ProjectOperationLogPanel.vue': virtualIds.operationLog
  })) source = source.replaceAll(`'${from}'`, `'${to}'`)
  source = source.replace(
    "const projectPageModules = import.meta.glob('/src/views/project/**/index.vue')",
    "const projectPageModules = { '/src/views/project/base/index.vue': true }"
  )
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

const nextResult = (queue, fallback) => {
  const result = queue.length ? queue.shift() : fallback
  if (result instanceof Error) throw result
  return result
}

const virtualPlugin = {
  name: 'pc-project-contract-page-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(virtualIds).includes(id)) return id
    if (id === '@/utils/dateDisplay') return path.join(appRoot, 'src/utils/dateDisplay.ts').replaceAll('\\', '/')
    if (id.endsWith('/project/contract/index.vue')) return pageId
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.router) return `export const useRouter = () => ({ push: async (location) => { globalThis.__projectContract.router.pushes.push(location) } })`
    if (id === virtualIds.element) return `export const useMessage = () => ({
      success: (message) => globalThis.__projectContract.messages.push(['success', message]),
      warning: (message) => globalThis.__projectContract.messages.push(['warning', message]),
      error: (message) => globalThis.__projectContract.messages.push(['error', message]),
      confirm: async () => globalThis.__projectContract.confirmResult
    })`
    if (id === virtualIds.permission) return `export const checkPermi = (permissions) => globalThis.__projectContract.permissions.has(permissions[0])`
    if (id === virtualIds.formatTime) return `export const dateFormatter = (row, column, value) => value`
    if (id === virtualIds.confirm) return `export const confirmProjectAction = async (_show, content) => { const state = globalThis.__projectContract; state.confirmMessages.push(content); state.events.push(['confirm', content]); return state.confirmResult }`
    if (id === virtualIds.operationLog) return `export default {}`
    if (id === virtualIds.api) return `const take = (queue, fallback) => { const result = queue.length ? queue.shift() : fallback; if (result instanceof Error) throw result; return result }
    export const ProjectContractApi = {
      getContractPage: async (params) => { const state = globalThis.__projectContract; state.pageCalls.push({ ...params }); return { list: state.list, total: state.list.length } },
      getContract: async (id) => { const state = globalThis.__projectContract; state.detailCalls.push(id); const detail = take(state.detailQueue, state.details.get(id)); if (!detail) throw new Error('合同不存在'); return detail },
      createContract: async (data) => { const state = globalThis.__projectContract; state.createCalls.push(data); return await take(state.createQueue, '${HIGH_CONTRACT_ID}') },
      updateContract: async (id, data) => { const state = globalThis.__projectContract; state.updateCalls.push({ id, data }); return await take(state.createQueue, true) },
      voidContract: async (id) => { const state = globalThis.__projectContract; state.voidCalls.push(id); return true },
      bindContract: async (data) => { const state = globalThis.__projectContract; state.bindCalls.push(data); return await take(state.bindQueue, true) },
      unbindContract: async (projectId, reason) => { const state = globalThis.__projectContract; state.unbindCalls.push({ projectId, reason }); return true },
      transferContract: async (data) => { const state = globalThis.__projectContract; state.transferCalls.push(data); state.events.push(['transfer', data]); return await take(state.transferQueue, true) }
    }`
    if (id === pageId) return compilePage()
    return undefined
  }
}

const TABLE_ROWS = Symbol('project-contract-table-rows')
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
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})
const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      resetFields: () => { globalThis.__projectContract.formResetCount += 1 },
      clearValidate: () => undefined,
      validate: async () => undefined
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const InputStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number, Array], default: '' } },
  setup(props, context) { return () => h('input', { ...context.attrs, value: props.modelValue, 'data-input-kind': 'text' }) }
})
const InputNumberStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number], default: '' } },
  setup(props, context) { return () => h('input', { ...context.attrs, value: props.modelValue, 'data-number-input': 'true' }) }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) { return () => h('button', { ...context.attrs, disabled: props.disabled, loading: props.loading }, context.slots.default?.()) }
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
    return () => h('div', { class: 'el-table-column', 'data-sortable': props.sortable ? 'true' : 'false' }, (table?.data || []).map((row) => context.slots.default?.({ row })))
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
const collectText = (node) => {
  const text = []
  const walk = (current) => { if (current.text) text.push(current.text); for (const child of current.children || []) walk(child) }
  walk(node)
  return text.join(' ')
}
const visibleButtons = (root) => findNodes(root, (node) => node.type === 'button' && node.props['data-permission-hidden'] !== 'true')
const findButton = (root, text) => {
  const button = visibleButtons(root).find((node) => collectText(node).replace(/\s/g, '').includes(text.replace(/\s/g, '')))
  assert.ok(button, `expected visible button ${text}`)
  return button
}
const findInput = (root, predicate) => {
  const input = findNodes(root, (node) => node.type === 'input' && predicate(node))[0]
  assert.ok(input, 'expected input')
  return input
}
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }

const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

let server
let renderer
let page
const mountPage = () => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'el-form-item', 'el-option', 'el-descriptions', 'el-descriptions-item', 'Pagination', 'Icon', 'el-select', 'el-link', 'el-tag', 'UploadFile']) app.component(name, GenericStub)
  app.component('el-input', InputStub)
  app.component('el-input-number', InputNumberStub)
  app.component('el-form', FormStub)
  app.component('el-table', TableStub)
  app.component('el-table-column', TableColumnStub)
  app.component('el-button', ButtonStub)
  app.component('Dialog', DialogStub)
  app.component('el-alert', AlertStub)
  app.directive('loading', {})
  app.directive('hasPermi', {
    created(element, binding) {
      if (!state.permissions.has(binding.value?.[0])) element.props['data-permission-hidden'] = 'true'
    }
  })
  app.config.errorHandler = (error) => { throw error }
  const root = { type: 'root', props: {}, children: [], parent: null }
  app.mount(root)
  return { app, root }
}

before(async () => {
  globalThis.__projectContract = { ...state, router: { pushes: [] } }
  Object.assign(globalThis.__projectContract, state)
  server = await createServer({ appType: 'custom', configFile: false, mode: 'test', plugins: [virtualPlugin], root: appRoot, server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server.close() })
beforeEach(() => { resetState(); Object.assign(globalThis.__projectContract, state) })

test('contract page queries server pagination and hides create action without permission', async () => {
  state.permissions = new Set(['project:contract:query'])
  Object.assign(globalThis.__projectContract, state)
  const mounted = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10, contractNo: undefined, status: undefined })
  assert.equal(visibleButtons(mounted.root).some((button) => collectText(button).includes('新增合同')), false)
  findButton(mounted.root, '搜索').props.onClick()
  await flush()
  findButton(mounted.root, '重置').props.onClick()
  await flush()
  assert.equal(globalThis.__projectContract.formResetCount, 1)
  assert.equal(state.pageCalls.at(-1).pageNo, 1)
})

test('contract save locks duplicate clicks and retains form with a retryable error', async () => {
  state.permissions = new Set(['project:contract:query', 'project:contract:create'])
  Object.assign(globalThis.__projectContract, state)
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, '新增合同').props.onClick()
  await flush()
  const contractNo = findInput(mounted.root, (node) => node.props.placeholder === '必填，请手动输入合同编号')
  contractNo.props['onUpdate:modelValue']?.('HT-RETRY-001')
  state.createQueue.push(new Error('合同保存失败'), 'created')
  const saveButton = () => findButton(mounted.root, '保存')
  await assert.doesNotReject(() => Promise.all([saveButton().props.onClick(), saveButton().props.onClick()]))
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(contractNo.props.value, 'HT-RETRY-001')
  assert.match(collectText(mounted.root), /合同保存失败/)
  await saveButton().props.onClick()
  await flush()
  assert.equal(state.createCalls.length, 2)
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '新增合同').length, 0)
})

test('contract association uses text inputs and preserves high Long IDs through a failed retry', async () => {
  state.permissions = new Set(['project:contract:query', 'project:contract:bind'])
  Object.assign(globalThis.__projectContract, state)
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, '详情').props.onClick()
  await flush()
  const bindButton = visibleButtons(mounted.root).filter((button) => collectText(button).includes('归集订单')).at(-1)
  assert.ok(bindButton)
  bindButton.props.onClick()
  await flush()
  assert.equal(findNodes(mounted.root, (node) => node.props['data-number-input'] === 'true').length, 0)
  const projectInput = findInput(mounted.root, (node) => node.props.placeholder === '请输入需要归集的项目/订单 ID')
  projectInput.props['onUpdate:modelValue']?.(HIGH_PROJECT_ID)
  state.bindQueue.push(new Error('归集失败'), true)
  const submit = () => findButton(mounted.root, '确认归集')
  await assert.doesNotReject(() => Promise.all([submit().props.onClick(), submit().props.onClick()]))
  await flush()
  assert.equal(state.bindCalls.length, 1)
  assert.deepEqual(state.bindCalls[0], { contractId: HIGH_CONTRACT_ID, projectId: HIGH_PROJECT_ID })
  assert.match(collectText(mounted.root), /归集失败/)
  await submit().props.onClick()
  await flush()
  assert.equal(state.bindCalls.length, 2)
})

test('contract transfer confirms high Long IDs before one request and keeps a failed dialog retryable', async () => {
  state.permissions = new Set(['project:contract:query', 'project:contract:transfer'])
  Object.assign(globalThis.__projectContract, state)
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, '详情').props.onClick()
  await flush()
  findButton(mounted.root, '转移').props.onClick()
  await flush()

  const targetInput = findInput(mounted.root, (node) => node.props['data-field'] === 'targetContractId')
  targetInput.props['onUpdate:modelValue']?.(`000${HIGH_TARGET_CONTRACT_ID}`)
  const reasonInput = findInput(mounted.root, (node) => node.props.type === 'textarea')
  reasonInput.props['onUpdate:modelValue']?.('转移原因')
  state.transferQueue.push(new Error('转移失败'), true)

  const submit = () => findButton(mounted.root, '确认')
  await Promise.all([submit().props.onClick(), submit().props.onClick()])
  await flush()
  assert.equal(state.transferCalls.length, 1)
  assert.deepEqual(state.transferCalls[0], {
    projectId: HIGH_PROJECT_ID,
    targetContractId: HIGH_TARGET_CONTRACT_ID,
    reason: '转移原因'
  })
  assert.match(state.confirmMessages[0], new RegExp(`${HIGH_PROJECT_ID}.*${HIGH_TARGET_CONTRACT_ID}`))
  assert.ok(state.events.findIndex(([type]) => type === 'confirm') < state.events.findIndex(([type]) => type === 'transfer'))
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '转移订单').length, 1)
  assert.match(collectText(mounted.root), /转移失败/)

  await submit().props.onClick()
  await flush()
  assert.equal(state.transferCalls.length, 2)
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '转移订单').length, 0)
})

test('editing detail failure keeps the dialog and retries exactly one get', async () => {
  state.permissions = new Set(['project:contract:query', 'project:contract:update'])
  Object.assign(globalThis.__projectContract, state)
  const firstLoad = deferred()
  state.detailQueue.push(firstLoad.promise, {
    ...state.list[0],
    contractNo: 'HT-EDIT-RETRY-001',
    remark: 'retry detail'
  })
  const mounted = mountPage()
  await flush()
  const editButton = visibleButtons(mounted.root).find((button) => collectText(button).includes('编辑'))
  assert.ok(editButton)
  editButton.props.onClick()
  await flush()
  assert.equal(state.detailCalls.length, 1)
  firstLoad.reject(new Error('编辑详情暂时不可用'))
  await flush()
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '编辑合同').length, 1)
  assert.match(collectText(mounted.root), /编辑详情暂时不可用/)
  const retryButton = findButton(mounted.root, '重试加载编辑详情')
  await retryButton.props.onClick()
  await flush()
  assert.equal(state.detailCalls.length, 2)
  const contractNo = findInput(mounted.root, (node) => node.props['data-field'] === 'contractNo')
  assert.equal(contractNo.props.value, 'HT-EDIT-RETRY-001')
  assert.doesNotMatch(collectText(mounted.root), /编辑详情暂时不可用/)
})

test('a late edit response cannot overwrite the newer contract object', async () => {
  state.permissions = new Set(['project:contract:query', 'project:contract:update'])
  const secondContractId = '9007199254740997'
  const secondContract = {
    ...state.list[0],
    id: secondContractId,
    contractNo: 'HT-EDIT-B',
    projectIds: [HIGH_PROJECT_ID],
    remark: 'newer object'
  }
  state.list = [state.list[0], secondContract]
  state.details.set(secondContractId, secondContract)
  Object.assign(globalThis.__projectContract, state)
  const requestA = deferred()
  const requestB = deferred()
  state.detailQueue.push(requestA.promise, requestB.promise)
  const mounted = mountPage()
  await flush()
  const editButtons = visibleButtons(mounted.root).filter((button) => collectText(button).includes('编辑'))
  assert.equal(editButtons.length, 2)
  editButtons[0].props.onClick()
  editButtons[1].props.onClick()
  await flush()
  requestB.resolve({ ...secondContract, contractNo: 'HT-EDIT-B' })
  await flush()
  requestA.resolve({ ...state.list[0], contractNo: 'HT-EDIT-A-LATE', remark: 'stale object' })
  await flush()
  assert.equal(state.detailCalls.length, 2)
  assert.equal(findInput(mounted.root, (node) => node.props['data-field'] === 'contractNo').props.value, 'HT-EDIT-B')
  const remarkInput = findNodes(mounted.root, (node) => node.type === 'input' && node.props.type === 'textarea')[0]
  assert.equal(remarkInput.props.value, 'newer object')
  assert.doesNotMatch(collectText(mounted.root), /stale object/)
})
