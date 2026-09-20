import assert from 'node:assert/strict'
import test from 'node:test'
import fs from 'node:fs'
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
const ids = {
  brand: '\0pc-login-brand',
  form: '\0pc-login-form',
  components: '@pc-login-components',
  vue: '@pc-login-vue',
  elementPlus: '@pc-login-element-plus',
  auth: '@pc-login-auth',
  permission: '@pc-login-permission',
  api: '@pc-login-api',
  useLogin: '@pc-login-use-login',
  useIcon: '@pc-login-use-icon',
  formTitle: '@pc-login-form-title'
}
const vueExports = Object.keys(require(vuePath)).filter(
  (name) => /^[A-Za-z_$][\w$]*$/.test(name) && name !== 'default'
)
const vueBridge = [
  "import { createRequire } from 'node:module'",
  `const vue = createRequire(${JSON.stringify(vuePath)})(${JSON.stringify(vuePath)})`,
  ...vueExports.map((name) => `export const ${name} = vue[${JSON.stringify(name)}]`)
].join('\n')

const state = {
  captchaEnabled: false,
  loginCalls: [],
  loginDeferred: null,
  cachedLoginForm: null,
  token: null,
  pushed: [],
  verifyShows: 0,
  completeCaptcha: null,
  inputs: [],
  buttons: []
}

const compileSfc = (file, id, replacements) => {
  let source = fs.readFileSync(file, 'utf8')
  for (const [from, to] of replacements) source = source.replaceAll(from, to)
  const descriptor = compiler.parse(source, { filename: path.basename(file) }).descriptor
  const scriptResult = compiler.compileScript(descriptor, { id, genDefaultAs: '__sfc_main' })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: path.basename(file),
    id,
    compilerOptions: { bindingMetadata: scriptResult.bindings }
  })
  if (template.errors.length) throw template.errors[0]
  return ts.transpileModule(
    `${scriptResult.content}\n${template.code}\n__sfc_main.render = render\nexport default __sfc_main`,
    { compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ESNext } }
  ).outputText
    .replaceAll("'vue'", `'${ids.vue}'`)
    .replaceAll('"vue"', `"${ids.vue}"`)
}

const compileBrand = () =>
  compileSfc(path.join(root, 'src/views/Login/BrandLogin.vue'), ids.brand, [
    ["from './components'", `from '${ids.components}'`],
    ['import.meta.env.VITE_APP_TITLE', "'项目协同平台'"]
  ])

const compileForm = () =>
  compileSfc(path.join(root, 'src/views/Login/components/LoginForm.vue'), ids.form, [
    ["import LoginFormTitle from './LoginFormTitle.vue'", `import LoginFormTitle from '${ids.formTitle}'`],
    ["import type { RouteLocationNormalizedLoaded } from 'vue-router'", "type RouteLocationNormalizedLoaded = { query?: Record<string, unknown> }"],
    ["import { ElLoading } from 'element-plus'", `import { ElLoading } from '${ids.elementPlus}'`],
    ["import { useIcon } from '@/hooks/web/useIcon'", `import { useIcon } from '${ids.useIcon}'`],
    ["import * as authUtil from '@/utils/auth'", `import * as authUtil from '${ids.auth}'`],
    ["import { usePermissionStore } from '@/store/modules/permission'", `import { usePermissionStore } from '${ids.permission}'`],
    ["import * as LoginApi from '@/api/login'", `import * as LoginApi from '${ids.api}'`],
    ["import { LoginStateEnum, useFormValid, useLoginState } from './useLogin'", `import { LoginStateEnum, useFormValid, useLoginState } from '${ids.useLogin}'`],
    ["<script lang=\"ts\" setup>", `<script lang="ts" setup>\nimport { computed, onMounted, reactive, ref, unref, watch } from '${ids.vue}'\nconst useI18n = () => ({ t: (key) => ({ 'login.usernamePlaceholder': '账号', 'login.passwordPlaceholder': '密码', 'login.login': '登录', 'login.tenantNamePlaceholder': '租户名称', 'login.remember': '记住我', 'login.forgetPassword': '忘记密码', 'login.btnMobile': '手机号登录', 'login.btnQRCode': '二维码登录', 'login.btnRegister': '注册', 'login.otherLogin': '其它登录方式' }[key] || key) })\nconst useMessage = () => ({ error() {}, prompt: async () => ({ action: 'cancel' }) })\nconst useRouter = () => ({ currentRoute: ref({ query: {} }), push: async (route) => { globalThis.__pcLoginPageState.pushed.push(route) } })\nconst required = { required: true }`],
    ["import.meta.env.VITE_APP_CAPTCHA_ENABLE", "globalThis.__pcLoginPageState.captchaEnabled ? 'true' : 'false'"],
    ["import.meta.env.VITE_APP_TENANT_ENABLE", "'false'"],
    ["import.meta.env.VITE_APP_DEFAULT_LOGIN_TENANT", "''"],
    ["import.meta.env.VITE_APP_DEFAULT_LOGIN_USERNAME", "''"],
    ["import.meta.env.VITE_APP_DEFAULT_LOGIN_PASSWORD", "''"]
  ])

