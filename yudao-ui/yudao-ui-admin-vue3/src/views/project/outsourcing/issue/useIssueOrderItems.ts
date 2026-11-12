import { onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'

export function useIssueOrderItems(orderId: () => string | undefined) {
  const items = ref<ProjectOutsourcingOrderItemVO[]>([])
  const loading = ref(false)
  const error = ref('')
  const productName = ref('')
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
      if (order.virtualFlow !== true) throw new Error('历史外协单据只读，不能新增或编辑发出记录')
      if (order.orderType !== 'REPAIR') throw new Error('当前仅支持外协维修')
      if (current === generation) {
        items.value = (order.items ?? []).filter((item) => item.itemRole === 'INPUT')
        productName.value = order.productNameSnapshot || '未命名产品'
      }
    } catch (cause) {
      if (current === generation) error.value = cause instanceof Error ? cause.message : '订单明细加载失败，请重试'
    } finally {
      if (current === generation) loading.value = false
    }
  }
  watch(orderId, reload, { immediate: true })
  onBeforeUnmount(() => ++generation)
  const label = (_item: ProjectOutsourcingOrderItemVO) => productName.value
  return { items, loading, error, reload, label }
}
