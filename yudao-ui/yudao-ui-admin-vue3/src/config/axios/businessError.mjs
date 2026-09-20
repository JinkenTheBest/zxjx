const technicalPattern = /\b(?:API|HTTP|ID|SQL|JSON|token|timeout|status\s*code)\b|接口|数据库|状态码|字段名|参数异常|调用失败/i

const readMessage = (error) => {
  if (typeof error === 'string') return error
  return error?.response?.data?.msg || error?.message || ''
}

export const isTechnicalMessage = (message = '') => technicalPattern.test(String(message))

export const getBusinessErrorMessage = (error, action = '本次操作') => {
  const rawMessage = readMessage(error)
  const normalized = rawMessage.toLowerCase()

  if (rawMessage === '技术准备未完成') return rawMessage

  if (/^Qwen (?:向量|对话)服务验证失败：/.test(rawMessage)) {
    return rawMessage
  }

  if (rawMessage.includes('当前数据没有变化') || rawMessage.includes('请刷新后重试')) {
    return rawMessage
  }

  if (normalized.includes('network error') || normalized.includes('failed to fetch')) {
    return `${action}未完成，当前数据没有变化。请检查网络连接后重试。`
  }
  if (normalized.includes('timeout')) {
    return `${action}等待时间过长，当前数据是否更新暂时无法确认。请刷新页面核对后再试。`
  }
  if (normalized.includes('permission') || rawMessage.includes('无权限')) {
    return `您暂时不能进行${action}，当前数据没有变化。如需处理，请联系管理员开通相应权限。`
  }
  if (rawMessage && !isTechnicalMessage(rawMessage)) {
    return `${rawMessage} 当前数据没有变化，请根据提示调整后重试。`
  }
  return `${action}未完成，当前数据没有变化。请稍后重试；如多次出现，请联系管理员协助处理。`
}

export const getSessionExpiredMessage = () =>
  '登录状态已失效，未提交的内容可能尚未保存。请重新登录后继续处理。'
