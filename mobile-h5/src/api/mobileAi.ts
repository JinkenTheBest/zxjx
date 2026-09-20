import { request } from '@/utils/request'

export type AiFeedbackType = 'adopt' | 'ignore' | 'correct'

export interface AiRiskDistribution {
  riskLevel: string
  count: number
}

export interface AiInsight {
  resultId: string
  taskId?: string
  bizType?: string
  bizId?: string
  riskLevel?: string
  summary?: string
  modelName?: string
  analysisTime?: string
  resultJson?: Record<string, unknown>
  evidenceJson?: Record<string, unknown>
}

export interface AiInsightsResp {
  totalResultCount?: number
  highRiskCount?: number
  mediumRiskCount?: number
  normalRiskCount?: number
  latestAnalysisTime?: string
  riskDistributionList?: AiRiskDistribution[]
  insightList?: AiInsight[]
}

export interface AiFeedbackSubmitReq {
  resultId: string
  feedbackType: AiFeedbackType
  feedbackContent?: string
}

export interface AiFeedback {
  id: string
  resultId: string
  taskId?: string
  bizType?: string
  bizId?: string
  feedbackType: AiFeedbackType
  feedbackContent?: string
  feedbackUserId?: string
  createTime?: string
}

export const getAiInsights = () => {
  return request.get<AiInsightsResp>({
    url: '/project/dashboard/ai-insights'
  })
}

export const submitAiFeedback = (data: AiFeedbackSubmitReq) => {
  return request.post<string>({
    url: '/project/ai/feedback',
    data
  })
}

export const getAiFeedbackList = (resultId: string) => {
  return request.get<AiFeedback[]>({
    url: '/project/ai/feedback/list',
    params: { resultId }
  })
}
