import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick, provide, inject } from 'vue'

const pcRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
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

const pageFile = path.join(pcRoot, 'src/views/project/workReport/index.vue')
const virtualIds = {
  vue: '@pc-work-report-vue',
  element: '@pc-work-report-element',
  permission: '@pc-work-report-permission',
  utils: '@pc-work-report-utils',
  userStore: '@pc-work-report-user-store',
  api: '@pc-work-report-api',
  taskApi: '@pc-work-report-task-api',
  latest: '@pc-work-report-latest',
  operationLog: '@pc-work-report-operation-log',
  upload: '@pc-work-report-upload'
}
const pagePrefix = '\0pc-work-report-page:'

const LARGE_ID = '9007199254740993'
const LARGE_PROJECT_ID = '2087123349853548553'
const state = {
  permissions: new Set([
    'project:work-report:query',
    'project:work-report:create',
    'project:work-report:update'
  ]),
  pageCalls: [],
  getCalls: [],
  taskCalls: [],
  createCalls: [],
  updateCalls: [],
  list: [],
  total: 0,
  tableData: [],
  buttons: new Map(),
  fields: new Map(),
  resetFields: 0,
  messages: [],
  alertTitles: [],
  currentRow: undefined,
  task: { id: '77', projectId: LARGE_PROJECT_ID, ownerUserId: '3001', status: 'in_progress' },
  failures: { create: false, update: false },
  formOpen: false,
  taskResponses: new Map()
}

const initialRow = {
  id: LARGE_ID,
  requestId: 'report-request-1',
  projectId: LARGE_PROJECT_ID,
  processTaskId: '77',
  reportUserId: '3001',
  reportDeptId: '4001',
  reportDate: '2026-08-21',
  workHours: '4.50',
  progressPercent: '45.5000',
  reportContent: '拆解完成',
  problemDesc: '无',
  nextPlan: '继续装配',
  attachmentUrls: ['https://files.example/report.png'],
  customData: { shift: 'day' },
  status: 'normal'
}

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/workReport': virtualIds.api,
    '@/api/project/processTask': virtualIds.taskApi,
    '@/utils/permission': virtualIds.permission,
    '@/utils': virtualIds.utils,
    '@/store/modules/user': virtualIds.userStore,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latest,
    '@/views/project/shared/ProjectOperationLogPanel.vue': virtualIds.operationLog,
    '@/components/UploadFile/index.vue': virtualIds.upload
  })) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: pageFile })
  const script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: pageFile,
    id: pageFile,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts
    .transpileModule(
      `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const snapshot = (params) => ({
  pageNo: params.pageNo,
  pageSize: params.pageSize,
  projectId: params.projectId,
  processTaskId: params.processTaskId,
  reportUserId: params.reportUserId,
  reportDateBegin: params.reportDateBegin,
  reportDateEnd: params.reportDateEnd,
  status: params.status
})

const virtualPlugin = {
  name: 'pc-work-report-page-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/workReport/index.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__workReportPage.messages.push(['success', message]),
        warning: (message) => globalThis.__workReportPage.messages.push(['warning', message]),
        error: (message) => globalThis.__workReportPage.messages.push(['error', message])
      })`
    }
    if (id === virtualIds.permission) {
      return `export const checkPermi = (permissions) => globalThis.__workReportPage.permissions.has(permissions[0])`
    }
    if (id === virtualIds.utils) return `export const generateUUID = () => 'request-generated-1'`
    if (id === virtualIds.userStore) {
      return `export const useUserStore = () => ({ getUser: { id: globalThis.__workReportPage.currentUserId, deptId: '4001' } })`
    }
    if (id === virtualIds.latest) {
      return `export const createLatestRequest = () => async ({ request, args, onStart, onSuccess, onError, onFinish }) => {
        onStart?.()
        try { const result = await request(...args); onSuccess?.(result); return result }
        catch (error) { onError?.(error); return undefined }
        finally { onFinish?.() }
      }`
    }
    if (id === virtualIds.operationLog)
      return 'export default { name: "ProjectOperationLogPanel", render: () => null }'
    if (id === virtualIds.upload) {
      return 'export default { name: "UploadFile", inheritAttrs: false, render() { return null } }'
    }
    if (id === virtualIds.taskApi) {
      return `export const ProjectProcessTaskApi = {
        getProcessTask: async (id) => { const state = globalThis.__workReportPage; state.taskCalls.push(id); return state.taskResponses.get(id) ?? state.task }
      }`
    }
    if (id === virtualIds.api) {
      return `export const ProjectWorkReportApi = {
        getWorkReportPage: async (params) => { const state = globalThis.__workReportPage; state.pageCalls.push((${snapshot.toString()})(params)); if (state.failures.list) throw new Error('列表加载失败'); return { list: state.list, total: state.total } },
        getWorkReport: async (id) => { const state = globalThis.__workReportPage; state.getCalls.push(id); return state.list.find((row) => row.id === id) ?? ${JSON.stringify(initialRow)} },
        createWorkReport: async (data) => { const state = globalThis.__workReportPage; state.createCalls.push(data); if (state.failures.create) throw new Error('创建失败'); return '9007199254740995' },
        updateWorkReport: async (data) => { const state = globalThis.__workReportPage; state.updateCalls.push(data); if (state.failures.update) throw new Error('更新失败'); return true }
      }`
    }
    if (id.startsWith(pagePrefix)) return compilePage()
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
    if (element.parent)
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
    return () => h('div', context.attrs, context.slots.default?.())
  }
})
const AlertStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      if (context.attrs.title) state.alertTitles.push(String(context.attrs.title))
      return h('div', context.attrs, context.slots.default?.())
    }
  }
})

