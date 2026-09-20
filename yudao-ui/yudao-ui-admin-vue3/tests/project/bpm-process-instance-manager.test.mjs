import assert from 'node:assert/strict'
import test from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const pageId = '\0pc-bpm-process-instance-manager-page'
const ids = {
  vue: '@pc-bpm-process-instance-manager-vue',
  runtime: '@pc-bpm-process-instance-manager-runtime',
  api: '@pc-bpm-process-instance-manager-api',
  category: '@pc-bpm-process-instance-manager-category',
  user: '@pc-bpm-process-instance-manager-user',
  dict: '@pc-bpm-process-instance-manager-dict',
  formatTime: '@pc-bpm-process-instance-manager-format-time'
}
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  let source = require('node:fs').readFileSync(path.join(root, 'src/views/bpm/processInstance/manager/index.vue'), 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, onMounted, onActivated } from '${ids.vue}'\nimport { useMessage, useI18n, useRouter } from '${ids.runtime}'`
  )
  source = source
    .replaceAll("'@/api/bpm/processInstance'", `'${ids.api}'`)
    .replaceAll("'@/api/bpm/category'", `'${ids.category}'`)
    .replaceAll("'@/api/system/user'", `'${ids.user}'`)
    .replaceAll("'@/utils/dict'", `'${ids.dict}'`)
    .replaceAll("'@/utils/formatTime'", `'${ids.formatTime}'`)
    .replaceAll("'element-plus'", `'${ids.runtime}'`)
  const descriptor = compiler.parse(source, { filename: 'BpmProcessInstanceManager.vue' }).descriptor
  const script = compiler.compileScript(descriptor, { id: 'BpmProcessInstanceManager.vue' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'BpmProcessInstanceManager.vue',
    id: 'BpmProcessInstanceManager.vue',
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const setup = compiler.rewriteDefault(script.content, '__sfc_main', ['typescript'])
  return ts.transpileModule(`${setup}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`, {
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext }
  }).outputText.replaceAll("'vue'", `'${ids.vue}'`).replaceAll('"vue"', `"${ids.vue}"`)
}

const plugin = {
  name: 'pc-bpm-process-instance-manager-test-virtuals',
  resolveId(id) { return id === pageId || Object.values(ids).includes(id) ? id : undefined },
  load(id) {
    if (id === pageId) return compilePage()
    if (id === ids.vue) return vueBridge
    if (id === ids.runtime) return `
export const useMessage = () => ({ success: (...args) => globalThis.__bpmManager.messages.push(args) })
export const useI18n = () => ({ t: (key) => key })
export const useRouter = () => ({ push() {} })
export const ElMessageBox = { prompt: (...args) => globalThis.__bpmManager.prompt(...args) }`
    if (id === ids.api) return `
export const getProcessInstanceManagerPage = (params) => globalThis.__bpmManager.getPage(params)
export const cancelProcessInstanceByAdmin = (id, reason) => globalThis.__bpmManager.cancel(id, reason)`
    if (id === ids.category) return `
