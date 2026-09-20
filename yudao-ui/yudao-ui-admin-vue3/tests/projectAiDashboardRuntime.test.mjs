import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFile } from 'node:fs/promises'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, reactive } from 'vue'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const drawerFile = path.join(root, 'src/views/project/ai/components/AiSourceDrawer.vue')
const vueExports = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name))
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const pageFile = path.join(root, 'src/views/project/ai/dashboard.vue')
const virtualIds = {
  vue: '@ai-dashboard-vue',
  api: '@ai-dashboard-api',
  permission: '@ai-dashboard-permission',
  businessError: '@ai-dashboard-business-error',
  icons: '@ai-dashboard-icons',
  drawer: '@ai-dashboard-drawer',
  state: '@ai-dashboard-state'
}
const pagePrefix = '\0ai-dashboard-page:'

const state = {
  permissions: new Set(),
  latestCalls: 0,
  refreshCalls: 0,
  runCalls: [],
  latestResult: undefined,
  refreshResult: undefined,
  runResult: undefined,
  latestError: undefined,
  refreshError: undefined,
  sourceRequests: [],
  sourceQueue: [],
  buttons: new Map(),
  buttonHandlers: [],
  paginationHandlers: undefined
}

const clone = (value) => structuredClone(value)

const compileSfc = async (file, replacements, id) => {
  let source = await readFile(file, 'utf8')
  for (const [from, to] of Object.entries(replacements)) source = source.replaceAll(`'${from}'`, `'${to}'`)
  const descriptor = compiler.parse(source, { filename: file }).descriptor
  const script = compiler.compileScript(descriptor, { id, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: file,
    id,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const compilePage = async () => compileSfc(pageFile, {
    '@/api/project/ai/dashboard': virtualIds.api,
    '@/config/axios/businessError.mjs': virtualIds.businessError,
    '@/utils/permission': virtualIds.permission,
    '@element-plus/icons-vue': virtualIds.icons,
    './components/AiSourceDrawer.vue': virtualIds.drawer,
    './dashboardState.mjs': virtualIds.state
}, pageFile)

const compileDrawer = async () => compileSfc(drawerFile, {
  '@/api/project/ai/dashboard': virtualIds.api,
  '@/config/axios/businessError.mjs': virtualIds.businessError
}, virtualIds.drawer)

const virtualPlugin = {
  name: 'ai-dashboard-runtime-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/ai/dashboard.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.permission)
      return `export const checkPermi = (permissions) => globalThis.__aiDashboard.permissions.has(permissions[0])`
    if (id === virtualIds.businessError)
      return `export const getBusinessErrorMessage = (error, action) => error?.message || action`
    if (id === virtualIds.icons) return `export const Loading = { name: 'Loading', render: () => null }`
    if (id === virtualIds.state) return await readFile(path.join(root, 'src/views/project/ai/dashboardState.mjs'), 'utf8')
    if (id === virtualIds.drawer) return compileDrawer()
    if (id === virtualIds.api)
      return `export const ProjectAiDashboardApi = {
        getLatest: async () => {
          const s = globalThis.__aiDashboard
          s.latestCalls += 1
          if (s.latestError) throw s.latestError
          return structuredClone(s.latestResult)
        },
        refresh: async () => {
          const s = globalThis.__aiDashboard
          s.refreshCalls += 1
          if (s.refreshError) throw s.refreshError
          return typeof s.refreshResult === 'function' ? await s.refreshResult() : structuredClone(s.refreshResult)
        },
        getRun: async (id) => {
          globalThis.__aiDashboard.runCalls.push(String(id))
          return typeof globalThis.__aiDashboard.runResult === 'function'
            ? await globalThis.__aiDashboard.runResult(id)
            : structuredClone(globalThis.__aiDashboard.runResult)
        },
        getSources: async (params) => {
          const s = globalThis.__aiDashboard
          s.sourceRequests.push(structuredClone(params))
          const request = s.sourceQueue.shift()
          if (!request) return { list: [], total: 0 }
          return request.promise
        }
      }`
    if (id.startsWith(pagePrefix)) return compilePage()
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) {
    element.props[key] = next
    if (key === 'data-test' && next) state.buttons.set(String(next), element.props.onClick)
    if (key === 'onClick' && element.props['data-test']) state.buttons.set(String(element.props['data-test']), next)
  },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) {
    const parent = element?.parent
    if (!parent?.children) return
    parent.children = parent.children.filter((child) => child !== element)
  },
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
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) state.buttons.set(String(key), context.attrs.onClick)
      if (context.attrs.onClick) state.buttonHandlers.push(context.attrs.onClick)
      return h('button', context.attrs, context.slots.default?.())
    }
  }
})
const DrawerStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) { return () => props.modelValue ? h('aside', context.slots.default?.()) : null }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  inheritAttrs: false,
  setup(props, context) {
    return () => h('div', { 'data-test': 'source-table' }, [
      props.data.map((row) => h('div', {}, row.label || row.sourceNo || row.projectName || '-')),
      context.slots.default?.()
    ])
  }
})
const TableColumnStub = defineComponent({ setup: () => () => null })
const PaginationStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      state.paginationHandlers = {
        currentPage: context.attrs['onUpdate:currentPage'],
        currentChange: context.attrs.onCurrentChange,
        pageSize: context.attrs['onUpdate:pageSize'],
        sizeChange: context.attrs.onSizeChange
      }
      return h('div', { 'data-test': 'source-pagination' })
    }
  }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, [context.attrs.title, context.slots.default?.()]) }
})
const EmptyStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, [context.attrs.description, context.slots.default?.()]) }
})

