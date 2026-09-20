import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'
import { defineComponent } from 'vue'

import AcceptanceApplicationPage from '@/views/AcceptanceApplicationPage.vue'

const mocks = vi.hoisted(() => ({
  createApplication: vi.fn(),
  getAcceptanceApplicationPage: vi.fn(),
  submitApplication: vi.fn(),
  uploadAcceptanceAttachment: vi.fn(),
  route: { query: {} as Record<string, string> },
  router: { back: vi.fn(), replace: vi.fn() },
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileAcceptance', () => ({
  createAcceptanceApplication: mocks.createApplication,
  getAcceptanceApplicationPage: mocks.getAcceptanceApplicationPage,
  getAcceptanceRecord: vi.fn(),
  submitAcceptanceApplication: mocks.submitApplication,
  uploadAcceptanceAttachment: mocks.uploadAcceptanceAttachment
}))
vi.mock('@/api/mobileRework', () => ({ getReworkRecord: vi.fn() }))
vi.mock('vue-router', () => ({ useRoute: () => mocks.route, useRouter: () => mocks.router }))
vi.mock('vant', async () => ({
  ...await vi.importActual<typeof import('vant')>('vant'),
  showSuccessToast: mocks.showSuccessToast
}))

const ProjectSelectFieldStub = defineComponent({
  name: 'ProjectSelectField',
  emits: ['update:modelValue'],
  template: '<button data-testid="project-picker" @click="$emit(\'update:modelValue\', \'9007199254740993\')">选择项目</button>'
})

const global = {
  plugins: [Vant],
  stubs: {
    ProjectSelectField: ProjectSelectFieldStub,
    VanList: { emits: ['load'], template: '<div><slot /></div>' },
    VanNavBar: { template: '<nav />' }
  }
}

describe('AcceptanceApplicationPage project-level flow', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    window.localStorage.clear()
    mocks.route.query = {}
    mocks.getAcceptanceApplicationPage.mockResolvedValue({ list: [], total: 0 })
    mocks.createApplication.mockResolvedValue('1001')
    mocks.submitApplication.mockResolvedValue(true)
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:acceptance-application:create',
      'project:acceptance-application:query'
    ]))
  })

  it('selects a project directly and never exposes a process-task selector', async () => {
    const wrapper = mount(AcceptanceApplicationPage, { global })
    await flushPromises()
    expect(wrapper.text()).toContain('请选择要申请验收的项目')
    expect(wrapper.text()).not.toContain('请选择要申请验收的工序')
    expect(wrapper.find('[data-testid="acceptance-application-action-panel"]').exists()).toBe(false)
    await wrapper.get('[data-testid="acceptance-project-field"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="acceptance-application-action-panel"]').exists()).toBe(true)
  })

  it('creates and submits with the exact project id and no processTaskId', async () => {
    mocks.route.query = { projectId: '0009007199254740993' }
    const wrapper = mount(AcceptanceApplicationPage, { global })
    await flushPromises()
    await wrapper.find('input[name="acceptance-batch-qty"]').setValue('12.5000')
    await wrapper.find('button[aria-label="保存验收申请草稿"]').trigger('click')
    await flushPromises()
    expect(mocks.createApplication).toHaveBeenCalledWith(expect.objectContaining({
      projectId: '9007199254740993', batchQty: '12.5000'
    }))
    expect(mocks.createApplication.mock.calls[0][0]).not.toHaveProperty('processTaskId')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.submitApplication).toHaveBeenCalledWith('1001')
  })

  it('keeps project and request id when draft creation fails and retries', async () => {
    mocks.route.query = { projectId: '66' }
    mocks.createApplication.mockRejectedValueOnce(new Error('项目当前不满足验收申请条件'))
      .mockResolvedValueOnce('1002')
    const wrapper = mount(AcceptanceApplicationPage, { global })
    await flushPromises()
    await wrapper.find('input[name="acceptance-batch-qty"]').setValue('1')
    await wrapper.find('button[aria-label="保存验收申请草稿"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('项目当前不满足验收申请条件')
    await wrapper.find('button[aria-label="重试保存验收申请"]').trigger('click')
    await flushPromises()
    expect(mocks.createApplication).toHaveBeenCalledTimes(2)
    expect(mocks.createApplication.mock.calls[1][0].projectId).toBe('66')
    expect(mocks.createApplication.mock.calls[1][0].requestId)
      .toBe(mocks.createApplication.mock.calls[0][0].requestId)
  })

  it('does not render create actions without application-create permission', async () => {
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:acceptance-application:query'
    ]))
    mocks.route.query = { projectId: '66' }
    const wrapper = mount(AcceptanceApplicationPage, { global })
    await flushPromises()
    expect(wrapper.find('[data-testid="acceptance-application-action-panel"]').exists()).toBe(false)
    expect(mocks.createApplication).not.toHaveBeenCalled()
  })

  it('renders project-level application history', async () => {
    mocks.getAcceptanceApplicationPage.mockResolvedValue({
      list: [{ id: '1', acceptanceNo: 'YS-001', projectId: '66', projectName: '测试项目1', status: 'submitted', batchQty: '2' }],
      total: 1
    })
    const wrapper = mount(AcceptanceApplicationPage, { global })
    await flushPromises()
    expect(wrapper.text()).toContain('YS-001')
    expect(wrapper.text()).toContain('测试项目1')
    expect(wrapper.text()).not.toContain('工序任务')
  })
})
