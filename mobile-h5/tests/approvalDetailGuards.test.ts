import { flushPromises, mount } from '@vue/test-utils'
import { nextTick, reactive } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'
import type { ApprovalTaskDetail } from '@/api/mobileApply'

const mocks = vi.hoisted(() => ({
  approveApprovalTask: vi.fn(),
  getApprovalTaskDetail: vi.fn(),
  rejectApprovalTask: vi.fn(),
  route: {
    query: {} as Record<string, string | undefined>
  },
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
  useRoute: () => mocks.route,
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
  props: ['block', 'loading'],
  template: '<button type="button" :disabled="loading" @click="$emit(\'click\', $event)"><slot /></button>'
}

const detailStubs = {
  VanButton: buttonStub,
  VanCollapse: { template: '<div><slot /></div>' },
  VanCollapseItem: { template: '<div><slot /></div>' },
  VanEmpty: {
    props: ['description'],
    template: '<div class="empty">{{ description }}<slot /></div>'
  },
  VanField: {
    emits: ['update:modelValue'],
    props: ['label', 'maxlength', 'modelValue'],
    template: `
      <label>
        <span>{{ label }}</span>
        <textarea
          :maxlength="maxlength"
          :value="modelValue"
          @input="$emit('update:modelValue', $event.target.value)"
        />
      </label>
    `
  },
  VanLoading: { template: '<div><slot /></div>' },
  VanNavBar: {
    emits: ['click-left'],
    props: ['title'],
    template: '<nav><button type="button" @click="$emit(\'click-left\')">{{ title }}</button></nav>'
  },
  VanTag: { template: '<span><slot /></span>' }
}

const approvalDetail = (applicationNo = 'FY-2026-002'): ApprovalTaskDetail => ({
  application: {
    applicationType: 'cost_apply',
    applicationId: 102,
    applicationNo,
    projectId: 20,
    processInstanceId: 'process-1',
    approvalStatus: 'approved',
    amount: 1200
  },
  historyTasks: [
    {
      id: 'history-1',
      name: '\u4e3b\u7ba1\u5ba1\u6279',
      status: 2,
      reason: '\u540c\u610f',
      endTime: '2026-07-01 10:00:00'
    }
  ],
  versionChain: [
    {
      applicationType: 'cost_apply',
      applicationId: 102,
      rootApplicationId: 100,
      parentApplicationId: 101,
      versionNo: 2,
      latestFlag: true,
      applicationNo: 'FY-2026-002',
      approvalStatus: 'approved',
      processInstanceId: 'process-1',
      amount: 1200
    },
    {
      applicationType: 'cost_apply',
      applicationId: 101,
      rootApplicationId: 100,
      parentApplicationId: 100,
      versionNo: 1,
      latestFlag: false,
      applicationNo: 'FY-2026-001',
      approvalStatus: 'superseded',
      processInstanceId: 'process-old',
      amount: 900
    }
  ]
})

const deferred = <T>() => {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((promiseResolve, promiseReject) => {
    resolve = promiseResolve
    reject = promiseReject
  })
  return { promise, reject, resolve }
}

const pageErrors: unknown[] = []

const mountApprovalDetail = () =>
  mount(ApprovalDetailPage, {
    global: {
      config: {
        errorHandler: (error: unknown) => pageErrors.push(error)
      },
      stubs: detailStubs
    }
  })

const approvalDetailSubmitting = (wrapper: ReturnType<typeof mountApprovalDetail>) =>
  (
    wrapper.vm as unknown as {
      $: {
        setupState: {
          submitting: boolean
        }
      }
    }
  ).$.setupState

describe('ApprovalDetailPage guards', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    pageErrors.length = 0
    mocks.route.query = {
      processInstanceId: 'process-1',
      taskId: 'task-1'
    }
    mocks.router.replace.mockResolvedValue(undefined)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    mocks.getApprovalTaskDetail.mockResolvedValue(approvalDetail())
    mocks.approveApprovalTask.mockResolvedValue(true)
    mocks.rejectApprovalTask.mockResolvedValue(true)
  })

  it('shows a failure toast and skips loading when processInstanceId is missing', async () => {
    mocks.route.query = {
      taskId: 'task-1'
    }

    mountApprovalDetail()
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('\u7f3a\u5c11\u6d41\u7a0b\u5b9e\u4f8b')
    expect(mocks.getApprovalTaskDetail).not.toHaveBeenCalled()
  })

  it('renders done detail history and versions without approval actions', async () => {
    mocks.route.query = {
      processInstanceId: 'process-1',
      taskId: 'task-1',
      mode: 'done'
    }

    const wrapper = mountApprovalDetail()
    await flushPromises()

    expect(mocks.getApprovalTaskDetail).toHaveBeenCalledWith('process-1', 'task-1')
    expect(wrapper.text()).toContain('\u5ba1\u6279\u8be6\u60c5')
    expect(wrapper.text()).toContain('\u7248\u672c\u94fe')
    expect(wrapper.text()).toContain('\u5ba1\u6279\u5386\u53f2')
    expect(wrapper.text()).toContain('FY-2026-002')
    expect(wrapper.text()).toContain('V2')
    expect(wrapper.text()).toContain('\u4e3b\u7ba1\u5ba1\u6279')

    const buttons = wrapper.findAll('button')
    const buttonTexts = buttons.map((button) => button.text())
    expect(buttonTexts).not.toContain('\u901a\u8fc7')
    expect(buttonTexts).not.toContain('\u9a73\u56de')

    for (const button of buttons) {
      await button.trigger('click')
    }
    await flushPromises()

    expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
  })

  it('confirms approval with the application number and downstream consequence before requesting', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    expect(approveButton).toBeDefined()

    await approveButton!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-2026-002')
      })
    )
    const message = String(mocks.showConfirmDialog.mock.calls[0][0].message)
    expect(message).toContain('\u7ee7\u7eed\u6d41\u8f6c')
    expect(message).toContain('\u540e\u7eed\u4e1a\u52a1')
    expect(mocks.showConfirmDialog.mock.invocationCallOrder[0]).toBeLessThan(
      mocks.approveApprovalTask.mock.invocationCallOrder[0]
    )
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({ id: 'task-1', reason: '\u540c\u610f' })
  })

  it('locks duplicate approval clicks while confirmation is pending', async () => {
    const confirmation = deferred<void>()
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()

    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    expect(approveButton).toBeDefined()

    void approveButton!.trigger('click')
    await nextTick()
    void approveButton!.trigger('click')
    await nextTick()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)

    confirmation.resolve()
    await flushPromises()

    expect(mocks.approveApprovalTask).toHaveBeenCalledTimes(1)
  })

  it('locks duplicate rejection clicks while confirmation is pending', async () => {
    const confirmation = deferred<void>()
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    await wrapper.find('textarea').setValue('拒绝原因')

    const rejectButton = wrapper.findAll('button').find((button) => button.text() === '驳回')
    expect(rejectButton).toBeDefined()

    void rejectButton!.trigger('click')
    await nextTick()
    void rejectButton!.trigger('click')
    await nextTick()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)

    confirmation.resolve()
    await flushPromises()

    expect(mocks.rejectApprovalTask).toHaveBeenCalledTimes(1)
  })

  it('does not expose the previous actionable detail when the latest route load fails', async () => {
    const newRequest = deferred<ApprovalTaskDetail>()
    const loadError = new Error('\u65b0\u5ba1\u6279\u8be6\u60c5\u52a0\u8f7d\u5931\u8d25')
    const oldDetail = approvalDetail('FY-OLD')
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      processInstanceId === 'process-old' ? Promise.resolve(oldDetail) : newRequest.promise
    )

    const wrapper = mountApprovalDetail()
    await flushPromises()
    expect(wrapper.text()).toContain('FY-OLD')

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await nextTick()
    newRequest.reject(loadError)
    await flushPromises()

    expect(pageErrors).toHaveLength(0)
    expect(wrapper.get('[role="alert"]').text()).toContain('审批详情加载失败，请重试')
    expect(wrapper.text()).not.toContain('FY-OLD')
    const buttonTexts = wrapper.findAll('button').map((button) => button.text())
    expect(buttonTexts).not.toContain('\u901a\u8fc7')
    expect(buttonTexts).not.toContain('\u9a73\u56de')
    expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
  })

  it('does not submit an old approval confirmation after the route context changes', async () => {
    const confirmation = deferred<void>()
    const oldDetail = approvalDetail('FY-OLD')
    const newDetail = approvalDetail('FY-NEW')
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      Promise.resolve(processInstanceId === 'process-old' ? oldDetail : newDetail)
    )
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await approveButton!.trigger('click')
    await nextTick()
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-OLD')
      })
    )

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await flushPromises()
    expect(wrapper.text()).toContain('FY-NEW')

    confirmation.resolve()
    await flushPromises()

    expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('does not submit an old rejection confirmation after the route context changes', async () => {
    const confirmation = deferred<void>()
    const oldDetail = approvalDetail('FY-OLD')
    const newDetail = approvalDetail('FY-NEW')
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      Promise.resolve(processInstanceId === 'process-old' ? oldDetail : newDetail)
    )
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    await wrapper.find('textarea').setValue('\u7533\u8bf7\u5185\u5bb9\u9700\u8981\u4fee\u6539')
    const rejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    await rejectButton!.trigger('click')
    await nextTick()
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-OLD')
      })
    )

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await flushPromises()
    expect(wrapper.text()).toContain('FY-NEW')

    confirmation.resolve()
    await flushPromises()

    expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('keeps a new approval submitting when an old approval API finishes after the route changes', async () => {
    const oldApproval = deferred<boolean>()
    const newApproval = deferred<boolean>()
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      Promise.resolve(approvalDetail(processInstanceId === 'process-old' ? 'FY-OLD' : 'FY-NEW'))
    )
    mocks.approveApprovalTask
      .mockReturnValueOnce(oldApproval.promise)
      .mockReturnValueOnce(newApproval.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    const oldApproveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await oldApproveButton!.trigger('click')
    await nextTick()
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({ id: 'task-old', reason: '\u540c\u610f' })
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await flushPromises()
    const newApproveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    expect(newApproveButton!.attributes('disabled')).toBeUndefined()

    await newApproveButton!.trigger('click')
    await nextTick()
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({ id: 'task-new', reason: '\u540c\u610f' })
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    oldApproval.resolve(true)
    await flushPromises()

    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    newApproval.resolve(true)
    await flushPromises()

    expect(mocks.showSuccessToast).toHaveBeenCalledTimes(1)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('\u5df2\u5ba1\u6279\u901a\u8fc7')
    expect(mocks.router.replace).toHaveBeenCalledTimes(1)
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(false)
  })

  it('keeps a new rejection submitting when an old rejection API finishes after the route changes', async () => {
    const oldRejection = deferred<boolean>()
    const newRejection = deferred<boolean>()
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      Promise.resolve(approvalDetail(processInstanceId === 'process-old' ? 'FY-OLD' : 'FY-NEW'))
    )
    mocks.rejectApprovalTask
      .mockReturnValueOnce(oldRejection.promise)
      .mockReturnValueOnce(newRejection.promise)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    await wrapper.find('textarea').setValue('\u65e7\u4efb\u52a1\u9a73\u56de\u539f\u56e0')
    const oldRejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    await oldRejectButton!.trigger('click')
    await nextTick()
    expect(mocks.rejectApprovalTask).toHaveBeenCalledWith({
      id: 'task-old',
      reason: '\u65e7\u4efb\u52a1\u9a73\u56de\u539f\u56e0'
    })
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await flushPromises()
    await wrapper.find('textarea').setValue('\u65b0\u4efb\u52a1\u9a73\u56de\u539f\u56e0')
    const newRejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    expect(newRejectButton!.attributes('disabled')).toBeUndefined()

    await newRejectButton!.trigger('click')
    await nextTick()
    expect(mocks.rejectApprovalTask).toHaveBeenCalledWith({
      id: 'task-new',
      reason: '\u65b0\u4efb\u52a1\u9a73\u56de\u539f\u56e0'
    })
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    oldRejection.resolve(true)
    await flushPromises()

    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(true)

    newRejection.resolve(true)
    await flushPromises()

    expect(mocks.showSuccessToast).toHaveBeenCalledTimes(1)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('\u5df2\u9a73\u56de')
    expect(mocks.router.replace).toHaveBeenCalledTimes(1)
    expect(approvalDetailSubmitting(wrapper).submitting).toBe(false)
  })

  it('clears task-local approval input and AI expansion when the route context changes', async () => {
    const newRequest = deferred<ApprovalTaskDetail>()
    const newDetail = approvalDetail('FY-NEW')
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      processInstanceId === 'process-old'
        ? Promise.resolve(approvalDetail('FY-OLD'))
        : newRequest.promise
    )

    const wrapper = mountApprovalDetail()
    await flushPromises()
    await wrapper.find('textarea').setValue('\u65e7\u5ba1\u6279\u610f\u89c1')
    const setupState = (
      wrapper.vm as unknown as {
        $: {
          setupState: {
            aiEvidenceOpen: string[]
            reason: string
          }
        }
      }
    ).$.setupState
    setupState.aiEvidenceOpen = ['evidence']
    expect({
      aiEvidenceOpen: setupState.aiEvidenceOpen,
      reason: setupState.reason
    }).toEqual({
      aiEvidenceOpen: ['evidence'],
      reason: '\u65e7\u5ba1\u6279\u610f\u89c1'
    })

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await nextTick()

    expect({
      aiEvidenceOpen: setupState.aiEvidenceOpen,
      reason: setupState.reason
    }).toEqual({
      aiEvidenceOpen: [],
      reason: ''
    })

    newRequest.resolve(newDetail)
    await flushPromises()
    expect(wrapper.text()).toContain('FY-NEW')
  })

  it('keeps reused-route detail and approval bound to the latest parameter combination', async () => {
    const oldRequest = deferred<ApprovalTaskDetail>()
    const newRequest = deferred<ApprovalTaskDetail>()
    const oldDetail = approvalDetail('FY-OLD')
    const newDetail = approvalDetail('FY-NEW')
    mocks.route.query = reactive({
      processInstanceId: 'process-old',
      taskId: 'task-old'
    })
    mocks.getApprovalTaskDetail.mockImplementation((processInstanceId) =>
      processInstanceId === 'process-old' ? oldRequest.promise : newRequest.promise
    )

    const wrapper = mountApprovalDetail()
    await nextTick()
    const setupState = (
      wrapper.vm as unknown as {
        $: {
          setupState: {
            detail: ApprovalTaskDetail | undefined
            loading: boolean
          }
        }
      }
    ).$.setupState
    expect(mocks.getApprovalTaskDetail).toHaveBeenCalledWith('process-old', 'task-old')

    mocks.route.query.processInstanceId = 'process-new'
    mocks.route.query.taskId = 'task-new'
    await nextTick()

    const requestCountAfterRouteChange = mocks.getApprovalTaskDetail.mock.calls.length
    const latestRequestAfterRouteChange = mocks.getApprovalTaskDetail.mock.lastCall

    oldRequest.resolve(oldDetail)
    await flushPromises()

    expect(requestCountAfterRouteChange).toBe(2)
    expect(latestRequestAfterRouteChange).toEqual(['process-new', 'task-new'])
    expect(setupState.loading).toBe(true)
    expect(setupState.detail).toBeUndefined()
    expect(wrapper.text()).not.toContain('FY-OLD')

    newRequest.resolve(newDetail)
    await flushPromises()

    expect(setupState.loading).toBe(false)
    expect(wrapper.text()).toContain('FY-NEW')
    expect(wrapper.text()).not.toContain('FY-OLD')

    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await approveButton!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-NEW')
      })
    )
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({ id: 'task-new', reason: '\u540c\u610f' })
  })

  it.each(['cancel', 'close'])(
    'does not request approval when the confirmation is dismissed with %s',
    async (dismissal) => {
      mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

      const wrapper = mountApprovalDetail()
      await flushPromises()

      const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
      await approveButton!.trigger('click')
      await flushPromises()

      expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
      expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
      expect(mocks.showSuccessToast).not.toHaveBeenCalled()
      expect(mocks.router.replace).not.toHaveBeenCalled()
      expect(pageErrors).toEqual([])
    }
  )

  it('exposes a non-dismissal confirmation error without requesting approval', async () => {
    const confirmationError = new Error('\u786e\u8ba4\u6846\u670d\u52a1\u5f02\u5e38')
    mocks.showConfirmDialog.mockRejectedValueOnce(confirmationError)

    const wrapper = mountApprovalDetail()
    await flushPromises()
    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await approveButton!.trigger('click')
    await flushPromises()

    expect(pageErrors).toContain(confirmationError)
    expect(mocks.approveApprovalTask).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('requires a reject reason before opening the confirmation', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    const rejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    await rejectButton!.trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('\u9a73\u56de\u65f6\u8bf7\u586b\u5199\u610f\u89c1')
    expect(mocks.showConfirmDialog).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
  })

  it('confirms rejection with the application number and status consequence', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    await wrapper.find('textarea').setValue('\u7533\u8bf7\u5185\u5bb9\u9700\u8981\u4fee\u6539')
    const rejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    await rejectButton!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-2026-002')
      })
    )
    const message = String(mocks.showConfirmDialog.mock.calls[0][0].message)
    expect(message).toContain('\u5ba1\u6279\u6d41\u7a0b')
    expect(message).toContain('\u7533\u8bf7\u72b6\u6001')
    expect(mocks.rejectApprovalTask).toHaveBeenCalledWith({
      id: 'task-1',
      reason: '\u7533\u8bf7\u5185\u5bb9\u9700\u8981\u4fee\u6539'
    })
  })

  it('exposes the 500-character approval reason limit in the input', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    const reasonField = wrapper.find('textarea')
    expect(reasonField.attributes('maxlength')).toBe('500')
  })

  it('blocks an approval reason over 500 characters before confirmation', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    const reasonField = wrapper.find('textarea')
    await reasonField.setValue('\u7406'.repeat(501))
    const rejectButton = wrapper.findAll('button').find((button) => button.text() === '\u9a73\u56de')
    await rejectButton!.trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('\u5ba1\u6279\u610f\u89c1\u4e0d\u80fd\u8d85\u8fc7 500 \u4e2a\u5b57\u7b26')
    expect(mocks.showConfirmDialog).not.toHaveBeenCalled()
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
  })

  it('counts supplementary Unicode characters as one approval character', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()
    const reason = '\ud83d\ude00'.repeat(300)

    await wrapper.find('textarea').setValue(reason)
    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await approveButton!.trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).not.toHaveBeenCalledWith(
      '\u5ba1\u6279\u610f\u89c1\u4e0d\u80fd\u8d85\u8fc7 500 \u4e2a\u5b57\u7b26'
    )
    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.approveApprovalTask).toHaveBeenCalledWith({ id: 'task-1', reason })
  })

  it('keeps an approval API failure visible without reporting success', async () => {
    const approvalError = new Error('\u5ba1\u6279\u670d\u52a1\u4e0d\u53ef\u7528')
    mocks.approveApprovalTask.mockImplementationOnce(async () => {
      mocks.showFailToast(approvalError.message)
      throw approvalError
    })

    const wrapper = mountApprovalDetail()
    await flushPromises()

    const approveButton = wrapper.findAll('button').find((button) => button.text() === '\u901a\u8fc7')
    await approveButton!.trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('\u5ba1\u6279\u670d\u52a1\u4e0d\u53ef\u7528')
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
    expect(pageErrors).toContain(approvalError)
  })
})
