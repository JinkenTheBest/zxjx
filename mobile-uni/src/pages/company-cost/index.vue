<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, reactive, ref, watch } from 'vue'
import { onShow, onUnload } from '@dcloudio/uni-app'

import { companyCostSourceLabel, companyCostSourceTarget, companyCostSourceTitle, companyCostTypeLabel, getCompanyCostPage, getCompanyCostSummary, type CompanyCost, type CompanyCostSummary } from '@/api/companyCost'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { eventValue, formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxTotal } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'

const PAGE_SIZE = 10
const sources = [
  { label: '全部来源', value: '' },
  { label: '手工登记', value: 'MANUAL' },
  { label: '公司领料', value: 'MATERIAL_REQUISITION' },
  { label: '月度费用转入', value: 'MONTHLY_EXPENSE' }
]
const sourceOptions = sources.map((source, index) => ({ label: source.label, value: index }))
const rows = ref<CompanyCost[]>([])
const summary = ref<CompanyCostSummary>()
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const sourceError = ref('')
let generation = 0, disposed = false
const filters = reactive({ startDate: '', endDate: '', costType: '', sourceIndex: 0 })
const permissionRevision = ref(0)
const queryPermission = computed(() => { permissionRevision.value; return decidePermission('project:company-cost:query') })
const canCreate = computed(() => { permissionRevision.value; return decidePermission('project:company-cost:create') === 'allowed' })
const refreshPermissions = () => {
  permissionRevision.value++
  if (queryPermission.value !== 'allowed') {
    generation++; rows.value = []; summary.value = undefined; total.value = 0; loading.value = false; sourceError.value = ''
    error.value = '公司成本列表读取：当前账号没有查看权限'
  }
}

const load = async () => {
  refreshPermissions()
  const current = ++generation
  if (!await requireSession() || disposed || current !== generation) return
  if (queryPermission.value !== 'allowed') {
    rows.value = []; summary.value = undefined; total.value = 0
    error.value = '公司成本列表读取：当前账号没有查看权限'
    return
  }
  if (filters.startDate && filters.endDate && filters.startDate > filters.endDate) {
    error.value = '公司成本查询：开始日期不能晚于结束日期'
    return
  }
  loading.value = true; error.value = ''
  const query = {
    pageNo: pageNo.value,
    pageSize: PAGE_SIZE,
    startDate: filters.startDate || undefined,
    endDate: filters.endDate || undefined,
    costType: filters.costType.trim() || undefined,
    sourceType: sources[filters.sourceIndex]?.value || undefined
  }
  try {
    const [page, totals] = await Promise.all([getCompanyCostPage(query), getCompanyCostSummary(query)])
    if (disposed || current !== generation) return
    if (decidePermission('project:company-cost:query') !== 'allowed') { rows.value = []; summary.value = undefined; total.value = 0; error.value = '公司成本列表读取：当前账号没有查看权限'; return }
    rows.value = page.list; total.value = page.total; summary.value = totals
  } catch (reason) {
    if (disposed || current !== generation) return
    rows.value = []; summary.value = undefined; total.value = 0
    error.value = reason instanceof Error ? reason.message : '公司成本列表读取：加载失败，请重试'
  } finally {
    if (!disposed && current === generation) loading.value = false
  }
}

const search = () => { if (pageNo.value === 1) void load(); else pageNo.value = 1 }
const reset = () => { filters.startDate = ''; filters.endDate = ''; filters.costType = ''; filters.sourceIndex = 0; search() }
const openCreate = () => navigateTo('/pages/company-cost/form')
const openDetail = (recordId: string) => navigateTo(`/pages/company-cost/detail?id=${encodeURIComponent(recordId)}`)
const canOpenSource = (item: CompanyCost) => {
  permissionRevision.value
  const target = companyCostSourceTarget(item)
  return !!target && decidePermission('project:company-cost:query') === 'allowed' && decidePermission(target.permission) === 'allowed'
}
const openSource = async (item: CompanyCost) => {
  sourceError.value = ''
  try {
    const target = companyCostSourceTarget(item)
    if (!target) return
    if (disposed || decidePermission('project:company-cost:query') !== 'allowed' || decidePermission(target.permission) !== 'allowed') { sourceError.value = '公司成本来源打开失败：没有查看来源单据的权限'; return }
    await navigateTo(target.url)
  } catch { if (!disposed) sourceError.value = '公司成本来源打开失败：请核对来源资料或重新加载后重试' }
}

watch(pageNo, () => void load())
// 默认异步侦听，等 refreshAuth 将权限写入存储后再读取。
watch(() => [authState.permissions, authState.token, authState.ready], refreshPermissions)
onShow(() => void load())
onUnload(() => { disposed = true; generation++ })
</script>

