import assert from 'node:assert/strict'
import { after, before, beforeEach, test } from 'node:test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')

class MemoryStorage {
  #values = new Map()

  get length() {
    return this.#values.size
  }

  clear() {
    this.#values.clear()
  }

  getItem(key) {
    return this.#values.has(key) ? this.#values.get(key) : null
  }

  key(index) {
    return [...this.#values.keys()][index] ?? null
  }

  removeItem(key) {
    this.#values.delete(key)
  }

  setItem(key, value) {
    this.#values.set(String(key), String(value))
  }
}

const localStorage = new MemoryStorage()
const sessionStorage = new MemoryStorage()

globalThis.localStorage = localStorage
globalThis.sessionStorage = sessionStorage
globalThis.Storage = MemoryStorage
globalThis.self = globalThis
Object.defineProperty(globalThis.navigator, 'userAgent', {
  configurable: true,
  value: ''
})
globalThis.window = {
  localStorage,
  sessionStorage,
  location: { href: 'http://localhost/login' }
}
globalThis.document = {
  createElement: () => ({}),
  querySelector: () => null,
  addEventListener: () => {},
  removeEventListener: () => {}
}
globalThis.__authStateConfirmCount = 0
globalThis.__authStateResetRouterCount = 0
globalThis.__authStateGenerateRoutesCount = 0

const virtualElementPlus = '\0auth-state-test-element-plus'
const virtualRouter = '\0auth-state-test-router'
const virtualUseTitle = '\0auth-state-test-use-title'
const virtualUseNProgress = '\0auth-state-test-use-n-progress'
const virtualUsePageLoading = '\0auth-state-test-use-page-loading'
const virtualDictStore = '\0auth-state-test-dict-store'
const virtualPermissionStore = '\0auth-state-test-permission-store'
const virtualFormData = '\0auth-state-test-form-data'
const virtualFollowRedirects = '\0auth-state-test-follow-redirects'
const virtualProxyFromEnv = '\0auth-state-test-proxy-from-env'
const virtualAxios = '\0auth-state-test-axios'
const virtualQs = '\0auth-state-test-qs'
const virtualWebStorageCache = '\0auth-state-test-web-storage-cache'
const virtualVue = '\0auth-state-test-vue'
const virtualCryptoJs = '\0auth-state-test-crypto-js'
const virtualJSEncrypt = '\0auth-state-test-jsencrypt'
const axiosCjsPath = path.join(appRoot, 'node_modules/axios/dist/node/axios.cjs')
const qsCjsPath = path.join(appRoot, 'node_modules/qs/lib/index.js')
const vueCjsPath = path.join(appRoot, 'node_modules/vue/index.js')
const cryptoJsCjsPath = path.join(appRoot, 'node_modules/crypto-js/index.js')
const webStorageCacheCjsPath = path.join(
  appRoot,
  'node_modules/web-storage-cache/src/web-storage-cache.js'
)
const testDependencyPlugin = {
  name: 'auth-state-test-dependencies',
  enforce: 'pre',
  resolveId(id) {
    if (id.includes('/jsencrypt/') || id.includes('\\\\jsencrypt\\\\')) {
      return virtualJSEncrypt
    }
    if (id === 'vue') return virtualVue
    if (id === 'element-plus') return virtualElementPlus
    if (id === '@auth-state-test/element-plus') return virtualElementPlus
    if (id === '@/router') return virtualRouter
    if (id === '@auth-state-test/router') return virtualRouter
    if (id === '@/hooks/web/useTitle') return virtualUseTitle
    if (id === '@/hooks/web/useNProgress') return virtualUseNProgress
    if (id === '@/hooks/web/usePageLoading') return virtualUsePageLoading
    if (id === '@/store/modules/dict') return virtualDictStore
    if (id === '@/store/modules/permission') return virtualPermissionStore
    if (id === '@auth-state-test/use-title') return virtualUseTitle
    if (id === '@auth-state-test/use-n-progress') return virtualUseNProgress
    if (id === '@auth-state-test/use-page-loading') return virtualUsePageLoading
    if (id === '@auth-state-test/dict-store') return virtualDictStore
    if (id === '@auth-state-test/permission-store') return virtualPermissionStore
    if (id === 'form-data') return virtualFormData
    if (id === 'follow-redirects') return virtualFollowRedirects
    if (id === 'proxy-from-env') return virtualProxyFromEnv
    if (id === '@auth-state-test/axios') return virtualAxios
    if (id === '@auth-state-test/qs') return virtualQs
    if (id === '@auth-state-test/web-storage-cache') return virtualWebStorageCache
    if (id === '@auth-state-test/vue') return virtualVue
    if (id === '@auth-state-test/crypto-js') return virtualCryptoJs
    if (id === 'jsencrypt') return virtualJSEncrypt
    if (id === '@auth-state-test/jsencrypt') return virtualJSEncrypt
    return undefined
  },
  load(id) {
    if (id === virtualElementPlus) {
      return `
        export const ElMessage = { error() {} }
        export const ElMessageBox = {
          confirm() {
            globalThis.__authStateConfirmCount += 1
            return Promise.resolve()
          }
        }
        export const ElNotification = { error() {} }
      `
    }
    if (id === virtualRouter) {
      return `
        export const resetRouter = () => {
          globalThis.__authStateResetRouterCount += 1
        }
        const router = {
          beforeEach(handler) { globalThis.__authStateRouteGuard = handler },
          afterEach() {},
          addRoute() {}
        }
        export default router
      `
    }
    if (id === virtualUseTitle) {
      return 'export const useTitle = () => {}'
    }
    if (id === virtualUseNProgress) {
      return 'export const useNProgress = () => ({ start() {}, done() {} })'
    }
    if (id === virtualUsePageLoading) {
      return 'export const usePageLoading = () => ({ loadStart() {}, loadDone() {} })'
    }
    if (id === virtualDictStore) {
      return `
        export const useDictStoreWithOut = () => ({
          get getIsSetDict() { return true },
          setDictMap() {}
        })
      `
    }
    if (id === virtualPermissionStore) {
      return `
        const permissionStore = {
          async generateRoutes() {
            globalThis.__authStateGenerateRoutesCount += 1
          },
          get getAddRouters() { return [] }
        }
        globalThis.__authStatePermissionStore = permissionStore
        export const usePermissionStoreWithOut = () => permissionStore
      `
    }
    if (id === virtualFormData) {
      return 'export default class FormData {}'
    }
    if (id === virtualFollowRedirects) {
      return 'export const http = {}; export const https = {}'
    }
    if (id === virtualProxyFromEnv) {
      return 'export const getProxyForUrl = () => ""'
    }
    if (id === virtualAxios) {
      return `
        import { createRequire } from 'node:module'
        const axios = createRequire(import.meta.url)(${JSON.stringify(axiosCjsPath)})
        globalThis.__authStateAxios = axios
        export default axios
        export const AxiosError = axios.AxiosError
      `
    }
    if (id === virtualQs) {
      return `
        import { createRequire } from 'node:module'
        const qs = createRequire(import.meta.url)(${JSON.stringify(qsCjsPath)})
        export default qs
      `
    }
    if (id === virtualWebStorageCache) {
      return `
        import { createRequire } from 'node:module'
        const WebStorageCache = createRequire(import.meta.url)(${JSON.stringify(
          webStorageCacheCjsPath
        )})
        export default WebStorageCache
      `
    }
    if (id === virtualVue) {
      return `
        import { createRequire } from 'node:module'
        const vue = createRequire(import.meta.url)(${JSON.stringify(vueCjsPath)})
        export const computed = vue.computed
        export const effectScope = vue.effectScope
        export const getCurrentInstance = vue.getCurrentInstance
        export const getCurrentScope = vue.getCurrentScope
        export const hasInjectionContext = vue.hasInjectionContext
        export const inject = vue.inject
        export const isReactive = vue.isReactive
        export const isRef = vue.isRef
        export const markRaw = vue.markRaw
        export const nextTick = vue.nextTick
        export const onScopeDispose = vue.onScopeDispose
        export const reactive = vue.reactive
        export const ref = vue.ref
        export const toRaw = vue.toRaw
        export const toRef = vue.toRef
        export const toRefs = vue.toRefs
        export const unref = vue.unref
        export const watch = vue.watch
      `
    }
    if (id === virtualCryptoJs) {
      return `
        import { createRequire } from 'node:module'
        const CryptoJS = createRequire(import.meta.url)(${JSON.stringify(cryptoJsCjsPath)})
        export default CryptoJS
      `
    }
    if (id === virtualJSEncrypt) {
      return `
        export class JSEncrypt {
          setPublicKey() {}
          setPrivateKey() {}
          encrypt(value) { return value }
          decrypt(value) { return value }
        }
      `
    }
    return undefined
  },
  transform(code, id) {
    const moduleId = id.split('?')[0]
    code = code
      .replaceAll("from 'vue'", "from '@auth-state-test/vue'")
      .replaceAll('from "vue"', "from '@auth-state-test/vue'")
      .replaceAll("from '@/utils/jsencrypt'", "from '@auth-state-test/jsencrypt'")
      .replaceAll('from "@/utils/jsencrypt"', "from '@auth-state-test/jsencrypt'")
    if (moduleId.endsWith('/src/config/axios/service.ts')) {
      return code
        .replace("from 'element-plus'", "from '@auth-state-test/element-plus'")
        .replace("from 'axios'", "from '@auth-state-test/axios'")
        .replace("from 'qs'", "from '@auth-state-test/qs'")
        .replace("from '@/router'", "from '@auth-state-test/router'")
    }
    if (moduleId.endsWith('/src/permission.ts')) {
      return code
        .replace("from './router'", "from '@auth-state-test/router'")
        .replace("from '@/hooks/web/useTitle'", "from '@auth-state-test/use-title'")
        .replace("from '@/hooks/web/useNProgress'", "from '@auth-state-test/use-n-progress'")
        .replace("from '@/hooks/web/usePageLoading'", "from '@auth-state-test/use-page-loading'")
        .replace("from '@/store/modules/dict'", "from '@auth-state-test/dict-store'")
        .replace("from '@/store/modules/permission'", "from '@auth-state-test/permission-store'")
    }
    if (moduleId.endsWith('/src/hooks/web/useCache.ts')) {
      return code.replace(
        "from 'web-storage-cache'",
        "from '@auth-state-test/web-storage-cache'"
      )
    }
    if (moduleId.endsWith('/src/utils/encrypt.ts')) {
      return code
        .replace("from 'crypto-js'", "from '@auth-state-test/crypto-js'")
        .replace("from 'jsencrypt'", "from '@auth-state-test/jsencrypt'")
    }
    if (moduleId.endsWith('/src/utils/jsencrypt.ts')) {
      return code.replace("from 'jsencrypt'", "from '@auth-state-test/jsencrypt'")
    }
    if (moduleId.endsWith('/src/utils/auth.ts')) {
      return code.replace("from '@/utils/jsencrypt'", "from '@auth-state-test/jsencrypt'")
    }
    if (moduleId.endsWith('/pinia/dist/pinia.mjs')) {
      return code.replace("from 'vue'", "from '@auth-state-test/vue'")
    }
    return undefined
  }
}

let server
let service
let serviceModule
let axios
let auth
let cache
let userModule
let routeGuard
let originalServiceAdapter
let originalAxiosAdapter

const response = (config, data) => ({
  config,
  data,
  headers: {},
  request: { responseType: config.responseType },
  status: 200,
  statusText: 'OK'
})

const waitFor = async (condition, timeout = 500) => {
  const startedAt = Date.now()
  while (!condition()) {
    if (Date.now() - startedAt >= timeout) throw new Error('condition timed out')
    await new Promise((resolve) => setTimeout(resolve, 0))
  }
}

const settleWithin = async (promise, timeout = 500) => {
  const timeoutMarker = Symbol('timeout')
  const result = await Promise.race([
    promise,
    new Promise((resolve) => setTimeout(() => resolve(timeoutMarker), timeout))
  ])
  assert.notEqual(result, timeoutMarker, 'authentication request remained pending')
  return result
}

const clearAuthenticationState = () => {
  auth.removeToken()
  const { wsCache } = cache.useCache()
  wsCache.delete(cache.CACHE_KEY.USER)
  wsCache.delete(cache.CACHE_KEY.ROLE_ROUTERS)
  service.defaults.adapter = originalServiceAdapter
  axios.defaults.adapter = originalAxiosAdapter
  userModule.useUserStoreWithOut().resetState()
  serviceModule.isRelogin.show = false
  globalThis.__authStateConfirmCount = 0
  globalThis.__authStateResetRouterCount = 0
  globalThis.__authStateGenerateRoutesCount = 0
  window.location.href = 'http://localhost/login'
}

before(async () => {
  server = await createServer({
    appType: 'custom',
    configFile: false,
    mode: 'test',
    plugins: [testDependencyPlugin],
    root: appRoot,
    resolve: {
      alias: {
        '@': path.join(appRoot, 'src'),
        'element-plus': virtualElementPlus,
        jsencrypt: virtualJSEncrypt,
        '@/utils/jsencrypt': virtualJSEncrypt,
        'form-data': virtualFormData,
        'follow-redirects': virtualFollowRedirects,
        'proxy-from-env': virtualProxyFromEnv
      }
    },
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true },
    ssr: { noExternal: ['axios', 'jsencrypt'] }
  })

  serviceModule = await server.ssrLoadModule('/src/config/axios/service.ts')
  service = serviceModule.service
  axios = globalThis.__authStateAxios
  auth = await server.ssrLoadModule('/src/utils/auth.ts')
  cache = await server.ssrLoadModule('/src/hooks/web/useCache.ts')
  userModule = await server.ssrLoadModule('/src/store/modules/user.ts')
  await server.ssrLoadModule('/src/permission.ts')
  routeGuard = globalThis.__authStateRouteGuard
  originalServiceAdapter = service.defaults.adapter
  originalAxiosAdapter = axios.defaults.adapter
})

