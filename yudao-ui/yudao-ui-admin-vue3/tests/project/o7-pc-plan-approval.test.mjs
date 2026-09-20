import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, inject, nextTick, provide } from 'vue'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const importActions = () =>
  import(
    `${pathToFileURL(resolve(pcRoot, 'src/views/project/planApproval/planApprovalActions.mjs')).href}?t=${Date.now()}`
  )

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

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
const planPagePrefix = '\0pc-plan-approval-page:'
const planPageFile = resolve(pcRoot, 'src/views/project/planApproval/index.vue')
const planDetailFile = resolve(
  pcRoot,
  'src/views/project/planApproval/PlanApprovalDetailDialog.vue'
)
const planFormFile = resolve(pcRoot, 'src/views/project/planApproval/PlanApprovalForm.vue')
const planVirtualIds = {
  vue: '@pc-plan-approval-vue',
  element: '@pc-plan-approval-element',
  api: '@pc-plan-approval-api',
  permission: '@pc-plan-approval-permission',
  latest: '@pc-plan-approval-latest',
  panel: '@pc-plan-approval-panel',
  form: '@pc-plan-approval-form',
  detail: '@pc-plan-approval-detail',
  actions: '@pc-plan-approval-actions'
}

const compilePlanPage = async () => {
  let source = await readFile(planPageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, watch, onMounted, nextTick } from '${planVirtualIds.vue}'\nimport { useMessage } from '${planVirtualIds.element}'`
  )
  const replacements = {
    '@/api/project/planApproval': planVirtualIds.api,
    '@/utils/permission': planVirtualIds.permission,
    '@/views/project/foundation/latestRequest.mjs': planVirtualIds.latest,
    './PlanApprovalDetailDialog.vue': planVirtualIds.detail,
    './PlanApprovalForm.vue': planVirtualIds.form,
    './planApprovalActions.mjs': planVirtualIds.actions
  }
  for (const [from, to] of Object.entries(replacements)) {
    source = source.replaceAll(
      from.startsWith("'") ? from : `'${from}'`,
      from.startsWith("'") ? to : `'${to}'`
    )
  }
  const descriptor = compiler.parse(source, { filename: planPageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: planPageFile })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: planPageFile,
    id: planPageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts
    .transpileModule(
      `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${planVirtualIds.vue}'`)
    .replaceAll('"vue"', `"${planVirtualIds.vue}"`)
}

const compilePlanDetail = async () => {
  let source = await readFile(planDetailFile, 'utf8')
  const replacements = {
    '@/api/project/planApproval': planVirtualIds.api,
    '@/views/project/foundation/latestRequest.mjs': planVirtualIds.latest,
    "'@/views/project/shared/ProjectOperationLogPanel.vue'": `'${planVirtualIds.panel}'`
  }
  for (const [from, to] of Object.entries(replacements)) {
    source = source.replaceAll(
      from.startsWith("'") ? from : `'${from}'`,
      from.startsWith("'") ? to : `'${to}'`
    )
  }
  const descriptor = compiler.parse(source, { filename: planDetailFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: planDetailFile })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: planDetailFile,
    id: planDetailFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts
    .transpileModule(
      `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${planVirtualIds.vue}'`)
    .replaceAll('"vue"', `"${planVirtualIds.vue}"`)
}

const compilePlanForm = async () => {
  let source = await readFile(planFormFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, watch, nextTick } from '${planVirtualIds.vue}'\nimport { useMessage } from '${planVirtualIds.element}'`
  )
  const replacements = {
    '@/api/project/planApproval': planVirtualIds.api,
    '@/views/project/foundation/latestRequest.mjs': planVirtualIds.latest,
    './planApprovalActions.mjs': planVirtualIds.actions
  }
  for (const [from, to] of Object.entries(replacements)) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: planFormFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: planFormFile })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: planFormFile,
    id: planFormFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts
    .transpileModule(
      `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${planVirtualIds.vue}'`)
    .replaceAll('"vue"', `"${planVirtualIds.vue}"`)
}

