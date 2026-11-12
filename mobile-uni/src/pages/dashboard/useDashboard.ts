import { reactive, ref, watch } from 'vue'
import { getDashboardSummary, getDashboardProjectStatus, getDashboardProjectRank, getDashboardReceiptTrend, getDashboardWarningList, getDashboardOverdueProjects, getDashboardCostStructure, type DashboardSummary, type DashboardProjectStatus, type DashboardProjectRank, type DashboardReceiptTrend, type DashboardWarningList, type DashboardOverdue, type DashboardCostStructure } from '@/api/dashboard'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { getSession } from '@/platform/session'
import { authState } from '@/stores/auth'

interface DashboardData {
  summary: DashboardSummary; status: DashboardProjectStatus; rank: DashboardProjectRank
  receipt: DashboardReceiptTrend; warning: DashboardWarningList; overdue: DashboardOverdue; cost: DashboardCostStructure
}
export type DashboardSection = keyof DashboardData
export interface DashboardSectionState<T = unknown> { data?: T; status: 'idle' | 'loading' | 'ready' | 'error'; error: string; updatedAt?: number }
type DashboardStates = { [K in DashboardSection]: DashboardSectionState<DashboardData[K]> }
const requests = { summary: getDashboardSummary, status: getDashboardProjectStatus, rank: getDashboardProjectRank, receipt: getDashboardReceiptTrend, warning: getDashboardWarningList, overdue: getDashboardOverdueProjects, cost: getDashboardCostStructure }
const titles: Record<DashboardSection, string> = { summary: '经营概览', status: '项目分布', rank: '项目进度', receipt: '回款趋势', warning: '物料预警', overdue: '延期项目', cost: '成本构成' }
const keys = Object.keys(requests) as DashboardSection[]
const listFields: Partial<Record<DashboardSection, string>> = { status: 'statusDistributionList', rank: 'rankList', receipt: 'trendList', warning: 'warningList', overdue: 'overdueProjectList', cost: 'costTypeStructureList' }
const assertData = (key: DashboardSection, value: unknown): void => {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('返回结构不完整')
  const record = value as Record<string, unknown>
  const fields = [listFields[key], ...(key === 'cost' && record.sourceTypeStructureList !== undefined ? ['sourceTypeStructureList'] : []), ...(key === 'warning' && record.warningDistributionList !== undefined ? ['warningDistributionList'] : [])].filter(Boolean) as string[]
  if (fields.some(field => !Array.isArray(record[field]) || (record[field] as unknown[]).some(item => !item || typeof item !== 'object' || Array.isArray(item)))) throw new Error('返回列表结构不完整')
  if (key === 'summary' && !Object.prototype.hasOwnProperty.call(record, 'projectCount')) throw new Error('返回摘要结构不完整')
}
const failure = (key: DashboardSection, cause: unknown): string => {
  const message = cause instanceof Error ? cause.message : ''
  if (['返回结构不完整', '返回列表结构不完整', '返回摘要结构不完整'].includes(message)) return `${titles[key]}读取失败：${message}`
  if (message.startsWith('经营驾驶舱') && message.length < 180 && !/[\r\n]|Exception|SQL|stack/i.test(message)) return message
  return `${titles[key]}读取失败：请检查网络或查看权限后重试`
}

export const useDashboard = () => {
  const states = reactive(Object.fromEntries(keys.map(key => [key, { status: 'idle', error: '' }]))) as DashboardStates
  const allowed = ref(false), permissionError = ref('')
  const versions = Object.fromEntries(keys.map(key => [key, 0])) as Record<DashboardSection, number>
  let active = false, disposed = false, pageVersion = 0
  const clear = () => { keys.forEach(key => { versions[key]++; states[key].data = undefined; states[key].status = 'idle'; states[key].error = ''; states[key].updatedAt = undefined }) }
  const permission = () => {
    try { allowed.value = !!getSession().accessToken && decidePermission('project:dashboard:query') === 'allowed'; permissionError.value = '' }
    catch { allowed.value = false; permissionError.value = '经营驾驶舱权限读取失败：请重新登录后重试' }
    if (!allowed.value) clear()
    return allowed.value
  }
  const load = async <K extends DashboardSection>(key: K): Promise<void> => {
    if (!active || disposed || !permission()) return
    const version = ++versions[key], token = getSession().accessToken
    const section = states[key] as DashboardSectionState<DashboardData[K]>
    section.data = undefined; section.status = 'loading'; section.error = ''
    const current = () => {
      if (!active || disposed || version !== versions[key]) return false
      if (token !== getSession().accessToken) { clear(); allowed.value = false; permissionError.value = '经营驾驶舱读取失败：登录状态已变化，请重新进入页面'; return false }
      return permission()
    }
    try {
      const data = await requests[key]()
      if (!current()) return
      assertData(key, data)
      section.data = data as DashboardData[K]; section.status = 'ready'; section.updatedAt = Date.now()
    } catch (cause) {
      if (!current()) return
      section.error = failure(key, cause); section.status = 'error'
    }
  }
  const refresh = async (key?: DashboardSection) => { if (!active || disposed || !permission()) return; await Promise.all((key ? [key] : keys).map(load)) }
  const show = async () => {
    if (disposed) return
    active = true; const version = ++pageVersion
    try { if (await requireSession() && active && !disposed && version === pageVersion) await refresh() }
    catch { if (active && !disposed && version === pageVersion) { clear(); allowed.value = false; permissionError.value = '经营驾驶舱读取失败：请重新登录后重试' } }
  }
  const hide = () => { active = false; pageVersion++; clear() }
  // refreshAuth writes ordinary storage before this queued watcher runs.
  const stop = watch(() => [authState.token, authState.permissions, authState.ready], () => {
    clear()
    if (permission() && active && !disposed) void refresh()
  })
  const dispose = () => { hide(); disposed = true; stop() }
  return { states, allowed, permissionError, refresh, show, hide, dispose }
}
