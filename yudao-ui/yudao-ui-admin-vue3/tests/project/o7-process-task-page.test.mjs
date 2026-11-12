import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { after, before, test } from 'node:test'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, inject, nextTick, provide } from 'vue'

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

const pagePrefix = '\0pc-process-task-page:'
const pageFile = path.join(pcRoot, 'src/views/project/processTask/index.vue')
const virtualIds = {
  vue: '@pc-process-task-vue',
  element: '@pc-process-task-element',
  permission: '@pc-process-task-permission',
  api: '@pc-process-task-api',
  projectApi: '@pc-process-task-project-api',
  templateApi: '@pc-process-task-template-api',
  deptApi: '@pc-process-task-dept-api',
  userApi: '@pc-process-task-user-api'
}

const pageState = {
  permissions: new Set(['project:process-task:query', 'project:process-task:update']),
  pageCalls: [],
  detailCalls: [],
  actionCalls: [],
  generateCalls: [],
  projectCalls: [],
  templateCalls: [],
  list: [],
  pageFailure: false,
  actionFailure: false,
  generateFailure: false,
  detailPending: new Map(),
  tableData: [],
  total: 0,
  buttons: new Map(),
  fieldUpdates: new Map(),
  resetFields: 0,
  messages: [],
  usedNumberInput: false,
  assignmentDialogOpen: false,
  generateDialogOpen: false,
  renderedColumns: new Set()
}

const LARGE_PROCESS_TASK_ID = '9007199254740993'
const SECOND_PROCESS_TASK_ID = '9007199254740994'
const LARGE_PROJECT_ID = '2087123349853548553'
const LARGE_OWNER_DEPT_ID = '9007199254740995'
const LARGE_OWNER_USER_ID = '9007199254740997'

const initialRows = [
  {
    id: LARGE_PROCESS_TASK_ID,
    projectId: LARGE_PROJECT_ID,
    processCode: 'CUT',
    processName: '切割',
    sortNo: 1,
    weightPercent: '40.00',
    ownerDeptId: undefined,
    ownerUserId: undefined,
    status: 'pending',
    progressPercent: '0.00',
    startTime: undefined,
    finishTime: undefined,
    planStartDate: '2026-08-25',
    planFinishDate: null,
    customData: { source: 'template' },
    remark: '首道工序'
  },
  {
    id: SECOND_PROCESS_TASK_ID,
    projectId: LARGE_PROJECT_ID,
    processCode: 'WELD',
    processName: '焊接',
    sortNo: 2,
    weightPercent: '60.00',
    ownerDeptId: '20',
    ownerUserId: '30',
    status: 'pending',
    progressPercent: '0.00',
    startTime: undefined,
    finishTime: undefined,
    planStartDate: null,
    planFinishDate: '2026-08-29',
    customData: { source: 'template' },
    remark: '末道工序'
  }
]

const ownedRows = initialRows.map((row) =>
  row.id === LARGE_PROCESS_TASK_ID ? { ...row, ownerDeptId: '10', ownerUserId: '20' } : row
)

const snapshot = (params) => ({
  pageNo: params.pageNo,
  pageSize: params.pageSize,
  projectId: params.projectId,
  processCode: params.processCode,
  processName: params.processName,
  status: params.status
})

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/processTask': virtualIds.api,
    '@/api/project/base': virtualIds.projectApi,
    '@/api/project/processTemplate': virtualIds.templateApi,
    '@/api/system/dept': virtualIds.deptApi,
    '@/api/system/user': virtualIds.userApi,
    '@/utils/permission': virtualIds.permission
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