let server
let page
let drawer
let renderer
before(async () => {
  server = await createServer({
    root,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    server: { middlewareMode: true, hmr: false },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pagePrefix + pageFile)).default
  drawer = (await server.ssrLoadModule(virtualIds.drawer)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const reset = (permissions = ['project:ai:query', 'project:ai:analyze']) => {
  state.permissions = new Set(permissions)
  state.latestCalls = 0
  state.refreshCalls = 0
  state.runCalls = []
  state.latestResult = {
    runId: '100',
    status: 'success',
    generatedAt: '2026-08-24 09:00:00',
    scopeLabel: '当前数据权限范围',
    ruleVersions: { cost: 'v3' },
    sections: [{ key: 'project-summary', summary: '旧快照摘要', sourceCount: 1 }]
  }
  state.refreshResult = '101'
  state.runResult = { runId: '101', status: 'success' }
  state.latestError = undefined
  state.refreshError = undefined
  state.sourceRequests = []
  state.sourceQueue = []
  state.buttons = new Map()
  state.buttonHandlers = []
  state.paginationHandlers = undefined
  globalThis.__aiDashboard = state
}

const mountPage = (permissions, latestResult) => {
  reset(permissions)
  if (latestResult) state.latestResult = latestResult
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'ElTag', 'ElSkeleton', 'ElIcon']) app.component(name, GenericStub)
  app.component('ElDrawer', DrawerStub)
  app.component('ElTable', TableStub)
  app.component('ElTableColumn', TableColumnStub)
  app.component('ElPagination', PaginationStub)
  app.component('ElButton', ButtonStub)
  app.component('ElAlert', AlertStub)
  app.component('ElEmpty', EmptyStub)
  app.directive('loading', {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { root: rootNode, vm: app.mount(rootNode) }
}

const unmountPage = ({ vm }) => vm.$.scope.stop()

test('runtime renderer ignores null and detached fragment removal without DEBUG output', async () => {
  assert.doesNotThrow(() => hostOperations.remove(null))
  assert.doesNotThrow(() => hostOperations.remove({ parent: null }))
  assert.doesNotThrow(() => hostOperations.remove({ parent: {} }))
  assert.doesNotMatch(await readFile(path.join(root, 'tests/projectAiDashboardRuntime.test.mjs'), 'utf8'), /console\.(debug|log)\s*\(/i)
})

const mountDrawer = (initialProps, sourceQueue = []) => {
  reset()
  state.sourceQueue.push(...sourceQueue)
  const props = reactive({
    runId: 'run-a',
    sectionKey: 'cost-risk',
    sectionTitle: '成本风险',
    findingId: 'finding-a',
    ...initialProps,
    modelValue: false
  })
  const app = renderer.createApp(defineComponent({ setup: () => () => h(drawer, props) }))
  app.component('ElDrawer', DrawerStub)
  app.component('ElTable', TableStub)
  app.component('ElTableColumn', TableColumnStub)
  app.component('ElPagination', PaginationStub)
  app.component('ElButton', ButtonStub)
  app.component('ElAlert', AlertStub)
  app.component('ElEmpty', EmptyStub)
  app.directive('loading', {})
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  app.mount(rootNode)
  props.modelValue = true
  return { root: rootNode, props }
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const waitFor = async (predicate, timeout = 4000) => {
  const deadline = Date.now() + timeout
  while (!predicate()) {
    if (Date.now() >= deadline) return false
    await new Promise((resolve) => setTimeout(resolve, 25))
  }
  return true
}
const textOf = (node) => {
  if (!node) return ''
  if (node.type === '#text') return node.text
  return `${node.text || ''}${(node.children || []).map(textOf).join('')}`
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
const resolved = (value) => ({ promise: Promise.resolve(value) })

test('dashboard query does not require an independent operation permission', async () => {
  const mounted = mountPage([])
  await flush()
  assert.equal(state.latestCalls, 1)
  assert.doesNotMatch(textOf(mounted.root), /无权查看 AI辅助分析/)
})

test('AI analyze permission controls refresh while query remains available', async () => {
  const mounted = mountPage(['project:ai:query'])
  await flush()
  assert.equal(state.latestCalls, 1)
  assert.equal(state.buttons.has('ai-dashboard-refresh'), false)
  unmountPage(mounted)

  mountPage(['project:ai:analyze'])
  await flush()
  assert.equal(state.latestCalls, 1)
  assert.equal(state.buttons.has('ai-dashboard-refresh'), true)
})

test('refresh is single-flight on double click and keeps the old snapshot after failure', async () => {
  const mounted = mountPage()
  await flush()
  assert.match(textOf(mounted.root), /旧快照摘要/)

  let rejectRefresh
  state.refreshResult = () => new Promise((_resolve, reject) => { rejectRefresh = reject })
  const button = state.buttons.get('ai-dashboard-refresh')
  const first = button()
  const second = button()
  assert.equal(state.refreshCalls, 1)
  rejectRefresh(new Error('刷新失败'))
  await first
  await second
  await flush()
  assert.match(textOf(mounted.root), /旧快照摘要/)
  assert.match(textOf(mounted.root), /刷新失败/)
})

test('running refresh starts a real follow-up poll', async () => {
  const mounted = mountPage()
  await flush()
  let runCalls = 0
  state.refreshResult = 'run-start'
  state.runResult = () => {
    runCalls += 1
    return { runId: 'run-start', status: 'running' }
  }

  const refresh = state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => runCalls === 2), true)
  unmountPage(mounted)
  await refresh
  await flush()

  assert.equal(runCalls, 2)
  assert.match(textOf(mounted.root), /分析正在运行/)
})

test('terminal success stops the real follow-up poll', async () => {
  const mounted = mountPage()
  await flush()
  let runCalls = 0
  state.refreshResult = 'run-success'
  state.runResult = () => {
    runCalls += 1
    return runCalls === 1
      ? { runId: 'run-success', status: 'running' }
      : {
          runId: 'run-success',
          status: 'success',
          sections: [{ key: 'project-summary', summary: '成功终态', sourceCount: 1 }]
        }
  }

  await state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => runCalls === 2), true)
  await flush()
  await new Promise((resolve) => setTimeout(resolve, 1100))
  await flush()

  assert.equal(runCalls, 2)
  assert.match(textOf(mounted.root), /成功终态/)
})

test('failed polling retains the old snapshot and unmount stops later polls', async () => {
  const failed = mountPage()
  await flush()
  let failedCalls = 0
  state.refreshResult = 'run-failed'
  state.runResult = () => {
    failedCalls += 1
    if (failedCalls === 1) return { runId: 'run-failed', status: 'running' }
    return Promise.reject(new Error('运行失败'))
  }

  await state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => failedCalls === 2), true)
  await flush()
  assert.equal(failedCalls, 2)
  assert.match(textOf(failed.root), /旧快照摘要/)
  assert.match(textOf(failed.root), /运行失败/)
  unmountPage(failed)

  const unmounted = mountPage()
  await flush()
  let unmountedCalls = 0
  state.refreshResult = 'run-unmounted'
  state.runResult = () => {
    unmountedCalls += 1
    return { runId: 'run-unmounted', status: 'running' }
  }
  const unmountedRefresh = state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => unmountedCalls === 2), true)
  unmountPage(unmounted)
  await unmountedRefresh
  await new Promise((resolve) => setTimeout(resolve, 600))
  assert.equal(unmountedCalls, 2)
})

