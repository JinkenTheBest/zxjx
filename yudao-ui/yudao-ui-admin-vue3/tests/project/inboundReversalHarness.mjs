import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import ts from 'typescript'
import * as Vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'

const require = createRequire(import.meta.url)
const root = new URL('../../src/', import.meta.url)
export const W = '9007199254740993', D = '9007199254740994', A = '9007199254740995'
export const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no }); return { promise, resolve, reject } }
export const row = (overrides = {}) => ({ id: D, inboundNo: 'RK-很长的原单号-20261027-001', inboundType: 'purchase', status: 'confirmed', ...overrides })
export const application = (overrides = {}) => ({ id: A, sourceType: 'project_purchase_inbound', sourceDocumentId: D, sourceNo: row().inboundNo, warehouseId: W, warehouseName: '物料库', projectId: '11', reason: '本次申请原因', applicantUserId: '22', applicantUserName: '王库管', submitTime: '2026-10-27 10:20:00', processDefinitionKey: 'custom-flow', processInstanceId: 'flow-1', approvalStatus: 'processing', decisionUserId: null, decisionUserName: null, decisionReason: null, decisionTime: null, ...overrides })
export function moduleAt(file, dependencies = {}) {
  const output = ts.transpileModule(readFileSync(new URL(file, root), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }, reportDiagnostics: true })
  assert.deepEqual(output.diagnostics, [])
  const exports = {}
  new Function('require', 'exports', output.outputText)(id => { if (id in dependencies) return dependencies[id]; throw new Error(`Missing dependency: ${id}`) }, exports)
  return exports
}
export const warehouse = moduleAt('api/project/warehouse/index.ts', { '@/config/axios': {} })
const date = moduleAt('utils/dateDisplay.ts')
const business = moduleAt('views/project/shared/businessDisplay.ts')
export const Generic = Vue.defineComponent({ setup: (_, { slots }) => () => Vue.h('div', [slots.default?.(), slots.footer?.()]) })
const Alert = Vue.defineComponent({ props: ['title'], setup: p => () => Vue.h('div', { role: 'alert' }, p.title) })
const Table = Vue.defineComponent({ props: ['data'], setup(p, { slots }) { Vue.provide('rows', p); return () => Vue.h('div', slots.default?.()) } })
const Column = Vue.defineComponent({ props: ['prop'], setup(p, { slots }) { const table = Vue.inject('rows'); return () => Vue.h('div', (table?.data || []).map((r, i) => slots.default?.({ row: r, $index: i }) ?? String(r[p.prop] ?? ''))) } })
export function sfc(file, dependencies = {}, messages = []) {
  const { descriptor } = parse(readFileSync(new URL(file, root), 'utf8'))
  const script = compileScript(descriptor, { id: file, genDefaultAs: '__component' })
  const template = compileTemplate({ source: descriptor.template.content, filename: file, id: file, compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const output = ts.transpileModule(`${script.content}\n${template.code}\n__component.render = render; export default __component`, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }, reportDiagnostics: true })
  assert.deepEqual(output.diagnostics, [])
  const deps = { vue: { ...Vue, onMounted() {}, onBeforeUnmount() {} }, '@/api/project/warehouse': warehouse, '@/utils/dateDisplay': date, '@/views/project/shared/businessDisplay': business, ...dependencies }
  const exports = {}
  new Function('require', 'exports', 'ref', 'reactive', 'computed', 'onMounted', 'nextTick', 'useMessage', output.outputText)(id => {
    if (id in deps) return deps[id]
    if (id.endsWith('.vue')) return Generic
    throw new Error(`Missing dependency: ${id}`)
  }, exports, Vue.ref, Vue.reactive, Vue.computed, () => {}, Vue.nextTick,
  () => ({ success: text => messages.push(text), warning: text => messages.push(text), confirm: async () => true }))
  return exports.default
}
export async function render(component, state, props = {}) {
  component.setup = () => state
  const app = Vue.createSSRApp(component, props)
  for (const name of ['ContentWrap', 'Dialog', 'Pagination', 'Icon', 'el-form', 'el-form-item', 'el-input', 'el-button', 'el-tag', 'el-select', 'el-option', 'el-tabs', 'el-tab-pane', 'el-empty']) app.component(name, Generic)
  app.component('el-alert', Alert); app.component('el-table', Table); app.component('el-table-column', Column)
  app.directive('loading', {}); app.directive('hasPermi', {})
  return renderToString(app)
}
export function reversalApi(request) { return moduleAt('api/project/material/inboundReversal.ts', { '@/config/axios': request, '@/api/project/warehouse': warehouse }) }
export function dialog(options = {}) {
  const calls = [], messages = [], permissions = new Set(options.permissions ?? ['query', 'update'])
  const transport = {
    get: async request => { calls.push(['history', structuredClone(request)]); return [] },
    post: async request => { calls.push(['submit', structuredClone(request)]); return A },
    ...options.transport
  }
  const api = reversalApi(transport)
  const history = sfc('views/project/material/inbound/InboundReversalHistory.vue', { '@/api/project/material/inboundReversal': api })
  let uuid = 0
  const component = sfc('views/project/material/inbound/InboundReversalDialog.vue', {
    '@/api/project/material/inboundReversal': api,
    '@/utils': { generateUUID: () => `request-${++uuid}` },
    '@/utils/permission': { checkPermi: keys => keys.some(key => permissions.has(key.split(':').at(-1))) },
    './InboundReversalHistory.vue': history
  }, messages)
  const props = Vue.reactive({ warehouseId: W, refreshList: async () => true, ...options.props })
  const state = component.setup(props, { expose() {}, emit() {} })
  return { component, state, props, transport, calls, messages, permissions, api }
}
export { Vue }