const planVirtualPlugin = {
  name: 'pc-plan-approval-page-test-virtuals',
  resolveId(id) {
    if (Object.values(planVirtualIds).includes(id)) return id
    if (id.endsWith('/planApproval/index.vue')) return planPagePrefix + planPageFile
    return undefined
  },
  async load(id) {
    if (id === planVirtualIds.vue) return vueBridge
    if (id === planVirtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__planMessages.success(message),
        warning: (message) => globalThis.__planMessages.warning(message),
        error: (message) => globalThis.__planMessages.error(message),
        confirm: (message) => globalThis.__planMessages.confirm(message)
      })`
    }
    if (id === planVirtualIds.api) {
      return `export const ProjectPlanApprovalApi = {
        getPlanPage: (params) => globalThis.__planApi.getPlanPage(params),
        getPlan: (id) => globalThis.__planApi.getPlan(id),
        createPlan: (data) => globalThis.__planApi.createPlan(data),
        updatePlan: (data) => globalThis.__planApi.updatePlan(data),
        submitPlan: (data) => globalThis.__planApi.submitPlan(data),
        withdrawPlan: (id, reason) => globalThis.__planApi.withdrawPlan(id, reason),
        cancelPlan: (id, reason) => globalThis.__planApi.cancelPlan(id, reason)
      }`
    }
    if (id === planVirtualIds.permission)
      return 'export const checkPermi = (permissions) => globalThis.__planPermissions?.includes(permissions[0]) ?? false'
    if (id === planVirtualIds.latest)
      return `export const createLatestRequest = () => { let latest = 0; return async ({ request, args, onStart, onSuccess, onError, onFinish }) => { const requestId = ++latest; onStart(); try { const value = await request(...args); if (requestId === latest) onSuccess(value) } catch (error) { if (requestId === latest) onError(error) } finally { if (requestId === latest) onFinish() } } }`
    if (id === planVirtualIds.panel)
      return `import { defineComponent, h, watch } from '${planVirtualIds.vue}'; export default defineComponent({ props: { scope: Object }, setup(props) { watch(() => props.scope, (scope) => { if (scope) globalThis.__planScopes.push({ ...scope }) }, { immediate: true, deep: true }); return () => h('section', { 'data-operation-log': props.scope?.objectCode }) } })`
    if (id === planVirtualIds.form) return compilePlanForm()
    if (id === planVirtualIds.detail) return compilePlanDetail()
    if (id === planVirtualIds.actions)
      return readFile(
        resolve(pcRoot, 'src/views/project/planApproval/planApprovalActions.mjs'),
        'utf8'
      )
    if (id.startsWith(planPagePrefix)) return compilePlanPage()
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) {
    element.props[key] = next
  },
  insert(element, parent) {
    element.parent = parent
    parent.children.push(element)
  },
  remove(element) {
    if (element?.parent)
      element.parent.children = element.parent.children.filter((child) => child !== element)
  },
  createElement(type) {
    return { type, props: {}, children: [], parent: null }
  },
  createText(text) {
    return { type: '#text', text: String(text), children: [], parent: null }
  },
  createComment(text) {
    return { type: '#comment', text, children: [], parent: null }
  },
  setText(node, text) {
    node.text = String(text)
  },
  setElementText(element, text) {
    element.text = String(text)
  },
  parentNode(element) {
    return element.parent
  },
  nextSibling() {
    return null
  },
  querySelector() {
    return null
  },
  setScopeId() {},
  cloneNode(node) {
    return { ...node }
  },
  insertStaticContent() {
    return []
  }
}

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      clearValidate() {},
      resetFields() {},
      validate: async () => true
    })
    return () => h('div', context.attrs, context.slots.default?.())
  }
})
const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('button', context.attrs, context.slots.default?.())
  }
})
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) {
    return () => (props.modelValue ? h('div', context.attrs, context.slots.default?.()) : null)
  }
})
const planRowKey = Symbol('plan-row')
const PlanRowStub = defineComponent({
  props: { row: { type: Object, required: true } },
  setup(props, context) {
    provide(planRowKey, props.row)
    return () => h('div', context.slots.default?.())
  }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () =>
      h(
        'div',
        props.data.map((row) =>
          h(
            PlanRowStub,
            { row },
            {
              default: context.slots.default
            }
          )
        )
      )
  }
})
const ColumnStub = defineComponent({
  setup(_props, context) {
    return () => context.slots.default?.({ row: inject(planRowKey) })
  }
})
const collectText = (node) => {
  const text = []
  const walk = (current) => {
    if (current.text) text.push(current.text)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return text.join(' ')
}
const findNodes = (node, predicate) => {
  const matches = []
  const walk = (current) => {
    if (predicate(current)) matches.push(current)
    for (const child of current.children || []) walk(child)
  }
  walk(node)
  return matches
}
const findComponentInstance = (vnode, predicate) => {
  if (!vnode) return undefined
  if (vnode.component) {
    if (predicate(vnode.component)) return vnode.component
    const nested = findComponentInstance(vnode.component.subTree, predicate)
    if (nested) return nested
  }
  if (Array.isArray(vnode.children)) {
    for (const child of vnode.children) {
      const nested = findComponentInstance(child, predicate)
      if (nested) return nested
    }
  }
  return undefined
}
let planServer
let planPage
let planRenderer
before(async () => {
  planServer = await createServer({
    root: pcRoot,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [planVirtualPlugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  planPage = (await planServer.ssrLoadModule(planPagePrefix + planPageFile)).default
  planRenderer = createRenderer(hostOperations)
})
after(async () => {
  await planServer?.close()
})
const mountPlanPage = () => {
  const app = planRenderer.createApp(planPage)
  for (const name of [
    'ContentWrap',
    'Pagination',
    'Icon',
    'ElAlert',
    'ElForm',
    'ElFormItem',
    'ElInput',
    'ElInputNumber',
    'ElSelect',
    'ElOption',
    'ElDescriptions',
    'ElDescriptionsItem',
    'ElTag',
    'ElLink',
    'UploadFile'
  ])
    app.component(name, GenericStub)
  app.component('Dialog', DialogStub)
  app.component('dialog', DialogStub)
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.component('ElTable', TableStub)
  app.component('el-table', TableStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('el-table-column', ColumnStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { root, vm: app.mount(root) }
}
const flushPlan = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const readBlock = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.notEqual(start, -1, `missing block start: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.notEqual(end, -1, `missing block end: ${endToken}`)
  return source.slice(start, end)
}

