export const getReportQuantityIssue = (task: {
  targetQty?: string
  reportedQty?: string
  remainingQty?: string
  quantitySummaryError?: string
}): string => {
  if (task.quantitySummaryError)
    return task.quantitySummaryError.replace(/^数量报工失败[：:]\s*/, '')
  if (task.targetQty == null || task.reportedQty == null || task.remainingQty == null)
    return '工序数量信息不完整，请核实工序目标及历史报工'
  return ''
}

/** 使用服务端剩余数量判断报满，避免进度四舍五入为100%时提前完成。 */
export const canFinishProcess = (task: { status?: string; remainingQty?: string; quantitySummaryError?: string }): boolean =>
  task.status === 'in_progress' && !task.quantitySummaryError
  && task.remainingQty != null && /^0(?:\.0+)?$/.test(String(task.remainingQty).trim())
