import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const vuePath = require.resolve('vue')
const vueExports = Object.keys(require(vuePath)).filter((name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default')
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const pagePrefix = '\0pc-operation-log-scoped-page:'
const virtualIds = {
  vue: '@pc-operation-log-scoped-vue',
  element: '@pc-operation-log-scoped-element',
  permission: '@pc-operation-log-scoped-permission',
  panel: '@pc-operation-log-scoped-panel',
  latest: '@pc-operation-log-scoped-latest',
  costApi: '@pc-operation-log-scoped-cost-api',
  materialApi: '@pc-operation-log-scoped-material-api',
  planApi: '@pc-operation-log-scoped-plan-api',
  processTaskApi: '@pc-operation-log-scoped-process-task-api',
  utils: '@pc-operation-log-scoped-utils',
  userStore: '@pc-operation-log-scoped-user-store',
  workApi: '@pc-operation-log-scoped-work-api',
  formatTime: '@pc-operation-log-scoped-format-time',
  costForm: '@pc-operation-log-scoped-cost-form',
  materialForm: '@pc-operation-log-scoped-material-form',
  planForm: '@pc-operation-log-scoped-plan-form',
  costActions: '@pc-operation-log-scoped-cost-actions',
  materialRules: '@pc-operation-log-scoped-material-rules',
  confirm: '@pc-operation-log-scoped-confirm',
  planActions: '@pc-operation-log-scoped-plan-actions',
  planDetail: '@pc-operation-log-scoped-plan-detail'
}
const planDetailFile = path.join(pcRoot, 'src/views/project/planApproval/PlanApprovalDetailDialog.vue')
const files = {
  cost: path.join(pcRoot, 'src/views/project/costApply/index.vue'),
  material: path.join(pcRoot, 'src/views/project/materialRequisition/index.vue'),
  plan: path.join(pcRoot, 'src/views/project/planApproval/index.vue'),
  work: path.join(pcRoot, 'src/views/project/workReport/index.vue')
}

const compilePage = async (filename, kind) => {
  let source = await readFile(filename, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, watch, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  const replacements = {
    '@/utils/permission': virtualIds.permission,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latest,
    '@/utils/formatTime': virtualIds.formatTime,
    './CostApplyForm.vue': virtualIds.costForm,
    './costApplyActions.mjs': virtualIds.costActions,
    '@/api/project/costApply': virtualIds.costApi,
    '@/api/project/materialRequisition': virtualIds.materialApi,
    './MaterialRequisitionForm.vue': virtualIds.materialForm,
    './materialRequisitionRules.mjs': virtualIds.materialRules,
    '@/views/project/shared/confirmProjectAction.mjs': virtualIds.confirm,
    '@/api/project/planApproval': virtualIds.planApi,
    './PlanApprovalDetailDialog.vue': virtualIds.planDetail,
    '@/api/project/processTask': virtualIds.processTaskApi,
    '@/utils': virtualIds.utils,
    '@/store/modules/user': virtualIds.userStore,
    '@/api/project/workReport': virtualIds.workApi,
    './PlanApprovalForm.vue': virtualIds.planForm,
    './planApprovalActions.mjs': virtualIds.planActions,
    "'@/views/project/shared/ProjectOperationLogPanel.vue'": `'${virtualIds.panel}'`
  }
  for (const [from, to] of Object.entries(replacements)) {
    source = source.replaceAll(from.startsWith("'") ? from : `'${from}'`, from.startsWith("'") ? to : `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: filename })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const compilePlanDetail = async () => {
  const filename = planDetailFile
  let source = await readFile(filename, 'utf8')
  const replacements = {
    '@/api/project/planApproval': virtualIds.planApi,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latest,
    "'@/views/project/shared/ProjectOperationLogPanel.vue'": `'${virtualIds.panel}'`
  }
  for (const [from, to] of Object.entries(replacements)) {
    source = source.replaceAll(from.startsWith("'") ? from : `'${from}'`, from.startsWith("'") ? to : `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: filename })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-operation-log-scoped-pages-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    for (const file of Object.values(files)) if (id.endsWith(path.basename(path.dirname(file)) + '/index.vue')) return pagePrefix + file
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) return 'export const useMessage = () => ({ success() {}, warning() {}, error() {}, confirm: async () => true })'
    if (id === virtualIds.permission) return 'export const checkPermi = () => true'
    if (id === virtualIds.panel) {
      return `import { defineComponent, h, watch } from '${virtualIds.vue}'
export default defineComponent({ props: { scope: Object }, setup(props) {
  const record = () => { if (props.scope) globalThis.__operationLogScopes.push({ ...props.scope }) }
  watch(() => props.scope, record, { immediate: true, deep: true })
  return () => h('section', { 'data-operation-log': props.scope?.objectCode })
} })`
    }
    if (id === virtualIds.latest) return `export const createLatestRequest = () => { let latest = 0; return async ({ request, args, onStart, onSuccess, onError, onFinish }) => { const requestId = ++latest; onStart(); try { const value = await request(...args); if (requestId === latest) onSuccess(value) } catch (error) { if (requestId === latest) onError(error) } finally { if (requestId === latest) onFinish() } } }`
    if (id === virtualIds.formatTime) return 'export const dateFormatter = () => ""'
    if (id === virtualIds.confirm) return 'export const confirmProjectAction = async () => true'
    if (id === virtualIds.costApi) return `export const ProjectCostApplyApi = { getCostApplyPage: async () => ({ list: [], total: 0 }), getCostApply: async (id) => globalThis.__scopedDetailPending ?? ({ id: id + 1000, projectId: 11 }), getCostApplyVersionChain: async () => [], submitCostApply: async () => {}, deleteCostApply: async () => {} }`
    if (id === virtualIds.materialApi) return `export const ProjectMaterialRequisitionApi = { getRequisitionPage: async () => ({ list: [], total: 0 }), getRequisition: async (id) => globalThis.__materialDetailRequests?.[id] ?? ({ id: id + 1000, projectId: 21, items: [] }), getVersionChain: async () => [], submitRequisition: async () => {}, deleteRequisition: async () => {} }`
    if (id === virtualIds.planApi) return `export const ProjectPlanApprovalApi = { getPlanPage: async () => ({ list: [], total: 0 }), getPlan: async (id) => ({ id: id + 1000, projectId: 31 }), submitPlan: async () => {}, withdrawPlan: async () => {} }`
    if (id === virtualIds.processTaskApi) return `export const ProjectProcessTaskApi = { getProcessTask: async (id) => ({ id, projectId: 41, status: 'in_progress', ownerUserId: '1' }) }`
    if (id === virtualIds.utils) return 'export const generateUUID = () => "test-uuid"'
    if (id === virtualIds.userStore) return `export const useUserStore = () => ({ getUser: { id: '1', deptId: '2' } })`
    if (id === virtualIds.workApi) return `export const ProjectWorkReportApi = { getWorkReportPage: async () => ({ list: [], total: 0 }), getWorkReport: async (id) => globalThis.__workDetailRequests?.[id] ?? globalThis.__workDetailPending ?? ({ id: id + 1000, projectId: 41 }), createWorkReport: async () => {} }`
    if (id === virtualIds.costForm) return `import { defineComponent } from '${virtualIds.vue}'; export default defineComponent({})`
    if (id === virtualIds.materialForm) return `import { defineComponent } from '${virtualIds.vue}'; export default defineComponent({})`
    if (id === virtualIds.planForm) return `import { defineComponent } from '${virtualIds.vue}'; export default defineComponent({})`
    if (id === virtualIds.planDetail) return compilePlanDetail()
    if (id === virtualIds.costActions) return `export const canChangeCostApply = () => false; export const canUseDraftActions = () => false; export const formatCostAmount = (value) => value; export const runCostApplyAction = async () => {}`
    if (id === virtualIds.materialRules) return `export const createAtomicActionLock = () => ({ startSession: () => 1, isCurrent: () => true, run: async ({ action }) => action() }); export const getRequisitionActions = () => ({})`
    if (id === virtualIds.planActions) return `export const createFormSessionGuard = () => ({ startSession: () => 1, invalidate() {}, isActive: () => true }); export const isPlanActionAllowed = () => false; export const runConfirmedPlanAction = async () => false; export const runSessionMutation = async () => {}; export const withdrawPlanWithConfirmation = async () => false`
    if (id.startsWith(pagePrefix)) return compilePage(id.slice(pagePrefix.length), id.includes('/costApply/') ? 'cost' : id.includes('/materialRequisition/') ? 'material' : id.includes('/workReport/') ? 'work' : 'plan')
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
const GenericStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) } })
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  emits: ['update:modelValue', 'closed'],
  setup(props, context) {
    const instance = {
      closeStart: () => {
        context.attrs.onClose?.()
        context.emit('update:modelValue', false)
      },
      closeEnd: () => context.emit('closed')
    }
    globalThis.__dialogInstances.push(instance)
    return () => props.modelValue ? h('div', context.attrs, context.slots.default?.()) : null
  }
})
const ButtonStub = defineComponent({ inheritAttrs: false, setup(_props, context) { return () => h('button', context.attrs, context.slots.default?.()) } })
const TableStub = defineComponent({ props: { data: { type: Array, default: () => [] } }, setup(props, context) { return () => h('div', props.data.map((row) => context.slots.default?.({ row }))) } })
const ColumnStub = defineComponent({ setup(_props, context) { return () => context.slots.default?.({ row: globalThis.__currentRow }) } })
let server
let renderer
let pages
before(async () => {
  server = await createServer({ root: pcRoot, appType: 'custom', configFile: false, mode: 'test', plugins: [virtualPlugin], server: { middlewareMode: true }, optimizeDeps: { noDiscovery: true } })
  pages = {}
  for (const [kind, file] of Object.entries(files)) pages[kind] = (await server.ssrLoadModule(pagePrefix + file)).default
  renderer = createRenderer(hostOperations)
})
after(async () => { await server?.close() })
const mount = (page) => {
  globalThis.__dialogInstances = []
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Pagination', 'Icon', 'ElAlert', 'ElForm', 'ElFormItem', 'ElInput', 'ElInputNumber', 'ElSelect', 'ElOption', 'ElDescriptions', 'ElDescriptionsItem', 'ElDivider', 'ElTableColumn', 'ElTag', 'ElRow', 'ElCol', 'ElLink']) app.component(name, GenericStub)
  app.component('Dialog', DialogStub); app.component('dialog', DialogStub); app.component('ElButton', ButtonStub); app.component('el-button', ButtonStub)
  app.component('ElTable', TableStub); app.component('el-table', TableStub); app.component('el-table-column', ColumnStub)
  app.directive('loading', {}); app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { root, vm: app.mount(root) }
}
const flush = async () => { await new Promise((resolve) => setTimeout(resolve, 0)); await nextTick() }

