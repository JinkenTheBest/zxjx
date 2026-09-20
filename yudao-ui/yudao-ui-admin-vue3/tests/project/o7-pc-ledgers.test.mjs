import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, onUnmounted, watch } from 'vue'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueNames = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueId = '@pc-cost-ledger-vue'
const pageId = '\0pc-cost-ledger-page'
const moduleIds = {
  api: '@pc-cost-ledger-api',
  latest: '@pc-cost-ledger-latest'
}
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`),
  'export default vue'
].join('\n')
const createPassThrough = (name, renderSlot = true) => defineComponent({
  name,
  inheritAttrs: false,
  setup(_, { slots }) {
    return () => renderSlot ? slots.default?.() : []
  }
})

const createInput = (numberMode) => defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number, Array], default: undefined } },
  emits: ['update:modelValue'],
  setup(props, { emit, attrs }) {
    return () => h('input', {
      ...attrs,
      ...props,
      value: props.modelValue,
      onInput: (event) => emit(
        'update:modelValue',
        numberMode && event.target.value === '9007199254740993' ? 9007199254740992 : event.target.value
      )
    })
  }
})

const buttonStub = defineComponent({
  inheritAttrs: false,
  setup(_, { slots, attrs }) {
    return () => h('button', { ...attrs }, slots.default?.())
  }
})

const formStub = defineComponent({
  inheritAttrs: false,
  props: { model: { type: Object, required: true } },
  setup(props, { slots, expose }) {
    expose({
      resetFields: () => {
        props.model.projectId = undefined
        props.model.sourceType = undefined
        props.model.sourceId = undefined
        props.model.costType = undefined
        props.model.occurDate = undefined
      }
    })
    return () => slots.default?.()
  }
})

const createHost = () => ({
  createElement: (type) => ({ type, props: {}, children: [], parent: null }),
  createText: (text) => ({ type: '#text', text, parent: null }),
  createComment: (text) => ({ type: '#comment', text, parent: null }),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text },
  parentNode: (node) => node.parent,
  nextSibling: () => null,
  insert: (child, parent) => { child.parent = parent; parent.children.push(child) },
  remove: (child) => { if (child.parent) child.parent.children = child.parent.children.filter((item) => item !== child) },
  patchProp: (node, key, _, value) => { node.props[key] = value }
})

const findNode = (node, predicate) => {
  if (!node) return undefined
  if (predicate(node)) return node
  for (const child of node.children || []) {
    const found = findNode(child, predicate)
    if (found) return found
  }
  return undefined
}

const createObservedTable = (name, propName, stateName) => defineComponent({
  name,
  inheritAttrs: false,
  props: { [propName]: { type: [Array, Number, String], default: undefined } },
  setup(props) {
    watch(() => props[propName], (value) => { globalThis.__ledgerView[stateName] = value }, { immediate: true })
    return () => []
  }
})

const compileCostLedgerPage = async (pageFile) => {
  const source = (await readFile(pageFile, 'utf8'))
    .replace('<script lang="ts" setup>', `<script lang="ts" setup>\nimport { ref, reactive, onMounted } from '${vueId}'`)
    .replace(/import type \{ FormInstance \} from 'element-plus'\r?\n/, '')
    .replace(/,\s*type ProjectCostLedgerPageReqVO,\s*type ProjectCostLedgerVO\s*/s, '\n')
    .replaceAll("'@/api/project/costLedger'", `'${moduleIds.api}'`)
    .replaceAll("'@/views/project/foundation/latestRequest.mjs'", `'${moduleIds.latest}'`)
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const script = compiler.compileScript(descriptor, { id: pageFile, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const code = `${script.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`
  return ts.transpileModule(code, {
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext }
  }).outputText
}

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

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

const contracts = [
  {
    component: 'project/costLedger/index',
    apiFile: 'src/api/project/costLedger/index.ts',
    pageFile: 'src/views/project/costLedger/index.vue',
    optionName: 'ProjectCostLedger',
    apiName: 'ProjectCostLedgerApi',
    apiImport: "from '@/api/project/costLedger'",
    method: 'getCostLedgerPage',
    url: '/project/cost-ledger/page',
    requestType: 'ProjectCostLedgerPageReqVO extends PageParam',
    responseType: 'ProjectCostLedgerVO',
    pageResultType: 'PageResult<ProjectCostLedgerVO[]>',
    filterTokens: [
      'queryParams.projectId',
      'queryParams.sourceType',
      'queryParams.sourceId',
      'queryParams.costType',
      'queryParams.occurDate'
    ],
    fieldTokens: [
      'projectId?: string',
      'projectId: string',
      'sourceType: string',
      'sourceId?: string',
      'sourceId: string',
      'costType: string',
      'amount: string',
      'occurDate: string',
      'remark?: string',
      'createTime: string'
    ],
    columnTokens: [
      'prop="projectId"',
      'prop="sourceType"',
      'prop="sourceId"',
      'prop="costType"',
      'prop="amount"',
      'prop="occurDate"'
    ],
    emptyText: '暂无成本台账',
    errorText: '成本台账加载失败，请重试'
  },
  {
    component: 'project/stockLedger/index',
    apiFile: 'src/api/project/stockLedger/index.ts',
    pageFile: 'src/views/project/stockLedger/index.vue',
    optionName: 'ProjectStockLedger',
    apiName: 'ProjectStockLedgerApi',
    apiImport: "from '@/api/project/stockLedger'",
    method: 'getStockLedgerPage',
    url: '/project/stock-ledger/page',
    requestType: 'ProjectStockLedgerPageReqVO extends PageParam',
    responseType: 'ProjectStockLedgerVO',
    pageResultType: 'PageResult<ProjectStockLedgerVO[]>',
    filterTokens: [
      'queryParams.materialId',
      'queryParams.projectId',
      'queryParams.bizType',
      'queryParams.bizId',
      'queryParams.createTime'
    ],
    fieldTokens: [
      'materialId: number',
      'projectId?: number',
      'bizType: string',
      'bizId: number',
      'changeQty: number',
      'beforeQty: number',
      'afterQty: number',
      'unitPrice?: number',
      'amount?: number',
      'createTime: string'
    ],
    columnTokens: [
      'prop="materialId"',
      'prop="projectId"',
      'prop="bizType"',
      'prop="bizId"',
      'prop="changeQty"',
      'prop="beforeQty"',
      'prop="afterQty"'
    ],
    emptyText: '暂无库存台账',
    errorText: '库存台账加载失败，请重试'
  }
]

test('seed routes resolve to the bounded O7 cost and stock ledger pages', async () => {
  const seed = await readProjectFile('db/seed.sql')

  for (const contract of contracts) {
    assert.ok(seed.includes(`'${contract.component}'`), `missing menu component ${contract.component}`)
  }
})

test('ledger APIs forward typed filters to the exact read-only page endpoints', async () => {
  for (const contract of contracts) {
    const source = await readPcFile(contract.apiFile)
    assertTokens(source, [
      contract.requestType,
      contract.responseType,
      contract.pageResultType,
      ...contract.fieldTokens
    ])
    assert.match(
      source,
      new RegExp(
        `${contract.method}:[\\s\\S]*?request\\.get(?:<[^\\r\\n]+>)?\\(\\{\\s*url: '${contract.url}',\\s*params\\s*\\}\\)`
      ),
      `${contract.method} must forward page filters to ${contract.url}`
    )
    assert.doesNotMatch(source, /request\.(post|put|delete)/)
  }
})

test('ledger pages wire real queries to filters, pagination, empty states and persistent retry', async () => {
  for (const contract of contracts) {
    const source = await readPcFile(contract.pageFile)
    assertTokens(source, [
      `defineOptions({ name: '${contract.optionName}' })`,
      contract.apiImport,
      'createLatestRequest',
      'const runLatestListRequest = createLatestRequest()',
      `onSuccess: (data: ${contract.pageResultType}) =>`,
      '<ContentWrap>',
      '<el-form',
      '<el-table',
      `<el-table v-loading="loading" :data="list" empty-text="${contract.emptyText}">`,
      '<Pagination',
      '@pagination="getList"',
      'v-if="errorMessage"',
      '@click="getList"',
      contract.errorText,
      ...contract.filterTokens,
      ...contract.columnTokens
    ])

    const listBlock = readBlock(source, 'const getList = async () => {', '\nconst handleQuery')
    assertTokens(listBlock, [
      'await runLatestListRequest({',
      `request: ${contract.apiName}.${contract.method}`,
      'args: [queryParams]',
      'onStart: () =>',
      'onSuccess:',
      'list.value = data.list',
      'total.value = data.total',
      'onError: () =>',
      `errorMessage.value = '${contract.errorText}'`,
      'onFinish: () =>'
    ])
    assert.match(source, /const handleQuery = \(\) => \{[\s\S]*?queryParams\.pageNo = 1[\s\S]*?getList\(\)/)
    assert.match(source, /onMounted\(getList\)/)
  }
})

test('ledger pages expose no mutation controls, permission gates or mutation APIs', async () => {
  for (const contract of contracts) {
    const source = await readPcFile(contract.pageFile)
    assert.doesNotMatch(source, /v-hasPermi/)
    assert.doesNotMatch(source, /project:(cost|stock)-ledger:(create|update|delete)/)
    assert.doesNotMatch(source, /(?:新增|编辑|删除|保存|提交|撤回|作废)(?:成本|库存)?台账/)
    assert.doesNotMatch(source, /\.(?:create|update|delete)(?:Cost|Stock)?Ledger/)
  }
})

test('cost ledger real SFC preserves Long filters, pagination state and old rows on retryable failure', async () => {
  const pageFile = resolve(pcRoot, 'src/views/project/costLedger/index.vue')
  const calls = []
  const queued = []
  const row = {
    id: '9007199254740993',
    projectId: '2087123349853548553',
    sourceType: 'cost_apply',
    sourceId: '9007199254740993',
    costType: 'labor',
    amount: '9999999999999999.99',
    occurDate: '2026-08-25',
    remark: 'old row',
    createTime: '2026-08-25 10:00:00'
  }
  const api = {
    getCostLedgerPage: (params) => {
      calls.push({ ...params, occurDate: params.occurDate ? [...params.occurDate] : params.occurDate })
      const next = queued.shift()
      if (next?.error) return Promise.resolve().then(() => { throw next.error })
      return next ?? Promise.resolve({ list: [row], total: 1 })
    }
  }
  const ids = { api: moduleIds.api, latest: moduleIds.latest, vue: vueId }
  const plugin = {
    name: 'pc-cost-ledger-real-sfc',
    resolveId(id) {
      if (id === 'vue') return ids.vue
      if (id === pageId || Object.values(ids).includes(id)) return id
      return undefined
    },
    async load(id) {
      if (id === pageId) return compileCostLedgerPage(pageFile)
      if (id === ids.vue) return vueBridge
      if (id === ids.api) return `export const ProjectCostLedgerApi = { getCostLedgerPage: (params) => globalThis.__costLedgerApi.getCostLedgerPage(params) }`
      if (id === ids.latest) return `
export const createLatestRequest = () => {
  let generation = 0
  return async ({ request, args, onStart, onSuccess, onError, onFinish }) => {
    const current = ++generation
    onStart()
    try {
      const data = await request(...args)
      if (current === generation) onSuccess(data)
    } catch (error) {
      if (current === generation) onError(error)
    } finally {
      if (current === generation) onFinish()
    }
  }
}`
      return undefined
    }
  }
  const server = await createServer({
    root: pcRoot,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [plugin],
    server: { middlewareMode: true, hmr: { port: 0 }, port: 0 },
    optimizeDeps: { noDiscovery: true }
  })
  globalThis.__costLedgerApi = api
  globalThis.__ledgerView = { list: undefined, total: undefined, error: '' }
  let app
  try {
    const page = (await server.ssrLoadModule(pageId)).default
    const host = createHost()
    const root = host.createElement('root')
    app = createRenderer(host).createApp(page)
    const passthroughNames = ['ContentWrap', 'el-form-item', 'el-date-picker', 'el-table-column', 'Icon']
    for (const name of passthroughNames) {
      const component = createPassThrough(name)
      app.component(name, component)
      app.component(name.replace(/(^|-)(\w)/g, (_, __, character) => character.toUpperCase()), component)
    }
    const register = (name, component) => { app.component(name, component); app.component(name.replace(/(^|-)(\w)/g, (_, __, character) => character.toUpperCase()), component) }
    register('el-form', formStub)
    register('el-input', createInput(false))
    register('el-input-number', createInput(true))
    register('el-button', buttonStub)
    register('el-table', createObservedTable('ElTable', 'data', 'list'))
    register('Pagination', createObservedTable('Pagination', 'total', 'total'))
    register('el-alert', defineComponent({
      props: { title: { type: String, default: '' } },
      setup(props) {
        watch(() => props.title, (value) => { globalThis.__ledgerView.error = value }, { immediate: true })
        onUnmounted(() => { globalThis.__ledgerView.error = '' })
        return () => []
      }
    }))
    app.mount(root)
    const buttons = () => {
      const found = []
      const visit = (node) => {
        if (!node) return
        if (node.type === 'button') found.push(node)
        for (const child of node.children || []) visit(child)
      }
      visit(root)
      return found
    }
    await nextTick()
    await nextTick()

    assert.equal(calls.length, 1)
    assert.equal(calls[0].pageNo, 1)
    assert.equal(calls[0].pageSize, 10)
    assert.equal(globalThis.__ledgerView.list.length, 1)
    assert.equal(globalThis.__ledgerView.total, 1)

    const projectInput = findNode(root, (node) => node.type === 'input' && node.props.placeholder === '请输入项目 ID')
    assert.ok(projectInput, 'real rendered project filter input should exist')
    projectInput.props.onInput({ target: { value: '9007199254740993' } })
    buttons()[0].props.onClick()
    await nextTick()
    await nextTick()
    assert.equal(calls.at(-1).projectId, '9007199254740993')

    queued.push({ error: new Error('temporary ledger failure') })
    buttons()[0].props.onClick()
    await new Promise((resolve) => setTimeout(resolve, 20))
    assert.equal(globalThis.__ledgerView.list[0].remark, 'old row')
    assert.equal(globalThis.__ledgerView.error, '成本台账加载失败，请重试')

    queued.push(Promise.resolve({ list: [{ ...row, remark: 'recovered row' }], total: 1 }))
    buttons().at(-1).props.onClick()
    await new Promise((resolve) => setTimeout(resolve, 20))
    assert.equal(globalThis.__ledgerView.list[0].remark, 'recovered row')
    assert.equal(globalThis.__ledgerView.error, '')

    const sourceInput = findNode(root, (node) => node.type === 'input' && node.props.placeholder === '请输入来源类型')
    sourceInput.props.onInput({ target: { value: 'stale-filter' } })
    queued.push(Promise.resolve({ list: [], total: 0 }))
    buttons()[1].props.onClick()
    await new Promise((resolve) => setTimeout(resolve, 20))
    assert.equal(calls.at(-1).sourceType, undefined)
    assert.equal(calls.at(-1).projectId, undefined)
    assert.equal(calls.at(-1).pageNo, 1)
  } finally {
    delete globalThis.__costLedgerApi
    delete globalThis.__ledgerView
    await server.close()
  }
})
