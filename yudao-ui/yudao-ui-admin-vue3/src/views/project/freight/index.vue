<template>
  <div class="freight-page">
    <header class="freight-hero">
      <div><p class="freight-eyebrow">FREIGHT · 运费台账</p><div class="freight-title"><span class="freight-icon"><Icon icon="ep:van" :size="26" /></span><div><h1>运费管理</h1><p>登记回厂、出厂运费，按项目核对分配与成本。</p></div></div></div>
      <div class="freight-actions"><el-button :disabled="loading" plain @click="load"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button><el-button v-hasPermi="['project:freight:create']" type="primary" @click="formRef?.open()"><Icon icon="ep:plus" class="mr-5px" />新增运费</el-button></div>
    </header>
    <ContentWrap class="freight-card">
      <div class="freight-section-heading"><h2>筛选运费</h2><span>按项目、方向和发生日期查询</span></div>
      <el-form :model="query" inline label-width="76px" class="freight-filter" @submit.prevent="search">
        <el-form-item label="项目"><ProjectSelect v-model="query.projectId" class="!w-240px" /></el-form-item>
        <el-form-item label="运费方向"><el-select v-model="query.direction" clearable placeholder="全部方向" class="!w-150px"><el-option label="回厂" value="INBOUND" /><el-option label="出厂" value="OUTBOUND" /></el-select></el-form-item>
        <el-form-item label="发生日期"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" range-separator="至" class="!w-270px" /></el-form-item>
        <el-form-item><el-button type="primary" @click="search"><Icon icon="ep:search" class="mr-5px" />搜索</el-button><el-button @click="reset">重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap class="freight-card" :body-style="{ padding: '0' }">
      <div class="freight-list-heading"><div><p class="freight-eyebrow">已提交记录</p><h2>运费明细</h2></div><span v-if="!loading && !error">共 <strong>{{ total }}</strong> 笔</span></div>
      <div v-if="error" class="freight-error" role="alert"><span>{{ error }}</span><el-button @click="load">重新加载</el-button></div>
      <template v-else>
        <el-table v-loading="loading" :data="list" class="freight-table" empty-text="暂无运费记录">
          <el-table-column label="运费单号" prop="id" min-width="150" show-overflow-tooltip />
          <el-table-column label="发生日期" min-width="130"><template #default="{ row }">{{ formatDisplayDate(row.occurDate) }}</template></el-table-column>
          <el-table-column label="方向" width="90"><template #default="{ row }"><el-tag :type="row.direction === 'INBOUND' ? 'success' : 'info'" effect="plain">{{ row.direction === 'INBOUND' ? '回厂' : '出厂' }}</el-tag></template></el-table-column>
          <el-table-column label="有效运费总额（元）" min-width="170" align="right" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTaxMoney(row.effectiveTotalAmount ?? row.totalAmount, 2, true) }}</template>
          </el-table-column>
          <el-table-column label="项目及有效承担额" min-width="280" show-overflow-tooltip>
            <template #default="{ row }">{{ describeAllocations(row.allocations) }}</template>
          </el-table-column>
          <el-table-column label="录入人" min-width="110" show-overflow-tooltip><template #default="{ row }">{{ row.operatorName || row.operatorUserId }}</template></el-table-column>
          <el-table-column label="操作" width="90" :fixed="list.length ? 'right' : false"><template #default="{ row }"><el-button v-hasPermi="['project:freight:query']" link type="primary" @click="detailRef?.open(row.id)">详情</el-button></template></el-table-column>
        </el-table>
        <div class="freight-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" /></div>
      </template>
    </ContentWrap>
    <FreightForm ref="formRef" @success="load" />
    <FreightDetail ref="detailRef" />
  </div>
</template>
<script setup lang="ts">
import { FreightApi, type FreightVO, type FreightAllocation } from '@/api/project/freight'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import FreightForm from './FreightForm.vue'
import FreightDetail from './FreightDetail.vue'
defineOptions({ name: 'ProjectFreight' })
const route = useRoute()
const formRef = ref<InstanceType<typeof FreightForm>>(), detailRef = ref<InstanceType<typeof FreightDetail>>()
const query = reactive({ pageNo: 1, pageSize: 10, projectId: undefined as string | undefined, direction: '' })
const dates = ref<string[]>([]), list = ref<FreightVO[]>([]), total = ref(0), loading = ref(false), error = ref('')
const describeAllocations = (allocations: FreightAllocation[]) => allocations.map(item =>
  `${item.projectName}：${formatTaxMoney(item.effectiveAllocatedAmount ?? item.netAllocatedAmount ?? item.allocatedAmount)} 元`
).join('；')
let generation = 0
const load = async () => {
  const current = ++generation; error.value = ''
  if (!checkPermi(['project:freight:query'])) { error.value = '运费列表查询失败：没有查看权限'; return }
  loading.value = true
  try {
    const data = await FreightApi.page({ ...query, startDate: dates.value?.[0], endDate: dates.value?.[1] })
    if (current === generation) { list.value = data.list; total.value = data.total }
  } catch { if (current === generation) error.value = '运费列表查询失败：请核对权限或网络后重新加载' }
  finally { if (current === generation) loading.value = false }
}
const search = () => { query.pageNo = 1; void load() }
const reset = () => { query.projectId = undefined; query.direction = ''; dates.value = []; search() }
const openRoute = () => { if (typeof route.query.freightId === 'string') void detailRef.value?.open(route.query.freightId) }
watch(() => route.query.freightId, openRoute)
onMounted(() => { void load(); openRoute() })
</script>
<style scoped lang="scss">@use './freight.scss';</style>