const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key)
        state.buttons.set(String(key), {
          click: context.attrs.onClick,
          disabled: context.attrs.disabled,
          loading: context.attrs.loading,
          text: context.slots
            .default?.()
            .map((node) => node.children || '')
            .join('')
        })
      return h('button', context.attrs, context.slots.default?.())
    }
  }
})

const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      resetFields() {
        state.resetFields += 1
        const model = context.attrs.model
        if (model && 'pageNo' in model)
          Object.assign(model, {
            projectId: undefined,
            processTaskId: undefined,
            reportUserId: undefined,
            reportDateBegin: undefined,
            reportDateEnd: undefined,
            status: undefined
          })
      }
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})

const FieldStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const field = context.attrs['data-field']
      if (field && context.attrs['onUpdate:modelValue'])
        state.fields.set(String(field), context.attrs['onUpdate:modelValue'])
      return h('input', context.attrs)
    }
  }
})

const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () =>
      h(
        'div',
        props.data.map((row) => {
          state.tableData = props.data
          state.currentRow = row
          return h('div', context.slots.default?.({ row }))
        })
      )
  }
})
const ColumnStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('span', context.slots.default?.({ row: state.currentRow }))
  }
})
const PaginationStub = defineComponent({
  setup() {
    return () => h('div')
  }
})
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) {
    return () => {
      if (String(context.attrs.title).includes('工作汇报'))
        state.formOpen = Boolean(
          (props.modelValue && String(context.attrs.title).includes('新增')) ||
          (props.modelValue && String(context.attrs.title).includes('编辑'))
        )
      return props.modelValue
        ? h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()])
        : null
    }
  }
})

let server
let page
let renderer
before(async () => {
  server = await createServer({
    root: pcRoot,
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pagePrefix + pageFile)).default
  renderer = createRenderer(hostOperations)
})
after(async () => {
  await server?.close()
})

const resetState = (
  permissions = [
    'project:work-report:query',
    'project:work-report:create',
    'project:work-report:update'
  ],
  userId = '3001'
) => {
  state.permissions = new Set(permissions)
  state.currentUserId = String(userId)
  state.pageCalls = []
  state.getCalls = []
  state.taskCalls = []
  state.createCalls = []
  state.updateCalls = []
  state.list = [structuredClone(initialRow)]
  state.total = 1
  state.buttons = new Map()
  state.fields = new Map()
  state.resetFields = 0
  state.messages = []
  state.alertTitles = []
  state.currentRow = undefined
  state.task = { id: '77', projectId: LARGE_PROJECT_ID, ownerUserId: '3001', status: 'in_progress' }
  state.failures = { list: false, create: false, update: false }
  state.tableData = []
  state.formOpen = false
  state.taskResponses = new Map()
  globalThis.__workReportPage = state
}

