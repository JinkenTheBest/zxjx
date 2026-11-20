import { onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingIssueApi } from '@/api/project/outsourcing/issue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'

export function useIssueOrderItems(orderId: () => string | undefined) {
  const items = ref<ProjectOutsourcingOrderItemVO[]>([])
  const loading = ref(false)
  const error = ref('')
  const productName = ref('')
  const fractionalIds = ref(new Set<string>())
  const fractionalState = ref<'idle' | 'loading' | 'ready' | 'failed'>('idle')
  let generation = 0
  const loadFractionalItems = async (id: string, current: number) => {
    fractionalState.value = 'loading'
    try {
      const ids = await ProjectOutsourcingIssueApi.getFractionalOrderItemIds(id)
      if (current !== generation) return
      if (!Array.isArray(ids) || ids.some(id => typeof id !== 'string' || !/^[1-9]\d*$/.test(id))) {
        throw new Error('服务返回的订单明细编号无效')
      }
      fractionalIds.value = new Set(ids)
      fractionalState.value = 'ready'
    } catch (cause) {
      if (current !== generation) return
      console.error('旧单小数发料核验失败', cause)
      fractionalState.value = 'failed'
    }
  }
  const reload = async () => {
    const current = ++generation
    const id = orderId()
    items.value = []
    fractionalIds.value = new Set()
    fractionalState.value = 'idle'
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
        void loadFractionalItems(id, current)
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
  return { items, loading, error, reload, label, fractionalIds, fractionalState }
}
