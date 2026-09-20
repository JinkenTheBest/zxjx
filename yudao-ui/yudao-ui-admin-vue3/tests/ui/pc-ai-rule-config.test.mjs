import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, onUnmounted } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'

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

const pageFile = path.join(root, 'src/views/project/ai/rule/index.vue')
const virtualIds = {
  vue: '@pc-ai-rule-vue',
  api: '@pc-ai-rule-api',
  permission: '@pc-ai-rule-permission',
  businessError: '@pc-ai-rule-business-error',
  element: '@pc-ai-rule-element'
}
const pagePrefix = '\0pc-ai-rule-page:'
const state = {
  permissions: new Set(),
  rows: [],
  pageTotal: 0,
  pageCalls: [],
  getCalls: [],
  createCalls: [],
  updateCalls: [],
  deleteCalls: [],
  errors: { page: undefined, get: undefined, create: undefined, update: undefined, delete: undefined },
  buttons: new Map(),
  fields: new Map(),
  fieldValues: new Map(),
  renderedList: [],
  renderedTotal: 0,
  alerts: new Map(),
  dialogs: new Map(),
  messages: []
}

const clone = (value) => structuredClone(value)
const defaultRule = () => ({
  id: '9007199254740993',
  ruleCode: 'inventory_warning_default_threshold',
  ruleName: '库存异常阈值',
  bizObject: 'inventory',
  analysisType: 'inventory_warning',
  ruleType: 'threshold',
  ruleConfig: {
    frequentOutboundCountThreshold: '2',
    deterministicMetadata: {
      window: { days: 7 },
      tags: ['inventory', 'cost']
    }
  },
  promptTemplate: '历史提示词原值',
  enabled: true,
  sortNo: 40,
  version: '9007199254740993',
  createTime: '2026-08-25 10:00:00'
})

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick, watch } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/ai/rule': virtualIds.api,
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
  name: 'pc-ai-rule-config-page-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/ai/rule/index.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.permission)
      return `export const checkPermi = (permissions) => globalThis.__pcAiRule.permissions.has(permissions[0])`
    if (id === virtualIds.businessError)
      return `export const getBusinessErrorMessage = (error, action) => error?.message || action`
    if (id === virtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__pcAiRule.messages.push(['success', message]),
        error: (message) => globalThis.__pcAiRule.messages.push(['error', message])
      })`
    }
    if (id === virtualIds.api) {
      return `export const ProjectAiRuleApi = {
        getRulePage: async (params) => {
          const state = globalThis.__pcAiRule
          state.pageCalls.push(structuredClone(params))
          if (state.errors.page) throw state.errors.page
          return { list: structuredClone(state.rows), total: state.pageTotal }
        },
        getRule: async (id) => {
          const state = globalThis.__pcAiRule
          state.getCalls.push(String(id))
          if (state.errors.get) throw state.errors.get
          return structuredClone(state.rows.find((row) => String(row.id) === String(id)))
        },
        createRule: async (data) => {
          const state = globalThis.__pcAiRule
          state.createCalls.push(structuredClone(data))
          if (state.errors.create) throw state.errors.create
          return '9007199254740994'
        },
        updateRule: async (data) => {
          const state = globalThis.__pcAiRule
          state.updateCalls.push(structuredClone(data))
          if (state.errors.update) throw state.errors.update
          return true
        },
        deleteRule: async (id, reason) => {
          const state = globalThis.__pcAiRule
          state.deleteCalls.push({ id: String(id), reason })
          if (state.errors.delete) throw state.errors.delete
          return true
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
  insertStaticContent(content, parent) {
    const node = { type: 'span', props: { class: 'static-content' }, text: content, children: [], parent }
    parent.children.push(node)
    return [node, node]
  }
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
      if (key) state.buttons.set(String(key), { click: context.attrs.onClick, disabled: context.attrs.disabled })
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
const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      validate: async () => true,
      resetFields: () => {}
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const TableStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      state.renderedList = context.attrs.data || []
      return h('div', context.attrs, context.slots.default?.())
    }
  }
})
const PaginationStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      state.renderedTotal = context.attrs.total || 0
      return h('div', context.attrs)
    }
  }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    const key = String(context.attrs['data-test'] || '')
    onUnmounted(() => { if (key) state.alerts.delete(key) })
    return () => {
      if (key) state.alerts.set(key, String(context.attrs.title || ''))
      return h('div', context.attrs, [String(context.attrs.title || ''), context.slots.default?.()])
    }
  }
})
const DialogStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: Boolean },
  setup(props, context) {
    return () => {
      const key = String(context.attrs['data-test'] || '')
      if (key) state.dialogs.set(key, props.modelValue)
      return h('div', context.attrs, [context.slots.default?.(), context.slots.footer?.()])
    }
  }
})
const TableColumnStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', { class: 'table-column' }, context.slots.default?.({ row: state.rows[0] }))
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
    resolve: { alias: { '@': path.join(root, 'src') } },
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pagePrefix + pageFile)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })

