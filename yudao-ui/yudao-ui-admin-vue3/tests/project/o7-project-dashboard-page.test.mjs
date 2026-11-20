import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, watch } from 'vue'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueNames = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueBridge = [
  "import { createRequire } from 'node:module'",
  "const vue = createRequire(" + JSON.stringify(vuePath) + ")(" + JSON.stringify(vuePath) + ")",
  ...vueNames.map((name) => "export const " + name + " = vue[" + JSON.stringify(name) + "]")
].join('\n')
const pageFile = path.join(appRoot, 'src/views/project/dashboard/index.vue')
const pageId = '\0pc-dashboard-page:' + pageFile
const warningHintFile = path.join(appRoot, 'src/views/project/shared/InventoryWarningRuleHint.vue')
const warningHintId = '\0pc-dashboard-warning-hint:' + warningHintFile
const companyOverviewId = '\0pc-dashboard-company-overview'
const ids = { vue: '@pc-dashboard-vue', api: '@pc-dashboard-api', user: '@pc-dashboard-user', router: '@pc-dashboard-router', panel: '@pc-dashboard-panel', metric: '@pc-dashboard-metric', chart: '@pc-dashboard-chart', format: '@pc-dashboard-format' }

const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => { resolve = resolvePromise; reject = rejectPromise })
  return { promise, resolve, reject }
}
const state = { permissions: new Set(['*:*:*']), summaryCalls: 0, charts: [], styleText: '' }
const resetState = () => {
  state.permissions = new Set(['*:*:*'])
  state.summaryCalls = 0
  state.charts = []
  state.summary = () => Promise.resolve({ projectCount: 4, inProgressProjectCount: 2, totalContractAmount: '1200.00' })
  state.status = () => Promise.resolve({ statusDistributionList: [{ status: 'active', count: 2 }] })
  state.rank = () => Promise.resolve({ rankList: [] })
  state.receipt = () => Promise.resolve({ totalReceiptAmount: '300.00', trendList: [{ receiptDate: '2026-08-01', receiptAmount: '300.00' }] })
  state.warning = () => Promise.resolve({ warningList: [] })
  state.overdue = () => Promise.resolve({ overdueProjectList: [] })
  state.cost = () => Promise.resolve({ totalCostAmount: '100.00', costTypeStructureList: [{ structureType: 'labor', amount: '100.00' }] })
}

