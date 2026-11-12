import request from '@/config/axios'

export interface ProjectCostLedgerPageReqVO extends PageParam {
  projectId?: string
  sourceType?: string
  sourceId?: string
  costType?: string
  occurDate?: [string, string]
}

export interface ProjectCostLedgerVO {
  id: string
  projectId: string
  projectName?: string
  projectCode?: string
  sourceType: string
  sourceId: string
  sourceDocumentId?: string
  personId?: string
  sourceNo?: string
  sourceDescription?: string
  costType: string
  amount: string
  workHours?: string
  occurDate: string
  remark?: string
  createTime: string
}

export const ProjectCostLedgerApi = {
  getCostLedgerPage: async (params: ProjectCostLedgerPageReqVO) => {
    return await request.get<PageResult<ProjectCostLedgerVO[]>>({
      url: '/project/cost-ledger/page',
      params
    })
  }
}