const resetState = (permissions = [
  'project:ai-rule:query',
  'project:ai-rule:create',
  'project:ai-rule:update',
  'project:ai-rule:delete'
]) => {
  state.permissions = new Set(permissions)
  state.rows = [defaultRule()]
  state.pageTotal = 11
  state.pageCalls = []
  state.getCalls = []
  state.createCalls = []
  state.updateCalls = []
  state.deleteCalls = []
  state.errors = { page: undefined, get: undefined, create: undefined, update: undefined, delete: undefined }
  state.buttons = new Map()
  state.fields = new Map()
  state.fieldValues = new Map()
  state.renderedList = []
  state.renderedTotal = 0
  state.alerts = new Map()
  state.dialogs = new Map()
  state.messages = []
  globalThis.__pcAiRule = state
}

const mountPage = (permissions, setup) => {
  resetState(permissions)
  setup?.(state)
  const app = renderer.createApp(page)
  for (const name of [
    'ContentWrap', 'ElCard', 'ElFormItem', 'ElDescriptions', 'ElDescriptionsItem',
    'ElTag', 'ElEmpty'
  ]) app.component(name, GenericStub)
  app.component('ElTableColumn', TableColumnStub)
  app.component('el-table-column', TableColumnStub)
  app.component('ElForm', FormStub)
  app.component('ElTable', TableStub)
  app.component('Pagination', PaginationStub)
  app.component('ElButton', ButtonStub)
  app.component('ElInput', FieldStub)
  app.component('ElInputNumber', FieldStub)
  app.component('ElSelect', FieldStub)
  app.component('ElOption', GenericStub)
  app.component('ElAlert', AlertStub)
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
const collectText = (node) => {
  const chunks = []
  const visit = (current) => {
    if (current.text) chunks.push(String(current.text))
    for (const child of current.children || []) visit(child)
  }
  visit(node)
  return chunks.join(' ')
}

const projectMenu = (children) => [{
  id: 7800, parentId: 0, path: '/project', name: '项目运营', type: 1,
  visible: true, alwaysShow: true, children
}]
const menu = ({ id, path, name, component, componentName }) => ({
  id, parentId: 7800, path, name, component, componentName, type: 2,
  visible: true, alwaysShow: true, keepAlive: true
})

test('规则与凭据菜单按各自查询权限独立注册', async () => {
  const businessMenu = await server.ssrLoadModule('/src/store/modules/businessMenu.mjs')
  const routerHelper = await server.ssrLoadModule('/src/utils/routerHelper.ts')
  const aiItems = (roots) => roots[0].children.flatMap((group) => group.children || [])
  const withPermission = businessMenu.filterBusinessMenus(
    projectMenu([menu({ id: 7840, path: 'ai', name: 'AI 分析', component: 'project/ai/index', componentName: 'ProjectAi' })]),
    new Set(['project:ai-credential:query', 'project:ai-rule:query'])
  )
  const ruleMenu = aiItems(withPermission).find((route) => route.component === 'project/ai/rule/index')
  assert.ok(ruleMenu)
  assert.equal(ruleMenu.name, 'AI 规则配置')
  assert.equal(ruleMenu.path, '/project/ai/rule')
  const router = createRouter({ history: createMemoryHistory(), routes: routerHelper.generateRoute(withPermission) })
  assert.notEqual(router.resolve('/project/ai/rule').matched.length, 0)

  const ruleOnly = businessMenu.filterBusinessMenus(
    projectMenu([menu({ id: 7840, path: 'ai', name: 'AI 分析', component: 'project/ai/index', componentName: 'ProjectAi' })]),
    new Set(['project:ai-rule:query'])
  )
  assert.equal(aiItems(ruleOnly).some((route) => route.component === 'project/ai/rule/index'), true)
  assert.equal(
    aiItems(ruleOnly).some((route) => route.component === 'project/ai/index'),
    false
  )
  const ruleOnlyRouter = createRouter({ history: createMemoryHistory(), routes: routerHelper.generateRoute(ruleOnly) })
  assert.notEqual(ruleOnlyRouter.resolve('/project/ai/rule').matched.length, 0)

  const credentialOnly = businessMenu.filterBusinessMenus(
    projectMenu([menu({ id: 7840, path: 'ai', name: 'AI 分析', component: 'project/ai/index', componentName: 'ProjectAi' })]),
    new Set(['project:ai-credential:query'])
  )
  assert.equal(aiItems(credentialOnly).find((route) => route.component === 'project/ai/index')?.name, 'Qwen 凭据配置')
  assert.equal(aiItems(credentialOnly).some((route) => route.component === 'project/ai/rule/index'), false)

  const withoutPermission = businessMenu.filterBusinessMenus(
    projectMenu([menu({ id: 7840, path: 'ai', name: 'AI 分析', component: 'project/ai/index', componentName: 'ProjectAi' })]),
    new Set()
  )
  assert.equal(Boolean(withoutPermission[0]?.children?.some((group) => group.name === 'AI配置')), false)
})

test('正式规则组件路径无需依附凭据页面且与分析看板保持独立', async () => {
  const businessMenu = await server.ssrLoadModule('/src/store/modules/businessMenu.mjs')
  const routes = projectMenu([
    menu({
      id: 7978,
      path: 'ai/rule',
      name: 'AI规则',
      component: 'project/ai/rule/index',
      componentName: 'ProjectAiRule'
    }),
    menu({
      id: 7979,
      path: 'ai/dashboard',
      name: 'AI看板',
      component: 'project/ai/dashboard',
      componentName: 'ProjectAiDashboard'
    })
  ])

  const filtered = businessMenu.filterBusinessMenus(
    routes,
    new Set(['project:ai-rule:query', 'project:ai:query'])
  )
  const aiGroups = filtered[0]?.children.filter((group) => ['AI配置', 'AI辅助分析'].includes(group.name)) || []
  const aiPages = aiGroups.flatMap((group) => group.children || [])
  assert.deepEqual(
    aiPages.map((route) => [route.name, route.path, route.component]),
    [
      ['AI 规则配置', '/project/ai/rule', 'project/ai/rule/index'],
      ['AI辅助分析', '/project/ai/dashboard', 'project/ai/dashboard']
    ]
  )

  const ruleOnly = businessMenu.filterBusinessMenus(routes, new Set(['project:ai-rule:query']))
  const ruleOnlyPages = ruleOnly[0]?.children.flatMap((group) => group.children || []) || []
  assert.equal(ruleOnlyPages.some((route) => route.component === 'project/ai/rule/index'), true)
  assert.equal(ruleOnlyPages.some((route) => route.component === 'project/ai/dashboard'), false)
})

test('规则页面只暴露确定性业务规则，不呈现模型或原始 JSON 配置', async () => {
  const source = await readFile(pageFile, 'utf8')
  assert.doesNotMatch(source, /configJson|ai-rule-config-json/)
  assert.doesNotMatch(source, /ai-rule-form-prompt|v-model="[^"]*promptTemplate/)
  assert.doesNotMatch(source, /['"](?:llm|mixed)['"]/)
})

test('规则查询不要求独立操作权限且写入口仍按写权限呈现', async () => {
  const { root } = mountPage(['project:ai-rule:create', 'project:ai-rule:update', 'project:ai-rule:delete'])
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.buttons.has('ai-rule-create'), true)
  assert.equal(state.alerts.has('ai-rule-no-permission'), false)
  assert.doesNotMatch(collectText(root), /无权查看 AI 规则配置/)
})

test('真实规则页面保留查询筛选、版本审计、失败数据与重试', async () => {
  const { root } = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10, ruleType: 'threshold' })
  assert.equal(state.renderedList.length, 1)
  assert.equal(state.renderedTotal, 11)
  await state.buttons.get('ai-rule-detail').click()
  await flush()
  assert.equal(state.dialogs.get('ai-rule-detail-dialog'), true)
  const renderedText = collectText(root)
  assert.match(renderedText, /9007199254740993/)
  assert.match(renderedText, /deterministicMetadata：（window：（days：7）；tags：inventory、cost）/)
  assert.doesNotMatch(renderedText, /\[object Object\]/)
  state.fields.get('ai-rule-filter-name')('库存')
  await state.buttons.get('ai-rule-search').click()
  assert.equal(state.pageCalls.at(-1).ruleName, '库存')
  state.errors.page = new Error('规则列表暂不可用')
  await state.buttons.get('ai-rule-search').click()
  await flush()
  assert.equal(state.renderedList.length, 1)
  assert.equal(state.alerts.get('ai-rule-list-error'), '规则列表暂不可用')
  state.errors.page = undefined
  await state.buttons.get('ai-rule-retry').click()
  await flush()
  assert.equal(state.alerts.has('ai-rule-list-error'), false)
  assert.equal(state.pageCalls.length >= 4, true)
})

