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

const pageFile = path.join(pcRoot, 'src/views/project/deliverySignoff/index.vue')
const formFile = path.join(pcRoot, 'src/views/project/deliverySignoff/DeliverySignoffForm.vue')
const pageId = '\0pc-delivery-signoff-page'
const formId = '\0pc-delivery-signoff-form'
const virtualIds = {
  vue: '@pc-delivery-signoff-vue',
  api: '@pc-delivery-signoff-api',
  permission: '@pc-delivery-signoff-permission',
  latest: '@pc-delivery-signoff-latest',
  element: '@pc-delivery-signoff-element',
  panel: '@pc-delivery-signoff-panel',
  actions: '@pc-delivery-signoff-actions'
}

const ids = {
  pending: '9007199254740993',
  signed: '9007199254740994',
  voided: '9007199254740995',
  project: '2087123349853548553',
  outbound: '9223372036854775000'
}

const makeRow = (status = 'pending', id = ids.pending) => ({
  id,
  signoffNo: `QS-${id}`,
  projectId: ids.project,
  outboundId: ids.outbound,
  customerName: '客户A',
  signoffUser: '张三',
  signoffDate: '2026-08-20',
  warrantyStartDate: '2026-08-20',
  warrantyEndDate: '2027-08-19',
  attachmentUrls: ['https://files.example/signoff.pdf'],
  customData: { source: 'test' },
  remark: '已核对',
  status
})

const state = {
  permissions: new Set(),
  pageCalls: [],
  getCalls: [],
  createCalls: [],
  updateCalls: [],
  confirmCalls: [],
  cancelCalls: [],
  rows: [],
  total: 0,
  tableData: [],
  paginationTotal: 0,
  fields: new Map(),
  buttons: new Map(),
  prompts: [],
  errors: [],
  failures: { update: false, confirm: false, cancel: false },
  deferred: null,
  formDialogVisible: false
}

const resetState = (permissions = ['project:delivery-signoff:query', 'project:delivery-signoff:create', 'project:delivery-signoff:update'], rows = [makeRow()]) => {
  state.permissions = new Set(permissions)
  state.pageCalls = []
  state.getCalls = []
  state.createCalls = []
  state.updateCalls = []
  state.confirmCalls = []
  state.cancelCalls = []
  state.rows = rows
  state.total = rows.length
  state.tableData = []
  state.paginationTotal = 0
  state.fields = new Map()
  state.buttons = new Map()
  state.prompts = []
  state.errors = []
  state.failures = { update: false, confirm: false, cancel: false }
  state.deferred = null
  state.formDialogVisible = false
  globalThis.__deliverySignoff = state
}

