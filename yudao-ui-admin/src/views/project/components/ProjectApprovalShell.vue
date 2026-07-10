<template>
  <div class="approval-page">
    <section class="approval-hero">
      <div>
        <div class="hero-kicker">BPM APPROVAL</div>
        <h1>审批中心</h1>
        <p>采购与财务确认仅作为 BPM 节点处理，变更需撤回后重新提交新版本。</p>
      </div>
    </section>

    <ContentWrap>
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="我的待办" name="todo" />
        <el-tab-pane label="我的已办" name="done" />
      </el-tabs>
      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        :closable="false"
        class="mb-16px"
      />
      <el-table v-loading="loading" :data="list" border stripe empty-text="暂无审批任务">
        <el-table-column label="单号" prop="applicationNo" min-width="160" align="center" />
        <el-table-column label="类型" prop="applicationType" min-width="130" align="center">
          <template #default="{ row }">{{ applicationTypeText(row.applicationType) }}</template>
        </el-table-column>
        <el-table-column label="任务" prop="taskName" min-width="150" align="center" />
        <el-table-column label="版本" prop="versionNo" width="90" align="center" />
        <el-table-column label="金额" prop="amount" min-width="130" align="center">
          <template #default="{ row }">{{ formatMoney(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="状态" prop="approvalStatus" width="120" align="center">
          <template #default="{ row }"><ProjectStatusTag :value="row.approvalStatus" /></template>
        </el-table-column>
        <el-table-column label="AI 风险" prop="aiRiskLevel" width="120" align="center">
          <template #default="{ row }"><ProjectStatusTag :value="row.aiRiskLevel" /></template>
        </el-table-column>
        <el-table-column label="创建时间" prop="createTime" min-width="170" align="center">
          <template #default="{ row }">{{ formatDateText(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="150" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="activeTab === 'todo'" link type="success" @click="openApprove(row)">
              处理
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <el-drawer v-model="detailVisible" title="审批详情" size="52%">
      <el-skeleton :loading="detailLoading" animated>
        <el-descriptions v-if="detail.application" :column="2" border>
          <el-descriptions-item label="申请单号">
            {{ detail.application.applicationNo }}
          </el-descriptions-item>
          <el-descriptions-item label="申请类型">
            {{ applicationTypeText(detail.application.applicationType) }}
          </el-descriptions-item>
          <el-descriptions-item label="版本">
            v{{ detail.application.versionNo || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="审批状态">
            <ProjectStatusTag :value="detail.application.approvalStatus" />
          </el-descriptions-item>
          <el-descriptions-item label="金额">
            {{ formatMoney(detail.application.amount) }}
          </el-descriptions-item>
          <el-descriptions-item label="AI 风险">
            <ProjectStatusTag :value="detail.application.aiRiskLevel" />
          </el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">版本链</el-divider>
        <el-timeline>
          <el-timeline-item
            v-for="version in detail.versionChain || []"
            :key="`${version.applicationType}-${version.applicationId}`"
            :timestamp="`v${version.versionNo || '-'}`"
          >
            {{ version.applicationNo }} / <ProjectStatusTag :value="version.approvalStatus" />
          </el-timeline-item>
        </el-timeline>

        <el-divider content-position="left">AI 证据</el-divider>
        <el-alert
          v-if="detail.aiResult"
          :title="detail.aiResult.summary || '暂无摘要'"
          type="warning"
          show-icon
          :closable="false"
        />
        <el-empty v-else description="暂无 AI 证据" />
      </el-skeleton>
    </el-drawer>

    <Dialog v-model="approveVisible" title="处理审批" width="520px">
      <el-form label-width="90px">
        <el-form-item label="处理意见">
          <el-input
            v-model="approveReason"
            type="textarea"
            :rows="4"
            placeholder="请输入审批意见"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="danger" :loading="actionLoading" @click="handleReject">驳回</el-button>
        <el-button type="primary" :loading="actionLoading" @click="handleApprove">通过</el-button>
      </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import { ProjectApi } from '@/api/project'
import ProjectStatusTag from './ProjectStatusTag.vue'
import { formatDateText, formatMoney } from './format'

defineOptions({ name: 'ProjectApprovalShell' })

const message = useMessage()
const activeTab = ref<'todo' | 'done'>('todo')
const loading = ref(false)
const detailLoading = ref(false)
const actionLoading = ref(false)
const loadError = ref('')
const list = ref<any[]>([])
const total = ref(0)
const detailVisible = ref(false)
const approveVisible = ref(false)
const currentRow = ref<any>()
const detail = ref<any>({})
const approveReason = ref('同意，进入下一节点')
const queryParams = reactive({ pageNo: 1, pageSize: 10 })

const applicationTypeText = (value: string) => {
  const map: Record<string, string> = {
    cost_apply: '费用申请',
    material_requisition: '领料申请'
  }
  return map[value] || value || '-'
}

const getErrorMessage = (error: unknown) => {
  if (error instanceof Error) return error.message
  if (typeof error === 'string') return error
  return '审批数据加载失败，请检查登录态、权限或 BPM 流程状态'
}

const getList = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const data =
      activeTab.value === 'todo'
        ? await ProjectApi.getApprovalTodoPage(queryParams)
        : await ProjectApi.getApprovalDonePage(queryParams)
    list.value = data?.list || []
    total.value = Number(data?.total || 0)
  } catch (error) {
    list.value = []
    total.value = 0
    loadError.value = getErrorMessage(error)
  } finally {
    loading.value = false
  }
}

const handleTabChange = () => {
  queryParams.pageNo = 1
  getList()
}

const openDetail = async (row: any) => {
  currentRow.value = row
  detail.value = {}
  detailVisible.value = true
  if (!row.processInstanceId) return
  detailLoading.value = true
  try {
    detail.value = await ProjectApi.getApprovalDetail(row.processInstanceId, row.taskId)
  } catch (error) {
    message.error(getErrorMessage(error))
  } finally {
    detailLoading.value = false
  }
}

const openApprove = (row: any) => {
  currentRow.value = row
  approveReason.value = '同意，进入下一节点'
  approveVisible.value = true
}

const handleApprove = async () => {
  if (!currentRow.value?.taskId) return
  actionLoading.value = true
  try {
    await ProjectApi.approveTask({ id: currentRow.value.taskId, reason: approveReason.value })
    message.success('审批已通过')
    approveVisible.value = false
    await getList()
  } finally {
    actionLoading.value = false
  }
}

const handleReject = async () => {
  if (!currentRow.value?.taskId) return
  if (!approveReason.value.trim()) {
    message.warning('驳回必须填写原因')
    return
  }
  actionLoading.value = true
  try {
    await ProjectApi.rejectTask({ id: currentRow.value.taskId, reason: approveReason.value })
    message.success('审批已驳回')
    approveVisible.value = false
    await getList()
  } finally {
    actionLoading.value = false
  }
}

onMounted(() => {
  getList()
})
</script>

<style scoped lang="scss">
.approval-hero {
  padding: 24px 28px;
  margin-bottom: 16px;
  background: linear-gradient(135deg, #ffffff, #fbf7ef);
  border: 1px solid rgba(199, 162, 101, 0.3);
  border-radius: 8px;
}

.hero-kicker {
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 800;
  color: #9b7433;
}

.approval-hero h1 {
  margin: 0;
  font-size: 26px;
  color: #172033;
}

.approval-hero p {
  margin: 8px 0 0;
  color: #667085;
}
</style>
