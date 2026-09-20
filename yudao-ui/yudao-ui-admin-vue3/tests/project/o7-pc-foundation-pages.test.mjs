import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { dirname, resolve } from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')
const require = createRequire(import.meta.url)
const appRoot = pcRoot
const baseFile = resolve(pcRoot, 'src/views/project/base/index.vue')
const basePagePrefix = '\0pc-foundation-page:'
const basePageId = basePagePrefix + baseFile
const latestRequestFile = resolve(pcRoot, 'src/views/project/foundation/latestRequest.mjs')
const baseVirtualIds = {
  vue: '@pc-foundation-vue',
  api: '@pc-foundation-api',
  elementPlus: '@pc-foundation-element-plus',
  contentWrap: '@pc-foundation-content-wrap',
  dialog: '@pc-foundation-dialog',
  icon: '@pc-foundation-icon',
  pagination: '@pc-foundation-pagination',
  latestRequest: '@pc-foundation-latest-request',
  permission: '@pc-foundation-permission',
  operationLogPanel: '@pc-foundation-operation-log-panel'
}
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const bareVueImportPattern = /(?:\bfrom\s+|\bimport\s*)['"]vue['"]/
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

const compileBasePage = async () => {
  let source = await readFile(baseFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from '${baseVirtualIds.vue}'\nimport { useMessage } from '${baseVirtualIds.elementPlus}'\nimport ContentWrap from '${baseVirtualIds.contentWrap}'\nimport Dialog from '${baseVirtualIds.dialog}'\nimport Icon from '${baseVirtualIds.icon}'\nimport Pagination from '${baseVirtualIds.pagination}'`
  )
  source = source
    .replaceAll("'@/api/project/base'", `'${baseVirtualIds.api}'`)
    .replaceAll("'@/views/project/foundation/latestRequest.mjs'", `'${baseVirtualIds.latestRequest}'`)
    .replaceAll("'@/utils/permission'", `'${baseVirtualIds.permission}'`)
    .replaceAll("'@/views/project/shared/ProjectOperationLogPanel.vue'", `'${baseVirtualIds.operationLogPanel}'`)

  const descriptor = compiler.parse(source, { filename: baseFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: baseFile })
  let script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: baseFile,
    id: baseFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const compiled = ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    {
      compilerOptions: {
        module: ts.ModuleKind.ESNext,
        target: ts.ScriptTarget.ESNext
      }
    }
  ).outputText
  return compiled.replaceAll("'vue'", `'${baseVirtualIds.vue}'`).replaceAll('"vue"', `"${baseVirtualIds.vue}"`)
}

const baseVirtualPlugin = {
  name: 'pc-foundation-page-test-virtuals',
  resolveId(id) {
    if (Object.values(baseVirtualIds).includes(id)) return id
    if (id === baseFile || id === basePageId) return basePageId
    return undefined
  },
  transform(code, id) {
    if ((id.startsWith(basePagePrefix) || Object.values(baseVirtualIds).includes(id)) && bareVueImportPattern.test(code)) {
      throw new Error(`Bare Vue import escaped the foundation page fixture: ${id}`)
    }
    return undefined
  },
  async load(id) {
    if (id === baseVirtualIds.vue) return vueBridgeSource
    if (id === baseVirtualIds.api) {
      return `export const ProjectBaseApi = {
        getProjectPage: () => globalThis.__pcBaseApi.page(),
        getProject: (id) => globalThis.__pcBaseApi.detail(id)
      }`
    }
    if (id === baseVirtualIds.elementPlus) {
      return `export const useMessage = () => ({ success() {}, error() {} })`
    }
    if (id === baseVirtualIds.latestRequest) return readFile(latestRequestFile, 'utf8')
    if (id === baseVirtualIds.permission) return 'export const checkPermi = () => false'
    if (id === baseVirtualIds.operationLogPanel) {
      return `import { defineComponent, h } from '${baseVirtualIds.vue}'
      export default defineComponent({ props: { scope: Object }, setup() { return () => h('section') } })`
    }
    if (id === baseVirtualIds.contentWrap) {
      return `import { defineComponent, h } from '${baseVirtualIds.vue}'
      export default defineComponent({ setup(_props, context) { return () => h('section', context.slots.default?.()) } })`
    }
    if (id === baseVirtualIds.dialog) {
      return `import { defineComponent, h } from '${baseVirtualIds.vue}'
      export default defineComponent({ props: { modelValue: Boolean }, setup(props, context) { return () => props.modelValue ? h('div', context.slots.default?.()) : null } })`
    }
    if (id === baseVirtualIds.icon) {
      return `import { defineComponent, h } from '${baseVirtualIds.vue}'
      export default defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('span', context.attrs) } })`
    }
    if (id === baseVirtualIds.pagination) {
      return `import { defineComponent, h } from '${baseVirtualIds.vue}'
      export default defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('nav', context.attrs, context.slots.default?.()) } })`
    }
    if (id.startsWith(basePagePrefix)) return compileBasePage()
    return undefined
  }
}

const importLatestRequest = () =>
  import(pathToFileURL(resolve(pcRoot, 'src/views/project/foundation/latestRequest.mjs')).href)

const createDeferred = () => {
  let resolvePromise
  let rejectPromise
  const promise = new Promise((resolve, reject) => {
    resolvePromise = resolve
    rejectPromise = reject
  })
  return { promise, resolve: resolvePromise, reject: rejectPromise }
}

const createRequestState = (runLatestRequest) => {
  const state = { loading: false, error: '', value: undefined }
  const run = (request, args) =>
    runLatestRequest({
      request,
      args,
      onStart: () => {
        state.loading = true
        state.error = ''
      },
      onSuccess: (value) => {
        state.value = value
      },
      onError: (error) => {
        state.error = error instanceof Error ? error.message : String(error)
      },
      onFinish: () => {
        state.loading = false
      }
    })
  return { run, state }
}

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

const readBlock = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.notEqual(start, -1, `missing block start: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.notEqual(end, -1, `missing block end: ${endToken}`)
  return source.slice(start, end)
}