beforeEach(clearAuthenticationState)

after(async () => {
  await server.close()
})

test('外协发出超量保留发出行、产品名和数量', async () => {
  const { ProjectOutsourcingIssueApi } = await server.ssrLoadModule('/src/api/project/outsourcing/issue.ts')
  let reply
  service.defaults.adapter = async (config) => {
    assert.equal(config.url, '/project/outsourcing/issue/confirm')
    assert.equal(config.suppressBusinessError, true)
    return response(config, reply)
  }
  const confirm = () => ProjectOutsourcingIssueApi.confirmIssue('8', '复测超量提示', 'test-request')
  const message = (product) => `外协发出确认失败：发出明细第 1 行（${product}），填写 3，剩余可发 2`
  const generic = '本次操作失败：处理异常，请联系管理员核对原因'

  for (const product of ['UI制作测试件', 'SQL-300 Exception']) {
    reply = { code: 1050402020, msg: message(product) }
    await assert.rejects(confirm, { message: reply.msg })
  }
  reply = { code: 1050402020, msg: `${message('UI制作测试件')}\njava.lang.IllegalStateException` }
  await assert.rejects(confirm, { message: generic })
  reply = { code: 1050402009, msg: message('UI制作测试件') }
  await assert.rejects(confirm, { message: generic })
})

