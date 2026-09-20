import { onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'

export function useIssueOrderItems(orderId: () => string | undefined) {
  const items = ref<ProjectOutsourcingOrderItemVO[]>([])
  const loading = ref(false)
  const error = ref('')
  let generation = 0
  const reload = async () => {
    const current = ++generation
    const id = orderId()
    items.value = []
    error.value = ''
    loading.value = Boolean(id)
    if (!id) return
    try {
      const order = await ProjectOutsourcingOrderApi.getOrder(id)
      if (current === generation) items.value = (order.items ?? []).filter((item) => item.itemRole === 'INPUT')
    } catch (cause) {
      if (current === generation) error.value = cause instanceof Error ? cause.message : '订单明细加载失败，请重试'
    } finally {
      if (current === generation) loading.value = false
    }
  }
  watch(orderId, reload, { immediate: true })
  onBeforeUnmount(() => ++generation)
  const label = (item: ProjectOutsourcingOrderItemVO) =>
    [item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot, item.specModelSnapshot].filter(Boolean).join(' · ')
  return { items, loading, error, reload, label }
}