test('真实表单精确提交高位Long和Decimal阈值，版本冲突保留表单可重试', async () => {
  mountPage()
  await flush()
  assert.ok(state.buttons.has('ai-rule-create'), [...state.buttons.keys()].join(','))
  await state.buttons.get('ai-rule-create').click()
  state.fields.get('ai-rule-form-code')('cost_apply_risk_default_threshold')
  state.fields.get('ai-rule-form-name')('费用异常规则')
  state.fields.get('ai-rule-form-object')('cost_apply')
  await flush()
  state.fields.get('ai-rule-form-analysis')('cost_apply_risk')
  state.fields.get('ai-rule-config-applyAmountRateMediumThreshold')('0.0800')
  state.fields.get('ai-rule-config-applyAmountRateHighThreshold')('0.1500')
  state.fields.get('ai-rule-config-projectedCostRateHighThreshold')('0.9500')
  assert.ok(state.buttons.has('ai-rule-form-submit'), [...state.buttons.keys()].join(','))
  await state.buttons.get('ai-rule-form-submit').click()
  assert.equal(state.createCalls[0].ruleType, 'threshold')
  assert.equal(Object.hasOwn(state.createCalls[0], 'promptTemplate'), false)
  assert.deepEqual(state.createCalls[0].ruleConfig, {
    applyAmountRateMediumThreshold: '0.0800',
    applyAmountRateHighThreshold: '0.1500',
    projectedCostRateHighThreshold: '0.9500'
  })

  await state.buttons.get('ai-rule-edit').click()
  await flush()
  state.fields.get('ai-rule-config-frequentOutboundCountThreshold')('3')
  state.errors.update = new Error('版本冲突，请刷新后重试')
  await state.buttons.get('ai-rule-form-submit').click()
  assert.equal(state.dialogs.get('ai-rule-form-dialog'), true)
  assert.equal(state.alerts.get('ai-rule-form-error'), '版本冲突，请刷新后重试')
  assert.equal(state.updateCalls[0].id, '9007199254740993')
  assert.equal(state.updateCalls[0].expectedVersion, '9007199254740993')
  assert.equal(state.updateCalls[0].promptTemplate, '历史提示词原值')
  assert.deepEqual(state.updateCalls[0].ruleConfig, {
    frequentOutboundCountThreshold: '3',
    deterministicMetadata: {
      window: { days: 7 },
      tags: ['inventory', 'cost']
    }
  })
  state.errors.update = undefined
  await state.buttons.get('ai-rule-form-submit').click()
  assert.equal(state.updateCalls.length, 2)
  assert.equal(state.updateCalls[1].promptTemplate, '历史提示词原值')
  assert.equal(state.dialogs.get('ai-rule-form-dialog'), false)

  await state.buttons.get('ai-rule-toggle').click()
  await flush()
  assert.equal(state.updateCalls.length, 3)
  assert.equal(state.updateCalls[2].promptTemplate, '历史提示词原值')

  await state.buttons.get('ai-rule-delete').click()
  state.fields.get('ai-rule-delete-reason')('清理过期版本')
  state.errors.delete = new Error('规则已过期，请刷新后重试')
  await state.buttons.get('ai-rule-delete-submit').click()
  assert.equal(state.dialogs.get('ai-rule-delete-dialog'), true)
  assert.equal(state.alerts.get('ai-rule-delete-error'), '规则已过期，请刷新后重试')
  state.errors.delete = undefined
  await state.buttons.get('ai-rule-delete-submit').click()
  assert.equal(state.deleteCalls.length, 2)
  assert.deepEqual(state.deleteCalls[0], { id: '9007199254740993', reason: '清理过期版本' })
  assert.equal(state.dialogs.get('ai-rule-delete-dialog'), false)
})

test('没有受支持字段的确定性规则禁止编辑和启停且不发送更新', async () => {
  mountPage(undefined, (current) => {
    current.rows = [{
      ...defaultRule(),
      analysisType: 'inventory_custom',
      ruleConfig: { customPolicy: { windowDays: 7 } }
    }]
  })
  await flush()

  await state.buttons.get('ai-rule-edit').click()
  await flush()
  assert.equal(state.dialogs.get('ai-rule-form-dialog'), false)
  assert.equal(
    state.alerts.get('ai-rule-list-error'),
    '当前规则场景没有受支持的可编辑字段，已阻止编辑以保护现有配置'
  )

  await state.buttons.get('ai-rule-toggle').click()
  await flush()
  assert.equal(state.updateCalls.length, 0)
})
