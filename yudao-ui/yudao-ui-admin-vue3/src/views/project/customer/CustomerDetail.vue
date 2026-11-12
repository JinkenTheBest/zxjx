<template>
  <Dialog v-model="visible" title="客户详情" width="min(1100px, calc(100vw - 32px))" @close="close">
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <el-button v-if="error" class="mt-12px" @click="open(customerId)">重新加载</el-button>
      <template v-if="detail">
        <header class="customer-detail-hero"><span class="customer-hero__icon" aria-hidden="true"><Icon icon="ep:user" :size="25" /></span><div><span class="customer-eyebrow">CUSTOMER PROFILE</span><h2 :title="detail.customerName">{{ detail.customerName }}</h2><p>客户创建日期 · {{ formatDisplayDate(detail.customerDate) }}</p></div></header>
        <div class="customer-summary">
          <article><span>订单数（项目数）</span><strong>{{ detail.projectCount }}</strong></article>
          <article><span>项目成本合计（元）</span><strong>{{ formatDecimalDisplay(detail.totalCostAmount) }}</strong></article>
          <article><span>项目利润合计（元）</span><strong>{{ formatDecimalDisplay(detail.profitAmount) }}</strong></article>
        </div>
        <p class="customer-note">利润沿用已收金额减项目成本，按当前所属项目汇总。</p>
      </template>
    </div>
    <div class="customer-section-heading customer-project-heading"><div><span class="customer-eyebrow">PROJECT PORTFOLIO</span><h3>所属项目</h3></div><p>点击项目名称查看详情</p></div>
    <el-alert v-if="projectError" :title="projectError" type="error" :closable="false" show-icon />
    <el-button v-if="projectError" class="mt-12px" @click="loadProjects">重新加载项目</el-button>
    <template v-else>
      <el-table v-loading="projectsLoading" class="customer-table customer-project-table" :data="projects" show-overflow-tooltip empty-text="暂无项目">
        <el-table-column label="项目编号" prop="projectCode" min-width="140" />
        <el-table-column label="项目名称" min-width="150">
          <template #default="{ row }"><el-button class="customer-project-link" link type="primary" @click="openProject(row.id)"><span :title="row.projectName">{{ row.projectName }}</span></el-button></template>
        </el-table-column>
        <el-table-column label="类型" width="80"><template #default="{ row }">{{ getProjectTypeLabel(row.projectType) }}</template></el-table-column>
        <el-table-column label="状态" width="120"><template #default="{ row }">{{ getProjectStatusLabel(row.status) }}</template></el-table-column>
        <el-table-column label="产品名称" prop="productName" min-width="120" />
        <el-table-column label="数量" align="right" min-width="100"><template #default="{ row }">{{ formatDecimalDisplay(row.productQty) }}</template></el-table-column>
        <el-table-column label="单位" prop="productUnit" width="70" />
        <el-table-column label="成本（元）" align="right" min-width="120"><template #default="{ row }">{{ formatDecimalDisplay(row.totalCostAmount) }}</template></el-table-column>
        <el-table-column label="已收（元）" align="right" min-width="120"><template #default="{ row }">{{ formatDecimalDisplay(row.receivedAmount) }}</template></el-table-column>
        <el-table-column label="利润（元）" align="right" min-width="120"><template #default="{ row }">{{ formatDecimalDisplay(row.profitAmount) }}</template></el-table-column>
      </el-table>
      <div class="customer-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="loadProjects" /></div>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ProjectCustomerApi, type ProjectCustomerVO, type ProjectCustomerProjectVO } from '@/api/project/customer'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { checkPermi } from '@/utils/permission'
import { getProjectStatusLabel, getProjectTypeLabel } from '@/views/project/shared/projectDisplay'
import { customerError } from './customerError'

const router = useRouter()
const visible = ref(false)
const customerId = ref('')
const detail = ref<ProjectCustomerVO>()
const projects = ref<ProjectCustomerProjectVO[]>([])
const loading = ref(false)
const projectsLoading = ref(false)
const error = ref('')
const projectError = ref('')
const total = ref(0)
const query = reactive({ pageNo: 1, pageSize: 10 })
let generation = 0
let projectRequest = 0
const close = () => {
  generation++
  projectRequest++
  visible.value = false
  detail.value = undefined
  projects.value = []
  loading.value = false
  projectsLoading.value = false
}
const loadProjects = async () => {
  const current = ++projectRequest
  projects.value = []
  projectError.value = ''
  if (!checkPermi(['project:customer:query'])) {
    projectError.value = '客户项目加载失败：没有查看权限'
    return
  }
  projectsLoading.value = true
  try {
    const data = await ProjectCustomerApi.getCustomerProjectPage({ customerId: customerId.value, ...query })
    if (current !== projectRequest) return
    projects.value = data.list
    total.value = data.total
  } catch (cause) {
    if (current === projectRequest) projectError.value = customerError('客户项目加载失败', cause)
  } finally {
    if (current === projectRequest) projectsLoading.value = false
  }
}
const open = async (id: string) => {
  const current = ++generation
  projectRequest++
  customerId.value = id
  visible.value = true
  detail.value = undefined
  projects.value = []
  total.value = 0
  query.pageNo = 1
  error.value = ''
  projectError.value = ''
  if (!checkPermi(['project:customer:query'])) {
    error.value = '客户详情加载失败：没有查看权限'
    projectError.value = error.value
    return
  }
  loading.value = true
  const projectPromise = loadProjects()
  try {
    const data = await ProjectCustomerApi.getCustomer(id)
    if (current === generation) detail.value = data
  } catch (cause) {
    if (current === generation) error.value = customerError('客户详情加载失败', cause)
  } finally {
    if (current === generation) loading.value = false
  }
  await projectPromise
}
const openProject = (id: string) => router.push({ path: '/project/base', query: { projectId: String(id) } })
defineExpose({ open })
</script>

<style scoped lang="scss">
@use './customer.scss';
</style>
