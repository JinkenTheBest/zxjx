const technicalPattern = /\b(?:API|HTTP|ID|SQL|JSON|token|timeout|status\s*code)\b|接口|数据库|状态码|字段名|参数异常|调用失败/i

const stackPattern = /\b(?:java\.|javax\.|org\.springframework\.|TypeError|SyntaxError|Exception|Traceback)|\bat\s+[\w$]+\.|\b(?:select\s+.+\s+from|insert\s+into|update\s+.+\s+set)\b/i
const outsourcingQuantityExceeded = 1050402020
const issueQuantityMessage = /^外协发出确认失败：发出明细第 [1-9]\d* 行（[^\r\n\u2028\u2029]+），填写 \d+(?:\.\d+)?，剩余可发 -?\d+(?:\.\d+)?$/
const validationFields = {
  'applicant department': '申请部门', 'applicant user': '申请人', applicant: '申请人',
  'material requisition number': '领料单号', 'requisition number': '领料单号', 'requisition items': '领料明细',
  material: '物料', quantity: '数量', warehouse: '仓库', project: '项目',
  name: '名称', username: '账号', password: '密码', user: '用户', department: '部门',
  amount: '金额', code: '编码', reason: '原因', 'request body': '请求内容'
}

const readMessage = (error) => {
  const value = typeof error === 'string' ? error : error?.response?.data?.msg || error?.response?.data?.message || error?.message
  return typeof value === 'string' ? value.trim() : ''
}

export const isTechnicalMessage = (message = '') => technicalPattern.test(String(message))

export const getBusinessErrorMessage = (error, action = '本次操作', code) => {
  const rawMessage = readMessage(error)
  // 超量提示中的产品名可以含英文及型号。仅保留与服务端错误码和模板匹配的消息。
  if (code === outsourcingQuantityExceeded && issueQuantityMessage.test(rawMessage)) return rawMessage
  const actionLabel = typeof action === 'string' && /[\u3400-\u9fff]/.test(action) && !/[a-z]/i.test(action) ? action : '本次操作'
  const failed = (reason) => `${actionLabel}失败：${reason}`
  if (stackPattern.test(rawMessage)) return failed('处理异常，请联系管理员核对原因')
  if (/network error|failed to fetch|err_network/i.test(rawMessage)) return failed('网络连接异常，请检查网络连接后重试')
  if (/timeout|timed out|etimedout/i.test(rawMessage)) return failed('请求超时，请刷新核对操作结果后重试')
  if (/permission|access denied|forbidden|status code 403/i.test(rawMessage)) return failed('没有操作权限，请联系管理员')
  if (/unauthorized|status code 401/i.test(rawMessage)) return '登录状态已失效，请重新登录'
  if (/not found|status code 404/i.test(rawMessage)) return failed('请求的内容不存在，请刷新后核对')
  if (/\b(?:HTTP|SQL|JSON)\b|status\s*code/i.test(rawMessage)) return failed('服务响应异常，请稍后重试')

  const message = rawMessage
    .replace(/[，。；;]?\s*当前数据没有变化[，。]?\s*(?:请根据提示调整后重试[。！!]?)?/g, '')
    .replace(/[，。；;]?\s*请根据提示调整后重试[。！!]?/g, '')
    .replace(/\b([a-z][a-z ]*?)\s+(?:cannot|must not|may not)\s+be\s+(?:empty|blank|null)[.!]?/gi,
      (_match, field) => `${validationFields[field.trim().toLowerCase()] || '必填信息'}不能为空`)
    .replace(/\bQwen\b/gi, '千问')
    .replace(/\bAPI\s+Key\b/gi, '访问密钥')
    .replace(/\bAPI\s+Host\b/gi, '服务地址')
    .replace(/\bAI\b/g, '智能分析')
    .replace(/\bID\b/g, '编号')
    .replace(/\brequest body\b/gi, '请求内容')
    .replace(/^请求参数不正确:\s*/, '请求参数不正确：')
    .trim()
  if (message && /[\u3400-\u9fff]/.test(message) && !/[a-z]/i.test(message)) return message
  if (/invalid|validation|parameter|must be|out of (?:range|bounds)/i.test(rawMessage)) return failed('填写内容不符合要求，请检查必填项、格式和数值范围')
  return failed('处理异常，请联系管理员核对原因')
}

export const getSessionExpiredMessage = () =>
  '登录状态已失效，未提交的内容可能尚未保存。请重新登录后继续处理。'
