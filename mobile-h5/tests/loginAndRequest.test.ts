import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import { mobileNavigationGuard } from '@/router/mobileNavigationGuard'

type AxiosConfig = {
  method?: string
  url?: string
  params?: unknown
  data?: unknown
  headers?: Record<string, string>
}

type RequestInterceptor = (config: AxiosConfig) => AxiosConfig | Promise<AxiosConfig>

const deferred = <T>() => {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, reject, resolve }
}

const mocks = vi.hoisted(() => ({
  axiosCreate: vi.fn(),
  axiosIsAxiosError: vi.fn(),
  axiosRequest: vi.fn(),
  lastAxiosConfig: undefined as AxiosConfig | undefined,
  getPermissionInfo: vi.fn(),
  getTenantIdByName: vi.fn(),
  login: vi.fn(),
  logout: vi.fn(),
  requestInterceptor: undefined as RequestInterceptor | undefined,
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/auth', () => ({
  getPermissionInfo: mocks.getPermissionInfo,
  getTenantIdByName: mocks.getTenantIdByName,
  login: mocks.login,
  logout: mocks.logout,
  TENANT_ID_KEY: 'project_mobile_tenant_id'
}))

vi.mock('axios', () => {
  const axiosModule = {
    create: mocks.axiosCreate,
    isAxiosError: mocks.axiosIsAxiosError
  }

  return {
    default: axiosModule,
    ...axiosModule
  }
})

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')

  return {
    ...actual,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

beforeEach(() => {
  vi.resetModules()
  vi.clearAllMocks()
  window.localStorage.clear()
  window.history.pushState({}, '', '/')
  Object.defineProperty(window, 'scrollTo', {
    value: vi.fn(),
    writable: true
  })

  mocks.lastAxiosConfig = undefined
  mocks.requestInterceptor = undefined
  mocks.login.mockResolvedValue({ accessToken: 'mobile-token' })
  mocks.getPermissionInfo.mockResolvedValue({ permissions: ['project:product-outbound:query'] })
  mocks.getTenantIdByName.mockResolvedValue(42)
  mocks.axiosIsAxiosError.mockImplementation(
    (error: unknown) => Boolean((error as { isAxiosError?: boolean }).isAxiosError)
  )
  mocks.axiosCreate.mockImplementation(() => ({
    interceptors: {
      request: {
        use: (interceptor: RequestInterceptor) => {
          mocks.requestInterceptor = interceptor
          return 0
        }
      }
    },
    request: mocks.axiosRequest
  }))
  mocks.axiosRequest.mockImplementation((config: AxiosConfig) =>
    respondWithCommonResult(config, {
      code: 0,
      message: 'ok',
      data: { ok: true }
    })
  )
})

describe('LoginPage', () => {
  it('calls login with submitted credentials, stores token and redirects after success', async () => {
    const { TOKEN_KEY, authStore, replaceSpy, wrapper } = await mountLoginPage()

    await wrapper.find('input[name="username"]').setValue('worker')
    await wrapper.find('input[name="password"]').setValue('secret')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('input[name="tenantName"]').exists()).toBe(false)
    expect(wrapper.findAll('input')).toHaveLength(2)
    expect(mocks.login).toHaveBeenCalledWith({
      username: 'worker',
      password: 'secret'
    })
    expect(mocks.getTenantIdByName).not.toHaveBeenCalled()
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
    expect(authStore.token).toBe('mobile-token')
    expect(window.localStorage.getItem(TOKEN_KEY)).toBe('mobile-token')
    expect(mocks.getPermissionInfo).toHaveBeenCalledTimes(1)
    expect(replaceSpy).toHaveBeenCalledWith('/after-login')

    const { request } = await import('@/utils/request')
    await request.get({ url: '/project/mobile/protected-after-login' })
    expect(mocks.lastAxiosConfig).toMatchObject({
      headers: { Authorization: 'Bearer mobile-token' }
    })
    expect(mocks.lastAxiosConfig?.headers?.['tenant-id']).toBeUndefined()
  })

  it('keeps empty credentials from calling login and renders form validation failure', async () => {
    const { wrapper } = await mountLoginPage('/login')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.login).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(wrapper.findAll('.van-field__error-message').length).toBeGreaterThan(0)
  })

  it('associates each validation error with its native login input and clears only the corrected field', async () => {
    const { wrapper } = await mountLoginPage('/login')
    const username = wrapper.find('input[name="username"]')
    const password = wrapper.find('input[name="password"]')

    expect(username.attributes('id')).toBe('login-username')
    expect(password.attributes('id')).toBe('login-password')
    expect(wrapper.find('label[for="login-username"]').exists()).toBe(true)
    expect(wrapper.find('label[for="login-password"]').exists()).toBe(true)
    expect(username.attributes('aria-labelledby')).toBeTruthy()
    expect(password.attributes('aria-labelledby')).toBeTruthy()
    expect(username.attributes('autocomplete')).toBe('username')
    expect(password.attributes('autocomplete')).toBe('current-password')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const usernameError = wrapper.find('#login-username-error')
    const passwordError = wrapper.find('#login-password-error')
    expect(usernameError.attributes('role')).toBe('alert')
    expect(passwordError.attributes('role')).toBe('alert')
    expect(username.attributes('aria-invalid')).toBe('true')
    expect(password.attributes('aria-invalid')).toBe('true')
    expect(username.attributes('aria-describedby')).toBe('login-username-error')
    expect(password.attributes('aria-describedby')).toBe('login-password-error')
    expect(mocks.login).not.toHaveBeenCalled()

    await username.setValue('worker')
    await flushPromises()

    expect(wrapper.find('#login-username-error').exists()).toBe(false)
    expect(username.attributes('aria-invalid')).toBeUndefined()
    expect(username.attributes('aria-describedby')).toBeUndefined()
    expect(wrapper.find('#login-password-error').exists()).toBe(true)
    expect(password.attributes('aria-invalid')).toBe('true')
    expect(password.attributes('aria-describedby')).toBe('login-password-error')
  })

  it('does not render tenant or auxiliary login options', async () => {
    const { wrapper } = await mountLoginPage('/login')

    expect(wrapper.find('input[name="tenantName"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('手机登录')
    expect(wrapper.text()).not.toContain('二维码登录')
    expect(wrapper.text()).not.toContain('注册')
    expect(wrapper.text()).not.toContain('找回密码')
    expect(wrapper.text()).not.toContain('第三方登录')
    expect(wrapper.findAll('button')).toHaveLength(1)
  })

  it('ignores a duplicate submit while login is pending', async () => {
    const loginRequest = deferred<{ accessToken: string }>()
    mocks.login.mockReturnValue(loginRequest.promise)
    const { wrapper } = await mountLoginPage('/login')

    await wrapper.find('input[name="username"]').setValue('worker')
    await wrapper.find('input[name="password"]').setValue('secret')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    await wrapper.find('form').trigger('submit')

    expect(mocks.login).toHaveBeenCalledTimes(1)

    loginRequest.resolve({ accessToken: 'mobile-token' })
    await flushPromises()

    expect(mocks.login).toHaveBeenCalledTimes(1)
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
  })

  it('handles login failure in the page and keeps entered form values', async () => {
    mocks.getPermissionInfo.mockRejectedValue(new Error('权限加载失败'))
    const { TOKEN_KEY, wrapper } = await mountLoginPage('/login')

    await wrapper.find('input[name="username"]').setValue('worker')
    await wrapper.find('input[name="password"]').setValue('secret')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').text()).toBe('权限加载失败')
    expect(window.localStorage.getItem(TOKEN_KEY)).toBeNull()
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
    expect(window.localStorage.getItem('project_mobile_permissions')).toBeNull()
    expect(wrapper.find('input[name="username"]').element).toHaveProperty('value', 'worker')
    expect(wrapper.find('input[name="password"]').element).toHaveProperty('value', 'secret')

    mocks.getPermissionInfo.mockResolvedValue({ permissions: [] })
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.login).toHaveBeenCalledTimes(2)
  })

  it('accepts a successful tenantless login response and loads permissions', async () => {
    mocks.login.mockResolvedValueOnce({ accessToken: 'tenantless-token' })
    mocks.getPermissionInfo.mockResolvedValueOnce({ permissions: ['project:work-report:query'] })
    const { createPinia, setActivePinia } = await import('pinia')
    const { PERMISSIONS_KEY } = await import('@/utils/permissions')
    const { useAuthStore } = await import('@/stores/auth')
    setActivePinia(createPinia())
    const authStore = useAuthStore()

    await expect(authStore.login({ username: 'worker', password: 'secret' })).resolves.toBeUndefined()

    expect(mocks.getPermissionInfo).toHaveBeenCalledTimes(1)
    expect(authStore.token).toBe('tenantless-token')
    expect(JSON.parse(window.localStorage.getItem(PERMISSIONS_KEY) || '[]'))
      .toEqual(['project:work-report:query'])
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
  })

  it('commits only the latest concurrent login result and clears the old permission snapshot first', async () => {
    const first = deferred<{ accessToken: string }>()
    const second = deferred<{ accessToken: string }>()
    mocks.login.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    mocks.getPermissionInfo.mockResolvedValue({ permissions: ['project:delivery-signoff:query'] })
    const { createPinia, setActivePinia } = await import('pinia')
    const { TOKEN_KEY, useAuthStore } = await import('@/stores/auth')
    const { PERMISSIONS_KEY, storePermissions } = await import('@/utils/permissions')
    setActivePinia(createPinia())
    const authStore = useAuthStore()
    storePermissions(['project:product-outbound:update'])

    const firstLogin = authStore.login({ username: 'first', password: 'secret' })
    expect(window.localStorage.getItem(PERMISSIONS_KEY)).toBeNull()
    const secondLogin = authStore.login({ username: 'second', password: 'secret' })
    second.resolve({ accessToken: 'second-token' })
    await secondLogin
    first.resolve({ accessToken: 'first-token' })
    await firstLogin

    expect(authStore.token).toBe('second-token')
    expect(window.localStorage.getItem(TOKEN_KEY)).toBe('second-token')
    expect(JSON.parse(window.localStorage.getItem(PERMISSIONS_KEY) || '[]'))
      .toEqual(['project:delivery-signoff:query'])
  })
})

