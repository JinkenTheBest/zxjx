<script setup lang="ts">
import FloatingAction from '@/components/FloatingAction.vue'
import ReconciliationPreview from './ReconciliationPreview.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { getOutsourcingDetail, getOutsourcingPage, performOutsourcingAction, type OutsourcingRow, type OutsourcingType } from '@/api/outsourcing'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { createRequestId, formatDate, formatNumber } from '@/domain/businessDisplay'
import { navigateTo, replaceWith } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { normalizeLongId } from '@/domain/longId'
import { useReadOnlySource } from '@/platform/useReadOnlySource'
import { decidePermission } from '@/platform/permissions'
import { BusinessRequestError } from '@/platform/request'
import { effectiveReconciliationPayable, outsourcingActions, outsourcingActionLabels, normalizeOutsourcingReason, type OutsourcingAction } from '@/domain/outsourcingActions'

const definitions = {
  vendor: { title: '外协供应商', permission: 'project:outsourcing-vendor' }, order: { title: '外协订单', permission: 'project:outsourcing-order' },
  issue: { title: '外协发出', permission: 'project:outsourcing-issue' }, receipt: { title: '外协返回', permission: 'project:outsourcing-receipt' },
  reconciliation: { title: '外协对账', permission: 'project:outsourcing-reconciliation' }
} as const
const type = ref<OutsourcingType>('order')
const sourceRecordId = ref('')
const rows = ref<OutsourcingRow[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const meta = computed(() => definitions[type.value])
const canCreate = computed(() => !sourceRecordId.value && decidePermission(`${meta.value.permission}:create`) === 'allowed')
const numberOf = (row: OutsourcingRow) => ({vendor:row.vendorCode,order:row.orderNo,issue:row.issueNo,receipt:row.receiptNo,reconciliation:row.reconciliationNo}[type.value] || '单号不可用')
const displayedPayable = (row: OutsourcingRow) => type.value === 'reconciliation'
  ? effectiveReconciliationPayable(row)
  : row.payableAmount ?? row.serviceGrossAmount
const statusLabel = (value?: string) => ({ ACTIVE: '启用', DISABLED: '停用', DRAFT: '草稿', RELEASED: '已发布', IN_PROGRESS: '进行中', PARTIALLY_RECEIVED: '部分返回', PENDING_RECONCILIATION: '待对账', RECONCILED: '已对账', CANCELLED: '已取消', CONFIRMED: '已确认', REVERSED: '已冲销' }[value || ''] || '未知状态')
const isHistorical = (row: OutsourcingRow) => type.value !== 'vendor' && row.virtualFlow !== true
const actionsFor = (row: OutsourcingRow) => sourceRecordId.value ? [] : outsourcingActions(type.value, row, p => decidePermission(p) === 'allowed')
const pending = ref<{ row: OutsourcingRow; action: Exclude<OutsourcingAction, 'update'>; requestId: string; sentReason?: string }>()
const actionReason = ref('')
const actionError = ref('')
const RECONCILIATION_STATUS_INVALID = 1_050_402_018
const sourceAccess = useReadOnlySource(() => Boolean(sourceRecordId.value), () => `${meta.value.permission}:query`, () => { rows.value = []; pending.value = undefined; total.value = 0; loading.value = false; error.value = '外协来源已失效，请重新打开' })
const selectAction = (row: OutsourcingRow, action: OutsourcingAction) => {
  if (busy.value || !actionsFor(row).includes(action)) return
  if (action === 'update') { navigateTo(`/pages/outsourcing/form?type=${type.value}&id=${row.id}`); return }
  pending.value = { row, action, requestId: createRequestId('uni-outsourcing-action') }
  actionReason.value = ''; actionError.value = ''
}
const load = async () => {
  const current = sourceAccess.capture()
  if (!await requireSession()) return
  if (sourceRecordId.value && decidePermission(`${meta.value.permission}:query`) !== 'allowed') { rows.value = []; loading.value = false; error.value = '外协来源读取：当前账号没有查询权限'; return }
  if (!current()) return
  if (sourceRecordId.value) return
  loading.value = true; error.value = ''
  try {
    if (decidePermission(`${meta.value.permission}:query`) !== 'allowed') throw new Error(`${meta.value.title}读取：当前账号没有查询权限`)
    { const result = await getOutsourcingPage(type.value, pageNo.value); if (!current()) return; rows.value = result.list; total.value = result.total }
  } catch (reason) { if (current()) { rows.value = []; total.value = 0; error.value = reason instanceof Error ? reason.message : `${meta.value.title}读取：加载失败，请重试` } }
  finally { if (current()) loading.value = false }
}
const openDetail = async (row: OutsourcingRow) => { try { await navigateTo(`/pages/outsourcing/detail?type=${type.value}&id=${encodeURIComponent(row.id)}`) } catch { error.value = '外协详情页面打开失败，请重试' } }
const act = async () => {
  if (busy.value || !pending.value) return
  busy.value = true
  actionError.value = ''
  const { row, action } = pending.value
  try {
    const reason = normalizeOutsourcingReason(actionReason.value)
    if (!actionsFor(row).includes(action)) throw new Error('外协操作：当前状态或权限不允许此操作，请刷新核对')
    let actionHint = '确认提交此操作？'
    if (action === 'delete') actionHint = '删除后不可恢复。'
    if (action === 'reverse') actionHint = '冲销将撤销该单据已确认的业务结果。'
    if (action === 'cancel') {
      actionHint = row.status === 'DRAFT' ? '确认取消此草稿订单？'
        : '已发布订单如有已确认的子单据，请先冲销对账单，再反冲收货单和发料单，然后取消订单。'
    }
    const accepted = await new Promise<boolean>((resolve, reject) => uni.showModal({
      title: `${outsourcingActionLabels[action]}${meta.value.title}`,
      content: `单据：${numberOf(row)}。${actionHint}`,
      success: value => resolve(value.confirm),
      fail: () => reject(new Error('外协操作：确认窗口打开失败，请重试'))
    }))
    if (!accepted) return
    if (pending.value.sentReason && pending.value.sentReason !== reason) pending.value.requestId = createRequestId('uni-outsourcing-action')
    pending.value.sentReason = reason
    await performOutsourcingAction(type.value, action, row.id, reason, pending.value.requestId)
    pending.value = undefined
    uni.showToast({ title: '操作成功', icon: 'success' })
    if (action === 'delete' && rows.value.length === 1 && pageNo.value > 1) pageNo.value--
    await load()
  }
  catch (reason) {
    const failure = reason instanceof Error ? reason.message : `${meta.value.title}操作：失败，请重试`
    const queryPermission = 'project:outsourcing-reconciliation:query'
    if (
      type.value === 'reconciliation' && action === 'confirm' && reason instanceof BusinessRequestError &&
      reason.code === RECONCILIATION_STATUS_INVALID && decidePermission(queryPermission) === 'allowed'
    ) {
      let latest: OutsourcingRow
      try {
        latest = await getOutsourcingDetail('reconciliation', row.id)
        if (latest.id !== row.id) throw new Error('服务未返回当前对账单')
      } catch (readError) {
        console.error('外协对账确认后读取最新状态失败：', readError)
        actionError.value = `${failure}。最新状态读取失败，请刷新后重试`
        return
      }
      if (
        decidePermission(queryPermission) === 'allowed' &&
        (latest.status === 'CONFIRMED' || latest.status === 'REVERSED')
      ) {
        rows.value = rows.value.map(item => item.id === row.id ? latest : item)
        pending.value = undefined
        uni.showToast({ title: `对账单当前状态：${statusLabel(latest.status)}`, icon: 'none' })
        await load()
        return
      }
    }
    actionError.value = failure
  }
  finally { busy.value = false }
}
onLoad((query) => { const value = String(query?.type || 'order'); if (value in definitions) type.value = value as OutsourcingType; sourceRecordId.value = normalizeLongId(query?.id) || ''; if (sourceRecordId.value) void replaceWith(`/pages/outsourcing/detail?type=${type.value}&id=${sourceRecordId.value}`).catch(() => { loading.value = false; error.value = '外协详情页面打开失败，请重试' }) })
onShow(load)
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="meta.title" eyebrow="外协维修" back />
    <view class="rule-note">新外协仅办理维修，发出与返回均为项目内虚拟数量；历史加工单只读追溯。</view>
    
    <BusinessState v-if="loading" type="loading" :title="`正在读取${meta.title}`" />
    <BusinessState v-else-if="error&&!rows.length" type="error" :title="`${meta.title}加载失败`" :description="error" />
    <BusinessState v-else-if="!rows.length" type="empty" :title="`暂无${meta.title}`" description="当前范围内没有可展示的记录。" />
    <view class="record-list" v-else><view v-for="row in rows" :key="row.id" class="business-card zx-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title business-card__title--document">{{ numberOf(row) }}</text><text class="business-card__sub">{{ row.vendorName || row.projectName || row.vendorNameSnapshot || '业务名称不可用' }}</text></view><text class="business-status">{{ statusLabel(row.status) }}</text></view>
      <view v-if="isHistorical(row)" class="history-tag">历史实仓单据 · 只读</view>
      <view class="business-grid"><view><text>项目产品</text><text>{{ row.productNameSnapshot || '产品未命名' }}</text></view><view><text>项目数量</text><text>{{ formatNumber(row.productQtySnapshot) }} {{ row.productUnitSnapshot || '' }}</text></view><view><text>{{ row.finalPayableAmount != null ? '有效应付金额' : '应付/服务费' }}</text><text>{{ displayedPayable(row) == null ? '—' : `${formatNumber(displayedPayable(row))} 元` }}</text></view><view><text>创建时间</text><text>{{ formatDate(row.createTime,true) }}</text></view></view>
      <view class="business-actions"><button @click="openDetail(row)">查看详情</button><button v-for="action in actionsFor(row)" :key="action" :disabled="busy" @click="selectAction(row,action)">{{ outsourcingActionLabels[action] }}</button></view>
    </view></view>
    <BusinessPager v-model:page="pageNo" :page-size="10" :total="total" @update:page="load" />

    <text v-if="error&&rows.length" class="form-error">{{ error }}</text>
    <view v-if="pending" class="action-mask"><view class="action-sheet zx-card"><text class="form-card__title">{{ outsourcingActionLabels[pending.action] }} · {{ numberOf(pending.row) }}</text><ReconciliationPreview v-if="type === 'reconciliation' && pending.action === 'confirm'" :key="pending.requestId" :id="pending.row.id" /><label class="form-field"><text>操作原因 *</text><textarea v-model="actionReason" :disabled="busy" maxlength="500" placeholder="请填写本次操作原因" /></label><text v-if="actionError" class="form-error">{{ actionError }}</text><view class="business-actions"><button :disabled="busy" @click="pending=undefined">返回</button><button :disabled="busy" @click="act">{{ busy?'提交中…':'确认提交' }}</button></view></view></view>
  <FloatingAction v-if="canCreate" :label="'新建' + meta.title" @click="navigateTo(`/pages/outsourcing/form?type=${type}`)" />
  </view>
</template>

<style scoped>
.action-mask{position:fixed;inset:0;z-index:900;background:rgba(12,32,46,.4);display:flex;align-items:center;justify-content:center;padding:24rpx}.action-sheet{width:100%;max-width:620px;padding:28rpx;box-sizing:border-box;max-height:85vh;overflow:auto}.business-actions{flex-wrap:wrap}
.form-error { padding: 0; background: transparent; overflow-wrap: anywhere; }
.rule-note{margin:16rpx 0;padding:18rpx;border-radius:16rpx;background:#fff6df;color:#875d19;font-size:21rpx;line-height:1.55}.create-button{margin:0 0 18rpx}.history-tag{display:inline-flex;margin-bottom:14rpx;padding:7rpx 12rpx;border-radius:999rpx;background:#f1f3f5;color:#68727d;font-size:18rpx}.detail-card{margin-top:20rpx}.detail-head{display:flex;align-items:center;justify-content:space-between}.detail-head button{width:auto;margin:0;padding:0 18rpx;font-size:20rpx}.item-card{display:flex;flex-direction:column;gap:7rpx;margin-top:14rpx;padding:17rpx;border-radius:15rpx;background:var(--zx-color-primary-soft);font-size:21rpx}.item-card text:first-child{font-weight:800}
</style>
