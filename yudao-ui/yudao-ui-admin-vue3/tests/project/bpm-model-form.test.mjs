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
const componentId = '\0pc-bpm-model-form'
const virtualIds = {
  vue: '@pc-bpm-model-form-vue',
  router: '@pc-bpm-model-form-router',
  message: '@pc-bpm-model-form-message',
  tagsViewStore: '@pc-bpm-model-form-tags-view-store',
  userStore: '@pc-bpm-model-form-user-store',
  tagsView: '@pc-bpm-model-form-tags-view',
  modelApi: '@pc-bpm-model-form-model-api',
  formApi: '@pc-bpm-model-form-form-api',
  categoryApi: '@pc-bpm-model-form-category-api',
  userApi: '@pc-bpm-model-form-user-api',
  deptApi: '@pc-bpm-model-form-dept-api',
  definitionApi: '@pc-bpm-model-form-definition-api',
  constants: '@pc-bpm-model-form-constants',
  basicInfo: '@pc-bpm-model-form-basic-info',
  formDesign: '@pc-bpm-model-form-form-design',
  processDesign: '@pc-bpm-model-form-process-design',
  extraSettings: '@pc-bpm-model-form-extra-settings',
  contentWrap: '@pc-bpm-model-form-content-wrap'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  const source = require('node:fs').readFileSync(
    path.join(root, 'src/views/bpm/model/form/index.vue'),
    'utf8'
  ).replace('v-show="currentStep === 3"', '')
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { nextTick, onBeforeUnmount, onMounted, provide, ref, unref, watch } from '${virtualIds.vue}'`
    )
    .replaceAll("'vue-router'", `'${virtualIds.router}'`)
    .replaceAll("'@/hooks/web/useMessage'", `'${virtualIds.message}'`)
    .replaceAll("'@/store/modules/tagsView'", `'${virtualIds.tagsViewStore}'`)
    .replaceAll("'@/store/modules/user'", `'${virtualIds.userStore}'`)
    .replaceAll("'@/hooks/web/useTagsView'", `'${virtualIds.tagsView}'`)
    .replaceAll("'@/api/bpm/model'", `'${virtualIds.modelApi}'`)
    .replaceAll("'@/api/bpm/form'", `'${virtualIds.formApi}'`)
    .replaceAll("'@/api/bpm/category'", `'${virtualIds.categoryApi}'`)
    .replaceAll("'@/api/system/user'", `'${virtualIds.userApi}'`)
    .replaceAll("'@/api/system/dept'", `'${virtualIds.deptApi}'`)
    .replaceAll("'@/api/bpm/definition'", `'${virtualIds.definitionApi}'`)
    .replaceAll("'@/utils/constants'", `'${virtualIds.constants}'`)
    .replaceAll("'./BasicInfo.vue'", `'${virtualIds.basicInfo}'`)
    .replaceAll("'./FormDesign.vue'", `'${virtualIds.formDesign}'`)
    .replaceAll("'./ProcessDesign.vue'", `'${virtualIds.processDesign}'`)
    .replaceAll("'./ExtraSettings.vue'", `'${virtualIds.extraSettings}'`)

  const descriptor = compiler.parse(source, { filename: 'BpmModelForm.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'BpmModelForm.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'BpmModelForm.vue',
    id: 'BpmModelForm.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const childStub = defineComponent({
  setup(_props, { expose }) {
    expose({ validate: async () => true, initData() {} })
    return () => h('div')
  }
})

const genericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const plugin = {
  name: 'pc-bpm-model-form-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compilePage()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.router) return `export const useRoute = () => ({ params: { type: 'create' } })\nexport const useRouter = () => globalThis.__bpmModelFormApi.router`
    if (id === virtualIds.message) return `export const useMessage = () => globalThis.__bpmModelFormApi.message`
    if (id === virtualIds.tagsViewStore) return `export const useTagsViewStore = () => ({ delView() {} })`
    if (id === virtualIds.userStore) return `export const useUserStoreWithOut = () => ({ getUser: { id: 7 } })`
    if (id === virtualIds.tagsView) return `export const useTagsView = () => ({ setTitle() {} })`
    if (id === virtualIds.modelApi) return `export const createModel = (data) => globalThis.__bpmModelFormApi.createModel(data)\nexport const deployModel = (id) => globalThis.__bpmModelFormApi.deployModel(id)`
    if (id === virtualIds.formApi) return `export const getFormSimpleList = async () => []`
    if (id === virtualIds.categoryApi) return `export const CategoryApi = { getCategorySimpleList: async () => [] }`
    if (id === virtualIds.userApi) return `export const getSimpleUserList = async () => []`
    if (id === virtualIds.deptApi) return `export const getSimpleDeptList = async () => []`
    if (id === virtualIds.definitionApi) return `export const getProcessDefinition = async () => ({})`
    if (id === virtualIds.constants) return `export const BpmModelFormType = { NORMAL: 1 }\nexport const BpmModelType = { BPMN: 1, SIMPLE: 2 }\nexport const BpmAutoApproveType = { NONE: 0 }`
    if ([virtualIds.basicInfo, virtualIds.formDesign, virtualIds.processDesign, virtualIds.extraSettings].includes(id)) {
      return 'export default { setup(_props, { expose }) { expose({ validate: async () => true, initData() {} }); return () => null } }'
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

let server
let page
let renderer

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const mountPage = () => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'el-button', 'Icon']) app.component(name, genericStub)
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

test('新建流程发布使用 createModel 返回的字符串 modelId', async () => {
  const createCalls = []
  const deployCalls = []
  globalThis.__bpmModelFormApi = {
    createModel: async (data) => { createCalls.push(data); return '9007199254740993' },
    deployModel: async (id) => { deployCalls.push(id); return true },
    router: { push: async () => {} },
    message: { confirm: async () => true, success() {}, warning() {} }
  }

  const mounted = mountPage()
  await flush()
  await mounted.vm.$.setupState.handleDeploy()

  assert.equal(createCalls.length, 1)
  assert.deepEqual(deployCalls, ['9007199254740993'])
})
