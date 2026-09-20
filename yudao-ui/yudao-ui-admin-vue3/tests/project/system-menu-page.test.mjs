import assert from 'node:assert/strict'
import test from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import vueJsxPlugin from '@vitejs/plugin-vue-jsx'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const pagePath = path.join(root, 'src/views/system/menu/index.vue')
const pageId = path.posix.join(root.replaceAll('\\', '/'), 'tests/project/__virtual-system-menu-page.tsx')
const ids = {
  vue: '@pc-system-menu-vue',
  element: '@pc-system-menu-element',
  api: '@pc-system-menu-api',
  dict: '@pc-system-menu-dict',
  tree: '@pc-system-menu-tree',
  perm: '@pc-system-menu-perm',
  cache: '@pc-system-menu-cache',
  business: '@pc-system-menu-business',
  form: '@pc-system-menu-form',
  icon: '@pc-system-menu-icon',
  constants: '@pc-system-menu-constants'
}
const vueNames = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`),
  'export default vue'
].join('\n')
const moduleReplacements = [
  ["'@/api/system/menu'", ids.api],
  ["'@/utils/dict'", ids.dict],
  ["'@/utils/tree'", ids.tree],
  ["'@/utils/permission'", ids.perm],
  ["'@/utils/constants'", ids.constants],
  ["'@/hooks/web/useCache'", ids.cache],
  ["'@/store/modules/businessMenu.mjs'", ids.business],
  ["'./MenuForm.vue'", ids.form],
  ["'@/components/DictTag/src/DictTag.vue'", ids.dict],
  ["'@/components/Icon'", ids.icon],
  ["'element-plus'", ids.element]
]

const compilePage = () => {
  let source = require('node:fs').readFileSync(pagePath, 'utf8')
  source = source.replace(
    '<script lang="tsx" setup>',
    `<script lang="tsx" setup>\nimport { ref, reactive, onMounted } from '${ids.vue}'\nimport { useMessage, useI18n } from '${ids.element}'`
  )
  for (const [from, to] of moduleReplacements) source = source.replaceAll(from, `'${to}'`)
  const descriptor = compiler.parse(source, { filename: 'SystemMenu.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'SystemMenu.vue', genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'SystemMenu.vue',
    id: 'SystemMenu.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return `${scriptResult.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`
}

const stubs = {
  name: 'pc-system-menu-page-test-stubs',
  resolveId(id) {
    if (id === 'vue') return ids.vue
    return Object.values(ids).includes(id) ? id : id === pageId ? pageId : undefined
  },
  load(id) {
    if (id === pageId) return compilePage()
    if (id === ids.vue) return vueBridge
    if (id === ids.element) return `
export const useMessage = () => ({ confirm: async () => true })
export const useI18n = () => ({ t: (key) => key })
export const ElButton = {}
export const TableV2FixedDir = { LEFT: 'left', RIGHT: 'right' }
export const ElSwitch = {}`
    if (id === ids.api) return `
export const MenuVO = {}
export const getMenuList = (params) => globalThis.__menuApi.getMenuList(params)
export const deleteMenu = async () => {}
export const updateMenu = async () => {}`
    if (id === ids.dict) return `
export const DICT_TYPE = { COMMON_STATUS: 'status' }
export const getIntDictOptions = () => []
export default {}`
    if (id === ids.tree) return `
export const handleTree = (rows) => {
  globalThis.__handleTreeCalls.push(rows)
  return rows.filter(Boolean)
}`
    if (id === ids.perm) return 'export const checkPermi = () => false'
    if (id === ids.constants) return 'export const CommonStatusEnum = { ENABLE: 0, DISABLE: 1 }'
    if (id === ids.cache) return 'export const CACHE_KEY = { USER: "u", ROLE_ROUTERS: "r" }; export const useCache = () => ({ wsCache: { delete() {} } })'
    if (id === ids.business) return `
export const filterBusinessMenuRecords = (rows) => {
  globalThis.__businessFilterCalls.push(rows)
  return rows
}
export const filterBusinessMenuRecordsByQuery = (rows, query) => rows.filter((row) =>
  (!query.name || row.name.includes(query.name)) && (query.status === undefined || row.status === query.status)
)`
    if (id === ids.form) return 'export default { setup() { return () => null } }'
    if (id === ids.icon) return 'export const Icon = {}'
    return undefined
  }
}

const autoResizer = defineComponent({
  inheritAttrs: false,
  setup(_props, { slots }) {
    return () => h('div', slots.default?.({ width: 1200, height: 1000 }))
  }
})
const table = defineComponent({
  inheritAttrs: false,
  props: { data: Array, expandedRowKeys: Array },
  setup(props) {
    return () => {
      globalThis.__menuView = { data: props.data, expanded: props.expandedRowKeys }
      return h('div')
    }
  }
})
const genericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, { attrs, slots }) {
    return () => h('div', attrs, slots.default?.())
  }
})
const operations = {
  patchProp(element, key, _old, value) { element.props[key] = value },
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

let server
let page
let renderer
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }

test.before(async () => {
  server = await createServer({
    root,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [stubs, vueJsxPlugin()],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(operations)
})
test.after(async () => { await server?.close() })

test('菜单页真实查询过滤树列表并按当前菜单 id 展开折叠', async () => {
  const rows = [
    { id: 1, name: '项目管理', parentId: 0, status: 1 },
    { id: 2, name: '项目列表', parentId: 1, status: 1 }
  ]
  const calls = []
  globalThis.__menuApi = { getMenuList: async (params) => { calls.push({ ...params }); return rows } }
  globalThis.__handleTreeCalls = []
  globalThis.__businessFilterCalls = []
  globalThis.__menuView = undefined
  const app = renderer.createApp(page)
  app.component('el-table-v2', table)
  app.component('el-auto-resizer', autoResizer)
  for (const name of ['ContentWrap', 'el-form', 'el-form-item', 'el-input', 'el-select', 'el-option', 'el-button', 'el-empty', 'MenuForm']) app.component(name, genericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const vm = app.mount({ type: 'root', props: {}, children: [], parent: null })
  await flush()

  assert.deepEqual(calls, [{}])
  assert.deepEqual(globalThis.__businessFilterCalls, [rows])
  assert.deepEqual(globalThis.__handleTreeCalls, [rows])
  assert.deepEqual(globalThis.__menuView.data, rows)

  vm.$.setupState.queryParams.name = '列表'
  vm.$.setupState.handleQuery()
  await flush()
  assert.deepEqual(calls, [{}, {}])
  assert.deepEqual(globalThis.__menuView.data, [rows[1]])

  vm.$.setupState.list = rows
  vm.$.setupState.toggleExpandAll()
  assert.deepEqual(vm.$.setupState.expandedRowKeys, [1, 2])
  vm.$.setupState.toggleExpandAll()
  assert.deepEqual(vm.$.setupState.expandedRowKeys, [])
})