<template>
  <view class="business-page company-cost-page secondary-page">
    <PageHeader title="公司成本" eyebrow="COMPANY COST" back />
    <view class="cost-intro zx-card">
      <view><text class="cost-intro__eyebrow">公司运营台账</text><text class="cost-intro__title">独立核算，来源清晰</text><text class="cost-intro__note">公司费用不计入项目及客户利润；手工登记提交后不可修改。</text></view>
      
    </view>
    <view class="filter-card zx-card">
      <text class="filter-card__title">筛选费用</text>
      <view class="date-grid">
        <label class="form-field"><text>开始日期</text><BusinessDatePicker :value="filters.startDate" @change="filters.startDate=eventValue($event)"><view class="picker-like">{{ filters.startDate || '不限' }}</view></BusinessDatePicker></label>
        <label class="form-field"><text>结束日期</text><BusinessDatePicker :value="filters.endDate" @change="filters.endDate=eventValue($event)"><view class="picker-like">{{ filters.endDate || '不限' }}</view></BusinessDatePicker></label>
      </view>
      <label class="form-field"><text>费用类型</text><input v-model="filters.costType" placeholder="输入费用类型" confirm-type="search" @confirm="search" /></label>
      <view class="form-field"><text>费用来源</text><BusinessPicker v-model="filters.sourceIndex" :options="sourceOptions" title="选择费用来源" /></view>
      <view class="filter-actions"><button class="secondary-action" @click="reset">重置</button><button class="primary-action" @click="search">查询</button></view>
    </view>
    <view v-if="summary && queryPermission === 'allowed' && !loading && !error" class="summary-strip zx-card"><view><text>筛选合计</text><text class="data-value">{{ formatTaxTotal(summary.totalAmount) }} 元</text></view><text>{{ summary.totalCount }} 笔记录</text></view>
    <BusinessState v-if="queryPermission === 'denied'" type="denied" title="无公司成本查看权限" description="请联系管理员配置公司成本查看权限。" />
    <BusinessState v-else-if="loading" type="loading" title="公司成本加载中" />
    <BusinessState v-else-if="error" type="error" title="公司成本加载失败" :description="error" @click="load" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无公司费用记录" description="当前筛选条件下没有已入账公司费用。" />
    <view v-else class="cost-list">
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card">
        <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ companyCostTypeLabel(item) }}</text><text class="business-card__sub">{{ companyCostSourceTitle(item) }}</text></view><text class="business-status">{{ companyCostSourceLabel(item.sourceType) }}</text></view>
        <view class="business-grid"><view><text>费用日期</text><text>{{ formatDate(item.occurDate) }}</text></view><view><text>金额（元）</text><text>{{ formatNumber(effectiveAmount(item.amount, item.netAmount)) }}</text></view></view>
        <view class="cost-purpose"><text>用途</text><text>{{ item.purpose || '—' }}</text></view>
        <view class="cost-meta"><text>录入人 · {{ item.operatorName || item.operatorUserId || '—' }}</text><text>{{ formatDate(item.createTime, true) }}</text></view>
        <view class="business-actions"><button v-if="canOpenSource(item)" data-action="source" @click="openSource(item)">查看来源</button><button @click="openDetail(item.id)">查看详情</button></view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
      <text class="list-end">共 {{ total }} 笔公司费用</text>
    </view>
    <view class="empty-gap" />
    <text v-if="sourceError" class="form-error">{{ sourceError }}</text>
  <FloatingAction v-if="canCreate" label="新增费用" @click="openCreate" />
  </view>
</template>

<style scoped lang="scss">
.company-cost-page{padding-bottom:60rpx}.cost-intro{display:flex;align-items:flex-end;justify-content:space-between;gap:22rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8 0%,#edf9f5 100%)}.cost-intro>view{display:flex;min-width:0;flex:1;flex-direction:column;gap:7rpx}.cost-intro__eyebrow{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.cost-intro__title{color:var(--zx-color-title);font-size:31rpx;font-weight:900}.cost-intro__note{color:var(--zx-color-muted);font-size:22rpx;line-height:1.55}.cost-intro button{flex:none;height:70rpx;margin:0;padding:0 22rpx;border:0;border-radius:16rpx;line-height:70rpx}.filter-card{margin:18rpx 0;padding:24rpx}.filter-card__title{display:block;color:var(--zx-color-title);font-size:28rpx;font-weight:900}.date-grid{display:grid;grid-template-columns:1fr 1fr;gap:12rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:23rpx}.filter-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx;margin-top:18rpx}.filter-actions button{height:72rpx;margin:0;border-radius:15rpx;font-size:23rpx;line-height:72rpx}.secondary-action{border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-primary-dark)}.primary-action{border:0;background:var(--zx-color-primary);color:#fff}.summary-strip{display:flex;align-items:center;justify-content:space-between;margin-bottom:18rpx;padding:22rpx 24rpx;background:#fffaf0}.summary-strip view{display:flex;align-items:baseline;gap:12rpx}.summary-strip text{color:var(--zx-color-muted);font-size:21rpx}.summary-strip .data-value{color:var(--zx-color-title);font-size:29rpx}.cost-list{display:flex;flex-direction:column}.cost-purpose{display:flex;gap:16rpx;margin-top:15rpx;padding:16rpx;border-radius:14rpx;background:#f8fafc}.cost-purpose text:first-child{flex:none;color:var(--zx-color-muted);font-size:21rpx}.cost-purpose text:last-child{overflow:hidden;min-width:0;color:var(--zx-color-title);font-size:22rpx;text-overflow:ellipsis;white-space:nowrap}.cost-meta{display:flex;justify-content:space-between;gap:12rpx;margin-top:14rpx;color:var(--zx-color-muted);font-size:19rpx}.list-end{padding:10rpx 0;color:var(--zx-color-muted);font-size:21rpx;text-align:center}
.summary-strip{flex-wrap:wrap;gap:12rpx}
.summary-strip view{min-width:0;flex-wrap:wrap}
.summary-strip .data-value{overflow-wrap:anywhere}
</style>
