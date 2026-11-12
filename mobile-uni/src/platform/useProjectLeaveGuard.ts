import { computed, onScopeDispose, ref, watch, type Ref } from 'vue'
import { onHide, onShow } from '@dcloudio/uni-app'

// #ifdef H5
let activePopState: ((event: PopStateEvent) => void) | undefined
let installed = false
// #endif

/** 必须在 createSSRApp 安装 uni-h5 路由前注册，避免页面先卸载再收到 popstate。 */
export function installProjectLeaveGuard() {
  // #ifdef H5
  if (installed) return
  installed = true
  window.addEventListener('popstate', event => activePopState?.(event), true)
  // #endif
}

/** 项目页内表单与系统返回共用状态；不持久化或自动提交草稿。 */
export function useProjectLeaveGuard(options: {
  editing: Readonly<Ref<boolean>>
  dirty: Readonly<Ref<boolean>>
  backToList: () => Promise<void>
  reportError: (message: string) => void
}) {
  const visible = ref(true)
  const editing = computed(() => visible.value && options.editing.value)
  const dirty = computed(() => visible.value && options.dirty.value)
  onShow(() => { visible.value = true })
  onHide(() => { visible.value = false })
  const report = (message: string, reason?: unknown) => {
    console.error(message, reason)
    options.reportError(message)
  }

  // #ifdef H5
  let position: number | undefined
  let restoring = false
  let restoreTimer: ReturnType<typeof setTimeout> | undefined
  let restoreScheduled: ReturnType<typeof setTimeout> | undefined
  let restoreAttempts = 0
  const clearRestoreTimer = () => {
    clearTimeout(restoreTimer); restoreTimer = undefined
    clearTimeout(restoreScheduled); restoreScheduled = undefined
  }
  const readPosition = (state: unknown): number | undefined => {
    const value = (state as { position?: unknown } | null)?.position
    return typeof value === 'number' && Number.isInteger(value) ? value : undefined
  }
  watch(editing, active => {
    if (active) {
      position = readPosition(window.history.state)
      if (position === undefined) report('项目返回提醒：浏览器历史位置不可用，请使用页面返回按钮')
    }
  }, { immediate: true, flush: 'sync' })
  const onPopState = (event: PopStateEvent) => {
    if (!editing.value && !restoring) return
    const target = readPosition(event.state)
    if (position === undefined || target === undefined) {
      clearRestoreTimer(); restoring = false
      report('项目返回提醒：无法识别浏览器历史位置，系统返回无法拦截')
      return
    }
    // uni-h5 的 history.listen 会先卸载页面，由启动时注册的监听器提前拦截。
    // 不增加/替换历史条目；恢复后再询问，取消时表单和页面栈均保持原样。
    event.stopImmediatePropagation()
    if (target === position) {
      if (!restoring) return
      clearRestoreTimer(); restoring = false
      if (editing.value) void options.backToList()
      return
    }
    if (!restoring) {
      restoring = true; restoreAttempts = 0
      restoreTimer = setTimeout(() => {
        clearRestoreTimer(); restoring = false
        report('项目返回提醒：浏览器未完成返回位置恢复，请勿刷新，先保留填写内容')
      }, 2000)
    }
    // 合并同一轮快速返回；从当前实际位置计算差量，最多恢复三次。
    clearTimeout(restoreScheduled)
    restoreScheduled = setTimeout(() => {
      const current = readPosition(window.history.state)
      if (current === position) return
      if (current === undefined || position === undefined || ++restoreAttempts > 3) {
        clearRestoreTimer(); restoring = false
        report('项目返回提醒：连续返回超出可恢复范围，请先保留填写内容')
        return
      }
      try { window.history.go(position - current) }
      catch (reason) {
        clearRestoreTimer(); restoring = false
        report('项目返回提醒：浏览器拒绝恢复返回位置，请先保留填写内容', reason)
      }
    }, 0)
  }
  const onBeforeUnload = (event: BeforeUnloadEvent) => {
    if (!dirty.value) return
    event.preventDefault()
    event.returnValue = '项目尚未保存'
  }
  activePopState = onPopState
  onShow(() => { activePopState = onPopState })
  watch(dirty, active => {
    if (active) window.addEventListener('beforeunload', onBeforeUnload)
    else window.removeEventListener('beforeunload', onBeforeUnload)
  }, { immediate: true, flush: 'sync' })
  onHide(() => { clearRestoreTimer(); restoring = false; position = undefined })
  onScopeDispose(() => {
    clearRestoreTimer()
    if (activePopState === onPopState) activePopState = undefined
    window.removeEventListener('beforeunload', onBeforeUnload)
  })
  // #endif

  // #ifdef MP-WEIXIN
  watch(dirty, active => {
    if (typeof uni.enableAlertBeforeUnload !== 'function' || typeof uni.disableAlertBeforeUnload !== 'function') {
      if (active) report('项目返回提醒：当前微信版本不支持系统返回询问，请使用页面返回按钮')
      return
    }
    const fail = (reason: unknown) => report(
      active ? '项目返回提醒：开启微信系统返回询问失败，请使用页面返回按钮' : '项目返回提醒：关闭微信系统返回询问失败', reason
    )
    if (active) uni.enableAlertBeforeUnload({ message: '项目尚未保存，离开后本次填写的内容将丢弃，是否继续？', fail })
    else uni.disableAlertBeforeUnload({ fail })
  }, { flush: 'sync' })
  // #endif
}
