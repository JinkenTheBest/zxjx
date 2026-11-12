import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderVO, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'

import type { ProjectOutsourcingReceiptItemReqVO } from '@/api/project/outsourcing/receipt'
import { isPositiveQuantity } from './quantity'

export interface ReceiptLine {
  key: string
  orderItemId: string
  quantity: string
}
export function useSimpleReceipt(props: { orderId?: string; initialItems: ProjectOutsourcingReceiptItemReqVO[] }) {
  const order = ref<ProjectOutsourcingOrderVO>()
  const receiving = ref<ReceiptLine[]>([])
  const returns = ref<ReceiptLine[]>([])
  const showReturns = ref(false)
  const loading = ref(false)
  const error = ref('')
  let generation = 0
  let rowNumber = 0
  const inputs = computed(() => (order.value?.items ?? []).filter(x => x.itemRole === 'INPUT'))
  const repair = computed(() => order.value?.orderType === 'REPAIR')
  const activeReceiving = computed(() => receiving.value.filter(x => isPositiveQuantity(x.quantity)))
  const name = (id: string) => {
    let item = order.value?.items?.find(x => String(x.id) === id)
    if (repair.value && item?.returnOfItemId) item = order.value?.items?.find(x => String(x.id) === String(item?.returnOfItemId)) || item
    if (order.value?.virtualFlow) return order.value.productNameSnapshot || '未命名产品'
    return [item?.materialNameSnapshot || '历史产品', item?.materialCodeSnapshot, item?.specModelSnapshot].filter(Boolean).join(' · ')
  }
  const planned = (id: string) => order.value?.items?.find(x => String(x.id) === id)?.plannedQuantity || '—'
  const newLine = (item: ProjectOutsourcingOrderItemVO, existing?: ProjectOutsourcingReceiptItemReqVO): ReceiptLine => ({
    key: String(++rowNumber), orderItemId: String(item.id), quantity: existing ? String(existing.quantity) : ''
  })
  const load = async () => {
    const current = ++generation
    loading.value = Boolean(props.orderId)
    error.value = ''
    order.value = undefined
    receiving.value = []
    returns.value = []
    showReturns.value = false
    if (!props.orderId) return
    try {
      const data = await ProjectOutsourcingOrderApi.getOrder(String(props.orderId))
      if (current !== generation) return
      if (data.virtualFlow !== true) throw new Error('历史外协单据只读，不能新增或编辑返回记录')
      if (data.orderType !== 'REPAIR') throw new Error('当前仅支持外协维修')
      const items = data.items ?? []
      const type = 'REPAIRED_RETURN'
      const rows: ReceiptLine[] = []
      for (const item of items.filter(x => x.itemRole === 'OUTPUT')) {
        if (data.orderType === 'REPAIR' && !items.some(x => x.itemRole === 'INPUT' && String(x.id) === String(item.returnOfItemId))) throw new Error('维修订单缺少对应的送修产品，请先补齐订单')
        const existing = props.initialItems.filter(x => x.itemType === type && String(x.orderItemId) === String(item.id))
        for (const value of existing.length ? existing : [undefined]) {
          const row = newLine(item, value)
          rows.push(row)
        }
      }
      for (const value of props.initialItems) {
        const selected = items.find(x => String(x.id) === String(value.orderItemId))
        if (!selected) throw new Error('草稿包含不属于当前订单的产品，请检查原单据')
        if (selected.itemRole !== (value.itemType === type ? 'OUTPUT' : 'INPUT')) throw new Error('草稿产品的收发类型不正确，请检查原单据')
        if (![type, 'UNUSED_INPUT_RETURN'].includes(value.itemType)) throw new Error('草稿收货类型与订单类型不一致，请检查原单据')
      }
      if (!rows.length) throw new Error('订单没有可收回的产品，请先补齐订单维修明细')
      const returned: ReceiptLine[] = []
      for (const item of items.filter(x => x.itemRole === 'INPUT')) {
        const existing = props.initialItems.filter(x => x.itemType === 'UNUSED_INPUT_RETURN' && String(x.orderItemId) === String(item.id))
        for (const value of existing.length ? existing : [undefined]) {
          const row = newLine(item, value)
          returned.push(row)
        }
      }
      if (current !== generation) return
      order.value = data
      receiving.value = rows
      returns.value = returned
      showReturns.value = returned.some(x => isPositiveQuantity(x.quantity))
    } catch (cause) {
      if (current === generation) error.value = cause instanceof Error ? cause.message : '订单信息加载失败，请重试'
    } finally {
      if (current === generation) loading.value = false
    }
  }
  const entered = (value: string) => value.trim() !== '' && !/^0+(?:\.0+)?$/.test(value.trim())
  const requireQuantity = (value: string, field: string) => {
    if (!isPositiveQuantity(value)) throw new Error(`${field}请填写大于0且最多4位小数的数量`)
    return value.trim()
  }
  const prepare = (): ProjectOutsourcingReceiptItemReqVO[] => {
    if (loading.value) throw new Error('订单信息正在加载，请稍后保存')
    if (error.value || !order.value) throw new Error(error.value || '请先选择外协订单')
    const result: ProjectOutsourcingReceiptItemReqVO[] = []

    for (const row of receiving.value) {
      if (!entered(row.quantity)) {
        continue
      }
      const quantity = requireQuantity(row.quantity, name(row.orderItemId))
      const value: ProjectOutsourcingReceiptItemReqVO = { orderItemId: row.orderItemId, quantity,
        itemType: 'REPAIRED_RETURN' }
      result.push(value)
    }
    if (showReturns.value) for (const row of returns.value) {
      if (!entered(row.quantity)) continue
      result.push({ orderItemId: row.orderItemId, quantity: requireQuantity(row.quantity, '未修好返回'), itemType: 'UNUSED_INPUT_RETURN' })
    }
    if (!result.length) throw new Error('请至少填写一项本次收回或未修好返回数量')
    return result
  }
  watch(() => props.orderId, load, { immediate: true })
  onBeforeUnmount(() => generation++)
  return { order, receiving, returns, showReturns, loading, error, repair, activeReceiving, inputs, name, planned, load, prepare }
}