const virtualPlugin = {
  name: 'pc-process-task-page-test-virtuals',
  resolveId(id) {
    if (id === './assignmentLabor') return path.join(pcRoot, 'src/views/project/processTask/assignmentLabor.ts')
    if (Object.values(virtualIds).includes(id)) return id
    if (id === '@/components/ProjectSelect/index.vue') return '@pc-process-task-selector'
    if (id.startsWith('@/utils/')) return path.join(pcRoot, 'src', id.slice(2) + '.ts')
    if (id.endsWith('/processTask/index.vue')) return pagePrefix + pageFile
    return undefined
  },
  async load(id) {
    if (id === '@pc-process-task-selector') return 'export default { render() { return null } }'
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__processTaskPage.messages.push(['success', message]),
        warning: (message) => globalThis.__processTaskPage.messages.push(['warning', message]),
        error: (message) => globalThis.__processTaskPage.messages.push(['error', message])
      })`
    }
    if (id === virtualIds.permission) {
      return `export const checkPermi = (permissions) => globalThis.__processTaskPage.permissions.has(permissions[0])`
    }
    if (id === virtualIds.deptApi) {
      return `export const getSimpleDeptList = async () => [{ id: '10', name: '生产部' }, { id: '20', name: '装配部' }, { id: '${LARGE_OWNER_DEPT_ID}', name: '高位部门' }]`
    }
    if (id === virtualIds.userApi) {
      return `export const getSimpleUserList = async () => [{ id: '20', username: 'worker-a', nickname: '工人 A', deptId: '10' }, { id: '30', username: 'worker-b', nickname: '工人 B', deptId: '20' }, { id: '${LARGE_OWNER_USER_ID}', username: 'worker-large', nickname: '高位负责人', deptId: '${LARGE_OWNER_DEPT_ID}' }]`
    }
    if (id === virtualIds.api) {
      return `export const ProjectProcessTaskApi = {
        getProcessTaskPage: async (params) => {
          const state = globalThis.__processTaskPage
          state.pageCalls.push((${snapshot.toString()})(params))
          if (state.pageFailure) throw new Error('列表加载失败')
          return { list: state.list, total: state.list.length }
        },
        getProcessTask: async (id) => {
          const state = globalThis.__processTaskPage
          state.detailCalls.push(id)
          return await new Promise((resolve, reject) => state.detailPending.set(id, { resolve, reject }))
        },
        assignProcessTask: async (params) => {
          const state = globalThis.__processTaskPage
          state.actionCalls.push({ type: 'assign', params })
          if (state.actionFailure) throw new Error('派工失败')
          state.list = ${JSON.stringify(ownedRows)}
          return true
        },
        supplementProcessTask: async (params) => {
          const state = globalThis.__processTaskPage
          state.actionCalls.push({ type: 'supplement', params })
          if (state.actionFailure) throw new Error('补派失败')
          return true
        },
        withdrawProcessTask: async (params) => {
          const state = globalThis.__processTaskPage
          state.actionCalls.push({ type: 'withdraw', params })
          if (state.actionFailure) throw new Error('撤回失败')
          state.list = ${JSON.stringify(initialRows)}
          return true
        },
        generateFromTemplate: async (params) => {
          const state = globalThis.__processTaskPage
          state.generateCalls.push({ ...params })
          if (state.generateFailure) throw new Error('模板生成失败')
          state.list = [...state.list, { ...state.list[0], id: '9007199254740998', templateId: params.templateId, projectId: params.projectId }]
          return true
        }
      }`
    }
    if (id === virtualIds.projectApi) {
      return `export const ProjectBaseApi = {
        getProjectPage: async (params) => {
          const state = globalThis.__processTaskPage
          state.projectCalls.push({ ...params })
          return { list: [{ id: '${LARGE_PROJECT_ID}', projectCode: 'P-001', projectName: '高位项目' }], total: 1 }
        }
      }`
    }
    if (id === virtualIds.templateApi) {
      return `export const ProjectProcessTemplateApi = {
        getProcessTemplatePage: async (params) => {
          const state = globalThis.__processTaskPage
          state.templateCalls.push({ ...params })
          return { list: [{ id: '9007199254740996', templateCode: 'TPL-001', templateName: '维修模板' }], total: 1 }
        }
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
    if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element)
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

const ButtonStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const key = context.attrs['data-test']
      if (key) {
        pageState.buttons.set(String(key), {
          click: context.attrs.onClick,
          loading: context.attrs.loading,
          text: context.slots.default?.().map((node) => node.children || '').join('')
        })
      }
      return h('button', context.attrs, context.slots.default?.())
    }
  }
})

const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({
      resetFields() {
        pageState.resetFields += 1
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
      if (field && context.attrs['onUpdate:modelValue']) {
        pageState.fieldUpdates.set(String(field), context.attrs['onUpdate:modelValue'])
      }
      return h('input', context.attrs)
    }
  }
})

const InputNumberStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    pageState.usedNumberInput = true
    return () => h('input', context.attrs)
  }
})

