import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'

import HomePage from '@/views/HomePage.vue'
import { storePermissions } from '@/utils/permissions'

const mocks = vi.hoisted(() => ({
  getApprovalTodoPage: vi.fn(),
  getMyProcessTaskPage: vi.fn(),
  getMyWorkReportPage: vi.fn(),
  logoutRequest: vi.fn(),
  push: vi.fn(),
  replace: vi.fn(),
  route: { query: {} as Record<string, string> },
  showConfirmDialog: vi.fn()
}))

const deferred = <T>() => {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, reject, resolve }
}

vi.mock('@/api/mobileApply', () => ({
  getApprovalTodoPage: mocks.getApprovalTodoPage
}))

vi.mock('@/api/mobileReport', () => ({
  getMyProcessTaskPage: mocks.getMyProcessTaskPage,
  getMyWorkReportPage: mocks.getMyWorkReportPage
}))

vi.mock('@/utils/request', () => ({
  request: { post: mocks.logoutRequest },
  TENANT_ID_KEY: 'project_mobile_tenant_id'
}))

vi.mock('vant', () => ({
  showConfirmDialog: mocks.showConfirmDialog,
  showFailToast: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
  useRouter: () => ({
    push: mocks.push,
    replace: mocks.replace
  })
}))

let testPinia: ReturnType<typeof createPinia>