test('two body-401 responses without a refresh token both reject and never remain queued', async () => {
  auth.setToken({ accessToken: 'access-only', refreshToken: '' })
  let requestCount = 0
  service.defaults.adapter = async (config) => {
    requestCount += 1
    return response(config, { code: 401, msg: '未认证' })
  }

  const settled = await settleWithin(
    Promise.allSettled([
      service({ method: 'GET', url: '/protected/one' }),
      service({ method: 'GET', url: '/protected/two' })
    ])
  )

  assert.equal(requestCount, 2)
  assert.deepEqual(
    settled.map(({ status }) => status),
    ['rejected', 'rejected']
  )
})

test('concurrent 401 responses refresh once and replay every request once', async () => {
  auth.setToken({ accessToken: 'access-old', refreshToken: 'refresh-old' })
  const requestCounts = new Map()
  let refreshCount = 0
  service.defaults.adapter = async (config) => {
    const count = (requestCounts.get(config.url) ?? 0) + 1
    requestCounts.set(config.url, count)
    return response(
      config,
      count === 1 ? { code: 401, msg: '未认证' } : { code: 200, data: config.url }
    )
  }
  axios.defaults.adapter = async (config) => {
    refreshCount += 1
    return response(config, {
      code: 200,
      data: { accessToken: 'access-new', refreshToken: 'refresh-new' }
    })
  }

  const requests = ['/protected/one', '/protected/two', '/protected/three'].map((url) =>
    service({ method: 'GET', url })
  )
  const results = await settleWithin(Promise.all(requests))

  assert.equal(refreshCount, 1)
  assert.deepEqual(results, [
    { code: 200, data: '/protected/one' },
    { code: 200, data: '/protected/two' },
    { code: 200, data: '/protected/three' }
  ])
  assert.deepEqual([...requestCounts.values()], [2, 2, 2])
  assert.equal(auth.getAccessToken(), 'access-new')
})

