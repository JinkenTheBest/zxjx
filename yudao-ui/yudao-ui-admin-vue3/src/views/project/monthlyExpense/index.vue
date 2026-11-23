<template>
  <div class="monthly-expense-page">
    <header class="monthly-expense-hero">
      <div><p class="monthly-expense-eyebrow">财务管理 · 月度费用台账</p><div class="monthly-expense-title"><span class="monthly-expense-icon"><Icon icon="ep:calendar" :size="26" /></span><div><h1>月度费用</h1><p>登记制造费用与五险一金，按月份核对已确认费用。</p></div></div></div>
      <div class="monthly-expense-actions"><el-button :disabled="loading" plain @click="load"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button><el-button v-if="checkPermi(['project:monthly-expense:create'])" data-test="monthly-expense-create" type="primary" @click="formRef?.open('create')"><Icon icon="ep:plus" class="mr-5px" />新增费用</el-button></div>
    </header>
    <ContentWrap class="monthly-expense-card">
      <div class="monthly-expense-section-heading"><h2>筛选费用</h2><span>按费用月份、类型和确认状态查询</span></div>
      <el-form :model="query" inline label-width="76px" class="monthly-expense-filter" @submit.prevent="search">
        <el-form-item label="费用月份"><el-date-picker v-model="query.expenseMonth" type="month" value-format="YYYY-MM" format="YYYY年MM月" placeholder="全部月份" class="!w-190px" /></el-form-item>
        <el-form-item label="费用类型"><el-select v-model="query.expenseType" clearable placeholder="全部类型" class="!w-180px"><el-option label="制造费用" value="manufacturing" /><el-option label="五险一金" value="social_insurance" /></el-select></el-form-item>
        <el-form-item label="确认状态"><el-select v-model="query.status" clearable placeholder="全部状态" class="!w-150px"><el-option label="待确认" value="pending" /><el-option label="已确认" value="confirmed" /></el-select></el-form-item>
        <el-form-item><el-button data-test="monthly-expense-search" type="primary" @click="search"><Icon icon="ep:search" class="mr-5px" />搜索</el-button><el-button data-test="monthly-expense-reset" @click="reset">重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap class="monthly-expense-card" :body-style="{ padding: '0' }">
      <div class="monthly-expense-list-heading"><div><p class="monthly-expense-eyebrow">费用录入记录</p><h2>月度费用明细</h2></div><span v-if="!loading && !error">共 <strong>{{ total }}</strong> 笔</span></div>
      <div v-if="error" class="monthly-expense-error" role="alert"><span>{{ error }}</span><el-button data-test="monthly-expense-retry" @click="load">重新加载</el-button></div>
      <template v-else>
        <el-table v-loading="loading" :data="list" row-key="id" class="monthly-expense-table" empty-text="暂无月度费用记录">
          <el-table-column label="费用月份" prop="expenseMonth" min-width="115" />
          <el-table-column label="费用类型" min-width="120"><template #default="{ row }">{{ monthlyExpenseTypeLabel(row.expenseType) }}</template></el-table-column>
          <el-table-column label="本笔金额（元）" align="right" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(monthlyExpenseEffectiveAmount(row)) }}</template></el-table-column>
          <el-table-column label="确认状态" width="110"><template #default="{ row }"><el-tag :type="row.status === 'confirmed' ? 'success' : 'info'" effect="plain">{{ monthlyExpenseStatusLabel(row.status) }}</el-tag></template></el-table-column>
          <el-table-column label="当月同类型已确认总额（元）" align="right" min-width="235" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.monthlyTotalAmount, 2, true) }}</template></el-table-column>
          <el-table-column label="录入人" min-width="110" show-overflow-tooltip><template #default="{ row }">{{ row.creatorName || '未提供' }}</template></el-table-column>
          <el-table-column label="录入时间" min-width="175" show-overflow-tooltip><template #default="{ row }">{{ formatDisplayDateTime(row.createTime) }}</template></el-table-column>
          <el-table-column label="确认人" min-width="110" show-overflow-tooltip><template #default="{ row }">{{ row.status === 'confirmed' ? row.confirmUserName || '未提供' : '—' }}</template></el-table-column>
          <el-table-column label="确认时间" min-width="175" show-overflow-tooltip><template #default="{ row }">{{ row.confirmTime ? formatDisplayDateTime(row.confirmTime) : '—' }}</template></el-table-column>
          <el-table-column label="操作" width="225" :fixed="list.length ? 'right' : false"><template #default="{ row }"><el-button v-if="checkPermi(['project:monthly-expense:query'])" data-test="monthly-expense-detail" link type="primary" @click="detailRef?.open(row.id)">详情</el-button><el-button v-if="checkPermi(['project:monthly-expense:update'])" link type="primary" @click="formRef?.open('update', row.id)">修改金额</el-button><el-button v-if="row.status === 'pending' && checkPermi(['project:monthly-expense:confirm'])" link type="primary" @click="formRef?.open('confirm', row.id)">确认费用</el-button></template></el-table-column>
        </el-table>
        <div class="monthly-expense-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" /></div>
      </template>
    </ContentWrap>
    <MonthlyExpenseForm ref="formRef" @success="saved" />
    <MonthlyExpenseDetail ref="detailRef" @edit="formRef?.open('update', $event)" @confirm="formRef?.open('confirm', $event)" />
  </div>
</template>
<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { MonthlyExpenseApi, monthlyExpenseEffectiveAmount, monthlyExpenseTypeLabel, monthlyExpenseStatusLabel, type MonthlyExpenseQuery, type MonthlyExpenseRecord } from '@/api/project/monthlyExpense'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import MonthlyExpenseForm from './MonthlyExpenseForm.vue'
import MonthlyExpenseDetail from './MonthlyExpenseDetail.vue'

defineOptions({ name: 'ProjectMonthlyExpense' })
const formRef = ref<InstanceType<typeof MonthlyExpenseForm>>()
const detailRef = ref<InstanceType<typeof MonthlyExpenseDetail>>()
const query = reactive<MonthlyExpenseQuery>({ pageNo: 1, pageSize: 10, expenseMonth: '', expenseType: '', status: '' })
const list = ref<MonthlyExpenseRecord[]>([]), total = ref(0), loading = ref(false), error = ref('')
let generation = 0
const load = async () => {
  const current = ++generation; error.value = ''
  if (!checkPermi(['project:monthly-expense:query'])) { list.value = []; total.value = 0; loading.value = false; error.value = '月度费用列表查询失败：没有查看权限'; return }
  loading.value = true
  try {
    const result = await MonthlyExpenseApi.page({ ...query, expenseMonth: query.expenseMonth || undefined, expenseType: query.expenseType || undefined, status: query.status || undefined })
    if (current === generation) { list.value = result.list; total.value = result.total }
  } catch { if (current === generation) error.value = '月度费用列表查询失败：请核对权限或网络后重新加载' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { query.pageNo = 1; void load() }
const reset = () => { query.expenseMonth = ''; query.expenseType = ''; query.status = ''; search() }
const saved = () => { void load(); void detailRef.value?.refresh() }
onMounted(load)
onBeforeUnmount(() => { generation++ })
</script>
<style scoped lang="scss">@use './monthlyExpense.scss';</style>