test('refresh polls a running run to a terminal snapshot', async () => {
  const mounted = mountPage()
  await flush()
  let runPolls = 0
  state.refreshResult = 'run-poll'
  state.runResult = () => {
    runPolls += 1
    return runPolls === 1
      ? { runId: 'run-poll', status: 'running' }
      : {
          runId: 'run-poll',
          status: 'success',
          generatedAt: '2026-08-24 10:00:00',
          sections: [{ key: 'project-summary', summary: '轮询完成快照', sourceCount: 1 }]
        }
  }

  const refresh = state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => runPolls === 1), true)
  await flush()
  assert.match(textOf(mounted.root), /分析正在运行/)
  await refresh
  await flush()

  assert.equal(runPolls, 2)
  assert.match(textOf(mounted.root), /轮询完成快照/)
})

test('a late failure from an old run cannot replace a newer refresh result', async () => {
  const mounted = mountPage()
  await flush()
  const oldPoll = deferred()
  let oldRunCalls = 0
  state.refreshResult = 'run-old'
  state.runResult = (id) => {
    if (id === 'run-old') {
      oldRunCalls += 1
      return oldRunCalls === 1 ? { runId: id, status: 'running' } : oldPoll.promise
    }
    return {
      runId: 'run-new',
      status: 'success',
      sections: [{ key: 'project-summary', summary: '新刷新快照', sourceCount: 1 }]
    }
  }

  const oldRefresh = state.buttons.get('ai-dashboard-refresh')()
  await new Promise((resolve) => setTimeout(resolve, 1100))
  assert.equal(oldRunCalls, 2)

  state.refreshResult = 'run-new'
  const newRefresh = state.buttons.get('ai-dashboard-refresh')()
  await flush()
  oldPoll.reject(new Error('旧运行迟到失败'))
  await Promise.all([oldRefresh, newRefresh])
  await flush()

  assert.match(textOf(mounted.root), /新刷新快照/)
  assert.doesNotMatch(textOf(mounted.root), /旧运行迟到失败/)
})