test('a replayed 401 does not refresh or issue a third protected request', async () => {
  auth.setToken({ accessToken: 'access-old', refreshToken: 'refresh-old' })
  window.location.href = 'http://localhost/dashboard'
  let protectedAttempts = 0
  let refreshCount = 0
  const protectedConfigs = []
  service.defaults.adapter = async (config) => {
    protectedAttempts += 1
    protectedConfigs.push(config)
    return response(
      config,
      protectedAttempts < 3 ? { code: 401, msg: '未认证' } : { code: 0, data: 'unexpected third attempt' }
    )
  }
  axios.defaults.adapter = async (config) => {
    refreshCount += 1
    return response(config, {
      code: 200,
      data: { accessToken: 'access-new', refreshToken: 'refresh-new' }
    })
  }

  const settled = await settleWithin(
    Promise.allSettled([service({ method: 'GET', url: '/protected/replay-once' })])
  )
  assert.equal(refreshCount, 1)
  assert.equal(protectedAttempts, 2)
  assert.equal(settled[0].status, 'rejected')
  assert.equal(globalThis.__authStateConfirmCount, 1)
  assert.equal(protectedConfigs[1].headers.__authReplayedRequest, undefined)
})

test('refresh failure rejects every queued request and allows a later refresh attempt', async () => {
  auth.setToken({ accessToken: 'access-old', refreshToken: 'refresh-old' })
  window.location.href = 'http://localhost/dashboard'
  let refreshCount = 0
  service.defaults.adapter = async (config) =>
    response(config, { code: 401, msg: '未认证' })
  axios.defaults.adapter = async () => {
    refreshCount += 1
    throw new Error('refresh failed')
  }

  const settled = await settleWithin(
    Promise.allSettled([
      service({ method: 'GET', url: '/protected/one' }),
      service({ method: 'GET', url: '/protected/two' }),
      service({ method: 'GET', url: '/protected/three' })
    ])
  )

  assert.deepEqual(
    settled.map(({ status }) => status),
    ['rejected', 'rejected', 'rejected']
  )
  assert.equal(refreshCount, 1)
  assert.equal(globalThis.__authStateConfirmCount, 1)

  await new Promise((resolve) => setTimeout(resolve, 0))
  serviceModule.isRelogin.show = false
  auth.setToken({ accessToken: 'access-old', refreshToken: 'refresh-old' })
  window.location.href = 'http://localhost/login'
  await assert.rejects(settleWithin(service({ method: 'GET', url: '/protected/later' })))
  assert.equal(refreshCount, 2)
})

