<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, reactive, ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import { getFreightPage, type Freight } from '@/api/freight'
import { getProjectOptions } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { eventValue, formatDate } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxTotal } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 10
const rows = ref<Freight[]>([]), projects = ref<PickerOption[]>([])
const pageNo = ref(1), total = ref(0), loading = ref(false), error = ref('')
const filters = reactive({ projectId: '', direction: '', startDate: '', endDate: '' })
const queryPermission = computed(() => decidePermission('project:freight:query'))
const canCreate = computed(() => decidePermission('project:freight:create') === 'allowed')
const directions: PickerOption[] = [{ label: '全部方向', value: '' }, { label: '回厂', value: 'INBOUND' }, { label: '出厂', value: 'OUTBOUND' }]
const directionLabel = (value: string) => value === 'INBOUND' ? '回厂' : value === 'OUTBOUND' ? '出厂' : value

const load = async () => {
  if (!await requireSession()) return
  if (queryPermission.value !== 'allowed') { rows.value = []; total.value = 0; error.value = '运费列表读取：当前账号没有查看权限'; return }
  if (filters.startDate && filters.endDate && filters.startDate > filters.endDate) { error.value = '运费查询：开始日期不能晚于结束日期'; return }
  loading.value = true; error.value = ''
  try {
    const [page, options] = await Promise.all([
      getFreightPage({ pageNo: pageNo.value, pageSize: PAGE_SIZE, projectId: filters.projectId || undefined, direction: filters.direction || undefined, startDate: filters.startDate || undefined, endDate: filters.endDate || undefined }),
      projects.value.length ? Promise.resolve([]) : getProjectOptions()
    ])
    rows.value = page.list; total.value = page.total
    if (options.length) projects.value = options.map((item) => ({ label: item.name, value: item.id }))
  } catch (reason) { rows.value = []; total.value = 0; error.value = reason instanceof Error ? reason.message : '运费列表读取：加载失败，请重试' }
  finally { loading.value = false }
}
const search = () => { if (pageNo.value === 1) void load(); else pageNo.value = 1 }
const reset = () => { Object.assign(filters, { projectId: '', direction: '', startDate: '', endDate: '' }); search() }
const openCreate = () => navigateTo('/pages/freight/form')
const openDetail = (id: string) => navigateTo(`/pages/freight/detail?id=${encodeURIComponent(id)}`)
watch(pageNo, () => void load())
onShow(() => void load())
</script>

<template>
  <view class="business-page freight-page secondary-page">
    <PageHeader title="运费管理" eyebrow="FREIGHT" back />
    <view class="freight-intro zx-card"><view><text>运费台账</text><text class="data-value">回厂与出厂费用清晰分配</text><text>一笔可关联多个项目，提交后直接计入项目成本。</text></view></view>
    <view class="filter-card zx-card"><text class="filter-title">筛选运费</text>
      <label class="form-field"><text>项目</text><BusinessPicker v-model="filters.projectId" :options="[{label:'全部项目',value:''},...projects]" /></label>
      <label class="form-field"><text>方向</text><BusinessPicker v-model="filters.direction" :options="directions" placeholder="全部方向" /></label>
      <view class="date-grid"><label class="form-field"><text>开始日期</text><BusinessDatePicker :value="filters.startDate" @change="filters.startDate=eventValue($event)"><view class="picker-like">{{ filters.startDate || '不限' }}</view></BusinessDatePicker></label><label class="form-field"><text>结束日期</text><BusinessDatePicker :value="filters.endDate" @change="filters.endDate=eventValue($event)"><view class="picker-like">{{ filters.endDate || '不限' }}</view></BusinessDatePicker></label></view>
      <view class="filter-actions"><button class="secondary-action" @click="reset">重置</button><button class="primary-action" @click="search">查询</button></view>
    </view>
    <BusinessState v-if="queryPermission === 'denied'" type="denied" title="无运费查看权限" description="请联系管理员配置运费查看权限。" />
    <BusinessState v-else-if="loading" type="loading" title="运费记录加载中" />
    <BusinessState v-else-if="error" type="error" title="运费记录加载失败" :description="error" @click="load" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无运费记录" description="当前筛选条件下没有已提交运费。" />
    <view v-else class="freight-list"><view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">运费单 {{ item.id }}</text><text class="business-card__sub">{{ formatDate(item.occurDate) }} · {{ item.operatorName || item.operatorUserId }}</text></view><text class="business-status">{{ directionLabel(item.direction) }}</text></view>
      <view class="business-grid"><view><text>运费总额</text><text>{{ formatTaxTotal(effectiveAmount(item.totalAmount, item.effectiveTotalAmount)) }} 元</text></view><view><text>关联项目</text><text>{{ item.allocations.length }} 个</text></view></view>
      <view class="allocation-summary"><text v-for="allocation in item.allocations" :key="allocation.projectId">{{ allocation.projectName || allocation.projectCode }}：{{ effectiveAmount(allocation.allocatedAmount, allocation.netAllocatedAmount) }}元</text></view>
      <view class="business-actions"><button @click="openDetail(item.id)">查看详情</button></view>
    </view></view><BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" /><text class="list-end">共 {{ total }} 笔运费</text></view>
    <view class="empty-gap" />
  <FloatingAction v-if="canCreate" label="新增运费" @click="openCreate" />
  </view>
</template>

<style scoped lang="scss">
.freight-page{padding-bottom:60rpx}.freight-intro{display:flex;align-items:flex-end;justify-content:space-between;gap:20rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8,#edf9f5)}.freight-intro>view{display:flex;min-width:0;flex:1;flex-direction:column;gap:7rpx}.freight-intro view text:first-child{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.freight-intro .data-value{font-size:29rpx}.freight-intro view text:last-child{color:var(--zx-color-muted);font-size:21rpx;line-height:1.5}.freight-intro button{flex:none;height:70rpx;margin:0;padding:0 20rpx;border:0;line-height:70rpx}.filter-card{margin:18rpx 0;padding:24rpx}.filter-title{font-size:28rpx;font-weight:900}.date-grid{display:grid;grid-template-columns:1fr 1fr;gap:12rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;font-size:23rpx}.filter-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx;margin-top:18rpx}.filter-actions button{height:72rpx;margin:0;line-height:72rpx}.secondary-action{border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-primary-dark)}.primary-action{border:0;background:var(--zx-color-primary);color:#fff}.freight-list{display:flex;flex-direction:column}.allocation-summary{display:flex;flex-direction:column;gap:7rpx;margin-top:14rpx;padding:16rpx;border-radius:14rpx;background:#f8fafc;color:var(--zx-color-muted);font-size:20rpx}.list-end{padding:10rpx 0;color:var(--zx-color-muted);font-size:21rpx;text-align:center}
.allocation-summary text{overflow-wrap:anywhere}
</style>
