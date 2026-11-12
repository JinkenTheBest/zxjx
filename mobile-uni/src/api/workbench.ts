import { request } from '@/platform/request'

export interface PageTotal {
  total: number
}

const total = (url: string, businessNode: string, data: Record<string, unknown> = {}) => request<PageTotal>({
  url,
  query: { pageNo: 1, pageSize: 1, ...(data as Record<string, string | number | boolean>) },
  businessNode
})

export const getMyProcessTotal = async (): Promise<PageTotal> => {
  const results = await Promise.all(['unfinished', 'pending'].map(category =>
    total('/project/mobile/process-task/page', '当前工序统计', { category })))
  if (results.some(result => !Number.isSafeInteger(result.total) || result.total < 0)) throw new Error('当前工序统计：服务返回的数量无效')
  const count = results.reduce((sum, result) => sum + result.total, 0)
  if (!Number.isSafeInteger(count)) throw new Error('当前工序统计：合计数量超出有效范围')
  return { total: count }
}
export const getMyWorkReportTotal = () => total('/project/mobile/work-report/page', '报工记录统计')
export const getApprovalTodoTotal = () => total('/project/approval/task/todo-page', '待办审批统计')
export const getPendingHandoverTotal = () => total('/project/mobile/process-handover/page', '交接审核统计', { status: 'pending' })
