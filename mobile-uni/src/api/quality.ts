import { normalizeLongId } from '@/domain/longId'
import { isH5Acceptance } from '@/domain/acceptanceAccess'
import { request } from '@/platform/request'

export interface PageResult<T> { list: T[]; total: number }
type RawPage<T> = { list?: T[]; records?: T[]; total?: number }
const id = (value: unknown, node: string): string => {
  const result = normalizeLongId(value)
  if (!result) throw new Error(`${node}：服务返回了无效编号`)
  return result
}
const page = <T, R>(raw: RawPage<T>, map: (item: T) => R): PageResult<R> => ({ list: (raw.list || raw.records || []).map(map), total: Number(raw.total || 0) })

export interface AcceptanceCapacity { projectId: string; projectType: 'REPAIR' | 'PROCESS'; productQty: string; appliedQty: string; remainingQty: string }
export interface AcceptanceProgress {
  inboundStatus: string
  qualifiedQty?: string | number
  inboundQty?: string | number
  reworkStatus: string
}

export interface AcceptanceApplication {
  currentProgress?: AcceptanceProgress
  id: string; acceptanceNo?: string; projectId: string; projectName?: string; processTaskId?: string; processName?: string
  acceptanceType?: 'initial' | 'reinspection'; sourceAcceptanceId?: string; sourceAcceptanceNo?: string; reworkId?: string; reworkNo?: string
  acceptanceRecordId?: string; acceptanceRecordNo?: string; applicantUserName?: string; applyTime?: unknown; inspectorUserName?: string; inspectTime?: unknown
  status: string; result?: string; batchQty: string; qualifiedQty?: string; unqualifiedQty?: string; problemDesc?: string; fullRework?: boolean
  attachmentUrls?: string[]; customData?: Record<string, unknown>; remark?: string
}
export interface AcceptanceRecord {
  id: string; acceptanceNo: string; projectId: string; projectName?: string; processTaskId?: string; processName?: string; batchQty: string
  acceptanceType: 'initial' | 'reinspection'; sourceAcceptanceId?: string; sourceAcceptanceNo?: string; reworkId?: string; reworkNo?: string
  status: string; result: string; acceptanceDate?: unknown; inspectorUserName?: string; qualifiedQty: string; unqualifiedQty: string
  attachmentUrls?: string[]; customData?: Record<string, unknown>; remark?: string
}
type RawAcceptance = Omit<AcceptanceApplication, 'id' | 'projectId'> & { id: unknown; projectId: unknown }
type RawRecord = Omit<AcceptanceRecord, 'id' | 'projectId'> & { id: unknown; projectId: unknown }
const application = (value: RawAcceptance): AcceptanceApplication => ({ ...value, id: id(value.id, '验收申请读取'), projectId: id(value.projectId, '验收申请项目读取') })
const record = (value: RawRecord): AcceptanceRecord => ({ ...value, id: id(value.id, '验收记录读取'), projectId: id(value.projectId, '验收记录项目读取') })
const acceptanceApplicationPageUrl = isH5Acceptance ? '/project/acceptance-application/h5-page' : '/project/acceptance-application/page'
const acceptanceApplicationDetailUrl = isH5Acceptance ? '/project/acceptance-application/h5-get' : '/project/acceptance-application/get'

export const getAcceptanceCapacity = (projectId: string) => request<AcceptanceCapacity>({ url: '/project/acceptance-application/capacity', query: { projectId }, businessNode: '验收可申请数量读取' })
export const getAcceptanceApplicationPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawAcceptance>>({ url: acceptanceApplicationPageUrl, query, businessNode: '验收申请列表读取' }), application)
export const getAcceptanceApplication = async (applicationId: string) => application(await request<RawAcceptance>({ url: acceptanceApplicationDetailUrl, query: { id: applicationId }, businessNode: '验收申请详情读取' }))
export const createAcceptanceApplication = (data: { projectId: string; requestId: string; batchQty: string; sourceAcceptanceId?: string; reworkId?: string; attachmentUrls?: string[]; customData?: Record<string, string>; remark?: string }) => request<string | number>({ url: '/project/acceptance-application/create', method: 'POST', data, businessNode: '验收申请提交', preventDuplicate: true })
export const submitAcceptanceApplication = (applicationId: string) => request<boolean>({ url: '/project/acceptance-application/submit', method: 'POST', data: { id: applicationId }, businessNode: '历史验收草稿提交', preventDuplicate: true })
export const processAcceptanceApplication = (data: { id: string; batchQty: string; qualifiedQty: string; unqualifiedQty: string; fullRework: boolean; problemDesc?: string; reworkRequirement?: string; remark?: string; attachmentUrls?: string[]; customData?: Record<string, string> }) => request<boolean>({ url: '/project/acceptance-application/process', method: 'POST', data, businessNode: '验收结果处理', preventDuplicate: true })
export const getAcceptanceRecordPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawRecord>>({ url: '/project/mobile/acceptance-record/page', query, businessNode: '质量验收记录读取' }), record)
export const getAcceptanceRecord = async (recordId: string) => record(await request<RawRecord>({ url: '/project/mobile/acceptance-record/get', query: { id: recordId }, businessNode: '质量验收详情读取' }))

