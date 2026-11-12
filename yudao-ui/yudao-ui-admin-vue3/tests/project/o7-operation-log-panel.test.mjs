import assert from 'node:assert/strict'
import test from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { after, before } from 'node:test'
import { createRequire } from 'node:module'
import { readFileSync } from 'node:fs'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, reactive } from 'vue'

import {
  createOperationLogPanelController,
  createOperationLogPanelState
} from '../../src/views/project/shared/operationLogPanel.mjs'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
let server
let operationLogApi
let operationLogPanel
let renderer
const axiosVirtualId = '\0pc-operation-log-axios'
const panelPrefix = '\0pc-operation-log-panel:'
const panelVirtualIds = {
  vue: '@pc-operation-log-vue',
  api: '@pc-operation-log-api',
  permission: '@pc-operation-log-permission'
}
const panelFile = path.join(appRoot, 'src/views/project/shared/ProjectOperationLogPanel.vue')
const panelId = panelPrefix + panelFile

const operationLogAxiosPlugin = {
  name: 'pc-operation-log-axios-test-double',
  enforce: 'pre',
  resolveId(id, importer) {
    const normalizedId = id.replaceAll('\\', '/')
    if (id === '@/config/axios' || normalizedId.endsWith('/src/config/axios') || normalizedId.endsWith('/src/config/axios/index.ts')) {
      return axiosVirtualId
    }
    if (id === panelId || id === panelFile) return panelId
    if (id === './operationLogPanel.mjs' && importer?.startsWith(panelPrefix)) {
      return path.join(path.dirname(panelFile), 'operationLogPanel.mjs')
    }
    if (id === './businessDisplay' && importer?.startsWith(panelPrefix)) {
      return path.join(path.dirname(panelFile), 'businessDisplay.ts')
    }
    if (Object.values(panelVirtualIds).includes(id)) return id
    if (id === '@/api/project/operationLog') return panelVirtualIds.api
    if (id.includes('utils/permission')) return panelVirtualIds.permission
    return undefined
  },
  load(id) {
    if (id === axiosVirtualId) return 'export default globalThis.__operationLogRequest'
    if (id === panelVirtualIds.vue) return vueBridgeSource
    if (id === panelVirtualIds.api) {
      return `export const ProjectOperationLogApi = {
        getPage: (params) => globalThis.__operationLogPanelApi.getPage(params),
        getProjectPage: (params) => globalThis.__operationLogPanelApi.getProjectPage(params),
        getContractPage: (params) => globalThis.__operationLogPanelApi.getContractPage(params)
      }`
    }
    if (id === panelVirtualIds.permission) {
      return `export const checkPermi = () => globalThis.__operationLogCanQuery`
    }
    if (id === panelId) {
      let source = require('node:fs').readFileSync(panelFile, 'utf8')
      source = source.replace(
        '<script lang="ts" setup>',
        `<script lang="ts" setup>\nimport { reactive, toRefs, computed, watch } from '${panelVirtualIds.vue}'`
      )
      source = source.replaceAll("'@/api/project/operationLog'", `'${panelVirtualIds.api}'`)
        .replaceAll("'@/utils/permission'", `'${panelVirtualIds.permission}'`)
      const descriptor = compiler.parse(source, { filename: panelFile }).descriptor
      const scriptResult = compiler.compileScript(descriptor, { id: panelFile })
      let script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
      const template = compiler.compileTemplate({
        source: descriptor.template.content,
        filename: panelFile,
        id: panelFile,
        compilerOptions: { bindingMetadata: scriptResult.bindings }
      })
      if (template.errors.length) throw template.errors[0]
      return ts.transpileModule(
        `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
        { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
      ).outputText.replaceAll("'vue'", `'${panelVirtualIds.vue}'`).replaceAll('"vue"', `"${panelVirtualIds.vue}"`)
    }
    return undefined
  }
}

globalThis.__operationLogRequest = {
  defaults: { adapter: async () => ({ data: { list: [], total: 0 } }) },
  get(config) {
    return this.defaults.adapter(config).then((response) => response.data)
  }
}

before(async () => {
  server = await createServer({
    configFile: false,
    envFile: false,
    root: appRoot,
    resolve: { alias: { '@': path.join(appRoot, 'src') } },
    appType: 'custom',
    mode: 'test',
    plugins: [operationLogAxiosPlugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  operationLogApi = (await server.ssrLoadModule('/src/api/project/operationLog/index.ts')).ProjectOperationLogApi
  operationLogPanel = (await server.ssrLoadModule(panelId)).default
  renderer = createRenderer(hostOperations)
})

after(async () => {
  await server?.close()
})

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
  props: { title: String, data: Array },
  setup(props, context) {
    return () => h('div', context.attrs, [
      props.title,
      ...(props.data || []).map((row) => h('span', JSON.stringify(row))),
      context.slots.default?.()
    ])
  }
})

const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) {
    return () => h('button', { ...context.attrs, disabled: props.disabled, onClick: context.attrs.onClick }, context.slots.default?.())
  }
})

const ColumnStub = defineComponent({ setup() { return () => null } })

const collectText = (node) => {
  const text = []
  const walk = (current) => {
    if (current.text) text.push(current.text)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return text.join(' ')
}

const findNodes = (node, predicate) => {
  const matches = []
  const walk = (current) => {
    if (predicate(current)) matches.push(current)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return matches
}

const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, reject, resolve }
}

const context = {
  projectId: 10,
  objectCode: 'project_product_outbound',
  bizId: 20
}

test('operation log object request and SFC scope types accept a company requisition without a project', () => {
  const apiFile = path.join(appRoot, 'src/api/project/operationLog/index.ts')
  const apiSource = ts.createSourceFile(apiFile, readFileSync(apiFile, 'utf8'), ts.ScriptTarget.Latest, true)
  const panelScript = compiler.parse(readFileSync(panelFile, 'utf8')).descriptor.scriptSetup.content
  const panelSource = ts.createSourceFile(panelFile + '.ts', panelScript, ts.ScriptTarget.Latest, true)
  const declarations = apiSource.statements.filter((node) => ts.isInterfaceDeclaration(node) || ts.isTypeAliasDeclaration(node))
    .map((node) => node.getText(apiSource))
  const scope = panelSource.statements.find((node) => ts.isTypeAliasDeclaration(node) && node.name.text === 'OperationLogScope')
  assert.ok(scope)
  const fixturePath = path.join(appRoot, 'operation-log-company-contract.test.ts')
  const fixture = [
    ...declarations,
    scope.getText(panelSource),
    `const companyRequest: ProjectOperationLogObjectPageReqVO = { pageNo: 1, pageSize: 20, objectCode: 'project_material_requisition', bizId: '9007199254740995' }`,
    `const companyScope: OperationLogScope = { type: 'object', objectCode: 'project_material_requisition', bizId: '9007199254740995' }`,
    `const projectScope: OperationLogScope = { type: 'project', projectId: 10 }`,
    `const contractScope: OperationLogScope = { type: 'contract', contractId: 30 }`,
    `// @ts-expect-error Project-wide logs still require a project.`,
    `const invalidProjectRequest: ProjectOperationLogProjectPageReqVO = { pageNo: 1, pageSize: 20 }`,
    `// @ts-expect-error Project scope still requires a project.`,
    `const invalidProjectScope: OperationLogScope = { type: 'project' }`,
    `// @ts-expect-error Contract scope still requires a contract.`,
    `const invalidContractScope: OperationLogScope = { type: 'contract' }`
  ].join('\n')
  const options = { noEmit: true, strict: true, skipLibCheck: true, types: [], target: ts.ScriptTarget.ESNext }
  const host = ts.createCompilerHost(options)
  const getSourceFile = host.getSourceFile.bind(host)
  host.getSourceFile = (fileName, languageVersion, ...args) => path.resolve(fileName) === fixturePath
    ? ts.createSourceFile(fileName, fixture, languageVersion, true)
    : getSourceFile(fileName, languageVersion, ...args)
  const program = ts.createProgram([fixturePath], options, host)
  const diagnostics = ts.getPreEmitDiagnostics(program)
  assert.equal(diagnostics.length, 0, ts.formatDiagnosticsWithColorAndContext(diagnostics, {
    getCanonicalFileName: (file) => file,
    getCurrentDirectory: () => appRoot,
    getNewLine: () => '\n'
  }))
})

test('operation log API selects the object, project, and contract endpoints', async () => {
  const requests = []
  const requestModule = globalThis.__operationLogRequest
  const originalAdapter = requestModule.defaults.adapter
  requestModule.defaults.adapter = async (config) => {
    requests.push({ url: config.url, params: config.params })
    return { config, data: { list: [], total: 0 }, status: 200, statusText: 'OK', headers: {} }
  }

  try {
    await operationLogApi.getPage({ ...context, pageNo: 1, pageSize: 20 })
    await operationLogApi.getProjectPage({ projectId: 10, pageNo: 2, pageSize: 30 })
    await operationLogApi.getContractPage({ contractId: 30, pageNo: 3, pageSize: 40 })
  } finally {
    requestModule.defaults.adapter = originalAdapter
  }

  assert.deepEqual(requests, [
    { url: '/project/operation-log/page', params: { ...context, pageNo: 1, pageSize: 20 } },
    { url: '/project/operation-log/project-page', params: { projectId: 10, pageNo: 2, pageSize: 30 } },
    { url: '/project/operation-log/contract-page', params: { contractId: 30, pageNo: 3, pageSize: 40 } }
  ])
})

test('operation log API preserves high Long IDs as strings', async () => {
  const requests = []
  const requestModule = globalThis.__operationLogRequest
  const originalAdapter = requestModule.defaults.adapter
  requestModule.defaults.adapter = async (config) => {
    requests.push(config.params)
    return { config, data: { list: [], total: 0 }, status: 200, statusText: 'OK', headers: {} }
  }

  try {
    await operationLogApi.getPage({
      pageNo: 1,
      pageSize: 20,
      projectId: '9007199254740993',
      objectCode: 'project_product_outbound',
      bizId: '9007199254740995'
    })
  } finally {
    requestModule.defaults.adapter = originalAdapter
  }

  assert.deepEqual(requests, [{
    pageNo: 1,
    pageSize: 20,
    projectId: '9007199254740993',
    objectCode: 'project_product_outbound',
    bizId: '9007199254740995'
  }])
})

test('operation log controller dispatches each explicit scope to its API contract', async () => {
  const calls = []
  const state = createOperationLogPanelState()
  const controller = createOperationLogPanelController({
    state,
    getPage: async (params) => { calls.push(['object', params]); return { list: [], total: 0 } },
    getProjectPage: async (params) => { calls.push(['project', params]); return { list: [], total: 0 } },
    getContractPage: async (params) => { calls.push(['contract', params]); return { list: [], total: 0 } }
  })

  await controller.load({ type: 'object', ...context })
  await controller.load({ type: 'project', projectId: 10 })
  await controller.load({ type: 'contract', contractId: 30 })

  assert.deepEqual(calls, [
    ['object', { ...context, pageNo: 1, pageSize: 20 }],
    ['project', { projectId: 10, pageNo: 1, pageSize: 20 }],
    ['contract', { contractId: 30, pageNo: 1, pageSize: 20 }]
  ])
})

test('operation log controller sends the selected page and page size to the API', async () => {
  const calls = []
  const state = createOperationLogPanelState()
  state.pageNo = 3
  state.pageSize = 50
  const controller = createOperationLogPanelController({
    state,
    getPage: async (params) => {
      calls.push(params)
      return { list: [{ id: 1 }], total: 51 }
    }
  })

  await controller.load(context)

  assert.deepEqual(calls, [{ ...context, pageNo: 3, pageSize: 50 }])
  assert.deepEqual(state.logs, [{ id: 1 }])
  assert.equal(state.total, 51)
})

test('a later operation log request wins over an older response', async () => {
  const first = deferred()
  const second = deferred()
  const state = createOperationLogPanelState()
  const getPage = ({ bizId }) => bizId === 20 ? first.promise : second.promise
  const controller = createOperationLogPanelController({ state, getPage })

  const oldRequest = controller.load({ type: 'object', ...context })
  const newRequest = controller.load({ type: 'object', ...context, bizId: 21 })
  second.resolve({ list: [{ id: 2 }], total: 1 })
  await newRequest
  first.resolve({ list: [{ id: 1 }], total: 1 })
  await oldRequest

  assert.deepEqual(state.logs, [{ id: 2 }])
  assert.equal(state.loading, false)
})

test('operation log failure remains visible and a retry can recover', async () => {
  let attempts = 0
  const state = createOperationLogPanelState()
  const controller = createOperationLogPanelController({
    state,
    getPage: async () => {
      attempts += 1
      if (attempts === 1) throw new Error('offline')
      return { list: [{ id: 3 }], total: 1 }
    }
  })

  await controller.load({ type: 'object', ...context })
  assert.equal(state.errorMessage, '操作日志加载失败，请重试')
  assert.deepEqual(state.logs, [])

  await controller.load({ type: 'object', ...context })
  assert.equal(state.errorMessage, '')
  assert.deepEqual(state.logs, [{ id: 3 }])
})

test('operation log refresh failure keeps the last successful timeline', async () => {
  let attempts = 0
  const state = createOperationLogPanelState()
  const controller = createOperationLogPanelController({
    state,
    getPage: async () => {
      attempts += 1
      if (attempts === 2) throw new Error('refresh offline')
      return { list: [{ id: 11 }], total: 1 }
    }
  })

  await controller.load({ type: 'object', ...context })
  await controller.load({ type: 'object', ...context })

  assert.deepEqual(state.logs, [{ id: 11 }])
  assert.equal(state.total, 1)
  assert.equal(state.errorMessage, '操作日志加载失败，请重试')
  assert.equal(state.loading, false)
})

test('operation log SFC keeps old rows on refresh failure and exposes retry', async () => {
  const first = deferred()
  const second = deferred()
  let calls = 0
  globalThis.__operationLogCanQuery = true
  globalThis.__operationLogPanelApi = {
    getPage: async () => { throw new Error('not used') },
    getProjectPage: async (params) => {
      assert.deepEqual(params, { projectId: 10, pageNo: 1, pageSize: 20 })
      calls += 1
      return calls === 1 ? first.promise : second.promise
    },
    getContractPage: async () => { throw new Error('not used') }
  }
  const root = { type: 'root', props: {}, children: [], parent: null }
  const app = renderer.createApp(operationLogPanel, { scope: { type: 'project', projectId: 10 } })
  for (const name of ['ElAlert', 'ElTable', 'ElSkeleton', 'ElEmpty', 'Pagination', 'Icon']) app.component(name, GenericStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.directive('loading', {})
  app.mount(root)

  first.resolve({ list: [{ id: 1, actionName: '原有操作记录' }], total: 1 })
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
  assert.equal(calls, 1)
  const retryButton = findNodes(root, (node) => node.type === 'button' && collectText(node).includes('刷新'))[0]
  assert.ok(retryButton)
  retryButton.props.onClick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
  assert.equal(calls, 2)
  second.reject(new Error('refresh offline'))
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))

  assert.equal(calls, 2)
  assert.match(collectText(root), /操作日志加载失败，请重试/)
  assert.match(collectText(root), /原有操作记录/)
  assert.equal(findNodes(root, (node) => node.type === 'button').length, 2)
})