export const getCategorySimpleList = () => globalThis.__bpmManager.getCategories()
export const CategoryApi = { getCategorySimpleList }`
    if (id === ids.user) return 'export const getSimpleUserList = () => globalThis.__bpmManager.getUsers()'
    if (id === ids.dict) return "export const DICT_TYPE = { BPM_PROCESS_INSTANCE_STATUS: 'status' }; export const getIntDictOptions = () => []"
    if (id === ids.formatTime) return "export const dateFormatter = () => ''; export const formatPast2 = () => ''"
  }
}

const operations = {
  patchProp(el, key, _old, value) { el.props[key] = value },
  insert(el, parent) { el.parent = parent; parent.children.push(el) },
  remove(el) { if (el?.parent) el.parent.children = el.parent.children.filter((child) => child !== el) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, children: [], parent: null } },
  setText(node, text) { node.text = String(text) },
  setElementText(el, text) { el.text = String(text) },
  parentNode(el) { return el.parent },
  nextSibling() { return null }, querySelector() { return null }, setScopeId() {},
  cloneNode(node) { return { ...node } }, insertStaticContent() { return [] }
}
const genericStub = defineComponent({ inheritAttrs: false, setup(_props, { attrs, slots }) { return () => h('div', attrs, slots.default?.()) } })
const tableStub = defineComponent({
  inheritAttrs: false, props: { data: Array },
  setup(props) { return () => { globalThis.__bpmManager.table = props.data; return h('div') } }
})
const paginationStub = defineComponent({
  inheritAttrs: false, props: { total: Number, page: Number, limit: Number },
  setup(props) { return () => { globalThis.__bpmManager.pagination = { total: props.total, page: props.page, limit: props.limit }; return h('nav') } }
})
const formStub = defineComponent({
  inheritAttrs: false,
  setup(_props, { expose, slots }) { expose({ resetFields: () => { globalThis.__bpmManager.resetCalls += 1 } }); return () => h('form', slots.default?.()) }
})

let server
let page
let renderer
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const mount = () => {
  const app = renderer.createApp(page)
  app.component('el-form', formStub)
  app.component('el-table', tableStub)
  app.component('Pagination', paginationStub)
  for (const name of ['doc-alert', 'ContentWrap', 'el-form-item', 'el-select', 'el-option', 'el-input', 'el-date-picker', 'el-button', 'Icon', 'dict-tag', 'el-table-column']) app.component(name, genericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  return app.mount({ type: 'root', props: {}, children: [], parent: null })
}
const installApi = () => {
  const requests = []
  const cancellations = []
  const categories = [{ id: 2, name: '采购', code: 'purchase', status: 0, sort: 10 }]
  globalThis.__bpmManager = {
    messages: [], resetCalls: 0, table: undefined, pagination: undefined,
    getPage: async (params) => { requests.push({ ...params }); return { list: [{ id: 8, name: '采购审批', tasks: [] }], total: 1 } },
    getCategories: async () => categories,
    getUsers: async () => [{ id: 9, nickname: '管理员' }],
    prompt: async () => ({ value: '不再需要' }),
    cancel: async (id, reason) => { cancellations.push([id, reason]) }
  }
  return { requests, cancellations, categories }
}

test.before(async () => {
  server = await createServer({ root, appType: 'custom', configFile: false, mode: 'test', plugins: [plugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(operations)
})
test.after(async () => { await server?.close() })

test('流程实例管理页面保留初始查询、分页总数、分类数据、搜索和重置行为', async () => {
  const { requests, categories } = installApi()
  const vm = mount()
  await flush()
  assert.deepEqual(requests[0], { pageNo: 1, pageSize: 10, startUserId: undefined, name: '', processDefinitionId: undefined, category: undefined, status: undefined, createTime: [] })
  assert.deepEqual(globalThis.__bpmManager.table, [{ id: 8, name: '采购审批', tasks: [] }])
  assert.deepEqual(globalThis.__bpmManager.pagination, { total: 1, page: 1, limit: 10 })
  assert.deepEqual(vm.$.setupState.categoryList, categories)
  vm.$.setupState.queryParams.pageNo = 4
  vm.$.setupState.queryParams.name = '采购'
  vm.$.setupState.handleQuery()
  await flush()
  assert.equal(requests[1].pageNo, 1)
  assert.equal(requests[1].name, '采购')
  vm.$.setupState.queryParams.pageNo = 6
  vm.$.setupState.resetQuery()
  await flush()
  assert.equal(globalThis.__bpmManager.resetCalls, 1)
  assert.equal(requests[2].pageNo, 1)
})

test('流程实例取消仍通过命名空间 API 发送原行标识和原因并刷新', async () => {
  const { requests, cancellations } = installApi()
  const vm = mount()
  await flush()
  await vm.$.setupState.handleCancel({ id: 77 })
  await flush()
  assert.deepEqual(cancellations, [[77, '不再需要']])
  assert.equal(requests.length, 2)
  assert.deepEqual(globalThis.__bpmManager.messages, [['取消成功']])
})