test('unmount cancels a scheduled running-run poll', async () => {
  const mounted = mountPage()
  await flush()
  state.refreshResult = 'run-unmounted'
  state.runResult = () => ({ runId: 'run-unmounted', status: 'running' })

  const refresh = state.buttons.get('ai-dashboard-refresh')()
  assert.equal(await waitFor(() => state.runCalls.length === 2), true)
  unmountPage(mounted)
  await refresh
  await new Promise((resolve) => setTimeout(resolve, 600))

  assert.deepEqual(state.runCalls, ['run-unmounted', 'run-unmounted'])
})

test('dashboard renders the backend failure reason without inventing a model prompt', async () => {
  const mounted = mountPage(undefined, {
    runId: 'failed-1',
    status: 'failed',
    errorMessage: '指标查询失败，请稍后重试',
    sections: [{ key: 'project-summary', status: 'failed', sourceCount: 0 }]
  })
  await flush()
  assert.match(textOf(mounted.root), /指标查询失败，请稍后重试/)
  assert.doesNotMatch(textOf(mounted.root), /Qwen|凭据|prompt/)
})

test('source operations are attached to a finding and carry the complete source page identity', async () => {
  const mounted = mountPage(['project:ai:query', 'project:ai:analyze'], {
    runId: '9007199254740993',
    status: 'success',
    sections: [{
      key: 'cost-risk',
      title: '成本风险提醒',
      findings: [{ id: '9007199254740993', title: '高风险项目', sourceCount: 1 }],
      sourceCount: 1
    }]
  })
  await flush()
  await flush()
  const findingSource = state.buttons.get('ai-dashboard-source-cost-risk-9007199254740993')
  assert.equal(typeof findingSource, 'function')

  state.sourceQueue.push(resolved({ list: [{ id: 'source-1', label: '项目来源' }], total: 1 }))
  findingSource()
  await flush()
  assert.deepEqual(state.sourceRequests, [{
    runId: '9007199254740993',
    sectionKey: 'cost-risk',
    findingId: '9007199254740993',
    pageNo: 1,
    pageSize: 10
  }])
  assert.match(textOf(mounted.root), /项目来源/)
})