const createDeferred = () => {
  let resolvePromise
  let rejectPromise
  const promise = new Promise((resolve, reject) => {
    resolvePromise = resolve
    rejectPromise = reject
  })
  return { promise, resolve: resolvePromise, reject: rejectPromise }
}

test('seed resolves the canonical O7 plan approval page', async () => {
  const seed = await readProjectFile('db/seed.sql')

  assert.ok(seed.includes("'project/planApproval/index'"))
  assert.ok(seed.includes("'project:plan-approval:query'"))
})

test('plan approval API forwards typed payloads to the backend contract', async () => {
  const source = await readPcFile('src/api/project/planApproval/index.ts')

  assertTokens(source, [
    'ProjectPlanApprovalPageReqVO extends PageParam',
    'ProjectPlanApprovalSaveReqVO',
    'ProjectPlanApprovalSubmitReqVO',
    'ProjectPlanApprovalVO',
    'getPlanPage',
    'request.get<PageResult<ProjectPlanApprovalVO[]>>',
    "url: '/project/plan-approval/page'",
    'params',
    'getPlan:',
    "url: '/project/plan-approval/get'",
    'params: { id }',
    'createPlan:',
    "url: '/project/plan-approval/create', data",
    'updatePlan:',
    "url: '/project/plan-approval/update', data",
    'submitPlan:',
    "url: '/project/plan-approval/submit', data",
    'cancelPlan:',
    "url: '/project/plan-approval/cancel'",
    'params: { id, reason }',
    'withdrawPlan:',
    "url: '/project/plan-approval/withdraw'",
    'params: { id, reason }'
  ])
  assert.match(source, /createPlan:[\s\S]*?request\.post/)
  assert.match(source, /updatePlan:[\s\S]*?request\.put/)
  assert.match(source, /submitPlan:[\s\S]*?request\.post/)
  assert.match(source, /cancelPlan:[\s\S]*?request\.post/)
  assert.match(source, /withdrawPlan:[\s\S]*?request\.post/)
})

test('plan action rules match the backend draft and processing transitions', async () => {
  const { isPlanActionAllowed } = await importActions()

  assert.equal(isPlanActionAllowed('draft', 'edit'), true)
  assert.equal(isPlanActionAllowed('draft', 'submit'), true)
  assert.equal(isPlanActionAllowed('draft', 'cancel'), true)
  assert.equal(isPlanActionAllowed('draft', 'withdraw'), false)
  assert.equal(isPlanActionAllowed('submitted', 'cancel'), false)
  assert.equal(isPlanActionAllowed('submitted', 'withdraw'), true)
  assert.equal(isPlanActionAllowed('processing', 'withdraw'), true)
  assert.equal(isPlanActionAllowed('processing', 'edit'), false)
  assert.equal(isPlanActionAllowed('approved', 'submit'), false)
  assert.equal(isPlanActionAllowed('rejected', 'edit'), false)
  assert.equal(isPlanActionAllowed('withdrawn', 'withdraw'), false)
  assert.equal(isPlanActionAllowed('approved', 'cancel'), false)
})

test('confirmed plan action treats only dialog cancel and close as no-op', async () => {
  const { runConfirmedPlanAction } = await importActions()
  let requests = 0

  for (const cancellation of ['cancel', 'close']) {
    const result = await runConfirmedPlanAction({
      confirm: async () => Promise.reject(cancellation),
      content: '确认提交',
      request: async () => {
        requests += 1
      }
    })
    assert.equal(result, false)
  }
  assert.equal(requests, 0)

  const unknownError = new Error('dialog unavailable')
  await assert.rejects(
    runConfirmedPlanAction({
      confirm: async () => Promise.reject(unknownError),
      content: '确认提交',
      request: async () => undefined
    }),
    unknownError
  )
})

