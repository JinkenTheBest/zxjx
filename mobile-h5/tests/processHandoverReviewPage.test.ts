import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'

import ProcessHandoverReviewPage from '@/views/ProcessHandoverReviewPage.vue'

const mocks = vi.hoisted(() => ({
  approve: vi.fn(),
  getPage: vi.fn(),
  reject: vi.fn(),
  router: { back: vi.fn() },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileProcess', () => ({
  approveProcessHandover: mocks.approve,
  getProcessHandoverPage: mocks.getPage,
  rejectProcessHandover: mocks.reject
}))

vi.mock('vue-router', () => ({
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
  template: '<button :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
}

const fieldStub = {
  emits: ['update:modelValue'],
  props: ['label', 'modelValue'],
  methods: {
    updateValue(this: any, event: Event) {
      this.$emit('update:modelValue', (event.target as HTMLTextAreaElement).value)
    }
  },
  template: '<label><span>{{ label }}</span><textarea :aria-label="label" :value="modelValue" @input="updateValue" /></label>'
}

const mountPage = () => mount(ProcessHandoverReviewPage, {
  global: {
    stubs: {
      VanButton: buttonStub,
      VanEmpty: { template: '<div />' },
      VanField: fieldStub,
      VanList: { template: '<div><slot /></div>' },
      VanLoading: { template: '<div><slot /></div>' },
      VanNavBar: { template: '<nav />' },
      VanTag: { template: '<span><slot /></span>' }
    }
  }
})

describe('ProcessHandoverReviewPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.getPage.mockResolvedValue({
      list: [
        {
          id: 7,
          projectId: 10,
          projectName: '检修项目',
          previousTaskId: 66,
          previousTaskName: '拆解',
          nextTaskId: 67,
          nextTaskName: '检测',
          reviewRound: 1,
          status: 'pending',
          reviewerUserId: 501,
          reviewerUserName: '李师傅',
          submittedBy: 502,
          submittedByName: '王师傅',
          submittedAt: '2026-07-14T08:00:00',
          attachmentUrls: ['handover.jpg'],
          remark: '上道工序完成'
        },
        {
          id: 6,
          projectId: 10,
          projectName: '检修项目',
          previousTaskId: 65,
          previousTaskName: '接收',
          nextTaskId: 66,
          nextTaskName: '拆解',
          reviewRound: 1,
          status: 'approved',
          reviewerUserId: 501,
          reviewerUserName: '李师傅',
          submittedAt: '2026-07-13T08:00:00'
        }
      ],
      total: 2
    })
    mocks.approve.mockResolvedValue(true)
    mocks.reject.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
  })

  it('shows pending and history records but only pending records have review actions', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 20 })
    expect(wrapper.text()).toContain('项目名称 检修项目')
    expect(wrapper.get('.review-card [aria-label="交接工序"]').text()).toContain('拆解')
    expect(wrapper.get('.review-card [aria-label="交接工序"]').text()).toContain('检测')
    expect(wrapper.text()).toContain('李师傅')
    expect(wrapper.text()).toContain('王师傅')
    expect(wrapper.text()).toContain('2026-07-14 08:00:00')
    expect(wrapper.text()).not.toContain('工序 #66')
    expect(wrapper.text()).not.toContain('501')
    expect(wrapper.text()).toContain('待审核')
    expect(wrapper.text()).toContain('已通过')
    expect(wrapper.text()).toContain('上道工序完成')
    expect(wrapper.findAll('button').filter((button) => button.text() === '通过')).toHaveLength(1)
    expect(wrapper.findAll('button').filter((button) => button.text() === '驳回')).toHaveLength(1)
  })

  it('gives both pending records unique review action names and targets the second record', async () => {
    mocks.getPage.mockResolvedValue({
      list: [
        {
          id: 7,
          projectId: 10,
          projectName: '检修项目',
          previousTaskId: 66,
          previousTaskName: '拆解',
          nextTaskId: 67,
          nextTaskName: '检测',
          reviewRound: 1,
          status: 'pending',
          submittedAt: '2026-07-14T08:00:00'
        },
        {
          id: 8,
          projectId: 11,
          projectName: '泵站项目',
          previousTaskId: 68,
          previousTaskName: '装配',
          nextTaskId: 69,
          nextTaskName: '试验',
          reviewRound: 2,
          status: 'pending',
          submittedAt: '2026-07-15T08:00:00'
        }
      ],
      total: 2
    })
    const wrapper = mount(ProcessHandoverReviewPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { template: '<div />' },
          VanField: fieldStub,
          VanList: { template: '<div><slot /></div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const firstReject = wrapper.get('[aria-label="驳回工序交接（项目 检修项目，拆解→检测，第1轮）"]')
    const firstApprove = wrapper.get('[aria-label="通过工序交接（项目 检修项目，拆解→检测，第1轮）"]')
    const secondReject = wrapper.get('[aria-label="驳回工序交接（项目 泵站项目，装配→试验，第2轮）"]')
    const secondApprove = wrapper.get('[aria-label="通过工序交接（项目 泵站项目，装配→试验，第2轮）"]')
    expect(firstReject.text().trim()).toBe('驳回')
    expect(firstApprove.text().trim()).toBe('通过')
    expect(secondReject.text().trim()).toBe('驳回')
    expect(secondApprove.text().trim()).toBe('通过')

    await secondApprove.trigger('click')
    await flushPromises()
    expect(mocks.approve).toHaveBeenCalledWith({ id: '8', remark: '' })

    await wrapper.findAll('textarea[aria-label="驳回原因"]')[1].setValue('第二条需要修正')
    await wrapper.get('[aria-label="驳回工序交接（项目 泵站项目，装配→试验，第2轮）"]').trigger('click')
    await flushPromises()
    expect(mocks.reject).toHaveBeenCalledWith({ id: '8', reason: '第二条需要修正' })
  })

  it('requires a reason before rejecting and delegates reviewer identity to the backend', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '驳回')!.trigger('click')
    await flushPromises()
    expect(mocks.showFailToast).toHaveBeenCalledWith('请输入驳回原因')
    expect(mocks.reject).not.toHaveBeenCalled()

    await wrapper.find('textarea[aria-label="驳回原因"]').setValue('尺寸不符合要求')
    await wrapper.findAll('button').find((button) => button.text() === '驳回')!.trigger('click')
    await flushPromises()

    expect(mocks.reject).toHaveBeenCalledWith({ id: '7', reason: '尺寸不符合要求' })
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认驳回工序交接',
      message: expect.stringMatching(/项目 检修项目.*工序 拆解.*退回上道工序/)
    }))
    expect(mocks.reject.mock.calls[0][0]).not.toHaveProperty('reviewerUserId')
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('已驳回上道工序')
  })

  it('approves the pending handover without submitting a second handover command', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '通过')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认通过工序交接',
      message: expect.stringMatching(/项目 检修项目.*工序 拆解.*下一工序 检测/)
    }))
    expect(mocks.showConfirmDialog.mock.invocationCallOrder[0]).toBeLessThan(
      mocks.approve.mock.invocationCallOrder[0]
    )
    expect(mocks.approve).toHaveBeenCalledWith({ id: '7', remark: '' })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('上道工序审核通过')
  })

  it.each([
    ['通过', 'cancel'],
    ['驳回', 'close']
  ])('does not request %s when confirmation is dismissed', async (buttonText, dismissal) => {
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.find('textarea[aria-label="驳回原因"]').setValue('尺寸不符合要求')
    mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

    await wrapper.findAll('button').find((button) => button.text() === buttonText)!.trigger('click')
    await flushPromises()

    expect(mocks.approve).not.toHaveBeenCalled()
    expect(mocks.reject).not.toHaveBeenCalled()
  })
})