describe('HomePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    window.localStorage.clear()
    testPinia = createPinia()
    setActivePinia(testPinia)
    mocks.getMyProcessTaskPage.mockResolvedValue({ list: [], total: 7 })
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 3 })
    mocks.getApprovalTodoPage.mockResolvedValue({ list: [], total: 2 })
    mocks.logoutRequest.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    mocks.route.query = {}
    storePermissions(['project:product-outbound:query', 'project:delivery-signoff:query'])
  })

  it('loads mobile dashboard totals and routes quick entries', async () => {
    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: {
            emits: ['click'],
            template: '<button @click="$emit(\'click\')"><slot /></button>'
          }
        }
      }
    })
    await flushPromises()

    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 1 })
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 1 })
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 1 })

    const metricTexts = wrapper.findAll('.metric-card').map((card) => card.text())
    expect(metricTexts).toEqual(expect.arrayContaining(['7我的工序', '3报工记录', '2待办审批']))

    const clickQuickEntry = async (label: string) => {
      const button = wrapper.findAll('button').find((item) => item.text() === label)
      expect(button, `quick entry ${label}`).toBeTruthy()
      await button!.trigger('click')
    }

    await clickQuickEntry('我的工序')
    await clickQuickEntry('报工记录')
    await clickQuickEntry('申请单')
    await clickQuickEntry('我的审批')
    await clickQuickEntry('个人中心')
    await clickQuickEntry('AI 洞察')
    await clickQuickEntry('交接审核')
    await clickQuickEntry('合同管理')
    await clickQuickEntry('成品出库')
    await clickQuickEntry('客户签收')
    await clickQuickEntry('返工复验')

    expect(mocks.push).toHaveBeenNthCalledWith(1, '/processes')
    expect(mocks.push).toHaveBeenNthCalledWith(2, '/work-reports')
    expect(mocks.push).toHaveBeenNthCalledWith(3, '/applies')
    expect(mocks.push).toHaveBeenNthCalledWith(4, '/approval/tasks')
    expect(mocks.push).toHaveBeenNthCalledWith(5, '/profile')
    expect(mocks.push).toHaveBeenNthCalledWith(6, '/ai/insights')
    expect(mocks.push).toHaveBeenNthCalledWith(7, '/process-handover/reviews')
    expect(mocks.push).toHaveBeenNthCalledWith(8, '/contracts')
    expect(mocks.push).toHaveBeenNthCalledWith(9, '/outbounds')
    expect(mocks.push).toHaveBeenNthCalledWith(10, '/delivery-signoff')
    expect(mocks.push).toHaveBeenNthCalledWith(11, '/reworks')
  })

  it('shows a persistent explanation after a permission-gated route is denied', async () => {
    mocks.route.query = { denied: 'project:product-outbound:query' }
    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('权限不足')
    expect(wrapper.get('[role="alert"]').text()).toContain('成品出库')
  })

  it('keeps each metric pending without rendering a default zero', async () => {
    const processPage = deferred<{ total: number }>()
    const reportPage = deferred<{ total: number }>()
    const approvalPage = deferred<{ total: number }>()
    mocks.getMyProcessTaskPage.mockReturnValue(processPage.promise)
    mocks.getMyWorkReportPage.mockReturnValue(reportPage.promise)
    mocks.getApprovalTodoPage.mockReturnValue(approvalPage.promise)

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[data-test="metric-process-loading"]').text()).toBe('读取中…')
    expect(wrapper.findAll('.metric-value').map((value) => value.text())).not.toContain('0')

    processPage.resolve({ total: 7 })
    reportPage.resolve({ total: 3 })
    approvalPage.resolve({ total: 2 })
    await flushPromises()

    expect(wrapper.get('[data-test="metric-process-value"]').text()).toBe('7')
    expect(wrapper.get('[data-test="metric-report-value"]').text()).toBe('3')
    expect(wrapper.get('[data-test="metric-approval-value"]').text()).toBe('2')
  })

  it('keeps one metric error visible and retries only that metric', async () => {
    const processError = new Error('process unavailable')
    mocks.getMyProcessTaskPage.mockRejectedValueOnce(processError).mockResolvedValueOnce({ total: 7 })
    mocks.getMyWorkReportPage.mockResolvedValue({ total: 3 })
    mocks.getApprovalTodoPage.mockResolvedValue({ total: 2 })

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[data-test="metric-process-error"]').text()).toContain('process unavailable')
    expect(wrapper.get('[data-test="metric-process-retry"]').attributes('data-size')).toBe('44')
    expect(wrapper.get('[data-test="metric-report-value"]').text()).toBe('3')
    expect(wrapper.get('[data-test="metric-approval-value"]').text()).toBe('2')

    await wrapper.get('[data-test="metric-process-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(1)
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-test="metric-process-value"]').text()).toBe('7')
    expect(wrapper.find('[data-test="metric-process-error"]').exists()).toBe(false)
  })

  it('gives each metric retry a distinct accessible name without cross-reloading metrics', async () => {
    mocks.getMyProcessTaskPage.mockRejectedValueOnce(new Error('process unavailable')).mockResolvedValueOnce({ total: 7 })
    mocks.getMyWorkReportPage.mockRejectedValueOnce(new Error('report unavailable')).mockResolvedValueOnce({ total: 3 })
    mocks.getApprovalTodoPage.mockRejectedValueOnce(new Error('approval unavailable')).mockResolvedValueOnce({ total: 2 })

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button @click="$emit(\'click\')"><slot /></button>' }
        }
      }
    })
    await flushPromises()

    const retries = [
      ['重试我的工序', 'metric-process-retry'],
      ['重试报工记录', 'metric-report-retry'],
      ['重试待办审批', 'metric-approval-retry']
    ]
    for (const [accessibleName, testId] of retries) {
      const button = wrapper.get(`[aria-label="${accessibleName}"]`)
      expect(button.attributes('data-test')).toBe(testId)
      expect(button.text()).toBe('重试')
    }

    await wrapper.get('[aria-label="重试我的工序"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(1)
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(1)

    await wrapper.get('[aria-label="重试报工记录"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(2)
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(1)

    await wrapper.get('[aria-label="重试待办审批"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(2)
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(2)
  })

  it('deduplicates a pending metric retry and permits another retry after completion', async () => {
    const firstAttempt = deferred<{ total: number }>()
    const secondAttempt = deferred<{ total: number }>()
    const thirdAttempt = deferred<{ total: number }>()
    mocks.getMyProcessTaskPage
      .mockReset()
      .mockReturnValue(firstAttempt.promise)
    mocks.getMyWorkReportPage.mockResolvedValue({ total: 3 })
    mocks.getApprovalTodoPage.mockResolvedValue({ total: 2 })

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()
    expect(wrapper.find('[data-test="metric-process-loading"]').exists()).toBe(true)
    firstAttempt.reject(new Error('process unavailable'))
    await flushPromises()
    await nextTick()

    expect(wrapper.get('[data-test="metric-process-error"]').text()).toContain('process unavailable')
    mocks.getMyProcessTaskPage.mockReturnValue(secondAttempt.promise)
    await wrapper.get('[data-test="metric-process-retry"]').trigger('click')
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    const loadingRetry = wrapper.get('[data-test="metric-process-retry"]')
    expect(loadingRetry.attributes('disabled')).toBeDefined()
    await loadingRetry.trigger('click')
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(2)
    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(1)
    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(1)

    secondAttempt.reject(new Error('still unavailable'))
    await flushPromises()
    mocks.getMyProcessTaskPage.mockReturnValueOnce(thirdAttempt.promise)
    await wrapper.get('[data-test="metric-process-retry"]').trigger('click')
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(3)

    thirdAttempt.resolve({ total: 9 })
    await flushPromises()
    expect(wrapper.get('[data-test="metric-process-value"]').text()).toBe('9')
  })

  it('shows a labelled logout entry and keeps the session when confirmation is cancelled', async () => {
    window.localStorage.setItem('project_mobile_access_token', 'active-token')
    window.localStorage.setItem('project_mobile_tenant_id', '42')
    window.localStorage.setItem('project_mobile_permissions', '["project:query"]')
    mocks.showConfirmDialog.mockRejectedValueOnce(new Error('cancelled'))

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    const logoutButton = wrapper.get('[data-test="logout-button"]')
    expect(logoutButton.text()).toBe('退出登录')
    expect(logoutButton.attributes('data-size')).toBe('44')

    await logoutButton.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.logoutRequest).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
    expect(window.localStorage.getItem('project_mobile_access_token')).toBe('active-token')
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBe('42')
  })

  it('confirms logout once, shows loading, clears the session and replaces to login', async () => {
    const logoutRequest = deferred<boolean>()
    mocks.logoutRequest.mockReturnValue(logoutRequest.promise)
    window.localStorage.setItem('project_mobile_access_token', 'active-token')
    window.localStorage.setItem('project_mobile_tenant_id', '42')
    window.localStorage.setItem('project_mobile_permissions', '["project:query"]')

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    const logoutButton = wrapper.get('[data-test="logout-button"]')
    await logoutButton.trigger('click')
    await flushPromises()

    expect(mocks.logoutRequest).toHaveBeenCalledTimes(1)
    expect(logoutButton.attributes('disabled')).toBeDefined()
    expect(logoutButton.attributes('aria-busy')).toBe('true')

    await logoutButton.trigger('click')
    expect(mocks.logoutRequest).toHaveBeenCalledTimes(1)

    logoutRequest.resolve(true)
    await flushPromises()

    expect(window.localStorage.getItem('project_mobile_access_token')).toBeNull()
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
    expect(window.localStorage.getItem('project_mobile_permissions')).toBeNull()
    expect(mocks.replace).toHaveBeenCalledWith('/login')
  })

  it('shows a visible logout failure while clearing the session and replacing to login', async () => {
    mocks.logoutRequest.mockRejectedValueOnce(new Error('remote logout unavailable'))
    window.localStorage.setItem('project_mobile_access_token', 'active-token')
    window.localStorage.setItem('project_mobile_tenant_id', '42')
    window.localStorage.setItem('project_mobile_permissions', '["project:query"]')

    const wrapper = mount(HomePage, {
      global: {
        plugins: [testPinia],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: { template: '<button><slot /></button>' }
        }
      }
    })
    await flushPromises()

    await wrapper.get('[data-test="logout-button"]').trigger('click')
    await flushPromises()

    expect((await import('vant')).showFailToast)
      .toHaveBeenCalledWith('退出服务暂时不可用，但已结束当前登录')
    expect(window.localStorage.getItem('project_mobile_access_token')).toBeNull()
    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
    expect(window.localStorage.getItem('project_mobile_permissions')).toBeNull()
    expect(mocks.replace).toHaveBeenCalledWith('/login')
  })
})
