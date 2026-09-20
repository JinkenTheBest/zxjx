import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

import { filterBusinessMenus } from '../../src/store/modules/businessMenu.mjs'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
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

const pageFile = path.join(root, 'src/views/project/ai/index.vue')
const virtualIds = {
  vue: '@pc-qwen-vue',
  api: '@pc-qwen-api',
  permission: '@pc-qwen-permission',
  businessError: '@pc-qwen-business-error',
  element: '@pc-qwen-element'
}
const pagePrefix = '\0pc-qwen-page:'
const state = {
  permissions: new Set(),
  metadata: {
    configured: true,
    status: 0,
    fingerprint: 'fp-123456789',
    version: '9007199254740993',
    updateTime: '2026-08-22 12:00:00'
  },
  getCalls: 0,
  rotateCalls: [],
  statusCalls: [],
  buttons: new Map(),
  fields: new Map(),
  fieldValues: new Map(),
  messages: [],
  alerts: [],
  errors: { get: undefined, rotate: undefined, status: undefined },
  deferred: { rotate: undefined, status: undefined }
}

const clone = (value) => structuredClone(value)

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, computed, onMounted, onBeforeUnmount } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/ai': virtualIds.api,
    '@/utils/permission': virtualIds.permission,
    '@/config/axios/businessError.mjs': virtualIds.businessError
  })) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${scriptResult.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-qwen-credential-page-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/ai/index.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.permission)
      return `export const checkPermi = (permissions) => globalThis.__pcQwen.permissions.has(permissions[0])`
    if (id === virtualIds.businessError)
      return `export const getBusinessErrorMessage = (error, action) => error?.message || action`
    if (id === virtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__pcQwen.messages.push(['success', message]),
        error: (message) => globalThis.__pcQwen.messages.push(['error', message])
      })`
    }
    if (id === virtualIds.api) {
      return `export const ProjectAiQwenCredentialApi = {
        getCredential: async () => {
          const state = globalThis.__pcQwen
          state.getCalls += 1
          if (state.errors.get) throw state.errors.get
          return structuredClone(state.metadata)
        },
        rotateCredential: async (data) => {
          const state = globalThis.__pcQwen
          state.rotateCalls.push(data)
          if (state.deferred.rotate) return await state.deferred.rotate
          if (state.errors.rotate) throw state.errors.rotate
          return structuredClone(state.metadata)
        },
        updateStatus: async (data) => {
          const state = globalThis.__pcQwen
          state.statusCalls.push(data)
          if (state.deferred.status) return await state.deferred.status
          if (state.errors.status) throw state.errors.status
          return structuredClone({ ...state.metadata, status: data.status })
        }
      }`
    }
    if (id.startsWith(pagePrefix)) return compilePage()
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

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      if (context.attrs.title) state.alerts.push(String(context.attrs.title))
      return h('div', context.attrs, context.slots.default?.())
    }
  }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) state.buttons.set(String(key), {
        click: context.attrs.onClick,
        disabled: context.attrs.disabled,
        loading: context.attrs.loading,
        text: context.slots.default?.().map((node) => node.children || '').join('')
      })
      return h('button', context.attrs, context.slots.default?.())
    }
  }
})
const FieldStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) {
        state.fields.set(String(key), context.attrs['onUpdate:modelValue'])
        state.fieldValues.set(String(key), context.attrs.modelValue)
      }
      return h('input', context.attrs)
    }
  }
})
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) {
    return () => props.modelValue
      ? h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()])
      : null
  }
})

let server
let page
let renderer
before(async () => {
  server = await createServer({
    root,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pagePrefix + pageFile)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const resetState = (permissions = ['project:ai-credential:query', 'project:ai-credential:update']) => {
  state.permissions = new Set(permissions)
  state.metadata = {
    configured: true,
    status: 0,
    fingerprint: 'fp-123456789',
    version: '9007199254740993',
    updateTime: '2026-08-22 12:00:00'
  }
  state.getCalls = 0
  state.rotateCalls = []
  state.statusCalls = []
  state.buttons = new Map()
  state.fields = new Map()
  state.fieldValues = new Map()
  state.messages = []
  state.alerts = []
  state.errors = { get: undefined, rotate: undefined, status: undefined }
  state.deferred = { rotate: undefined, status: undefined }
  globalThis.__pcQwen = state
}

const mountPage = (permissions, setup) => {
  resetState(permissions)
  setup?.(state)
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'ElCard', 'ElTag', 'ElDescriptions', 'ElDescriptionsItem', 'ElForm', 'ElFormItem'])
    app.component(name, GenericStub)
  app.component('ElAlert', AlertStub)
  app.component('ElButton', ButtonStub)
  app.component('ElInput', FieldStub)
  app.component('ElDialog', DialogStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { root: rootNode, vm: app.mount(rootNode) }
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}
const textOf = (node) => {
  if (!node) return ''
  if (node.type === '#text') return node.text
  return `${node.text || ''}${(node.children || []).map(textOf).join('')}`
}
const hasProp = (node, key, value) => {
  if (!node) return false
  if (node.props?.[key] === value) return true
  return (node.children || []).some((child) => hasProp(child, key, value))
}

test('动态菜单仅在凭据查询权限存在时保留真实 Qwen 配置入口', () => {
  const parent = {
    id: 7840,
    parentId: 7800,
    path: 'ai',
    component: 'project/ai/index',
    name: 'AI 分析'
  }
  const withQuery = filterBusinessMenus(
    [{ id: 7800, path: '/project', children: [parent] }],
    new Set(['project:ai-credential:query'])
  )
  assert.equal(
    withQuery[0].children.some((group) => group.children?.some((item) => item.component === 'project/ai/index')),
    true
  )
  const withoutQuery = filterBusinessMenus(
    [{ id: 7800, path: '/project', children: [parent] }],
    new Set()
  )
  assert.equal(
    withoutQuery.some((root) => root.children?.some((group) => group.children?.some((item) => item.component === 'project/ai/index'))),
    false
  )
})

test('真实 Qwen 页面读取元数据并按查询/更新权限呈现', async () => {
  const { root: rootNode } = mountPage()
  await flush()
  assert.equal(state.getCalls, 1)
  assert.equal(textOf(rootNode).includes('fp-123456789'), true)
  assert.equal(textOf(rootNode).includes('9007199254740993'), true)
  assert.equal(state.buttons.has('qwen-credential-rotate'), true)
  assert.equal(state.buttons.has('qwen-credential-disable'), true)
})

test('轮换使用精确版本并只在组件内保留 key，成功清空且失败保留重试值', async () => {
  mountPage()
  await flush()
  await state.buttons.get('qwen-credential-rotate').click()
  await flush()
  state.fields.get('qwen-credential-api-key')?.('qwen-secret-for-test')
  const rotation = deferred()
  state.deferred.rotate = rotation.promise
  const first = state.buttons.get('qwen-credential-submit').click()
  const second = state.buttons.get('qwen-credential-submit').click()
  assert.equal(state.rotateCalls.length, 1)
  assert.deepEqual(state.rotateCalls[0], { apiKey: 'qwen-secret-for-test', expectedVersion: '9007199254740993' })
  rotation.resolve({ ...state.metadata, version: '9007199254740994', fingerprint: 'fp-next' })
  await Promise.all([first, second])
  await flush()
  state.deferred.rotate = undefined
  await state.buttons.get('qwen-credential-rotate').click()
  await flush()
  assert.equal(state.fieldValues.get('qwen-credential-api-key'), '')
  assert.equal(JSON.stringify(state.messages).includes('qwen-secret-for-test'), false)

  state.fields.get('qwen-credential-api-key')?.('qwen-failed-secret')
  state.errors.rotate = new Error('版本冲突')
  await state.buttons.get('qwen-credential-submit').click()
  await flush()
  assert.equal(state.rotateCalls.length, 2)
  assert.equal(state.fieldValues.get('qwen-credential-api-key'), 'qwen-failed-secret')
  assert.equal(JSON.stringify(state.messages).includes('qwen-failed-secret'), false)
  state.errors.rotate = undefined
  state.metadata.version = '9007199254740995'
  await flush()
  await new Promise((resolve) => setTimeout(resolve, 50))
  await state.buttons.get('qwen-credential-submit').click()
  await flush()
  assert.equal(state.rotateCalls.length, 3)
  assert.equal(state.rotateCalls[2].expectedVersion, '9007199254740994')
})

test('状态写入按版本互斥，失败保留旧元数据并显性显示错误', async () => {
  const { root: rootNode } = mountPage()
  await flush()
  const before = textOf(rootNode)
  state.errors.status = new Error('乐观锁冲突')
  await state.buttons.get('qwen-credential-disable').click()
  await flush()
  assert.deepEqual(state.statusCalls, [{ status: 1, expectedVersion: '9007199254740993' }])
  assert.equal(textOf(rootNode).includes('fp-123456789'), true)
  assert.equal(textOf(rootNode).includes('9007199254740993'), true)
  assert.notEqual(textOf(rootNode), before)
  assert.equal(state.alerts.some((title) => title.includes('乐观锁冲突')), true)
  state.errors.status = undefined
  await state.buttons.get('qwen-credential-disable').click()
  await flush()
  assert.equal(state.statusCalls.length, 2)
  assert.deepEqual(state.statusCalls[1], { status: 1, expectedVersion: '9007199254740993' })
  assert.equal(state.messages.some(([type, message]) => type === 'success' && message === 'Qwen 凭据已停用'), true)
})

test('查询失败保留可见错误并可通过真实重试恢复', async () => {
  const { root: rootNode } = mountPage(undefined, (current) => { current.errors.get = new Error('凭据查询失败') })
  await flush()
  assert.equal(state.getCalls, 1)
  assert.equal(state.alerts.some((title) => title.includes('凭据查询失败')), true)
  state.errors.get = undefined
  await state.buttons.get('qwen-credential-retry').click()
  await flush()
  assert.equal(state.getCalls, 2)
  assert.equal(hasProp(rootNode, 'title', '凭据查询失败'), false)
  assert.equal(textOf(rootNode).includes('fp-123456789'), true)
})

test('凭据查询不要求独立操作权限且无更新权限时隐藏写入口', async () => {
  const { root: rootNode } = mountPage([])
  await flush()
  assert.equal(state.getCalls, 1)
  assert.equal(state.buttons.has('qwen-credential-rotate'), false)
  assert.equal(state.alerts.includes('无权查看 Qwen 凭据配置'), false)
  assert.equal(textOf(rootNode).includes('fp-123456789'), true)
})

test('无更新权限时只读展示元数据并隐藏写入口', async () => {
  mountPage([])
  await flush()
  assert.equal(state.getCalls, 1)
  assert.equal(state.buttons.has('qwen-credential-rotate'), false)
  assert.equal(state.buttons.has('qwen-credential-disable'), false)
})
