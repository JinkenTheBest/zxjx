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
const componentId = '\0pc-bpm-process-expression-page'
const virtualIds = {
  vue: '@pc-bpm-process-expression-vue',
  elementPlus: '@pc-bpm-process-expression-element-plus',
  api: '@pc-bpm-process-expression-api',
  dict: '@pc-bpm-process-expression-dict',
  formatTime: '@pc-bpm-process-expression-format-time',
  form: '@pc-bpm-process-expression-form'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  const fs = require('node:fs')
  let source = fs.readFileSync(path.join(root, 'src/views/bpm/processExpression/index.vue'), 'utf8')
  source = source.replace(
    '<script setup lang="ts">',
    `<script setup lang="ts">\nimport { ref, reactive, onMounted } from '${virtualIds.vue}'\nimport { useMessage, useI18n } from '${virtualIds.elementPlus}'`
  )
  source = source
    .replaceAll("'@/api/bpm/processExpression'", `'${virtualIds.api}'`)
    .replaceAll("'@/utils/dict'", `'${virtualIds.dict}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'./ProcessExpressionForm.vue'", `'${virtualIds.form}'`)

  const descriptor = compiler.parse(source, { filename: 'BpmProcessExpression.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'BpmProcessExpression.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'BpmProcessExpression.vue',
    id: 'BpmProcessExpression.vue',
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
  name: 'pc-bpm-process-expression-test-virtuals',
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
      return `export const ProcessExpressionApi = {
  getProcessExpressionPage: (params) => globalThis.__bpmProcessExpressionApi.getPage(params),
  getProcessExpression: (id) => globalThis.__bpmProcessExpressionApi.get(id),
  createProcessExpression: (data) => globalThis.__bpmProcessExpressionApi.create(data),
  updateProcessExpression: (data) => globalThis.__bpmProcessExpressionApi.update(data),
  deleteProcessExpression: (id) => globalThis.__bpmProcessExpressionApi.remove(id),
  exportProcessExpression: (params) => globalThis.__bpmProcessExpressionApi.export(params)
}`
    }
    if (id === virtualIds.dict) {
      return `export const DICT_TYPE = { COMMON_STATUS: 'common_status' }
export const getIntDictOptions = () => []`
    }
    if (id === virtualIds.formatTime) return 'export const dateFormatter = () => ""'
    if (id === virtualIds.form) {
      return `export default {
  name: 'ProcessExpressionForm',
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
  cloneNode(node) { return { ...node } },
  insertStaticContent() { return [] }
}

const genericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const tableStub = defineComponent({
  inheritAttrs: false,
  props: { data: Array },
  setup(props) {
    return () => {
      globalThis.__bpmProcessExpressionTableData = props.data
      return h('div')
    }
  }
})

const paginationStub = defineComponent({
  inheritAttrs: false,
  props: { total: Number, page: Number, limit: Number },
  setup(props) {
    return () => {
      globalThis.__bpmProcessExpressionPagination = {
        total: props.total,
        page: props.page,
        limit: props.limit
      }
      return h('nav')
    }
  }
})

const formStub = defineComponent({
  inheritAttrs: false,
  setup(_props, { expose, slots }) {
    expose({ resetFields: () => { globalThis.__bpmProcessExpressionResetCalls++ } })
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
  app.component('Pagination', paginationStub)
  for (const name of [
    'doc-alert', 'ContentWrap', 'el-form-item', 'el-input', 'el-select', 'el-option',
    'el-date-picker', 'el-button', 'Icon', 'dict-tag', 'el-table-column'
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

test('流程表达式真实页面保留查询、列表分页、搜索和表单重置行为', async () => {
  const expressionList = [
    { id: 7, name: '订单表达式', status: 0, expression: 'order.created' }
  ]
  const requests = []
  globalThis.__bpmProcessExpressionResetCalls = 0
  globalThis.__bpmProcessExpressionTableData = undefined
  globalThis.__bpmProcessExpressionPagination = undefined
  globalThis.__bpmProcessExpressionApi = {
    getPage: async (params) => {
      requests.push({ ...params })
      return { list: expressionList, total: 1 }
    },
    get: async () => ({}),
    create: async () => true,
    update: async () => true,
    remove: async () => true,
    export: async () => true
  }

  const mounted = mountPage()
  await flush()

  assert.deepEqual(requests[0], {
    pageNo: 1,
    pageSize: 10,
    name: undefined,
    status: undefined,
    createTime: []
  })
  assert.deepEqual(globalThis.__bpmProcessExpressionTableData, expressionList)
  assert.deepEqual(globalThis.__bpmProcessExpressionPagination, { total: 1, page: 1, limit: 10 })

  mounted.vm.$.setupState.queryParams.pageNo = 4
  mounted.vm.$.setupState.queryParams.name = '订单'
  mounted.vm.$.setupState.handleQuery()
  await flush()
  assert.equal(requests[1].pageNo, 1)
  assert.equal(requests[1].name, '订单')

  mounted.vm.$.setupState.queryParams.pageNo = 6
  mounted.vm.$.setupState.resetQuery()
  await flush()
  assert.equal(globalThis.__bpmProcessExpressionResetCalls, 1)
  assert.equal(requests[2].pageNo, 1)
})
