import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'

import ApprovalTaskListPage from '@/views/ApprovalTaskListPage.vue'

const mocks = vi.hoisted(() => ({
  getApprovalDonePage: vi.fn(),
  getApprovalTodoPage: vi.fn(),
  push: vi.fn()
}))

vi.mock('@/api/mobileApply', () => ({
  getApprovalDonePage: mocks.getApprovalDonePage,
  getApprovalTodoPage: mocks.getApprovalTodoPage
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: mocks.push
  })
}))

type Deferred<T> = {
  promise: Promise<T>
  resolve: (value: T) => void
  reject: (reason?: unknown) => void
}

const deferred = <T>(): Deferred<T> => {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

const approvalListStub = {
  emits: ['load'],
  mounted(this: { $emit: (event: string) => void }) {
    this.$emit('load')
  },
  template: '<div><slot /></div>'
}

const approvalPullRefreshStub = {
  props: ['modelValue'],
  emits: ['update:modelValue', 'refresh'],
  template: '<div><button data-testid="trigger-refresh" @click="$emit(\'update:modelValue\', true); $emit(\'refresh\')">刷新</button><slot /></div>'
}

const approvalTabsStub = {
  props: ['active'],
  emits: ['update:active', 'change'],
  template: '<div><button data-testid="switch-done" @click="$emit(\'update:active\', \'done\'); $emit(\'change\', \'done\')">已办</button><slot /></div>'
}

const approvalPageStubs = {
  BottomTabs: { template: '<footer />' },
  VanList: approvalListStub,
  VanNavBar: { template: '<nav />' },
  VanPullRefresh: approvalPullRefreshStub,
  VanTab: { template: '<div><slot /></div>' },
  VanTabs: approvalTabsStub,
  VanTag: { template: '<span><slot /></span>' }
}

describe('ApprovalTaskListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.getApprovalDonePage.mockResolvedValue({ list: [], total: 0 })
    mocks.getApprovalTodoPage.mockResolvedValue({
      records: [
        {
          taskId: 'task-99',
          taskName: '主管审批',
          processInstanceId: 'process-99',
          applicationType: 'material_requisition',
          applicationId: 88,
          applicationNo: 'LL-2026-009',
          projectId: 20,
          approvalStatus: 'processing'
        }
      ],
      total: 1
    })
  })

  it('gives each approval detail action a record-specific accessible name', async () => {
    mocks.getApprovalTodoPage.mockResolvedValue({
      records: [
        {
          taskId: 'task-99',
          taskName: '主管审批',
          processInstanceId: 'process-99',
          applicationType: 'material_requisition',
          applicationId: 88,
          applicationNo: 'LL-2026-009',
          projectId: 20,
          approvalStatus: 'processing'
        },
        {
          taskId: 'task-100',
          taskName: '财务审批',
          processInstanceId: 'process-100',
          applicationType: 'cost_apply',
          applicationId: 89,
          projectId: 21,
          approvalStatus: 'processing'
        }
      ],
      total: 2
    })

    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const applicationButton = wrapper.get('[aria-label="查看LL-2026-009详情"]')
    const taskNameButton = wrapper.get('[aria-label="查看财务审批详情"]')
    expect(applicationButton.text().trim()).toBe('查看详情')
    expect(taskNameButton.text().trim()).toBe('查看详情')
    expect(applicationButton.classes()).toContain('primary-action')

    await applicationButton.trigger('click')
    await taskNameButton.trigger('click')

    expect(mocks.push).toHaveBeenNthCalledWith(1, {
      path: '/approval/detail',
      query: {
        processInstanceId: 'process-99',
        taskId: 'task-99',
        mode: 'todo'
      }
    })
    expect(mocks.push).toHaveBeenNthCalledWith(2, {
      path: '/approval/detail',
      query: {
        processInstanceId: 'process-100',
        taskId: 'task-100',
        mode: 'todo'
      }
    })
  })

  it('renders a structured approval workspace with visible task status context', async () => {
    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="approval-overview"]').text()).toContain('Approval desk')
    expect(wrapper.get('[data-testid="approval-tab-summary"]').text()).toContain('待处理')
    expect(wrapper.get('[data-testid="approval-task-card"]').get('[data-testid="approval-card-status"]').text()).toContain('审批中')
    expect(wrapper.get('[data-testid="approval-card-type"]').text()).toContain('领料申请')
  })

  it('shows distinct labels for pending and withdrawn approval states', async () => {
    mocks.getApprovalTodoPage.mockResolvedValue({
      records: [
        {
          taskId: 'task-pending',
          taskName: '待处理节点',
          processInstanceId: 'process-pending',
          applicationType: 'cost_apply',
          applicationId: 90,
          applicationNo: 'FY-PENDING',
          projectId: 20,
          approvalStatus: 'pending'
        },
        {
          taskId: 'task-approved',
          taskName: '已通过节点',
          processInstanceId: 'process-approved',
          applicationType: 'cost_apply',
          applicationId: 91,
          applicationNo: 'FY-APPROVED',
          projectId: 20,
          approvalStatus: 'approved'
        },
        {
          taskId: 'task-rejected',
          taskName: '已驳回节点',
          processInstanceId: 'process-rejected',
          applicationType: 'cost_apply',
          applicationId: 92,
          applicationNo: 'FY-REJECTED',
          projectId: 20,
          approvalStatus: 'rejected'
        },
        {
          taskId: 'task-withdrawn',
          taskName: '已撤回节点',
          processInstanceId: 'process-withdrawn',
          applicationType: 'cost_apply',
          applicationId: 93,
          applicationNo: 'FY-WITHDRAWN',
          projectId: 20,
          approvalStatus: 'withdrawn'
        }
      ],
      total: 4
    })

    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' }
        }
      }
    })
    await flushPromises()

    const status = wrapper.findAll('[data-testid="approval-card-status"]')
    expect(status.map((item) => item.text().trim())).toEqual(['待审批', '已通过', '已驳回', '已撤回'])
    expect(wrapper.find('[data-testid="approval-task-card"][data-state="withdrawn"]')).toBeTruthy()
  })

  it('keeps an empty approval state actionable without looking like a missing page', async () => {
    mocks.getApprovalTodoPage.mockResolvedValue({ records: [], total: 0 })

    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[data-testid="approval-empty-state"]').attributes('role')).toBe('status')
    expect(wrapper.get('[data-testid="approval-empty-state"] strong').text()).toContain('暂无审批任务')
    expect(wrapper.get('[data-testid="approval-empty-state"]').text()).toContain('可切换待办/已办或下拉刷新')
  })

  it('loads todo approval tasks and opens BPM task detail', async () => {
    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: {
            emits: ['click'],
            template: '<button @click="$emit(\'click\')"><slot /></button>'
          },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(mocks.getApprovalTodoPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 10 })
    expect(mocks.getApprovalDonePage).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('LL-2026-009')
    expect(wrapper.text()).toContain('领料申请')
    expect(wrapper.text()).toContain('审批中')
    expect(wrapper.text()).toContain('主管审批')

    const buttonTexts = wrapper.findAll('button').map((button) => button.text().trim())
    expect(buttonTexts).not.toContain('确认')

    await wrapper.find('button').trigger('click')

    expect(mocks.push).toHaveBeenCalledWith({
      path: '/approval/detail',
      query: {
        processInstanceId: 'process-99',
        taskId: 'task-99',
        mode: 'todo'
      }
    })
  })

  it('keeps approval load failures visible and retries the same tab', async () => {
    mocks.getApprovalTodoPage
      .mockRejectedValueOnce(new Error('approval unavailable'))
      .mockResolvedValueOnce({ records: [], total: 0 })

    const wrapper = mount(ApprovalTaskListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('审批任务加载失败，请重试')
    expect(wrapper.text()).not.toContain('暂无审批任务')

    await wrapper.get('[data-testid="approval-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('暂无审批任务')
  })

  it.each([
    ['late success', (request: Deferred<unknown>) => request.resolve({ records: [{
      taskId: 'task-old',
      taskName: '旧待办',
      processInstanceId: 'process-old',
      applicationType: 'cost_apply',
      applicationNo: 'OLD-001',
      projectId: 1,
      approvalStatus: 'processing'
    }], total: 1 })],
    ['late failure', (request: Deferred<unknown>) => request.reject(new Error('old todo failed'))]
  ])('keeps the current tab isolated when the previous tab request returns with %s', async (_label, settleOldRequest) => {
    const oldTodoRequest = deferred<unknown>()
    mocks.getApprovalTodoPage.mockReturnValueOnce(oldTodoRequest.promise)
    mocks.getApprovalDonePage.mockResolvedValueOnce({
      records: [{
        taskId: 'task-done',
        taskName: '已办任务',
        processInstanceId: 'process-done',
        applicationType: 'material_requisition',
        applicationNo: 'DONE-001',
        projectId: 2,
        approvalStatus: 'approved'
      }],
      total: 1
    })

    const wrapper = mount(ApprovalTaskListPage, {
      global: { plugins: [Vant], stubs: approvalPageStubs }
    })
    await flushPromises()

    await wrapper.get('[data-testid="switch-done"]').trigger('click')
    await flushPromises()
    expect(mocks.getApprovalDonePage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 10 })
    expect(wrapper.text()).toContain('DONE-001')

    settleOldRequest(oldTodoRequest)
    await flushPromises()

    expect(wrapper.text()).toContain('DONE-001')
    expect(wrapper.text()).not.toContain('OLD-001')
    expect(wrapper.text()).not.toContain('审批任务加载失败，请重试')
  })

  it('queues a refresh during loading and releases refreshing after the current tab reloads', async () => {
    const initialTodoRequest = deferred<unknown>()
    mocks.getApprovalTodoPage
      .mockReturnValueOnce(initialTodoRequest.promise)
      .mockResolvedValueOnce({
        records: [{
          taskId: 'task-refresh',
          taskName: '刷新后的待办',
          processInstanceId: 'process-refresh',
          applicationType: 'cost_apply',
          applicationNo: 'REFRESH-001',
          projectId: 3,
          approvalStatus: 'processing'
        }],
        total: 1
      })

    const wrapper = mount(ApprovalTaskListPage, {
      global: { plugins: [Vant], stubs: approvalPageStubs }
    })
    await flushPromises()

    await wrapper.get('[data-testid="trigger-refresh"]').trigger('click')
    initialTodoRequest.resolve({ records: [], total: 0 })
    await flushPromises()

    expect(mocks.getApprovalTodoPage).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('REFRESH-001')
    expect(wrapper.findComponent(approvalPullRefreshStub).props('modelValue')).toBe(false)
  })
})
