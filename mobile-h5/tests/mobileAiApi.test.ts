import { describe, expect, it, vi } from 'vitest'

vi.mock('@/utils/request', () => ({
  request: {
    get: vi.fn(),
    post: vi.fn()
  }
}))

describe('mobile AI api', () => {
  it('uses dashboard insights and AI feedback endpoints', async () => {
    const { request } = await import('@/utils/request')
    const { getAiFeedbackList, getAiInsights, submitAiFeedback } = await import('@/api/mobileAi')

    await getAiInsights()
    await submitAiFeedback({
      resultId: 20,
      feedbackType: 'adopt',
      feedbackContent: 'Looks useful'
    })
    await getAiFeedbackList(20)

    expect(request.get).toHaveBeenNthCalledWith(1, {
      url: '/project/dashboard/ai-insights'
    })
    expect(request.post).toHaveBeenNthCalledWith(1, {
      url: '/project/ai/feedback',
      data: {
        resultId: 20,
        feedbackType: 'adopt',
        feedbackContent: 'Looks useful'
      }
    })
    expect(request.get).toHaveBeenNthCalledWith(2, {
      url: '/project/ai/feedback/list',
      params: { resultId: 20 }
    })
  })
})
