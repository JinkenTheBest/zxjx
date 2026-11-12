import { AUTH_ENTRY_PATH, resetTo } from './navigation'
import { buildSessionHeaders, clearSession, getSession } from './session'

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://127.0.0.1:48080/admin-api').replace(/\/$/, '')
const pendingRequests = new Set<string>()

export type RequestMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

export interface ApiEnvelope<T> {
  code: number
  data: T
  msg?: string
}

export interface BusinessRequestOptions {
  url: string
  method?: RequestMethod
  data?: unknown
  query?: Record<string, string | number | boolean | undefined>
  header?: Record<string, string>
  businessNode: string
  preventDuplicate?: boolean
}

const chineseErrorMessage = (value: string): string => {
  value = typeof value === 'string' ? value.trim() : ''
  const fields: Record<string, string> = {
    'applicant department': '申请部门', 'applicant user': '申请人', applicant: '申请人',
    'material requisition number': '领料单号', 'requisition number': '领料单号', 'requisition items': '领料明细',
    material: '物料', quantity: '数量', warehouse: '仓库', project: '项目',
    name: '名称', username: '账号', password: '密码', user: '用户', department: '部门',
    amount: '金额', code: '编码', reason: '原因', 'request body': '请求内容'
  }
  if (/\b(?:java\.|javax\.|Exception|TypeError|SyntaxError|Traceback)|\bat\s+[\w$]+\./i.test(value)) return '处理异常，请联系管理员核对原因'
  if (/network error|failed to fetch/i.test(value)) return '网络连接异常，请检查网络连接后重试'
  if (/timeout|timed out/i.test(value)) return '请求超时，请刷新核对操作结果后重试'
  if (/permission|access denied|forbidden/i.test(value)) return '没有操作权限，请联系管理员'
  const message = value
    .replace(/[，。；;]?\s*当前数据没有变化[，。]?\s*(?:请根据提示调整后重试[。！!]?)?/g, '')
    .replace(/[，。；;]?\s*请根据提示调整后重试[。！!]?/g, '')
    .replace(/\b([a-z][a-z ]*?)\s+(?:cannot|must not|may not)\s+be\s+(?:empty|blank|null)[.!]?/gi,
      (_match, field: string) => `${fields[field.trim().toLowerCase()] || '必填信息'}不能为空`)
    .replace(/\bAI\b/g, '智能分析').replace(/\bID\b/g, '编号').replace(/\brequest body\b/gi, '请求内容').trim()
  if (message && /[\u3400-\u9fff]/.test(message) && !/[a-z]/i.test(message)) return message
  if (/invalid|validation|parameter|must be|out of (?:range|bounds)/i.test(value)) return '填写内容不符合要求，请检查必填项、格式和数值范围'
  return '服务响应异常，请联系管理员核对原因'
}

export class BusinessRequestError extends Error {
  constructor(
    public readonly businessNode: string,
    message: string,
    public readonly code?: number
  ) {
    super(`${chineseErrorMessage(businessNode)}：${chineseErrorMessage(message)}`)
    this.name = 'BusinessRequestError'
  }
}

const buildUrl = (url: string): string => url.startsWith('http://') || url.startsWith('https://')
  ? url
  : `${API_BASE_URL}/${url.replace(/^\//, '')}`

export const apiUrl = (url: string): string => buildUrl(url)

const appendQuery = (url: string, query?: BusinessRequestOptions['query']): string => {
  if (!query) return url
  const values = Object.entries(query)
    .filter((entry): entry is [string, string | number | boolean] => entry[1] !== undefined)
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
  if (!values.length) return url
  return `${url}${url.includes('?') ? '&' : '?'}${values.join('&')}`
}

const duplicateKey = (options: BusinessRequestOptions): string => [
  options.method || 'GET',
  options.url,
  JSON.stringify(options.query ?? null),
  JSON.stringify(options.data ?? null)
].join('|')

const isEnvelope = <T>(value: unknown): value is ApiEnvelope<T> => {
  if (!value || typeof value !== 'object') return false
  return typeof (value as { code?: unknown }).code === 'number'
}

let expiringSession: Promise<void> | undefined
const expireSession = async (requestToken: string): Promise<void> => {
  // 旧账号的延迟响应不能清除后来登录的新会话；未登录请求保留原错误。
  if (getSession().accessToken && getSession().accessToken !== requestToken) return
  if (expiringSession) return expiringSession
  if (!requestToken || !getSession().accessToken) return
  clearSession()
  expiringSession = resetTo(AUTH_ENTRY_PATH).catch((error) => {
    console.error('登录校验：会话失效后返回入口失败', error)
  }).finally(() => { expiringSession = undefined })
  return expiringSession
}

export const request = async <T>(options: BusinessRequestOptions): Promise<T> => {
  const key = options.preventDuplicate ? duplicateKey(options) : ''
  if (key && pendingRequests.has(key)) {
    throw new BusinessRequestError(options.businessNode, '请求正在处理中，请勿重复提交')
  }
  if (key) pendingRequests.add(key)
  const requestToken = getSession().accessToken

  try {
    const response = await new Promise<UniApp.RequestSuccessCallbackResult>((resolve, reject) => {
      uni.request({
        url: appendQuery(buildUrl(options.url), options.query),
        method: options.method || 'GET',
        data: options.data as string | AnyObject | ArrayBuffer | undefined,
        header: {
          ...buildSessionHeaders(),
          ...options.header
        },
        success: resolve,
        fail: () => reject(new BusinessRequestError(options.businessNode, '网络连接失败，请稍后重试'))
      })
    })

    if (response.statusCode === 401) {
      await expireSession(requestToken)
      throw new BusinessRequestError(options.businessNode, '登录状态已失效，请重新登录', 401)
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw new BusinessRequestError(options.businessNode, `服务响应异常（${response.statusCode}）`, response.statusCode)
    }
    if (!isEnvelope<T>(response.data)) {
      throw new BusinessRequestError(options.businessNode, '服务返回格式无效')
    }
    if (response.data.code !== 0) {
      if (response.data.code === 401) {
        await expireSession(requestToken)
        throw new BusinessRequestError(options.businessNode, '登录状态已失效，请重新登录', 401)
      }
      console.error(`${options.businessNode}失败：`, response.data.msg)
      throw new BusinessRequestError(options.businessNode, response.data.msg || '业务处理失败', response.data.code)
    }
    return response.data.data
  } finally {
    if (key) pendingRequests.delete(key)
  }
}

export const showBusinessError = (error: unknown, fallbackNode: string): void => {
  const rawMessage = error instanceof Error ? error.message : typeof error === 'string' ? error : '操作失败，请稍后重试'
  const message = error instanceof BusinessRequestError ? error.message
    : `${chineseErrorMessage(fallbackNode)}：${chineseErrorMessage(rawMessage)}`
  if (!(error instanceof BusinessRequestError)) console.error(`${fallbackNode}失败：`, rawMessage)
  uni.showToast({ title: message, icon: 'none', duration: 3000 })
}