const compilePage = async (filename = pageFile) => {
  let source = await readFile(filename, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    '<script lang="ts" setup>\nimport { ref, computed, onMounted } from ' + JSON.stringify(ids.vue) + '\nimport { useRouter } from ' + JSON.stringify(ids.router)
  )
  for (const [from, to] of Object.entries({
    '@/api/project/dashboard': ids.api,
    '@/store/modules/user': ids.user,
    'vue-router': ids.router,
    './components/DashboardPanel.vue': ids.panel,
    './components/MetricCard.vue': ids.metric,
    './chartOptions': ids.chart,
    './dashboardFormat.mjs': ids.format
  })) source = source.replaceAll("'" + from + "'", "'" + to + "'")
  const descriptor = compiler.parse(source, { filename }).descriptor
  const script = compiler.compileScript(descriptor, { id: filename, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename, id: filename, ssr: false, compilerOptions: { bindingMetadata: script.bindings } })
  if (template.errors.length) throw template.errors[0]
  const styleText = descriptor.styles.map((style, index) => {
    const compiled = compiler.compileStyle({
      source: style.content,
      filename,
      id: `pc-dashboard-style-${index}`,
      scoped: style.scoped,
      preprocessLang: style.lang
    })
    if (compiled.errors.length) throw compiled.errors[0]
    return compiled.code
  }).join('\n')
  if (filename === pageFile) state.styleText = styleText
  return ts.transpileModule(
    script.content + '\n' + template.code + '\n__sfc_main.render = render\nexport default __sfc_main',
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", "'" + ids.vue + "'").replaceAll('"vue"', '"' + ids.vue + '"')
}

const virtualPlugin = {
  name: 'pc-dashboard-page-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(ids).includes(id)) return id
    if (id === '../companyCost/CompanyCostOverview.vue') return companyOverviewId
    if (id === '@/utils/dateDisplay') return path.join(appRoot, 'src/utils/dateDisplay.ts').replaceAll('\\', '/')
    if (id === '@/utils/numberDisplay') return path.join(appRoot, 'src/utils/numberDisplay.ts').replaceAll('\\', '/')
    if (id === '@/views/project/shared/businessDisplay') return path.join(appRoot, 'src/views/project/shared/businessDisplay.ts').replaceAll('\\', '/')
    if (id === warningHintId || id === '@/views/project/shared/InventoryWarningRuleHint.vue') return warningHintId
    if (id.endsWith('/project/dashboard/index.vue')) return pageId
    return undefined
  },
  async load(id) {
    if (id === ids.vue) return vueBridge
    if (id === companyOverviewId) return 'export default { render: () => null, methods: { refresh() {} } }'
    if (id === ids.api) return [
      'export const ProjectDashboardApi = {',
      'getSummary: () => { globalThis.__pcDashboard.summaryCalls += 1; return globalThis.__pcDashboard.summary() },',
      'getProjectStatus: () => globalThis.__pcDashboard.status(),',
      'getProjectRank: () => globalThis.__pcDashboard.rank(),',
      'getReceiptTrend: () => globalThis.__pcDashboard.receipt(),',
      'getWarningList: () => globalThis.__pcDashboard.warning(),',
      'getOverdueProjects: () => globalThis.__pcDashboard.overdue(),',
      'getCostStructure: () => globalThis.__pcDashboard.cost()',
      '}'
    ].join('\n')
    if (id === ids.user) return 'export const useUserStore = () => ({ getPermissions: globalThis.__pcDashboard.permissions, getRoles: [] })'
    if (id === ids.router) return "export const useRouter = () => ({ hasRoute: name => name === 'ProjectMaterial', push: (target) => { globalThis.__pcDashboard.lastRoute = target } })"
    if (id === ids.panel) return [
      'import { defineComponent, h } from ' + JSON.stringify(ids.vue),
      "export default defineComponent({ props: ['title', 'loading', 'empty', 'emptyText'], setup(props, context) {",
      "return () => h('section', { class: 'dashboard-panel' }, [h('h2', props.title), context.slots.extra?.(), props.loading ? h('span', '正在更新') : props.empty ? h('span', props.emptyText) : context.slots.default?.()])",
      '} })'
    ].join('\n')
    if (id === ids.metric) return [
      'import { defineComponent, h } from ' + JSON.stringify(ids.vue),
      "export default defineComponent({ props: ['label', 'value', 'note'], setup(props) { return () => h('article', { class: 'metric-card' }, [h('span', props.label), h('strong', String(props.value)), h('p', props.note)]) } })"
    ].join('\n')
    if (id === ids.chart) return [
      "export const createStatusOptions = (value) => ({ chart: 'status', data: value?.statusDistributionList || [] })",
      "export const createReceiptOptions = (value) => ({ chart: 'receipt', data: value?.trendList || [] })",
      "export const createCostOptions = (value) => ({ chart: 'cost', data: value?.costTypeStructureList || [] })"
    ].join('\n')
    if (id === ids.format) return [
      'export const toNumber = (value) => Number(value) || 0',
      'export const formatMoney = (value) => String(value ?? 0)',
      "export const formatPercent = (value) => String(value ?? 0) + '%'",
      'export const getStatusLabel = (value) => value',
      'export const getWarningLabel = (value) => value'
    ].join('\n')
    if (id === pageId) return compilePage()
    if (id === warningHintId) return compilePage(warningHintFile)
    return undefined
  }
}

const host = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null } },
  createText(text) { return { type: '#text', text: String(text), props: {}, children: [], parent: null } },
  createComment(text) { return { type: '#comment', text, props: {}, children: [], parent: null } },
  setText(node, text) { node.text = String(text) },
  setElementText(element, text) { element.text = String(text) },
  parentNode(element) { return element.parent },
  nextSibling() { return null },
  querySelector() { return null },
  setScopeId() {},
  cloneNode(element) { return { ...element } },
  insertStaticContent() { return [] }
}
const Button = defineComponent({ inheritAttrs: false, props: { disabled: Boolean, loading: Boolean }, setup(props, context) { return () => h('button', { ...context.attrs, disabled: props.disabled, onClick: context.attrs.onClick }, context.slots.default?.()) } })
const Generic = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) } })
const Echart = defineComponent({ inheritAttrs: false, props: { options: { type: Object, default: () => ({}) } }, setup(props) { watch(() => props.options, (value) => globalThis.__pcDashboard.charts.push(value), { immediate: true }); return () => h('div', { 'data-chart': props.options.chart || 'chart' }) } })
const findNodes = (node, predicate) => { const result = []; const walk = (current) => { if (predicate(current)) result.push(current); for (const child of current.children || []) walk(child) }; walk(node); return result }
const text = (node) => { const result = []; const walk = (current) => { if (current.text) result.push(current.text); for (const child of current.children || []) walk(child) }; walk(node); return result.join(' ') }
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }
const mount = () => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'ElSkeleton', 'DashboardPanel', 'el-tooltip']) app.component(name, Generic)
  app.component('ElButton', Button); app.component('el-button', Button); app.component('Echart', Echart)
  app.config.errorHandler = (error) => { throw error }
  const root = { type: 'root', props: {}, children: [], parent: null }
  app.mount(root)
  return root
}

