<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { CompanyCostApi, companyCostCategoryLabel, companyCostSourceLabel, companyCostTypeLabel, type CompanyCostVO, type CompanyCostSummary } from '@/api/project/companyCost'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import CompanyCostDetail from './CompanyCostDetail.vue'

const props = defineProps<{ compact?: boolean }>()
const router = useRouter(), user = useUserStore()
const permitted = computed(() => { user.getPermissions; return checkPermi(['project:company-cost:query']) })
const dates = ref<string[]>([]), page = ref(1), pageSize = ref(10), total = ref(0), loading = ref(false), error = ref('')
const summary = ref<CompanyCostSummary>(), rows = ref<CompanyCostVO[]>([]), detail = ref<InstanceType<typeof CompanyCostDetail>>()
const appliedRange = ref('全部日期'), source = ref('')
let generation = 0
const load = async () => {
  const current = ++generation
  summary.value = undefined; rows.value = []; total.value = 0; error.value = ''; loading.value = false
  if (!permitted.value) return
  loading.value = true
  const range = dates.value?.length === 2 ? [...dates.value] : []
  const params = { pageNo: page.value, pageSize: pageSize.value, startDate: range[0], endDate: range[1], sourceType: source.value || undefined }
  try {
    const [value, records] = await Promise.all([CompanyCostApi.summary(params), props.compact ? Promise.resolve(undefined) : CompanyCostApi.page(params)])
    if (current !== generation || !permitted.value) return
    if (!value || !Array.isArray(value.categories) || !value.categories.every(row => typeof row.costType === 'string' && typeof row.totalAmount === 'string' && /^\d+(\.\d+)?$/.test(row.totalAmount) && Number.isSafeInteger(row.totalCount)) || !/^\d+(\.\d+)?$/.test(value.totalAmount) || !Number.isSafeInteger(value.totalCount) || value.totalCount < 0) throw new Error('汇总无效')
    summary.value = value; rows.value = records?.list || []; total.value = records?.total || 0
    appliedRange.value = range.length ? `${range[0]} 至 ${range[1]}` : '全部日期'
  } catch { if (current === generation) error.value = '公司成本统计读取失败，请重新加载' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { page.value = 1; void load() }
const openLedger = async () => { if (!permitted.value) return; try { await router.push('/project/company-cost') } catch { error.value = '公司成本明细打开失败，请重试' } }
watch(() => [permitted.value, user.getUser.id], load, { immediate: true })
onBeforeUnmount(() => { generation++ })
defineExpose({ refresh: load })
</script>
<template>
  <section v-if="permitted" class="company-overview" :class="{ compact }">
    <header><div><h2>公司成本</h2><p>{{ compact ? '独立核算 · 不计入项目成本及利润' : '独立核算，不计入项目成本、项目利润或客户利润。' }}</p></div><el-button :link="compact" :type="compact ? 'primary' : undefined" @click="openLedger">查看公司成本账本 <Icon icon="ep:arrow-right" /></el-button></header>
    <el-form v-if="!compact" inline label-position="top" class="company-filters" @submit.prevent="search">
      <el-form-item label="费用发生日期"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" range-separator="至" /></el-form-item>
      <el-form-item label="费用来源"><el-select v-model="source" clearable placeholder="全部来源" class="!w-180px"><el-option label="手工登记" value="MANUAL" /><el-option label="公司领料" value="MATERIAL_REQUISITION" /><el-option label="月度费用转入" value="MONTHLY_EXPENSE" /></el-select></el-form-item>
      <el-form-item label=" "><el-button type="primary" :loading="loading" @click="search">查询</el-button><el-button @click="dates = []; source = ''; search()">重置</el-button></el-form-item>
    </el-form>
    <div v-if="error" class="error" role="alert">{{ error }} <el-button link type="primary" @click="load">重新加载</el-button></div>
    <div v-else-if="loading" class="company-totals">正在读取公司成本…</div>
    <div v-else-if="summary" class="company-totals"><div><span>公司成本合计 · {{ appliedRange }}</span><strong>{{ formatGroupedDecimalDisplay(summary.totalAmount) }} <small>元</small></strong></div><div><span>有效记录</span><strong>{{ summary.totalCount }} <small>笔</small></strong></div><p v-if="!compact">包含手工登记、公司领料及无法分摊到项目的月度费用。项目报表按各自范围单独统计。</p></div>
    <div v-if="summary && !loading && !error" class="company-categories"><h3>支出分类</h3><div v-for="item in summary.categories" :key="item.costType"><span>{{ companyCostCategoryLabel(item.costType) }}</span><strong>{{ formatGroupedDecimalDisplay(item.totalAmount) }} 元</strong><small>{{ item.totalCount }} 笔</small></div><p v-if="!summary.categories.length">当前范围暂无公司支出。</p></div>
    <template v-if="!compact && !error && !loading">
      <el-table :data="rows" empty-text="当前条件下暂无公司成本记录">
        <el-table-column label="发生日期" min-width="130"><template #default="{ row }">{{ formatDisplayDate(row.occurDate) }}</template></el-table-column>
        <el-table-column label="费用类型" min-width="130"><template #default="{ row }">{{ companyCostTypeLabel(row) }}</template></el-table-column>
        <el-table-column label="费用来源" min-width="130"><template #default="{ row }">{{ companyCostSourceLabel(row.sourceType) }}</template></el-table-column>
        <el-table-column label="用途" prop="purpose" min-width="230" show-overflow-tooltip />
        <el-table-column label="公司成本（元）" prop="amount" align="right" min-width="150" />
        <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="detail?.open(row.id)">详情</el-button></template></el-table-column>
      </el-table>
      <div class="company-pagination"><Pagination v-model:page="page" v-model:limit="pageSize" :total="total" @pagination="load" /></div>
    </template>
    <CompanyCostDetail v-if="!compact" ref="detail" />
  </section>
</template>
<style scoped>
.company-overview{padding:24px;background:var(--ui-surface);border:1px solid var(--ui-border);border-top:3px solid var(--ui-gold-600);border-radius:12px;margin:16px 0}.company-overview header{display:flex;align-items:center;justify-content:space-between;gap:16px}h2{margin:0;font-size:20px;color:var(--ui-navy-950)}p{margin:8px 0;color:var(--ui-text-secondary);line-height:1.6;font-size:13px}.company-totals{display:flex;align-items:center;gap:40px;padding:22px 0}.company-totals span{display:block;color:var(--ui-text-secondary);font-size:13px}.company-totals strong{display:block;margin-top:8px;color:var(--ui-navy-950);font-size:28px;font-variant-numeric:tabular-nums;overflow-wrap:anywhere}.company-totals small{font-size:13px;font-weight:400}.company-totals p{max-width:450px}.company-filters{padding:20px 0 0}.error{padding:20px 0;color:var(--el-color-danger)}@media(max-width:800px){.company-overview header,.company-totals{flex-wrap:wrap;gap:16px}}
.company-categories{padding:8px 0 20px}.company-categories h3{font-size:14px;margin:0 0 12px}.company-categories>div{display:grid;grid-template-columns:minmax(120px,1fr) auto 65px;gap:24px;align-items:center;padding:12px 0;border-bottom:1px solid var(--ui-border)}.company-categories small{text-align:right;color:var(--ui-text-secondary)}.company-categories strong{font-variant-numeric:tabular-nums;color:var(--ui-navy-950)}
.company-pagination{display:flow-root}

.company-overview.compact{display:grid;grid-template-columns:minmax(170px,.8fr) minmax(230px,1fr) minmax(0,2fr);align-items:center;gap:24px;margin:0 0 16px;padding:22px 24px;border-top-width:1px;border-left:3px solid var(--ui-gold-600);border-radius:var(--ui-radius-md);box-shadow:var(--ui-shadow-card);background:linear-gradient(110deg,var(--ui-gold-050),var(--ui-surface) 34%)}
.compact header{display:block;min-width:0}.compact h2{font-size:18px}.compact header p{font-size:12px;margin:8px 0 12px}.compact header :deep(.el-button){margin:0;font-size:12px;white-space:normal;height:auto;text-align:left}
.compact .company-totals{min-width:0;display:block;padding:0 24px;border-left:1px solid var(--ui-border);border-right:1px solid var(--ui-border)}
.compact .company-totals>div+div{display:flex;gap:8px;align-items:baseline;margin-top:8px}.compact .company-totals>div+div strong{margin:0;font-size:13px}.compact .company-totals strong{font-size:30px;line-height:1.3}.compact .company-totals span{font-size:12px}
.compact .company-categories{display:grid;grid-template-columns:repeat(auto-fit,minmax(135px,1fr));gap:10px 20px;min-width:0;padding:0}.compact .company-categories h3,.compact .company-categories>p{grid-column:1/-1;margin:0}.compact .company-categories h3{color:var(--ui-text-secondary);font-size:12px;font-weight:500}.compact .company-categories>div{display:flex;min-width:0;align-items:baseline;flex-wrap:wrap;gap:5px 8px;padding:0;border:0;font-size:12px}.compact .company-categories strong{font-size:14px;overflow-wrap:anywhere}.compact .company-categories>div>span{flex-basis:100%;color:var(--ui-text-secondary);overflow-wrap:anywhere}.compact .company-categories small{font-size:11px}.compact .error{grid-column:2/-1;padding:12px 0}
@media(max-width:1200px){.company-overview.compact{grid-template-columns:minmax(160px,.8fr) minmax(0,1.2fr);gap:18px}.compact .company-totals{border-right:0}.compact .company-categories{grid-column:1/-1;border-top:1px solid var(--ui-border);padding-top:16px}}
@media(max-width:600px){.company-overview.compact{grid-template-columns:minmax(0,1fr);padding:20px;gap:16px}.compact header{display:flex;align-items:flex-start;flex-wrap:wrap}.compact header p{margin-bottom:0}.compact .company-totals{border:0;padding:0}.compact .company-categories{grid-template-columns:repeat(2,minmax(0,1fr))}.compact .error{grid-column:1}}
</style>