describe('router guard', () => {
  it('redirects protected pages to login when token is missing', async () => {
    const router = await createGuardTestRouter()

    await router.push('/work-reports')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/work-reports')
  })

  it('allows protected pages when token exists', async () => {
    const { TOKEN_KEY } = await import('@/stores/auth')
    const { storePermissions } = await import('@/utils/permissions')
    window.localStorage.setItem(TOKEN_KEY, 'existing-token')
    storePermissions([])
    const router = await createGuardTestRouter()

    await router.push('/work-reports')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/work-reports')
  })

  it('denies direct O7 fulfillment routes without their query permission', async () => {
    const { TOKEN_KEY } = await import('@/stores/auth')
    const { storePermissions } = await import('@/utils/permissions')
    window.localStorage.setItem(TOKEN_KEY, 'query-only-token')
    storePermissions([])
    const router = await createGuardTestRouter()

    await router.push('/outbounds')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/home')
    expect(router.currentRoute.value.query.denied).toBe('project:product-outbound:query')
  })

  it('expires a pre-upgrade token that has no permission snapshot', async () => {
    const { TOKEN_KEY } = await import('@/stores/auth')
    window.localStorage.setItem(TOKEN_KEY, 'legacy-token')
    const router = await createGuardTestRouter()

    await router.push('/home')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/home')
    expect(router.currentRoute.value.query.expired).toBe('permissions')
    expect(window.localStorage.getItem(TOKEN_KEY)).toBeNull()
  })
})

