/** 页面只展示可理解的业务原因，底层错误保留在日志中。 */
export const warehouseError = (node: string, error: unknown): string => {
  const message = typeof error === 'string' ? error : error instanceof Error ? error.message : ''
  let reason = '服务暂时不可用，请稍后重试'
  const lifecycleReason = /^仓库(?:停用|启停)失败：(库存余额字段缺失，不能确认库存已清零|库存尚未清零|(?:采购入库单|验收入库单|领料单)(?:尚未处理完|状态未知)|仓库当前状态未知|目标状态必须为可用或停用|仓库标识无效)(?: 当前数据没有变化，请根据提示调整后重试。)?$/.exec(message)?.[1]
  if (lifecycleReason) reason = lifecycleReason
  else if (/不存在/.test(message)) reason = '仓库不存在，请刷新列表后重试'
  else if (/无权限|没有权限|没有操作权限|暂时不能进行|开通相应权限|permission|403/i.test(message)) reason = '没有操作权限，请联系管理员'
  else if (/network|failed to fetch|网络/i.test(message)) reason = '网络异常，请检查连接后刷新核对'
  else if (/timeout|超时|等待时间过长/i.test(message)) reason = '请求超时，保存结果暂时无法确认，请刷新核对后重试'
  else if (/仓库名称.*(不能为空|必填)/.test(message)) reason = '请填写仓库名称'
  else if (/仓库名称.*(长度|200)/.test(message)) reason = '仓库名称不能超过200个字符'
  else if (/未确认保存结果/.test(message)) reason = '未确认保存结果，请刷新列表核对后重试'
  console.error(`${node}：${reason}`, error)
  return `${node}：${reason}`
}
