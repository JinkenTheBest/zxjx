import { ref, watch, type Ref } from 'vue'
import {
  ProjectOutsourcingOrderApi,
  type ProjectOutsourcingOrderItemVO,
} from '@/api/mobileOutsourcing'
import { failure } from './useOutsourcingRegister'
export function useOrderItems(orderId: Ref<string>) {
  const items = ref<ProjectOutsourcingOrderItemVO[]>([]),
    loading = ref(false),
    error = ref('')
  let generation = 0
  async function load() {
    const token = ++generation
    items.value = []
    error.value = ''
    if (!orderId.value) return
    loading.value = true
    try {
      const order = await ProjectOutsourcingOrderApi.getOrder(orderId.value)
      if (token === generation) items.value = order.items || []
    } catch (e) {
      if (token === generation) error.value = failure(e)
    } finally {
      if (token === generation) loading.value = false
    }
  }
  watch(orderId, load, { immediate: true })
  return { items, loading, error, load }
}