const compileSfc = async (file, id, replacements) => {
  let source = await readFile(file, 'utf8')
  source = source.replace('<script lang="ts" setup>', `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from 'vue'\nimport { useMessage } from '${virtualIds.element}'`)
  for (const [from, to] of Object.entries(replacements)) source = source.replaceAll(`'${from}'`, `'${to}'`)
  const descriptor = compiler.parse(source, { filename: file }).descriptor
  const script = compiler.compileScript(descriptor, { id: file, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: file,
    id: file,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
}

const virtualPlugin = {
  name: 'pc-delivery-signoff-page-test-virtuals',
  resolveId(id) {
    if (id === 'vue') return virtualIds.vue
    if (id === pageId || id === formId || Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/views/project/deliverySignoff/index.vue')) return pageId
    if (id.endsWith('/views/project/deliverySignoff/DeliverySignoffForm.vue')) return formId
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.permission) return `export const checkPermi = (permissions) => globalThis.__deliverySignoff.permissions.has(permissions[0])`
    if (id === virtualIds.element) return `export const useMessage = () => ({ success: (message) => globalThis.__deliverySignoff.errors.push(['success', message]), error: (message) => globalThis.__deliverySignoff.errors.push(['error', message]), prompt: async () => ({ value: '客户要求复核' }), confirm: async () => true })`
    if (id === virtualIds.latest) return `export const createLatestRequest = () => { let latest = 0; return async ({ request, args, onStart, onSuccess, onError, onFinish }) => { const current = ++latest; onStart(); try { const value = await request(...args); if (current === latest) onSuccess(value) } catch (error) { if (current === latest) onError(error) } finally { if (current === latest) onFinish() } } }`
    if (id === virtualIds.panel) return `export default { name: 'ProjectOperationLogPanel', props: { projectId: [String, Number], bizId: [String, Number], objectCode: String }, template: '<div data-test="operation-log-panel" />' }`
    if (id === virtualIds.actions) return `export const createSubmitLock = () => { let locked = false; return async (operation) => { if (locked) return false; locked = true; try { await operation(); return true } finally { locked = false } } }; export const createSignoffThenRefresh = async ({ confirm, request, refresh }) => { await confirm(); await request(); await refresh(); return true }`
    if (id === virtualIds.api) return `
      export const ProjectDeliverySignoffApi = {
        getSignoffPage: async (params) => { const s = globalThis.__deliverySignoff; s.pageCalls.push({ ...params }); return { list: s.rows, total: s.total } },
        getSignoff: async (id) => { const s = globalThis.__deliverySignoff; s.getCalls.push(id); return s.rows.find((row) => row.id === id) || s.rows[0] },
        createSignoff: async (data) => { globalThis.__deliverySignoff.createCalls.push(data); return '9007199254740996' },
        updateSignoff: async (data) => { const s = globalThis.__deliverySignoff; s.updateCalls.push(data); if (s.failures.update) throw new Error('更新失败'); return true },
        confirmSignoff: async (id, reason) => { const s = globalThis.__deliverySignoff; s.confirmCalls.push({ id, reason }); if (s.deferred) await s.deferred.promise; if (s.failures.confirm) throw new Error('确认失败'); return true },
        cancelSignoff: async (id, reason) => { const s = globalThis.__deliverySignoff; s.cancelCalls.push({ id, reason }); if (s.deferred) await s.deferred.promise; if (s.failures.cancel) throw new Error('取消失败'); return true }
      }
    `
    if (id === pageId) return compileSfc(pageFile, id, {
      '@/api/project/deliverySignoff': virtualIds.api,
      '@/utils/permission': virtualIds.permission,
      '@/views/project/foundation/latestRequest.mjs': virtualIds.latest,
      '@/views/project/shared/ProjectOperationLogPanel.vue': virtualIds.panel,
      './DeliverySignoffForm.vue': formId
    })
    if (id === formId) return compileSfc(formFile, id, {
      '@/api/project/deliverySignoff': virtualIds.api,
      './signoffActions.mjs': virtualIds.actions
    })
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
const FormStub = defineComponent({ inheritAttrs: false, setup(_props, context) { context.expose({ validate: async () => true, clearValidate() {} }); return () => h('form', context.attrs, context.slots.default?.()) } })
const ButtonStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => { const key = context.attrs['data-test']; if (key) state.buttons.set(String(key), { click: context.attrs.onClick, disabled: context.attrs.disabled }); return h('button', context.attrs, context.slots.default?.()) } } })
const FieldStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => { const field = context.attrs['data-field']; if (field && context.attrs['onUpdate:modelValue']) state.fields.set(String(field), context.attrs['onUpdate:modelValue']); return h('input', context.attrs) } } })
const TableStub = defineComponent({ props: { data: { type: Array, default: () => [] } }, setup(props, context) { return () => { state.tableData = props.data; return h('div', props.data.map((row) => { state.currentRow = row; return h('div', { 'data-row-id': row.id }, [context.slots.default?.({ row })]) })) } } })
const ColumnStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('span', context.slots.default?.({ row: state.currentRow })) } })
const PaginationStub = defineComponent({ props: { total: { type: Number, default: 0 } }, setup(props) { return () => { state.paginationTotal = props.total; return h('div') } } })
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) {
    return () => {
      if (String(context.attrs.title || '').includes('客户签收')) state.formDialogVisible = Boolean(props.modelValue)
      if (!props.modelValue) return null
      return h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()])
    }
  }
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

const mountPage = (permissions, rows) => {
  resetState(permissions, rows)
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'el-alert', 'el-row', 'el-col', 'el-form-item', 'el-option', 'el-tag', 'el-descriptions', 'el-descriptions-item', 'el-link']) app.component(name, GenericStub)
  app.component('el-form', FormStub)
  app.component('el-input', FieldStub)
  app.component('el-input-number', FieldStub)
  app.component('el-select', FieldStub)
  app.component('el-date-picker', FieldStub)
  app.component('el-textarea', FieldStub)
  app.component('el-button', ButtonStub)
  app.component('el-table', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.component('UploadFile', FieldStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { app, root, vm: app.mount(root) }
}
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }

