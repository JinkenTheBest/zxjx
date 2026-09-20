import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import ts from 'typescript'
import {
  createRenderer,
  defineComponent,
  h,
  inject,
  nextTick,
  provide
} from 'vue'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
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

const pageFile = path.join(appRoot, 'src/views/project/technicalPrepare/index.vue')
const pagePrefix = '\0pc-technical-prepare-page:'
const pageId = pagePrefix + pageFile
const virtualIds = {
  vue: '@pc-technical-prepare-vue',
  element: '@pc-technical-prepare-element',
  permission: '@pc-technical-prepare-permission',
  api: '@pc-technical-prepare-api',
  attachmentApi: '@pc-technical-prepare-attachment-api',
  userApi: '@pc-technical-prepare-user-api',
  latestRequest: '@pc-technical-prepare-latest-request'
}

const LARGE_PROJECT_ID = '9007199254740993'
const LARGE_PREPARE_ID = '9007199254740995'
const LARGE_OWNER_ID = '9007199254740997'
const LARGE_ATTACHMENT_ID = '9007199254740999'

const state = {
  permissions: new Set(),
  pageCalls: [],
  detailCalls: [],
  createCalls: [],
  updateCalls: [],
  actionCalls: [],
  attachmentListCalls: [],
  attachmentCreateCalls: [],
  list: [],
  detail: undefined,
  createPending: undefined,
  updatePending: undefined,
  updateFailure: false,
  messages: []
}

const resetState = () => {
  state.permissions = new Set()
  state.pageCalls = []
  state.detailCalls = []
  state.createCalls = []
  state.updateCalls = []
  state.actionCalls = []
  state.attachmentListCalls = []
  state.attachmentCreateCalls = []
  state.list = [
    {
      id: LARGE_PREPARE_ID,
      prepareNo: 'TP-001',
      projectId: LARGE_PROJECT_ID,
      technicalOwnerUserId: LARGE_OWNER_ID,
      status: 'pending',
      drawingDescription: '装配图说明',
      processRequirement: '按图施工',
      technicalRequirement: '完成技术交底',
      safetyRequirement: '断电挂牌',
      customData: { source: 'fixture' },
      remark: '待确认'
    },
    {
      id: '9007199254741001',
      prepareNo: 'TP-002',
      projectId: LARGE_PROJECT_ID,
      status: 'returned',
      returnReason: '资料不全',
      customData: {},
      remark: '已退回'
    },
    {
      id: '9007199254741003',
      prepareNo: 'TP-003',
      projectId: LARGE_PROJECT_ID,
      status: 'confirmed',
      customData: {},
      remark: '已确认'
    },
    {
      id: '9007199254741005',
      prepareNo: 'TP-004',
      projectId: LARGE_PROJECT_ID,
      status: 'voided',
      customData: {},
      remark: '已作废'
    }
  ]
  state.detail = { ...state.list[0] }
  state.createPending = undefined
  state.updatePending = undefined
  state.updateFailure = false
  state.messages = []
}

