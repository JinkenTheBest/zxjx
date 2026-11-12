<template>
  <Dialog
    v-model="visible"
    :title="isPurchaseDetail ? '采购审批详情' : '计划审批详情'"
    width="min(1120px, calc(100vw - 32px))"
    @close="clearDetail"
  >
    <div v-loading="detailLoading" class="plan-approval-detail">
      <div
        v-if="detailError"
        class="plan-approval-detail__error flex items-center gap-12px"
        aria-live="polite"
      >
        <el-alert :closable="false" :title="detailError" show-icon type="error" />
        <el-button plain type="primary" @click="retryDetail">重新加载</el-button>
      </div>
      <div v-else-if="detail" class="plan-approval-detail__layout">
        <section class="plan-approval-detail__summary" aria-labelledby="plan-approval-detail-title">
          <div class="plan-approval-detail__summary-header">
            <div>
              <span class="plan-approval-detail__eyebrow">APPROVAL RECORD</span>
              <h2 id="plan-approval-detail-title">{{ detail.planNo }}</h2>
              <p>{{ isPurchaseDetail ? '采购审批单' : '计划审批单' }}<span v-if="detail.projectId"> · 项目 {{ formatBusinessName(detail.projectName, detail.projectId) }}</span></p>
            </div>
            <div
              class="plan-approval-detail__status"
              aria-live="polite"
              :aria-label="`审批状态：${getStatusMeta(detail.status).label}`"
            >
              <span>当前状态</span>
              <el-tag :type="getStatusMeta(detail.status).type">
                {{ getStatusMeta(detail.status).label }}
              </el-tag>
            </div>
          </div>
          <div class="plan-approval-detail__summary-grid">
            <div>
              <span>计划类型</span>
              <strong>{{ getPlanApprovalTypeLabel(detail.planType) }}</strong>
            </div>
            <div>
              <span>供应商</span>
              <strong>{{ detail.supplier || '-' }}</strong>
            </div>
            <div>
              <span>申请金额</span>
              <strong>{{ isUnpricedPurchase(detail) ? '待采购定价' : formatDecimalDisplay(detail.amount, '-') }}</strong>
            </div>
            <div>
              <span>预算金额</span>
              <strong>{{ detail.budget || '-' }}</strong>
            </div>
          </div>
        </section>

        <section class="plan-approval-detail__section" aria-labelledby="plan-approval-detail-info">
          <div class="plan-approval-detail__section-header">
            <h3 id="plan-approval-detail-info">基础信息</h3>
            <span>业务字段</span>
          </div>
          <el-descriptions :column="2" border>
            <el-descriptions-item :label="isPurchaseDetail ? '采购名称' : '计划名称'">{{ detail.planNo }}</el-descriptions-item>
            <el-descriptions-item v-if="detail.projectId" label="项目名称">{{ formatBusinessName(detail.projectName, detail.projectId) }}</el-descriptions-item>
            <el-descriptions-item label="计划类型">
              {{ getPlanApprovalTypeLabel(detail.planType) }}
            </el-descriptions-item>
            <el-descriptions-item label="供应商">{{ detail.supplier || '-' }}</el-descriptions-item>
            <el-descriptions-item label="申请金额">{{ isUnpricedPurchase(detail) ? '待采购定价' : formatDecimalDisplay(detail.amount, '-') }}</el-descriptions-item>
            <el-descriptions-item label="预算金额">{{ detail.budget || '-' }}</el-descriptions-item>
            <el-descriptions-item label="申请人">
              {{ formatBusinessName(detail.applicantUserName, detail.applicantUserId) }}
            </el-descriptions-item>
            <el-descriptions-item label="申请部门">
              {{ formatBusinessName(detail.applicantDeptName, detail.applicantDeptId) }}
            </el-descriptions-item>
            <el-descriptions-item label="提交时间">{{
              formatDisplayDateTime(detail.submitTime, detail.submitTime ? '时间异常' : '—')
            }}</el-descriptions-item>
            <el-descriptions-item label="通过时间">{{
              formatDisplayDateTime(detail.approveTime, detail.approveTime ? '时间异常' : '—')
            }}</el-descriptions-item>
            <el-descriptions-item label="创建时间" :span="2">
              {{ formatDisplayDateTime(detail.createTime, detail.createTime ? '时间异常' : '—') }}
            </el-descriptions-item>
          </el-descriptions>
        </section>

        <PurchaseItems v-if="detail.purchaseItems?.length" :model-value="detail.purchaseItems" :project-id="detail.projectId" :project-name="detail.projectName" readonly />

        <section
          class="plan-approval-detail__section"
          aria-labelledby="plan-approval-detail-content"
        >
          <div class="plan-approval-detail__section-header">
            <h3 id="plan-approval-detail-content">申请依据</h3>
            <span>提交时保留</span>
          </div>
          <div class="plan-approval-detail__copy-grid">
            <div>
              <span>计划内容</span>
              <p>{{ detail.content || '-' }}</p>
            </div>
            <div>
              <span>申请原因</span>
              <p>{{ detail.reason || '-' }}</p>
            </div>
          </div>
        </section>

        <section class="plan-approval-detail__section" aria-labelledby="plan-approval-detail-files">
          <div class="plan-approval-detail__section-header">
            <h3 id="plan-approval-detail-files">附件、扩展信息与备注</h3>
            <span>{{ detail.attachmentUrls?.length ?? 0 }} 个附件</span>
          </div>
          <div class="plan-approval-detail__attachments">
            <template v-if="detail.attachmentUrls?.length">
              <el-link
                v-for="(url, index) in detail.attachmentUrls"
                :key="`${url}-${index}`"
                :href="url"
                target="_blank"
                >附件 {{ index + 1 }}</el-link
              >
            </template>
            <span v-else>-</span>
          </div>
          <div
            v-if="detail.customData && Object.keys(detail.customData).length"
            class="plan-approval-detail__custom-fields"
          >
            <span>自定义字段</span>
            <div inert aria-label="只读自定义字段">
              <CustomFieldsEditor :model-value="detail.customData" readonly />
            </div>
          </div>
          <div class="plan-approval-detail__remark">
            <span>备注</span>
            <p>{{ detail.remark || '-' }}</p>
          </div>
        </section>

        <ProjectApplicationApprovalActions
          v-if="detail.processInstanceId"
          :application-no="detail.planNo"
          :process-instance-id="detail.processInstanceId"
          @completed="handleApprovalCompleted"
        />

        <aside class="plan-approval-detail__side-panel" aria-label="审批轨迹与操作记录">
          <ProjectApprovalTracePanel business-type="plan-approval" :business-id="detail.id" />
          <div class="plan-approval-detail__logs">
            <div class="plan-approval-detail__section-header">
              <h3>操作记录</h3>
              <span>可追溯</span>
            </div>
            <ProjectOperationLogPanel
              :scope="{
                type: 'object',
                projectId: detail.projectId,
                objectCode: 'project_plan_approval',
                bizId: detail.id
              }"
            />
          </div>
        </aside>
      </div>
    </div>
  </Dialog>
