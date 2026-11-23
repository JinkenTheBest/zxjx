<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { onShow, onUnload } from '@dcloudio/uni-app'
import { MonthlyExpenseApi, monthlyExpenseStatusLabel, monthlyExpenseTypeLabel, type MonthlyExpenseQuery, type MonthlyExpenseRecord } from '@/api/monthlyExpense'
import BusinessMonthPicker from '@/components/BusinessMonthPicker.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import PageHeader from '@/components/PageHeader.vue'
import { eventValue, formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxTotal } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { assertMonthlyExpensePage, formatMonthlyMonth, monthlyFailure } from './useMonthlyExpense'

const types = [{ label: '全部类型', value: '' }, { label: '制造费用', value: 'manufacturing' }, { label: '五险一金', value: 'social_insurance' }]
const statuses = [{ label: '全部状态', value: '' }, { label: '待确认', value: 'pending' }, { label: '已确认', value: 'confirmed' }]
const filters = reactive({ expenseMonth: '', expenseType: '', status: '' })
const rows = ref<MonthlyExpenseRecord[]>([]), pageNo = ref(1), total = ref(0), loading = ref(false), error = ref(''), queryAllowed = ref(false), canCreate = ref(false)
let generation = 0, disposed = false
const load = async () => {
  const current = ++generation
  loading.value = true; error.value = ''
  try {
    if (!await requireSession() || disposed || current !== generation) return
    queryAllowed.value = decidePermission('project:monthly-expense:query') === 'allowed'
    canCreate.value = decidePermission('project:monthly-expense:create') === 'allowed'
    if (!queryAllowed.value) { rows.value = []; total.value = 0; error.value = '月度费用列表读取失败：没有查看权限'; return }
    if (filters.expenseMonth && !/^\d{4}-(0[1-9]|1[0-2])$/.test(filters.expenseMonth)) { error.value = '月度费用查询失败：请选择有效月份'; return }
    const query: MonthlyExpenseQuery = { pageNo: pageNo.value, pageSize: 10, expenseMonth: filters.expenseMonth || undefined, expenseType: filters.expenseType as MonthlyExpenseQuery['expenseType'], status: filters.status as MonthlyExpenseQuery['status'] }
    const page = await MonthlyExpenseApi.page(query)
    if (disposed || current !== generation) return
    if (decidePermission('project:monthly-expense:query') !== 'allowed') { queryAllowed.value = false; rows.value = []; total.value = 0; error.value = '月度费用列表读取失败：没有查看权限'; return }
    assertMonthlyExpensePage(page)
    rows.value = page.list; total.value = page.total
  } catch (cause) { if (!disposed && current === generation) { rows.value = []; total.value = 0; error.value = monthlyFailure(cause, '月度费用列表读取') } }
  finally { if (!disposed && current === generation) loading.value = false }
}
const search = () => { if (pageNo.value === 1) void load(); else pageNo.value = 1 }
const reset = () => { Object.assign(filters, { expenseMonth: '', expenseType: '', status: '' }); search() }
const open = async (id?: string) => {
  const permission = id ? 'query' : 'create'
  if (decidePermission(`project:monthly-expense:${permission}`) !== 'allowed') { error.value = '月度费用页面打开失败：没有操作权限'; return }
  try { await navigateTo(id ? `/pages/monthly-expense/detail?id=${encodeURIComponent(id)}` : '/pages/monthly-expense/form') }
  catch { error.value = '月度费用页面打开失败：请重试' }
}
watch(pageNo, () => void load())
onShow(() => void load())
onUnload(() => { disposed = true; generation++ })
</script>