const plugin = {
  name: 'pc-login-page-test-virtuals',
  resolveId(id) {
    if (id === ids.brand || id === ids.form || Object.values(ids).includes(id)) return id
    return undefined
  },
  load(id) {
    if (id === ids.brand) return compileBrand()
    if (id === ids.form) return compileForm()
    if (id === ids.vue) return vueBridge
    if (id === ids.components) {
      return `import LoginForm from ${JSON.stringify(ids.form)}\nexport { LoginForm }\nexport const ForgetPasswordForm = { setup: () => () => '忘记密码' }`
    }
    if (id === ids.formTitle) return `export default { setup: () => () => null }`
    if (id === ids.elementPlus) return `export const ElLoading = { service: () => ({ close() {} }) }`
    if (id === ids.useIcon) return `export const useIcon = ({ icon }) => icon`
    if (id === ids.auth) {
      return `
export const getLoginForm = () => globalThis.__pcLoginPageState.cachedLoginForm
export const setLoginForm = (value) => { globalThis.__pcLoginPageState.cachedLoginForm = value }
export const removeLoginForm = () => { globalThis.__pcLoginPageState.cachedLoginForm = null }
export const setTenantId = () => {}
export const getTenantId = () => undefined
export const setToken = (value) => { globalThis.__pcLoginPageState.token = value }
`
    }
    if (id === ids.permission) return `export const usePermissionStore = () => ({ addRouters: [{ path: '/index' }] })`
    if (id === ids.api) {
      return `
export const login = (payload) => {
  const state = globalThis.__pcLoginPageState
  state.loginCalls.push({ ...payload })
  return state.loginDeferred.promise
}
export const getTenantIdByName = async () => undefined
export const getTenantByWebsite = async () => undefined
export const socialAuthRedirect = async () => ''
`
    }
    if (id === ids.useLogin) {
      return `
import { ref } from ${JSON.stringify(ids.vue)}
export const LoginStateEnum = { LOGIN: 0, REGISTER: 1, RESET_PASSWORD: 2, MOBILE: 3, QR_CODE: 4 }
export const useLoginState = () => { const state = ref(0); return { setLoginState: (value) => { state.value = value }, getLoginState: state } }
export const useFormValid = (form) => ({ validForm: async () => (await form.value?.validate?.()) ? {} : null })
`
    }
    return undefined
  }
}

const hostOperations = {
  patchProp(element, key, _previous, next) { element.props[key] = next },
  insert(element, parent) { element.parent = parent; parent.children.push(element) },
  remove(element) { if (element.parent) element.parent.children = element.parent.children.filter((child) => child !== element) },
  createElement(type) { return { type, props: {}, children: [], parent: null, style: {} } },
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

const passthroughStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) { return () => h('div', context.attrs, context.slots.default?.()) }
})
const formStub = defineComponent({
  inheritAttrs: false,
  setup(_props, context) {
    context.expose({ validate: async () => true })
    return () => h('form', context.attrs, context.slots.default?.())
  }
})
const formItemStub = defineComponent({ inheritAttrs: false, setup: (_props, context) => () => h('div', context.attrs, context.slots.default?.()) })
const inputStub = defineComponent({
  inheritAttrs: false,
  props: { modelValue: { type: String, default: '' } },
  setup(props, context) {
    const update = context.attrs['onUpdate:modelValue']
    state.inputs.push({ placeholder: context.attrs.placeholder, update })
    return () => h('input', {
      value: props.modelValue,
      placeholder: context.attrs.placeholder,
      onInput: (event) => update?.(event.target?.value)
    })
  }
})
const buttonStub = defineComponent({
  inheritAttrs: false,
  props: { title: { type: String, default: '' }, loading: Boolean },
  setup(props, context) {
    const handler = context.attrs.onClick
    state.buttons.push({ title: props.title, handler })
    return () => h('button', { 'aria-label': props.title, disabled: props.loading, onClick: handler }, props.title)
  }
})
const checkboxStub = defineComponent({ inheritAttrs: false, setup: (_props, context) => () => h('span', context.attrs, context.slots.default?.()) })
const verifyStub = defineComponent({
  setup(_props, context) {
    context.expose({ show: () => { state.verifyShows += 1 }, complete: (value) => context.emit('success', value) })
    state.completeCaptcha = (value) => context.emit('success', value)
    return () => null
  }
})

const textOf = (node) => {
  if (!node) return ''
  return `${node.text || ''}${(node.children || []).map(textOf).join('')}`
}
const nodesOfType = (node, type) => {
  const result = []
  if (!node) return result
  if (node.type === type) result.push(node)
  for (const child of node.children || []) result.push(...nodesOfType(child, type))
  return result
}

