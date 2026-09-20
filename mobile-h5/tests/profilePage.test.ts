import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import UserProfilePage from '@/views/UserProfilePage.vue'

const mocks = vi.hoisted(() => ({
  getUserProfile: vi.fn(),
  logout: vi.fn(),
  replace: vi.fn(),
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn()
}))

vi.mock('@/api/auth', () => ({
  getUserProfile: mocks.getUserProfile
}))

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ logout: mocks.logout })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: mocks.replace })
}))

vi.mock('vant', () => ({
  showConfirmDialog: mocks.showConfirmDialog,
  showFailToast: mocks.showFailToast
}))

const profile = {
  id: '9007199254740993',
  username: 'worker',
  nickname: '现场员工',
  email: 'worker@example.com',
  mobile: '13800138000',
  sex: 1,
  avatar: 'https://example.com/avatar.png',
  loginIp: '127.0.0.1',
  loginDate: '2026-08-25T10:00:00',
  createTime: '2026-01-01T10:00:00',
  dept: { id: '2087123349853548553', name: '维修部' },
  posts: [{ id: '66', name: '维修员' }],
  roles: [{ id: '77', name: '员工' }]
}

const mountPage = () => mount(UserProfilePage, {
  global: {
    stubs: {
      VanNavBar: { template: '<nav />' },
      BottomTabs: { template: '<footer />' }
    }
  }
})

describe('UserProfilePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.getUserProfile.mockResolvedValue(profile)
    mocks.logout.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
  })

  it('renders the formal profile fields without losing high ids and reuses logout', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getUserProfile).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-test="profile-id"]').text()).toBe('9007199254740993')
    expect(wrapper.get('[data-test="profile-username"]').text()).toBe('worker')
    expect(wrapper.get('[data-test="profile-nickname"]').text()).toBe('现场员工')
    expect(wrapper.get('[data-test="profile-dept"]').text()).toBe('维修部')
    expect(wrapper.get('[data-test="profile-posts"]').text()).toBe('维修员')
    expect(wrapper.get('[data-test="profile-roles"]').text()).toBe('员工')
    expect(wrapper.get('[data-test="profile-create-time"]').text()).toBe('2026-01-01T10:00:00')

    await wrapper.get('[data-test="profile-logout"]').trigger('click')
    await flushPromises()

    expect(mocks.logout).toHaveBeenCalledTimes(1)
    expect(mocks.replace).toHaveBeenCalledWith('/login')
  })

  it('presents the account page as a structured workspace with a clear exit area', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('main.profile-page[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="profile-hero"]').text()).toContain('个人中心')
    const summary = wrapper.get('[data-testid="profile-summary"]')
    expect(summary.text()).toContain('账号信息')
    expect(summary.classes()).toContain('profile-info-card')
    expect(summary.element.previousElementSibling).toBe(wrapper.get('[data-testid="profile-hero"]').element)
    expect(wrapper.get('[data-testid="profile-actions"]').attributes('aria-label')).toBe('账号操作')

    const longValue = wrapper.get('[data-test="profile-dept"]')
    expect(longValue.classes()).toContain('profile-value')
    expect(wrapper.get('[data-test="profile-logout"]').classes()).toContain('primary-action')
    expect(wrapper.get('[data-test="profile-logout"]').attributes('data-size')).toBe('48')
    expect(wrapper.find('.bottom-tabs, footer').exists()).toBe(true)
  })

  it('keeps a profile load failure visible and retries the same official request', async () => {
    const profileError = new Error('个人信息加载失败')
    mocks.getUserProfile.mockRejectedValueOnce(profileError)
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-test="profile-error"]').text()).toContain('个人信息加载失败')
    expect(wrapper.get('[data-test="profile-retry"]').text()).toBe('重试')

    await wrapper.get('[data-test="profile-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getUserProfile).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[data-test="profile-username"]').text()).toBe('worker')
    expect(wrapper.find('[data-test="profile-error"]').exists()).toBe(false)
  })
})