test('an old refresh success cannot overwrite or replay a replaced session', async () => {
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  window.location.href = 'http://localhost/dashboard'
  const requestCounts = new Map()
  let refreshCount = 0
  let resolveRefresh
  const refreshPending = new Promise((resolve) => {
    resolveRefresh = resolve
  })
  service.defaults.adapter = async (config) => {
    const count = (requestCounts.get(config.url) ?? 0) + 1
    requestCounts.set(config.url, count)
    if (config.url === '/protected/after') {
      return response(config, { code: 200, data: 'B request ok' })
    }
    return response(
      config,
      count === 1 ? { code: 401, msg: '未认证' } : { code: 200, data: config.url }
    )
  }
  axios.defaults.adapter = async () => {
    refreshCount += 1
    return refreshPending
  }

  const firstRequest = service({ method: 'GET', url: '/protected/one' })
  await waitFor(() => refreshCount === 1)
  const queuedRequest = service({ method: 'GET', url: '/protected/two' })
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  resolveRefresh(
    response(
      { responseType: undefined },
      { code: 200, data: { accessToken: 'access-a2', refreshToken: 'refresh-a2' } }
    )
  )

  const settled = await settleWithin(Promise.allSettled([firstRequest, queuedRequest]))
  assert.deepEqual(
    settled.map(({ status }) => status),
    ['rejected', 'rejected']
  )
  assert.equal(requestCounts.get('/protected/one'), 1)
  assert.equal(requestCounts.get('/protected/two'), 1)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), 'refresh-b')
  assert.equal(globalThis.__authStateConfirmCount, 0)

  const afterSwitch = await settleWithin(service({ method: 'GET', url: '/protected/after' }))
  assert.deepEqual(afterSwitch, { code: 200, data: 'B request ok' })
  assert.equal(refreshCount, 1)
})

test('an old refresh failure cannot trigger re-login for a replaced session', async () => {
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  window.location.href = 'http://localhost/dashboard'
  let refreshCount = 0
  let rejectRefresh
  const refreshPending = new Promise((_, reject) => {
    rejectRefresh = reject
  })
  const requestCounts = new Map()
  service.defaults.adapter = async (config) => {
    const count = (requestCounts.get(config.url) ?? 0) + 1
    requestCounts.set(config.url, count)
    return response(
      config,
      config.url === '/protected/after'
        ? { code: 200, data: 'B request ok' }
        : { code: 401, msg: '未认证' }
    )
  }
  axios.defaults.adapter = async () => {
    refreshCount += 1
    return refreshPending
  }

  const firstRequest = service({ method: 'GET', url: '/protected/one' })
  await waitFor(() => refreshCount === 1)
  const queuedRequest = service({ method: 'GET', url: '/protected/two' })
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  rejectRefresh(new Error('old refresh failed'))

  const settled = await settleWithin(Promise.allSettled([firstRequest, queuedRequest]))
  assert.deepEqual(
    settled.map(({ status }) => status),
    ['rejected', 'rejected']
  )
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), 'refresh-b')
  assert.equal(globalThis.__authStateConfirmCount, 0)
  assert.equal(requestCounts.get('/protected/one'), 1)
  assert.equal(requestCounts.get('/protected/two'), 1)
  assert.equal(refreshCount, 1)

  const afterSwitch = await settleWithin(service({ method: 'GET', url: '/protected/after' }))
  assert.deepEqual(afterSwitch, { code: 200, data: 'B request ok' })
})

