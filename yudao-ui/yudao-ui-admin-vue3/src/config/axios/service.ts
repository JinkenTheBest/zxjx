import axios, { AxiosError, AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'

import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import qs from 'qs'
import { config } from '@/config/axios/config'
import {
  getAccessToken,
  getRefreshToken,
  getTenantId,
  getVisitTenantId,
  removeToken,
  setToken
} from '@/utils/auth'
import errorCode from './errorCode'

import { resetRouter } from '@/router'
import { deleteUserCache } from '@/hooks/web/useCache'
import { ApiEncrypt } from '@/utils/encrypt'
import { getBusinessErrorMessage, getSessionExpiredMessage } from './businessError.mjs'

const tenantEnable = import.meta.env.VITE_APP_TENANT_ENABLE
const { result_code, base_url, request_timeout } = config

// 需要忽略的提示。忽略后，自动 Promise.reject('error')
const ignoreMsgs = [
  '无效的刷新令牌', // 刷新令牌被删除时，不用提示
  '刷新令牌已过期' // 使用刷新令牌，刷新获取新的访问令牌时，结果因为过期失败，此时需要忽略。否则，会导致继续 401，无法跳转到登出界面
]
// 是否显示重新登录
export const isRelogin = { show: false }
// Axios 无感知刷新令牌，参考 https://www.dashingdog.cn/article/11 与 https://segmentfault.com/a/1190000020210980 实现
// 请求队列
let requestList: Array<{
  resolve: () => void
  reject: (error: unknown) => void
}> = []
// 是否正在刷新中
let isRefreshToken = false
const replayedRequestKey = '__authReplayedRequest'
// 请求白名单，无须 token 的接口
const whiteList: string[] = ['/login', '/refresh-token']

// 创建axios实例
const service: AxiosInstance = axios.create({
  baseURL: base_url, // api 的 base_url
  timeout: request_timeout, // 请求超时时间
  withCredentials: false, // 禁用 Cookie 等信息
  // 自定义参数序列化函数
  paramsSerializer: (params) => {
    return qs.stringify(params, { allowDots: true })
  }
})

const normalizeFailure = (cause: unknown, action = '本次操作'): Error => {
  const message = getBusinessErrorMessage(cause, action)
  const failure = cause instanceof Error ? cause : new Error(message)
  const response = (failure as AxiosError<{ msg?: unknown; message?: unknown }>).response
  console.error('请求失败原始原因：', failure.message, response?.data?.msg || response?.data?.message)
  failure.message = message
  if (response?.data && typeof response.data === 'object' && !Array.isArray(response.data)) {
    response.data.msg = message
    if ('message' in response.data) response.data.message = message
  }
  return failure
}

// request拦截器
service.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    // 是否需要设置 token；命中白名单的接口（如 /login）不带 token
    let isToken = (config!.headers || {}).isToken !== false
    if (isToken && whiteList.some((v) => config.url?.includes(v))) {
      isToken = false
    }
    if (getAccessToken() && isToken) {
      config.headers.Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义 token
    }
    // 设置租户
    if (tenantEnable && tenantEnable === 'true') {
      const tenantId = getTenantId()
      if (tenantId) config.headers['tenant-id'] = tenantId
      // 只有登录时，才设置 visit-tenant-id 访问租户
      const visitTenantId = getVisitTenantId()
      if (config.headers.Authorization && visitTenantId) {
        config.headers['visit-tenant-id'] = visitTenantId
      }
    }
    const method = config.method?.toUpperCase()
    // 防止 GET 请求缓存
    if (method === 'GET') {
      config.headers['Cache-Control'] = 'no-cache'
      config.headers['Pragma'] = 'no-cache'
    }
    // 自定义参数序列化函数
    else if (method === 'POST') {
      const contentType = config.headers['Content-Type'] || config.headers['content-type']
      if (contentType === 'application/x-www-form-urlencoded') {
        if (config.data && typeof config.data !== 'string') {
          config.data = qs.stringify(config.data)
        }
      }
    }
    // 是否 API 加密
    if ((config!.headers || {}).isEncrypt && !(config!.headers || {}).isEncrypted) {
      try {
        // 加密请求数据
        if (config.data) {
          config.data = ApiEncrypt.encryptRequest(config.data)
          // 设置加密标识头
          config.headers[ApiEncrypt.getEncryptHeader()] = 'true'
        }
      } catch (error) {
        console.error('请求数据加密失败:', error)
        throw new Error('请求数据处理失败：加密未完成，请重试')
      }
    }
    return config
  },
  (error: AxiosError) => {
    // Do something with request error
    return Promise.reject(normalizeFailure(error, '发送请求'))
  }
)

