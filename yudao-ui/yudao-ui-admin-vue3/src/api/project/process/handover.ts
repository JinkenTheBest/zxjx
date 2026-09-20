import request from '@/config/axios'

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/

export const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'string' || typeof value === 'number' ? String(value).trim() : ''
  const canonical = normalized.replace(/^0+(?=\d)/, '')
  if (!POSITIVE_LONG_PATTERN.test(canonical)) return undefined
  if (canonical.length === LONG_MAX.length && canonical > LONG_MAX) return undefined
  return canonical
}

const requirePositiveLong = (value: unknown, fieldName: string) => {
  const normalized = normalizePositiveLong(value)
  if (!normalized) throw new Error(`${fieldName}必须是 1 至 ${LONG_MAX} 的正整数`)
  return normalized
}

export interface ProjectProcessTaskFinishReqVO {
  id: string
  attachmentUrls?: string[]
  remark?: string
}

export interface ProjectProcessHandoverPageReqVO extends PageParam {
  projectId?: string
  status?: string
}

export interface ProjectProcessHandoverReviewReqVO {
  id: string
  remark?: string
  reason?: string
}

export interface ProjectProcessHandoverVO {
  projectName?: string
  previousTaskName?: string
  nextTaskName?: string
  submittedByName?: string
  reviewerUserName?: string
  id: string
  projectId: string
  previousTaskId: string
  nextTaskId: string
  reviewRound: number
  status: string
  submittedBy: string
  submittedAt: string
  reviewerUserId: string
  reviewedAt?: string
  rejectReason?: string
  attachmentUrls: string[]
  remark?: string
  reviewRemark?: string
  createTime: string
}

export const ProjectProcessHandoverApi = {
  finishProcessTask: async (data: ProjectProcessTaskFinishReqVO) => {
    const id = requirePositiveLong(data.id, '工序任务 ID')
    return await request.post({ url: '/project/process-task/finish', data: { ...data, id } })
  },

  getHandoverPage: async (params: ProjectProcessHandoverPageReqVO) => {
    const projectId = params.projectId ? requirePositiveLong(params.projectId, '项目 ID') : undefined
    return await request.get<PageResult<ProjectProcessHandoverVO[]>>({
      url: '/project/process-handover/management-page',
      params: { ...params, projectId }
    })
  },

  getHandover: async (id: string) => {
    return await request.get<ProjectProcessHandoverVO>({
      url: '/project/process-handover/management-get',
      params: { id: requirePositiveLong(id, '工序交接 ID') }
    })
  },

  approveHandover: async (data: ProjectProcessHandoverReviewReqVO) => {
    const id = requirePositiveLong(data.id, '工序交接 ID')
    return await request.post({ url: '/project/process-handover/approve', data: { ...data, id } })
  },

  rejectHandover: async (data: ProjectProcessHandoverReviewReqVO) => {
    const id = requirePositiveLong(data.id, '工序交接 ID')
    return await request.post({ url: '/project/process-handover/reject', data: { ...data, id } })
  }
}
