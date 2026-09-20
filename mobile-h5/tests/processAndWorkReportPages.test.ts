import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, expectTypeOf, it, vi } from 'vitest'
import Vant from 'vant'

import type { LongId, ProcessTask } from '@/api/mobileReport'
import type { getMyProcessTask } from '@/api/mobileReport'
import MyProcessPage from '@/views/MyProcessPage.vue'
import ProcessDetailPage from '@/views/ProcessDetailPage.vue'
import WorkReportFormPage from '@/views/WorkReportFormPage.vue'
import WorkReportListPage from '@/views/WorkReportListPage.vue'

const mocks = vi.hoisted(() => ({
  createMyWorkReport: vi.fn(),
  finishProcessTask: vi.fn(),
  getMyProcessTask: vi.fn(),
  getMyProcessTaskPage: vi.fn(),
  getMyWorkReportPage: vi.fn(),
  getAcceptanceEntryEligibility: vi.fn(),
  pauseProcessTask: vi.fn(),
  requestPost: vi.fn(),
  route: {
    query: {} as Record<string, string | number | undefined>
  },
  router: {
    back: vi.fn(),
    push: vi.fn(),
    replace: vi.fn()
  },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn(),
  startProcessTask: vi.fn(),
  uploadWorkReportPhoto: vi.fn()
}))

vi.mock('@/api/mobileReport', async () => {
  const actual = await vi.importActual<typeof import('@/api/mobileReport')>('@/api/mobileReport')
  return {
    ...actual,
    createMyWorkReport: mocks.createMyWorkReport,
    getMyProcessTask: mocks.getMyProcessTask,
    getMyProcessTaskPage: mocks.getMyProcessTaskPage,
    getMyWorkReportPage: mocks.getMyWorkReportPage,
    uploadWorkReportPhoto: mocks.uploadWorkReportPhoto
  }
})

vi.mock('@/api/mobileProcess', () => ({
  finishProcessTask: mocks.finishProcessTask,
  pauseProcessTask: mocks.pauseProcessTask,
  startProcessTask: mocks.startProcessTask
}))

vi.mock('@/api/mobileAcceptance', async () => {
  const actual = await vi.importActual<typeof import('@/api/mobileAcceptance')>('@/api/mobileAcceptance')
  return {
    ...actual,
    getAcceptanceEntryEligibility: mocks.getAcceptanceEntryEligibility
  }
})

