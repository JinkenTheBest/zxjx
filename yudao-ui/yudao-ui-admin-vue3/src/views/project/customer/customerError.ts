/** 客户页面只展示已知业务原因，底层错误仅供日志排查。 */
export const customerError = (node: string, error: unknown): string => {
  const message = typeof error === 'string' ? error : error instanceof Error ? error.message : ''
  let reason = '服务暂时不可用，请稍后重试'
  if (/客户.*(已存在|重复)|同名客户/.test(message)) reason = '客户名称已存在，请修改名称后重试'
  else if (/不存在/.test(message)) reason = '客户不存在，请刷新列表后重试'
  else if (/无权限|没有权限|permission|403/i.test(message)) reason = '没有操作权限，请联系管理员'
  else if (/network|failed to fetch/i.test(message)) reason = '网络异常，请检查连接后重试'
  else if (/timeout|超时/i.test(message)) reason = '请求超时，请刷新核对后重试'
  console.error(`${node}：${reason}`, error)
  return `${node}：${reason}`
}
