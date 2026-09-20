import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { after, before, test } from 'node:test'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const pagePrefix = '\0pc-operation-log-page:'
const virtualIds = {
  vue: '@pc-operation-log-vue',
  baseApi: '@pc-operation-log-base-api',
  contractApi: '@pc-operation-log-contract-api',
  latest: '@pc-operation-log-latest',
  element: '@pc-operation-log-element',
  format: '@pc-operation-log-format',
  confirm: '@pc-operation-log-confirm',
  router: '@pc-operation-log-router',
  permission: '@pc-operation-log-permission',
  panel: '@pc-operation-log-panel'
}
const files = {
  base: path.join(pcRoot, 'src/views/project/base/index.vue'),
  contract: path.join(pcRoot, 'src/views/project/contract/index.vue')
}

const compilePage = async (filename, kind) => {
  let source = await readFile(filename, 'utf8')
  const imports = kind === 'base'
    ? `import { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
    : `import { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  source = source.replace('<script lang="ts" setup>', `<script lang="ts" setup>\n${imports}`)
  source = source
    .replaceAll("'@/api/project/base'", `'${virtualIds.baseApi}'`)
    .replaceAll("'@/api/project/contract'", `'${virtualIds.contractApi}'`)
    .replaceAll("'@/views/project/foundation/latestRequest.mjs'", `'${virtualIds.latest}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.format}'`)
    .replaceAll("'@/views/project/shared/confirmProjectAction.mjs'", `'${virtualIds.confirm}'`)
    .replaceAll("'vue-router'", `'${virtualIds.router}'`)
    .replaceAll("'@/utils/permission'", `'${virtualIds.permission}'`)
    .replaceAll("'@/views/project/shared/ProjectOperationLogPanel.vue'", `'${virtualIds.panel}'`)
  if (kind === 'contract') source = source.replace('const projectPageModules = import.meta.glob', 'const projectPageModules = () =>')
  const descriptor = compiler.parse(source, { filename }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: filename })
  let script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const compiled = ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
  return compiled.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-operation-log-pages-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/base/index.vue')) return pagePrefix + files.base
    if (id.endsWith('/contract/index.vue')) return pagePrefix + files.contract
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.baseApi) {
      return `export const ProjectBaseApi = {\n getProjectPage: (...args) => globalThis.__pageApi.basePage(...args),\n getProject: (...args) => globalThis.__pageApi.baseDetail(...args),\n createProject: async () => {}\n}`
    }
    if (id === virtualIds.contractApi) {
      return `export const ProjectContractApi = {\n getContractPage: (...args) => globalThis.__pageApi.contractPage(...args),\n getContract: (...args) => globalThis.__pageApi.contractDetail(...args),\n createContract: async () => {}, updateContract: async () => {}, voidContract: async () => {}, bindContract: async () => {}, unbindContract: async () => {}, transferContract: async () => {}\n}`
    }
    if (id === virtualIds.latest) {
      return `export const createLatestRequest = () => async ({ request, args, onStart, onSuccess, onError, onFinish }) => {\n onStart?.(); try { const data = await request(...args); onSuccess?.(data) } catch (error) { onError?.(error) } finally { onFinish?.() }\n}`
    }
    if (id === virtualIds.element) return `export const useMessage = () => ({ success() {}, warning() {}, confirm: async () => true })`
    if (id === virtualIds.format) return 'export const dateFormatter = () => ""'
    if (id === virtualIds.confirm) return 'export const confirmProjectAction = async () => true'
    if (id === virtualIds.router) return 'export const useRouter = () => ({ push() {} })'
    if (id === virtualIds.permission) return 'export const checkPermi = () => true'
    if (id === virtualIds.panel) {
      return `import { defineComponent, h, watch } from '${virtualIds.vue}'\nexport default defineComponent({ props: { scope: Object }, setup(props) {\n const record = () => { if (props.scope) globalThis.__operationLogScopes.push({ ...props.scope }) }\n watch(() => props.scope, record, { immediate: true, deep: true })\n return () => h('section', { 'data-operation-log': props.scope?.type })\n} })`
    }
    if (id.startsWith(pagePrefix)) return compilePage(id.slice(pagePrefix.length), id.endsWith(files.base) ? 'base' : 'contract')
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, children: [], parent: null } },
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
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  setup(props, context) { return () => props.modelValue ? h('div', context.attrs, context.slots.default?.()) : null }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () => h('div', { class: 'table' }, props.data.map((row) => {
      globalThis.__tableRow = row
      return context.slots.default?.({ row })
    }))
  }
})
const ColumnStub = defineComponent({
  setup(_props, context) { return () => context.slots.default?.({ row: globalThis.__tableRow }) }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) { return () => h('button', { ...context.attrs, disabled: props.disabled, onClick: context.attrs.onClick }, context.slots.default?.()) }
})

const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const findButtons = (root, label) => {
  const result = []
  const walk = (node) => { if (node.type === 'button' && node.children?.some((child) => child.text === label)) result.push(node); for (const child of node.children || []) walk(child) }
  walk(root)
  return result
}

