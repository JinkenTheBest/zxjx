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
const vueExports = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const pageId = '\0pc-bpm-simple-model-design'
const ids = { vue: '@pc-bpm-simple-vue', designer: '@pc-bpm-simple-designer' }

const compilePage = () => {
  let source = require('node:fs').readFileSync(path.join(root, 'src/views/bpm/simple/SimpleModelDesign.vue'), 'utf8')
  source = source.replace('<script setup lang="ts">', `<script setup lang="ts">\nimport { ref } from '${ids.vue}'`)
    .replaceAll("'@/components/SimpleProcessDesignerV2/src/'", `'${ids.designer}'`)
  const descriptor = compiler.parse(source, { filename: 'SimpleModelDesign.vue' }).descriptor
  const script = compiler.compileScript(descriptor, { id: 'SimpleModelDesign.vue' })
  const template = compiler.compileTemplate({ source: descriptor.template.content, filename: 'SimpleModelDesign.vue', id: 'SimpleModelDesign.vue', compilerOptions: { bindingMetadata: script.bindings } })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(`${compiler.rewriteDefault(script.content, '__sfc_main', ['typescript'])}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`, { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }).outputText.replaceAll("'vue'", `'${ids.vue}'`).replaceAll('"vue"', `"${ids.vue}"`)
}
const vueBridge = ["import { createRequire } from 'node:module'", `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`, ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)].join('\n')
const plugin = {
  name: 'pc-bpm-simple-model-design-test',
  resolveId(id) { return id === pageId || Object.values(ids).includes(id) ? id : undefined },
  load(id) {
    if (id === pageId) return compilePage()
    if (id === ids.vue) return vueBridge
    if (id === ids.designer) return `export const SimpleProcessDesigner = globalThis.__simpleDesigner`
  }
}
const ops = {
  patchProp(el, key, _old, value) { el.props[key] = value },
  insert(el, parent) { el.parent = parent; parent.children.push(el) }, remove() {},
  createElement(type) { return { type, props: {}, children: [], parent: null } }, createText(text) { return { type: '#text', text, children: [], parent: null } }, createComment(text) { return { type: '#comment', text, children: [], parent: null } },
  setText() {}, setElementText() {}, parentNode(el) { return el.parent }, nextSibling() { return null }, querySelector() { return null }, setScopeId() {}, cloneNode(node) { return { ...node } }, insertStaticContent() { return [] }
}
let server
let page
let receivedProps
let emitSuccess
globalThis.__simpleDesigner = defineComponent({
  props: { modelFormId: Number, modelFormType: Number, startUserIds: Array, startDeptIds: Array },
  setup(props, { emit }) { receivedProps = { ...props }; emitSuccess = (value) => emit('success', value); return () => h('div') }
})
test.before(async () => {
  server = await createServer({ root, appType: 'custom', configFile: false, plugins: [plugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  page = (await server.ssrLoadModule(pageId)).default
})
test.after(async () => { await server?.close() })

test('简易流程设计页透传设计器参数并仅上抛 truthy success payload', async () => {
  const emitted = []
  const app = createRenderer(ops).createApp(page, { modelFormId: 12, modelFormType: 3, startUserIds: [7], startDeptIds: [8] })
  app.component('ContentWrap', defineComponent({ setup(_p, { slots }) { return () => h('div', slots.default?.()) } }))
  app.mount({ type: 'root', props: {}, children: [], parent: null })
  await nextTick()
  assert.deepEqual(receivedProps, { modelFormId: 12, modelFormType: 3, startUserIds: [7], startDeptIds: [8] })
  app._instance.emit = (event, value) => emitted.push([event, value])
  emitSuccess({ nodes: 1 })
  emitSuccess(null)
  assert.deepEqual(emitted, [['success', { nodes: 1 }]])
})
