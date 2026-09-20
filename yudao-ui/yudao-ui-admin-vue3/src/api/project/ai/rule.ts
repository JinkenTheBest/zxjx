import request from '@/config/axios'

export type ProjectAiRuleId = string | number
export type ProjectAiRuleConfigValue =
  | string
  | number
  | boolean
  | null
  | ProjectAiRuleConfigValue[]
  | { [key: string]: ProjectAiRuleConfigValue }

export interface ProjectAiRuleVO {
  id: ProjectAiRuleId
  ruleCode: string
  ruleName: string
  bizObject: string
  analysisType: string
  ruleType: string
  ruleConfig: Record<string, ProjectAiRuleConfigValue>
  promptTemplate?: string
  enabled: boolean
  sortNo: number
  version: ProjectAiRuleId
  createTime?: string
}

export interface ProjectAiRulePageReqVO {
  pageNo: number
  pageSize: number
  ruleCode?: string
  ruleName?: string
  bizObject?: string
  analysisType?: string
  ruleType?: string
  enabled?: boolean
}

export interface ProjectAiRuleSaveReqVO {
  id?: ProjectAiRuleId
  ruleCode: string
  ruleName: string
  bizObject: string
  analysisType: string
  ruleType: string
  ruleConfig: Record<string, ProjectAiRuleConfigValue>
  promptTemplate?: string
  enabled?: boolean
  sortNo?: number
  expectedVersion?: ProjectAiRuleId
}

export interface ProjectAiRulePageResult {
  list: ProjectAiRuleVO[]
  total: number
}

export const ProjectAiRuleApi = {
  getRulePage: async (params: ProjectAiRulePageReqVO) => {
    return await request.get<ProjectAiRulePageResult>({
      url: '/project/ai/rule/page',
      params
    })
  },

  getRule: async (id: ProjectAiRuleId) => {
    return await request.get<ProjectAiRuleVO>({
      url: '/project/ai/rule/get',
      params: { id: String(id) }
    })
  },

  createRule: async (data: ProjectAiRuleSaveReqVO) => {
    return await request.post<ProjectAiRuleId>({
      url: '/project/ai/rule/create',
      data
    })
  },

  updateRule: async (data: ProjectAiRuleSaveReqVO) => {
    return await request.put<boolean>({
      url: '/project/ai/rule/update',
      data
    })
  },

  deleteRule: async (id: ProjectAiRuleId, reason: string) => {
    return await request.delete<boolean>({
      url: '/project/ai/rule/delete',
      params: { id: String(id), reason }
    })
  }
}