test('cost, material, plan and work-report detail pages mount object-scoped operation logs', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  const cost = mount(pages.cost)
  const material = mount(pages.material)
  const plan = mount(pages.plan)
  const work = mount(pages.work)
  await flush(); await flush()
  await cost.vm.$.setupState.openDetail(101)
  await material.vm.$.setupState.openDetail(201)
  await plan.vm.$.setupState.openDetail(301)
  await work.vm.$.setupState.openDetail(401)
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [
    { type: 'object', projectId: 11, objectCode: 'project_cost_apply', bizId: 1101 },
    { type: 'object', projectId: 21, objectCode: 'project_material_requisition', bizId: 1201 },
    { type: 'object', projectId: 31, objectCode: 'project_plan_approval', bizId: 1301 },
    { type: 'object', projectId: 41, objectCode: 'project_work_report', bizId: 1401 }
  ])
})

test('object operation logs do not require an independent query operation permission', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  const cost = mount(pages.cost)
  const material = mount(pages.material)
  const plan = mount(pages.plan)
  const work = mount(pages.work)
  await flush(); await flush()
  await cost.vm.$.setupState.openDetail(101)
  await material.vm.$.setupState.openDetail(201)
  await plan.vm.$.setupState.openDetail(301)
  await work.vm.$.setupState.openDetail(401)
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [
    { type: 'object', projectId: 11, objectCode: 'project_cost_apply', bizId: 1101 },
    { type: 'object', projectId: 21, objectCode: 'project_material_requisition', bizId: 1201 },
    { type: 'object', projectId: 31, objectCode: 'project_plan_approval', bizId: 1301 },
    { type: 'object', projectId: 41, objectCode: 'project_work_report', bizId: 1401 }
  ])
})

