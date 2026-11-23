<script setup lang="ts">
import ApprovalStatusBadge from '@/components/ApprovalStatusBadge.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'

import { getApplicationPage, isOutsourcingPlanType, type ApplicationKind, type ApplicationRow } from '@/api/applications'
import { materialOutboundSummaryLabel } from '@/api/materialRequisitionOutbound'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { businessTypeLabel } from '@/domain/businessLabels'
import { effectiveAmount } from '@/domain/taxAmount'
import { decidePermission } from '@/platform/permissions'
import { requireSession } from '@/platform/pageAccess'
import { navigateTo } from '@/platform/navigation'
import { authState, refreshAuth } from '@/stores/auth'

const definitions = [
  { value: 'cost' as const, label: '费用申请', permission: 'project:cost-apply:query', createPermission: 'project:cost-apply:create' },
  { value: 'material' as const, label: '领料申请', permission: 'project:material-requisition:query', createPermission: 'project:material-requisition:create' },
  { value: 'plan' as const, label: '计划申请', permission: 'project:plan-approval:query', createPermission: 'project:plan-approval:create' },
  { value: 'purchase' as const, label: '采购审批', permission: 'project:plan-approval:query', createPermission: 'project:plan-approval:create' }
]
const requestedKind = ref<ApplicationKind>('cost')
const kind = ref<ApplicationKind>('cost')
const rows = ref<ApplicationRow[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(true)
const error = ref('')
const availableKinds = computed(() => definitions.filter((item) => decidePermission(item.permission) === 'allowed'))
const title = computed(() => definitions.find((item) => item.value === kind.value)?.label || '申请中心')
const canCreate = computed(() => decidePermission(definitions.find((item) => item.value === kind.value)?.createPermission) === 'allowed')

onLoad((query) => {
  const value = String(query?.kind || '')
  if (value === 'cost' || value === 'material' || value === 'plan' || value === 'purchase') requestedKind.value = value
})

let generation = 0, disposed = false
const load = async () => {
  const request = ++generation
  const current = () => !disposed && request === generation
  loading.value = true
  error.value = ''
  rows.value = []
  total.value = 0
  try {
    if (!await requireSession() || !current()) return
    if (!authState.ready) await refreshAuth()
    if (!current()) return
    const selected = availableKinds.value.find((item) => item.value === requestedKind.value) || availableKinds.value[0]
    if (!selected) throw new Error('申请中心读取：当前账号没有可用的申请查询权限')
    kind.value = selected.value
    const result = await getApplicationPage(kind.value, { pageNo: pageNo.value, pageSize: 10 })
    if (!current()) return
    rows.value = result.list
    total.value = result.total
  } catch (reason) {
    if (!current()) return
    rows.value = []
    total.value = 0
    error.value = reason instanceof Error ? reason.message : '申请中心读取：加载失败，请重试'
  } finally {
    if (current()) loading.value = false
  }
}

const switchKind = (value: ApplicationKind) => {
  requestedKind.value = value
  pageNo.value = 1
  void load()
}
const openDetail = (row: ApplicationRow) => navigateTo(`/pages/applications/detail?kind=${row.kind}&id=${row.id}`)
const openCreate = () => navigateTo(`/pages/applications/form?kind=${kind.value}`)
const applicationSummary = (row: ApplicationRow) => {
  if (row.kind === 'material') return materialOutboundSummaryLabel(row.outboundSummary)
  if (row.kind === 'plan' && isOutsourcingPlanType(row.planType)) {
    return row.budget != null && row.budget !== '' ? `${formatNumber(row.budget)} 元` : '预算未填写'
  }
  const amount = row.effectiveAmount ?? effectiveAmount(row.amount, row.netAmount)
  if (amount != null && amount !== '') return `${formatNumber(amount)} 元`
  if (row.kind === 'purchase') return '待采购定价'
  return row.itemCount != null ? `${row.itemCount} 项` : '待审批确认'
}
const applicationOwner = (row: ApplicationRow) => {
  if (row.kind === 'material') return row.ownerType === 'COMPANY' ? '公司领料' : row.projectName || '项目名称不可用'
  if (row.kind === 'purchase') return row.purchaseOwnershipLabel || row.projectName || '采购归属未记录'
  return row.projectName || title.value
}

onShow(load)
onUnload(() => { disposed = true; generation++; rows.value = []; total.value = 0 })
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="title" eyebrow="申请中心" back></PageHeader>
    <view class="application-tabs">
      <button v-for="item in availableKinds" :key="item.value" :class="{ active: kind === item.value }" @click="switchKind(item.value)">{{ item.label }}</button>
    </view>
    <view class="list-heading"><text>申请记录</text><text>{{ loading?'读取中':`共 ${total} 条` }}</text></view>
    <BusinessState v-if="loading" type="loading" title="正在读取申请" />
    <BusinessState v-else-if="error" type="error" title="申请列表加载失败" :description="error" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无申请记录" description="当前分类下没有可展示的申请。" />
    <view class="record-list" v-else><view v-for="row in rows" :key="row.id" class="business-card zx-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title business-card__title--document">{{ row.number }}</text><text class="business-card__sub">{{ applicationOwner(row) }}</text></view><ApprovalStatusBadge :status="row.approvalStatus || row.status" /></view>
      <view class="application-category">{{ businessTypeLabel(row.costType || row.planType, title) }}</view>
      <view class="application-card__foot"><view><text class="application-card__amount" :class="{ 'application-card__flow': row.kind === 'material' }">{{ row.kind === 'material' ? '出库结果：' : '' }}{{ applicationSummary(row) }}</text><text class="application-card__meta">{{ row.applicantUserName || '申请人未填写' }} · {{ formatDate(row.createTime, true) }}</text></view><button @click="openDetail(row)" aria-label="查看申请详情">查看详情 <text>›</text></button></view>
    </view></view>
    <BusinessPager v-model:page="pageNo" :page-size="10" :total="total" @update:page="load" />
  <FloatingAction v-if="canCreate" :label="'新建' + title" @click="openCreate" />
  </view>
</template>

<style scoped>
.application-tabs{display:flex;gap:6rpx;margin:22rpx 0 30rpx;padding:7rpx;border-radius:18rpx;background:#eaf0f2}.application-tabs button{min-width:0;flex:1;height:70rpx;margin:0;padding:0;border:0;border-radius:13rpx;background:transparent;color:var(--zx-color-muted);font-size:23rpx;line-height:70rpx}.application-tabs .active{background:#fff;color:var(--zx-color-primary-dark);font-weight:600;box-shadow:0 3rpx 10rpx rgba(18,54,63,.06)}.create-button{height:64rpx;margin:0;padding:0 22rpx;border:0;border-radius:16rpx;background:var(--zx-color-primary);color:#fff;font-size:24rpx;line-height:64rpx}.list-heading{display:flex;justify-content:space-between;align-items:center;margin:0 2rpx;color:var(--zx-color-muted);font-size:23rpx}.list-heading text:first-child{color:var(--zx-color-title);font-size:28rpx;font-weight:600}.application-category{display:inline-flex;margin-top:22rpx;padding:6rpx 12rpx;border-radius:9rpx;background:var(--zx-color-warning-soft);color:#a47431;font-size:22rpx}.application-card__foot{display:flex;gap:16rpx;align-items:flex-end;justify-content:space-between;margin-top:22rpx;padding-top:24rpx;border-top:1rpx solid #eef2f4}.application-card__foot>view{display:flex;min-width:0;flex:1;flex-direction:column;gap:10rpx}.application-card__amount{color:var(--zx-color-title);font-size:34rpx;font-weight:600}.application-card__meta{color:var(--zx-color-muted);font-size:22rpx;line-height:1.5}.application-card__foot button{margin:0;padding:0;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:1.7}.application-card__foot button text{margin-left:7rpx;font-size:32rpx}
</style>