const apiContracts = [
  {
    file: 'src/api/project/base/index.ts',
    pageMethod: 'getProjectPage',
    detailMethod: 'getProject',
    voName: 'ProjectBaseVO',
    pageUrl: '/project/base/page',
    detailUrl: '/project/base/get',
    typeTokens: ['ProjectBasePageReqVO extends PageParam', 'ProjectBaseVO', 'projectCode', 'projectName']
  },
  {
    file: 'src/api/project/technicalPrepare/index.ts',
    pageMethod: 'getTechnicalPreparePage',
    detailMethod: 'getTechnicalPrepare',
    voName: 'ProjectTechnicalPrepareVO',
    pageUrl: '/project/technical-prepare/page',
    detailUrl: '/project/technical-prepare/get',
    typeTokens: [
      'ProjectTechnicalPreparePageReqVO extends PageParam',
      'ProjectTechnicalPrepareVO',
      'prepareNo',
      'processRequirement'
    ]
  },
  {
    file: 'src/api/project/dispatchHistory/index.ts',
    pageMethod: 'getDispatchHistoryPage',
    detailMethod: 'getDispatchHistory',
    voName: 'ProjectDispatchHistoryVO',
    pageUrl: '/project/dispatch-history/page',
    detailUrl: '/project/dispatch-history/get',
    typeTokens: [
      'ProjectDispatchHistoryPageReqVO extends PageParam',
      'ProjectDispatchHistoryVO',
      'processTaskId',
      'operatorUserId'
    ]
  },
  {
    file: 'src/api/project/workReport/index.ts',
    pageMethod: 'getWorkReportPage',
    detailMethod: 'getWorkReport',
    voName: 'ProjectWorkReportVO',
    pageUrl: '/project/work-report/page',
    detailUrl: '/project/work-report/get',
    typeTokens: [
      'ProjectWorkReportPageReqVO extends PageParam',
      'ProjectWorkReportVO',
      'reportDateBegin',
      'attachmentUrls'
    ]
  }
]

test('seed routes resolve to the four bounded O7 PC page components', async () => {
  const seed = await readProjectFile('db/seed.sql')

  for (const component of [
    'project/base/index',
    'project/technicalPrepare/index',
    'project/dispatchHistory/index',
    'project/workReport/index'
  ]) {
    assert.ok(seed.includes(`'${component}'`), `missing menu component ${component}`)
  }
})