test('work-report detail closing invalidates the pending operation-log scope immediately', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolveDetail
  const pending = new Promise((resolve) => { resolveDetail = resolve })
  globalThis.__workDetailPending = pending
  const work = mount(pages.work)
  await flush()
  const pendingOpen = work.vm.$.setupState.openDetail(401)
  await flush()
  const dialog = globalThis.__dialogInstances[0]
  dialog.closeStart()
  resolveDetail({ id: 1401, projectId: 41 })
  await pendingOpen
  await flush()
  assert.equal(work.vm.$.setupState.detail, undefined)
  assert.deepEqual(globalThis.__operationLogScopes, [])
  dialog.closeEnd()
})

test('work-report detail switching keeps only the newest response scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolve401
  let resolve402
  globalThis.__workDetailRequests = {
    401: new Promise((resolve) => { resolve401 = () => resolve({ id: 1401, projectId: 41 }) }),
    402: new Promise((resolve) => { resolve402 = () => resolve({ id: 1402, projectId: 42 }) })
  }
  const work = mount(pages.work)
  await flush()
  const first = work.vm.$.setupState.openDetail(401)
  const second = work.vm.$.setupState.openDetail(402)
  resolve402()
  resolve401()
  await Promise.all([first, second])
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [{
    type: 'object', projectId: 42, objectCode: 'project_work_report', bizId: 1402
  }])
})

