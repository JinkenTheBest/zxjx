import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import Vant from 'vant'

import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'
import type { ApprovalApplicationVersion } from '@/api/mobileApply'

const apiMocks = vi.hoisted(() => ({
  approveApprovalTask: vi.fn(),
  getApprovalTaskDetail: vi.fn(),
  rejectApprovalTask: vi.fn()
}))

vi.mock('@/api/mobileApply', () => apiMocks)

vi.mock('vue-router', () => ({
  useRoute: () => ({
    query: {
      processInstanceId: 'process-1',
      taskId: 'task-1'
    }
  }),
  useRouter: () => ({
    back: vi.fn(),
    replace: vi.fn()
  })
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showFailToast: vi.fn(),
    showSuccessToast: vi.fn()
  }
})

describe('ApprovalDetailPage', () => {
  it('renders approval history and application version chain', async () => {
    const versionChain: ApprovalApplicationVersion[] = [
      {
        applicationType: 'cost_apply',
        applicationId: 101,
        rootApplicationId: 100,
        parentApplicationId: 100,
        versionNo: 2,
        latestFlag: true,
        applicationNo: 'FY-002',
        approvalStatus: 'processing',
        processInstanceId: 'process-1',
        amount: 1200
      },
      {
        applicationType: 'cost_apply',
        applicationId: 100,
        rootApplicationId: 100,
        versionNo: 1,
        latestFlag: false,
        applicationNo: 'FY-001',
        approvalStatus: 'superseded',
        processInstanceId: 'process-old',
        amount: 900
      }
    ]
    apiMocks.getApprovalTaskDetail.mockResolvedValue({
      application: {
        applicationType: 'cost_apply',
        applicationId: 101,
        applicationNo: 'FY-002',
        projectId: 20,
        processInstanceId: 'process-1',
        approvalStatus: 'processing',
        amount: 1200
      },
      historyTasks: [
        {
          id: 'history-1',
          name: '主管审批',
          status: 2,
          reason: '同意',
          endTime: '2026-07-01 10:00:00'
        }
      ],
      versionChain
    })

    const wrapper = mount(ApprovalDetailPage, {
      global: {
        stubs: {
          VanButton: { template: '<button><slot /></button>' },
          VanCollapse: { template: '<div><slot /></div>' },
          VanCollapseItem: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div class="empty"><slot /></div>' },
          VanField: { template: '<textarea />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav><slot /></nav>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="approval-detail-header"]').text()).toContain('FY-002')
    expect(wrapper.get('[data-testid="approval-detail-status"]').text()).toContain('审批中')
    expect(wrapper.get('[data-testid="approval-detail-summary"]').text()).toContain('申请摘要')
    expect(wrapper.get('[data-testid="approval-action-bar"]').attributes('aria-label')).toBe('审批处理')
    expect(wrapper.text()).toContain('版本链')
    expect(wrapper.text()).toContain('V2')
    expect(wrapper.text()).toContain('FY-002')
    expect(wrapper.text()).toContain('已替代')
    expect(wrapper.text()).toContain('主管审批')
    expect(wrapper.text()).toContain('同意')
  })

  it('keeps detail load failures visible and retries without an unhandled rejection', async () => {
    const loadError = new Error('approval detail unavailable')
    apiMocks.getApprovalTaskDetail.mockClear()
    apiMocks.getApprovalTaskDetail
      .mockRejectedValueOnce(loadError)
      .mockResolvedValueOnce({
        application: {
          applicationType: 'cost_apply',
          applicationId: 101,
          applicationNo: 'FY-RETRY',
          projectId: 20,
          processInstanceId: 'process-1',
          approvalStatus: 'withdrawn',
          amount: 0.1
        },
        historyTasks: [],
        versionChain: []
      })

    const wrapper = mount(ApprovalDetailPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanCollapse: { template: '<div><slot /></div>' },
          VanCollapseItem: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div class="empty"><slot /></div>' },
          VanField: { template: '<textarea />' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav><slot /></nav>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('审批详情加载失败，请重试')
    expect(wrapper.text()).not.toContain('FY-RETRY')

    await wrapper.get('[data-testid="approval-detail-retry"]').trigger('click')
    await flushPromises()

    expect(apiMocks.getApprovalTaskDetail).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[data-testid="approval-detail-header"]').text()).toContain('FY-RETRY')
    expect(wrapper.get('[data-testid="approval-detail-status"]').text()).toContain('已撤回')
  })
})