</template>

<script lang="ts" setup>
import PurchaseItems from './PurchaseItems.vue'
import { isUnpricedPurchase } from './purchaseItems'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { ref } from 'vue'
import { ProjectPlanApprovalApi, type ProjectPlanApprovalVO } from '@/api/project/planApproval'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectApplicationApprovalActions from '@/views/project/shared/ProjectApplicationApprovalActions.vue'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import { normalizePlanApprovalType, getPlanApprovalTypeLabel } from './planApprovalTypes'

defineOptions({ name: 'ProjectPlanApprovalDetailDialog' })

type StatusMeta = (status: string) => { label: string; type?: string }

defineProps<{
  getStatusMeta: StatusMeta
}>()
const emit = defineEmits<{ completed: [] }>()

const visible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailId = ref<string>()
const detail = ref<ProjectPlanApprovalVO>()
const isPurchaseDetail = computed(() => normalizePlanApprovalType(detail.value?.planType || '') === 'purchase')
let detailRequestId = 0
const runLatestDetailRequest = createLatestRequest()

const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  await runLatestDetailRequest({
    request: ProjectPlanApprovalApi.getPlan,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailError.value = ''
      detail.value = undefined
    },
    onSuccess: (data: ProjectPlanApprovalVO) => {
      if (requestId !== detailRequestId) return
      detail.value = data
    },
    onError: () => {
      if (requestId !== detailRequestId) return
      detailError.value = '计划审批详情加载失败，请重试'
    },
    onFinish: () => {
      if (requestId !== detailRequestId) return
      detailLoading.value = false
    }
  })
}

const open = async (id: string) => {
  detailId.value = id
  visible.value = true
  await loadDetail(id)
}

const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}

