import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { AiInsightsResp } from '@/api/mobileAi'
import AiInsightsPage from '@/views/AiInsightsPage.vue'

const mocks = vi.hoisted(() => ({
  getAiInsights: vi.fn(),
  submitAiFeedback: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileAi', () => ({
  getAiInsights: mocks.getAiInsights,
  submitAiFeedback: mocks.submitAiFeedback
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showSuccessToast: mocks.showSuccessToast
  }
})

const buttonStub = {
  emits: ['click'],
  props: ['disabled', 'loading'],
  template: `
    <button
      :disabled="disabled || loading"
      :data-loading="loading ? 'true' : undefined"
      @click="$emit('click')"
    >
      <slot />
    </button>
  `
}

const pageStubs = {
  BottomTabs: { template: '<footer />' },
  VanButton: buttonStub,
  VanCollapse: { template: '<div class="collapse"><slot /></div>' },
  VanCollapseItem: {
    props: ['name', 'title'],
    template: '<section class="collapse-item" :data-name="name"><h4>{{ title }}</h4><slot /></section>'
  },
  VanEmpty: {
    props: ['description'],
    template: '<div class="empty-state" :data-description="description"><slot /></div>'
  },
  VanLoading: { template: '<div class="loading-state"><slot /></div>' },
  VanTag: { template: '<span><slot /></span>' }
}

const mountPage = () =>
  mount(AiInsightsPage, {
    global: {
      stubs: pageStubs
    }
  })

const insightsFixture = (): AiInsightsResp => ({
  totalResultCount: 6,
  highRiskCount: 2,
  mediumRiskCount: 1,
  normalRiskCount: 3,
  latestAnalysisTime: '2026-07-06 09:30:00',
  riskDistributionList: [
    { riskLevel: 'high', count: 2 },
    { riskLevel: 'medium', count: 1 },
    { riskLevel: 'normal', count: 3 }
  ],
  insightList: [
    {
      resultId: 101,
      taskId: 9001,
      bizType: 'quality_audit',
      bizId: 301,
      riskLevel: 'high',
      summary: 'Budget overrun risk',
      modelName: 'risk-model-a',
      analysisTime: '2026-07-06 09:00:00',
      resultJson: {
        decision: 'review',
        score: 91
      },
      evidenceJson: {
        source: 'cost-ledger',
        amount: 1200
      }
    },
    {
      resultId: 102,
      taskId: 9002,
      bizType: 'inventory_watch',
      bizId: 302,
      riskLevel: 'medium',
      summary: 'Inventory shortage warning',
      modelName: 'risk-model-b',
      analysisTime: '2026-07-06 09:10:00',
      resultJson: {
        decision: 'restock',
        materialId: 5001
      },
      evidenceJson: {
        source: 'stock-ledger',
        remainingQty: 4
      }
    }
  ]
})

describe('AiInsightsPage states', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('renders an empty state and zero metrics without submitting feedback', async () => {
    mocks.getAiInsights.mockResolvedValue({
      totalResultCount: 0,
      highRiskCount: 0,
      mediumRiskCount: 0,
      normalRiskCount: 0,
      riskDistributionList: [],
      insightList: []
    } satisfies AiInsightsResp)

    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getAiInsights).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.empty-state').exists()).toBe(true)
    expect(wrapper.findAll('.metric-value').map((item) => item.text())).toEqual(['0', '0', '0'])
    expect(wrapper.findAll('.distribution-row')).toHaveLength(0)
    expect(wrapper.findAll('.insight-card')).toHaveLength(0)
    expect(wrapper.findAll('button')).toHaveLength(0)
    expect(mocks.submitAiFeedback).not.toHaveBeenCalled()
  })

  it('renders metrics, risk distribution, structured result and evidence, then submits feedback', async () => {
    mocks.getAiInsights.mockResolvedValue(insightsFixture())
    mocks.submitAiFeedback.mockResolvedValue(1)

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.metric-value').map((item) => item.text())).toEqual(['6', '2', '1'])
    expect(wrapper.findAll('.distribution-row').map((row) => row.text())).toEqual([
      'high2',
      'medium1',
      'normal3'
    ])
    expect(wrapper.findAll('.insight-card')).toHaveLength(2)
    expect(wrapper.text()).toContain('Budget overrun risk')
    expect(wrapper.text()).toContain('Inventory shortage warning')
    expect(wrapper.text()).toContain('"decision": "review"')
    expect(wrapper.text()).toContain('"source": "cost-ledger"')
    expect(wrapper.text()).toContain('"decision": "restock"')
    expect(wrapper.text()).toContain('"source": "stock-ledger"')

    await wrapper.findAll('.insight-card')[1].findAll('button')[2].trigger('click')

    expect(mocks.submitAiFeedback).toHaveBeenCalledTimes(1)
    expect(mocks.submitAiFeedback).toHaveBeenCalledWith({
      resultId: 102,
      feedbackType: 'correct',
      feedbackContent: 'mobile-h5'
    })
  })

  it('marks the current insight feedback controls as pending while feedback is unresolved', async () => {
    let resolveFeedback: (value: number) => void = () => {}
    mocks.getAiInsights.mockResolvedValue(insightsFixture())
    mocks.submitAiFeedback.mockReturnValue(
      new Promise<number>((resolve) => {
        resolveFeedback = resolve
      })
    )

    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.insight-card')[0].findAll('button')[0].trigger('click')

    const firstInsightButtons = wrapper.findAll('.insight-card')[0].findAll('button')
    const secondInsightButtons = wrapper.findAll('.insight-card')[1].findAll('button')
    expect(firstInsightButtons[0].attributes('data-loading')).toBe('true')
    expect(firstInsightButtons[1].attributes('disabled')).toBeDefined()
    expect(firstInsightButtons[2].attributes('disabled')).toBeDefined()
    expect(secondInsightButtons[0].attributes('data-loading')).toBeUndefined()
    expect(secondInsightButtons[1].attributes('disabled')).toBeUndefined()
    expect(mocks.submitAiFeedback).toHaveBeenCalledWith({
      resultId: 101,
      feedbackType: 'adopt',
      feedbackContent: 'mobile-h5'
    })

    resolveFeedback(1)
    await flushPromises()

    expect(wrapper.findAll('.insight-card')[0].findAll('button')[0].attributes('data-loading')).toBeUndefined()
  })
})