const rowKey = Symbol('process-task-row')
const RowStub = defineComponent({
  props: { row: { type: Object, required: true } },
  setup(props, context) {
    provide(rowKey, props.row)
    return () => {
      pageState.currentRow = props.row
      return h('div', context.slots.default?.())
    }
  }
})
const TableStub = defineComponent({
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    return () => {
      pageState.tableData = props.data
      return h(
        'div',
        props.data.map((row) => h(RowStub, { row }, {
          default: () => context.slots.default?.({ row })
        }))
      )
    }
  }
})
const ColumnStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => {
      const row = pageState.currentRow ?? inject(rowKey)
      const prop = context.attrs.prop
      if (prop) pageState.renderedColumns.add(String(prop))
      if (context.slots.default) return h('span', context.slots.default({ row }))
      return h('span', prop && row?.[prop] != null ? String(row[prop]) : '')
    }
  }
})
const DialogStub = defineComponent({
  props: { modelValue: Boolean },
  inheritAttrs: false,
  setup(props, context) {
    return () => (props.modelValue
      ? (() => {
           if (['派工工序任务', '改派工序任务', '补派工序任务', '撤回工序派工'].includes(String(context.attrs.title))) {
             pageState.assignmentDialogOpen = true
           }
           if (String(context.attrs.title) === '从模板生成工序') pageState.generateDialogOpen = true
          return h('section', context.attrs, [context.slots.default?.(), context.slots.footer?.()])
        })()
      : (() => {
           if (['派工工序任务', '改派工序任务', '补派工序任务', '撤回工序派工'].includes(String(context.attrs.title))) {
             pageState.assignmentDialogOpen = false
           }
           if (String(context.attrs.title) === '从模板生成工序') pageState.generateDialogOpen = false
          return null
        })())
  }
})
const PaginationStub = defineComponent({
  props: { total: { type: Number, default: 0 } },
  setup(props) {
    return () => {
      pageState.total = props.total
      return h('div')
    }
  }
})

const resetState = () => {
  pageState.permissions = new Set(['project:process-task:query', 'project:process-task:update'])
  pageState.pageCalls = []
  pageState.detailCalls = []
  pageState.actionCalls = []
  pageState.generateCalls = []
  pageState.projectCalls = []
  pageState.templateCalls = []
  pageState.list = initialRows
  pageState.pageFailure = false
  pageState.actionFailure = false
  pageState.generateFailure = false
  pageState.detailPending = new Map()
  pageState.tableData = []
  pageState.total = 0
  pageState.buttons = new Map()
  pageState.fieldUpdates = new Map()
  pageState.resetFields = 0
  pageState.messages = []
  pageState.usedNumberInput = false
  pageState.assignmentDialogOpen = false
  pageState.generateDialogOpen = false
  pageState.renderedColumns = new Set()
  globalThis.__processTaskPage = pageState
}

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