let server
let renderer
let page
before(async () => {
  globalThis.__pcDashboard = state
  server = await createServer({ appType: 'custom', configFile: false, mode: 'test', plugins: [virtualPlugin], root: appRoot, server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(host)
})
after(async () => { await server.close() })
beforeEach(() => resetState())

test('dashboard renders inventory warnings without a safety stock settings entry', async () => {
  state.warning = () => Promise.resolve({
    warningList: [{ materialId: '7', materialName: '低库存物料', safeStock: '2.3456', availableStock: '1.2345', warningLevel: 'high' }]
  })
  const root = mount()
  await flush()
  const hint = findNodes(root, (node) => node.type === 'button' && node.props.class === 'inventory-rule-hint')[0]
  assert.ok(hint)
  assert.match(hint.props['aria-label'], /可用库存 ≤ 安全库存 × 1\.3 即预警/)
  assert.match(hint.props['aria-label'], /高于 78 解除预警/)
  const settings = findNodes(root, (node) => node.type === 'button' && text(node) === '设置安全库存')[0]
  assert.equal(settings, undefined)
  assert.match(text(root), /低库存物料/)
  assert.match(text(root), /可用 1\.2345，安全库存 2\.3456/)
  assert.equal(findNodes(root, (node) => node.type === 'button' && /低库存物料/.test(text(node))).length, 0)
})

test('dashboard real SFC keeps chart data and successful sections when summary fails', async () => {
  state.summary = () => Promise.reject(new Error('summary failed'))
  const root = mount()
  await flush()
  assert.equal(findNodes(root, (node) => node.props.class === 'metric-card').length, 0)
  assert.match(text(root), /经营概览暂未更新/)
  assert.match(text(root), /项目状态/)
  assert.deepEqual(state.charts.map((item) => item.chart).filter(Boolean).sort(), ['cost', 'receipt', 'status'])
})

test('dashboard summary retry is single-flight and restores metric cards', async () => {
  const first = deferred(); const second = deferred()
  state.summary = () => state.summaryCalls === 1 ? first.promise : second.promise
  const root = mount()
  await flush(); first.reject(new Error('summary failed')); await flush()
  const retry = findNodes(root, (node) => node.type === 'button' && text(node).includes('重试经营概览'))[0]
  assert.ok(retry); retry.props.onClick?.(); retry.props.onClick?.()
  assert.equal(state.summaryCalls, 2)
  second.resolve({ projectCount: 3, inProgressProjectCount: 1, totalContractAmount: '900.00' })
  await flush()
  assert.equal(findNodes(root, (node) => node.props.class === 'metric-card').length, 4)
  assert.match(text(root), /项目总数 3/)
})

test('dashboard action controls remain available across reduced-motion and viewport hosts', async () => {
  for (const [width, reduced] of [[360, true], [1440, false]]) {
    globalThis.innerWidth = width
    globalThis.matchMedia = () => ({ matches: reduced, addEventListener() {}, removeEventListener() {} })
    const root = mount()
    await flush()
    assert.ok(findNodes(root, (node) => node.type === 'button' && text(node).includes('更新数据'))[0])
    assert.match(text(root), /查看项目台账/)
  }
})

test('dashboard compiled styles use shared UI tokens and reduce motion without the legacy opaque palette', () => {
  assert.match(state.styleText, /var\(--ui-(?:canvas|navy-950|gold-400|blue-600)/)
  assert.match(state.styleText, /@media \(prefers-reduced-motion: reduce\)/)
  assert.match(state.styleText, /animation-duration:\s*0\.01ms/)
  assert.doesNotMatch(state.styleText, /#(?:977134|efd59f)/i)
})