<template>
  <view class="business-page secondary-page monthly-list-page">
    <PageHeader title="月度费用" eyebrow="财务管理" back />
    <view class="filter-card zx-card">
      <label class="form-field" data-field="expenseMonth"><text>费用月份</text><BusinessMonthPicker :value="filters.expenseMonth" @change="filters.expenseMonth=eventValue($event)"><view class="picker-like">{{ formatMonthlyMonth(filters.expenseMonth) || '全部月份' }}</view></BusinessMonthPicker></label>
      <view class="filter-grid"><label class="form-field"><text>费用类型</text><BusinessPicker v-model="filters.expenseType" :options="types" title="筛选费用类型" /></label><label class="form-field"><text>状态</text><BusinessPicker v-model="filters.status" :options="statuses" title="筛选确认状态" /></label></view>
      <view class="filter-actions"><button class="secondary-submit" @click="reset">重置</button><button class="primary-submit" data-action="search" @click="search">查询</button></view>
    </view>
    <BusinessState v-if="loading" type="loading" title="月度费用加载中" />
    <BusinessState v-else-if="!queryAllowed" type="denied" title="无月度费用查看权限" :description="error" />
    <template v-else-if="error"><BusinessState type="error" title="月度费用加载失败" :description="error" /><button class="retry-action" data-action="refresh" @click="load">重新加载</button></template>
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无月度费用" description="当前筛选条件下没有月度费用记录。" />
    <view v-else class="record-list">
      <view v-for="item in rows" :key="item.id" class="business-card zx-card">
        <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ formatMonthlyMonth(item.expenseMonth) }} · {{ monthlyExpenseTypeLabel(item.expenseType) }}</text></view><text class="business-status">{{ monthlyExpenseStatusLabel(item.status) }}</text></view>
        <view class="amount-row"><text>本笔金额（元）</text><text class="data-value" data-field="totalAmount">{{ formatNumber(effectiveAmount(item.totalAmount, item.netTotalAmount)) }}</text></view>
        <view class="monthly-total"><text>同月同类型已确认合计</text><text>{{ formatTaxTotal(item.monthlyTotalAmount) }} 元</text></view>
        <view class="record-meta"><text>录入人 · {{ item.creatorName || '—' }}</text><text>{{ formatDate(item.createTime, true) }}</text></view>
        <view class="business-actions"><button data-action="detail" @click="open(item.id)">查看详情</button></view>
      </view>
      <BusinessPager v-model:page="pageNo" :page-size="10" :total="total" /><text class="list-count">共 {{ total }} 笔费用</text>
    </view>
    <FloatingAction v-if="canCreate" label="新增月度费用" @click="open()" />
  </view>
</template>

<style scoped>
.monthly-list-page{padding-bottom:40rpx}.filter-card{margin:18rpx 0;padding:0 24rpx 24rpx}.filter-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14rpx}.picker-like{display:flex;min-height:88rpx;align-items:center;padding:0 26rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;color:var(--zx-color-title);font-size:28rpx}.filter-actions{display:flex;gap:14rpx;margin-top:22rpx}.filter-actions button{flex:1;margin:0;height:76rpx;border-radius:16rpx;font-size:25rpx;line-height:76rpx}.filter-actions .primary-submit{border:0}.amount-row{display:flex;align-items:baseline;justify-content:space-between;gap:18rpx;margin-top:24rpx}.amount-row>text:first-child{color:var(--zx-color-muted);font-size:23rpx}.amount-row .data-value{color:var(--zx-color-primary-dark);font-size:34rpx;font-weight:600;overflow-wrap:anywhere}.monthly-total{display:flex;justify-content:space-between;gap:14rpx;margin-top:16rpx;color:var(--zx-color-muted);font-size:22rpx}.monthly-total>text:last-child{text-align:right;overflow-wrap:anywhere}.record-meta{display:flex;justify-content:space-between;gap:16rpx;margin-top:20rpx;color:var(--zx-color-muted);font-size:22rpx}.list-count{display:block;text-align:center;color:var(--zx-color-muted);font-size:23rpx;padding:24rpx}.retry-action{margin:20rpx 0;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:25rpx}
</style>
