export const AUTH_ENTRY_PATH = '/pages/login/index?expired=1'

export const navigateTo = (url: string): Promise<void> => new Promise((resolve, reject) => {
  uni.navigateTo({
    url,
    success: () => resolve(),
    fail: () => reject(new Error(`页面跳转：无法打开 ${url}`))
  })
})

export const replaceWith = (url: string): Promise<void> => new Promise((resolve, reject) => {
  uni.redirectTo({
    url,
    success: () => resolve(),
    fail: () => reject(new Error(`页面跳转：无法替换为 ${url}`))
  })
})

export const resetTo = (url: string): Promise<void> => new Promise((resolve, reject) => {
  uni.reLaunch({
    url,
    success: () => resolve(),
    fail: () => reject(new Error(`页面跳转：无法返回入口 ${url}`))
  })
})

export const navigateBack = (delta = 1): Promise<void> => new Promise((resolve, reject) => {
  uni.navigateBack({
    delta,
    success: () => resolve(),
    fail: () => reject(new Error('页面返回：当前页面无法返回'))
  })
})
