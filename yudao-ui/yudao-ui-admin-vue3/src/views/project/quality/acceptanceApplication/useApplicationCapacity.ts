import { ref, watch } from 'vue'
import { ProjectAcceptanceApplicationApi, type ProjectAcceptanceApplicationCapacityVO } from '@/api/project/quality/acceptanceApplication'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'

// 仅负责申请容量读取；项目切换后的旧响应不能覆盖当前项目。
export const useApplicationCapacity = (projectId: () => string | undefined, enabled: () => boolean) => {
  const capacity = ref<ProjectAcceptanceApplicationCapacityVO>()
  const loading = ref(false)
  const error = ref('')
  let sequence = 0
  const reload = async () => {
    const current = ++sequence
    const id = projectId()
    capacity.value = undefined
    error.value = ''
    loading.value = false
    if (!enabled() || !id) return
    loading.value = true
    try {
      const response = await ProjectAcceptanceApplicationApi.getAcceptanceApplicationCapacity(id)
      if (current === sequence) capacity.value = response
    } catch (cause) {
      if (current === sequence) error.value = getBusinessErrorMessage(cause, '验收数量读取')
    } finally {
      if (current === sequence) loading.value = false
    }
  }
  watch([projectId, enabled], reload, { immediate: true })
  return { capacity, loading, error, reload }
}
