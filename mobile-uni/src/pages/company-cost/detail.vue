<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'

import { companyCostSourceLabel, companyCostSourceTarget, companyCostSourceTitle, companyCostTypeLabel, getCompanyCost, type CompanyCost } from '@/api/companyCost'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxDetail } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'

const recordId = ref('')
const detail = ref<CompanyCost>()
const loading = ref(false)
const error = ref('')
const sourceError = ref('')
let generation = 0, disposed = false
const permissionRevision = ref(0)
const allowed = computed(() => { permissionRevision.value; return decidePermission('project:company-cost:query') })
const refreshPermissions = () => {
  permissionRevision.value++
  if (allowed.value !== 'allowed') {
    generation++; detail.value = undefined; loading.value = false; sourceError.value = ''
    error.value = '公司成本详情读取：当前账号没有查看权限'
  }
}

const load = async () => {
  refreshPermissions()
  const current = ++generation, selectedId = recordId.value
  detail.value = undefined
  if (!await requireSession() || disposed || current !== generation) return
  if (!recordId.value) { error.value = '公司成本详情读取：缺少有效记录编号'; return }
  if (allowed.value !== 'allowed') { error.value = '公司成本详情读取：当前账号没有查看权限'; return }
  loading.value = true; error.value = ''
  try {
    const result = await getCompanyCost(selectedId)
    if (disposed || current !== generation || selectedId !== recordId.value) return
    if (decidePermission('project:company-cost:query') !== 'allowed') { error.value = '公司成本详情读取：当前账号没有查看权限'; return }
    if (result.id !== selectedId) throw new Error('公司成本详情读取失败：服务返回的记录不匹配')
    detail.value = result
  }
  catch (reason) { if (!disposed && current === generation) error.value = reason instanceof Error ? reason.message : '公司成本详情读取：加载失败，请重试' }
  finally { if (!disposed && current === generation) loading.value = false }
}
const canOpenSource = computed(() => {
  permissionRevision.value
  const target = detail.value && companyCostSourceTarget(detail.value)
  return !!target && decidePermission('project:company-cost:query') === 'allowed' && decidePermission(target.permission) === 'allowed'
})
const openSource = async (item: CompanyCost) => {
  sourceError.value = ''
  try {
    const target = companyCostSourceTarget(item)
    if (!target) return
    if (disposed || decidePermission('project:company-cost:query') !== 'allowed' || decidePermission(target.permission) !== 'allowed') { sourceError.value = '公司成本来源打开失败：没有查看来源单据的权限'; return }
    await navigateTo(target.url)
  } catch { if (!disposed) sourceError.value = '公司成本来源打开失败：请核对来源资料或重新加载后重试' }
}

onLoad((query) => { recordId.value = normalizeLongId(query?.id) || ''; void load() })
// 默认异步侦听，等 refreshAuth 将权限写入存储后再读取。
watch(() => [authState.permissions, authState.token, authState.ready], refreshPermissions)
onShow(() => { refreshPermissions(); if (!loading.value) void load() })
onUnload(() => { disposed = true; generation++; detail.value = undefined })
</script>

<template>
  <view class="business-page company-cost-detail-page secondary-page">
    <PageHeader title="公司成本详情" eyebrow="COST DETAIL" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无公司成本查看权限" :description="error" />
    <BusinessState v-else-if="loading" type="loading" title="公司成本详情加载中" />
    <BusinessState v-else-if="error && !detail" type="error" title="公司成本详情加载失败" :description="error" @click="load" />
    <template v-if="detail && allowed === 'allowed'">
      <view class="detail-hero zx-card"><text>公司费用 · 已入账</text><text class="data-value">{{ companyCostTypeLabel(detail) }}</text><text>独立计入公司成本，不计入项目或客户利润。</text></view>
      <view class="detail-card zx-card">
        <view class="detail-row"><text>记录编号</text><text>{{ detail.id }}</text></view>
        <view class="detail-row"><text>费用日期</text><text>{{ formatDate(detail.occurDate) }}</text></view>
        <view class="detail-row"><text>费用类型</text><text>{{ companyCostTypeLabel(detail) }}</text></view>
        <view class="detail-row amount-row"><text>有效金额（元）</text><text>{{ formatNumber(effectiveAmount(detail.amount, detail.netAmount)) }}</text></view>
        <view class="detail-row tax-value"><text>含税原值</text><text>{{ formatTaxDetail(detail.sourceType === 'MANUAL' ? detail.amount : undefined) }}</text></view>
        <view class="detail-row tax-value"><text>税率</text><text>{{ formatTaxDetail(detail.taxRate, '%') }}</text></view>
        <view class="detail-row tax-value"><text>税后金额</text><text>{{ formatTaxDetail(detail.netAmount) }}</text></view>
        <view class="detail-row"><text>费用来源</text><text>{{ companyCostSourceLabel(detail.sourceType) }}</text></view>
        <view class="detail-row"><text>来源单据</text><text>{{ companyCostSourceTitle(detail) }}</text></view>
        <view class="detail-row"><text>录入人</text><text>{{ detail.operatorName || detail.operatorUserId || '—' }}</text></view>
        <view class="detail-row"><text>录入时间</text><text>{{ formatDate(detail.createTime, true) }}</text></view>
      </view>
      <view v-if="canOpenSource" class="business-actions"><button data-action="source" @click="openSource(detail)">查看来源及历史</button></view>
      <text v-if="sourceError" class="form-error">{{ sourceError }}</text>
      <view class="text-card zx-card"><text>用途</text><text>{{ detail.purpose || '—' }}</text></view>
      <view class="text-card zx-card"><text>备注</text><text>{{ detail.remark || '—' }}</text></view>
      <view class="readonly-note">该记录只读，不提供修改、作废或确认操作。</view>
    </template>
    <view class="empty-gap" />
  </view>
</template>

<style scoped lang="scss">
.company-cost-detail-page{padding-bottom:60rpx}.detail-hero{display:flex;flex-direction:column;gap:8rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8 0%,#edf9f5 100%)}.detail-hero text:first-child{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.detail-hero .data-value{overflow:hidden;color:var(--zx-color-title);font-size:34rpx;text-overflow:ellipsis;white-space:nowrap}.detail-hero text:last-child{color:var(--zx-color-muted);font-size:21rpx}.detail-card{margin-top:18rpx;padding:8rpx 24rpx}.detail-row{padding:20rpx 0}.detail-row text:first-child{flex-basis:142rpx}.detail-row text:last-child{overflow:hidden;min-width:0;text-align:right;text-overflow:ellipsis;white-space:nowrap}.amount-row text:last-child{color:var(--zx-color-primary-dark);font-size:28rpx;font-weight:900}.text-card{display:flex;flex-direction:column;gap:10rpx;margin-top:16rpx;padding:24rpx}.text-card text:first-child{color:var(--zx-color-muted);font-size:21rpx}.text-card text:last-child{color:var(--zx-color-title);font-size:24rpx;line-height:1.65;word-break:break-all}.readonly-note{margin-top:18rpx;padding:18rpx 22rpx;border-radius:16rpx;background:#edf9f5;color:var(--zx-color-primary-dark);font-size:21rpx;line-height:1.55}
.detail-row.tax-value text:last-child,.detail-row.amount-row text:last-child{white-space:normal;overflow-wrap:anywhere}
</style>