describe('request', () => {
  it('injects Authorization bearer token into outgoing requests', async () => {
    const { TOKEN_KEY } = await import('@/stores/auth')
    window.localStorage.setItem(TOKEN_KEY, 'request-token')
    window.localStorage.setItem('project_mobile_tenant_id', '42')
    const { request } = await import('@/utils/request')

    await expect(
      request.get<{ ok: boolean }>({
        url: '/project/mobile/example',
        params: { pageNo: 1 }
      })
    ).resolves.toEqual({ ok: true })

    expect(mocks.lastAxiosConfig).toMatchObject({
      method: 'GET',
      url: '/project/mobile/example',
      params: { pageNo: 1 },
      headers: {
        Authorization: 'Bearer request-token',
        'tenant-id': '42'
      }
    })
  })

  it('fails loudly and shows toast when business code is not zero', async () => {
    const { request } = await import('@/utils/request')
    mocks.axiosRequest.mockImplementationOnce((config: AxiosConfig) =>
      respondWithCommonResult(config, {
        code: 500,
        msg: 'Biz failed',
        data: null
      })
    )

    await expect(
      request.post({
        url: '/project/mobile/example',
        data: { id: 1 }
      })
    ).rejects.toThrow('Biz failed')

    expect(mocks.showFailToast).toHaveBeenCalledWith('Biz failed')
  })

  it('reads CommonResult.msg and shows it for business errors', async () => {
    const { request } = await import('@/utils/request')
    mocks.axiosRequest.mockImplementationOnce((config: AxiosConfig) =>
      respondWithCommonResult(config, {
        code: 500,
        msg: '后端业务失败',
        data: null
      })
    )

    await expect(request.post({ url: '/project/mobile/example' })).rejects.toThrow('后端业务失败')
    expect(mocks.showFailToast).toHaveBeenCalledWith('后端业务失败')
  })

  it('keeps the token and shows the backend reason for HTTP 403', async () => {
    const { TOKEN_KEY } = await import('@/stores/auth')
    window.localStorage.setItem(TOKEN_KEY, 'forbidden-token')
    const { request } = await import('@/utils/request')
    const forbidden = Object.assign(new Error('Request failed with status code 403'), {
      isAxiosError: true,
      config: { headers: { Authorization: 'Bearer forbidden-token' } },
      response: {
        status: 403,
        data: { code: 403, msg: '您无权访问该租户的数据' }
      }
    })
    mocks.axiosRequest.mockImplementationOnce(async (config: AxiosConfig) => {
      await applyRequestInterceptor(config)
      throw forbidden
    })

    await expect(request.get({ url: '/project/mobile/forbidden' })).rejects.toBe(forbidden)
    expect(window.localStorage.getItem(TOKEN_KEY)).toBe('forbidden-token')
    expect(mocks.showFailToast).toHaveBeenCalledWith('您无权访问该租户的数据')
  })

  it('shows a retryable network message when Axios has no response', async () => {
    const { request } = await import('@/utils/request')
    const networkError = Object.assign(new Error('Network Error'), {
      isAxiosError: true
    })
    mocks.axiosRequest.mockImplementationOnce(async (config: AxiosConfig) => {
      await applyRequestInterceptor(config)
      throw networkError
    })

    await expect(request.get({ url: '/project/mobile/network-error' })).rejects.toBe(networkError)
    expect(mocks.showFailToast).toHaveBeenCalledWith('网络异常，请稍后重试')
  })

  it('recognizes CommonResult code 401 and binds expiry to the request token', async () => {
    const expireSessionForRequest = vi.fn()
    vi.doMock('@/utils/authFailure', () => ({ expireSessionForRequest }))
    const { TOKEN_KEY } = await import('@/stores/auth')
    window.localStorage.setItem(TOKEN_KEY, 'body-401-token')
    const { request } = await import('@/utils/request')
    mocks.axiosRequest.mockImplementationOnce((config: AxiosConfig) =>
      respondWithCommonResult(config, {
        code: 401,
        msg: '登录已过期',
        data: null
      })
    )

    await expect(request.get({ url: '/project/mobile/expired' })).rejects.toThrow('登录已过期')

    expect(expireSessionForRequest).toHaveBeenCalledWith(
      'body-401-token',
      expect.objectContaining({
        baseUrl: '/',
        removeToken: expect.any(Function)
      })
    )
    vi.doUnmock('@/utils/authFailure')
  })

  it('forwards query parameters for post and put commands', async () => {
    const { request } = await import('@/utils/request')

    await request.post({
      url: '/project/mobile/product-inbound/confirm',
      params: { id: 201 }
    })
    await request.put({
      url: '/project/mobile/contract/update',
      params: { id: 31 },
      data: { contractNo: 'HT-2026-001' }
    })

    expect(mocks.axiosRequest).toHaveBeenNthCalledWith(1, {
      method: 'POST',
      url: '/project/mobile/product-inbound/confirm',
      params: { id: 201 },
      data: undefined
    })
    expect(mocks.axiosRequest).toHaveBeenNthCalledWith(2, {
      method: 'PUT',
      url: '/project/mobile/contract/update',
      params: { id: 31 },
      data: { contractNo: 'HT-2026-001' }
    })
  })

  it('fails loudly and shows toast on HTTP errors', async () => {
    const { request } = await import('@/utils/request')
    const httpError = Object.assign(new Error('Request failed with status code 500'), {
      isAxiosError: true,
      response: { status: 500 }
    })
    mocks.axiosRequest.mockImplementationOnce(async (config: AxiosConfig) => {
      await applyRequestInterceptor(config)
      throw httpError
    })

    await expect(
      request.get({
        url: '/project/mobile/server-error'
      })
    ).rejects.toBe(httpError)

    expect(mocks.showFailToast).toHaveBeenCalledWith('Request failed with status code 500')
  })

  it('does not let a stale request 401 delete a newer login token', async () => {
    const release = deferred<void>()
    const { TOKEN_KEY } = await import('@/stores/auth')
    window.localStorage.setItem(TOKEN_KEY, 'old-token')
    const stale401 = Object.assign(new Error('Request failed with status code 401'), {
      isAxiosError: true,
      response: { status: 401 }
    })
    mocks.axiosRequest.mockImplementationOnce(async (config: AxiosConfig) => {
      const authorizedConfig = await applyRequestInterceptor(config)
      Object.assign(stale401, { config: authorizedConfig })
      await release.promise
      throw stale401
    })
    const { request } = await import('@/utils/request')

    const pending = request.get({ url: '/system/auth/get-permission-info' })
    await Promise.resolve()
    window.localStorage.setItem(TOKEN_KEY, 'new-token')
    release.resolve()

    await expect(pending).rejects.toBe(stale401)
    expect(window.localStorage.getItem(TOKEN_KEY)).toBe('new-token')
  })

  it('does not let a stale unauthenticated 401 delete a newer login token', async () => {
    const release = deferred<void>()
    const { TOKEN_KEY } = await import('@/stores/auth')
    const stale401 = Object.assign(new Error('Request failed with status code 401'), {
      isAxiosError: true,
      response: { status: 401 }
    })
    mocks.axiosRequest.mockImplementationOnce(async (config: AxiosConfig) => {
      const authorizedConfig = await applyRequestInterceptor(config)
      Object.assign(stale401, { config: authorizedConfig })
      await release.promise
      throw stale401
    })
    const { request } = await import('@/utils/request')

    const pending = request.post({ url: '/system/auth/login', data: { username: 'old' } })
    await Promise.resolve()
    window.localStorage.setItem(TOKEN_KEY, 'new-token')
    release.resolve()

    await expect(pending).rejects.toBe(stale401)
    expect(window.localStorage.getItem(TOKEN_KEY)).toBe('new-token')
  })
})