const mountPage = (permissions, userId) => {
  resetState(permissions, userId)
  const app = renderer.createApp(page)
  for (const name of [
    'ContentWrap',
    'Icon',
    'el-form-item',
    'el-option',
    'el-tag',
    'el-descriptions',
    'el-descriptions-item',
    'el-link'
  ])
    app.component(name, GenericStub)
  app.component('el-alert', AlertStub)
  app.component('ElAlert', AlertStub)
  app.component('el-form', FormStub)
  app.component('ElForm', FormStub)
  app.component('el-input', FieldStub)
  app.component('ElInput', FieldStub)
  app.component('el-input-number', FieldStub)
  app.component('ElInputNumber', FieldStub)
  app.component('el-date-picker', FieldStub)
  app.component('ElDatePicker', FieldStub)
  app.component('el-select', FieldStub)
  app.component('ElSelect', FieldStub)
  app.component('el-button', ButtonStub)
  app.component('ElButton', ButtonStub)
  app.component('el-table', TableStub)
  app.component('ElTable', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.component('UploadFile', GenericStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { root, vm: app.mount(root) }
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

test('真实工作汇报页面保留查询、权限入口与创建编辑契约', async () => {
  const { vm } = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], {
    pageNo: 1,
    pageSize: 10,
    projectId: undefined,
    processTaskId: undefined,
    reportUserId: undefined,
    reportDateBegin: undefined,
    reportDateEnd: undefined,
    status: undefined
  })
  assert.equal(state.list[0].id, LARGE_ID)
  assert.equal(state.buttons.has('work-report-create'), false)
  assert.equal(state.buttons.has(`work-report-edit-${LARGE_ID}`), true)
  state.fields.get('query-projectId')?.(` 000${LARGE_PROJECT_ID} `)
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.pageCalls[1].projectId, LARGE_PROJECT_ID)
  await state.buttons.get('work-report-reset').click()
  await flush()
  assert.equal(state.resetFields, 1)
  assert.equal(state.pageCalls.at(-1).projectId, undefined)
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.buttons.has('work-report-create'), true)
  await state.buttons.get('work-report-create').click()
  await flush()
  assert.equal(state.taskCalls[0], '77')
  assert.equal(state.buttons.has('work-report-submit'), true)
  const setField = (name, value) => state.fields.get(name)?.(value)
  setField('reportDate', '2026-08-22')
  setField('workHours', '4.50')
  setField('progressPercent', '46.5000')
  setField('reportContent', '新增汇报')
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.deepEqual(state.createCalls[0], {
    requestId: 'request-generated-1',
    processTaskId: '77',
    reportUserId: '3001',
    reportDeptId: '4001',
    reportDate: '2026-08-22',
    workHours: '4.50',
    progressPercent: '46.5000',
    reportContent: '新增汇报',
    problemDesc: undefined,
    nextPlan: undefined,
    attachmentUrls: [],
    customData: undefined
  })
  assert.equal(state.formOpen, false)
  assert.equal(typeof vm, 'object')
})

test('列表查询不要求独立操作权限且创建/编辑入口仍按权限隐藏', async () => {
  mountPage([])
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(state.buttons.has('work-report-create'), false)
  assert.equal(state.buttons.has(`work-report-edit-${LARGE_ID}`), false)
})

test('编辑权限按字符串归一化报告人 Long ID，数字响应本人可编辑且非本人不可编辑', async () => {
  mountPage(undefined, '227')
  state.list[0] = { ...initialRow, reportUserId: 227 }
  await flush()
  assert.equal(state.buttons.has(`work-report-edit-${LARGE_ID}`), true)

  mountPage(undefined, '999')
  state.list[0] = { ...initialRow, reportUserId: 227 }
  await flush()
  assert.equal(state.buttons.has(`work-report-edit-${LARGE_ID}`), false)
})