test('confirmed plan action propagates request failures and reports success only afterwards', async () => {
  const { runConfirmedPlanAction } = await importActions()
  const requestError = new Error('submit rejected')

  await assert.rejects(
    runConfirmedPlanAction({
      confirm: async () => undefined,
      content: '确认提交',
      request: async () => Promise.reject(requestError)
    }),
    requestError
  )

  for (const result of [undefined, null, false]) {
    const unsuccessfulCalls = []
    const unsuccessfulResult = await runConfirmedPlanAction({
      confirm: async () => undefined,
      content: '确认提交',
      request: async () => result,
      onUnsuccessful: () => unsuccessfulCalls.push('unsuccessful')
    })
    assert.equal(unsuccessfulResult, false)
    assert.deepEqual(unsuccessfulCalls, ['unsuccessful'])
  }

  const calls = []
  const result = await runConfirmedPlanAction({
    confirm: async (content) => calls.push(['confirm', content]),
    content: '确认提交计划 JH-001',
    request: async () => {
      calls.push(['request'])
      return true
    }
  })
  assert.equal(result, true)
  assert.deepEqual(calls, [['confirm', '确认提交计划 JH-001'], ['request']])
})

test('withdraw blocks blank reasons and forwards the trimmed reason after confirmation', async () => {
  const { withdrawPlanWithConfirmation } = await importActions()
  const calls = []
  const plan = { id: 18, planNo: 'JH-018' }

  const blankResult = await withdrawPlanWithConfirmation({
    plan,
    reason: '   ',
    warn: (message) => calls.push(['warn', message]),
    confirm: async () => calls.push(['unexpected-confirm']),
    request: async () => calls.push(['unexpected-request'])
  })
  assert.equal(blankResult, false)
  assert.deepEqual(calls, [['warn', '撤回原因不能为空']])

  calls.length = 0
  const result = await withdrawPlanWithConfirmation({
    plan,
    reason: '  采购计划调整  ',
    warn: (message) => calls.push(['warn', message]),
    confirm: async (content) => calls.push(['confirm', content]),
    request: async (id, reason) => {
      calls.push(['request', id, reason])
      return true
    }
  })
  assert.equal(result, true)
  assert.match(calls[0][1], /JH-018/)
  assert.match(calls[0][1], /撤回后当前审批流程将终止/)
  assert.deepEqual(calls[1], ['request', 18, '采购计划调整'])
})

test('cancel blocks blank reasons and forwards the trimmed reason after confirmation', async () => {
  const { cancelPlanWithConfirmation } = await importActions()
  const calls = []
  const plan = { id: 19, planNo: 'JH-019' }

  const blankResult = await cancelPlanWithConfirmation({
    plan,
    reason: '   ',
    warn: (message) => calls.push(['warn', message]),
    confirm: async () => calls.push(['unexpected-confirm']),
    request: async () => calls.push(['unexpected-request'])
  })
  assert.equal(blankResult, false)
  assert.deepEqual(calls, [['warn', '取消原因不能为空']])

  calls.length = 0
  const result = await cancelPlanWithConfirmation({
    plan,
    reason: '  计划内容调整  ',
    warn: (message) => calls.push(['warn', message]),
    confirm: async (content) => calls.push(['confirm', content]),
    request: async (id, reason) => {
      calls.push(['request', id, reason])
      return true
    }
  })
  assert.equal(result, true)
  assert.deepEqual(calls, [
    ['confirm', '确认取消计划 JH-019 吗？取消后当前计划将终止。'],
    ['request', 19, '计划内容调整']
  ])
})

test('form sessions prevent a closed plan response from refilling a newer form', async () => {
  const { createFormSessionGuard } = await importActions()
  const sessions = createFormSessionGuard()
  const older = createDeferred()
  const state = { planNo: '' }

  const olderSession = sessions.startSession()
  const olderLoad = older.promise.then((plan) => {
    if (sessions.isActive(olderSession)) state.planNo = plan.planNo
  })

  sessions.invalidate()
  const createSession = sessions.startSession()
  state.planNo = ''
  assert.equal(sessions.isActive(createSession), true)

  older.resolve({ planNo: 'JH-OLD' })
  await olderLoad
  assert.deepEqual(state, { planNo: '' })
})

test('an old form save cannot close, emit or finish loading for a newer form session', async () => {
  const { createFormSessionGuard, runSessionMutation } = await importActions()
  const sessions = createFormSessionGuard()
  const older = createDeferred()
  const state = { form: 'A', loading: false, visible: true, successes: 0, emits: 0 }

  const olderSession = sessions.startSession()
  const olderSave = runSessionMutation({
    sessionGuard: sessions,
    sessionId: olderSession,
    request: () => older.promise,
    isSuccessful: (result) => result === true,
    onStart: () => {
      state.loading = true
    },
    onFinish: () => {
      state.loading = false
    },
    onSuccess: () => {
      state.successes += 1
      state.emits += 1
      state.visible = false
    }
  })

  sessions.invalidate()
  sessions.startSession()
  Object.assign(state, { form: 'B', loading: true, visible: true })
  older.resolve(true)
  await olderSave

  assert.deepEqual(state, {
    form: 'B',
    loading: true,
    visible: true,
    successes: 0,
    emits: 0
  })
})

