import request from '@/config/axios'

export type ProjectReworkStatus =
  | 'pending_rectification'
  | 'rectifying'
  | 'pending_recheck'
  | 'recheck_qualified'
  | 'recheck_unqualified'
  | 'voided'

export interface ProjectReworkPageReqVO extends PageParam {
  reworkNo?: string
  projectId?: string
  acceptanceId?: string
  status?: ProjectReworkStatus
  roundNo?: number
}

export interface ProjectReworkRecordVO {
  projectName?: string
  id: string
  reworkNo: string
  projectId: string
  acceptanceId: string
  acceptanceNo?: string
  sourceAcceptanceType?: 'initial' | 'reinspection'
  displayName?: string
  roundNo: number
  reworkQty?: string | number
  status: ProjectReworkStatus
  reason: string
  requirement: string
  startTime?: string
  finishTime?: string
  verifyAcceptanceId?: string
  verifyAcceptanceNo?: string
  pendingReinspection?: boolean
  pendingReinspectionApplicationId?: string
  pendingReinspectionApplicationNo?: string
  pendingReinspectionApplicationStatus?: 'submitted' | 'processing'
  costAmount?: string
  originalCostAmount?: string | null
  taxRate?: string | null
  netCostAmount?: string | null
  feeDate?: string
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectReworkFinishReqVO {
  attachmentUrls?: string[]
  customData?: Record<string, unknown>
  remark?: string
}

export interface ProjectReworkLaborVO {
  id: string
  reworkId: string
  projectId: string
  costAmount: string
  originalCostAmount?: string | null
  taxRate?: string | null
  netCostAmount?: string | null
  feeDate: string
  laborMonth: string
  remark?: string
  createTime?: string
  creatorName?: string
}

export interface ProjectReworkLaborCreateReqVO {
  costAmount: string
  taxRate: string
  feeDate: string
  requestId: string
  remark?: string
}

export interface ProjectReworkLaborReviseReqVO {
  costAmount: string
  taxRate: string
  feeDate: string
  expectedAmount: string
  expectedFeeDate: string
  requestId: string
  reason: string
}

const laborId = (value: unknown, node: string) => {
  const normalized = String(value ?? '').trim()
  if ((typeof value === 'number' && !Number.isSafeInteger(value)) || !/^[1-9]\d{0,18}$/.test(normalized)
    || (normalized.length === 19 && normalized > '9223372036854775807')) {
    throw new Error(`${node}失败：服务返回或请求使用了无效记录编号，请重新查询后重试`)
  }
  return normalized
}

export const ProjectReworkRecordApi = {
  laborPage: async (id: string, pageNo = 1, pageSize = 10) => {
    const data = await request.get<{ list: ProjectReworkLaborVO[]; total: number }>({
      url: '/project/rework-record/labor/page', params: { id: laborId(id, '返工工费明细查询'), pageNo, pageSize }
    })
    return { ...data, list: data.list.map(row => ({ ...row, id: laborId(row.id, '返工工费明细查询'), reworkId: laborId(row.reworkId, '返工工费明细查询'), projectId: laborId(row.projectId, '返工工费明细查询') })) }
  },
  createLabor: async (id: string, data: ProjectReworkLaborCreateReqVO) => {
    const factId = await request.post<unknown>({ url: '/project/rework-record/labor/create', params: { id: laborId(id, '返工工费上报') }, data })
    return laborId(factId, '返工工费上报')
  },
  reviseLabor: async (id: string, data: ProjectReworkLaborReviseReqVO) => {
    const result = await request.post<boolean>({ url: '/project/rework-record/labor/revise', params: { id: laborId(id, '返工工费更正') }, data })
    if (result !== true) throw new Error('返工工费更正失败：服务未确认更正成功，请核对后重试')
    return result
  },
  reviseCost: async (id: string, data: ProjectReworkLaborReviseReqVO) => {
    const result = await request.post<boolean>({ url: '/project/rework-record/revise-cost', params: { id }, data })
    if (result !== true) throw new Error('返工工费更正失败：服务未确认更正成功，请核对后重试')
    return result
  },
  getReworkPage: async (params: ProjectReworkPageReqVO) => {
    return await request.get({ url: '/project/rework-record/page', params })
  },

  getRework: async (id: string) => {
    return await request.get({ url: '/project/rework-record/get', params: { id } })
  },

  finishRework: async (id: string, data: ProjectReworkFinishReqVO) => {
    return await request.post({ url: '/project/rework-record/finish', params: { id }, data })
  }
}
