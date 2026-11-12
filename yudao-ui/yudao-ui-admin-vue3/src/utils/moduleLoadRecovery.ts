import { ElMessage } from 'element-plus'
import { useNProgress } from '@/hooks/web/useNProgress'
import { usePageLoading } from '@/hooks/web/usePageLoading'

const retryKey = 'route-module-retry'
let recovering = false

export const reportModuleLoadFailure = (error: unknown) => {
  console.error('页面模块加载失败：', error)
  useNProgress().done()
  usePageLoading().loadDone()
  const message = '页面模块加载失败，请刷新页面重试；仍然失败请联系管理员。'
  const spinner = document.querySelector('.app-loading-item')
  if (spinner) {
    const alert = document.createElement('p')
    alert.setAttribute('role', 'alert')
    alert.textContent = message
    spinner.replaceWith(alert)
  } else {
    ElMessage.error(message)
  }
}

// 路由错误和 Vite 预加载错误共享重试次数，避免两个入口相互触发无限刷新。
export const recoverModuleLoad = (error: unknown, path: string) => {
  if (recovering) return
  recovering = true
  try {
    if (sessionStorage.getItem(retryKey) !== path) {
      sessionStorage.setItem(retryKey, path)
      window.location.assign(path)
      return
    }
  } catch (cause) {
    console.error('记录页面模块重试状态失败，已停止自动刷新：', cause)
  }
  reportModuleLoadFailure(error)
}

export const clearModuleLoadRetry = () => {
  recovering = false
  try {
    sessionStorage.removeItem(retryKey)
  } catch (cause) {
    console.error('清理页面模块重试状态失败：', cause)
  }
}
