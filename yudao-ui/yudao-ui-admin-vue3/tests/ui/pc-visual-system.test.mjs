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
const componentId = '\0pc-visual-echart'
const virtualIds = {
  vue: '@pc-visual-vue',
  echarts: '@pc-visual-echarts',
  lodash: '@pc-visual-lodash',
  wordcloud: '@pc-visual-wordcloud',
  markPoint: '@pc-visual-mark-point',
  markLine: '@pc-visual-mark-line',
  markArea: '@pc-visual-mark-area',
  appStore: '@pc-visual-app-store',
  propTypes: '@pc-visual-prop-types',
  is: '@pc-visual-is',
  design: '@pc-visual-design'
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
  const fs = require('node:fs')
  let source = fs.readFileSync(path.join(root, 'src/components/Echart/src/Echart.vue'), 'utf8')
  source = source
    .replace(
      '<script lang="ts" setup>',
      `<script lang="ts" setup>\nimport { computed, ref, unref, watch, onMounted, onBeforeUnmount, onActivated } from '${virtualIds.vue}'`
    )
    .replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
    .replaceAll("'@/plugins/echarts'", `'${virtualIds.echarts}'`)
    .replaceAll("'echarts'", `'${virtualIds.echarts}'`)
    .replaceAll("'lodash-es'", `'${virtualIds.lodash}'`)
    .replaceAll("'echarts-wordcloud'", `'${virtualIds.wordcloud}'`)
    .replaceAll("'echarts/lib/component/markPoint'", `'${virtualIds.markPoint}'`)
    .replaceAll("'echarts/lib/component/markLine'", `'${virtualIds.markLine}'`)
    .replaceAll("'echarts/lib/component/markArea'", `'${virtualIds.markArea}'`)
    .replaceAll("'@/store/modules/app'", `'${virtualIds.appStore}'`)
    .replaceAll("'@/utils/propTypes'", `'${virtualIds.propTypes}'`)
    .replaceAll("'@/utils/is'", `'${virtualIds.is}'`)
    .replaceAll("'@/hooks/web/useDesign'", `'${virtualIds.design}'`)

  const descriptor = compiler.parse(source, { filename: 'Echart.vue' }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: 'Echart.vue' })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: 'Echart.vue',
    id: 'Echart.vue',
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
}

const chartPlugin = {
  name: 'pc-visual-system-test-virtuals',
  resolveId(id) {
    if (id === componentId || Object.values(virtualIds).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === componentId) return compileComponent()
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.echarts) {
      return `
export default {
  init() {
    const chart = {
      setOption(options) { globalThis.__pcVisualChartOptions = options },
      resize() {}
    }
    globalThis.__pcVisualChart = chart
    return chart
  }
}`
    }
    if (id === virtualIds.lodash) return 'export const debounce = (fn) => fn'
    if (id === virtualIds.wordcloud || id === virtualIds.markPoint || id === virtualIds.markLine || id === virtualIds.markArea) return ''
    if (id === virtualIds.appStore) return 'export const useAppStore = () => ({ getIsDark: false })'
    if (id === virtualIds.propTypes) {
      return `
const chain = () => ({ def: (value) => value })
export const propTypes = { oneOfType: () => chain() }`
    }
    if (id === virtualIds.is) return 'export const isString = (value) => typeof value === "string"'
    if (id === virtualIds.design) return 'export const useDesign = () => ({ getPrefixCls: (name) => `v-${name}`, variables: { namespace: "v" } })'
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

let server
let component
let renderer
const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const mountComponent = (options) => {
  const value = ref(options)
  const wrapper = defineComponent({
    setup() { return { value } },
    render() { return h(component, { options: this.value }) }
  })
  const app = renderer.createApp(wrapper)
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { root: rootNode, vm: app.mount(rootNode), value }
}

test.before(async () => {
  globalThis.window = {
    addEventListener() {},
    removeEventListener() {},
    matchMedia() {
      return {
        matches: Boolean(globalThis.__pcVisualReducedMotion),
        addEventListener() {},
        removeEventListener() {}
      }
    }
  }
  globalThis.document = { getElementsByClassName: () => [] }
  server = await createServer({
    root,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [chartPlugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  component = (await server.ssrLoadModule(componentId)).default
  renderer = createRenderer(hostOperations)
})

test.after(async () => { await server?.close() })

test('EChart真实SFC使用统一业务色板，并在 reduced-motion 下关闭图表动画', async () => {
  globalThis.__pcVisualReducedMotion = false
  mountComponent({ series: [{ name: '项目', data: [1, 2] }] })
  await flush()

  assert.deepEqual(globalThis.__pcVisualChartOptions.color, ['#2878e8', '#c88a24', '#1f9d6a'])
  assert.equal(globalThis.__pcVisualChartOptions.textStyle.fontFamily, 'DIN Alternate, Inter, sans-serif')

  globalThis.__pcVisualReducedMotion = true
  mountComponent({ series: [{ name: '项目', data: [3, 4] }] })
  await flush()

  assert.equal(globalThis.__pcVisualChartOptions.animation, false)
  assert.equal(globalThis.__pcVisualChartOptions.animationDuration, 0)
  assert.equal(globalThis.__pcVisualChartOptions.animationDurationUpdate, 0)
})