let server
let renderer
let BrandLogin
const flush = async () => {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((res, rej) => { resolve = res; reject = rej })
  return { promise, resolve, reject }
}
const mountPage = (captchaEnabled = false, cachedLoginForm = null) => {
  state.captchaEnabled = captchaEnabled
  state.loginCalls.length = 0
  state.loginDeferred = deferred()
  state.cachedLoginForm = cachedLoginForm
  state.token = null
  state.pushed.length = 0
  state.verifyShows = 0
  state.completeCaptcha = null
  state.inputs.length = 0
  state.buttons.length = 0
  globalThis.__pcLoginPageState = state
  const app = renderer.createApp(BrandLogin)
  for (const name of ['Icon', 'el-row', 'el-col', 'el-link', 'el-divider']) app.component(name, passthroughStub)
  app.component('el-form', formStub)
  app.component('el-form-item', formItemStub)
  app.component('el-input', inputStub)
  app.component('el-checkbox', checkboxStub)
  app.component('XButton', buttonStub)
  app.component('Verify', verifyStub)
  app.config.globalProperties.$router = { push: async () => {} }
  const rootNode = { type: 'root', props: {}, children: [], parent: null }
  return { app, root: rootNode, vm: app.mount(rootNode) }
}

test('PC 权限路由生成异常会及时结束登录等待而不是永久 pending', () => {
  const permissionSource = fs.readFileSync(
    path.join(root, 'src/store/modules/permission.ts'),
    'utf8'
  )
  assert.doesNotMatch(permissionSource, /return\s+new Promise<void>\(async\s*\(/)
  assert.match(permissionSource, /async generateRoutes\(\): Promise<void>/)
})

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
  BrandLogin = (await server.ssrLoadModule(ids.brand)).default
  renderer = createRenderer(hostOperations)
})
test.after(async () => { await server?.close() })

test('PC登录真实页面只展示账号密码、验证码和登录入口', async () => {
  const mounted = mountPage(false)
  await flush()
  const text = textOf(mounted.root)
  assert.equal(text.includes('租户名称'), false)
  assert.equal(text.includes('忘记密码'), false)
  assert.equal(text.includes('手机号登录'), false)
  assert.equal(text.includes('二维码登录'), false)
  assert.equal(text.includes('注册'), false)
  assert.equal(nodesOfType(mounted.root, 'input').length, 2)
  assert.deepEqual(state.buttons.map(({ title }) => title), ['登录'])
})

test('PC登录失败保留输入、快速重复点击只发一个账号密码请求并可重试', async () => {
  const mounted = mountPage(false)
  await flush()
  state.inputs[0].update('operator')
  state.inputs[1].update('secret')
  await nextTick()
  const first = state.buttons[0].handler()
  await flush()
  const second = state.buttons[0].handler()
  await flush()
  assert.equal(state.loginCalls.length, 1)
  assert.deepEqual(state.loginCalls[0], { username: 'operator', password: 'secret' })
  state.loginDeferred.reject(new Error('invalid credentials'))
  await assert.rejects(first, /invalid credentials/)
  await flush()
  assert.deepEqual(nodesOfType(mounted.root, 'input').map((input) => input.props.value), [
    'operator',
    'secret'
  ])
  state.loginDeferred = deferred()
  const retry = state.buttons[0].handler()
  await flush()
  assert.equal(state.loginCalls.length, 2)
  state.loginDeferred.resolve('token-1')
  await retry
  assert.equal(state.token, 'token-1')
  void second
})

test('PC登录不会回填或保留历史明文密码缓存', async () => {
  const mounted = mountPage(false, {
    tenantName: '',
    username: 'cached-user',
    password: 'cached-secret',
    rememberMe: true
  })
  await flush()
  assert.deepEqual(nodesOfType(mounted.root, 'input').map((input) => input.props.value), ['', ''])
  assert.equal(state.cachedLoginForm, null)
})

test('PC登录成功后清除旧登录缓存而不持久化密码', async () => {
  mountPage(false)
  state.inputs[0].update('operator')
  state.inputs[1].update('secret')
  await nextTick()
  const login = state.buttons[0].handler()
  await flush()
  state.loginDeferred.resolve('token-cache-safe')
  await login
  assert.equal(state.cachedLoginForm, null)
})

test('启用验证码时登录请求保留验证码字段并不增加租户或社交参数', async () => {
  mountPage(true)
  await flush()
  state.inputs[0].update('operator')
  state.inputs[1].update('secret')
  await nextTick()
  await state.buttons[0].handler()
  assert.equal(state.verifyShows, 1)
  state.loginDeferred = deferred()
  const captchaLogin = state.completeCaptcha({ captchaVerification: 'captcha-token' })
  await flush()
  assert.deepEqual(state.loginCalls[0], {
    username: 'operator',
    password: 'secret',
    captchaVerification: 'captcha-token'
  })
  state.loginDeferred.resolve('token-2')
  await captchaLogin
})
