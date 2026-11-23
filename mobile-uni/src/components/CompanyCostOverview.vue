<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { onShow, onHide } from '@dcloudio/uni-app'
import { companyCostCategoryLabel, companyCostSourceLabel, getCompanyCostPage, getCompanyCostSummary, type CompanyCost, type CompanyCostSummary } from '@/api/companyCost'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'
import { navigateTo } from '@/platform/navigation'
import { eventValue, formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxTotal } from '@/domain/taxAmount'
import BusinessDatePicker from './BusinessDatePicker.vue'
import BusinessPicker from './BusinessPicker.vue'
const sourceOptions = [{ label: '全部来源', value: '' }, { label: '手工登记', value: 'MANUAL' }, { label: '公司领料', value: 'MATERIAL_REQUISITION' }, { label: '月度费用转入', value: 'MONTHLY_EXPENSE' }]
const source = ref('')

const props = defineProps<{ compact?: boolean }>()
const permitted = computed(() => { authState.permissions; authState.ready; return decidePermission('project:company-cost:query') === 'allowed' })
const startDate = ref(''), endDate = ref(''), page = ref(1), total = ref(0), loading = ref(false), error = ref('')
const summary = ref<CompanyCostSummary>(), rows = ref<CompanyCost[]>([]), appliedRange = ref('全部日期')
let generation = 0, active = true, disposed = false
const load = async () => {
  const current = ++generation, token = authState.token
  summary.value = undefined; rows.value = []; total.value = 0; error.value = ''; loading.value = false
  if (!permitted.value || !active || disposed) return
  if (startDate.value && endDate.value && startDate.value > endDate.value) { error.value = '开始日期不能晚于结束日期'; return }
  const params = { pageNo: page.value, pageSize: 10, sourceType: source.value || undefined, startDate: startDate.value || undefined, endDate: endDate.value || undefined }
  loading.value = true
  try {
    const [value, records] = await Promise.all([getCompanyCostSummary(params), props.compact ? Promise.resolve(undefined) : getCompanyCostPage(params)])
    if (current !== generation || token !== authState.token || !permitted.value || !active || disposed) return
    if (!value || typeof value.totalAmount !== 'string' || !/^\d+(\.\d+)?$/.test(value.totalAmount) || !Number.isSafeInteger(value.totalCount)
      || !Array.isArray(value.categories) || !value.categories.every(row => typeof row.costType === 'string' && typeof row.totalAmount === 'string' && /^\d+(\.\d+)?$/.test(row.totalAmount) && Number.isSafeInteger(row.totalCount))) throw new Error('分类数据缺失')
    summary.value = value; rows.value = records?.list || []; total.value = records?.total || 0
    appliedRange.value = params.startDate || params.endDate ? `${params.startDate || '最早'} 至 ${params.endDate || '至今'}` : '全部日期'
  } catch { if (current === generation && active && !disposed) error.value = '公司成本统计读取失败，请重新加载' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { page.value = 1; void load() }
const open = async (id?: string) => { if (!permitted.value) return; try { await navigateTo(id ? `/pages/company-cost/detail?id=${encodeURIComponent(id)}` : '/pages/company-cost/index') } catch { error.value = '公司成本明细打开失败，请重试' } }
watch(() => [permitted.value, authState.token], () => { if (active) void load(); else { generation++; summary.value = undefined; rows.value = [] } })
onMounted(load)
onShow(() => { if (!active) { active = true; void load() } })
onHide(() => { active = false; generation++; summary.value = undefined; rows.value = []; loading.value = false })
onBeforeUnmount(() => { disposed = true; generation++ })
defineExpose({ refresh: load })
</script>
<template>
  <view v-if="permitted" class="company-overview" :class="{ compact }">
    <view class="heading"><text>公司成本</text><button @click="open()">查看账本 ›</button></view>
    <text class="note">{{ compact ? '独立核算 · 不计入项目成本及利润' : '公司支出独立核算，不计入项目成本、项目利润或客户利润。' }}</text>
    <view v-if="!compact" class="company-filters"><BusinessDatePicker :value="startDate" title="开始日期" @change="startDate = eventValue($event)"><view class="date">{{ startDate || '开始日期' }}</view></BusinessDatePicker><BusinessDatePicker :value="endDate" title="结束日期" @change="endDate = eventValue($event)"><view class="date">{{ endDate || '结束日期' }}</view></BusinessDatePicker><view class="source-filter"><BusinessPicker :model-value="source" :options="sourceOptions" title="费用来源" @update:model-value="source = String($event)" /></view><button :disabled="loading" @click="search">查询</button><button @click="startDate = ''; endDate = ''; source = ''; search()">重置</button></view>
    <view v-if="error" class="error">{{ error }}<button @click="load">重新加载</button></view>
    <text v-else-if="loading" class="note">正在读取公司支出…</text>
    <template v-else-if="summary">
      <text class="note">公司成本合计 · {{ appliedRange }}</text><view class="total">{{ formatTaxTotal(summary.totalAmount) }} <text>元 · {{ summary.totalCount }} 笔</text></view>
      <text class="subtitle">支出分类</text>
      <view class="categories">
      <view v-for="item in summary.categories" :key="item.costType" class="category"><text>{{ companyCostCategoryLabel(item.costType) }}</text><view><text>{{ formatTaxTotal(item.totalAmount) }} 元</text><text class="note">{{ item.totalCount }} 笔</text></view></view>
      </view>
      <text v-if="!summary.categories.length" class="note">当前范围暂无公司支出。</text>
      <template v-if="!compact"><text class="subtitle">支出明细</text><view v-for="row in rows" :key="row.id" class="record" @click="open(row.id)"><view class="heading"><text>{{ companyCostCategoryLabel(row.costType) }}</text><text>{{ formatNumber(effectiveAmount(row.amount, row.netAmount)) }} 元</text></view><text class="note">{{ formatDate(row.occurDate) }} · {{ companyCostSourceLabel(row.sourceType) }}</text><text class="note">{{ row.purpose || '未填写用途' }}</text><text class="detail-link">查看详情 ›</text></view><view class="pages"><button :disabled="page <= 1 || loading" @click="page--; load()">上一页</button><text>第 {{ page }} 页</text><button :disabled="page * 10 >= total || loading" @click="page++; load()">下一页</button></view></template>
    </template>
  </view>
</template>
<style scoped>
.company-overview{margin:24rpx 0;padding:28rpx;background:#fff;border-radius:20rpx;border-top:5rpx solid #c99228}.heading,.category,.pages{display:flex;justify-content:space-between;align-items:center;gap:18rpx}.heading{font-size:30rpx;font-weight:600;color:var(--zx-color-title)}.heading button,.company-filters button,.pages button,.error button{margin:0;padding:0 20rpx;font-size:24rpx;line-height:68rpx;background:#e9efea;color:var(--zx-color-primary-dark);border-radius:12rpx}.note{display:block;margin-top:12rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.6;overflow-wrap:anywhere}.total{margin:16rpx 0 28rpx;font-size:44rpx;font-weight:700;color:var(--zx-color-title);overflow-wrap:anywhere}.total text{font-size:23rpx;font-weight:400}.subtitle{display:block;margin:28rpx 0 12rpx;font-size:28rpx;font-weight:600}.category{padding:20rpx 0;border-bottom:1rpx solid var(--zx-color-border);font-size:26rpx}.category>view{text-align:right}.company-filters{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:20rpx;margin:28rpx 0}.date{padding:20rpx 16rpx;border:1rpx solid var(--zx-color-border);border-radius:10rpx;font-size:24rpx}.record{padding:24rpx 0;border-bottom:1rpx solid var(--zx-color-border)}.record .heading{font-size:27rpx}.detail-link{display:block;margin-top:12rpx;font-size:24rpx;color:var(--zx-color-primary-dark)}.pages{margin-top:28rpx;font-size:24rpx}.error{padding:20rpx 0;color:var(--zx-color-danger)}button::after{border:0}button[disabled]{opacity:.45}
.source-filter{grid-column:1/-1;min-width:0}
.company-filters>view{min-width:0}.company-filters button{width:100%;min-width:0;white-space:nowrap}.company-filters .date{min-width:0;overflow:hidden;white-space:nowrap;text-overflow:ellipsis;background:#fff}

.compact{border:1rpx solid var(--zx-color-border);border-left:5rpx solid #c99228;background:linear-gradient(120deg,#fffaf0,#fff 60%)}.compact .total{margin:12rpx 0 20rpx;font-size:40rpx}.compact .subtitle{margin:0 0 16rpx;font-size:23rpx;color:var(--zx-color-muted);font-weight:400}.compact .categories{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:18rpx 24rpx;border-top:1rpx solid var(--zx-color-border);padding-top:20rpx}.compact .category{display:block;min-width:0;padding:0;border:0;font-size:23rpx;overflow-wrap:anywhere}.compact .category>text{color:var(--zx-color-muted)}.compact .category>view{display:flex;align-items:baseline;flex-wrap:wrap;gap:8rpx;margin-top:6rpx;text-align:left}.compact .category>view>text:first-child{font-weight:600;font-variant-numeric:tabular-nums}.compact .category .note{margin:0;font-size:20rpx}
.record .heading>text:last-child,.category>view{min-width:0;text-align:right;overflow-wrap:anywhere}
</style>
