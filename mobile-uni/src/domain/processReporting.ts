/** 使用服务端剩余数量判断报满，避免进度四舍五入为100%时提前完成。 */
export const canFinishProcess = (task: { status?: string; remainingQty?: string; quantitySummaryError?: string }): boolean =>
  task.status === 'in_progress' && !task.quantitySummaryError
  && task.remainingQty != null && /^0(?:\.0+)?$/.test(String(task.remainingQty).trim())
