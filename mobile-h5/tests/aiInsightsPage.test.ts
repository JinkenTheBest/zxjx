import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'

import AiInsightsPage from '@/views/AiInsightsPage.vue'

const apiMocks = vi.hoisted(() => ({
  getAiInsights: vi.fn(),
  submitAiFeedback: vi.fn()
}))

vi.mock('@/api/mobileAi', () => apiMocks)

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showSuccessToast: vi.fn()
  }
})

describe('AiInsightsPage', () => {
  it('renders AI insight cards and submits feedback', async () => {
    apiMocks.getAiInsights.mockResolvedValue({
      totalResultCount: 2,
      highRiskCount: 1,
      mediumRiskCount: 1,
      normalRiskCount: 0,
      latestAnalysisTime: '2026-07-02 10:00:00',
      riskDistributionList: [
        { riskLevel: 'high', count: 1 },
        { riskLevel: 'medium', count: 1 }
      ],
      insightList: [
        {
          resultId: 20,
          taskId: 10,
          bizType: 'cost_apply',
          bizId: 101,
          riskLevel: 'high',
          summary: 'Cost exceeds remaining budget',
          analysisTime: '2026-07-02 10:00:00',
          resultJson: { suggestion: 'Review budget' },
          evidenceJson: { amount: 1200 }
        }
      ]
    })
    apiMocks.submitAiFeedback.mockResolvedValue(1)

    const wrapper = mount(AiInsightsPage, {
      global: {
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: {
            props: ['disabled', 'loading'],
            template: '<button :disabled="disabled || loading" @click="$emit(\'click\')"><slot /></button>'
          },
          VanCollapse: { template: '<div><slot /></div>' },
          VanCollapseItem: { template: '<div><slot /></div>' },
          VanEmpty: { template: '<div class="empty"><slot /></div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('Cost exceeds remaining budget')
    expect(wrapper.text()).toContain('high')
    expect(wrapper.text()).toContain('Review budget')

    await wrapper.find('button').trigger('click')

    expect(apiMocks.submitAiFeedback).toHaveBeenCalledWith({
      resultId: 20,
      feedbackType: 'adopt',
      feedbackContent: 'mobile-h5'
    })
  })
})
