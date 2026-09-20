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
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const componentId = '\0pc-bpm-category-page'
const virtualIds = {
  vue: '@pc-bpm-category-vue',
  elementPlus: '@pc-bpm-category-element-plus',
  api: '@pc-bpm-category-api',
  dict: '@pc-bpm-category-dict',
  formatTime: '@pc-bpm-category-format-time',
  form: '@pc-bpm-category-form'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  let source = require('node:fs').readFileSync(
    path.join(root, 'src/views/bpm/category/index.vue'),
    'utf8'
  )
  source = source.replace(
    '<script setup lang="ts">',
    `<script setup lang="ts">\nimport { ref, reactive, onMounted } from '${virtualIds.vue}'\nimport { useMessage, useI18n } from '${virtualIds.elementPlus}'`
  )
  source = source
    .replaceAll("'@/api/bpm/category'", `'${virtualIds.api}'`)
    .replaceAll("'@/utils/dict'", `'${virtualIds.dict}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'./CategoryForm.vue'", `'${virtualIds.form}'`)

  const descriptor = compiler.parse(source, { filename: 'BpmCategory.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'BpmCategory.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'BpmCategory.vue',
    id: 'BpmCategory.vue',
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
  name: 'pc-bpm-category-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compilePage()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.elementPlus) {
      return `export const useMessage = () => ({ delConfirm: async () => true, success() {} })
export const useI18n = () => ({ t: (key) => key })`
    }
    if (id === virtualIds.api) {
      return `export const CategoryApi = {
        getCategoryPage: (params) => globalThis.__bpmCategoryApi.getCategoryPage(params),
        deleteCategory: (id) => globalThis.__bpmCategoryApi.deleteCategory(id)
      }`
    }
    if (id === virtualIds.dict) {
      return `export const DICT_TYPE = { COMMON_STATUS: 'common_status' }
export const getIntDictOptions = () => []`
    }
    if (id === virtualIds.formatTime) return 'export const dateFormatter = () => ""'
    if (id === virtualIds.form) {
      return `export default {
        name: 'CategoryForm',
        setup(_props, { expose }) {
          expose({ open() {} })
          return () => null
        }
      }`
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
  cloneNode(element) { return { ...element } },
  insertStaticContent() { return [] }
}

const genericStub = defineComponent({
  inheritAttrs: false,
  props: { data: Array },
  setup(props, context) {
    if (props.data) globalThis.__bpmCategoryTableData = props.data
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const tableStub = defineComponent({
  inheritAttrs: false,
  props: { data: Array },
  setup(props) {
    return () => {
      globalThis.__bpmCategoryTableData = props.data
      return h('div')
    }
  }
})

const formStub = defineComponent({
  inheritAttrs: false,
  setup(_props, { expose, slots }) {
    expose({ resetFields: () => { globalThis.__bpmCategoryResetCalls++ } })
    return () => h('form', slots.default?.())
  }
})

let server
let page
let renderer

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const mountPage = () => {
  const app = renderer.createApp(page)
  app.component('el-form', formStub)
  app.component('el-table', tableStub)
  for (const name of [
    'doc-alert', 'ContentWrap', 'el-form-item', 'el-input', 'el-select', 'el-option',
    'el-date-picker', 'el-button', 'Icon', 'el-table-column', 'dict-tag', 'Pagination'
  ]) app.component(name, genericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { root: rootNode, vm: app.mount(rootNode) }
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
  page = (await server.ssrLoadModule(componentId)).default
  renderer = createRenderer(hostOperations)
})

test.after(async () => {
  await server?.close()
})

test('流程分类真实页面保留查询、列表渲染、搜索分页和表单重置行为', async () => {
  const categoryList = [
    { id: 7, name: '采购流程', code: 'purchase', status: 0, description: '采购审批', sort: 1, createTime: '2026-08-14 10:00:00' }
  ]
  const requests = []
  globalThis.__bpmCategoryResetCalls = 0
  globalThis.__bpmCategoryTableData = undefined
  globalThis.__bpmCategoryApi = {
    getCategoryPage: async (params) => {
      requests.push({ ...params })
      return { list: categoryList, total: 1 }
    },
    deleteCategory: async () => true
  }

  const mounted = mountPage()
  await flush()

  assert.deepEqual(requests[0], {
    pageNo: 1,
    pageSize: 10,
    name: undefined,
    code: undefined,
    status: undefined,
    createTime: []
  })
  assert.deepEqual(globalThis.__bpmCategoryTableData, categoryList)

  mounted.vm.$.setupState.queryParams.pageNo = 4
  mounted.vm.$.setupState.queryParams.name = '采购'
  mounted.vm.$.setupState.handleQuery()
  await flush()
  assert.equal(requests[1].pageNo, 1)
  assert.equal(requests[1].name, '采购')

  mounted.vm.$.setupState.queryParams.pageNo = 6
  mounted.vm.$.setupState.resetQuery()
  await flush()
  assert.equal(globalThis.__bpmCategoryResetCalls, 1)
  assert.equal(requests[2].pageNo, 1)
})
