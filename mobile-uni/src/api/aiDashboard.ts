import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'

export type AiSectionKey = 'project-summary' | 'cost-risk' | 'inventory-warning' | 'expense-anomaly' | 'management-advice'
export interface AiMetric { label: string; value: string | number | null }
export interface AiFinding { id?: string; title?: string; detail?: string; level?: string; metrics?: AiMetric[]; sourceCount?: number }
export interface AiSection { key: AiSectionKey; title?: string; status?: string; summary?: string; metrics?: AiMetric[]; findings?: AiFinding[]; sourceCount?: number }
export interface AiDashboard {
  runId?: string
  status: string
  generatedAt?: string
  scopeLabel?: string
  ruleVersions?: Record<string, string>
  errorMessage?: string
  sections?: AiSection[]
}
export interface AiSource { id: string; findingId: string; sourceType?: string; sourceNo?: string; projectId?: string; projectCode?: string; projectName?: string; label?: string; value?: string | number; capturedAt?: string }
export interface AiEvidenceKey { runId: string; sectionKey: AiSectionKey; findingId: string }
export interface AiSourceQuery extends AiEvidenceKey { pageNo: number; pageSize: number }
export interface AiSourcePage { list: AiSource[]; total: number }
const sectionKeys: AiSectionKey[] = ['project-summary', 'cost-risk', 'inventory-warning', 'expense-anomaly', 'management-advice']
const validMetrics = (value: unknown) => value === undefined || Array.isArray(value) && value.every(item => item && typeof item.label === 'string' && (item.value == null || typeof item.value === 'string' || typeof item.value === 'number'))
const validCount = (value: unknown) => value === undefined || typeof value === 'number' && Number.isSafeInteger(value) && value >= 0

export const AiDashboardApi = {
  latest: async (): Promise<AiDashboard | null> => {
    const result = await request<AiDashboard | null>({ url: '/project/ai/dashboard/latest', businessNode: 'AI分析读取' })
    if (result === null) return null
    if (!result || typeof result.status !== 'string' || result.sections !== undefined && (!Array.isArray(result.sections) || result.sections.some(section => !section || !sectionKeys.includes(section.key) || !validMetrics(section.metrics) || !validCount(section.sourceCount) || section.findings !== undefined && (!Array.isArray(section.findings) || section.findings.some(finding => !finding || !validMetrics(finding.metrics) || !validCount(finding.sourceCount)))))) {
      throw new Error('AI分析读取：服务返回的分析结构无效')
    }
    const runId = result.runId
    if (runId !== undefined && !normalizeLongId(runId)) throw new Error('AI分析读取：运行标识无效')
    return { ...result, runId: runId === undefined ? undefined : normalizeLongId(runId) }
  },
  sources: async (query: AiSourceQuery): Promise<AiSourcePage> => {
    const runId = normalizeLongId(query.runId)
    if (!runId || !sectionKeys.includes(query.sectionKey) || typeof query.findingId !== 'string' || !query.findingId.trim()) throw new Error('业务依据读取：关联标识无效')
    if (!Number.isSafeInteger(query.pageNo) || query.pageNo < 1 || !Number.isSafeInteger(query.pageSize) || query.pageSize < 1) throw new Error('业务依据读取：分页参数无效')
    const result = await request<AiSourcePage>({ url: '/project/ai/dashboard/source/page', query: { ...query, runId }, businessNode: '业务依据读取' })
    if (!result || !Array.isArray(result.list) || !Number.isSafeInteger(result.total) || result.total < 0 || result.list.some(row => !row || typeof row.id !== 'string' || !row.id.startsWith(`${runId}:${query.findingId}:`) || row.findingId !== query.findingId)) throw new Error('业务依据读取：服务返回的明细结构或关联无效')
    return result
  }
}
