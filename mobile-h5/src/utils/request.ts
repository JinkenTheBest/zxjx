import axios, { type AxiosError, type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { showFailToast } from 'vant'

import { TOKEN_KEY } from '@/stores/auth'
import { expireSessionForRequest } from '@/utils/authFailure'
import { clearPermissions } from '@/utils/permissions'

interface CommonResult<T> {
  code: number
  msg: string
  data: T
}

interface RequestOptions {
  url: string
  params?: object
  data?: unknown
}

interface UploadOptions {
  url: string
  file: File
  directory?: string
  onProgress?: (progress: number) => void
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/admin-api',
  timeout: 20000
})

export const TENANT_ID_KEY = 'project_mobile_tenant_id'

service.interceptors.request.use((config) => {
  const token = window.localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  const tenantId = window.localStorage.getItem(TENANT_ID_KEY)
  if (tenantId) {
    config.headers['tenant-id'] = tenantId
  }
  return config
})

const getRequestToken = (config?: AxiosRequestConfig) => {
  const headers = config?.headers as (Record<string, unknown> & {
    get?: (name: string) => unknown
  }) | undefined
  const authorization = headers?.Authorization ?? headers?.authorization ?? headers?.get?.('Authorization')
  return typeof authorization === 'string' && authorization.startsWith('Bearer ')
    ? authorization.slice('Bearer '.length)
    : undefined
}

const expireRequestSession = (requestToken: string | undefined) => expireSessionForRequest(
  requestToken,
  {
    baseUrl: import.meta.env.BASE_URL,
    currentToken: () => window.localStorage.getItem(TOKEN_KEY),
    removeToken: () => {
      window.localStorage.removeItem(TOKEN_KEY)
      window.localStorage.removeItem(TENANT_ID_KEY)
    },
    clearPermissions,
    redirect: (path) => window.location.replace(path)
  }
)

const unwrap = <T>(response: { data: CommonResult<T>, config?: AxiosRequestConfig }) => {
  const body = response.data
  if (body.code === 0) {
    return body.data
  }
  if (body.code === 401) expireRequestSession(getRequestToken(response.config))
  throw new Error(body.msg || '请求失败')
}

const handleError = (error: AxiosError | Error) => {
  const axiosError = axios.isAxiosError(error) ? error : undefined
  if (axiosError?.response?.status === 401) {
    expireRequestSession(getRequestToken(axiosError.config))
  }
  const responseData = axiosError?.response?.data as { msg?: unknown } | undefined
  const message = axiosError && !axiosError.response
    ? '网络异常，请稍后重试'
    : typeof responseData?.msg === 'string' && responseData.msg
    ? responseData.msg
    : error.message || '网络异常，请稍后重试'
  showFailToast(message)
  throw error
}

const send = async <T>(config: AxiosRequestConfig) => {
  try {
    const response = await service.request<CommonResult<T>>(config)
    return unwrap(response)
  } catch (error) {
    return handleError(error as AxiosError | Error)
  }
}

export const request = {
  get: <T>(options: RequestOptions) => {
    return send<T>({ method: 'GET', url: options.url, params: options.params })
  },
  post: <T>(options: RequestOptions) => {
    return send<T>({ method: 'POST', url: options.url, params: options.params, data: options.data })
  },
  put: <T>(options: RequestOptions) => {
    return send<T>({ method: 'PUT', url: options.url, params: options.params, data: options.data })
  },
  delete: <T>(options: RequestOptions) => {
    return send<T>({ method: 'DELETE', url: options.url, params: options.params, data: options.data })
  },
  upload: <T>(options: UploadOptions) => {
    const formData = new FormData()
    formData.append('file', options.file)
    if (options.directory) {
      formData.append('directory', options.directory)
    }
    return send<T>({
      method: 'POST',
      url: options.url,
      data: formData,
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (event) => {
        if (options.onProgress && event.total) {
          options.onProgress(Math.round((event.loaded / event.total) * 100))
        }
      }
    })
  }
}