test('an old withdrawal cannot close or finish loading for a newly selected target', async () => {
  const { createFormSessionGuard, runSessionMutation } = await importActions()
  const sessions = createFormSessionGuard()
  const older = createDeferred()
  const state = { targetId: 18, loadingTargetId: undefined, visible: true, successes: 0 }

  const olderSession = sessions.startSession()
  const olderWithdraw = runSessionMutation({
    sessionGuard: sessions,
    sessionId: olderSession,
    request: () => older.promise,
    isSuccessful: (result) => result === true,
    onStart: () => {
      state.loadingTargetId = 18
    },
    onFinish: () => {
      state.loadingTargetId = undefined
    },
    onSuccess: () => {
      state.successes += 1
      state.visible = false
    }
  })

  sessions.invalidate()
  sessions.startSession()
  Object.assign(state, { targetId: 19, loadingTargetId: 19, visible: true })
  older.resolve(true)
  await olderWithdraw

  assert.deepEqual(state, {
    targetId: 19,
    loadingTargetId: 19,
    visible: true,
    successes: 0
  })
})

test('plan approval page wires query, detail, form and guarded state actions', async () => {
  const [source, detailSource, formSource] = await Promise.all([
    readPcFile('src/views/project/planApproval/index.vue'),
    readPcFile('src/views/project/planApproval/PlanApprovalDetailDialog.vue'),
    readPcFile('src/views/project/planApproval/PlanApprovalForm.vue')
  ])

  assertTokens(source, [
    "defineOptions({ name: 'ProjectPlanApproval' })",
    'ProjectPlanApprovalApi.getPlanPage',
    "import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'",
    'const runLatestListRequest = createLatestRequest()',
    '<PlanApprovalDetailDialog',
    'detailRef.value?.open(id)',
    'detailRef.value?.reloadIfOpen(row.id)',
    '<Pagination',
    '@pagination="getList"',
    'queryParams.planNo',
    'queryParams.projectId',
    'queryParams.planType',
    'queryParams.status',
    'v-if="listError"',
    '@click="getList"',
    "isPlanActionAllowed(row.status, 'edit')",
    "isPlanActionAllowed(row.status, 'submit')",
    "isPlanActionAllowed(row.status, 'withdraw')",
    "isPlanActionAllowed(row.status, 'cancel')",
    'v-hasPermi="[\'project:plan-approval:create\']"',
    'v-hasPermi="[\'project:plan-approval:update\']"',
    'runConfirmedPlanAction',
    'withdrawPlanWithConfirmation',
    'ProjectPlanApprovalApi.submitPlan',
    'ProjectPlanApprovalApi.withdrawPlan',
    'ProjectPlanApprovalApi.cancelPlan',
    ':loading="isActionLoading(row.id)"',
    ':disabled="isActionLoading(row.id)"',
    'withdrawReason.value',
    'withdrawReason.value.trim()',
    'cancelPlanWithConfirmation',
    'openCancel',
    'submitCancel',
    'only dialog cancel/close is a no-op',
    ':before-close="handleWithdrawBeforeClose"',
    ':close-on-press-escape="!withdrawLoading"',
    '@click="closeWithdrawDialog"',
    'const withdrawSessions = createFormSessionGuard()',
    'const withdrawSessionId = ref(0)',
    'runSessionMutation({',
    'withdrawSessions.isActive(sessionId)'
  ])
  assertTokens(formSource, [
    "defineOptions({ name: 'ProjectPlanApprovalForm' })",
    'ProjectPlanApprovalApi.getPlan',
    'ProjectPlanApprovalApi.createPlan',
    'ProjectPlanApprovalApi.updatePlan',
    'formData.planNo',
    'formData.projectId',
    'formData.planType',
    'formData.content',
    'formData.remark',
    'submitLoading',
    "emit('success')",
    'defineExpose({ open })',
    ':before-close="handleDialogBeforeClose"',
    ':close-on-press-escape="!submitLoading"',
    '@click="closeDialog"',
    'runSessionMutation({',
    'if (!formSessions.isActive(sessionId)) return',
    'isSuccessful:',
    'onFinish: () =>',
    'onSuccess: () =>'
  ])

  const listBlock = readBlock(source, 'const getList = async () => {', '\nconst handleQuery')
  assertTokens(listBlock, [
    'await runLatestListRequest({',
    'request: ProjectPlanApprovalApi.getPlanPage',
    'args: [queryParams]',
    'onStart: () =>',
    'onSuccess:',
    'list.value = data.list',
    'total.value = data.total',
    'onError: () =>',
    'listError.value =',
    'onFinish: () =>'
  ])

  assertTokens(detailSource, [
    "defineOptions({ name: 'ProjectPlanApprovalDetailDialog' })",
    'ProjectPlanApprovalApi.getPlan',
    "import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'",
    'const runLatestDetailRequest = createLatestRequest()',
    'defineExpose({ open, reloadIfOpen })',
    'await runLatestDetailRequest({',
    'request: ProjectPlanApprovalApi.getPlan',
    'args: [id]',
    'onStart: () =>',
    'onSuccess:',
    'detail.value = data',
    'onError: () =>',
    'detailError.value =',
    'onFinish: () =>'
  ])

  assertTokens(formSource, [
    "import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'",
    'createFormSessionGuard',
    'const runLatestFormDetailRequest = createLatestRequest()',
    'const formSessions = createFormSessionGuard()',
    'const sessionId = formSessions.startSession()',
    'formSessions.invalidate()',
    'formSessions.isActive(sessionId)',
    'await runLatestFormDetailRequest({',
    'request: ProjectPlanApprovalApi.getPlan',
    'args: [id]'
  ])
})

