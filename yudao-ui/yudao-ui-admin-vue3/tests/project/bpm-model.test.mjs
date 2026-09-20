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
const componentId = '\0pc-bpm-model-page'
const virtualIds = {
  vue: '@pc-bpm-model-vue',
  runtime: '@pc-bpm-model-runtime',
  categoryApi: '@pc-bpm-model-category-api',
  modelApi: '@pc-bpm-model-api',
  draggable: '@pc-bpm-model-draggable',
  lodash: '@pc-bpm-model-lodash',
  categoryForm: '@pc-bpm-model-category-form',
  categoryList: '@pc-bpm-model-category-list'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  let source = require('node:fs').readFileSync(path.join(root, 'src/views/bpm/model/index.vue'), 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { computed, onActivated, reactive, ref } from '${virtualIds.vue}'\nimport { useMessage, useRouter } from '${virtualIds.runtime}'`
  )
  source = source
    .replaceAll("'vuedraggable'", `'${virtualIds.draggable}'`)
    .replaceAll("'@/api/bpm/category'", `'${virtualIds.categoryApi}'`)
    .replaceAll("'@/api/bpm/model'", `'${virtualIds.modelApi}'`)
    .replaceAll("'lodash-es'", `'${virtualIds.lodash}'`)
    .replaceAll("'../category/CategoryForm.vue'", `'${virtualIds.categoryForm}'`)
    .replaceAll("'./CategoryDraggableModel.vue'", `'${virtualIds.categoryList}'`)

  const descriptor = compiler.parse(source, { filename: 'BpmModel.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'BpmModel.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'BpmModel.vue',
    id: 'BpmModel.vue',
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
  name: 'pc-bpm-model-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compilePage()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.runtime) return 'export const useRouter = () => ({ push() {} })\nexport const useMessage = () => ({ success() {} })'
    if (id === virtualIds.categoryApi) return 'export const CategoryApi = { getCategorySimpleList: () => globalThis.__bpmModelApi.getCategorySimpleList(), updateCategorySortBatch: async () => true }'
    if (id === virtualIds.modelApi) return 'export const getModelList = (name) => globalThis.__bpmModelApi.getModelList(name)'
    if (id === virtualIds.draggable || id === virtualIds.categoryList) return 'export default { name: "Stub", setup(_props, { slots }) { return () => slots.default?.() } }'
    if (id === virtualIds.lodash) return 'export const cloneDeep = (value) => JSON.parse(JSON.stringify(value))'
    if (id === virtualIds.categoryForm) return 'export default { setup(_props, { expose }) { expose({ open() {} }); return () => null } }'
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
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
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
  for (const name of [
    'ContentWrap', 'Dialog', 'draggable', 'form-create', 'el-form', 'el-form-item', 'el-input',
    'el-button', 'el-dropdown', 'el-dropdown-menu', 'el-dropdown-item', 'el-divider', 'Icon'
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

test('流程模型页面按搜索词请求模型并保持分类分组', async () => {
  const modelRequests = []
  let categoryRequests = 0
  const models = [
    { id: 11, name: '采购审批', categoryName: '采购' },
    { id: 12, name: '研发审批', categoryName: '研发' }
  ]
  const categories = [
    { id: 1, name: '采购' },
    { id: 2, name: '研发' }
  ]
  globalThis.__bpmModelApi = {
    getModelList: async (name) => {
      modelRequests.push(name)
      return models.filter((model) => !name || model.name.includes(name))
    },
    getCategorySimpleList: async () => {
      categoryRequests += 1
      return categories
    }
  }

  const mounted = mountPage()
  await mounted.vm.$.setupState.getList()
  await flush()

  assert.deepEqual(modelRequests, [undefined])
  assert.equal(categoryRequests, 1)
  assert.deepEqual(mounted.vm.$.setupState.categoryGroup, [
    { ...categories[0], modelList: [models[0]] },
    { ...categories[1], modelList: [models[1]] }
  ])

  mounted.vm.$.setupState.queryParams.name = '采购'
  await mounted.vm.$.setupState.handleQuery()
  await flush()

  assert.deepEqual(modelRequests, [undefined, '采购'])
  assert.equal(categoryRequests, 2)
  assert.deepEqual(mounted.vm.$.setupState.categoryGroup, [
    { ...categories[0], modelList: [models[0]] },
    { ...categories[1], modelList: [] }
  ])
})