const defer = () => {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

const snapshot = (params) => ({
  pageNo: params.pageNo,
  pageSize: params.pageSize,
  prepareNo: params.prepareNo,
  projectId: params.projectId,
  status: params.status
})

const compilePage = async () => {
  let source = await readFile(pageFile, 'utf8')
  source = source.replace(
    '<script lang="ts" setup>',
    `<script lang="ts" setup>\nimport { ref, reactive, computed, onMounted, watch, nextTick } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.element}'`
  )
  for (const [from, to] of Object.entries({
    '@/api/project/technicalPrepare': virtualIds.api,
    '@/api/project/attachment': virtualIds.attachmentApi,
    '@/api/system/user': virtualIds.userApi,
    '@/utils/permission': virtualIds.permission,
    '@/views/project/foundation/latestRequest.mjs': virtualIds.latestRequest
  })) {
    source = source.replaceAll(`'${from}'`, `'${to}'`)
  }
  const descriptor = compiler.parse(source, { filename: pageFile }).descriptor
  const scriptResult = compiler.compileScript(descriptor, {
    id: pageFile,
    genDefaultAs: '__sfc_main'
  })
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
      `${scriptResult.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
      { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
    )
    .outputText.replaceAll("'vue'", `'${virtualIds.vue}'`)
    .replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-technical-prepare-page-test-virtuals',
  resolveId(id) {
    if (id === pageId || Object.values(virtualIds).includes(id)) return id
    if (id.endsWith('/technicalPrepare/index.vue')) return pageId
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridge
    if (id === virtualIds.element) {
      return `export const useMessage = () => ({
        success: (message) => globalThis.__technicalPrepare.messages.push(['success', message]),
        warning: (message) => globalThis.__technicalPrepare.messages.push(['warning', message]),
        error: (message) => globalThis.__technicalPrepare.messages.push(['error', message])
      })`
    }
    if (id === virtualIds.permission) {
      return `export const checkPermi = (permissions) => globalThis.__technicalPrepare.permissions.has(permissions[0])`
    }
    if (id === virtualIds.userApi) {
      return `export const getSimpleUserList = async () => [
        { id: '${LARGE_OWNER_ID}', username: 'owner-large', nickname: '高位负责人' }
      ]`
    }
    if (id === virtualIds.latestRequest) {
      return await readFile(path.join(appRoot, 'src/views/project/foundation/latestRequest.mjs'), 'utf8')
    }
    if (id === virtualIds.api) {
      return `export const getTechnicalDrawings = (value) => value.drawingFiles || []
      export const ProjectTechnicalPrepareApi = {
        getTechnicalPreparePage: async (params) => {
          const state = globalThis.__technicalPrepare
          state.pageCalls.push((${snapshot.toString()})(params))
          return { list: state.list, total: state.list.length }
        },
        getTechnicalPrepare: async (id) => {
          const state = globalThis.__technicalPrepare
          state.detailCalls.push(id)
          return state.detail
        },
        createTechnicalPrepare: async (data) => {
          const state = globalThis.__technicalPrepare
          state.createCalls.push(data)
          if (state.createPending) return state.createPending.promise
          return '${LARGE_PREPARE_ID}'
        },
        updateTechnicalPrepare: async (data) => {
          const state = globalThis.__technicalPrepare
          state.updateCalls.push(data)
          if (state.updateFailure) throw new Error('保存失败')
          if (state.updatePending) return state.updatePending.promise
          return true
        },
        confirmTechnicalPrepare: async (id, reason) => {
          const state = globalThis.__technicalPrepare
          state.actionCalls.push({ type: 'confirm', id, reason })
          return true
        },
        returnTechnicalPrepare: async (id, reason) => {
          const state = globalThis.__technicalPrepare
          state.actionCalls.push({ type: 'return', id, reason })
          return true
        },
        voidTechnicalPrepare: async (id, reason) => {
          const state = globalThis.__technicalPrepare
          state.actionCalls.push({ type: 'void', id, reason })
          return true
        }
      }`
    }
    if (id === virtualIds.attachmentApi) {
      return `export const ProjectAttachmentApi = {
        list: async (objectCode, bizId) => {
          const state = globalThis.__technicalPrepare
          state.attachmentListCalls.push({ objectCode, bizId })
          return []
        },
        create: async (data) => {
          const state = globalThis.__technicalPrepare
          state.attachmentCreateCalls.push(data)
          return '${LARGE_ATTACHMENT_ID}'
        }
      }`
    }
    if (id === pageId) return compilePage()
    return undefined
  }
}

const TABLE_ROWS = Symbol('technical-prepare-table-rows')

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
    return { type: '#text', text: String(text), props: {}, children: [], parent: null }
  },
  createComment(text) {
    return { type: '#comment', text, props: {}, children: [], parent: null }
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
  cloneNode(element) {
    return { ...element }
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
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) {
    return () =>
      h(
        'button',
        { ...context.attrs, disabled: props.disabled, loading: props.loading },
        context.slots.default?.()
      )
  }
})

const InputStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: [String, Number], default: '' } },
  setup(props, context) {
    return () => h('input', { ...context.attrs, value: props.modelValue })
  }
})

const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    const expose = context.expose
    expose({
      resetFields: () => {
        globalThis.__technicalPrepare.formResetCount += 1
      },
      clearValidate: () => undefined,
      validate: async () => undefined
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})

const TableStub = defineComponent({
  inheritAttrs: false,
  props: { data: { type: Array, default: () => [] } },
  setup(props, context) {
    provide(TABLE_ROWS, props)
    return () => h('div', { class: 'el-table' }, context.slots.default?.())
  }
})

const TableColumnStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    const table = inject(TABLE_ROWS)
    return () =>
      h(
        'div',
        { class: 'el-table-column' },
        (table?.data || []).map((row) => context.slots.default?.({ row }))
      )
  }
})

const DialogStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: Boolean, title: String },
  setup(props, context) {
    return () =>
      props.modelValue
        ? h('section', { 'data-dialog': props.title }, [
            context.slots.default?.(),
            context.slots.footer?.()
          ])
        : null
  }
})

const AlertStub = defineComponent({
  inheritAttrs: false,
  props: { title: String },
  setup(props, context) {
    return () => h('div', { ...context.attrs, role: 'alert' }, props.title)
  }
})

const UploadFileStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () =>
      h(
        'button',
        {
          'data-test': 'upload-file',
          onClick: () =>
            context.emit('uploaded', {
              url: 'https://files.example/technical.pdf',
              name: 'technical.pdf',
              type: 'application/pdf',
              size: 1024
            })
        },
        '上传文件'
      )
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

const findButton = (root, dataTest) => {
  const button = findNodes(root, (node) => node.type === 'button' && node.props['data-test'] === dataTest)[0]
  assert.ok(button, `expected button ${dataTest}`)
  return button
}

const setField = (root, field, value) => {
  const input = findNodes(root, (node) => node.type === 'input' && node.props['data-field'] === field)[0]
  assert.ok(input, `expected input ${field}`)
  input.props['onUpdate:modelValue']?.(value)
}

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

let server
let renderer
let page

const mountPage = () => {
  const app = renderer.createApp(page)
  for (const name of ['ContentWrap', 'el-form-item', 'el-option', 'el-descriptions', 'el-descriptions-item', 'el-link', 'Pagination', 'Icon']) {
    app.component(name, GenericStub)
  }
  for (const name of ['el-alert', 'ElAlert', 'el-tag', 'ElTag']) app.component(name, AlertStub)
  for (const name of ['el-input', 'el-input-number', 'el-select', 'ProjectSelect']) app.component(name, InputStub)
  for (const name of ['el-form', 'ElForm']) app.component(name, FormStub)
  for (const name of ['el-table', 'ElTable']) app.component(name, TableStub)
  for (const name of ['el-table-column', 'ElTableColumn']) app.component(name, TableColumnStub)
  for (const name of ['el-button', 'ElButton']) app.component(name, ButtonStub)
  for (const name of ['Dialog', 'el-dialog']) app.component(name, DialogStub)
  app.component('CustomFieldsEditor', defineComponent({
    props: ['modelValue'],
    setup(props, context) {
      return () => h('input', {
        'data-field': 'customData',
        value: JSON.stringify(props.modelValue),
        'onUpdate:modelValue': (value) => context.emit('update:modelValue', JSON.parse(value))
      })
    }
  }))
  app.component('UploadFile', UploadFileStub)
  app.directive('loading', {})
  app.directive('hasPermi', {})
  app.config.errorHandler = (error) => {
    throw error
  }
  const root = { type: 'root', props: {}, children: [], parent: null }
  app.mount(root)
  return { app, root }
}

before(async () => {
  globalThis.__technicalPrepare = state
  server = await createServer({
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    root: appRoot,
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  page = (await server.ssrLoadModule(pageId)).default
  renderer = createRenderer(hostOperations)
})

after(async () => {
  await server.close()
})

beforeEach(() => {
  resetState()
  state.formResetCount = 0
})

test('query is available while write permissions, high Long IDs and single-submit locks remain enforced', async () => {
  const denied = mountPage()
  await flush()
  assert.equal(state.pageCalls.length, 1)
  assert.equal(findNodes(denied.root, (node) => node.props['data-test'] === 'technical-create').length, 0)

  state.permissions = new Set([
    'project:technical-prepare:create',
    'project:technical-prepare:update'
  ])
  const mounted = mountPage()
  await flush()
  assert.deepEqual(state.pageCalls[0], { pageNo: 1, pageSize: 10, prepareNo: undefined, projectId: undefined, status: undefined })
  assert.ok(findButton(mounted.root, 'technical-create'))
  for (const row of state.list) {
    assert.ok(findButton(mounted.root, `technical-edit-${row.id}`))
  }

  findButton(mounted.root, 'technical-create').props.onClick()
  await flush()
  setField(mounted.root, 'prepareNo', 'TP-CREATE')
  setField(mounted.root, 'projectId', `000${LARGE_PROJECT_ID}`)
  setField(mounted.root, 'technicalOwnerUserId', LARGE_OWNER_ID)
  setField(mounted.root, 'customData', '{"source":"pc"}')
  state.createPending = defer()
  const createSubmit = findButton(mounted.root, 'technical-submit')
  const firstCreate = createSubmit.props.onClick()
  const secondCreate = createSubmit.props.onClick()
  await flush()
  assert.equal(state.createCalls.length, 1)
  assert.deepEqual(state.createCalls[0], {
    prepareNo: 'TP-CREATE',
    projectId: LARGE_PROJECT_ID,
    technicalOwnerUserId: LARGE_OWNER_ID,
    drawingFiles: [],
    drawingDescription: '',
    processRequirement: '',
    technicalRequirement: '',
    safetyRequirement: '',
    customData: { source: 'pc' },
    remark: ''
  })
  state.createPending.resolve(LARGE_PREPARE_ID)
  await Promise.all([firstCreate, secondCreate])
  await flush()
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '新增技术准备').length, 0)
  assert.equal(state.pageCalls.length, 3)

  findButton(mounted.root, `technical-edit-${LARGE_PREPARE_ID}`).props.onClick()
  await flush()
  assert.equal(state.detailCalls.at(-1), LARGE_PREPARE_ID)
  assert.equal(findNodes(mounted.root, (node) => node.type === 'input' && node.props['data-field'] === 'projectId')[0].props.value, LARGE_PROJECT_ID)
  assert.equal(findNodes(mounted.root, (node) => node.type === 'input' && node.props['data-field'] === 'projectId')[0].props.disabled, true)
  setField(mounted.root, 'prepareNo', 'TP-EDIT')
  setField(mounted.root, 'technicalOwnerUserId', '')
  setField(mounted.root, 'processRequirement', '')
  setField(mounted.root, 'customData', '{}')
  state.updatePending = defer()
  const updateSubmit = findButton(mounted.root, 'technical-submit')
  const firstUpdate = updateSubmit.props.onClick()
  updateSubmit.props.onClick()
  await flush()
  assert.equal(state.updateCalls.length, 1)
  assert.equal(state.updateCalls[0].id, LARGE_PREPARE_ID)
  assert.equal(state.updateCalls[0].projectId, LARGE_PROJECT_ID)
  assert.equal(state.updateCalls[0].technicalOwnerUserId, null)
  assert.equal(state.updateCalls[0].processRequirement, '')
  assert.deepEqual(state.updateCalls[0].customData, {})
  state.updatePending.resolve(true)
  await firstUpdate
  await flush()
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '编辑技术准备').length, 0)
})

test('retired actions remain absent even with their permissions and all historical states remain editable', async () => {
  state.permissions = new Set(['project:technical-prepare:update', 'project:technical-prepare:confirm', 'project:technical-prepare:return', 'project:technical-prepare:void'])
  const mounted = mountPage()
  await flush()
  for (const row of state.list) {
    assert.ok(findButton(mounted.root, `technical-edit-${row.id}`))
    for (const action of ['confirm', 'return', 'void']) {
      assert.equal(findNodes(mounted.root, (node) => node.props['data-test'] === `technical-${action}-${row.id}`).length, 0)
    }
  }
  assert.equal(state.actionCalls.length, 0)
})

test('failed edit keeps input and dialog open, then retries using the exact ID', async () => {
  state.permissions = new Set(['project:technical-prepare:update'])
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, `technical-edit-${LARGE_PREPARE_ID}`).props.onClick()
  await flush()
  setField(mounted.root, 'processRequirement', '更新工艺要求')
  state.updateFailure = true
  await findButton(mounted.root, 'technical-submit').props.onClick()
  await flush()
  assert.match(collectText(mounted.root), /保存失败/)
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '编辑技术准备').length, 1)
  assert.equal(findNodes(mounted.root, (node) => node.type === 'input' && node.props['data-field'] === 'processRequirement')[0].props.value, '更新工艺要求')
  state.updateFailure = false
  await findButton(mounted.root, 'technical-submit').props.onClick()
  await flush()
  assert.equal(state.updateCalls.at(-1).id, LARGE_PREPARE_ID)
  assert.equal(state.updateCalls.at(-1).processRequirement, '更新工艺要求')
  assert.equal(findNodes(mounted.root, (node) => node.props['data-dialog'] === '编辑技术准备').length, 0)
})

test('formal upload association uses uploaded metadata and exact preparation ID', async () => {
  state.permissions = new Set(['project:technical-prepare:query', 'project:technical-prepare:update'])
  const mounted = mountPage()
  await flush()
  findButton(mounted.root, `technical-edit-${LARGE_PREPARE_ID}`).props.onClick()
  await flush()
  assert.equal(state.attachmentListCalls.at(-1).bizId, LARGE_PREPARE_ID)
  findNodes(mounted.root, (node) => node.type === 'button' && node.props['data-test'] === 'upload-file').at(-1).props.onClick()
  await flush()
  findButton(mounted.root, 'technical-attachment-submit').props.onClick()
  await flush()
  assert.deepEqual(state.attachmentCreateCalls.at(-1), {
    objectCode: 'project_technical_prepare',
    bizId: LARGE_PREPARE_ID,
    fileName: 'technical.pdf',
    fileUrl: 'https://files.example/technical.pdf',
    fileType: 'application/pdf',
    fileSize: 1024
  })
})