test('source drawer ignores a late success from run A after run B is current', async () => {
  const requestA = deferred()
  const requestB = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [requestA, requestB])
  await flush()
  mounted.props.runId = 'run-b'
  mounted.props.sectionKey = 'inventory-warning'
  await flush()
  assert.deepEqual(state.sourceRequests.map((request) => [request.runId, request.sectionKey]), [
    ['run-a', 'cost-risk'],
    ['run-b', 'inventory-warning']
  ])
  requestB.resolve({ list: [{ id: 'b', label: '来源 B' }], total: 1 })
  await flush()
  requestA.resolve({ list: [{ id: 'a', label: '来源 A' }], total: 1 })
  await flush()
  assert.match(textOf(mounted.root), /来源 B/)
  assert.doesNotMatch(textOf(mounted.root), /来源 A/)
})

test('source drawer ignores a late failure, retains old sources, and retries current failure', async () => {
  const requestA = deferred()
  const requestB = deferred()
  const requestC = deferred()
  const retry = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [requestA, requestB, requestC, retry])
  await flush()
  mounted.props.runId = 'run-b'
  mounted.props.sectionKey = 'expense-anomaly'
  await flush()
  requestB.resolve({ list: [{ id: 'b', label: '来源 B' }], total: 1 })
  await flush()
  requestA.reject(new Error('来源 A 迟到失败'))
  await flush()
  assert.match(textOf(mounted.root), /来源 B/)
  assert.doesNotMatch(textOf(mounted.root), /来源 A 迟到失败/)
  mounted.props.runId = 'run-c'
  mounted.props.sectionKey = 'expense-anomaly'
  await flush()
  requestC.reject(new Error('来源 C 加载失败'))
  await flush()
  assert.match(textOf(mounted.root), /来源 B/)
  assert.match(textOf(mounted.root), /来源 C 加载失败/)
  const retryHandler = state.buttonHandlers.at(-1)
  assert.equal(typeof retryHandler, 'function')
  retryHandler()
  await flush()
  retry.resolve({ list: [{ id: 'new', label: '重试来源' }], total: 1 })
  await flush()
  assert.match(textOf(mounted.root), /重试来源/)
  assert.doesNotMatch(textOf(mounted.root), /来源 C 加载失败/)
})

test('source drawer requests the selected page and renders its response', async () => {
  const pageOne = deferred()
  const pageTwo = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [pageOne, pageTwo])
  await flush()
  pageOne.resolve({ list: [{ id: 'page-1', label: '第一页来源' }], total: 21 })
  await flush()
  assert.equal(typeof state.paginationHandlers?.currentPage, 'function')
  state.paginationHandlers.currentPage(2)
  state.paginationHandlers.currentChange(2)
  await flush()
  assert.equal(state.sourceRequests.at(-1).pageNo, 2)
  pageTwo.resolve({ list: [{ id: 'page-2', label: '第二页来源' }], total: 21 })
  await flush()
  assert.match(textOf(mounted.root), /第二页来源/)
})

test('source drawer reloads the current source when closed and reopened', async () => {
  const first = deferred()
  const reopened = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [first, reopened])
  await flush()
  first.resolve({ list: [{ id: 'first', label: '首次来源' }], total: 1 })
  await flush()
  mounted.props.modelValue = false
  await flush()
  mounted.props.modelValue = true
  await flush()
  assert.equal(state.sourceRequests.length, 2)
  assert.deepEqual(state.sourceRequests.at(-1), {
    runId: 'run-a',
    sectionKey: 'cost-risk',
    findingId: 'finding-a',
    pageNo: 1,
    pageSize: 10
  })
  reopened.resolve({ list: [{ id: 'reopened', label: '重新打开来源' }], total: 1 })
  await flush()
  assert.match(textOf(mounted.root), /重新打开来源/)
})

test('source drawer isolates a rapid run, section, and page sequence', async () => {
  const runA = deferred()
  const runB = deferred()
  const sectionB = deferred()
  const pageTwo = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [runA, runB, sectionB, pageTwo])
  await flush()
  mounted.props.runId = 'run-b'
  await flush()
  mounted.props.sectionKey = 'inventory-warning'
  await flush()
  sectionB.resolve({ list: [{ id: 'section', label: '库存第一页' }], total: 21 })
  await flush()
  state.paginationHandlers.currentPage(2)
  state.paginationHandlers.currentChange(2)
  await flush()
  assert.deepEqual(state.sourceRequests.map((request) => [request.runId, request.sectionKey, request.pageNo]), [
    ['run-a', 'cost-risk', 1],
    ['run-b', 'cost-risk', 1],
    ['run-b', 'inventory-warning', 1],
    ['run-b', 'inventory-warning', 2]
  ])
  pageTwo.resolve({ list: [{ id: 'page-two', label: '库存第二页' }], total: 21 })
  await flush()
  runB.resolve({ list: [{ id: 'late-run', label: '迟到运行结果' }], total: 21 })
  runA.resolve({ list: [{ id: 'late-a', label: '迟到 A 结果' }], total: 21 })
  await flush()
  assert.match(textOf(mounted.root), /库存第二页/)
  assert.doesNotMatch(textOf(mounted.root), /迟到运行结果|迟到 A 结果/)
})