test('新增入口按任务本人、进行中状态和创建权限门禁，数字owner不损失匹配', async () => {
  mountPage(undefined, '227')
  state.task = { ...state.task, ownerUserId: 227 }
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.taskCalls[0], '77')
  assert.equal(state.buttons.has('work-report-create'), true)
  assert.equal(state.createCalls.length, 0)

  mountPage(undefined, '227')
  state.task = { ...state.task, status: 'draft' }
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.buttons.has('work-report-create'), false)
  assert.equal(state.createCalls.length, 0)

  mountPage(undefined, '999')
  state.task = { ...state.task, ownerUserId: 227 }
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.buttons.has('work-report-create'), false)
  assert.equal(state.createCalls.length, 0)

  mountPage(['project:work-report:query', 'project:work-report:update'], '227')
  state.task = { ...state.task, ownerUserId: 227 }
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.taskCalls.length, 0)
  assert.equal(state.buttons.has('work-report-create'), false)
  assert.equal(state.createCalls.length, 0)
})

test('列表刷新失败保留旧数据并可真实重试', async () => {
  mountPage()
  await flush()
  state.failures.list = true
  await state.buttons.get('work-report-query').click()
  await flush()
  assert.equal(state.tableData[0].id, LARGE_ID)
  assert.equal(state.buttons.has('work-report-list-retry'), true)
  state.failures.list = false
  await state.buttons.get('work-report-list-retry').click()
  await flush()
  assert.equal(state.tableData[0].id, LARGE_ID)
})

test('真实创建失败保留表单，双击仍只发一次并可重试', async () => {
  mountPage()
  await flush()
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  await state.buttons.get('work-report-create').click()
  await flush()
  const setField = (name, value) => state.fields.get(name)?.(value)
  setField('reportDate', '2026-08-22')
  setField('workHours', '4.50')
  setField('progressPercent', '46.5000')
  setField('reportContent', '创建重试')
  state.failures.create = true
  const first = state.buttons.get('work-report-submit').click()
  const second = state.buttons.get('work-report-submit').click()
  await Promise.all([first, second])
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(state.formOpen, true)
  assert.ok(state.messages.some(([type, message]) => type === 'error' && message === '创建失败'))
  state.failures.create = false
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 2)
  assert.equal(state.formOpen, false)
})

test('真实编辑失败保留表单，重试成功且不允许覆盖系统字段', async () => {
  mountPage()
  await flush()
  await state.buttons.get(`work-report-edit-${LARGE_ID}`).click()
  await flush()
  assert.equal(state.formOpen, true)
  state.failures.update = true
  const first = state.buttons.get('work-report-submit').click()
  const second = state.buttons.get('work-report-submit').click()
  await Promise.all([first, second])
  await flush()
  assert.equal(state.updateCalls.length, 1)
  assert.deepEqual(state.updateCalls[0], {
    id: LARGE_ID,
    requestId: 'report-request-1',
    processTaskId: '77',
    reportUserId: '3001',
    reportDeptId: '4001',
    reportDate: '2026-08-21',
    workHours: '4.50',
    progressPercent: '45.5000',
    reportContent: '拆解完成',
    problemDesc: '无',
    nextPlan: '继续装配',
    attachmentUrls: ['https://files.example/report.png'],
    customData: { shift: 'day' }
  })
  assert.equal('projectId' in state.updateCalls[0], false)
  assert.equal('status' in state.updateCalls[0], false)
  assert.equal(state.formOpen, true)
  assert.ok(state.messages.some(([type, message]) => type === 'error' && message === '更新失败'))
  state.failures.update = false
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.updateCalls.length, 2)
  assert.equal(state.formOpen, false)
})

