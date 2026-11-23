<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { getCostLedgerPage, costSourceTarget, COST_SOURCES, COST_TYPES, type CostLedgerRow } from '@/api/costLedger'
import { getProjectOptions } from '@/api/projectProcess'
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, eventValue } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { decidePermission } from '@/platform/permissions'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { authState } from '@/stores/auth'

const query = reactive({ projectId: '', sourceType: '', costType: '', startDate: '', endDate: '' })
const rows = ref<CostLedgerRow[]>([]), projects = ref<Array<{ label: string; value: string }>>([]), pageNo = ref(1), total = ref(0)
const loading = ref(false), error = ref(''), allowed = computed(() => { authState.permissions; authState.token; return decidePermission('project:cost-ledger:query') })
const options = (values: Record<string, string>) => [{ label: '全部', value: '' }, ...Object.entries(values).map(([value, label]) => ({ value, label }))]
let generation = 0, active = false, disposed = false
const clear = () => { generation++; rows.value = []; total.value = 0; loading.value = false }
const load = async () => {
  clear()
  if (!active || disposed || allowed.value !== 'allowed') return
  if (Boolean(query.startDate) !== Boolean(query.endDate) || query.startDate && query.startDate > query.endDate) { error.value = '成本明细查询：请选择完整且先后正确的起止日期'; return }
  const current = generation, token = authState.token
  loading.value = true; error.value = ''
  try {
    const result = await getCostLedgerPage({ pageNo: pageNo.value, pageSize: 20, projectId: query.projectId || undefined, sourceType: query.sourceType || undefined, costType: query.costType || undefined, startDate: query.startDate, endDate: query.endDate })
    if (current !== generation || !active || token !== authState.token || allowed.value !== 'allowed') return
    rows.value = result.list; total.value = result.total
  } catch (cause) { if (current === generation && active) error.value = cause instanceof Error ? cause.message : '成本明细读取：加载失败，请重试' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { if (pageNo.value !== 1) pageNo.value = 1; else void load() }
const reset = () => { Object.assign(query, { projectId: '', sourceType: '', costType: '', startDate: '', endDate: '' }); search() }
const monthlySourceName = (row: CostLedgerRow) =>
  row.sourceType === 'monthly_manufacturing_allocation' || row.sourceType === 'monthly_social_insurance_allocation'
    ? row.sourceDescription?.trim() : undefined
const canOpen = (row: CostLedgerRow) => { const target = costSourceTarget(row); return target && decidePermission(target.permission) === 'allowed' }
const open = async (row: CostLedgerRow) => { const target = costSourceTarget(row); if (target && decidePermission(target.permission) === 'allowed') await navigateTo(target.url) }
onLoad(params => { query.projectId = normalizeLongId(params?.projectId) || '' })
onShow(async () => {
  active = true
  if (!await requireSession() || !active || disposed || allowed.value !== 'allowed') return
  const current = ++generation, token = authState.token
  try { const result = await getProjectOptions(); if (current === generation && active && token === authState.token) projects.value = result.map(item => ({ value: item.id, label: item.name })) }
  catch (cause) { if (current === generation && active) { error.value = cause instanceof Error ? cause.message : '成本项目读取失败'; return } }
  if (current === generation && active) await load()
})
watch(pageNo, () => void load())
watch(() => [authState.permissions, authState.token], () => { clear(); projects.value = []; if (active && allowed.value === 'allowed') void load() })
onHide(() => { active = false; clear(); projects.value = [] })
onUnload(() => { disposed = true; active = false; clear(); projects.value = [] })
</script>
<template>
  <view class="business-page secondary-page">
    <PageHeader title="成本台账" eyebrow="财务明细" back />
    <BusinessState v-if="allowed !== 'allowed'" type="denied" title="无成本台账查看权限" description="请联系管理员核对已有菜单权限。" />
    <template v-else>
      <view class="form-card zx-card">
        <text class="form-card__title">筛选成本</text>
        <label class="form-field"><text>项目</text><BusinessPicker v-model="query.projectId" :options="[{label:'全部项目',value:''},...projects]" title="选择项目" /></label>
        <label class="form-field"><text>来源类型</text><BusinessPicker v-model="query.sourceType" :options="options(COST_SOURCES)" title="选择成本来源" /></label>
        <label class="form-field"><text>费用类型</text><BusinessPicker v-model="query.costType" :options="options(COST_TYPES)" title="选择费用类型" /></label>
        <view class="business-grid"><view class="form-field"><text>开始日期</text><BusinessDatePicker :value="query.startDate" @change="query.startDate=eventValue($event)"><view class="picker-like">{{ query.startDate || '不限' }}</view></BusinessDatePicker></view><view class="form-field"><text>结束日期</text><BusinessDatePicker :value="query.endDate" @change="query.endDate=eventValue($event)"><view class="picker-like">{{ query.endDate || '不限' }}</view></BusinessDatePicker></view></view>
        <view class="business-actions"><button @click="reset">重置</button><button class="primary" :disabled="loading" @click="search">查询</button></view>
      </view>
      <BusinessState v-if="loading" type="loading" title="正在读取成本明细" />
      <BusinessState v-else-if="error" type="error" title="成本明细读取失败" :description="error" />
      <template v-else><text class="cost-count">共 {{ total }} 条有效成本记录</text><BusinessState v-if="!rows.length" type="empty" title="暂无符合条件的成本" />
        <view v-for="row in rows" :key="row.id" class="business-card zx-card">
          <view class="business-card__head"><text class="business-card__title">{{ row.projectName || '项目名称未提供' }}</text><text>{{ row.amount }} 元</text></view>
          <text class="business-card__sub">{{ COST_TYPES[row.costType] || row.costType }} · {{ COST_SOURCES[row.sourceType] || '其他业务来源' }}</text>
          <view class="detail-list">
            <view class="detail-row"><text>来源单据</text><text>{{ monthlySourceName(row) || row.sourceNo || '来源名称未提供' }}</text></view>
            <view v-if="row.sourceDescription && !monthlySourceName(row)" class="detail-row"><text>业务说明</text><text>{{ row.sourceDescription }}</text></view>
            <view class="detail-row"><text>发生日期</text><text>{{ formatDate(row.occurDate) }}</text></view>
            <view class="detail-row"><text>创建时间</text><text>{{ formatDate(row.createTime, true) }}</text></view>
            <view v-if="row.remark" class="detail-row"><text>备注</text><text>{{ row.remark }}</text></view>
          </view>
          <view v-if="canOpen(row)" class="business-actions"><button @click="open(row)">查看来源</button></view>
        </view><BusinessPager v-model:page="pageNo" :page-size="20" :total="total" />
      </template>
    </template>
  </view>
</template>
<style scoped>
.cost-count{display:block;margin:28rpx 0 18rpx;color:var(--zx-color-muted);font-size:24rpx}.business-card__head>text:last-child{color:var(--zx-color-primary-dark);font-weight:600}.business-card{margin-top:20rpx}
</style>