test('foundation APIs send typed page parameters and detail ids to the real read endpoints', async () => {
  for (const contract of apiContracts) {
    const source = await readPcFile(contract.file)
    assertTokens(source, contract.typeTokens)
    assert.ok(
      source.includes(`request.get<PageResult<${contract.voName}[]>>`),
      `${contract.pageMethod} must use the repository PageResult array generic`
    )
    assert.match(
      source,
      new RegExp(
        `${contract.pageMethod}:[\\s\\S]*?request\\.get(?:<[^\\r\\n]+>)?\\(\\{\\s*url: '${contract.pageUrl}',\\s*params\\s*\\}\\)`
      ),
      `${contract.pageMethod} must forward page filters`
    )
    assert.match(
      source,
      new RegExp(
        `${contract.detailMethod}:[\\s\\S]*?request\\.get(?:<[^\\r\\n]+>)?\\(\\{\\s*url: '${contract.detailUrl}',\\s*params: \\{ id \\}\\s*\\}\\)`
      ),
      `${contract.detailMethod} must forward the selected id`
    )
  }
})

test('latest request exposes typed argument tuples and result callbacks without a never array default', async () => {
  const source = await readPcFile('src/views/project/foundation/latestRequest.mjs')

  assertTokens(source, [
    '@template {unknown[]} TArgs',
    '@template TResult',
    '@typedef {Object} LatestRequestOptions',
    '@property {(...args: TArgs) => Promise<TResult>} request',
    '@property {TArgs} args',
    '@property {(value: Awaited<TResult>) => void} onSuccess',
    "@type {{ success: true, value: Awaited<TResult> } | { success: false, error: unknown }}",
    '@param {LatestRequestOptions<TArgs, TResult>} options'
  ])
  assert.doesNotMatch(source, /args\s*=\s*\[\]/)
})

test('latest request forwards arguments and recovers when a failed request is retried', async () => {
  const { createLatestRequest } = await importLatestRequest()
  const { run, state } = createRequestState(createLatestRequest())
  const params = Object.freeze({ pageNo: 2, pageSize: 20, projectId: 1001 })
  const requestError = new Error('temporary failure')

  await run(async (receivedParams) => {
    assert.strictEqual(receivedParams, params)
    throw requestError
  }, [params])
  assert.deepEqual(state, { loading: false, error: requestError.message, value: undefined })

  const latestValue = { list: [{ id: 2 }], total: 1 }
  await run(async (receivedParams) => {
    assert.strictEqual(receivedParams, params)
    return latestValue
  }, [params])
  assert.deepEqual(state, { loading: false, error: '', value: latestValue })
})

test('an older success cannot overwrite the latest result or finish its loading early', async () => {
  const { createLatestRequest } = await importLatestRequest()
  const { run, state } = createRequestState(createLatestRequest())
  const older = createDeferred()
  const latest = createDeferred()

  const olderRun = run(() => older.promise, [])
  const latestRun = run(() => latest.promise, [])
  older.resolve({ list: [{ id: 1 }], total: 1 })
  await olderRun

  assert.equal(state.loading, true)
  assert.equal(state.error, '')
  assert.equal(state.value, undefined)

  const latestValue = { list: [{ id: 2 }], total: 1 }
  latest.resolve(latestValue)
  await latestRun
  assert.deepEqual(state, { loading: false, error: '', value: latestValue })
})

test('an older failure cannot replace the latest state or finish its loading early', async () => {
  const { createLatestRequest } = await importLatestRequest()
  const { run, state } = createRequestState(createLatestRequest())
  const older = createDeferred()
  const latest = createDeferred()

  const olderRun = run(() => older.promise, [])
  const latestRun = run(() => latest.promise, [])
  older.reject(new Error('stale failure'))
  await olderRun

  assert.equal(state.loading, true)
  assert.equal(state.error, '')
  assert.equal(state.value, undefined)

  const latestValue = { list: [{ id: 3 }], total: 1 }
  latest.resolve(latestValue)
  await latestRun
  assert.deepEqual(state, { loading: false, error: '', value: latestValue })
})