async function mountLoginPage(initialPath = '/login?redirect=/after-login') {
  const { createPinia, setActivePinia } = await import('pinia')
  const { createMemoryHistory, createRouter } = await import('vue-router')
  const [{ default: LoginPage }, { default: Vant }, { TOKEN_KEY, useAuthStore }] =
    await Promise.all([
      import('@/views/LoginPage.vue'),
      import('vant'),
      import('@/stores/auth')
    ])
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: LoginPage, meta: { public: true } },
      { path: '/home', component: { template: '<div />' } },
      { path: '/after-login', component: { template: '<div />' } }
    ]
  })

  await router.push(initialPath)
  await router.isReady()
  const replaceSpy = vi.spyOn(router, 'replace')
  const wrapper = mount(LoginPage, {
    global: {
      plugins: [pinia, router, Vant]
    }
  })

  return {
    TOKEN_KEY,
    authStore: useAuthStore(),
    replaceSpy,
    wrapper
  }
}

async function createGuardTestRouter() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: { template: '<div />' }, meta: { public: true } },
      { path: '/home', component: { template: '<div />' } },
      { path: '/work-reports', component: { template: '<div />' } },
      {
        path: '/outbounds',
        component: { template: '<div />' },
        meta: { permission: 'project:product-outbound:query' }
      }
    ]
  })
  router.beforeEach(mobileNavigationGuard)
  return router
}

async function respondWithCommonResult(config: AxiosConfig, data: unknown) {
  const authorizedConfig = await applyRequestInterceptor(config)
  return { data, config: authorizedConfig }
}

async function applyRequestInterceptor(config: AxiosConfig) {
  const normalizedConfig = {
    ...config,
    headers: { ...(config.headers || {}) }
  }

  mocks.lastAxiosConfig = mocks.requestInterceptor
    ? await mocks.requestInterceptor(normalizedConfig)
    : normalizedConfig

  return mocks.lastAxiosConfig
}