test('R1 delegates detail lifecycle to a dedicated real SFC', async () => {
  const source = await readPcFile('src/views/project/planApproval/index.vue')

  assert.match(source, /<PlanApprovalDetailDialog\b/)
  assert.doesNotMatch(source, /const runLatestDetailRequest = createLatestRequest\(\)/)
})

test('plan approval SFC declares the standard-list visual contract and string-safe Long fields', async () => {
  const [source, apiSource] = await Promise.all([
    readPcFile('src/views/project/planApproval/index.vue'),
    readPcFile('src/api/project/planApproval/index.ts')
  ])

  assertTokens(source, [
    'class="plan-approval-page"',
    'class="plan-approval-page__header"',
    'class="plan-approval-filter-card"',
    'class="plan-approval-table-card"',
    'aria-live="polite"',
    '@media (prefers-reduced-motion: reduce)'
  ])
  assertTokens(apiSource, [
    'id: string',
    'projectId?: string',
    'applicantUserId: string',
    'applicantDeptId?: string',
    'getPlan: async (id: string)',
    'createPlan: async (data: ProjectPlanApprovalSaveReqVO)'
  ])
})

test('plan approval SFCs expose the approval-center visual hierarchy and accessible feedback contract', async () => {
  const [source, formSource, detailSource] = await Promise.all([
    readPcFile('src/views/project/planApproval/index.vue'),
    readPcFile('src/views/project/planApproval/PlanApprovalForm.vue'),
    readPcFile('src/views/project/planApproval/PlanApprovalDetailDialog.vue')
  ])

  assertTokens(source, [
    'class="plan-approval-page__status-strip"',
    'class="plan-approval-page__status-card"',
    'class="plan-approval-table-card__heading"',
    'class="plan-approval-table-card__count"',
    ':aria-busy="loading"',
    ':aria-label="`审批状态：${getStatusMeta(row.status).label}`"',
    'focus-visible',
    '@media (prefers-reduced-motion: reduce)'
  ])
  assertTokens(formSource, [
    'class="plan-approval-form"',
    'class="plan-approval-form__section"',
    'class="plan-approval-form__section-header"',
    'class="plan-approval-form__footer-hint"',
    'class="plan-approval-form__actions"',
    'focus-visible',
    '@media (prefers-reduced-motion: reduce)'
  ])
  assertTokens(detailSource, [
    'class="plan-approval-detail"',
    'class="plan-approval-detail__summary"',
    'class="plan-approval-detail__status"',
    'class="plan-approval-detail__section"',
    'class="plan-approval-detail__side-panel"',
    'aria-live="polite"',
    'focus-visible',
    '@media (prefers-reduced-motion: reduce)'
  ])
})

test('real plan approval SFC preserves a high Long id through detail requests', async () => {
  const highId = '9007199254740993'
  const harness = setupPlanHarness({
    rows: [{ ...createPlanRow(highId, 'draft'), projectId: highId }],
    getPlan: async (id) => ({ ...createPlanRow(id, 'draft'), projectId: highId })
  })
  await flushPlan()
  await flushPlan()

  await harness.vm.$.setupState.openDetail(highId)
  await flushPlan()

  assert.deepEqual(harness.calls.detail, [highId])
  assert.equal(collectText(harness.root).includes(highId), true)
})

