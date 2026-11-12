<template>
  <div class="customer-page">
    <header class="customer-hero" aria-labelledby="customer-page-title">
      <div>
        <p class="customer-eyebrow">CUSTOMER ARCHIVE · 客户档案</p>
        <div class="customer-hero__title">
          <span class="customer-hero__icon" aria-hidden="true"><Icon icon="ep:user" :size="25" /></span>
          <div><h1 id="customer-page-title">客户管理</h1><small>维护客户档案，查看所属项目及成本、利润。</small></div>
        </div>
      </div>
      <div class="customer-hero__actions">
        <el-button :disabled="loading" plain @click="getList"><Icon class="mr-5px" icon="ep:refresh" />刷新</el-button>
        <el-button v-hasPermi="['project:customer:create']" type="primary" @click="formRef?.open()"><Icon class="mr-5px" icon="ep:plus" />新增客户</el-button>
      </div>
      <div class="customer-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>
    <ContentWrap class="customer-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="customer-section-heading"><div><span class="customer-eyebrow">FILTERS</span><h2>筛选客户</h2></div><p>按客户名称查找档案</p></div>
      <el-form class="customer-filter-form" :model="query" :inline="true" label-width="80px" @submit.prevent="handleQuery">
        <el-form-item label="客户名称"><el-input v-model="query.customerName" class="customer-name-input" clearable placeholder="请输入客户名称" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item>
          <el-button v-hasPermi="['project:customer:query']" type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap class="customer-data-card" :body-style="{ padding: '0' }" :aria-busy="loading">
      <div class="customer-data-card__header">
        <div><span class="customer-eyebrow">CUSTOMER LIST</span><h2>客户档案列表</h2></div>
        <div v-if="!error && !loading" class="customer-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>
      <div v-if="error" class="customer-state" role="alert">
        <Icon icon="ep:warning" :size="24" /><div><strong>客户列表暂时无法加载</strong><p>{{ error }}</p></div>
        <el-button :disabled="loading" plain type="primary" @click="getList">重新加载</el-button>
      </div>
      <template v-else>
        <el-table v-loading="loading" class="customer-table" :data="list" empty-text="暂无客户">
          <el-table-column label="客户名称" prop="customerName" min-width="220" show-overflow-tooltip><template #default="{ row }"><strong class="customer-name">{{ row.customerName }}</strong></template></el-table-column>
          <el-table-column label="客户创建日期" min-width="160"><template #default="{ row }">{{ formatDisplayDate(row.customerDate) }}</template></el-table-column>
          <el-table-column label="操作" width="160" align="center" :fixed="list.length ? 'right' : false">
            <template #default="{ row }">
              <el-button v-hasPermi="['project:customer:query']" link type="primary" @click="detailRef?.open(String(row.id))">详情</el-button>
              <el-button v-hasPermi="['project:customer:update']" link type="primary" @click="formRef?.open(String(row.id))">编辑</el-button>
            </template>
          </el-table-column>
          <template #empty><div class="customer-empty"><span><Icon icon="ep:user" :size="30" /></span><strong>当前条件下暂无客户</strong><p>可调整筛选条件，或新增客户档案。</p></div></template>
        </el-table>
        <div class="customer-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="getList" /></div>
      </template>
    </ContentWrap>
    <CustomerForm ref="formRef" @success="getList" />
    <CustomerDetail ref="detailRef" />
  </div>
</template>

<script setup lang="ts">
import { ProjectCustomerApi, type ProjectCustomerVO } from '@/api/project/customer'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import CustomerForm from './CustomerForm.vue'
import CustomerDetail from './CustomerDetail.vue'
import { customerError } from './customerError'

defineOptions({ name: 'ProjectCustomer' })
const route = useRoute()
const formRef = ref<InstanceType<typeof CustomerForm>>()
const detailRef = ref<InstanceType<typeof CustomerDetail>>()
const query = reactive({ pageNo: 1, pageSize: 10, customerName: '' })
const list = ref<ProjectCustomerVO[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
let requestId = 0
const getList = async () => {
  const current = ++requestId
  error.value = ''
  if (!checkPermi(['project:customer:query'])) {
    error.value = '客户列表加载失败：没有查看权限'
    return
  }
  loading.value = true
  try {
    const data = await ProjectCustomerApi.getCustomerPage({ ...query })
    if (current !== requestId) return
    list.value = data.list
    total.value = data.total
  } catch (cause) {
    if (current === requestId) error.value = customerError('客户列表加载失败', cause)
  } finally {
    if (current === requestId) loading.value = false
  }
}
const handleQuery = async () => { query.pageNo = 1; await getList() }
const resetQuery = () => { query.customerName = ''; return handleQuery() }
const openRouteCustomer = () => {
  const id = route.query.customerId
  if (typeof id === 'string' && id) detailRef.value?.open(id)
}
watch(() => route.query.customerId, openRouteCustomer)
onMounted(() => { void getList(); openRouteCustomer() })
</script>

<style scoped lang="scss">
@use './customer.scss';
</style>
