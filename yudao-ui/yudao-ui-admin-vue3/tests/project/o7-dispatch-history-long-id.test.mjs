import assert from 'node:assert/strict'
import test from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { cloneVNode, createRenderer, defineComponent, h, nextTick } from 'vue'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const pageId = '\0pc-dispatch-history-page'
const virtualIds = {
  vue: '@pc-dispatch-history-vue',
  api: '@pc-dispatch-history-api',
  latestRequest: '@pc-dispatch-history-latest-request'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compilePage = () => {
  const source = require('node:fs').readFileSync(
    path.join(root, 'src/views/project/dispatchHistory/index.vue'),
    'utf8'
  )
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { onMounted, reactive, ref } from '${virtualIds.vue}'`
    )
    .replaceAll("'@/api/project/dispatchHistory'", `'${virtualIds.api}'`)
    .replaceAll("'@/views/project/foundation/latestRequest.mjs'", `'${virtualIds.latestRequest}'`)

  const descriptor = compiler.parse(source, { filename: 'DispatchHistory.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'DispatchHistory.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'DispatchHistory.vue',
    id: 'DispatchHistory.vue',
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const plugin = {
  name: 'pc-dispatch-history-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === pageId) return compilePage()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.api) {
      return `export const ProjectDispatchHistoryApi = {
        getDispatchHistoryPage: (params) => globalThis.__dispatchHistoryApi.page({ ...params }),
        getDispatchHistory: (id) => globalThis.__dispatchHistoryApi.detail(id)
      }`
    }
    if (id === virtualIds.latestRequest) {
      return require('node:fs').readFileSync(
        path.join(root, 'src/views/project/foundation/latestRequest.mjs'),
        'utf8'
      )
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
  insertStaticContent(content, parent) {
    const match = content.match(/^<([a-z][\w-]*)([^>]*)>([\s\S]*)<\/\1>$/i)
    if (!match) return []
    const classMatch = match[2].match(/class="([^"]*)"/i)
    const text = match[3].replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim()
    const node = {
      type: match[1],
      props: classMatch ? { class: classMatch[1] } : {},
      children: text ? [{ type: '#text', text, children: [], parent: null }] : [],
      parent
    }
    if (node.children[0]) node.children[0].parent = node
    parent.children.push(node)
    return [node, node]
  }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () =>
      h(
      'div',
        props.data.flatMap((row) => {
          return (context.slots.default?.({ row }) ?? []).map((column) =>
            cloneVNode(column, { __dispatchRow: row })
          )
        })
      )
  }
})
const ColumnStub = defineComponent({
  props: { __dispatchRow: { type: Object, default: undefined } },
  setup(props, context) {
    return () => h('div', context.slots.default?.({ row: props.__dispatchRow }))
  }
})

const createInputStub = (numberMode) => defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number], default: undefined } },
  setup(props, { emit, expose }) {
    const setUserInput = (rawValue) => {
      const value = numberMode ? Number(rawValue) : String(rawValue)
      emit('update:modelValue', value)
      emit('input', value)
    }
    globalThis.__dispatchHistoryInputs.push({ setUserInput })
    expose({ setUserInput })
    return () => h('input', { value: props.modelValue })
  }
})

let server
let renderer
let page

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const textContent = (node) =>
  [node.text || '', ...(node.children || []).map((child) => textContent(child))].join('')

const findElementsByClass = (node, className) => {
  const matches = []
  const classes = String(node.props?.class || '').split(/\s+/).filter(Boolean)
  if (classes.includes(className)) matches.push(node)
  for (const child of node.children || []) matches.push(...findElementsByClass(child, className))
  return matches
}

const mountPage = () => {
  const app = renderer.createApp(page)
  for (const name of [
    'ContentWrap', 'el-form', 'el-form-item', 'el-select', 'el-option',
    'el-alert', 'el-descriptions', 'el-descriptions-item', 'Pagination',
    'Dialog', 'el-tag', 'Icon'
  ]) app.component(name, GenericStub)
  app.component('el-table', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('el-input-number', createInputStub(true))
  app.component('el-input', createInputStub(false))
  app.component('el-button', GenericStub)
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
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})

test.after(async () => {
  await server?.close()
})

test('调度记录筛选通过真实输入保留高位 Long 字符串并拒绝非法值', async () => {
  const requests = []
  globalThis.__dispatchHistoryInputs = []
  globalThis.__dispatchHistoryApi = {
    page: async (params) => {
      requests.push(params)
      return { list: [], total: 0 }
    },
    detail: async () => ({})
  }

  const mounted = mountPage()
  await flush()
  assert.equal(requests.length, 1)
  assert.equal(requests[0].projectId, undefined)
  assert.equal(requests[0].processTaskId, undefined)

  const [projectInput, processTaskInput] = globalThis.__dispatchHistoryInputs
  projectInput.setUserInput('0009007199254740993')
  processTaskInput.setUserInput('2079796188306485253')
  await mounted.vm.$.setupState.handleQuery()
  await flush()

  assert.deepEqual(requests.at(-1), {
    pageNo: 1,
    pageSize: 10,
    projectId: '9007199254740993',
    processTaskId: '2079796188306485253',
    actionType: undefined
  })

  const invalidValues = ['0', '000', '-1', '1.2', '1e3', '1 2', ' 123', '123 ', '9223372036854775808']
  for (const invalidValue of invalidValues) {
    const requestCount = requests.length
    projectInput.setUserInput(invalidValue)
    await mounted.vm.$.setupState.handleQuery()
    await flush()
    assert.equal(requests.length, requestCount, `invalid ID must not request: ${invalidValue}`)
    assert.equal(mounted.vm.$.setupState.longFilterErrors.projectId, '请输入正整数 Long ID')
  }

  projectInput.setUserInput('9007199254740993')
  processTaskInput.setUserInput('2079796188306485253')
  await mounted.vm.$.setupState.handleQuery()
  await flush()
  const requestCount = requests.length
  processTaskInput.setUserInput('0')
  await mounted.vm.$.setupState.handleQuery()
  await flush()
  assert.equal(requests.length, requestCount)
  assert.equal(mounted.vm.$.setupState.longFilterErrors.processTaskId, '请输入正整数 Long ID')
})

test('历史列表与详情展示正式审计字段，失败保留旧数据并可重试', async () => {
  const historyRow = {
      id: '9007199254740993',
      projectId: '2087123349853548553',
      processTaskId: '2079796188306485253',
      actionType: 'dispatch',
      fromOwnerDeptId: '700000000000000001',
      fromOwnerUserId: '800000000000000001',
      fromOwnerDeptName: '历史原部门',
      fromOwnerUserName: '历史原负责人',
      toOwnerDeptId: '700000000000000002',
      toOwnerUserId: '800000000000000002',
      toOwnerDeptName: '历史新部门',
      toOwnerUserName: '历史新负责人',
      transferProgress: '35.5000',
      reason: '首次派工',
      operatorUserId: '900000000000000001',
      operatorUserName: '历史操作人',
      operateTime: '2026-08-25 15:00:00',
      beforeSnapshot: { ownerUserId: null, status: 'pending' },
      afterSnapshot: { ownerUserId: '800000000000000002', status: 'in_progress' },
      customData: { source: 'audit' },
      remark: '永久快照'
  }
  const historyRows = ['dispatch', 'supplement', 'reassign', 'withdraw'].map((actionType, index) => ({
    ...historyRow,
    id: ['9007199254740993', '9007199254740994', '9007199254740995', '9007199254740996'][index],
    actionType
  }))
  let pageShouldFail = false
  let detailShouldFail = false
  const requests = []
  globalThis.__dispatchHistoryInputs = []
  globalThis.__dispatchHistoryApi = {
    page: async (params) => {
      requests.push({ type: 'page', params: { ...params } })
      if (pageShouldFail) throw new Error('列表失败')
      return { list: historyRows, total: historyRows.length }
    },
    detail: async (id) => {
      requests.push({ type: 'detail', id })
      if (detailShouldFail) throw new Error('详情失败')
      return historyRows[0]
    }
  }

  const mounted = mountPage()
  await flush()
  const setup = mounted.vm.$.setupState
  assert.equal(setup.list[0].id, '9007199254740993')
  assert.equal(setup.list[0].transferProgress, '35.5000')
  assert.equal(setup.list[0].operatorUserName, '历史操作人')
  assert.deepEqual(setup.list[0].beforeSnapshot, { ownerUserId: null, status: 'pending' })
  assert.deepEqual(setup.list[0].afterSnapshot, {
    ownerUserId: '800000000000000002',
    status: 'in_progress'
  })
  for (const label of ['派工', '补派', '改派', '撤回'])
    assert.ok(textContent(mounted.root).includes(label), `列表应展示动作：${label}`)
  assert.deepEqual(
    ['dispatch', 'supplement', 'reassign', 'withdraw'].map((action) => setup.getActionLabel(action)),
    ['派工', '补派', '改派', '撤回']
  )

  await setup.openDetail('9007199254740993')
  await flush()
  assert.equal(requests.at(-1).id, '9007199254740993')
  assert.equal(setup.detail.fromOwnerDeptName, '历史原部门')
  assert.equal(setup.detail.toOwnerUserName, '历史新负责人')
  assert.equal(setup.detail.transferProgress, '35.5000')
  assert.deepEqual(setup.detail.beforeSnapshot, { ownerUserId: null, status: 'pending' })
  assert.deepEqual(setup.detail.afterSnapshot, {
    ownerUserId: '800000000000000002',
    status: 'in_progress'
  })
  assert.ok(textContent(mounted.root).includes('历史新部门'))
  assert.ok(textContent(mounted.root).includes('永久快照'))

  pageShouldFail = true
  await setup.handleQuery()
  await flush()
  assert.equal(setup.list[0].id, '9007199254740993')
  assert.equal(setup.errorMessage, '派工历史加载失败，请重试')

  detailShouldFail = true
  await setup.retryDetail()
  await flush()
  assert.equal(setup.detail.id, '9007199254740993')
  assert.equal(setup.detailErrorMessage, '派工历史详情加载失败，请重试')
  assert.ok(textContent(mounted.root).includes('历史新部门'))
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-error').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-detail-error').length, 1)

  detailShouldFail = false
  await setup.retryDetail()
  await flush()
  assert.equal(setup.detail.operatorUserName, '历史操作人')
})

test('派工历史真实挂载使用标准列表层级、结构化快照和响应式容器', async () => {
  globalThis.__dispatchHistoryInputs = []
  globalThis.__dispatchHistoryApi = {
    page: async () => ({ list: [], total: 0 }),
    detail: async () => ({})
  }

  const mounted = mountPage()
  await flush()

  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-page').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-header').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-filter').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-table-wrap').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-pagination').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-empty').length, 1)

  const setup = mounted.vm.$.setupState
  globalThis.__dispatchHistoryApi.detail = async () => ({
    id: '9007199254740993',
    projectId: '2087123349853548553',
    processTaskId: '2079796188306485253',
    actionType: 'reassign',
    fromOwnerDeptId: '700000000000000001',
    fromOwnerUserId: '800000000000000001',
    toOwnerDeptId: '700000000000000002',
    toOwnerUserId: '800000000000000002',
    transferProgress: '35.5000',
    reason: '责任人调整',
    operatorUserId: '900000000000000001',
    operateTime: '2026-08-25 15:00:00',
    beforeSnapshot: { ownerUserId: null, status: 'pending' },
    afterSnapshot: { ownerUserId: '800000000000000002', status: 'in_progress' }
  })
  await setup.openDetail('9007199254740993')
  await flush()

  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-detail').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-snapshots').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-snapshot--before').length, 1)
  assert.equal(findElementsByClass(mounted.root, 'dispatch-history-snapshot--after').length, 1)
  assert.ok(textContent(mounted.root).includes('变更前快照'))
  assert.ok(textContent(mounted.root).includes('变更后快照'))
})