vi.mock('@/utils/request', () => ({
  request: {
    post: mocks.requestPost
  }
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
  props: ['disabled', 'loading', 'nativeType'],
  template: '<button :type="nativeType || \'button\'" :disabled="loading || disabled" @click="$emit(\'click\', $event)"><slot /></button>'
}

const fieldStub = {
  props: ['label', 'modelValue', 'type'],
  emits: ['update:modelValue'],
  methods: {
    emitValue(this: any, event: Event) {
      const value = (event.target as HTMLInputElement | HTMLTextAreaElement).value
      this.$emit('update:modelValue', this.type === 'number' ? Number(value) : value)
    }
  },
  template: `
    <label>
      <span>{{ label }}</span>
      <textarea
        v-if="type === 'textarea'"
        :aria-label="label"
        :value="modelValue"
        @input="emitValue"
      />
      <input
        v-else
        :aria-label="label"
        :type="type || 'text'"
        :value="modelValue"
        @input="emitValue"
      />
    </label>
  `
}

const listStubs = {
  BottomTabs: { template: '<footer />' },
  VanButton: buttonStub,
  VanList: {
    emits: ['load'],
    mounted(this: any) {
      this.$emit('load')
    },
    template: '<div><slot /></div>'
  },
  VanNavBar: { template: '<nav><slot /></nav>' },
  VanProgress: {
    props: ['percentage'],
    template: '<div class="progress">{{ percentage }}%</div>'
  },
  VanPullRefresh: { template: '<div><slot /></div>' },
  VanTag: { template: '<span><slot /></span>' }
}

const realVantListStubs = {
  BottomTabs: { template: '<footer />' },
  VanList: {
    emits: ['load'],
    mounted(this: any) {
      this.$emit('load')
    },
    template: '<div><slot /></div>'
  },
  VanNavBar: { template: '<nav><slot /></nav>' },
  VanProgress: {
    props: ['percentage'],
    template: '<div class="progress">{{ percentage }}%</div>'
  },
  VanPullRefresh: { template: '<div><slot /></div>' },
  VanTag: { template: '<span><slot /></span>' }
}

const makeProcessTask = (status: string) => ({
  id: 66,
  projectId: 10,
  processCode: 'GX-001',
  processName: '拆检',
  projectCode: 'XM-001',
  projectName: '空压机检修',
  status,
  ownerDeptId: 50,
  ownerUserId: 501,
  progressPercent: 25,
  weightPercent: 20,
  planStartDate: '2026-07-06',
  planFinishDate: '2026-07-08',
  startTime: '2026-07-06T08:30:00',
  finishTime: undefined,
  remark: '现场拆检中'
})

const mountProcessDetail = async (status: string) => {
  mocks.route.query = { id: '66' }
  mocks.getMyProcessTask.mockResolvedValue(makeProcessTask(status))
  const wrapper = mount(ProcessDetailPage, {
    global: {
      stubs: {
        VanButton: buttonStub,
        VanCircle: { template: '<div><slot /></div>' },
        VanEmpty: { template: '<div />' },
        VanLoading: { template: '<div><slot /></div>' },
        VanNavBar: { template: '<nav />' },
        VanTag: { template: '<span><slot /></span>' }
      }
    }
  })
  await flushPromises()
  return wrapper
}

describe('process and work report pages', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route.query = {}
    mocks.finishProcessTask.mockResolvedValue(true)
    mocks.pauseProcessTask.mockResolvedValue(true)
    mocks.requestPost.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(true)
    mocks.startProcessTask.mockResolvedValue(true)
    mocks.getAcceptanceEntryEligibility.mockResolvedValue(false)
  })

  afterEach(() => {
    window.localStorage.removeItem('project_mobile_permissions')
  })

  it('uses exact start and pause endpoints without sending operator identity', async () => {
    const actual = await vi.importActual<typeof import('@/api/mobileProcess')>('@/api/mobileProcess')

    await actual.startProcessTask(66)
    await actual.pauseProcessTask(66)

    expect(mocks.requestPost).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/process-task/start',
      params: { id: 66 }
    })
    expect(mocks.requestPost).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/process-task/pause',
      params: { id: 66 }
    })
    expect(JSON.stringify(mocks.requestPost.mock.calls)).not.toMatch(/operator|userId/i)
  })

  it.each([
    ['pending', ['开始工序'], ['新增报工', '恢复工序', '暂停工序', '完成工序']],
    ['paused', ['恢复工序'], ['新增报工', '开始工序', '暂停工序', '完成工序']],
    ['in_progress', ['新增报工', '暂停工序', '完成工序'], ['开始工序', '恢复工序']],
    ['finished', [], ['新增报工', '开始工序', '恢复工序', '暂停工序', '完成工序']]
  ])('shows only valid process actions for %s', async (status, visibleActions, hiddenActions) => {
    const wrapper = await mountProcessDetail(status)

    for (const action of visibleActions) expect(wrapper.text()).toContain(action)
    for (const action of hiddenActions) expect(wrapper.text()).not.toContain(action)
    wrapper.unmount()
  })

  it('starts a pending process after naming the process and consequence, then refreshes', async () => {
    const wrapper = await mountProcessDetail('pending')
    mocks.getMyProcessTask.mockResolvedValueOnce(makeProcessTask('in_progress'))

    await wrapper.findAll('button').find((button) => button.text() === '开始工序')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认开始工序',
      message: expect.stringMatching(/拆检.*进行中/)
    }))
    expect(mocks.startProcessTask).toHaveBeenCalledWith(66)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('工序已开始')
    expect(mocks.getMyProcessTask).toHaveBeenCalledTimes(2)
    wrapper.unmount()
  })

  it('resumes a paused process through the start endpoint and refreshes', async () => {
    const wrapper = await mountProcessDetail('paused')
    mocks.getMyProcessTask.mockResolvedValueOnce(makeProcessTask('in_progress'))

    await wrapper.findAll('button').find((button) => button.text() === '恢复工序')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认恢复工序',
      message: expect.stringMatching(/拆检.*继续报工/)
    }))
    expect(mocks.startProcessTask).toHaveBeenCalledWith(66)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('工序已恢复')
    expect(mocks.getMyProcessTask).toHaveBeenCalledTimes(2)
    wrapper.unmount()
  })

  it('pauses an in-progress process after explaining the consequence and refreshes', async () => {
    const wrapper = await mountProcessDetail('in_progress')
    mocks.getMyProcessTask.mockResolvedValueOnce(makeProcessTask('paused'))

    await wrapper.findAll('button').find((button) => button.text() === '暂停工序')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认暂停工序',
      message: expect.stringMatching(/拆检.*恢复后/)
    }))
    expect(mocks.pauseProcessTask).toHaveBeenCalledWith(66)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('工序已暂停')
    expect(mocks.getMyProcessTask).toHaveBeenCalledTimes(2)
    wrapper.unmount()
  })

  it('does not start a process when confirmation is cancelled', async () => {
    const wrapper = await mountProcessDetail('pending')
    mocks.showConfirmDialog.mockRejectedValueOnce('cancel')

    await wrapper.findAll('button').find((button) => button.text() === '开始工序')!.trigger('click')
    await flushPromises()

    expect(mocks.startProcessTask).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.getMyProcessTask).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('propagates a pause failure without success or local refresh and restores loading', async () => {
    const wrapper = await mountProcessDetail('in_progress')
    const failure = new Error('pause failed')
    mocks.pauseProcessTask.mockRejectedValueOnce(failure)
    const state = (wrapper.vm as any).$?.setupState as {
      actionLoading: boolean
      pauseTask: () => Promise<void>
    }

    await expect(state.pauseTask()).rejects.toBe(failure)

    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.getMyProcessTask).toHaveBeenCalledTimes(1)
    expect(state.actionLoading).toBe(false)
    wrapper.unmount()
  })

  it('guards a process action while its confirmation is pending', async () => {
    const wrapper = await mountProcessDetail('in_progress')
    mocks.getMyProcessTask.mockResolvedValueOnce(makeProcessTask('paused'))
    let resolveConfirmation!: () => void
    const confirmation = new Promise<void>((resolve) => {
      resolveConfirmation = resolve
    })
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation)
    const state = (wrapper.vm as any).$?.setupState as {
      actionLoading: boolean
      pauseTask: () => Promise<void>
    }

    const first = state.pauseTask()
    const second = state.pauseTask()
    await wrapper.vm.$nextTick()

    expect(state.actionLoading).toBe(true)
    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.pauseProcessTask).not.toHaveBeenCalled()

    const reportButton = wrapper.findAll('button').find((button) => button.text() === '新增报工')!
    const reportListButton = wrapper.findAll('button').find((button) => button.text() === '报工记录')!
    expect(reportButton.attributes('disabled')).toBeDefined()
    expect(reportListButton.attributes('disabled')).toBeDefined()
    await reportButton.trigger('click')
    await reportListButton.trigger('click')
    expect(mocks.router.push).not.toHaveBeenCalled()

    resolveConfirmation()
    await Promise.all([first, second])

    expect(mocks.pauseProcessTask).toHaveBeenCalledTimes(1)
    expect(state.actionLoading).toBe(false)
    wrapper.unmount()
  })

  it('keeps the advanced local status and exposes a persistent retry when refresh fails after mutation', async () => {
    const wrapper = await mountProcessDetail('pending')
    mocks.getMyProcessTask.mockRejectedValueOnce(new Error('refresh failed'))

    await wrapper.findAll('button').find((button) => button.text() === '开始工序')!.trigger('click')
    await flushPromises()

    expect(mocks.startProcessTask).toHaveBeenCalledWith(66)
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('工序详情加载失败，请重试')
    expect(wrapper.text()).not.toContain('开始工序')
    expect(wrapper.find('[data-testid="process-detail-retry"]').exists()).toBe(true)
    const state = (wrapper.vm as any).$?.setupState as {
      actionLoading: boolean
      task?: { status?: string }
    }
    expect(state.task?.status).toBe('in_progress')
    expect(state.actionLoading).toBe(false)

    mocks.getMyProcessTask.mockResolvedValueOnce(makeProcessTask('in_progress'))
    await wrapper.get('[data-testid="process-detail-retry"]').trigger('click')
    await flushPromises()

    expect(wrapper.text()).not.toContain('工序详情加载失败，请重试')
    expect(wrapper.text()).toContain('暂停工序')
    expect(wrapper.text()).toContain('完成工序')
    wrapper.unmount()
  })

  it('loads assigned process tasks and routes detail/report actions', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({
      list: [
        {
          id: 66,
          projectId: 10,
          processCode: 'GX-001',
          processName: '拆检',
          projectName: '空压机检修',
          status: 'in_progress',
          progressPercent: 45,
          planFinishDate: '2026-07-08'
        }
      ],
      total: 1
    })

    const wrapper = mount(MyProcessPage, {
      global: {
        stubs: listStubs
      }
    })
    await flushPromises()

    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'unfinished'
    })
    expect(wrapper.text()).toContain('拆检')
    expect(wrapper.text()).toContain('空压机检修')
    expect(wrapper.text()).toContain('进行中')

    await wrapper.find('article').trigger('click')
    expect(mocks.router.push).toHaveBeenCalledWith({ path: '/processes/detail', query: { id: 66 } })

    const buttons = wrapper.findAll('button')
    await buttons.find((button) => button.text() === '新增报工')!.trigger('click')
    await buttons.find((button) => button.text() === '报工记录')!.trigger('click')

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-report/create',
      query: {
        processTaskId: 66,
        processName: '拆检',
        projectName: '空压机检修',
        progressPercent: 45
      }
    })
    expect(mocks.router.push).toHaveBeenCalledWith({ path: '/work-reports', query: { processTaskId: 66 } })
  })

  it('offers a new work report only while the process is in progress', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({
      list: [
        { id: 65, projectId: 10, processName: '待开工工序', status: 'pending' },
        { id: 66, projectId: 10, processName: '拆检', status: 'in_progress' },
        { id: 67, projectId: 10, processName: '暂停工序', status: 'paused' },
        { id: 68, projectId: 10, processName: '待交接工序', status: 'pending_review' },
        { id: 69, projectId: 10, processName: '喷涂', status: 'finished' }
      ],
      total: 5
    })

    const wrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    const cards = wrapper.findAll('.process-card')
    expect(cards).toHaveLength(5)
    expect(cards[1].text()).toContain('拆检')
    expect(cards[1].text()).toContain('新增报工')
    for (const index of [0, 2, 3, 4]) {
      expect(cards[index].text()).toContain('报工记录')
      expect(cards[index].text()).not.toContain('新增报工')
    }
  })

  it('defaults to unfinished tasks and reloads server pagination when the category changes', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    expect(wrapper.get('[data-testid="process-category-unfinished"]').attributes('aria-pressed')).toBe('true')
    expect(mocks.getMyProcessTaskPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'unfinished'
    })

    await wrapper.get('[data-testid="process-category-pending"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'pending'
    })

    await wrapper.get('[data-testid="process-category-finished"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'finished'
    })
  })

  it('filters process tasks with supported fields and resets without adding a sort parameter', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    await wrapper.get('[data-testid="process-filter-projectId"]').setValue('0009007199254740993')
    await wrapper.get('[data-testid="process-filter-processCode"]').setValue('GX-001')
    await wrapper.get('[data-testid="process-filter-processName"]').setValue('拆检')
    await wrapper.get('[data-testid="process-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getMyProcessTaskPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'unfinished',
      projectId: '9007199254740993',
      processCode: 'GX-001',
      processName: '拆检'
    })
    expect(mocks.getMyProcessTaskPage.mock.calls.at(-1)?.[0]).not.toHaveProperty('orderBy')

    await wrapper.get('[data-testid="process-reset"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      category: 'unfinished'
    })
  })

  it('rejects an invalid process project ID before requesting and keeps pagination server-driven', async () => {
    mocks.getMyProcessTaskPage
      .mockResolvedValueOnce({
        list: [{ id: 66, projectId: 10, processName: '拆检', status: 'in_progress' }],
        total: 2
      })
      .mockResolvedValueOnce({
        list: [{ id: 67, projectId: 10, processName: '喷涂', status: 'pending' }],
        total: 2
      })
    const wrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    const setup = (wrapper.vm as any).$?.setupState as { loadList: () => Promise<void> }
    await setup.loadList()
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenNthCalledWith(2, {
      pageNo: 2,
      pageSize: 10,
      category: 'unfinished'
    })
    expect(wrapper.text()).toContain('喷涂')

    const callsBeforeInvalid = mocks.getMyProcessTaskPage.mock.calls.length
    await wrapper.get('[data-testid="process-filter-projectId"]').setValue('20.5')
    await wrapper.get('[data-testid="process-search"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyProcessTaskPage).toHaveBeenCalledTimes(callsBeforeInvalid)
    expect(mocks.showFailToast).toHaveBeenCalledWith('项目 ID 无效')
  })

  it('gives each process action a unique accessible name and preserves the second task target', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({
      list: [
        {
          id: 66,
          projectId: 10,
          processCode: 'GX-001',
          processName: '拆检',
          projectName: '空压机检修',
          status: 'in_progress',
          progressPercent: 45,
          planFinishDate: '2026-07-08'
        },
        {
          id: 67,
          projectId: 10,
          processCode: 'GX-002',
          processName: '喷涂',
          projectName: '空压机检修',
          status: 'in_progress',
          progressPercent: 20,
          planFinishDate: '2026-07-09'
        }
      ],
      total: 2
    })

    const wrapper = mount(MyProcessPage, {
      global: {
        plugins: [Vant],
        stubs: realVantListStubs
      }
    })
    await flushPromises()

    const actionButtons = () => wrapper.findAll('button').filter((button) =>
      ['新增报工', '报工记录'].includes(button.text())
    )
    expect(actionButtons().map((button) => button.attributes('aria-label'))).toEqual([
      '新增报工（工序66：拆检）',
      '查看报工记录（工序66：拆检）',
      '新增报工（工序67：喷涂）',
      '查看报工记录（工序67：喷涂）'
    ])
    expect(actionButtons().map((button) => button.text())).toEqual([
      '新增报工',
      '报工记录',
      '新增报工',
      '报工记录'
    ])

    await actionButtons()[2].trigger('click')
    await actionButtons()[3].trigger('click')

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-report/create',
      query: {
        processTaskId: 67,
        processName: '喷涂',
        projectName: '空压机检修',
        progressPercent: 20
      }
    })
    expect(mocks.router.push).toHaveBeenCalledWith({ path: '/work-reports', query: { processTaskId: 67 } })
  })

  it('keeps acceptance application out of the process detail actions', async () => {
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:acceptance-record:create',
      'project:acceptance-application:create',
      'project:acceptance-application:query'
    ]))
    mocks.route.query = { id: '9007199254740993' }
    mocks.getMyProcessTask.mockResolvedValue({
      ...makeProcessTask('finished'),
      id: '9007199254740993',
      projectId: '2087123349853548553'
    })
    const wrapper = mount(ProcessDetailPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanCircle: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(mocks.getAcceptanceEntryEligibility).not.toHaveBeenCalled()
    expect(wrapper.find('button[aria-label="申请验收"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it.each([
    ['number', 1722501000000],
    ['Date', new Date('2026-07-06T08:30:00.000Z')],
    ['null', null],
    ['string', '2026-07-06T08:30:00']
  ])('keeps the process detail renderable without an acceptance entry for %s timeline values', async (_label, timelineValue) => {
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:acceptance-record:create',
      'project:acceptance-application:create',
      'project:acceptance-application:query'
    ]))
    mocks.route.query = { id: '66' }
    mocks.getMyProcessTask.mockResolvedValue({
      ...makeProcessTask('finished'),
      startTime: timelineValue,
      finishTime: timelineValue
    } as unknown as ProcessTask)
    const wrapper = mount(ProcessDetailPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanCircle: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('处理当前工序')
    expect(wrapper.find('button[aria-label="申请验收"]').exists()).toBe(false)
  })

  it('explains that a handover waiting for review has no final completion time yet', async () => {
    const wrapper = await mountProcessDetail('pending_review')

    const completion = wrapper.findAll('.timeline-list > div')
      .find((item) => item.find('dt').text() === '完成时间')
    expect(completion?.find('dd').text()).toBe('待下道工序审核后记录')
    expect(completion?.text()).not.toContain('未记录')
    wrapper.unmount()
  })

  it('does not query acceptance eligibility from process detail', async () => {
    const wrapper = await mountProcessDetail('finished')

    expect(mocks.getAcceptanceEntryEligibility).not.toHaveBeenCalled()
    expect(wrapper.find('button[aria-label="申请验收"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('keeps process and work report queries free of orderBy while preserving query behavior', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({ list: [], total: 0 })
    const processWrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
    const reportWrapper = mount(WorkReportListPage, { global: { stubs: listStubs } })
    await flushPromises()
    expect(mocks.getMyProcessTaskPage.mock.calls[0][0]).not.toHaveProperty('orderBy')
    expect(mocks.getMyWorkReportPage.mock.calls[0][0]).not.toHaveProperty('orderBy')
  })

  it('keeps high process IDs exact for detail, report creation, and report list routes', async () => {
    mocks.getMyProcessTaskPage.mockResolvedValue({
      list: [{
        id: '9007199254740993',
        projectId: '2087123349853548553',
        processName: '拆检',
        status: 'in_progress',
        progressPercent: 45
      }],
      total: 1
    })
    const wrapper = mount(MyProcessPage, { global: { stubs: listStubs } })
    await flushPromises()

    await wrapper.find('article').trigger('click')
    const actionButtons = wrapper.find('article').findAll('button')
    await actionButtons[0].trigger('click')
    await actionButtons[1].trigger('click')

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/processes/detail',
      query: { id: '9007199254740993' }
    })
    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-report/create',
      query: {
        processTaskId: '9007199254740993',
        processName: '拆检',
        projectName: '',
        progressPercent: 45
      }
    })
    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-reports',
      query: { processTaskId: '9007199254740993' }
    })
  })

  it('keeps process task Long fields and detail API parameter typed as LongId', () => {
    expectTypeOf<ProcessTask['id']>().toEqualTypeOf<LongId>()
    expectTypeOf<ProcessTask['projectId']>().toEqualTypeOf<LongId>()
    expectTypeOf<ProcessTask['templateId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<ProcessTask['templateItemId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<ProcessTask['ownerDeptId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<ProcessTask['ownerUserId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<typeof getMyProcessTask>().parameter(0).toEqualTypeOf<LongId>()
  })

  it('passes a high process ID from the detail route without numeric conversion', async () => {
    mocks.route.query = { id: '9007199254740993' }
    mocks.getMyProcessTask.mockResolvedValue({
      ...makeProcessTask('in_progress'),
      id: '9007199254740993'
    })

    mount(ProcessDetailPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanCircle: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(mocks.getMyProcessTask).toHaveBeenCalledWith('9007199254740993')
  })

  it('loads process detail and keeps report routes tied to the selected task', async () => {
    mocks.route.query = { id: '66' }
    mocks.getMyProcessTask.mockResolvedValue({
      id: 66,
      projectId: 10,
      processCode: 'GX-001',
      processName: '拆检',
      projectName: '空压机检修',
      status: 'in_progress',
      ownerUserId: 501,
      progressPercent: 100,
      weightPercent: 20,
      planFinishDate: '2026-07-08',
      startTime: '2026-07-06T08:30:00',
      remark: '现场拆检中'
    })

    const wrapper = mount(ProcessDetailPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanCircle: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(mocks.getMyProcessTask).toHaveBeenCalledWith('66')
    expect(wrapper.text()).toContain('拆检')
    expect(wrapper.text()).toContain('进行中')
    expect(wrapper.text()).toContain('GX-001')
    expect(wrapper.text()).toContain('100%')
    expect(wrapper.text()).toContain('2026-07-06 08:30')
    expect(wrapper.text()).toContain('现场拆检中')

    const buttons = wrapper.findAll('button')
    await buttons.find((button) => button.text() === '新增报工')!.trigger('click')
    await buttons.find((button) => button.text() === '报工记录')!.trigger('click')
    await buttons.find((button) => button.text() === '完成工序')!.trigger('click')
    await flushPromises()

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-report/create',
      query: {
        processTaskId: 66,
        processName: '拆检',
        projectName: '空压机检修',
        progressPercent: 100
      }
    })
    expect(mocks.router.push).toHaveBeenCalledWith({ path: '/work-reports', query: { processTaskId: 66 } })
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringContaining('下一工序审核')
    }))
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringContaining('最后一道工序将进入最终验收')
    }))
    expect(mocks.finishProcessTask).toHaveBeenCalledWith({ id: 66, attachmentUrls: [], remark: '' })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('工序已完成')
  })

  it('does not allow finishing before progress reaches one hundred percent', async () => {
    const wrapper = await mountProcessDetail('in_progress')

    const finishButton = wrapper.findAll('button').find((button) => button.text() === '完成工序')!
    expect(finishButton.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('完成进度达到100%后可完成工序')

    await finishButton.trigger('click')
    await flushPromises()
    expect(mocks.finishProcessTask).not.toHaveBeenCalled()
  })

  it('does not finish a process task when confirmation is cancelled', async () => {
    mocks.route.query = { id: '66' }
    mocks.getMyProcessTask.mockResolvedValue({
      id: 66,
      projectId: 10,
      processCode: 'GX-001',
      processName: '拆检',
      projectName: '空压机检修',
      status: 'in_progress',
      progressPercent: 25
    })
    mocks.showConfirmDialog.mockRejectedValueOnce('cancel')
    const wrapper = mount(ProcessDetailPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanCircle: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '完成工序')!.trigger('click')
    await flushPromises()

    expect(mocks.finishProcessTask).not.toHaveBeenCalled()
  })

  it('submits a work report with validated form payload', async () => {
    mocks.route.query = {
      processTaskId: '66',
      processName: '拆检',
      projectName: '空压机检修',
      progressPercent: '45'
    }
    mocks.createMyWorkReport.mockResolvedValue(1001)
    mocks.router.replace.mockResolvedValue(undefined)

    const wrapper = mount(WorkReportFormPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanField: fieldStub,
          VanForm: {
            emits: ['submit'],
            template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
          },
          VanNavBar: { template: '<nav />' },
          VanSlider: { template: '<div />' },
          VanUploader: { template: '<div />' }
        }
      }
    })

    expect(wrapper.text()).toContain('拆检')
    expect(wrapper.text()).toContain('空压机检修')

    await wrapper.find('input[aria-label="工时"]').setValue('5')
    await wrapper.find('input[aria-label="进度"]').setValue('80')
    await wrapper.find('textarea[aria-label="工作内容"]').setValue('拆检完成')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMyWorkReport).toHaveBeenCalledWith({
      processTaskId: '66',
      reportDate: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      workHours: 5,
      progressPercent: 80,
      reportContent: '拆检完成',
      problemDesc: '',
      nextPlan: '',
      attachmentUrls: []
    })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('报工已提交')
    expect(mocks.router.replace).toHaveBeenCalledWith('/work-reports')
  })

  it('blocks work report submit when no process task is selected', async () => {
    const wrapper = mount(WorkReportFormPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanField: fieldStub,
          VanForm: {
            emits: ['submit'],
            template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
          },
          VanNavBar: { template: '<nav />' },
          VanSlider: { template: '<div />' },
          VanUploader: { template: '<div />' }
        }
      }
    })

    await wrapper.find('input[aria-label="工时"]').setValue('5')
    await wrapper.find('input[aria-label="进度"]').setValue('80')
    await wrapper.find('textarea[aria-label="工作内容"]').setValue('拆检完成')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('请选择工序')
    expect(mocks.createMyWorkReport).not.toHaveBeenCalled()
  })

  it('filters work report list and gives each attachment a report-specific accessible name', async () => {
    mocks.route.query = { processTaskId: '66' }
    mocks.getMyWorkReportPage.mockResolvedValue({
      records: [
        {
          id: 90,
          projectId: 10,
          processTaskId: 66,
          reportDate: '2026-07-06',
          workHours: 5,
          progressPercent: 80,
          reportContent: '拆检完成',
          attachmentUrls: ['https://files.example/site-1.jpg', 'https://files.example/site-2.jpg']
        },
        {
          id: 91,
          projectId: 10,
          processTaskId: 66,
          reportDate: '2026-07-06',
          workHours: 3,
          progressPercent: 100,
          reportContent: '复核完成',
          attachmentUrls: ['https://files.example/site-3.jpg']
        }
      ],
      total: 2
    })

    const wrapper = mount(WorkReportListPage, {
      global: {
        stubs: listStubs
      }
    })
    await flushPromises()

    expect(mocks.getMyWorkReportPage).toHaveBeenCalledWith({
      pageNo: 1,
      pageSize: 10,
      processTaskId: '66'
    })
    expect(wrapper.text()).toContain('2026-07-06')
    expect(wrapper.text()).toContain('工时：5 小时')
    expect(wrapper.text()).toContain('拆检完成')
    expect(wrapper.text()).toContain('复核完成')

    const images = wrapper.findAll('img')
    expect(images.map((image) => image.attributes('alt'))).toEqual([
      '报工记录90 2026-07-06 现场照片1',
      '报工记录90 2026-07-06 现场照片2',
      '报工记录91 2026-07-06 现场照片1'
    ])
    expect(new Set(images.map((image) => image.attributes('alt'))).size).toBe(3)
    expect(images.map((image) => image.attributes('src'))).toEqual([
      'https://files.example/site-1.jpg',
      'https://files.example/site-2.jpg',
      'https://files.example/site-3.jpg'
    ])
  })

  it('filters work reports with supported fields and resets to the first server page', async () => {
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(WorkReportListPage, { global: { stubs: listStubs } })
    await flushPromises()

    await wrapper.get('[data-testid="work-report-filter-projectId"]').setValue('0009007199254740993')
    await wrapper.get('[data-testid="work-report-filter-processTaskId"]').setValue('0002087123349853548553')
    await wrapper.get('[data-testid="work-report-filter-reportDeptId"]').setValue('000501')
    await wrapper.get('[data-testid="work-report-filter-reportDateBegin"]').setValue('2026-08-01')
    await wrapper.get('[data-testid="work-report-filter-reportDateEnd"]').setValue('2026-08-21')
    await wrapper.get('[data-testid="work-report-filter-status"]').setValue('normal')
    await wrapper.get('[data-testid="work-report-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getMyWorkReportPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      projectId: '9007199254740993',
      processTaskId: '2087123349853548553',
      reportDeptId: '501',
      reportDateBegin: '2026-08-01',
      reportDateEnd: '2026-08-21',
      status: 'normal'
    })
    expect(mocks.getMyWorkReportPage.mock.calls.at(-1)?.[0]).not.toHaveProperty('orderBy')

    await wrapper.get('[data-testid="work-report-reset"]').trigger('click')
    await flushPromises()
    expect(mocks.getMyWorkReportPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10 })
  })

  it('rejects an invalid work report Long filter without requesting', async () => {
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(WorkReportListPage, { global: { stubs: listStubs } })
    await flushPromises()

    const callsBeforeInvalid = mocks.getMyWorkReportPage.mock.calls.length
    await wrapper.get('[data-testid="work-report-filter-reportDeptId"]').setValue('1e3')
    await wrapper.get('[data-testid="work-report-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getMyWorkReportPage).toHaveBeenCalledTimes(callsBeforeInvalid)
    expect(mocks.showFailToast).toHaveBeenCalledWith('报工部门 ID 无效')
  })

  it('shows a permission-gated create entry and preserves a high processTaskId', async () => {
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:work-report:create'
    ]))
    mocks.route.query = { processTaskId: '0009007199254740993' }
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })

    const wrapper = mount(WorkReportListPage, {
      global: {
        stubs: listStubs
      }
    })
    await flushPromises()

    expect(mocks.getMyWorkReportPage).toHaveBeenCalledWith({
      pageNo: 1,
      pageSize: 10,
      processTaskId: '9007199254740993'
    })
    const createButton = wrapper.get('button[aria-label="新增报工"]')
    await createButton.trigger('click')
    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/work-report/create',
      query: { processTaskId: '9007199254740993' }
    })
    wrapper.unmount()
  })

  it('routes to process selection when the report list has no task context', async () => {
    window.localStorage.setItem('project_mobile_permissions', JSON.stringify([
      'project:work-report:create'
    ]))
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(WorkReportListPage, {
      global: {
        stubs: listStubs
      }
    })
    await flushPromises()

    await wrapper.get('button[aria-label="新增报工"]').trigger('click')
    expect(mocks.router.push).toHaveBeenCalledWith('/processes')
    wrapper.unmount()
  })

  it('hides the report create entry without create permission', async () => {
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(WorkReportListPage, {
      global: {
        stubs: listStubs
      }
    })
    await flushPromises()

    expect(wrapper.find('button[aria-label="新增报工"]').exists()).toBe(false)
    expect(mocks.router.push).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('fails loudly and makes no report-list request for an invalid task id', async () => {
    for (const invalidId of ['0', '-1', '20.5', '1e3', '9223372036854775808']) {
      mocks.getMyWorkReportPage.mockClear()
      mocks.showFailToast.mockClear()
      mocks.route.query = { processTaskId: invalidId }
      const wrapper = mount(WorkReportListPage, {
        global: {
          stubs: listStubs
        }
      })
      await flushPromises()

      expect(mocks.getMyWorkReportPage).not.toHaveBeenCalled()
      expect(mocks.showFailToast).toHaveBeenCalledWith('工序标识无效')
      wrapper.unmount()
    }
  })

  it('submits the high processTaskId as an exact string and rejects invalid ids', async () => {
    mocks.route.query = {
      processTaskId: '9007199254740993',
      processName: '拆检',
      projectName: '空压机检修',
      progressPercent: '45'
    }
    mocks.createMyWorkReport.mockResolvedValue(1001)
    const wrapper = mount(WorkReportFormPage, {
      global: {
        stubs: {
          VanButton: buttonStub,
          VanField: fieldStub,
          VanForm: {
            emits: ['submit'],
            template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
          },
          VanNavBar: { template: '<nav />' },
          VanSlider: { template: '<div />' },
          VanUploader: { template: '<div />' }
        }
      }
    })
    await wrapper.find('input[aria-label="工时"]').setValue('5')
    await wrapper.find('input[aria-label="进度"]').setValue('80')
    await wrapper.find('textarea[aria-label="工作内容"]').setValue('拆检完成')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMyWorkReport).toHaveBeenCalledWith(expect.objectContaining({
      processTaskId: '9007199254740993'
    }))
    wrapper.unmount()

    for (const invalidId of ['0', '-1', '20.5', '1e3', '9223372036854775808']) {
      mocks.createMyWorkReport.mockClear()
      mocks.showFailToast.mockClear()
      mocks.route.query = { processTaskId: invalidId }
      const invalidWrapper = mount(WorkReportFormPage, {
        global: {
          stubs: {
            VanButton: buttonStub,
            VanField: fieldStub,
            VanForm: {
              emits: ['submit'],
              template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
            },
            VanNavBar: { template: '<nav />' },
            VanSlider: { template: '<div />' },
            VanUploader: { template: '<div />' }
          }
        }
      })
      await invalidWrapper.find('form').trigger('submit')
      await flushPromises()
      expect(mocks.createMyWorkReport).not.toHaveBeenCalled()
      expect(mocks.showFailToast).toHaveBeenCalledWith('工序标识无效')
      invalidWrapper.unmount()
    }
  })
})
