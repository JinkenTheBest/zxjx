import assert from 'node:assert/strict'
import test from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, ref } from 'vue'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const componentId = '\0pc-erp-time-summary-chart'
const virtualIds = {
  vue: '@pc-erp-time-summary-vue',
  formatTime: '@pc-erp-time-summary-format-time',
  card: '@pc-erp-time-summary-card',
  propTypes: '@pc-erp-time-summary-prop-types',
  echarts: '@pc-erp-time-summary-echarts'
}
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const compileComponent = () => {
  let source = require('node:fs').readFileSync(
    path.join(root, 'src/views/erp/home/components/TimeSummaryChart.vue'),
    'utf8'
  )
  source = source
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { reactive, watch } from '${virtualIds.vue}'`
    )
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'@/components/Card'", `'${virtualIds.card}'`)
    .replaceAll("'@/utils/propTypes'", `'${virtualIds.propTypes}'`)
    .replaceAll("'echarts'", `'${virtualIds.echarts}'`)

  const descriptor = compiler.parse(source, { filename: 'TimeSummaryChart.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'TimeSummaryChart.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'TimeSummaryChart.vue',
    id: 'TimeSummaryChart.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
    .replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const plugin = {
  name: 'pc-erp-time-summary-chart-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compileComponent()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.formatTime) return 'export const formatDate = (value) => String(value)'
    if (id === virtualIds.card) return 'export const CardTitle = { name: "CardTitle", render: () => null }'
    if (id === virtualIds.propTypes) {
      return `
const required = { required: true }
const chain = () => ({ def: () => chain(), isRequired: required })
export const propTypes = { string: chain(), object: chain() }`
    }
    if (id === virtualIds.echarts) return 'export const EChartsOption = {}'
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
    return () => {
      globalThis.__erpTimeSummaryOptions = props.options
      return h('div')
    }
  }
})

let server
let component
let renderer
const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const mountComponent = (initialValue = []) => {
  const value = ref(initialValue)
  const wrapper = defineComponent({
    setup() { return { value } },
    render() { return h(component, { title: '销售统计', value: this.value }) }
  })
  const app = renderer.createApp(wrapper)
  app.component('el-card', genericStub)
  app.component('CardTitle', genericStub)
  app.component('Echart', chartStub)
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { root: rootNode, vm: app.mount(rootNode), value }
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
test.after(async () => { await server?.close() })

test('ERP时段统计图真实组件把销售采购数据写入图表并响应value更新', async () => {
  const mounted = mountComponent()
  await flush()

  assert.deepEqual([...globalThis.__erpTimeSummaryOptions.dataset.source], [])

  const sales = [{ time: '09:00', price: 128.5 }]
  mounted.value.value = sales
  await flush()
  assert.deepEqual([...globalThis.__erpTimeSummaryOptions.dataset.source], sales)

  const purchases = [{ time: '10:00', price: 96.25 }]
  mounted.value.value = purchases
  await flush()
  assert.deepEqual([...globalThis.__erpTimeSummaryOptions.dataset.source], purchases)

  const updated = [{ time: '11:00', price: 77.75 }]
  mounted.value.value = updated
  await flush()
  assert.deepEqual([...globalThis.__erpTimeSummaryOptions.dataset.source], updated)
})
