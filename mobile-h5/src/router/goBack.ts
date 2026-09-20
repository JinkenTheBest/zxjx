import type { Router } from 'vue-router'

// 直接打开或从登录页进入时，避免返回空页面或登录页。
export function goBack(router: Router) {
  const previous = router.options.history.state.back
  if (typeof previous === 'string' && previous.startsWith('/') && !previous.startsWith('//')) {
    const target = router.resolve(previous)
    if (target.matched.length && target.path !== '/login' && target.fullPath !== router.currentRoute.value.fullPath) {
      router.back()
      return
    }
  }
  void router.replace('/home')
}