const pageContracts = [
  {
    file: 'src/views/project/base/index.vue',
    optionName: 'ProjectBase',
    apiName: 'ProjectBaseApi',
    pageMethod: 'getProjectPage',
    detailMethod: 'getProject',
    queryTokens: ['queryParams.projectCode', 'queryParams.projectName', 'queryParams.customerName', 'queryParams.status'],
    columnTokens: ['prop="projectCode"', 'prop="projectName"', 'prop="customerName"', 'prop="progressPercent"']
  },
  {
    file: 'src/views/project/technicalPrepare/index.vue',
    optionName: 'ProjectTechnicalPrepare',
    apiName: 'ProjectTechnicalPrepareApi',
    pageMethod: 'getTechnicalPreparePage',
    detailMethod: 'getTechnicalPrepare',
    queryTokens: ['queryParams.prepareNo', 'queryParams.projectId', 'queryParams.status'],
    columnTokens: ['prop="prepareNo"', 'prop="projectId"', 'prop="status"', 'prop="technicalRequirement"']
  },
  {
    file: 'src/views/project/dispatchHistory/index.vue',
    optionName: 'ProjectDispatchHistory',
    apiName: 'ProjectDispatchHistoryApi',
    pageMethod: 'getDispatchHistoryPage',
    detailMethod: 'getDispatchHistory',
    queryTokens: ['queryParams.projectId', 'queryParams.processTaskId', 'queryParams.actionType'],
    columnTokens: ['prop="projectId"', 'prop="processTaskId"', 'prop="actionType"', 'prop="operatorUserId"']
  },
  {
    file: 'src/views/project/workReport/index.vue',
    optionName: 'ProjectWorkReport',
    apiName: 'ProjectWorkReportApi',
    pageMethod: 'getWorkReportPage',
    detailMethod: 'getWorkReport',
    queryTokens: [
      'queryParams.projectId',
      'queryParams.processTaskId',
      'queryParams.reportUserId',
      'queryParams.reportDateBegin',
      'queryParams.reportDateEnd',
      'queryParams.status'
    ],
    columnTokens: ['prop="projectId"', 'prop="processTaskId"', 'prop="reportDate"', 'prop="progressPercent"']
  }
]

const hostOperations = {
  patchProp(element, key, _previous, next) {
    element.props[key] = next
  },
  insert(element, parent) {
    element.parent = parent
    parent.children.push(element)
  },
  remove(element) {
    if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element)
  },
  createElement(type) {
    return { type, props: {}, children: [], parent: null }
  },
  createText(text) {
    return { type: '#text', text: String(text), children: [], parent: null }
  },
  createComment(text) {
    return { type: '#comment', text, children: [], parent: null }
  },
  setText(node, text) {
    node.text = String(text)
  },
  setElementText(element, text) {
    element.text = String(text)
  },
  parentNode(element) {
    return element.parent
  },
  nextSibling() {
    return null
  },
  querySelector() {
    return null
  },
  setScopeId() {},
  cloneNode(element) {
    return { ...element }
  },
  insertStaticContent() {
    return []
  }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) {
    return () =>
      h(
        'button',
        { ...context.attrs, disabled: props.disabled, onClick: context.attrs.onClick },
        context.slots.default?.()
      )
  }
})

const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () => h('div', { class: 'el-table' }, props.data.length ? context.slots.default?.() : context.slots.empty?.())
  }
})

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

const flush = async () => {
  await new Promise((resolvePromise) => setTimeout(resolvePromise, 0))
  await nextTick()
}

let server
let renderer
let basePage

const mountBasePage = () => {
  const app = renderer.createApp(basePage)
  const permissionBindings = []
  for (const name of [
    'el-form',
    'ElForm',
    'el-form-item',
    'ElFormItem',
    'el-input',
    'ElInput',
    'el-select',
    'ElSelect',
    'el-option',
    'ElOption',
    'el-table-column',
    'ElTableColumn',
    'el-alert',
    'ElAlert',
    'el-descriptions',
    'ElDescriptions',
    'el-descriptions-item',
    'ElDescriptionsItem',
    'el-row',
    'ElRow',
    'el-col',
    'ElCol',
    'el-date-picker',
    'ElDatePicker',
    'el-input-number',
    'ElInputNumber',
    'el-tag',
    'ElTag'
  ]) {
    app.component(name, GenericStub)
  }
  app.component('el-table', TableStub)
  app.component('ElTable', TableStub)
  app.component('el-button', ButtonStub)
  app.component('ElButton', ButtonStub)
  app.config.errorHandler = (error) => {
    throw error
  }
  app.directive('loading', {})
  app.directive('hasPermi', {
    mounted(_element, binding) {
      permissionBindings.push(binding.value)
    }
  })
  const root = { type: 'root', props: {}, children: [], parent: null }
  app.mount(root)
  return { root, permissionBindings }
}