test('401 handling does not remove a token that replaced the failed token', async () => {
  auth.setToken({ accessToken: 'access-old', refreshToken: 'refresh-old' })
  window.location.href = 'http://localhost/dashboard'
  let rejectRefresh
  let refreshCount = 0
  const refreshPending = new Promise((_, reject) => {
    rejectRefresh = reject
  })
  service.defaults.adapter = async (config) =>
    response(config, { code: 401, msg: '未认证' })
  axios.defaults.adapter = async () => {
    refreshCount += 1
    return refreshPending
  }

  const failedRequest = service({ method: 'GET', url: '/protected/old-token' })
  await waitFor(() => refreshCount === 1)
  auth.setToken({ accessToken: 'access-new', refreshToken: 'refresh-new' })
  rejectRefresh(new Error('refresh failed'))
  await assert.rejects(failedRequest)
  await new Promise((resolve) => setTimeout(resolve, 0))

  assert.equal(auth.getAccessToken(), 'access-new')
  assert.equal(auth.getRefreshToken(), 'refresh-new')
})

test('cached identity is cleared and getInfo failures are returned instead of using stale permissions', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const cachedUser = {
    permissions: ['project:old'],
    roles: ['old-role'],
    user: { id: 1, avatar: '', nickname: 'A', deptId: 10 },
    menus: [{ path: '/old' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: '' })
  wsCache.set(cache.CACHE_KEY.USER, cachedUser)
  service.defaults.adapter = async () => {
    throw new Error('getInfo network failed')
  }

  await assert.rejects(userStore.setUserInfoAction(), /getInfo network failed/)

  assert.equal(userStore.getIsSetUser, false)
  assert.deepEqual([...userStore.getPermissions], [])
  assert.deepEqual(userStore.getRoles, [])
  assert.equal(userStore.getUser.id, 0)
  assert.equal(wsCache.get(cache.CACHE_KEY.USER), null)
  assert.equal(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), null)
})

test('a failed getInfo after switching to token B cannot reuse identity A', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const cachedUser = {
    permissions: ['project:old'],
    roles: ['old-role'],
    user: { id: 1, avatar: '', nickname: 'A', deptId: 10 },
    menus: [{ path: '/old' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: '' })
  wsCache.set(cache.CACHE_KEY.USER, cachedUser)
  auth.setToken({ accessToken: 'access-b', refreshToken: '' })
  service.defaults.adapter = async (config) =>
    response(config, { code: 401, msg: '未认证' })

  await assert.rejects(userStore.setUserInfoAction())

  assert.equal(userStore.getIsSetUser, false)
  assert.deepEqual([...userStore.getPermissions], [])
  assert.deepEqual(userStore.getRoles, [])
  assert.equal(userStore.getUser.id, 0)
  assert.equal(wsCache.get(cache.CACHE_KEY.USER), null)
})

test('an in-flight getInfo success cannot commit identity after switching tokens', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userA = {
    permissions: ['project:a'],
    roles: ['role-a'],
    user: { id: 1, avatar: '', nickname: 'A', deptId: 10 },
    menus: [{ path: '/a' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: '' })
  let requestStarted = false
  let resolveInfo
  service.defaults.adapter = async (config) => {
    requestStarted = true
    return new Promise((resolve) => {
      resolveInfo = () => resolve(response(config, { code: 200, data: userA }))
    })
  }

  const oldAction = userStore.setUserInfoAction()
  await waitFor(() => requestStarted)
  auth.setToken({ accessToken: 'access-b', refreshToken: '' })
  resolveInfo()

  await assert.rejects(oldAction, /认证会话已切换/)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(userStore.getIsSetUser, false)
  assert.deepEqual([...userStore.getPermissions], [])
  assert.deepEqual(userStore.getRoles, [])
  assert.equal(userStore.getUser.id, 0)
  assert.equal(wsCache.get(cache.CACHE_KEY.USER), null)
  assert.equal(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), null)
})