// response 拦截器
service.interceptors.response.use(
  async (response: AxiosResponse<any>) => {
    try {
      let { data } = response
      const config = response.config
      const suppressBusinessError = Boolean((config as any).suppressBusinessError)
      if (!data) {
        // 返回“[HTTP]请求没有返回值”;
        throw new Error('服务响应读取失败：未收到响应数据，请重试')
      }

      // 检查是否需要解密响应数据
      const encryptHeader = ApiEncrypt.getEncryptHeader()
      const isEncryptResponse =
        response.headers[encryptHeader] === 'true' ||
        response.headers[encryptHeader.toLowerCase()] === 'true'
      if (isEncryptResponse && typeof data === 'string') {
        try {
          // 解密响应数据
          data = ApiEncrypt.decryptResponse(data)
        } catch (error) {
          console.error('响应数据解密失败:', error)
          throw new Error('服务响应读取失败：解密未完成，请重试')
        }
      }

      // 未设置状态码则默认成功状态
      // 二进制数据则直接返回，例如说 Excel 导出
      if (
        response.request.responseType === 'blob' ||
        response.request.responseType === 'arraybuffer'
      ) {
        // 注意：如果导出的响应为 json，说明可能失败了，不直接返回进行下载
        if (response.data.type !== 'application/json') {
          return response.data
        }
        data = await new Response(response.data).json()
      }
      const code = data.code ?? result_code
      // 获取错误信息
      const msg = data.msg || errorCode[code] || errorCode['default']
      if (code !== 0 && code !== 200) console.error('业务请求失败：', msg)
      if (ignoreMsgs.indexOf(msg) !== -1) {
        // 如果是忽略的错误码，直接返回 msg 异常
        return Promise.reject(msg)
      } else if (code === 401) {
        if ((config as any)[replayedRequestKey]) {
          return await handleAuthorized()
        }
        // 如果未认证，并且未进行刷新令牌，说明可能是访问令牌过期了
        if (!isRefreshToken) {
          const failedAccessToken = getAccessToken()
          const failedRefreshToken = getRefreshToken()
          isRefreshToken = true
          try {
            // 1. 如果获取不到刷新令牌，则只能执行登出操作
            if (!getRefreshToken()) {
              return await handleAuthorized(failedAccessToken)
            }
            // 2. 进行刷新访问令牌
            const refreshTokenRes = await refreshToken()
            if (
              getAccessToken() !== failedAccessToken ||
              getRefreshToken() !== failedRefreshToken
            ) {
              throw new Error('认证会话已切换，终止旧请求')
            }
            // 2.1 刷新成功，则回放队列的请求 + 当前请求
            setToken(refreshTokenRes.data.data)
            config.headers!.Authorization = 'Bearer ' + getAccessToken()
            const queuedRequests = requestList
            requestList = []
            queuedRequests.forEach(({ resolve }) => {
              resolve()
            })
            ;(config as any)[replayedRequestKey] = true
            if ((config!.headers || {}).isEncrypt) {
              (config!.headers || {}).isEncrypted = true
            }
            return service(config)
          } catch (error) {
            const refreshError = normalizeFailure(error, '刷新登录状态')
            const queuedRequests = requestList
            requestList = []
            queuedRequests.forEach(({ reject }) => {
              reject(refreshError)
            })
            if (
              getAccessToken() !== failedAccessToken ||
              getRefreshToken() !== failedRefreshToken
            ) {
              return Promise.reject(refreshError)
            }
            // 提示是否要登出。即不回放当前请求！不然会形成递归
            return await handleAuthorized(failedAccessToken)
          } finally {
            requestList = []
            isRefreshToken = false
          }
        } else {
          // 添加到队列，等待刷新获取到新的令牌
          return new Promise((resolve, reject) => {
            requestList.push({
              resolve: () => {
                ;(config as any)[replayedRequestKey] = true
                config.headers!.Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义token 请根据实际情况自行修改
                resolve(service(config))
              },
              reject
            })
          })
        }
      } else if (code === 500) {
        const businessMessage = getBusinessErrorMessage(msg)
        if (!suppressBusinessError) ElMessage.error(businessMessage)
        return Promise.reject(new Error(businessMessage))
      } else if (code === 901) {
        const businessMessage = getBusinessErrorMessage(msg)
        if (!suppressBusinessError) ElMessage.error(businessMessage)
        return Promise.reject(new Error(businessMessage))
      } else if (code !== 0 && code !== 200) {
        if (msg === '无效的刷新令牌') {
          // hard coding：忽略这个提示，直接登出
          console.log(msg)
          return handleAuthorized()
        }
        const businessMessage = getBusinessErrorMessage(msg, undefined, code)
        if (!suppressBusinessError) {
          ElNotification.error({ title: '操作未完成', message: businessMessage })
        }
        return Promise.reject(Object.assign(new Error(businessMessage), { code }))
      } else {
        return data
      }
    } catch (cause) {
      throw normalizeFailure(cause, '读取服务响应')
    }
  },
  (error: AxiosError) => {
    const failure = normalizeFailure(error)
    if (!(error.config as any)?.suppressBusinessError) {
      ElMessage.error(failure.message)
    }
    return Promise.reject(failure)
  }
)

const refreshToken = async () => {
  axios.defaults.headers.common['tenant-id'] = getTenantId()
  return await axios.post(base_url + '/system/auth/refresh-token?refreshToken=' + getRefreshToken())
}
const handleAuthorized = (failedAccessToken = getAccessToken()) => {
  const sessionExpiredMessage = getSessionExpiredMessage()
  if (!isRelogin.show) {
    // 如果已经到登录页面则不进行弹窗提示
    if (!window.location.href.includes('login')) {
      isRelogin.show = true
      ElMessageBox.confirm(sessionExpiredMessage, '请重新登录', {
        showCancelButton: false,
        closeOnClickModal: false,
        showClose: false,
        closeOnPressEscape: false,
        confirmButtonText: '重新登录',
        type: 'warning'
      }).then(() => {
        if (getAccessToken() !== failedAccessToken) {
          isRelogin.show = false
          return
        }
        resetRouter() // 重置静态路由表
        deleteUserCache() // 删除用户缓存
        removeToken()
        isRelogin.show = false
        // 干掉token后再走一次路由让它过router.beforeEach的校验
        window.location.href = window.location.href
      })
    }
  }
  return Promise.reject(new Error(sessionExpiredMessage))
}
export { service }