test('进度仅接受十进制0到100，非法值不发创建请求且0和100可提交', async () => {
  mountPage()
  await flush()
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  await state.buttons.get('work-report-create').click()
  await flush()
  const setField = (name, value) => state.fields.get(name)?.(value)
  setField('reportDate', '2026-08-22')
  setField('workHours', '4.50')
  setField('reportContent', '进度边界')
  for (const invalid of ['100.0001', '101', '-1', '1e3', 'not-a-number']) {
    setField('progressPercent', invalid)
    await state.buttons.get('work-report-submit').click()
    await flush()
    assert.equal(state.createCalls.length, 0, `非法进度 ${invalid} 不得创建`)
    assert.equal(state.formOpen, true)
  }
  setField('progressPercent', '0')
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(state.createCalls[0].progressPercent, '0')
  assert.equal(state.formOpen, false)

  await state.buttons.get('work-report-create').click()
  await flush()
  setField('reportDate', '2026-08-22')
  setField('workHours', '4.50')
  setField('progressPercent', '100')
  setField('reportContent', '进度上限')
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 2)
  assert.equal(state.createCalls[1].progressPercent, '100')
})

test('工时严格大于0，零值不发创建或更新请求且保留十进制字符串', async () => {
  mountPage()
  await flush()
  state.fields.get('query-processTaskId')?.('77')
  await state.buttons.get('work-report-query').click()
  await flush()
  await state.buttons.get('work-report-create').click()
  await flush()
  const setField = (name, value) => state.fields.get(name)?.(value)
  setField('reportDate', '2026-08-22')
  setField('progressPercent', '50')
  setField('reportContent', '工时边界')
  for (const invalid of ['0', '0.0', '0.0000']) {
    setField('workHours', invalid)
    await state.buttons.get('work-report-submit').click()
    await flush()
    assert.equal(state.createCalls.length, 0, `非法工时 ${invalid} 不得创建`)
    assert.equal(state.formOpen, true)
  }
  setField('workHours', '0.0001')
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.equal(state.createCalls[0].workHours, '0.0001')
  assert.equal(state.formOpen, false)

  await state.buttons.get(`work-report-edit-${LARGE_ID}`).click()
  await flush()
  for (const invalid of ['0', '0.0', '0.0000']) {
    setField('workHours', invalid)
    await state.buttons.get('work-report-submit').click()
    await flush()
    assert.equal(state.updateCalls.length, 0, `非法工时 ${invalid} 不得更新`)
    assert.equal(state.formOpen, true)
  }
  setField('workHours', '1.25')
  await state.buttons.get('work-report-submit').click()
  await flush()
  assert.equal(state.updateCalls.length, 1)
  assert.equal(state.updateCalls[0].workHours, '1.25')
})

test('任务A的迟到成功不得覆盖任务B的可新增状态', async () => {
  mountPage()
  await flush()
  const taskA = deferred()
  const taskB = deferred()
  state.taskResponses.set('101', taskA.promise)
  state.taskResponses.set('202', taskB.promise)
  state.fields.get('query-processTaskId')?.('101')
  await state.buttons.get('work-report-query').click()
  state.fields.get('query-processTaskId')?.('202')
  await state.buttons.get('work-report-query').click()
  taskB.resolve({ id: '202', projectId: 'project-b', ownerUserId: '3001', status: 'in_progress' })
  await flush()
  assert.equal(state.buttons.has('work-report-create'), true)
  state.alertTitles = []
  taskA.resolve({ id: '101', projectId: 'project-a', ownerUserId: '3001', status: 'draft' })
  await flush()
  assert.equal(state.buttons.has('work-report-create'), true)
  assert.equal(state.alertTitles.some((title) => title.includes('不能新增')), false)
})

test('任务A的迟到失败不得覆盖任务B的可新增状态或错误文案', async () => {
  mountPage()
  await flush()
  const taskA = deferred()
  const taskB = deferred()
  state.taskResponses.set('303', taskA.promise)
  state.taskResponses.set('404', taskB.promise)
  state.fields.get('query-processTaskId')?.('303')
  await state.buttons.get('work-report-query').click()
  state.fields.get('query-processTaskId')?.('404')
  await state.buttons.get('work-report-query').click()
  taskB.resolve({ id: '404', projectId: 'project-b', ownerUserId: '3001', status: 'in_progress' })
  await flush()
  assert.equal(state.buttons.has('work-report-create'), true)
  state.alertTitles = []
  taskA.reject(new Error('任务A失败'))
  await flush()
  assert.equal(state.buttons.has('work-report-create'), true)
  assert.equal(state.alertTitles.includes('任务A失败'), false)
})