test('real SFC exposes pending-only actions and keeps signed/voided read-only', async () => {
  let mounted = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10 })
  assert.deepEqual(state.tableData, [makeRow()])
  assert.equal(state.paginationTotal, 1)
  assert.ok(state.buttons.has(`signoff-edit-${ids.pending}`))
  assert.ok(state.buttons.has(`signoff-confirm-${ids.pending}`))
  assert.ok(state.buttons.has(`signoff-cancel-${ids.pending}`))

  mounted = mountPage(undefined, [makeRow('signed', ids.signed)])
  await flush()
  assert.equal([...state.buttons.keys()].some((key) => key.startsWith('signoff-edit-') || key.startsWith('signoff-confirm-') || key.startsWith('signoff-cancel-')), false)

  mounted = mountPage(undefined, [makeRow('voided', ids.voided)])
  await flush()
  assert.equal([...state.buttons.keys()].some((key) => key.startsWith('signoff-edit-') || key.startsWith('signoff-confirm-') || key.startsWith('signoff-cancel-')), false)
})

test('real SFC submits exact high Long strings, locks confirm, and preserves a failed edit for retry', async () => {
  const mounted = mountPage()
  await flush()
  await state.buttons.get(`signoff-edit-${ids.pending}`).click()
  await flush()
  assert.deepEqual(state.getCalls, [ids.pending])
  state.fields.get('form-signoffNo')?.('QS-UPDATED')
  state.fields.get('form-projectId')?.(ids.project)
  state.fields.get('form-outboundId')?.(ids.outbound)
  state.fields.get('form-signoffDate')?.('2026-08-21')
  state.failures.update = true
  await state.buttons.get('signoff-form-submit').click()
  assert.deepEqual(state.updateCalls, [{
    id: ids.pending,
    signoffNo: 'QS-UPDATED',
    projectId: ids.project,
    outboundId: ids.outbound,
    customerName: '客户A',
    signoffUser: '张三',
    signoffDate: '2026-08-21',
    warrantyStartDate: '2026-08-20',
    warrantyEndDate: '2027-08-19',
    attachmentUrls: ['https://files.example/signoff.pdf'],
    customData: { source: 'test' },
    remark: '已核对'
  }])
  assert.ok(state.buttons.has('signoff-form-submit'))
  state.failures.update = false
  await state.buttons.get('signoff-form-submit').click()
  assert.equal(state.updateCalls.length, 2)
  assert.equal(state.formDialogVisible, false)

  state.deferred = {}
  state.deferred.promise = new Promise((resolve) => { state.deferred.resolve = resolve })
  const confirmButton = state.buttons.get(`signoff-confirm-${ids.pending}`)
  const first = confirmButton.click()
  await flush()
  await confirmButton.click()
  assert.equal(state.confirmCalls.length, 1)
  state.deferred.resolve()
  await first
  assert.deepEqual(state.confirmCalls, [{ id: ids.pending, reason: '客户要求复核' }])

  state.failures.cancel = true
  await state.buttons.get(`signoff-cancel-${ids.pending}`).click()
  assert.deepEqual(state.cancelCalls, [{ id: ids.pending, reason: '客户要求复核' }])
  assert.equal(state.buttons.has('signoff-action-retry'), true)
  state.failures.cancel = false
  await state.buttons.get('signoff-action-retry').click()
  assert.deepEqual(state.cancelCalls, [
    { id: ids.pending, reason: '客户要求复核' },
    { id: ids.pending, reason: '客户要求复核' }
  ])
})

test('real SFC queries visible records while keeping create and update permission gates', async () => {
  mountPage([], [makeRow()])
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.buttons.has('signoff-create'), false)
  assert.equal([...state.buttons.keys()].some((key) => key.startsWith('signoff-edit-') || key.startsWith('signoff-confirm-') || key.startsWith('signoff-cancel-')), false)

  mountPage(['project:delivery-signoff:create'], [])
  await flush()
  await state.buttons.get('signoff-create').click()
  await flush()
  state.fields.get('form-signoffNo')?.('QS-CREATED')
  state.fields.get('form-projectId')?.(ids.project)
  state.fields.get('form-outboundId')?.(ids.outbound)
  state.fields.get('form-signoffDate')?.('2026-08-22')
  await state.buttons.get('signoff-form-submit').click()
  assert.deepEqual(state.createCalls, [{
    signoffNo: 'QS-CREATED',
    projectId: ids.project,
    outboundId: ids.outbound,
    customerName: undefined,
    signoffUser: undefined,
    signoffDate: '2026-08-22',
    warrantyStartDate: undefined,
    warrantyEndDate: undefined,
    attachmentUrls: [],
    customData: undefined,
    remark: undefined
  }])
  assert.equal(state.formDialogVisible, false)
})
