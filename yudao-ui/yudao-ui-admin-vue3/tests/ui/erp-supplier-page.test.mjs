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
const componentId = '\0pc-erp-supplier-page'
const virtualIds = {
  vue: '@pc-erp-supplier-vue',
  dict: '@pc-erp-supplier-dict',
  formatTime: '@pc-erp-supplier-format-time',
  download: '@pc-erp-supplier-download',
  api: '@pc-erp-supplier-api',
  form: '@pc-erp-supplier-form'
}
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const pageState = {
  calls: [],
  tableData: null,
  total: null,
  resetFields: 0,
  buttonHandlers: [],
  inputUpdates: []
}
const initialList = [
  { id: 1, name: '供应商 A', contact: '联系人 A', mobile: '13800000000', telephone: '010-10000000' }
]
const filteredList = [
  { id: 2, name: '供应商 B', contact: '联系人 B', mobile: '13900000000', telephone: '010-20000000' }
]
const querySnapshot = (params) => ({
  pageNo: params.pageNo,
  pageSize: params.pageSize,
  name: params.name,
  mobile: params.mobile,
  telephone: params.telephone
})

const compileComponent = () => {
  let source = require('node:fs').readFileSync(
    path.join(root, 'src/views/erp/purchase/supplier/index.vue'),
    'utf8'
  )
  source = source
    .replace(
      '<script setup lang="ts">',
      `<script setup lang="ts">\nimport { onMounted, reactive, ref } from '${virtualIds.vue}'\nconst useMessage = () => ({ delConfirm: async () => {}, exportConfirm: async () => {}, success: () => {} })\nconst useI18n = () => ({ t: (key) => key })`
    )
    .replaceAll("'@/utils/dict'", `'${virtualIds.dict}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'@/utils/download'", `'${virtualIds.download}'`)
    .replaceAll("'@/api/erp/purchase/supplier'", `'${virtualIds.api}'`)
    .replaceAll("'./SupplierForm.vue'", `'${virtualIds.form}'`)

  const descriptor = compiler.parse(source, { filename: 'erp-purchase-supplier.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'erp-purchase-supplier.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'erp-purchase-supplier.vue',
    id: 'erp-purchase-supplier.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
    .replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const plugin = {
  name: 'pc-erp-supplier-page-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compileComponent()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.dict) return "export const DICT_TYPE = { COMMON_STATUS: 'COMMON_STATUS' }"
    if (id === virtualIds.formatTime) return 'export const dateFormatter = () => ""'
    if (id === virtualIds.download) return 'export default { excel: () => {} }'
    if (id === virtualIds.api) {
      return `
const querySnapshot = ${querySnapshot.toString()}
const initialList = ${JSON.stringify(initialList)}
const filteredList = ${JSON.stringify(filteredList)}
export const SupplierVO = {}
export const SupplierApi = {
  async getSupplierPage(params) {
    const pageState = globalThis.__erpSupplierPageState
    pageState.calls.push(querySnapshot(params))
    return { list: params.name ? filteredList : initialList, total: params.name ? 1 : 1 }
  },
  async deleteSupplier() {},
  async exportSupplier() {}
}`
    }
    if (id === virtualIds.form) {
      return "import { defineComponent, h } from '@pc-erp-supplier-vue'; export default defineComponent({ setup: () => () => h('div') })"
    }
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
  cloneNode(node) { return { ...node } },
  insertStaticContent() { return [] }
}

const passthroughStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})
const formStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      resetFields() {
        pageState.resetFields += 1
        pageState.inputUpdates.forEach((update) => update?.(undefined))
      }
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const inputStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    pageState.inputUpdates.push(context.attrs['onUpdate:modelValue'])
    return () => h('input', context.attrs)
  }
})
const buttonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    pageState.buttonHandlers.push(context.attrs.onClick)
    return () => h('button', context.attrs, context.slots.default?.())
  }
})
const tableStub = defineComponent({
  inheritAttrs: false,
  props: { data: { type: Array, default: () => [] } },
  setup(props) {
    return () => {
      pageState.tableData = props.data
      return h('div')
    }
  }
})
const paginationStub = defineComponent({
  inheritAttrs: false,
  props: { total: { type: Number, default: 0 } },
  setup(props) {
    return () => {
      pageState.total = props.total
      return h('div')
    }
  }
})

let server
let component
let renderer
const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const mountPage = () => {
  pageState.calls.length = 0
  pageState.tableData = null
  pageState.total = null
  pageState.resetFields = 0
  pageState.buttonHandlers.length = 0
  pageState.inputUpdates.length = 0
  globalThis.__erpSupplierPageState = pageState

  const app = renderer.createApp(component)
  for (const name of ['ContentWrap', 'doc-alert', 'el-form-item', 'el-table-column', 'dict-tag']) {
    app.component(name, passthroughStub)
  }
  app.component('el-form', formStub)
  app.component('el-input', inputStub)
  app.component('el-button', buttonStub)
  app.component('el-table', tableStub)
  app.component('Pagination', paginationStub)
  app.component('Icon', passthroughStub)
  app.directive('hasPermi', () => {})
  app.directive('loading', () => {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { app, root: rootNode, vm: app.mount(rootNode) }
}

test.before(async () => {
  server = await createServer({
    root,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [plugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  component = (await server.ssrLoadModule(componentId)).default
  renderer = createRenderer(hostOperations)
})
test.after(async () => { await server?.close() })

test('ERP供应商真实页面查询、列表分页、搜索和重置行为保持不变', async () => {
  mountPage()
  await flush()

  assert.deepEqual(pageState.calls[0], {
    pageNo: 1,
    pageSize: 10,
    name: undefined,
    mobile: undefined,
    telephone: undefined
  })
  assert.deepEqual(pageState.tableData, initialList)
  assert.equal(pageState.total, 1)

  pageState.inputUpdates[0]('供应商 B')
  pageState.buttonHandlers[0]()
  await flush()
  assert.deepEqual(pageState.calls[1], {
    pageNo: 1,
    pageSize: 10,
    name: '供应商 B',
    mobile: undefined,
    telephone: undefined
  })
  assert.deepEqual(pageState.tableData, filteredList)

  pageState.buttonHandlers[1]()
  await flush()
  assert.equal(pageState.resetFields, 1)
  assert.deepEqual(pageState.calls[2], {
    pageNo: 1,
    pageSize: 10,
    name: undefined,
    mobile: undefined,
    telephone: undefined
  })
  assert.deepEqual(pageState.tableData, initialList)
})
