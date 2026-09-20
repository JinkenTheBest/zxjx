import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { Field as VanField } from 'vant'

import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'

const mocks = vi.hoisted(() => ({
  approveApprovalTask: vi.fn(),
  getApprovalTaskDetail: vi.fn(),
  rejectApprovalTask: vi.fn(),
  router: {
    back: vi.fn(),
    replace: vi.fn()
  },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileApply', () => ({
  approveApprovalTask: mocks.approveApprovalTask,
  getApprovalTaskDetail: mocks.getApprovalTaskDetail,
  rejectApprovalTask: mocks.rejectApprovalTask
}))

vi.mock('vue-router', () => ({
  useRoute: () => ({
    query: {
      processInstanceId: 'process-1',
      taskId: 'task-1'
    }
  }),
  useRouter: () => mocks.router
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showConfirmDialog: mocks.showConfirmDialog,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

const buttonStub = {
  emits: ['click'],
  props: ['loading'],
  template: '<button type="button" :disabled="loading" @click="$emit(\'click\', $event)"><slot /></button>'
}

const mountApprovalDetail = () =>
  mount(ApprovalDetailPage, {
    global: {
      components: { VanField },
      stubs: {
        VanButton: buttonStub,
        VanCollapse: { template: '<div><slot /></div>' },
        VanCollapseItem: { template: '<div><slot /></div>' },
        VanEmpty: { template: '<div />' },
        VanLoading: { template: '<div><slot /></div>' },
        VanNavBar: { template: '<nav />' },
        VanTag: { template: '<span><slot /></span>' }
      }
    }
  })

describe('ApprovalDetailPage real VanField maxlength', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.router.replace.mockResolvedValue(undefined)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    mocks.approveApprovalTask.mockResolvedValue(true)
    mocks.getApprovalTaskDetail.mockResolvedValue({
      application: {
        applicationType: 'cost_apply',
        applicationId: 101,
        applicationNo: 'FY-2026-001',
        projectId: 20,
        processInstanceId: 'process-1',
        approvalStatus: 'processing',
        amount: 1200
      },
      historyTasks: [],
      versionChain: []
    })
  })

  it('limits supplementary Unicode input to 500 code points and submits the displayed value', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    expect(wrapper.findComponent(VanField).exists()).toBe(true)
    const textarea = wrapper.get<HTMLTextAreaElement>('textarea.van-field__control')
    const exactly500 = '\u{1F600}'.repeat(500)

    await textarea.setValue(exactly500)

    expect(textarea.element.value).toBe(exactly500)
    expect(Array.from(textarea.element.value)).toHaveLength(500)

    await textarea.setValue(`${exactly500}\u{1F600}`)
    await flushPromises()

    expect(textarea.element.value).toBe(exactly500)
    expect(Array.from(textarea.element.value)).toHaveLength(500)
    expect(wrapper.get('.van-field__word-limit').text()).toBe('500/500')

    const approveButton = wrapper
      .findAll('button')
      .find((button) => button.text() === '\u901A\u8FC7')
    expect(approveButton).toBeDefined()

    await approveButton!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({
      id: 'task-1',
      reason: exactly500
    })
    const submittedReason = mocks.approveApprovalTask.mock.calls[0][0].reason
    expect(Array.from(submittedReason)).toHaveLength(500)
  })
})