const mountPage = (permissions = ['project:process-task:query', 'project:process-task:update']) => {
  resetState()
  pageState.permissions = new Set(permissions)
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'Icon', 'el-form-item', 'el-option', 'el-descriptions', 'el-descriptions-item', 'el-alert', 'el-tag']) {
    app.component(name, GenericStub)
  }
  app.component('el-form', FormStub)
  app.component('ElForm', FormStub)
  app.component('el-input', FieldStub)
  app.component('ElInput', FieldStub)
  app.component('el-input-number', InputNumberStub)
  app.component('ElInputNumber', InputNumberStub)
  app.component('el-select', FieldStub)
  app.component('ElSelect', FieldStub)
  app.component('el-date-picker', FieldStub)
  app.component('el-button', ButtonStub)
  app.component('ElButton', ButtonStub)
  app.component('el-table', TableStub)
  app.component('ElTable', TableStub)
  app.component('el-table-column', ColumnStub)
  app.component('ElTableColumn', ColumnStub)
  app.component('Pagination', PaginationStub)
  app.component('Dialog', DialogStub)
  app.directive('hasPermi', {})
  app.directive('loading', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  return { root, vm: app.mount(root) }
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

const collectText = (node) => {
  if (!node) return ''
  if (node.type === '#text') return node.text
  return [node.text || '', ...(node.children || []).map(collectText)].join('')
}

let testTail = Promise.resolve()
const serialTest = (name, fn) => test(name, async () => {
  const previous = testTail
  let release
  testTail = new Promise((resolve) => { release = resolve })
  await previous
  try {
    await fn()
  } finally {
    release()
  }
})

serialTest('PH2-015 完成状态与逾期信息并列显示且详情只读', async () => {
  const { root, vm } = mountPage()
  await flush()
  const completed = { ...initialRows[0], status: 'finished', overdue: true, overdueDays: 1,
    initialLaborAmount: '300.00', targetQty: '100', planFinishDate: '2026-09-20', finishTime: '2026-09-21 10:00:00' }
  vm.$.setupState.list = [completed]
  await flush()
  assert.match(collectText(root), /已完工/)
  assert.match(collectText(root), /已逾期/)
  assert.match(collectText(root), /1 天/)
  pageState.buttons.get(`detail-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.detailPending.get(LARGE_PROCESS_TASK_ID).resolve(completed)
  await flush()
  assert.equal(vm.$.setupState.detail.overdueDays, 1)
  assert.match(collectText(root), /逾期天数1 天/)
  assert.match(collectText(root), /300.00/)
  assert.match(collectText(root), /2026-09-20/)
})

serialTest('真实工序任务页面查询、分页、详情和旧响应保护', async () => {
  const { vm } = mountPage()
  await flush()

  assert.deepEqual(pageState.pageCalls[0], {
    pageNo: 1,
    pageSize: 10,
    projectId: undefined,
    processCode: undefined,
    processName: undefined,
    status: undefined
  })
  assert.deepEqual(pageState.tableData, initialRows)
  assert.equal(pageState.total, 2)
  assert.equal(pageState.usedNumberInput, false)
  const pageCallsBeforeInvalidProjectId = pageState.pageCalls.length
  for (const invalidProjectId of ['0', '0000000000000000000', '-1', '1.0', '1e3', '9223372036854775808']) {
    pageState.fieldUpdates.get('projectId')(invalidProjectId)
    pageState.buttons.get('query').click()
    await flush()
    assert.equal(pageState.pageCalls.length, pageCallsBeforeInvalidProjectId)
    assert.equal(vm.$.setupState.projectIdError, '项目 ID 必须是 1 至 9223372036854775807 的正整数')
  }
  pageState.fieldUpdates.get('projectId')('0009007199254740993')
  const pageCallsBeforeNormalizedProjectId = pageState.pageCalls.length
  pageState.buttons.get('query').click()
  await flush()
  assert.equal(pageState.pageCalls.length, pageCallsBeforeNormalizedProjectId + 1)
  assert.equal(pageState.pageCalls.at(-1).projectId, LARGE_PROCESS_TASK_ID)
  pageState.fieldUpdates.get('projectId')(LARGE_PROJECT_ID)
  pageState.buttons.get('query').click()
  await flush()
  assert.equal(pageState.pageCalls.at(-1).projectId, LARGE_PROJECT_ID)
  assert.equal(pageState.buttons.get(`assign-${LARGE_PROCESS_TASK_ID}`).text, '派工')
  assert.equal(pageState.buttons.get(`reassign-${SECOND_PROCESS_TASK_ID}`).text, '改派')

  const firstDetail = pageState.buttons.get(`detail-${LARGE_PROCESS_TASK_ID}`)
  const secondDetail = pageState.buttons.get(`detail-${SECOND_PROCESS_TASK_ID}`)
  firstDetail.click()
  secondDetail.click()
  pageState.detailPending.get(LARGE_PROCESS_TASK_ID).resolve({ ...initialRows[0], id: LARGE_PROCESS_TASK_ID, processName: '旧详情' })
  pageState.detailPending.get(SECOND_PROCESS_TASK_ID).resolve({ ...initialRows[1], id: SECOND_PROCESS_TASK_ID, processName: '新详情' })
  await flush()
  assert.equal(pageState.detailCalls[0], LARGE_PROCESS_TASK_ID)
  assert.equal(pageState.detailCalls[1], SECOND_PROCESS_TASK_ID)
  assert.equal(vm.$.setupState.detail.id, SECOND_PROCESS_TASK_ID)
  assert.equal(vm.$.setupState.detail.processName, '新详情')
})

serialTest('创建权限显示从模板生成入口并以高位字符串单次生成工序', async () => {
  const { vm } = mountPage([
    'project:process-task:query',
    'project:process-task:create',
    'project:base:query',
    'project:process-template:query'
  ])
  await flush()

  assert.ok(pageState.buttons.get('generate-from-template'))
  pageState.buttons.get('generate-from-template').click()
  await flush()
  assert.equal(pageState.generateDialogOpen, true)
  assert.deepEqual(pageState.projectCalls[0], { pageNo: 1, pageSize: 100 })
  assert.deepEqual(pageState.templateCalls[0], { pageNo: 1, pageSize: 100 })

  pageState.fieldUpdates.get('projectId')(`000${LARGE_PROJECT_ID}`)
  pageState.fieldUpdates.get('templateId')('0009007199254740996')
  pageState.buttons.get('generate-submit').click()
  pageState.buttons.get('generate-submit').click()
  await flush()
  assert.deepEqual(pageState.generateCalls, [{ projectId: LARGE_PROJECT_ID, templateId: '9007199254740996' }])
  assert.equal(pageState.generateDialogOpen, false)
  assert.equal(pageState.pageCalls.length, 2)
  assert.equal(vm.$.setupState.generateLoading, false)

  pageState.generateFailure = true
  pageState.buttons.get('generate-from-template').click()
  await flush()
  pageState.fieldUpdates.get('projectId')(LARGE_PROJECT_ID)
  pageState.fieldUpdates.get('templateId')('9007199254740996')
  pageState.buttons.get('generate-submit').click()
  await flush()
  assert.equal(pageState.generateDialogOpen, true)
  assert.equal(vm.$.setupState.generateErrorMessage, '模板生成失败')
  assert.equal(vm.$.setupState.generateForm.projectId, LARGE_PROJECT_ID)
  pageState.generateFailure = false
  pageState.buttons.get('generate-submit').click()
  await flush()
  assert.equal(pageState.generateDialogOpen, false)

  mountPage(['project:process-task:query', 'project:base:query', 'project:process-template:query'])
  await flush()
  assert.equal(pageState.buttons.has('generate-from-template'), false)
  assert.equal(pageState.generateCalls.length, 0)
})

serialTest('计划日期在列表与详情中保持YYYY-MM-DD字符串或null，不做Date转换', async () => {
  const { root, vm } = mountPage()
  await flush()

  assert.equal(pageState.tableData[0].planStartDate, '2026-08-25')
  assert.equal(pageState.tableData[0].planFinishDate, null)
  assert.equal(pageState.tableData[1].planStartDate, null)
  assert.equal(pageState.tableData[1].planFinishDate, '2026-08-29')
  assert.equal(pageState.renderedColumns.has('planStartDate'), true)
  assert.equal(pageState.renderedColumns.has('planFinishDate'), true)
  assert.match(collectText(root), /2026-08-25/)
  assert.match(collectText(root), /2026-08-29/)

  pageState.buttons.get(`detail-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.detailPending.get(LARGE_PROCESS_TASK_ID).resolve({
    ...initialRows[0],
    planStartDate: '2026-09-01',
    planFinishDate: null
  })
  await flush()

  assert.equal(vm.$.setupState.detail.planStartDate, '2026-09-01')
  assert.equal(vm.$.setupState.detail.planFinishDate, null)
  assert.match(collectText(root), /2026-09-01/)
})

serialTest('真实派工表单按权限、状态和后端参数执行且失败可重试', async () => {
  const { vm } = mountPage()
  await flush()

  pageState.buttons.get(`assign-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.fieldUpdates.get('ownerDeptId')(LARGE_OWNER_DEPT_ID)
  pageState.fieldUpdates.get('ownerUserId')(LARGE_OWNER_USER_ID)
  pageState.fieldUpdates.get('reason')('高位首次派工')
  pageState.buttons.get('assignment-submit').click()
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.deepEqual(pageState.actionCalls[0], {
    type: 'assign',
    params: { id: LARGE_PROCESS_TASK_ID, ownerDeptId: LARGE_OWNER_DEPT_ID, ownerUserId: LARGE_OWNER_USER_ID, reason: '高位首次派工' }
  })
  assert.equal(pageState.actionCalls.length, 1)
  assert.equal(pageState.assignmentDialogOpen, false)
  assert.equal(vm.$.setupState.assignmentTarget, undefined)

  pageState.actionFailure = true
  pageState.buttons.get(`reassign-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.fieldUpdates.get('ownerDeptId')('20')
  pageState.fieldUpdates.get('ownerUserId')('30')
  pageState.fieldUpdates.get('reason')('改派失败后重试')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.equal(pageState.messages.at(-1)[0], 'error')
  assert.equal(pageState.assignmentDialogOpen, true)
  assert.ok(pageState.buttons.get('assignment-submit'))
  pageState.actionFailure = false
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.deepEqual(pageState.actionCalls.at(-1), {
    type: 'assign',
    params: { id: LARGE_PROCESS_TASK_ID, ownerDeptId: '20', ownerUserId: '30', reason: '改派失败后重试' }
  })
  assert.equal(pageState.assignmentDialogOpen, false)

  pageState.buttons.get(`supplement-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.fieldUpdates.get('ownerDeptId')(LARGE_OWNER_DEPT_ID)
  pageState.fieldUpdates.get('ownerUserId')(LARGE_OWNER_USER_ID)
  pageState.fieldUpdates.get('reason')('高位补派')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.deepEqual(pageState.actionCalls.at(-1), {
    type: 'supplement',
    params: { id: LARGE_PROCESS_TASK_ID, ownerDeptId: LARGE_OWNER_DEPT_ID, ownerUserId: LARGE_OWNER_USER_ID, reason: '高位补派' }
  })
  assert.equal(pageState.assignmentDialogOpen, false)

  pageState.buttons.get(`withdraw-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.fieldUpdates.get('reason')('   ')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.equal(pageState.actionCalls.filter(({ type }) => type === 'withdraw').length, 0)
  pageState.fieldUpdates.get('reason')('撤回派工')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.deepEqual(pageState.actionCalls.at(-1), {
    type: 'withdraw',
    params: { id: LARGE_PROCESS_TASK_ID, reason: '撤回派工' }
  })
  assert.equal(vm.$.setupState.actionLoading, false)
  assert.equal(pageState.assignmentDialogOpen, false)
})

serialTest('PH2-018 追加工费支持0、同请求失败重试及金额变更，非法金额不提交', async () => {
  const { vm } = mountPage()
  await flush()
  pageState.list = pageState.list.map(row => ({ ...row, projectType: 'PROCESS' }))
  await vm.$.setupState.getList()
  await flush()
  pageState.buttons.get(`assign-${LARGE_PROCESS_TASK_ID}`).click()
  await flush()
  pageState.fieldUpdates.get('ownerDeptId')(LARGE_OWNER_DEPT_ID)
  pageState.fieldUpdates.get('ownerUserId')(LARGE_OWNER_USER_ID)
  pageState.fieldUpdates.get('additionalLaborAmount')('-1')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.equal(pageState.actionCalls.length, 0)
  pageState.fieldUpdates.get('additionalLaborAmount')('0')
  pageState.actionFailure = true
  pageState.buttons.get('assignment-submit').click()
  await flush()
  const first = pageState.actionCalls.at(-1).params
  assert.equal(first.additionalLaborAmount, '0')
  assert.match(first.feeDate, /^\d{4}-\d{2}-\d{2}$/)
  assert.ok(first.requestId)
  assert.equal(pageState.assignmentDialogOpen, true)
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.deepEqual(pageState.actionCalls.at(-1).params, first)
  pageState.fieldUpdates.get('additionalLaborAmount')('50')
  pageState.buttons.get('assignment-submit').click()
  await flush()
  assert.notEqual(pageState.actionCalls.at(-1).params.requestId, first.requestId)
})

serialTest('无 update 权限不显示派工动作且列表刷新失败保留旧数据', async () => {
  mountPage(['project:process-task:query'])
  await flush()
  assert.equal(pageState.buttons.has(`assign-${LARGE_PROCESS_TASK_ID}`), false)
  assert.equal(pageState.buttons.has(`supplement-${LARGE_PROCESS_TASK_ID}`), false)
  assert.equal(pageState.buttons.has(`withdraw-${LARGE_PROCESS_TASK_ID}`), false)

  pageState.permissions.add('project:process-task:update')
  const retryPage = mountPage()
  await flush()
  pageState.pageFailure = true
  await retryPage.vm.$.setupState.getList()
  await flush()
  assert.deepEqual(pageState.tableData, initialRows)
  assert.equal(pageState.messages.at(-1)[0], 'error')
  pageState.pageFailure = false
  pageState.buttons.get('list-retry').click()
  await flush()
  assert.deepEqual(pageState.tableData, initialRows)
})