test('real plan approval form and detail preserve the six backend contract fields', async () => {
  const highProjectId = '2087123349853548553'
  const highSourceId = '9007199254740993'
  const detail = {
    ...createPlanRow('9007199254740995', 'draft'),
    projectId: highProjectId,
    sourceId: highSourceId,
    supplier: '华东维修材料有限公司',
    amount: '1200.00',
    budget: '1500.00',
    reason: '维修项目需要补充材料',
    attachmentUrls: ['https://files.example/plan.pdf']
  }
  const harness = setupPlanHarness({
    rows: [detail],
    getPlan: async () => detail
  })
  await flushPlan()
  await flushPlan()

  await harness.vm.$.setupState.openDetail(detail.id)
  await flushPlan()
  const detailText = collectText(harness.root)
  for (const value of [highProjectId, highSourceId, detail.supplier, detail.amount, detail.budget, detail.reason])
    assert.equal(detailText.includes(value), true, `detail should render ${value}`)
  assert.equal(
    findNodes(harness.root, (node) => node.props?.href === detail.attachmentUrls[0]).length,
    1
  )

  harness.vm.$.setupState.openForm('update', detail.id)
  await flushPlan()
  const updateFormInstance = findComponentInstance(
    harness.vm.$.subTree,
    (instance) =>
      String(instance.type?.name ?? instance.type?.__name ?? '').includes('PlanApprovalForm')
  )
  assert.deepEqual(
    {
      sourceId: updateFormInstance.setupState.formData.sourceId,
      supplier: updateFormInstance.setupState.formData.supplier,
      amount: updateFormInstance.setupState.formData.amount,
      budget: updateFormInstance.setupState.formData.budget,
      reason: updateFormInstance.setupState.formData.reason,
      attachmentUrls: updateFormInstance.setupState.formData.attachmentUrls
    },
    {
      sourceId: highSourceId,
      supplier: detail.supplier,
      amount: detail.amount,
      budget: detail.budget,
      reason: detail.reason,
      attachmentUrls: detail.attachmentUrls
    }
  )

  harness.vm.$.setupState.openForm('create')
  await flushPlan()
  const formInstance = findComponentInstance(
    harness.vm.$.subTree,
    (instance) =>
      String(instance.type?.name ?? instance.type?.__name ?? '').includes('PlanApprovalForm')
  )
  assert.ok(formInstance, 'real PlanApprovalForm should be mounted')
  Object.assign(formInstance.setupState.formData, {
    planNo: 'JH-FIELD-1',
    projectId: highProjectId,
    planType: 'material',
    sourceId: highSourceId,
    supplier: detail.supplier,
    amount: detail.amount,
    budget: detail.budget,
    reason: detail.reason,
    attachmentUrls: [...detail.attachmentUrls]
  })
  await formInstance.setupState.submitForm()
  assert.deepEqual(harness.calls.create, [
    {
      id: undefined,
      planNo: 'JH-FIELD-1',
      projectId: highProjectId,
      planType: 'material',
      sourceId: highSourceId,
      supplier: detail.supplier,
      amount: detail.amount,
      budget: detail.budget,
      content: '',
      reason: detail.reason,
      attachmentUrls: [...detail.attachmentUrls],
      remark: ''
    }
  ])
})

const createPlanRow = (id, status) => ({
  id,
  planNo: `JH-${id}`,
  projectId: 10,
  planType: '采购',
  status,
  applicantUserId: 1,
  createTime: '2026-08-14 10:00:00'
})

const setupPlanHarness = ({ rows, cancelPlan, withdrawPlan, getPlan } = {}) => {
  const calls = {
    page: 0,
    detail: [],
    cancel: [],
    withdraw: [],
    success: [],
    errors: [],
    warnings: [],
    create: [],
    update: [],
    confirms: []
  }
  globalThis.__planPermissions = ['project:plan-approval:update']
  globalThis.__planScopes = []
  globalThis.__planConfirmError = undefined
  globalThis.__planMessages = {
    success: (message) => calls.success.push(message),
    error: (message) => calls.errors.push(message),
    warning: (message) => calls.warnings.push(message),
    confirm: (message) => {
      calls.confirms.push(message)
      if (globalThis.__planConfirmError) return Promise.reject(globalThis.__planConfirmError)
      return Promise.resolve(true)
    }
  }
  globalThis.__planApi = {
    getPlanPage: async () => {
      calls.page += 1
      return { list: rows ?? [createPlanRow(1, 'draft')], total: (rows ?? []).length || 1 }
    },
    getPlan: async (id) => {
      calls.detail.push(id)
      return getPlan?.(id) ?? { ...createPlanRow(id, 'draft'), projectId: 12 }
    },
    createPlan: async (data) => {
      calls.create.push(data)
      return 'plan-created-1'
    },
    updatePlan: async (data) => {
      calls.update.push(data)
      return true
    },
    submitPlan: async () => true,
    cancelPlan: async (id, reason) => {
      calls.cancel.push({ id, reason })
      return cancelPlan ? cancelPlan(id, reason) : true
    },
    withdrawPlan: async (id, reason) => {
      calls.withdraw.push({ id, reason })
      return withdrawPlan ? withdrawPlan(id, reason) : true
    }
  }
  return { calls, ...mountPlanPage() }
}

