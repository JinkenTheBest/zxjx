import { createSharedComposable } from '@vueuse/core'
import { computed, onScopeDispose, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ProjectApprovalApi, APPROVAL_TASK_CHANGED } from '@/api/project/approval'
import { useEmitt } from '@/hooks/web/useEmitt'
import { useUserStore } from '@/store/modules/user'

export const useApprovalTodoBadge = createSharedComposable(() => {
  const userStore = useUserStore()
  const route = useRoute()
  const { emitter } = useEmitt()
  const count = ref<number>()
  const failed = ref(false)
  const description = computed(() => failed.value ? '待我审批数量暂不可用，稍后自动更新' : `待我审批 ${count.value} 项`)
  let sequence = 0
  let loading = false
  let refreshQueued = false

  const refresh = async () => {
    if (!userStore.getUser.id || document.hidden) return
    if (loading) {
      refreshQueued = true
      return
    }
    const requestSequence = ++sequence
    loading = true
    try {
      const result = await ProjectApprovalApi.getTodoPage({ pageNo: 1, pageSize: 1 })
      if (requestSequence !== sequence) return
      const raw = result?.total
      const total = typeof raw === 'number' || (typeof raw === 'string' && /^\d+$/.test(raw)) ? Number(raw) : NaN
      if (!Number.isSafeInteger(total) || total < 0) throw new Error('待我审批数量无效')
      count.value = total
      failed.value = false
    } catch {
      if (requestSequence === sequence) failed.value = true
    } finally {
      if (requestSequence === sequence) {
        loading = false
        if (refreshQueued) {
          refreshQueued = false
          void refresh()
        }
      }
    }
  }

  const requestRefresh = () => void refresh()
  watch(() => userStore.getUser.id, () => {
    sequence++
    loading = false
    refreshQueued = false
    count.value = undefined
    failed.value = false
    requestRefresh()
  }, { immediate: true })
  watch(() => route.fullPath, requestRefresh)
  emitter.on(APPROVAL_TASK_CHANGED, requestRefresh)
  window.addEventListener('focus', requestRefresh)
  document.addEventListener('visibilitychange', requestRefresh)
  const timer = setInterval(requestRefresh, 30000)

  onScopeDispose(() => {
    sequence++
    clearInterval(timer)
    emitter.off(APPROVAL_TASK_CHANGED, requestRefresh)
    window.removeEventListener('focus', requestRefresh)
    document.removeEventListener('visibilitychange', requestRefresh)
  })

  return { count, failed, description }
})
