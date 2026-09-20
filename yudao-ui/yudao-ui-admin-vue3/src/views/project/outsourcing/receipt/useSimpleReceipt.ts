import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderVO, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'
import { ProjectOutsourcingIssueApi } from '@/api/project/outsourcing/issue'
import type { ProjectOutsourcingReceiptItemReqVO } from '@/api/project/outsourcing/receipt'
import { isPositiveQuantity, sumReceiptQuantities } from './quantity'

export interface ReceiptLine {
  key: string
  orderItemId: string
  quantity: string
  usages: { orderItemId: string; quantity: string }[]
  originalUsages: { orderItemId: string; quantity: string }[]
  originalConsumptions: NonNullable<ProjectOutsourcingReceiptItemReqVO['consumptions']>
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
    return [item?.materialNameSnapshot || '物料名称不可用', item?.materialCodeSnapshot, item?.specModelSnapshot].filter(Boolean).join(' · ')
  }
  const planned = (id: string) => order.value?.items?.find(x => String(x.id) === id)?.plannedQuantity || '—'
  const newLine = (item: ProjectOutsourcingOrderItemVO, existing?: ProjectOutsourcingReceiptItemReqVO): ReceiptLine => ({
    key: String(++rowNumber), orderItemId: String(item.id), quantity: existing ? String(existing.quantity) : '',
    usages: [], originalUsages: [],
    originalConsumptions: (existing?.consumptions ?? []).map(x => ({ ...x }))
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
      if (!['PROCESSING', 'REPAIR'].includes(data.orderType)) throw new Error('订单类型不可识别，请检查订单')
      const items = data.items ?? []
      const sourceItems = new Map<string, string>()
      const legacySources = new Set(props.initialItems.flatMap(x => (x.consumptions ?? []).filter(m => !m.orderItemId && m.issueItemId).map(m => String(m.issueItemId))))
      // Existing explicit drafts retain their quantities; resolve their source materials before editing.
      if (legacySources.size) {
        for (let pageNo = 1; pageNo <= 20; pageNo++) {
          const page = await ProjectOutsourcingIssueApi.getIssuePage({ orderId: String(props.orderId), pageNo, pageSize: 100 })
          if (current !== generation) return
          const details = await Promise.all(page.list.map(x => ProjectOutsourcingIssueApi.getIssue(String(x.id))))
          if (current !== generation) return
          for (const issue of details) for (const item of issue.items ?? []) {
            sourceItems.set(String(item.id), String(item.orderItemId))
          }
          if ([...legacySources].every(id => sourceItems.has(id)) || pageNo * 100 >= page.total) break
          if (pageNo === 20) throw new Error('发料记录过多，旧草稿来源未能完整读取，请联系管理员')
        }
      }
      if (![...legacySources].every(id => sourceItems.has(id))) throw new Error('旧草稿的发料来源未能完整读取，请核对发料记录后重试')
      const type = data.orderType === 'REPAIR' ? 'REPAIRED_RETURN' : 'PROCESSED_OUTPUT'
      const rows: ReceiptLine[] = []
      for (const item of items.filter(x => x.itemRole === 'OUTPUT')) {
        if (data.orderType === 'REPAIR' && !items.some(x => x.itemRole === 'INPUT' && String(x.id) === String(item.returnOfItemId))) throw new Error('维修订单缺少对应的送修物料，请先补齐订单')
        const existing = props.initialItems.filter(x => x.itemType === type && String(x.orderItemId) === String(item.id))
        for (const value of existing.length ? existing : [undefined]) {
          const row = newLine(item, value)
          row.usages = items.filter(x => x.itemRole === 'INPUT').map(input => {
            const quantities = (value?.consumptions ?? []).filter(m => String(m.orderItemId || sourceItems.get(String(m.issueItemId))) === String(input.id)).map(m => m.quantity)
            return { orderItemId: String(input.id), quantity: quantities.length ? sumReceiptQuantities(quantities) : '' }
          })
          row.originalUsages = row.usages.map(x => ({ ...x }))
          rows.push(row)
        }
      }
      for (const value of props.initialItems) {
        const selected = items.find(x => String(x.id) === String(value.orderItemId))
        if (!selected) throw new Error('草稿包含不属于当前订单的物料，请检查原单据')
        if (selected.itemRole !== (value.itemType === type ? 'OUTPUT' : 'INPUT')) throw new Error('草稿物料的投入或产出类型不正确，请检查原单据')
        if (![type, 'INPUT_CONSUMPTION', 'UNUSED_INPUT_RETURN'].includes(value.itemType)) throw new Error('草稿收货类型与订单类型不一致，请检查原单据')
      }
      if (!rows.length) throw new Error('订单没有可收回的物料，请先补齐订单的产出明细')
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
    const consumed = new Map<string, string[]>()
    for (const row of receiving.value) {
      if (!entered(row.quantity)) {
        if (row.usages.some(x => entered(x.quantity))) throw new Error(`${name(row.orderItemId)}已填写耗材，请填写本次收回数量或清空耗材`)
        continue
      }
      const quantity = requireQuantity(row.quantity, name(row.orderItemId))
      const value: ProjectOutsourcingReceiptItemReqVO = { orderItemId: row.orderItemId, quantity,
        itemType: repair.value ? 'REPAIRED_RETURN' : 'PROCESSED_OUTPUT', targetWarehouseCode: 'default' }
      if (!repair.value) {
        value.consumptions = row.usages.filter(x => entered(x.quantity)).map(x => {
          const used = requireQuantity(x.quantity, name(x.orderItemId) + '实际耗用')
          consumed.set(x.orderItemId, [...(consumed.get(x.orderItemId) ?? []), used])
          return { orderItemId: x.orderItemId, quantity: used }
        })
        const unchangedUsages = row.usages.every(x =>
          sumReceiptQuantities([x.quantity || '0']) === sumReceiptQuantities([row.originalUsages.find(y => y.orderItemId === x.orderItemId)?.quantity || '0']))
        if (unchangedUsages && row.originalConsumptions.some(x => x.issueItemId)) {
          value.consumptions = row.originalConsumptions.map(x => ({ ...x }))
        }
        if (!value.consumptions.length) throw new Error(`请填写${name(row.orderItemId)}本次实际使用的材料数量`)
      }
      result.push(value)
    }
    for (const [orderItemId, quantities] of consumed) result.push({ orderItemId, itemType: 'INPUT_CONSUMPTION', quantity: sumReceiptQuantities(quantities) })
    if (showReturns.value) for (const row of returns.value) {
      if (!entered(row.quantity)) continue
      result.push({ orderItemId: row.orderItemId, quantity: requireQuantity(row.quantity, '余料退回'), itemType: 'UNUSED_INPUT_RETURN', targetWarehouseCode: 'default' })
    }
    if (!result.length) throw new Error('请至少填写一项本次收回或余料退回数量')
    return result
  }
  watch(() => props.orderId, load, { immediate: true })
  onBeforeUnmount(() => generation++)
  return { order, receiving, returns, showReturns, loading, error, repair, activeReceiving, inputs, name, planned, load, prepare }
}