test('operation log SFC reloads when the same scope object changes identity', async () => {
  const oldObjectRequest = deferred()
  const newObjectRequest = deferred()
  const contractRequest = deferred()
  const scope = reactive({
    type: 'object',
    projectId: 10,
    objectCode: 'project_product_outbound',
    bizId: 20
  })
  const requests = []
  globalThis.__operationLogCanQuery = true
  globalThis.__operationLogPanelApi = {
    getPage: async (params) => {
      requests.push(['object', params])
      return params.bizId === 20 ? oldObjectRequest.promise : newObjectRequest.promise
    },
    getProjectPage: async () => { throw new Error('not used') },
    getContractPage: async (params) => {
      requests.push(['contract', params])
      return contractRequest.promise
    }
  }
  const Wrapper = defineComponent({
    setup() {
      return () => h(operationLogPanel, { scope })
    }
  })
  const root = { type: 'root', props: {}, children: [], parent: null }
  const app = renderer.createApp(Wrapper)
  for (const name of ['ElAlert', 'ElTable', 'ElSkeleton', 'ElEmpty', 'Pagination', 'Icon']) app.component(name, GenericStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.directive('loading', {})
  app.mount(root)

  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  assert.deepEqual(requests, [['object', { projectId: 10, objectCode: 'project_product_outbound', bizId: 20, pageNo: 1, pageSize: 20 }]])

  scope.bizId = 21
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  assert.deepEqual(requests, [
    ['object', { projectId: 10, objectCode: 'project_product_outbound', bizId: 20, pageNo: 1, pageSize: 20 }],
    ['object', { projectId: 10, objectCode: 'project_product_outbound', bizId: 21, pageNo: 1, pageSize: 20 }]
  ])

  newObjectRequest.resolve({ list: [{ id: 21, actionName: '新对象操作记录' }], total: 1 })
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  oldObjectRequest.resolve({ list: [{ id: 20, actionName: '旧对象操作记录' }], total: 1 })
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  assert.match(collectText(root), /新对象操作记录/)
  assert.doesNotMatch(collectText(root), /旧对象操作记录/)

  scope.type = 'contract'
  delete scope.projectId
  delete scope.objectCode
  delete scope.bizId
  scope.contractId = 30
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  assert.deepEqual(requests.at(-1), ['contract', { contractId: 30, pageNo: 1, pageSize: 20 }])
  contractRequest.resolve({ list: [{ id: 30, actionName: '合同操作记录' }], total: 1 })
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  assert.match(collectText(root), /合同操作记录/)
})

for (const { name, objectCode, actionName } of [
  { name: 'company requisition', objectCode: 'project_material_requisition', actionName: '公司领料提交' },
  { name: 'plan approval', objectCode: 'project_plan_approval', actionName: '计划审批提交' }
]) {
  test(`operation log SFC sends a ${name} to the real object API without a project`, async () => {
    const requests = []
    const requestModule = globalThis.__operationLogRequest
    const originalAdapter = requestModule.defaults.adapter
    requestModule.defaults.adapter = async (config) => {
      requests.push({ url: config.url, params: config.params })
      return { data: { list: [{ id: '9007199254740997', projectId: null, actionName }], total: 1 } }
    }
    globalThis.__operationLogPanelApi = operationLogApi
    const root = { type: 'root', props: {}, children: [], parent: null }
    const app = renderer.createApp(operationLogPanel, {
      scope: { type: 'object', objectCode, bizId: '9007199254740995' }
    })
    for (const name of ['ElAlert', 'ElTable', 'ElSkeleton', 'ElEmpty', 'Pagination', 'Icon']) app.component(name, GenericStub)
    app.component('ElTableColumn', ColumnStub)
    app.component('ElButton', ButtonStub)
    app.directive('loading', {})
    try {
      app.mount(root)
      await new Promise((resolve) => setTimeout(resolve, 0))
      await nextTick()
      assert.deepEqual(requests, [{
        url: '/project/operation-log/page',
        params: { objectCode, bizId: '9007199254740995', pageNo: 1, pageSize: 20 }
      }])
      assert.equal(Object.hasOwn(requests[0].params, 'projectId'), false)
      assert.ok(collectText(root).includes(actionName))
      assert.doesNotMatch(collectText(root), /等待业务对象/)
    } finally {
      app.unmount()
      requestModule.defaults.adapter = originalAdapter
    }
  })
}

test('operation log SFC preserves high Long IDs in the object scope request', async () => {
  const projectId = '9007199254740993'
  const bizId = '9007199254740995'
  const requests = []
  globalThis.__operationLogCanQuery = true
  globalThis.__operationLogPanelApi = {
    getPage: async (params) => {
      requests.push(params)
      return { list: [], total: 0 }
    },
    getProjectPage: async () => ({ list: [], total: 0 }),
    getContractPage: async () => ({ list: [], total: 0 })
  }
  const root = { type: 'root', props: {}, children: [], parent: null }
  const app = renderer.createApp(operationLogPanel, {
    scope: { type: 'object', projectId, objectCode: 'project_product_outbound', bizId }
  })
  for (const name of ['ElAlert', 'ElTable', 'ElSkeleton', 'ElEmpty', 'Pagination', 'Icon']) app.component(name, GenericStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.directive('loading', {})
  app.mount(root)

  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
  assert.deepEqual(requests, [{
    projectId,
    objectCode: 'project_product_outbound',
    bizId,
    pageNo: 1,
    pageSize: 20
  }])
})
