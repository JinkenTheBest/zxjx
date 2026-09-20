import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import { createServer } from 'vite'
import ts from 'typescript'
import { createRenderer, defineComponent, h, nextTick } from 'vue'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const require = createRequire(import.meta.url)
const vuePath = require.resolve('vue')
const vueExportNames = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridgeSource = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExportNames.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')
const bareVueImportPattern = /(?:\bfrom\s+|\bimport\s*)['"]vue['"]/
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const pagePrefix = '\0pc-tenant-page:'
const virtualIds = {
  vue: '@pc-tenant-vue',
  tenantApi: '@pc-tenant-api',
  tenantPackageApi: '@pc-tenant-package-api',
  dict: '@pc-tenant-dict',
  formatTime: '@pc-tenant-format-time',
  download: '@pc-tenant-download',
  constants: '@pc-tenant-constants',
  elementPlus: '@pc-tenant-element-plus',
  i18n: '@pc-tenant-i18n',
  request: '@pc-tenant-request',
  tenantForm: '@pc-tenant-form'
}
const tenantFile = path.join(appRoot, 'src/views/system/tenant/index.vue')
const tenantFormFile = path.join(appRoot, 'src/views/system/tenant/TenantForm.vue')
const tenantPageId = pagePrefix + tenantFile
const tenantFormPageId = pagePrefix + tenantFormFile

const compilePage = async (filename) => {
  let source = await readFile(filename, 'utf8')
  const autoImports = `import { ref, computed, reactive, onMounted } from '${virtualIds.vue}'\nimport { useMessage } from '${virtualIds.elementPlus}'\nimport { useI18n } from '${virtualIds.i18n}'`
  source = source.replace('<script lang="ts" setup>', `<script lang="ts" setup>\n${autoImports}`)
  source = source
    .replaceAll("'@/api/system/tenant'", `'${virtualIds.tenantApi}'`)
    .replaceAll("'@/api/system/tenantPackage'", `'${virtualIds.tenantPackageApi}'`)
    .replaceAll("'@/utils/dict'", `'${virtualIds.dict}'`)
    .replaceAll("'@/utils/formatTime'", `'${virtualIds.formatTime}'`)
    .replaceAll("'@/utils/download'", `'${virtualIds.download}'`)
    .replaceAll("'@/utils/constants'", `'${virtualIds.constants}'`)
    .replaceAll("'./TenantForm.vue'", `'${virtualIds.tenantForm}'`)
  const descriptor = compiler.parse(source, { filename }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id: filename })
  let script = compiler.rewriteDefault(scriptResult.content, '__sfc_main', ['typescript'])
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    ssr: false,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  const compiled = ts.transpileModule(
    `${script}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
  return compiled.replaceAll("'vue'", `'${virtualIds.vue}'`).replaceAll('"vue"', `"${virtualIds.vue}"`)
}

const virtualPlugin = {
  name: 'pc-tenant-test-virtuals',
  resolveId(id) {
    if (Object.values(virtualIds).includes(id)) return id
    if (id.includes('api/system/tenantPackage')) return virtualIds.tenantPackageApi
    if (id.includes('api/system/tenant')) return virtualIds.tenantApi
    if (id.includes('utils/dict')) return virtualIds.dict
    if (id.includes('utils/formatTime')) return virtualIds.formatTime
    if (id.includes('utils/download')) return virtualIds.download
    if (id.includes('utils/constants')) return virtualIds.constants
    if (id.includes('config/axios')) return virtualIds.request
    if (id === tenantFile || id === tenantPageId) return tenantPageId
    if (id === tenantFormFile || id === tenantFormPageId) return tenantFormPageId
    if (id.startsWith(pagePrefix)) return id
    return undefined
  },
  transform(code, id) {
    if ((id.startsWith(pagePrefix) || Object.values(virtualIds).includes(id)) && bareVueImportPattern.test(code)) {
      throw new Error(`Bare Vue import escaped the fixture bridge: ${id}`)
    }
    return undefined
  },
  async load(id) {
    if (id === virtualIds.vue) return vueBridgeSource
    if (id === virtualIds.tenantApi) {
      return `export const getTenantPage = (params) => globalThis.__pcTenantApi.page(params)
export const getTenant = (id) => globalThis.__pcTenantApi.get(id)
export const createTenant = (data) => globalThis.__pcTenantApi.create(data)
export const updateTenant = (data) => globalThis.__pcTenantApi.update(data)
export const exportTenant = (params) => globalThis.__pcTenantApi.export(params)
export const TenantApiMarker = 'tenant-api'`
    }
    if (id === virtualIds.tenantPackageApi) {
      return `export const getTenantPackageList = () => globalThis.__pcTenantApi.packages()
export const TenantPackageMarker = 'tenant-package-api'`
    }
    if (id === virtualIds.dict) {
      return `export const DICT_TYPE = { COMMON_STATUS: 'common_status' }
export const getIntDictOptions = () => [{ label: '启用', value: 0 }, { label: '停用', value: 1 }]`
    }
    if (id === virtualIds.formatTime) return `export const dateFormatter = () => ''`
    if (id === virtualIds.download) return `export default { excel() {} }`
    if (id === virtualIds.constants) return `export const CommonStatusEnum = { ENABLE: 0, DISABLE: 1 }`
    if (id === virtualIds.elementPlus) {
      return `export const useMessage = () => globalThis.__pcTenantMessages`
    }
    if (id === virtualIds.i18n) return `export const useI18n = () => ({ t: (key) => key })`
    if (id === virtualIds.request) {
      return `const request = { get() {}, post() {}, put() {}, download() {}, delete() {} }
export default request`
    }
    if (id === virtualIds.tenantForm) {
      return `import { defineComponent, h } from '${virtualIds.vue}'
export default defineComponent({ setup(_, { expose }) { expose({ open() {} }); return () => h('div') } })`
    }
    if (id.startsWith(pagePrefix)) return compilePage(id.slice(pagePrefix.length))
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

const GenericStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})

const DatePickerStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: [String, Number], valueFormat: String, editable: Boolean },
  setup(props, context) {
    globalThis.__pcTenantDatePicker = {
      selectDate(date) {
        const value = props.valueFormat === 'x' ? date.getTime() : date
        context.emit('update:modelValue', value)
        context.emit('change', value)
      },
      clear() {
        context.emit('update:modelValue', null)
        context.emit('change', null)
      }
    }
    return () => h(
      'div',
      { ...context.attrs, editable: props.editable, 'value-format': props.valueFormat },
      context.slots.default?.()
    )
  }
})

const ButtonStub = defineComponent({
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  setup(props, context) {
    return () => h('button', { ...context.attrs, disabled: props.disabled, onClick: context.attrs.onClick }, context.slots.default?.())
  }
})

const InputStub = defineComponent({
  inheritAttrs: false,
  props: { maxlength: [String, Number], modelValue: [String, Number] },
  setup(props, context) { return () => h('input', { ...context.attrs, maxlength: props.maxlength, value: props.modelValue }) }
})

const FormStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    const fieldErrors = globalThis.__pcTenantFieldErrors
    context.expose({
      validate: async () => {
        for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]
        const model = context.attrs.model?.value ?? context.attrs.model ?? {}
        const rules = context.attrs.rules ?? {}
        for (const [field, fieldRules] of Object.entries(rules)) {
          for (const rule of fieldRules) {
            const value = model[field]
            if (rule.required && (value === undefined || value === null || value === '')) {
              fieldErrors[field] = rule.message
              return false
            }
            if (rule.max && typeof value === 'string' && [...value].length > rule.max) {
              fieldErrors[field] = rule.message
              return false
            }
            if (rule.validator) {
              let validationError
              await new Promise((resolve) => rule.validator(rule, value, (error) => {
                validationError = error
                resolve()
              }))
              if (validationError) {
                fieldErrors[field] = validationError.message ?? String(validationError)
                return false
              }
            }
          }
        }
        return true
      },
      resetFields() {},
      clearValidate() {}
    })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})

const DialogStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: Boolean },
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})

const TableColumnStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    return () => h('div', { class: 'table-column' }, context.slots.default?.({ row: globalThis.__pcTenantRows?.[0] }))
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

const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

let server
let renderer
let tenantPage
let tenantFormPage

const mountPage = (page) => {
  const app = renderer.createApp(page)
  for (const name of [
    'ContentWrap', 'Pagination', 'Icon', 'DocAlert', 'doc-alert', 'ElOption', 'ElSelect',
    'ElInputNumber', 'ElInputTag', 'ElRadioGroup', 'ElRadio', 'ElTag', 'DictTag'
  ]) app.component(name, GenericStub)
  app.component('ElDatePicker', DatePickerStub)
  app.component('ElButton', ButtonStub)
  app.component('el-button', ButtonStub)
  app.component('ElInput', InputStub)
  app.component('el-input', InputStub)
  app.component('ElForm', FormStub)
  app.component('el-form', FormStub)
  app.component('Dialog', DialogStub)
  app.component('ElFormItem', GenericStub)
  app.component('el-form-item', GenericStub)
  app.component('ElTable', GenericStub)
  app.component('el-table', GenericStub)
  app.component('ElTableColumn', TableColumnStub)
  app.component('el-table-column', TableColumnStub)
  app.component('TenantForm', GenericStub)
  app.config.errorHandler = () => {}
  app.directive('loading', {})
  app.directive('hasPermi', {})
  const root = { type: 'root', props: {}, children: [], parent: null }
  const vm = app.mount(root)
  return { app, root, vm }
}

before(async () => {
  server = await createServer({
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [virtualPlugin],
    root: appRoot,
    resolve: { alias: { '@': path.join(appRoot, 'src') } },
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  tenantPage = (await server.ssrLoadModule(tenantPageId)).default
  tenantFormPage = (await server.ssrLoadModule(tenantFormPageId)).default
  renderer = createRenderer(hostOperations)
})

beforeEach(() => {
  const row = {
    id: 7, name: '租户 A', contactName: '联系人', contactMobile: '13800000000', status: 0,
    packageId: 1, accountCount: 10, expireTime: 1735689600000, websites: [], createTime: 1735689600000
  }
  globalThis.__pcTenantRows = [row]
  globalThis.__pcTenantMessages = {
    confirmations: [], errors: [], successes: [],
    confirm(text) { this.confirmations.push(text); return Promise.resolve(globalThis.__pcTenantConfirm?.() ?? true) },
    error(message) { this.errors.push(message) },
    success(message) { this.successes.push(message) },
    delConfirm() { return true },
    exportConfirm() { return true }
  }
  globalThis.__pcTenantFieldErrors = {}
  globalThis.__pcTenantDatePicker = undefined
  globalThis.__pcTenantConfirm = undefined
  globalThis.__pcTenantApi = {
    page: async () => ({ list: globalThis.__pcTenantRows, total: 1 }),
    get: async () => globalThis.__pcTenantRows[0],
    create: async () => 8,
    update: async (data) => { globalThis.__pcTenantRows[0] = { ...globalThis.__pcTenantRows[0], ...data }; return true },
    export: async () => new Blob(),
    packages: async () => [{ id: 1, name: '标准套餐' }]
  }
})

after(async () => { await server.close() })

test('tenant page has no deletion controls or deletion actions and offers status toggle', async () => {
  const mounted = mountPage(tenantPage)
  const state = mounted.vm.$.setupState
  await flush()

  assert.equal(state.handleDelete, undefined)
  assert.equal(state.handleDeleteBatch, undefined)
  assert.doesNotMatch(collectText(mounted.root), /删除|批量删除/)
  assert.ok(findNodes(mounted.root, (node) => collectText(node) === '停用')[0])
  assert.ok(findNodes(mounted.root, (node) => node.props?.['value-format'] === 'x')[0])
})

test('tenant status change confirms, prevents concurrent requests, preserves row on failure and shows backend msg', async () => {
  const update = createDeferred()
  let updateCalls = 0
  globalThis.__pcTenantConfirm = () => true
  globalThis.__pcTenantApi.update = async () => { updateCalls += 1; return update.promise }
  const mounted = mountPage(tenantPage)
  const state = mounted.vm.$.setupState
  await flush()

  assert.equal(typeof state.handleStatusChange, 'function')
  const first = state.handleStatusChange(state.list[0])
  const second = state.handleStatusChange(state.list[0])
  await flush()
  assert.equal(updateCalls, 1)
  assert.match(globalThis.__pcTenantMessages.confirmations[0], /停用后该租户所有账号将被注销并无法登录或操作，重新启用后需要重新登录/)
  update.reject({ msg: '后端拒绝停用' })
  await Promise.all([first, second])
  assert.equal(state.list[0].status, 0)
  assert.deepEqual(globalThis.__pcTenantMessages.errors, ['后端拒绝停用'])
})

test('tenant status change updates both disable and re-enable states after success', async () => {
  const updates = []
  globalThis.__pcTenantApi.update = async (data) => {
    updates.push(data)
    globalThis.__pcTenantRows[0] = { ...globalThis.__pcTenantRows[0], ...data }
    return true
  }
  const mounted = mountPage(tenantPage)
  const state = mounted.vm.$.setupState
  await flush()

  await state.handleStatusChange(state.list[0])
  assert.equal(updates[0].status, 1)
  assert.equal(state.list[0].status, 1)
  assert.match(globalThis.__pcTenantMessages.confirmations[0], /被注销并无法登录或操作/)

  await state.handleStatusChange(state.list[0])
  assert.equal(updates[1].status, 0)
  assert.equal(state.list[0].status, 0)
  assert.match(globalThis.__pcTenantMessages.confirmations[1], /确认启用租户/)
})

test('tenant contact validation exposes a 30-character field limit and field error', async () => {
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('create')
  await flush()

  const contactInput = findNodes(
    mounted.root,
    (node) => node.type === 'input' && String(node.props.maxlength) === '30'
  )[0]
  assert.ok(contactInput)
  const contactLengthRule = state.formRules.contactName.find((rule) => rule.max === 30)
  assert.equal(contactLengthRule?.max, 30)
  assert.equal(contactLengthRule?.message, '联系人最多30个字符')
})

test('tenant form rejects invalid expiry timestamps without requesting or reporting success', async () => {
  let createCalls = 0
  globalThis.__pcTenantApi.create = async () => { createCalls += 1; return 8 }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('create')
  await flush()

  state.formData.expireTime = 'not-a-date'
  await state.submitForm()

  assert.equal(createCalls, 0)
  assert.equal(globalThis.__pcTenantMessages.successes.length, 0)
  const expiryRule = state.formRules.expireTime.find((rule) => rule.validator)
  let validationError
  expiryRule.validator(expiryRule, state.formData.expireTime, (error) => { validationError = error })
  assert.equal(validationError?.message, '过期时间必须是有效的时间戳')
  assert.equal(state.formData.expireTime, 'not-a-date')
})

test('tenant expiry picker is not editable so invalid keyboard text cannot reach submit', async () => {
  const mounted = mountPage(tenantFormPage)
  await mounted.vm.$.exposed.open('create')
  await flush()

  const expiryPicker = findNodes(
    mounted.root,
    (node) => node.props?.placeholder === '请选择过期时间'
  )[0]
  assert.ok(expiryPicker)
  assert.equal(expiryPicker.props.editable, false)
})

test('tenant update preserves the original time when the selected date changes', async () => {
  const originalExpireTime = 1789015588000
  const selectedDateAtLocalMidnight = 1789660800000
  globalThis.__pcTenantRows[0].expireTime = originalExpireTime
  const updates = []
  globalThis.__pcTenantApi.update = async (data) => { updates.push(data); return true }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('update', 7)
  await flush()

  globalThis.__pcTenantDatePicker.selectDate(new Date(selectedDateAtLocalMidnight))
  Object.assign(state.formData, {
    username: 'admin-a',
    password: 'secret',
  })
  await state.submitForm()

  assert.equal(updates.length, 1)
  assert.equal(updates[0].expireTime, 1789706788000)
})

test('tenant expiry picker clear rejects the update and keeps the required field error', async () => {
  let updateCalls = 0
  globalThis.__pcTenantApi.update = async () => { updateCalls += 1; return true }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('update', 7)
  await flush()

  globalThis.__pcTenantDatePicker.clear()
  await state.submitForm()

  assert.equal(updateCalls, 0)
  assert.equal(globalThis.__pcTenantMessages.successes.length, 0)
  assert.equal(globalThis.__pcTenantFieldErrors.expireTime, '过期时间不能为空')
  assert.equal(state.formData.expireTime, null)
})

test('tenant expiry repeated submit and same-day reselection keep one stable instant', async () => {
  const originalExpireTime = 1789015588000
  const selectedDateAtLocalMidnight = 1789660800000
  globalThis.__pcTenantRows[0].expireTime = originalExpireTime
  const updates = []
  globalThis.__pcTenantApi.update = async (data) => { updates.push(data); return true }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('update', 7)
  await flush()

  globalThis.__pcTenantDatePicker.selectDate(new Date(selectedDateAtLocalMidnight))
  Object.assign(state.formData, { username: 'admin-a', password: 'secret' })
  await state.submitForm()
  await state.submitForm()
    globalThis.__pcTenantDatePicker.selectDate(new Date(selectedDateAtLocalMidnight))
    Object.assign(state.formData, { username: 'admin-a', password: 'secret' })
    await state.submitForm()

  assert.deepEqual(updates.map(({ expireTime }) => expireTime), [1789706788000, 1789706788000, 1789706788000])
})

test('tenant update preserves time when the API returns an epoch string', async () => {
  const originalExpireTime = '1789015588000'
  globalThis.__pcTenantRows[0].expireTime = originalExpireTime
  const updates = []
  globalThis.__pcTenantApi.update = async (data) => { updates.push(data); return true }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('update', 7)
  await flush()

  globalThis.__pcTenantDatePicker.selectDate(new Date(1789660800000))
  Object.assign(state.formData, { username: 'admin-a', password: 'secret' })
  await state.submitForm()

  assert.equal(updates[0].expireTime, 1789706788000)
})

test('tenant expiry preservation remains correct across a deterministic DST boundary', async () => {
  const previousTimeZone = process.env.TZ
  process.env.TZ = 'America/New_York'
  try {
    const originalDate = new Date(2021, 2, 13, 12, 46, 28, 512)
    const selectedDate = new Date(2021, 2, 14, 0, 0, 0, 0)
    globalThis.__pcTenantRows[0].expireTime = originalDate.getTime()
    const updates = []
    globalThis.__pcTenantApi.update = async (data) => { updates.push(data); return true }
    const mounted = mountPage(tenantFormPage)
    const state = mounted.vm.$.setupState
    await mounted.vm.$.exposed.open('update', 7)
    await flush()

    globalThis.__pcTenantDatePicker.selectDate(selectedDate)
    Object.assign(state.formData, { username: 'admin-a', password: 'secret' })
    await state.submitForm()

    const expected = new Date(selectedDate)
    expected.setHours(
      originalDate.getHours(),
      originalDate.getMinutes(),
      originalDate.getSeconds(),
      originalDate.getMilliseconds()
    )
    assert.equal(updates[0].expireTime, expected.getTime())
  } finally {
    if (previousTimeZone === undefined) delete process.env.TZ
    else process.env.TZ = previousTimeZone
  }
})

test('tenant create number and string expiry values do not use update-time snapshots', async () => {
  for (const expireTime of [1735689600000, '1735689600000']) {
    const creates = []
    globalThis.__pcTenantApi.create = async (data) => { creates.push(data); return 8 }
    const mounted = mountPage(tenantFormPage)
    const state = mounted.vm.$.setupState
    await mounted.vm.$.exposed.open('create')
    await flush()

    Object.assign(state.formData, {
      name: '租户 C', packageId: 1, contactName: '联系人', contactMobile: '13800000000',
      accountCount: 10, expireTime, status: 0, username: 'admin-c', password: 'secret'
    })
    await state.submitForm()

    assert.equal(creates.length, 1)
    assert.equal(creates[0].expireTime, expireTime)
  }
})

test('tenant form accepts epoch milliseconds and preserves contact 30/31-character boundaries', async () => {
  const creates = []
  globalThis.__pcTenantApi.create = async (data) => { creates.push(data); return 8 }
  const mounted = mountPage(tenantFormPage)
  const state = mounted.vm.$.setupState
  await mounted.vm.$.exposed.open('create')
  await flush()

  Object.assign(state.formData, {
    name: '租户 B', packageId: 1, contactName: 'x'.repeat(31), contactMobile: '13800000000',
    accountCount: 10, expireTime: '1735689600000', status: 0, username: 'admin-b', password: 'secret'
  })
  await state.submitForm()
  assert.equal(creates.length, 0)
  assert.equal(globalThis.__pcTenantFieldErrors.contactName, '联系人最多30个字符')

  state.formData.contactName = 'x'.repeat(30)
  await state.submitForm()
  assert.equal(creates.length, 1)
  assert.equal(creates[0].expireTime, '1735689600000')
  assert.equal(creates[0].contactName, 'x'.repeat(30))
  assert.equal(globalThis.__pcTenantMessages.successes.length, 1)
})

function createDeferred() {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => { resolve = resolvePromise; reject = rejectPromise })
  return { promise, resolve, reject }
}