let server
let renderer
let basePage
let contractPage
before(async () => {
  server = await createServer({ root: pcRoot, appType: 'custom', configFile: false, mode: 'test', plugins: [virtualPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  basePage = (await server.ssrLoadModule(pagePrefix + files.base)).default
  contractPage = (await server.ssrLoadModule(pagePrefix + files.contract)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const mount = (page) => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Pagination', 'Icon', 'ElAlert', 'ElForm', 'ElFormItem', 'ElInput', 'ElSelect', 'ElOption', 'ElDescriptions', 'ElDescriptionsItem', 'ElDatePicker', 'ElInputNumber', 'ElTag', 'ElLink', 'UploadFile', 'ElRow', 'ElCol']) app.component(name, GenericStub)
  app.component('Dialog', DialogStub); app.component('dialog', DialogStub)
  app.component('ElTable', TableStub); app.component('el-table', TableStub)
  app.component('ElButton', ButtonStub); app.component('el-button', ButtonStub)
  app.component('ElTableColumn', ColumnStub); app.component('el-table-column', ColumnStub)
  app.directive('loading', {}); app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  const vm = app.mount(root)
  return { app, root, vm }
}

test('project and contract details mount operation logs for visible business records', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  globalThis.__pageApi = {
    basePage: async () => ({ list: [{ id: 11, projectCode: 'P-11', projectName: '项目11' }], total: 1 }),
    baseDetail: async (id) => ({ id, projectCode: `P-${id}`, projectName: `项目${id}` }),
    contractPage: async () => ({ list: [{ id: 31, contractNo: 'C-31', projectIds: [], attachmentUrls: [], status: 'active' }], total: 1 }),
    contractDetail: async (id) => ({ id, contractNo: `C-${id}`, projectIds: [], attachmentUrls: [], status: 'active' })
  }
  const base = mount(basePage); await flush()
  findButtons(base.root, '详情')[0].props.onClick(); await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [{ type: 'project', projectId: 11 }])

  globalThis.__operationLogScopes = []
  const contract = mount(contractPage); await flush()
  findButtons(contract.root, '详情')[0].props.onClick(); await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [{ type: 'contract', contractId: 31 }])
})

test('operation logs do not require an independent query operation permission', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  globalThis.__pageApi = {
    basePage: async () => ({ list: [{ id: 12, projectCode: 'P-12', projectName: '项目12' }], total: 1 }),
    baseDetail: async (id) => ({ id, projectCode: `P-${id}`, projectName: `项目${id}` }),
    contractPage: async () => ({ list: [{ id: 32, contractNo: 'C-32', projectIds: [], attachmentUrls: [], status: 'active' }], total: 1 }),
    contractDetail: async (id) => ({ id, contractNo: `C-${id}`, projectIds: [], attachmentUrls: [], status: 'active' })
  }
  const base = mount(basePage); await flush(); findButtons(base.root, '详情')[0].props.onClick(); await flush()
  const contract = mount(contractPage); await flush(); findButtons(contract.root, '详情')[0].props.onClick(); await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [
    { type: 'project', projectId: 12 },
    { type: 'contract', contractId: 32 }
  ])
})

test('contract detail switches quickly and keeps only the latest operation-log scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  const firstDetail = new Promise((resolve) => { globalThis.__resolveContract31 = resolve })
  const secondDetail = new Promise((resolve) => { globalThis.__resolveContract32 = resolve })
  const detailCalls = []
  globalThis.__pageApi = {
    contractPage: async () => ({
      list: [
        { id: 31, contractNo: 'C-31', projectIds: [], attachmentUrls: [], status: 'active' },
        { id: 32, contractNo: 'C-32', projectIds: [], attachmentUrls: [], status: 'active' }
      ],
      total: 2
    }),
    contractDetail: async (id) => {
      detailCalls.push(id)
      return id === 31 ? firstDetail : secondDetail
    },
    basePage: async () => ({ list: [], total: 0 }),
    baseDetail: async () => ({})
  }
  const mounted = mount(contractPage)
  await flush()
  mounted.vm.$.setupState.openDetail(31)
  mounted.vm.$.setupState.openDetail(32)
  await flush()
  assert.deepEqual(detailCalls, [31, 32])

  globalThis.__resolveContract32({ id: 32, contractNo: 'C-32', projectIds: [], attachmentUrls: [], status: 'active' })
  await flush()
  globalThis.__resolveContract31({ id: 31, contractNo: 'C-31', projectIds: [], attachmentUrls: [], status: 'active' })
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [{ type: 'contract', contractId: 32 }])
})

test('closing a project detail invalidates its pending operation-log scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolveDetail
  const pendingDetail = new Promise((resolve) => { resolveDetail = resolve })
  globalThis.__pageApi = {
    basePage: async () => ({ list: [{ id: 41, projectCode: 'P-41', projectName: '项目41' }], total: 1 }),
    baseDetail: async () => pendingDetail,
    contractPage: async () => ({ list: [], total: 0 }),
    contractDetail: async () => ({})
  }

  const mounted = mount(basePage)
  await flush()
  mounted.vm.$.setupState.openDetail(41)
  await flush()
  mounted.vm.$.setupState.clearDetail()
  resolveDetail({ id: 41, projectCode: 'P-41', projectName: '项目41' })
  await flush()

  assert.deepEqual(globalThis.__operationLogScopes, [])
})

test('closing a contract detail resets its loading state and scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolveDetail
  const pendingDetail = new Promise((resolve) => { resolveDetail = resolve })
  globalThis.__pageApi = {
    contractPage: async () => ({ list: [{ id: 51, contractNo: 'C-51', projectIds: [], attachmentUrls: [], status: 'active' }], total: 1 }),
    contractDetail: async () => pendingDetail,
    basePage: async () => ({ list: [], total: 0 }),
    baseDetail: async () => ({})
  }

  const mounted = mount(contractPage)
  await flush()
  const pendingOpen = mounted.vm.$.setupState.openDetail(51)
  await flush()
  assert.equal(mounted.vm.$.setupState.detailLoading, true)
  mounted.vm.$.setupState.clearDetail()
  assert.equal(mounted.vm.$.setupState.detailLoading, false)
  resolveDetail({ id: 51, contractNo: 'C-51', projectIds: [], attachmentUrls: [], status: 'active' })
  await pendingOpen
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [])
})