export interface ReworkRecord {
  id: string; reworkNo: string; displayName?: string; projectId: string; projectName?: string; acceptanceId: string; acceptanceNo?: string
  roundNo: number; status: string; reworkQty?: string; reason?: string; requirement?: string; startTime?: unknown; finishTime?: unknown
  verifyAcceptanceId?: string; verifyAcceptanceNo?: string; costAmount?: string; feeDate?: string; attachmentUrls?: string[]
  pendingReinspection?: boolean
  pendingReinspectionApplicationId?: string; pendingReinspectionApplicationNo?: string
  pendingReinspectionApplicationStatus?: 'submitted' | 'processing'
  customData?: Record<string, unknown>; remark?: string
}
type RawRework = Omit<ReworkRecord, 'id' | 'projectId' | 'acceptanceId' | 'pendingReinspectionApplicationId'> & {
  id: unknown; projectId: unknown; acceptanceId: unknown; pendingReinspectionApplicationId?: unknown
}
const rework = (value: RawRework): ReworkRecord => ({
  ...value,
  id: id(value.id, '返工记录读取'),
  projectId: id(value.projectId, '返工项目读取'),
  acceptanceId: id(value.acceptanceId, '返工来源验收读取'),
  pendingReinspectionApplicationId: value.pendingReinspectionApplicationId == null
    ? undefined : id(value.pendingReinspectionApplicationId, '复验申请读取')
})
export const getRework = async (reworkId: string) => rework(await request<RawRework>({ url: '/project/mobile/rework-record/get', query: { id: reworkId }, businessNode: '返工来源读取' }))
export const getReworkPage = async (query: Record<string, string | number | undefined>) => page(await request<RawPage<RawRework>>({ url: '/project/mobile/rework-record/page', query, businessNode: '返工记录列表读取' }), rework)
export const finishRework = (reworkId: string, data: { attachmentUrls?: string[]; customData?: Record<string, string>; remark?: string }) => request<boolean>({ url: '/project/mobile/rework-record/finish', method: 'POST', query: { id: reworkId }, data, businessNode: '返工完成', preventDuplicate: true })
export const reviseReworkCost = (reworkId: string, data: { costAmount: string; feeDate: string; expectedAmount: string; expectedFeeDate: string; requestId: string; reason: string }) => request<boolean>({ url: '/project/mobile/rework-record/revise-cost', method: 'POST', query: { id: reworkId }, data, businessNode: '返工工费更正', preventDuplicate: true })

export interface ReworkLaborRecord {
  id: string; reworkId: string; projectId: string; costAmount: string; feeDate: string; laborMonth: string
  remark?: string; createTime?: unknown; creatorName?: string
}
export interface ReworkLaborCreate { costAmount: string; feeDate: string; requestId: string; remark?: string }
export interface ReworkLaborRevision { costAmount: string; feeDate: string; expectedAmount: string; expectedFeeDate: string; requestId: string; reason: string }
type RawReworkLabor = Omit<ReworkLaborRecord, 'id' | 'reworkId' | 'projectId'> & { id: unknown; reworkId: unknown; projectId: unknown }
const reworkLabor = (value: RawReworkLabor): ReworkLaborRecord => ({ ...value, id: id(value.id, '返工月度工费读取'), reworkId: id(value.reworkId, '返工月度工费来源读取'), projectId: id(value.projectId, '返工月度工费项目读取') })
export const getReworkLaborPage = async (query: { id: string; pageNo: number; pageSize: number }) => page(await request<RawPage<RawReworkLabor>>({ url: '/project/mobile/rework-record/labor/page', query, businessNode: '返工月度工费读取' }), reworkLabor)
export const createReworkLabor = async (reworkId: string, data: ReworkLaborCreate) => id(await request<unknown>({ url: '/project/mobile/rework-record/labor/create', method: 'POST', query: { id: reworkId }, data, businessNode: '返工月度工费上报', preventDuplicate: true }), '返工月度工费上报')
export const reviseReworkLabor = (factId: string, data: ReworkLaborRevision) => request<boolean>({ url: '/project/mobile/rework-record/labor/revise', method: 'POST', query: { id: factId }, data, businessNode: '返工月度工费更正', preventDuplicate: true })

export interface LatestTechnical { drawingFiles?: Array<{ url: string; name?: string }>; drawingUrl?: string; drawingDescription?: string; technicalRequirement?: string; processRequirement?: string; safetyRequirement?: string }
export const getLatestTechnical = (projectId: string) => request<LatestTechnical | null>({ url: '/project/technical-prepare/latest-by-project', query: { projectId }, businessNode: '最新技术资料读取' })

export const getAcceptancePendingTotal = async (): Promise<number> => {
  const result = await request<{ total: number | string }>({
    url: acceptanceApplicationPageUrl,
    query: { pageNo: 1, pageSize: 1, status: 'submitted' },
    businessNode: '待检验数量读取'
  })
  const raw = result?.total
  const total = typeof raw === 'number' || (typeof raw === 'string' && /^\d+$/.test(raw)) ? Number(raw) : NaN
  if (!Number.isSafeInteger(total) || total < 0) throw new Error('待检验数量读取：返回数量无效')
  return total
}