test('closing a scoped detail clears its pending operation-log scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolveDetail
  const pending = new Promise((resolve) => { resolveDetail = resolve })
  globalThis.__scopedDetailPending = pending
  const cost = mount(pages.cost)
  await flush()
  const pendingOpen = cost.vm.$.setupState.openDetail(101)
  await flush()
  const dialog = globalThis.__dialogInstances[0]
  dialog.closeStart()
  resolveDetail({ id: 1101, projectId: 11 })
  await pendingOpen
  await flush()
  assert.equal(cost.vm.$.setupState.detail, undefined)
  assert.deepEqual(globalThis.__operationLogScopes, [])
  dialog.closeEnd()
})

test('material detail switching keeps only the newest object log scope', async () => {
  globalThis.__pagePermissions = []
  globalThis.__operationLogScopes = []
  let resolve201
  let resolve202
  globalThis.__materialDetailRequests = {
    201: new Promise((resolve) => { resolve201 = () => resolve({ id: 1201, projectId: 21, items: [] }) }),
    202: new Promise((resolve) => { resolve202 = () => resolve({ id: 1202, projectId: 22, items: [] }) })
  }
  const material = mount(pages.material)
  await flush()
  const first = material.vm.$.setupState.openDetail(201)
  const second = material.vm.$.setupState.openDetail(202)
  resolve202()
  resolve201()
  await Promise.all([first, second])
  await flush()
  assert.deepEqual(globalThis.__operationLogScopes, [{
    type: 'object', projectId: 22, objectCode: 'project_material_requisition', bizId: 1202
  }])
})