before(async () => {
  server = await createServer({
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [baseVirtualPlugin],
    root: appRoot,
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  basePage = (await server.ssrLoadModule(basePageId)).default
  renderer = createRenderer(hostOperations)
})

after(async () => {
  await server.close()
})

test('base page renders an accessible empty state and create entry for the permitted user', async () => {
  globalThis.__pcBaseApi = {
    page: () => Promise.resolve({ list: [], total: 0 }),
    detail: () => Promise.resolve({ id: 1, projectCode: 'P-001', projectName: '示例项目' })
  }

  const mounted = mountBasePage()
  await flush()

  const text = collectText(mounted.root)
  assert.match(text, /当前还没有项目档案/)
  assert.match(text, /新建首个项目后，可在这里跟踪进度、合同、费用和交付情况/)

  const createButtons = findNodes(
    mounted.root,
    (node) => node.type === 'button' && collectText(node).trim() === '新建项目'
  )
  assert.equal(createButtons.length, 2)
  assert.ok(createButtons.every((button) => !button.props.disabled))
  assert.ok(
    mounted.permissionBindings.some(
      (value) => Array.isArray(value) && value.includes('project:base:create')
    )
  )
})

test('foundation pages provide filters, pagination, persistent failure recovery and fetched details', async () => {
  for (const contract of pageContracts) {
    const source = await readPcFile(contract.file)
    assertTokens(source, [
      `defineOptions({ name: '${contract.optionName}' })`,
      'createLatestRequest',
      'const runLatestListRequest = createLatestRequest()',
      'const runLatestDetailRequest = createLatestRequest()',
      '<ContentWrap>',
      '<el-form',
      '<el-table',
      '<Pagination',
      '@pagination="getList"',
      'v-if="errorMessage"',
      '@click="getList"',
      '<Dialog',
      'detailErrorMessage',
      '@click="retryDetail"',
      ...contract.queryTokens,
      ...contract.columnTokens
    ])

    const listBlock = readBlock(source, 'const getList = async () => {', '\nconst handleQuery')
    assertTokens(listBlock, [
      'await runLatestListRequest({',
      `request: ${contract.apiName}.${contract.pageMethod}`,
      'args: [queryParams]',
      'onStart: () =>',
      'onSuccess:',
      'list.value = data.list',
      'total.value = data.total',
      'onError:',
      'errorMessage.value =',
      'onFinish: () =>'
    ])

    const detailBlock = readBlock(source, 'const loadDetail = async', '\nconst openDetail')
    assertTokens(detailBlock, [
      'await runLatestDetailRequest({',
      `request: ${contract.apiName}.${contract.detailMethod}`,
      'args: [id]',
      'onStart: () =>',
      'onSuccess:',
      'detail.value = data',
      'onError:',
      'detailErrorMessage.value =',
      'onFinish: () =>'
    ])
    assert.match(source, /const retryDetail = \(\) => \{[\s\S]*?loadDetail\(detailId\.value\)/)
  }
})

test('technical preparation exposes the approved write contract in O7', async () => {
  const apiSource = await readPcFile('src/api/project/technicalPrepare/index.ts')
  const pageSource = await readPcFile('src/views/project/technicalPrepare/index.vue')

  for (const method of [
    'createTechnicalPrepare',
    'updateTechnicalPrepare',
    'confirmTechnicalPrepare',
    'returnTechnicalPrepare',
    'voidTechnicalPrepare'
  ]) assert.ok(apiSource.includes(method), `missing API method ${method}`)
  for (const permission of ['project:technical-prepare:create', 'project:technical-prepare:update']) {
    assert.ok(pageSource.includes(permission), `missing permission ${permission}`)
  }
  for (const label of ['新增技术准备', '编辑技术准备', '确认技术准备', '退回技术准备', '作废技术准备']) {
    assert.ok(pageSource.includes(label), `missing action label ${label}`)
  }
})
