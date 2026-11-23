<template>
  <div class="company-cost-page">
    <header class="company-cost-hero">
      <div><p class="company-cost-eyebrow">COMPANY COST · 公司运营台账</p><div class="company-cost-title"><span class="company-cost-icon"><Icon icon="ep:office-building" :size="26" /></span><div><h1>公司成本</h1><p>记录公司运营支出，按日期、类型与来源核对费用。</p></div></div></div>
      <div class="company-cost-actions"><el-button :disabled="loading" plain @click="load"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button><el-button v-hasPermi="['project:company-cost:create']" type="primary" @click="formRef?.open()"><Icon icon="ep:plus" class="mr-5px" />新增费用</el-button></div>
    </header>
    <ContentWrap class="company-cost-card">
      <div class="company-cost-section-heading"><h2>筛选费用</h2><span>公司费用独立核算，不计入项目及客户利润</span></div>
      <el-form :model="query" inline label-width="76px" class="company-cost-filter" @submit.prevent="search">
        <el-form-item label="费用日期"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" range-separator="至" class="!w-270px" /></el-form-item>
        <el-form-item label="费用类型"><el-input v-model="query.costType" placeholder="输入费用类型" clearable class="!w-180px" /></el-form-item>
        <el-form-item label="费用来源"><el-select v-model="query.sourceType" clearable placeholder="全部来源" class="!w-180px"><el-option label="手工登记" value="MANUAL" /><el-option label="公司领料" value="MATERIAL_REQUISITION" /><el-option label="月度费用转入" value="MONTHLY_EXPENSE" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="search"><Icon icon="ep:search" class="mr-5px" />搜索</el-button><el-button @click="reset">重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap class="company-cost-card" :body-style="{ padding: '0' }">
      <div class="company-cost-list-heading"><div><p class="company-cost-eyebrow">已入账记录</p><h2>公司费用明细</h2></div><div v-if="!loading && !error && summary" class="company-cost-summary"><span>筛选合计 <strong>{{ formatTaxMoney(summary.totalAmount, 2, true) }}</strong> 元</span><span>{{ summary.totalCount }} 笔记录</span></div></div>
      <el-alert v-if="sourceError" :title="sourceError" type="error" :closable="false" show-icon />
      <div v-if="error" class="company-cost-error" role="alert"><span>{{ error }}</span><el-button @click="load">重新加载</el-button></div>
      <template v-else>
        <el-table v-loading="loading" :data="list" class="company-cost-table" empty-text="暂无公司费用记录">
          <el-table-column label="记录编号" prop="id" min-width="135" show-overflow-tooltip />
          <el-table-column label="费用日期" min-width="120"><template #default="{ row }">{{ formatDisplayDate(row.occurDate) }}</template></el-table-column>
          <el-table-column label="费用类型" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ companyCostTypeLabel(row) }}</template></el-table-column>
          <el-table-column label="金额（元）" align="right" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.netAmount ?? row.amount) }}</template></el-table-column>
          <el-table-column label="费用来源" min-width="135" show-overflow-tooltip><template #default="{ row }">{{ companyCostSourceLabel(row.sourceType) }}</template></el-table-column>
          <el-table-column label="来源单据" min-width="210" show-overflow-tooltip><template #default="{ row }"><span v-if="row.sourceType === 'MANUAL'">手工登记</span><el-button v-else link type="primary" :disabled="!canOpenSource(row)" @click="openSource(row)">{{ companyCostSourceReference(row) }}</el-button></template></el-table-column>
          <el-table-column label="用途" prop="purpose" min-width="220" show-overflow-tooltip />
          <el-table-column label="录入人" min-width="110" show-overflow-tooltip><template #default="{ row }">{{ row.operatorName || row.operatorUserId }}</template></el-table-column>
          <el-table-column label="操作" width="90" :fixed="list.length ? 'right' : false"><template #default="{ row }"><el-button v-hasPermi="['project:company-cost:query']" link type="primary" @click="detailRef?.open(row.id)">详情</el-button></template></el-table-column>
        </el-table>
        <div class="company-cost-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" /></div>
      </template>
    </ContentWrap>
    <CompanyCostForm ref="formRef" @success="load" />
    <CompanyCostDetail ref="detailRef" />
  </div>
</template>
<script setup lang="ts">
import { CompanyCostApi, companyCostSourceLabel, companyCostSourceReference, companyCostSourcePermission, companyCostTypeLabel, type CompanyCostVO, type CompanyCostSummary } from '@/api/project/companyCost'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import CompanyCostForm from './CompanyCostForm.vue'
import CompanyCostDetail from './CompanyCostDetail.vue'
defineOptions({ name: 'ProjectCompanyCost' })
const formRef = ref<InstanceType<typeof CompanyCostForm>>(), detailRef = ref<InstanceType<typeof CompanyCostDetail>>()
const query = reactive({ pageNo: 1, pageSize: 10, costType: '', sourceType: '' })
const dates = ref<string[]>([]), list = ref<CompanyCostVO[]>([]), total = ref(0), summary = ref<CompanyCostSummary>()
const loading = ref(false), error = ref('')
const sourceError = ref('')
const canOpenSource = (row: CompanyCostVO) => { const permission = companyCostSourcePermission(row.sourceType); return !permission || checkPermi([permission]) }
const openSource = async (row: CompanyCostVO) => { sourceError.value = ''; try { await detailRef.value?.openSource(row) } catch (cause) { sourceError.value = cause instanceof Error ? cause.message : '公司成本来源打开失败：请重新加载后重试' } }
let generation = 0
const load = async () => {
  const current = ++generation; error.value = ''; sourceError.value = ''; summary.value = undefined
  if (!checkPermi(['project:company-cost:query'])) { loading.value = false; error.value = '公司成本列表查询失败：没有查看权限'; return }
  loading.value = true
  const params = { ...query, startDate: dates.value?.[0], endDate: dates.value?.[1] }
  try {
    const [page, result] = await Promise.all([CompanyCostApi.page(params), CompanyCostApi.summary(params)])
    if (current === generation) { if (!checkPermi(['project:company-cost:query'])) { list.value = []; throw new Error('没有查看权限') }; list.value = page.list; total.value = page.total; summary.value = result }
  } catch { if (current === generation) error.value = '公司成本列表查询失败：请核对权限或网络后重新加载' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { query.pageNo = 1; void load() }
const reset = () => { query.costType = ''; query.sourceType = ''; dates.value = []; search() }
onMounted(load)
onBeforeUnmount(() => { generation++ })
</script>
<style scoped lang="scss">@use './companyCost.scss';</style>