test('real plan approval SFC renders cancel and withdraw only for their allowed statuses', async () => {
  const harness = setupPlanHarness({
    rows: [
      createPlanRow(1, 'draft'),
      createPlanRow(2, 'submitted'),
      createPlanRow(3, 'processing'),
      createPlanRow(4, 'approved'),
      createPlanRow(5, 'confirmed'),
      createPlanRow(6, 'rejected'),
      createPlanRow(7, 'withdrawn'),
      createPlanRow(8, 'canceled'),
      createPlanRow(9, 'superseded'),
      createPlanRow(10, 'voided')
    ]
  })
  await flushPlan()
  await flushPlan()
  const buttonTexts = findNodes(harness.root, (node) => node.type === 'button').map(collectText)
  assert.equal(buttonTexts.filter((text) => text.includes('取消')).length, 1)
  assert.equal(buttonTexts.filter((text) => text.includes('撤回')).length, 2)
})

test('real plan approval SFC trims reasons, prevents double cancel, refreshes list/detail and keeps operation-log scope', async () => {
  const cancelRequest = createDeferred()
  const harness = setupPlanHarness({
    rows: [createPlanRow(18, 'draft')],
    cancelPlan: async () => cancelRequest.promise,
    getPlan: async (id) => ({ ...createPlanRow(id, 'draft'), projectId: 28 })
  })
  await flushPlan()
  await flushPlan()
  await harness.vm.$.setupState.openDetail(18)
  await flushPlan()
  assert.deepEqual(globalThis.__planScopes, [
    {
      type: 'object',
      projectId: 28,
      objectCode: 'project_plan_approval',
      bizId: 18
    }
  ])

  harness.vm.$.setupState.openCancel(createPlanRow(18, 'draft'))
  harness.vm.$.setupState.withdrawReason = '  计划调整  '
  const first = harness.vm.$.setupState.submitCancel()
  const second = harness.vm.$.setupState.submitCancel()
  assert.deepEqual(harness.calls.cancel, [])
  cancelRequest.resolve(true)
  await Promise.all([first, second])
  await flushPlan()
  await flushPlan()
  assert.deepEqual(harness.calls.cancel, [{ id: 18, reason: '计划调整' }])
  assert.equal(harness.calls.success.length, 1)
  assert.equal(harness.calls.page, 2)
  assert.deepEqual(harness.calls.detail, [18, 18])
  assert.ok(globalThis.__planScopes.length >= 1)
  assert.ok(
    globalThis.__planScopes.every(
      (scope) =>
        scope.type === 'object' &&
        scope.projectId === 28 &&
        scope.objectCode === 'project_plan_approval' &&
        scope.bizId === 18
    )
  )
})

test('real plan approval SFC confirmation cancellation makes no request or success', async () => {
  const harness = setupPlanHarness({ rows: [createPlanRow(21, 'draft')] })
  await flushPlan()
  await flushPlan()
  globalThis.__planConfirmError = 'cancel'
  harness.vm.$.setupState.openCancel(createPlanRow(21, 'draft'))
  harness.vm.$.setupState.withdrawReason = '用户取消'
  await harness.vm.$.setupState.submitCancel()
  assert.deepEqual(harness.calls.cancel, [])
  assert.deepEqual(harness.calls.success, [])
})

test('real plan approval SFC keeps data and reports failure when cancel returns false or rejects', async () => {
  let attempts = 0
  const harness = setupPlanHarness({
    rows: [createPlanRow(22, 'draft')],
    cancelPlan: async () => {
      attempts += 1
      if (attempts === 1) return false
      return Promise.reject(new Error('first-node rejected'))
    }
  })
  await flushPlan()
  await flushPlan()
  harness.vm.$.setupState.openCancel(createPlanRow(22, 'draft'))
  harness.vm.$.setupState.withdrawReason = '节点未完成'
  await harness.vm.$.setupState.submitCancel()
  assert.deepEqual(harness.calls.success, [])
  assert.equal(harness.calls.page, 1)
  assert.equal(harness.vm.$.setupState.withdrawLoading, false)
  harness.vm.$.setupState.openCancel(createPlanRow(22, 'draft'))
  harness.vm.$.setupState.withdrawReason = '节点未完成'
  await assert.rejects(harness.vm.$.setupState.submitCancel(), /first-node rejected/)
  assert.deepEqual(harness.calls.success, [])
  assert.equal(harness.calls.page, 1)
  assert.equal(harness.vm.$.setupState.withdrawLoading, false)
})