const reloadIfOpen = async (id: string) => {
  if (visible.value && detailId.value === id) await loadDetail(id)
}

const handleApprovalCompleted = async () => {
  if (detailId.value) await loadDetail(detailId.value)
  emit('completed')
}

const clearDetail = () => {
  detailRequestId += 1
  detailLoading.value = false
  detailId.value = undefined
  detail.value = undefined
  detailError.value = ''
}

defineExpose({ open, reloadIfOpen })
</script>

<style scoped>
.plan-approval-detail {
  color: var(--ui-text);
}

.plan-approval-detail__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}

.plan-approval-detail__error,
.plan-approval-detail__summary,
.plan-approval-detail__section,
.plan-approval-detail__side-panel {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.plan-approval-detail__error {
  grid-column: 1 / -1;
  min-height: 160px;
  align-items: flex-start;
  padding: 20px;
}

.plan-approval-detail__summary {
  grid-column: 1;
  padding: 20px;
  border-top: 3px solid var(--ui-gold-400);
  background:
    radial-gradient(circle at 88% 12%, rgb(40 120 232 / 8%), transparent 31%),
    linear-gradient(135deg, var(--ui-gold-050), #fff 58%);
}

.plan-approval-detail__summary-header,
.plan-approval-detail__section-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
}

.plan-approval-detail__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.plan-approval-detail__summary h2 {
  margin: 5px 0 4px;
  color: var(--ui-navy-950);
  font-size: 22px;
  overflow-wrap: anywhere;
}

.plan-approval-detail__summary p,
.plan-approval-detail__section p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.plan-approval-detail__status {
  display: grid;
  justify-items: end;
  gap: 6px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-detail__summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--ui-border);
}

.plan-approval-detail__summary-grid div,
.plan-approval-detail__copy-grid div {
  display: grid;
  gap: 5px;
}

.plan-approval-detail__summary-grid span,
.plan-approval-detail__copy-grid span,
.plan-approval-detail__custom-fields > span,
.plan-approval-detail__remark span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-detail__summary-grid strong {
  color: var(--ui-navy-800);
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}

.plan-approval-detail__section,
.plan-approval-detail__side-panel {
  padding: 18px;
}

.plan-approval-detail__section {
  grid-column: 1;
}

.plan-approval-detail__side-panel {
  position: static;
  grid-row: auto;
  grid-column: 1;
  min-width: 0;
  align-self: stretch;
}

.plan-approval-detail__side-panel :deep(*) {
  min-width: 0;
}

.plan-approval-detail__side-panel :deep(p),
.plan-approval-detail__side-panel :deep(dd),
.plan-approval-detail__side-panel :deep(td) {
  overflow-wrap: anywhere;
}

.plan-approval-detail__section-header {
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--ui-border);
}

.plan-approval-detail__section-header h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.plan-approval-detail__section-header span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-detail__copy-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}

.plan-approval-detail__attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 16px;
  min-height: 28px;
}

.plan-approval-detail__custom-fields,
.plan-approval-detail__remark {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--ui-border);
}

.plan-approval-detail__custom-fields > div {
  margin-top: 10px;
}

.plan-approval-detail__custom-fields :deep(.custom-field-row) {
  grid-template-columns: minmax(120px, 0.9fr) minmax(150px, 1.4fr);
  background: var(--ui-canvas);
}

.plan-approval-detail__custom-fields :deep(.custom-field-add),
.plan-approval-detail__custom-fields :deep(.custom-field-remove) {
  display: none;
}

.plan-approval-detail__remark p {
  margin-top: 5px;
}


.plan-approval-detail__logs {
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--ui-border);
}

.plan-approval-detail :deep(.el-button:focus-visible),
.plan-approval-detail :deep(.el-link:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 22%);
  outline-offset: 2px;
}

@media (max-width: 900px) {
  .plan-approval-detail__layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .plan-approval-detail__summary,
  .plan-approval-detail__section,
  .plan-approval-detail__side-panel {
    position: static;
    grid-row: auto;
    grid-column: 1;
  }

  .plan-approval-detail__summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .plan-approval-detail__summary-header,
  .plan-approval-detail__copy-grid {
    grid-template-columns: minmax(0, 1fr);
    flex-direction: column;
  }

  .plan-approval-detail__status {
    justify-items: start;
  }
}

@media (prefers-reduced-motion: reduce) {
  .plan-approval-detail,
  .plan-approval-detail :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
