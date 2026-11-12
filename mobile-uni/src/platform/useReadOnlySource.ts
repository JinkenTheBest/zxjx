import { watch } from 'vue'
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'
import { authState } from '@/stores/auth'
import { decidePermission } from '@/platform/permissions'

// 来源只读页共用失效边界；普通业务入口保留原加载行为。
export const useReadOnlySource = (enabled: () => boolean, permission: () => string, clear: () => void) => {
  let active = true, disposed = false, revision = 0
  const invalidate = () => { revision++; if (enabled()) clear() }
  watch(() => [authState.token, authState.permissions, authState.ready], invalidate, { flush: 'sync' })
  onHide(() => { active = false; invalidate() })
  onShow(() => { active = true })
  onUnload(() => { disposed = true; active = false; invalidate() })
  const capture = () => {
    const current = revision, token = authState.token
    return () => !enabled() || !disposed && active && current === revision && token === authState.token && decidePermission(permission()) === 'allowed'
  }
  return { capture }
}