test('source drawer keeps page two after page one succeeds late', async () => {
  const pageOne = deferred()
  const pageTwo = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [
    resolved({ list: [{ id: 'old', label: '旧第一页' }], total: 21 }),
    pageOne,
    pageTwo
  ])
  await flush()
  mounted.props.runId = 'run-b'
  await flush()
  state.paginationHandlers.currentPage(2)
  state.paginationHandlers.currentChange(2)
  await flush()
  pageTwo.resolve({ list: [{ id: 'page-two', label: '新第二页' }], total: 21 })
  await flush()
  pageOne.resolve({ list: [{ id: 'late-page-one', label: '迟到第一页' }], total: 21 })
  await flush()
  assert.match(textOf(mounted.root), /新第二页/)
  assert.doesNotMatch(textOf(mounted.root), /迟到第一页/)
})

test('source drawer keeps page two after page one fails late', async () => {
  const pageOne = deferred()
  const pageTwo = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [
    resolved({ list: [{ id: 'old', label: '旧第一页' }], total: 21 }),
    pageOne,
    pageTwo
  ])
  await flush()
  mounted.props.runId = 'run-b'
  await flush()
  state.paginationHandlers.currentPage(2)
  state.paginationHandlers.currentChange(2)
  await flush()
  pageTwo.resolve({ list: [{ id: 'page-two', label: '新第二页' }], total: 21 })
  await flush()
  pageOne.reject(new Error('第一页迟到失败'))
  await flush()
  assert.match(textOf(mounted.root), /新第二页/)
  assert.doesNotMatch(textOf(mounted.root), /第一页迟到失败/)
})

test('source drawer handles first, last, and backend-rejected invalid pages', async () => {
  const lastPage = deferred()
  const invalidPage = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [
    resolved({ list: [{ id: 'first', label: '首页来源' }], total: 21 }),
    lastPage,
    invalidPage
  ])
  await flush()
  assert.equal(state.sourceRequests[0].pageNo, 1)
  state.paginationHandlers.currentPage(3)
  state.paginationHandlers.currentChange(3)
  await flush()
  assert.equal(state.sourceRequests.at(-1).pageNo, 3)
  lastPage.resolve({ list: [{ id: 'last', label: '末页来源' }], total: 21 })
  await flush()
  state.paginationHandlers.currentPage(0)
  state.paginationHandlers.currentChange(0)
  await flush()
  assert.equal(state.sourceRequests.at(-1).pageNo, 0)
  invalidPage.reject(new Error('页码非法'))
  await flush()
  assert.match(textOf(mounted.root), /末页来源/)
  assert.match(textOf(mounted.root), /页码非法/)
})

test('source drawer resets to page one when page size changes', async () => {
  const pageTwo = deferred()
  const resized = deferred()
  const mounted = mountDrawer({ runId: 'run-a', sectionKey: 'cost-risk', sectionTitle: '成本风险' }, [
    resolved({ list: [{ id: 'first', label: '第一页' }], total: 21 }),
    pageTwo,
    resized
  ])
  await flush()
  state.paginationHandlers.currentPage(2)
  state.paginationHandlers.currentChange(2)
  await flush()
  assert.equal(state.sourceRequests.at(-1).pageNo, 2)
  pageTwo.resolve({ list: [{ id: 'second', label: '第二页' }], total: 21 })
  await flush()
  state.paginationHandlers.pageSize(20)
  state.paginationHandlers.sizeChange(20)
  await flush()
  assert.deepEqual(state.sourceRequests.at(-1), {
    runId: 'run-a',
    sectionKey: 'cost-risk',
    findingId: 'finding-a',
    pageNo: 1,
    pageSize: 20
  })
  resized.resolve({ list: [{ id: 'resized', label: '调整页大小后' }], total: 21 })
  await flush()
  assert.match(textOf(mounted.root), /调整页大小后/)
})