test('an in-flight getInfo failure cannot clear a replacement identity or cache', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userB = {
    permissions: ['project:b'],
    roles: ['role-b'],
    user: { id: 2, avatar: '', nickname: 'B', deptId: 20 },
    menus: [{ path: '/b' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: '' })
  let requestStarted = false
  let rejectInfo
  service.defaults.adapter = async (config) => {
    if (config.headers.Authorization === 'Bearer access-a') {
      requestStarted = true
      return new Promise((_, reject) => {
        rejectInfo = reject
      })
    }
    return response(config, { code: 200, data: userB })
  }

  const oldAction = userStore.setUserInfoAction()
  await waitFor(() => requestStarted)
  auth.setToken({ accessToken: 'access-b', refreshToken: '' })
  await userStore.setUserInfoAction()
  assert.equal(userStore.getIsSetUser, true)
  assert.deepEqual([...userStore.getPermissions], ['project:b'])
  assert.deepEqual(userStore.getRoles, ['role-b'])
  assert.equal(userStore.getUser.id, 2)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)

  rejectInfo(new Error('old getInfo failed'))
  await assert.rejects(oldAction, /old getInfo failed/)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), '')
  assert.equal(userStore.getIsSetUser, true)
  assert.deepEqual([...userStore.getPermissions], ['project:b'])
  assert.deepEqual(userStore.getRoles, ['role-b'])
  assert.equal(userStore.getUser.id, 2)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)
})

test('route guard clears auth state and redirects after getInfo failure', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  wsCache.set(cache.CACHE_KEY.USER, {
    permissions: ['project:old'],
    roles: ['old-role'],
    user: { id: 1, avatar: '', nickname: 'A', deptId: 10 },
    menus: [{ path: '/old' }]
  })
  let requestStarted = false
  let rejectInfo
  service.defaults.adapter = async () => {
    requestStarted = true
    return new Promise((_, reject) => {
      rejectInfo = reject
    })
  }
  const nextCalls = []
  const guardPromise = routeGuard(
    { path: '/project/dashboard', fullPath: '/project/dashboard', query: {} },
    { query: {} },
    (value) => nextCalls.push(value)
  )

  await waitFor(() => requestStarted)
  rejectInfo(new Error('getInfo route failure'))
  await assert.doesNotReject(() => settleWithin(guardPromise))

  assert.deepEqual(nextCalls, ['/login?redirect=/project/dashboard'])
  assert.equal(serviceModule.isRelogin.show, false)
  assert.equal(globalThis.__authStateResetRouterCount, 1)
  assert.equal(auth.getAccessToken(), null)
  assert.equal(userStore.getIsSetUser, false)
  assert.deepEqual([...userStore.getPermissions], [])
  assert.deepEqual(userStore.getRoles, [])
  assert.equal(wsCache.get(cache.CACHE_KEY.USER), null)
  assert.equal(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), null)
})

test('stale route guard success cannot reset routes after replacement identity is established', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userA = {
    permissions: ['project:a'],
    roles: ['role-a'],
    user: { id: 1, avatar: '', nickname: 'A', deptId: 10 },
    menus: [{ path: '/a' }]
  }
  const userB = {
    permissions: ['project:b'],
    roles: ['role-b'],
    user: { id: 2, avatar: '', nickname: 'B', deptId: 20 },
    menus: [{ path: '/b' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  let oldRequest
  service.defaults.adapter = async (config) =>
    new Promise((resolve, reject) => {
      oldRequest = { config, reject, resolve }
    })
  const nextCalls = []
  const guardPromise = routeGuard(
    { path: '/project/dashboard', fullPath: '/project/dashboard', query: {} },
    { query: {} },
    (value) => nextCalls.push(value)
  )

  await waitFor(() => Boolean(oldRequest))
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  service.defaults.adapter = async (config) => response(config, { code: 200, data: userB })
  await userStore.setUserInfoAction()
  await globalThis.__authStatePermissionStore.generateRoutes()
  assert.equal(globalThis.__authStateGenerateRoutesCount, 1)

  oldRequest.resolve(response(oldRequest.config, { code: 200, data: userA }))
  await assert.doesNotReject(() => settleWithin(guardPromise))

  assert.equal(globalThis.__authStateResetRouterCount, 0)
  assert.equal(globalThis.__authStateGenerateRoutesCount, 1)
  assert.deepEqual(nextCalls, [{ path: '/project/dashboard', replace: true }])
  assert.equal(serviceModule.isRelogin.show, false)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), 'refresh-b')
  assert.equal(userStore.getIsSetUser, true)
  assert.deepEqual([...userStore.getPermissions], ['project:b'])
  assert.deepEqual(userStore.getRoles, ['role-b'])
  assert.equal(userStore.getUser.id, 2)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)
})

