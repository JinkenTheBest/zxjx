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
const vueVirtualId = '@pc-mall-trend-vue'
const componentId = '\0pc-mall-trend-card'
const virtualIds = {
  vue: vueVirtualId,
  api: '@pc-mall-trend-api',
  utils: '@pc-mall-trend-utils',
  formatTime: '@pc-mall-trend-format-time',
  card: '@pc-mall-trend-card-title'
}
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compileComponent = () => {
  let source = require('node:fs').readFileSync(
    path.join(root, 'src/views/mall/home/components/TradeTrendCard.vue'),
    'utf8'
  )
  source = source
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { ref, reactive, onMounted } from '${vueVirtualId}'`
    )
    .replaceAll("'@/api/mall/statistics/trade'", `'${virtualIds.api}'`)
    .replaceAll("'@/utils'", `'${virtualIds.utils}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'@/components/Card'", `'${virtualIds.card}'`)

  const descriptor = compiler.parse(source, { filename: 'TradeTrendCard.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'TradeTrendCard.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'TradeTrendCard.vue',
    id: 'TradeTrendCard.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
    .replaceAll("'vue'", `'${vueVirtualId}'`)
    .replaceAll('"vue"', `"${vueVirtualId}"`)
}

const plugin = {
  name: 'pc-mall-trend-card-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compileComponent()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.api) {
      return `export const getOrderCountTrendComparison = (...args) => globalThis.__pcMallTrendApi.getOrderCountTrendComparison(...args)`
    }
    if (id === virtualIds.utils) return 'export const fenToYuan = (value) => Number(value) / 100'
    if (id === virtualIds.formatTime) return 'export const formatDate = (value) => String(value)'
    if (id === virtualIds.card) return 'export const CardTitle = { name: "CardTitle", render: () => null }'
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

const genericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', context.attrs, context.slots.default?.())
  }
})

const chartStub = defineComponent({
  inheritAttrs: false,
  props: { options: Object },
  setup(props) {
    globalThis.__pcMallTrendChartOptions = props.options
    return () => h('div')
  }
})

let server
let component
let renderer

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const mountComponent = () => {
  const app = renderer.createApp(component)
  for (const name of ['el-card', 'el-radio-group', 'el-radio-button']) app.component(name, genericStub)
  app.component('Echart', chartStub)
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
  component = (await server.ssrLoadModule(componentId)).default
  renderer = createRenderer(hostOperations)
})

test.after(async () => {
  await server?.close()
})

test('交易量趋势真实组件在初始查询和时间范围切换后同步图例系列', async () => {
  const responses = [
    [{ value: { date: '2026-08-01', orderPayPrice: 100, orderPayCount: 2 } }],
    [{
      reference: { orderPayPrice: 100, orderPayCount: 2 },
      value: { date: '2026-08-02', orderPayPrice: 200, orderPayCount: 4 }
    }]
  ]
  const calls = []
  globalThis.__pcMallTrendApi = {
    getOrderCountTrendComparison: async (...args) => {
      calls.push(args)
      return responses.shift()
    }
  }

  const mounted = mountComponent()
  await flush()
  assert.deepEqual(globalThis.__pcMallTrendChartOptions.legend.data, ['订单金额', '订单数量'])

  mounted.vm.$.setupState.timeRangeType = 7
  await mounted.vm.$.setupState.handleTimeRangeTypeChange()
  await flush()

  assert.equal(calls.length, 2)
  assert.deepEqual(globalThis.__pcMallTrendChartOptions.legend.data, [
    '上周金额',
    '本周金额',
    '上周数量',
    '本周数量'
  ])
})
