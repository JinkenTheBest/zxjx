import request from '@/config/axios'

export const analyzeCostApply = async (costApplyId: string) => {
  return await request.post<{ riskLevel: string }>({
    url: '/project/ai/analyze/cost-apply',
    data: { costApplyId },
    suppressBusinessError: true
  })
}

export interface ProjectAiQwenCredentialVO {
  configured: boolean
  apiKey?: string
  apiHost?: string
  chatModel?: string
  embeddingModel?: string
  updateTime?: string
}

export interface ProjectAiQwenCredentialSaveReqVO {
  apiKey: string
  apiHost: string
  chatModel: string
  embeddingModel: string
}

export const ProjectAiQwenCredentialApi = {
  getCredential: async () => {
    return await request.get<ProjectAiQwenCredentialVO>({
      url: '/project/ai/qwen-credential'
    })
  },

  saveCredential: async (data: ProjectAiQwenCredentialSaveReqVO) => {
    return await request.put<ProjectAiQwenCredentialVO>({
      url: '/project/ai/qwen-credential/save',
      data,
      suppressBusinessError: true
    })
  }
}