test('stale route guard success cannot clear shared B identity when the old page store is unset', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userB = {
    permissions: ['project:b'],
    roles: ['role-b'],
    user: { id: 2, avatar: '', nickname: 'B', deptId: 20 },
    menus: [{ path: '/b' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  let oldRequest
  service.defaults.adapter = async (config) =>
    new Promise((resolve, reject) => {
      oldRequest = { config, reject, resolve }
    })
  const nextCalls = []
  const guardPromise = routeGuard(
    { path: '/project/dashboard', fullPath: '/project/dashboard', query: {} },
    { query: {} },
    (value) => nextCalls.push(value)
  )

  await waitFor(() => Boolean(oldRequest))
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  wsCache.set(cache.CACHE_KEY.USER, userB)
  wsCache.set(cache.CACHE_KEY.ROLE_ROUTERS, userB.menus)
  oldRequest.resolve(response(oldRequest.config, {
    code: 200,
    data: { permissions: ['project:a'], roles: ['role-a'], user: { id: 1 }, menus: [{ path: '/a' }] }
  }))
  await assert.doesNotReject(() => settleWithin(guardPromise))

  assert.equal(userStore.getIsSetUser, false)
  assert.equal(globalThis.__authStateResetRouterCount, 0)
  assert.deepEqual(nextCalls, [{ path: '/project/dashboard', replace: true }])
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)
  assert.equal(auth.getAccessToken(), 'access-b')
})

test('stale route guard failure cannot reset routes after replacement identity is established', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userB = {
    permissions: ['project:b'],
    roles: ['role-b'],
    user: { id: 2, avatar: '', nickname: 'B', deptId: 20 },
    menus: [{ path: '/b' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  let oldRequest
  service.defaults.adapter = async (config) =>
    new Promise((resolve, reject) => {
      oldRequest = { config, reject, resolve }
    })
  const nextCalls = []
  const guardPromise = routeGuard(
    { path: '/project/dashboard', fullPath: '/project/dashboard', query: {} },
    { query: {} },
    (value) => nextCalls.push(value)
  )

  await waitFor(() => Boolean(oldRequest))
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  service.defaults.adapter = async (config) => response(config, { code: 200, data: userB })
  await userStore.setUserInfoAction()
  await globalThis.__authStatePermissionStore.generateRoutes()
  assert.equal(globalThis.__authStateGenerateRoutesCount, 1)

  oldRequest.reject(new Error('old route guard failure'))
  await assert.doesNotReject(() => settleWithin(guardPromise))

  assert.equal(globalThis.__authStateResetRouterCount, 0)
  assert.equal(globalThis.__authStateGenerateRoutesCount, 1)
  assert.deepEqual(nextCalls, [{ path: '/project/dashboard', replace: true }])
  assert.equal(serviceModule.isRelogin.show, false)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), 'refresh-b')
  assert.equal(userStore.getIsSetUser, true)
  assert.deepEqual([...userStore.getPermissions], ['project:b'])
  assert.deepEqual(userStore.getRoles, ['role-b'])
  assert.equal(userStore.getUser.id, 2)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)
})

test('route guard does not remove a replacement token after an old getInfo failure', async () => {
  const userStore = userModule.useUserStoreWithOut()
  const { wsCache } = cache.useCache()
  const userB = {
    permissions: ['project:b'],
    roles: ['role-b'],
    user: { id: 2, avatar: '', nickname: 'B', deptId: 20 },
    menus: [{ path: '/b' }]
  }
  auth.setToken({ accessToken: 'access-a', refreshToken: 'refresh-a' })
  let rejectInfo
  service.defaults.adapter = async () =>
    new Promise((_, reject) => {
      rejectInfo = reject
    })
  const nextCalls = []
  const guardPromise = routeGuard(
    { path: '/project/dashboard', fullPath: '/project/dashboard', query: {} },
    { query: {} },
    (value) => nextCalls.push(value)
  )

  await waitFor(() => Boolean(rejectInfo))
  auth.setToken({ accessToken: 'access-b', refreshToken: 'refresh-b' })
  wsCache.set(cache.CACHE_KEY.USER, userB)
  wsCache.set(cache.CACHE_KEY.ROLE_ROUTERS, userB.menus)
  rejectInfo(new Error('old getInfo route failure'))
  await assert.doesNotReject(() => settleWithin(guardPromise))

  assert.deepEqual(nextCalls, [{ path: '/project/dashboard', replace: true }])
  assert.equal(serviceModule.isRelogin.show, false)
  assert.equal(globalThis.__authStateResetRouterCount, 0)
  assert.equal(auth.getAccessToken(), 'access-b')
  assert.equal(auth.getRefreshToken(), 'refresh-b')
  assert.equal(userStore.getIsSetUser, false)
  assert.deepEqual([...userStore.getPermissions], [])
  assert.deepEqual(userStore.getRoles, [])
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.USER), userB)
  assert.deepEqual(wsCache.get(cache.CACHE_KEY.ROLE_ROUTERS), userB.menus)
})
