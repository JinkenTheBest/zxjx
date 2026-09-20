<template>
  <main
    class="page page-with-nav approval-detail-page"
    :class="{ 'page-with-action-bar': canApprove }"
    data-motion="page-enter"
  >
    <van-nav-bar fixed left-arrow title="审批详情" class="luxury-nav" @click-left="goBack(router)" />

    <section v-if="loading" class="detail-state-card page-loading" aria-live="polite">
      <van-loading color="#2878e8" vertical>加载审批详情</van-loading>
    </section>

    <section v-else-if="loadError" class="failure-card detail-failure" role="alert">
      <span class="state-kicker">详情加载失败</span>
      <strong>{{ loadError }}</strong>
      <p>当前流程上下文已保留，重新加载不会提交任何审批动作。</p>
      <van-button
        data-testid="approval-detail-retry"
        class="secondary-action"
        :loading="loading"
        @click="retryLoad"
      >重新加载</van-button>
    </section>

    <section v-else-if="detail?.application" class="detail-shell">
      <article class="approval-detail-header" data-testid="approval-detail-header">
        <div class="detail-heading">
          <div>
            <p class="eyebrow">审批单据</p>
            <h1 class="detail-title">{{ detail.application.applicationNo || '审批任务' }}</h1>
            <p class="detail-subtitle">
              {{ typeText(detail.application.applicationType) }} · 项目 {{ relatedName(detail.application.projectName, detail.application.projectId) }}
            </p>
          </div>
          <div class="detail-status-block">
            <span>当前状态</span>
            <span
              data-testid="approval-detail-status"
              :data-status="detail.application.approvalStatus || 'processing'"
            >
              <van-tag
                :color="statusColor(detail.application.approvalStatus)"
                :text-color="statusTextColor(detail.application.approvalStatus)"
              >{{ statusText(detail.application.approvalStatus) }}</van-tag>
            </span>
          </div>
        </div>
        <div class="flow-track" aria-hidden="true">
          <span class="flow-node is-complete" />
          <span class="flow-line" />
          <span class="flow-node is-current" />
          <span class="flow-line" />
          <span class="flow-node" />
        </div>
        <p class="detail-hero-note">先核对申请摘要、业务数据和审批轨迹，再执行当前节点动作。</p>
      </article>

      <section class="detail-panel" data-testid="approval-detail-summary">
        <div class="section-heading">
          <div>
            <p class="section-overline">申请信息</p>
            <h2 class="section-title compact-title">申请摘要</h2>
          </div>
          <span>V{{ detail.application.versionNo || 1 }}</span>
        </div>
        <div class="summary-grid">
          <article>
            <span>申请类型</span>
            <strong>{{ typeText(detail.application.applicationType) }}</strong>
          </article>
          <article>
            <span>申请金额</span>
            <strong>{{ amountText(detail.application.amount) }}</strong>
          </article>
          <article>
            <span>申请人</span>
            <strong>{{ relatedName(detail.application.applicantUserName, detail.application.applicantUserId) }}</strong>
          </article>
          <article>
            <span>风险等级</span>
            <strong>{{ riskText(aiResult?.riskLevel) }}</strong>
          </article>
        </div>
        <dl class="description-list">
          <div><dt>申请部门</dt><dd>{{ relatedName(detail.application.applicantDeptName, detail.application.applicantDeptId) }}</dd></div>
          <div><dt>当前任务</dt><dd>{{ detail.application.taskName || '-' }}</dd></div>
          <div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(detail.application.createTime, detail.application.createTime ? '时间异常' : '—') }}</dd></div>
          <div v-if="detail.application.endTime"><dt>处理时间</dt><dd>{{ formatDisplayDateTime(detail.application.endTime, '时间异常') }}</dd></div>
          <div v-if="detail.application.reason"><dt>当前意见</dt><dd>{{ detail.application.reason }}</dd></div>
        </dl>
      </section>

      <section v-if="processSummary.length || processFields.length || processAttachmentUrls.length || processCustomData" class="detail-panel">
        <div class="section-heading">
          <div>
            <p class="section-overline">业务信息</p>
            <h2 class="section-title compact-title">流程业务信息</h2>
          </div>
        </div>
        <dl v-if="processSummary.length" class="description-list context-list">
          <div v-for="item in processSummary" :key="item.label">
            <dt>{{ item.label }}</dt>
            <dd>{{ item.value }}</dd>
          </div>
        </dl>
        <dl v-if="processFields.length" class="description-list context-list">
          <div v-for="item in processFields" :key="item.label">
            <dt>{{ item.label }}</dt>
            <dd>{{ item.value }}</dd>
          </div>
        </dl>
        <FileUploadField
          v-if="processAttachmentUrls.length"
          :model-value="processAttachmentUrls"
          label="业务附件"
          readonly
        />
        <CustomFieldsEditor
          v-if="processCustomData"
          :model-value="processCustomData"
          class="readonly-custom-fields"
          readonly
        />
      </section>

      <section v-if="detail.application.applicationType === 'material_requisition'" class="detail-panel">
        <div class="section-heading">
          <div>
            <p class="section-overline">申请物料</p>
            <h2 class="section-title compact-title">领料明细</h2>
          </div>
          <span v-if="Array.isArray(detail.materialItems)">{{ detail.materialItems.length }} 项</span>
        </div>
        <p v-if="detail.materialItems == null" class="remark-text">当前审批详情未提供领料明细。</p>
        <p v-else-if="!Array.isArray(detail.materialItems)" class="remark-text">领料明细数据格式异常。</p>
        <p v-else-if="!detail.materialItems.length" class="remark-text">当前领料单暂无明细。</p>
        <template v-else>
          <dl v-for="(item, index) in detail.materialItems" :key="item?.id || index" class="description-list">
            <template v-if="item">
              <div><dt>物料名称</dt><dd>{{ relatedName(item.materialName, item.materialId) }}</dd></div>
              <div><dt>数量</dt><dd>{{ formatDisplayNumber(item.qty) }}</dd></div>
              <div><dt>单价</dt><dd>{{ amountText(item.unitPrice) }}</dd></div>
              <div><dt>总价</dt><dd>{{ amountText(item.amount) }}</dd></div>
            </template>
            <div v-else><dt>物料 {{ index + 1 }}</dt><dd>明细数据异常</dd></div>
          </dl>
        </template>
      </section>

      <section v-if="detail.purchaseItems?.length" class="detail-panel">
        <PlanPurchaseItems :model-value="detail.purchaseItems" :project-id="String(detail.application?.projectId || '')" :project-name="detail.application?.projectName" readonly />
      </section>

      <section v-if="aiResult" class="detail-panel ai-panel">
        <div class="ai-heading">
          <div>
            <p class="section-overline">辅助分析</p>
            <h2 class="section-title compact-title">AI 辅助意见</h2>
          </div>
          <van-tag :color="riskColor(aiResult.riskLevel)" text-color="#25211a">
            {{ riskText(aiResult.riskLevel) }}
          </van-tag>
        </div>
        <p class="ai-summary">{{ aiSummary }}</p>
        <div class="ai-meta">
          <span>{{ aiResult.modelName === 'rule-engine-v1' ? '规则分析' : '辅助分析' }}</span>
        </div>
        <van-collapse v-if="aiEvidenceRows.length" v-model="aiEvidenceOpen" class="ai-collapse">
          <van-collapse-item title="依据数据" name="evidence">
            <dl class="ai-evidence">
              <div v-for="item in aiEvidenceRows" :key="item.label">
                <dt>{{ item.label }}</dt>
                <dd>{{ item.value }}</dd>
              </div>
            </dl>
          </van-collapse-item>
        </van-collapse>
        <p v-else class="remark-text">该结果未提供可展示的业务依据。</p>
      </section>

      <section class="detail-panel">
        <div class="section-heading">
          <div>
            <p class="section-overline">历史版本</p>
            <h2 class="section-title compact-title">版本链</h2>
          </div>
          <span>{{ versionChain.length }} 个版本</span>
        </div>
        <div v-if="versionChain.length" class="version-list">
          <div v-for="version in versionChain" :key="String(version.applicationId)" class="version-row">
            <div class="version-main">
              <strong>V{{ version.versionNo || 1 }} · {{ version.applicationNo || '-' }}</strong>
              <span>{{ version.latestFlag === false ? '历史版本' : version.latestFlag === true ? '当前版本' : '版本标记未提供' }}</span>
            </div>
            <div class="version-side">
              <van-tag :color="statusColor(version.approvalStatus)" :text-color="statusTextColor(version.approvalStatus)">
                {{ statusText(version.approvalStatus) }}
              </van-tag>
              <span v-if="version.amount !== undefined">{{ amountText(version.amount) }}</span>
            </div>
          </div>
        </div>
        <p v-else class="remark-text">暂无版本记录</p>
      </section>

      <section class="detail-panel">
        <ApprovalTracePanel :trace="approvalTrace" />
      </section>

      <section v-if="canApprove" class="detail-panel action-panel">
        <div class="section-heading">
          <div>
            <p class="section-overline">审批处理</p>
            <h2 class="section-title compact-title">处理意见</h2>
          </div>
          <span>最多 500 字</span>
        </div>
        <van-field
          v-model="reason"
          label="审批意见"
          type="textarea"
          rows="4"
          maxlength="500"
          show-word-limit
          placeholder="通过可留空；驳回时必须说明原因"
        />
        <p class="action-helper">意见和当前审批动作将在确认后提交；提交期间请勿重复操作。</p>
      </section>

      <div v-if="canApprove" class="detail-action-dock" data-testid="approval-action-bar" aria-label="审批处理">
        <p>当前节点 · {{ detail.application.taskName || '审批处理' }}</p>
        <div class="detail-actions">
          <van-button class="reject-action" block :loading="submitting" :disabled="submitting" @click="reject">驳回</van-button>
          <van-button class="primary-action" block :loading="submitting" :disabled="submitting" @click="approve">通过</van-button>
        </div>
      </div>
    </section>

    <van-empty v-else description="审批任务不存在或无权查看" />
  </main>
</template>

<script setup lang="ts">
import PlanPurchaseItems from '@/components/PlanPurchaseItems.vue'
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast } from 'vant'

import {
  approveApprovalTask,
  getApprovalTaskDetail,
  rejectApprovalTask,
  type ApprovalTaskDetail
} from '@/api/mobileApply'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import ApprovalTracePanel from '@/components/ApprovalTracePanel.vue'
import type { ApprovalTrace, ApprovalTraceNode } from '@/api/approvalTrace'
import { approvalAiSummary, approvalAiEvidenceRows } from './approvalAiPresentation'

interface DisplayRow {
  label: string
  value: string
}

interface BpmDetail {
  status?: number
  activityNodes?: ApprovalTraceNode[]
  processInstance?: {
    summary?: Array<{ key?: string; value?: string }>
    formVariables?: Record<string, unknown>
  }
}

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const submitting = ref(false)
const detail = ref<ApprovalTaskDetail>()
const reason = ref('')
const aiEvidenceOpen = ref<string[]>([])
const loadError = ref('')

const processInstanceId = computed(() => String(route.query.processInstanceId || ''))
const taskId = computed(() => String(route.query.taskId || ''))
const canApprove = computed(() => Boolean(taskId.value && route.query.mode !== 'done'))
const relatedName = (name: unknown, id: unknown) => typeof name === 'string' && name.trim() ? name.trim() : id != null && id !== '' ? '名称不可用' : '—'
const historyTasks = computed(() => detail.value?.historyTasks || [])
const versionChain = computed(() => detail.value?.versionChain || [])
const aiResult = computed(() => detail.value?.aiResult)
const aiSummary = computed(() => approvalAiSummary(aiResult.value, detail.value?.application?.applicationType))
const bpmDetail = computed(() => (detail.value?.approvalDetail || {}) as BpmDetail)
const processVariables = computed(() => bpmDetail.value.processInstance?.formVariables || {})
const processSummary = computed<DisplayRow[]>(() => businessRows(Object.fromEntries(
  (bpmDetail.value.processInstance?.summary || []).filter(item => item.key).map(item => [item.key!, item.value])
)))
const processFields = computed<DisplayRow[]>(() => businessRows(processVariables.value))
const processAttachmentUrls = computed<string[]>(() => {
  const value = processVariables.value.attachmentUrls
  return Array.isArray(value)
    ? value.filter((item): item is string => typeof item === 'string' && item.trim().length > 0)
    : []
})
const processCustomData = computed<Record<string, unknown> | null>(() => {
  const value = processVariables.value.customData
  return isRecord(value) ? value : null
})
const aiEvidenceRows = computed(() => approvalAiEvidenceRows(aiResult.value, statusText))
const approvalTrace = computed<ApprovalTrace>(() => {
  const activityNodes = bpmDetail.value.activityNodes || []
  return {
    started: true,
    status: bpmDetail.value.status,
    sourceNo: detail.value?.application?.applicationNo,
    activityNodes: activityNodes.length ? activityNodes : historyTasks.value.map(task => ({
      id: task.id, name: task.name, status: task.status,
      startTime: task.createTime, endTime: task.endTime,
      tasks: [{ ...task }]
    }))
  }
})
let detailRequestGeneration = 0
let actionGeneration = 0

function isRecord(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value)
}

// Only known application fields are rendered; workflow variables and technical IDs stay internal.
function businessRows(values: Record<string, unknown>): DisplayRow[] {
  const labels: Record<string, string> = {
    applyNo: '费用单号', requisitionNo: '领料单号', applicationNo: '申请单号', costType: '费用类型',
    planNo: '计划名称', planType: '计划类型', supplier: '供应商', budget: '预算金额',
    amount: '金额', totalAmount: '合计金额', itemCount: '明细数量', versionNo: '版本',
    occurDate: '发生日期', createTime: '创建时间', endTime: '处理时间', approvalStatus: '审批状态',
    aiRiskLevel: '风险等级', description: '费用说明', reason: '申请原因', remark: '备注'
  }
  const associations = [
    ['projectId', 'projectName', '项目名称'], ['applicantUserId', 'applicantUserName', '申请人'],
    ['applicantDeptId', 'applicantDeptName', '申请部门'], ['planApprovalId', 'planApprovalNo', '计划来源']
  ]
  const application = detail.value?.application as unknown as Record<string, unknown> | undefined
  const rows: DisplayRow[] = []
  for (const [idKey, nameKey, label] of associations) {
    if (idKey === 'planApprovalId' && detail.value?.application?.applicationType === 'plan_approval') continue
    if (!(idKey in values || nameKey in values || label in values)) continue
    const sameRecordName = values[idKey] != null && String(values[idKey]) === String(application?.[idKey]) ? application?.[nameKey] : undefined
    rows.push({ label, value: relatedName(values[nameKey] ?? values[label] ?? sameRecordName, values[idKey]) })
  }
  for (const [key, label] of Object.entries(labels)) {
    if (!(key in values || label in values)) continue
    const value = values[key] ?? values[label]
    let text = ['budget', 'amount', 'totalAmount'].includes(key) ? formatDisplayNumber(value) : scalarValue(value)
    if (key === 'occurDate') text = formatDisplayDate(value, value ? '日期异常' : '—')
    if (key === 'createTime' || key === 'endTime') text = formatDisplayDateTime(value, value ? '时间异常' : '—')
    if (key === 'approvalStatus') text = statusText(typeof value === 'string' ? value : undefined)
    if (key === 'aiRiskLevel') text = riskText(aiResult.value?.riskLevel)
    if (key === 'planType') text = planTypeText(value)
    rows.push({ label, value: text })
  }
  if (Array.isArray(values.items) && !(detail.value?.application?.applicationType === 'material_requisition'
    && Array.isArray(detail.value.materialItems))) {
    values.items.forEach((item, index) => {
      rows.push({ label: `物料明细 ${index + 1}`, value: isRecord(item)
        ? `${relatedName(item.materialName, item.materialId)} · 数量：${formatDisplayNumber(item.qty)} · 单价：${formatDisplayNumber(item.unitPrice)} · 金额：${formatDisplayNumber(item.amount)} · 备注：${scalarValue(item.remark)}`
        : '明细数据异常' })
    })
  }
  return rows
}

function scalarValue(value: unknown): string {
  if (value == null || value === '') return '—'
  if (typeof value === 'boolean') return value ? '是' : '否'
  return typeof value === 'string' || typeof value === 'number' ? String(value) : '数据格式异常'
}

function planTypeText(value: unknown): string {
  const labels: Record<string, string> = { expense: '费用', material: '领料', outsourcing: '外协', purchase: '采购' }
  return typeof value === 'string' ? labels[value] || scalarValue(value) : scalarValue(value)
}

const isCurrentActionContext = (
  generation: number,
  requestedProcessInstanceId: string,
  requestedTaskId: string
) =>
  generation === actionGeneration &&
  requestedProcessInstanceId === processInstanceId.value &&
  requestedTaskId === taskId.value

const loadDetail = async (requestedProcessInstanceId: string, requestedTaskId: string) => {
  const requestGeneration = ++detailRequestGeneration
  actionGeneration += 1
  submitting.value = false
  reason.value = ''
  aiEvidenceOpen.value = []
  loadError.value = ''
  if (!requestedProcessInstanceId) {
    detail.value = undefined
    loading.value = false
    showFailToast('缺少流程实例')
    return
  }
  detail.value = undefined
  loading.value = true
  try {
    const loadedDetail = await getApprovalTaskDetail(
      requestedProcessInstanceId,
      requestedTaskId || undefined
    )
    if (
      requestGeneration === detailRequestGeneration &&
      requestedProcessInstanceId === processInstanceId.value &&
      requestedTaskId === taskId.value
    ) {
      detail.value = loadedDetail
    }
  } catch {
    if (
      requestGeneration === detailRequestGeneration &&
      requestedProcessInstanceId === processInstanceId.value &&
      requestedTaskId === taskId.value
    ) {
      detail.value = undefined
      loadError.value = '审批详情加载失败，请重试'
    }
  } finally {
    if (
      requestGeneration === detailRequestGeneration &&
      requestedProcessInstanceId === processInstanceId.value &&
      requestedTaskId === taskId.value
    ) {
      loading.value = false
    }
  }
}

const retryLoad = () => {
  if (loading.value) return
  void loadDetail(processInstanceId.value, taskId.value)
}

const validateReasonLength = (value: string) => {
  if (Array.from(value).length <= 500) return true
  showFailToast('审批意见不能超过 500 个字符')
  return false
}

const confirmApprovalAction = async (title: string, message: string) => {
  try {
    await showConfirmDialog({ title, message })
    return true
  } catch (error) {
    if (error === 'cancel' || error === 'close') return false
    throw error
  }
}

const approve = async () => {
  if (submitting.value) return
  const approvalProcessInstanceId = processInstanceId.value
  const approvalTaskId = taskId.value
  const approvalDetailRequestGeneration = detailRequestGeneration
  submitting.value = true
  let approvalActionGeneration: number | undefined
  try {
    if (!approvalTaskId) return
    const approvalReason = reason.value.trim() || '同意'
    if (!validateReasonLength(approvalReason)) return
    const applicationNo = detail.value?.application?.applicationNo || '当前审批任务'
    const confirmed = await confirmApprovalAction(
      '确认通过申请',
      `确认通过申请 ${applicationNo}？通过后审批流程将继续流转，并可能触发后续业务处理。`
    )
    if (!confirmed) return
    if (
      approvalDetailRequestGeneration !== detailRequestGeneration ||
      approvalProcessInstanceId !== processInstanceId.value ||
      approvalTaskId !== taskId.value
    ) {
      return
    }
    approvalActionGeneration = ++actionGeneration
    await approveApprovalTask({ id: approvalTaskId, reason: approvalReason })
    if (
      !isCurrentActionContext(
        approvalActionGeneration,
        approvalProcessInstanceId,
        approvalTaskId
      )
    ) {
      return
    }
    showSuccessToast('已审批通过')
    await router.replace('/approval/tasks')
  } finally {
    if (approvalActionGeneration === undefined
      ? approvalDetailRequestGeneration === detailRequestGeneration &&
        approvalProcessInstanceId === processInstanceId.value &&
        approvalTaskId === taskId.value
      : isCurrentActionContext(approvalActionGeneration, approvalProcessInstanceId, approvalTaskId)) {
      submitting.value = false
    }
  }
}

const reject = async () => {
  if (submitting.value) return
  const rejectionProcessInstanceId = processInstanceId.value
  const rejectionTaskId = taskId.value
  const rejectionDetailRequestGeneration = detailRequestGeneration
  submitting.value = true
  let rejectionActionGeneration: number | undefined
  try {
    if (!rejectionTaskId) return
    const rejectionReason = reason.value.trim()
    if (!rejectionReason) {
      showFailToast('驳回时请填写意见')
      return
    }
    if (!validateReasonLength(rejectionReason)) return
    const applicationNo = detail.value?.application?.applicationNo || '当前审批任务'
    const confirmed = await confirmApprovalAction(
      '确认驳回申请',
      `确认驳回申请 ${applicationNo}？驳回后审批流程将终止，申请状态将更新为已驳回。`
    )
    if (!confirmed) return
    if (
      rejectionDetailRequestGeneration !== detailRequestGeneration ||
      rejectionProcessInstanceId !== processInstanceId.value ||
      rejectionTaskId !== taskId.value
    ) {
      return
    }
    rejectionActionGeneration = ++actionGeneration
    await rejectApprovalTask({ id: rejectionTaskId, reason: rejectionReason })
    if (
      !isCurrentActionContext(
        rejectionActionGeneration,
        rejectionProcessInstanceId,
        rejectionTaskId
      )
    ) {
      return
    }
    showSuccessToast('已驳回')
    await router.replace('/approval/tasks')
  } finally {
    if (rejectionActionGeneration === undefined
      ? rejectionDetailRequestGeneration === detailRequestGeneration &&
        rejectionProcessInstanceId === processInstanceId.value &&
        rejectionTaskId === taskId.value
      : isCurrentActionContext(rejectionActionGeneration, rejectionProcessInstanceId, rejectionTaskId)) {
      submitting.value = false
    }
  }
}

const typeText = (type?: string) => type === 'material_requisition' ? '领料申请' : type === 'cost_apply' ? '费用申请' : type === 'plan_approval' ? '计划审批' : '类型未知'

const statusText = (status?: string) => {
  const map: Record<string, string> = {
    draft: '草稿',
    pending: '待审批',
    processing: '审批中',
    approved: '已通过',
    rejected: '已驳回',
    confirmed: '已通过',
    superseded: '已替代',
    withdrawn: '已撤回',
    canceled: '已取消',
    cancelled: '已取消'
  }
  return status ? map[status] || '状态未知' : '状态未知'
}

const statusColor = (status?: string) => {
  if (status === 'approved' || status === 'confirmed') return '#eef8f1'
  if (status === 'rejected') return '#fff0ed'
  if (status === 'withdrawn') return '#f3eee4'
  if (status === 'processing' || status === 'pending') return '#fff5df'
  if (status === 'superseded') return '#f3eee4'
  return '#f6efe2'
}

const statusTextColor = (status?: string) => {
  if (status === 'approved' || status === 'confirmed') return '#237a4b'
  if (status === 'rejected' || status === 'withdrawn' || status === 'superseded') return '#a8442d'
  return '#946a12'
}

const amountText = (amount?: string | number) => amount == null || amount === '' ? '-' : `${formatDisplayNumber(amount)} 元`

const riskText = (risk?: string) => {
  const map: Record<string, string> = {
    high: '高风险',
    medium: '中风险',
    low: '低风险',
    normal: '正常'
  }
  return risk ? map[risk] || '风险等级未知' : '未评估'
}

const riskColor = (risk?: string) => {
  if (risk === 'high') return '#fff0ed'
  if (risk === 'medium') return '#fff5df'
  if (risk === 'low') return '#eef8f1'
  return '#f3eee4'
}

watch(
  () => [processInstanceId.value, taskId.value] as const,
  async ([requestedProcessInstanceId, requestedTaskId]) => {
    await loadDetail(requestedProcessInstanceId, requestedTaskId)
  },
  { immediate: true }
)
</script>

<style scoped>
.page-loading {
  margin-top: 96px;
}

.detail-failure {
  margin-top: 96px;
}

.detail-failure :deep(.van-button) {
  min-height: 48px;
}

.detail-shell {
  display: grid;
  gap: 14px;
}

.page-with-action-bar {
  padding-bottom: calc(120px + env(safe-area-inset-bottom));
}

.detail-hero,
.approval-detail-header,
.detail-panel {
  border: 1px solid rgba(185, 151, 91, 0.18);
  border-radius: var(--pm-radius);
  background: rgba(255, 255, 255, 0.98);
  box-shadow: var(--pm-shadow-card);
}

.approval-detail-header {
  border-color: rgb(40 120 232 / 22%);
  background: linear-gradient(135deg, var(--ui-navy-950), var(--ui-navy-800));
  color: white;
  box-shadow: var(--ui-shadow-float);
}

.approval-detail-header .eyebrow,
.approval-detail-header .detail-title,
.approval-detail-header .card-meta,
.detail-hero-note {
  color: white;
}

.detail-subtitle {
  margin: 8px 0 0;
  color: rgb(255 255 255 / 82%);
  font-size: 14px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.detail-status-block {
  display: grid;
  flex-shrink: 0;
  justify-items: end;
  gap: 6px;
  color: rgb(255 255 255 / 68%);
  font-size: 11px;
}

.detail-status-block :deep(.van-tag) {
  font-weight: 700;
}

.flow-track {
  display: grid;
  grid-template-columns: 12px 1fr 12px 1fr 12px;
  align-items: center;
  margin-top: 16px;
}

.flow-node {
  width: 10px;
  height: 10px;
  border: 2px solid rgb(255 255 255 / 46%);
  border-radius: 50%;
  background: transparent;
}

.flow-node.is-complete,
.flow-node.is-current {
  border-color: var(--ui-gold-400);
  background: var(--ui-gold-400);
}

.flow-node.is-current {
  box-shadow: 0 0 0 4px rgb(232 185 92 / 18%);
}

.flow-line {
  height: 1px;
  background: linear-gradient(90deg, var(--ui-gold-400), rgb(255 255 255 / 32%));
}

.detail-hero-note {
  margin: 16px 0 0;
  padding-top: 12px;
  border-top: 1px solid rgb(255 255 255 / 20%);
  color: rgb(255 255 255 / 78%);
  font-size: 13px;
  line-height: 1.6;
}

.section-overline {
  margin: 0 0 7px;
  color: var(--ui-blue-600);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.1em;
}

.action-panel {
  border-color: rgb(40 120 232 / 22%);
  background: linear-gradient(180deg, rgb(255 255 255 / 99%), rgb(247 250 255 / 97%));
}

.detail-action-dock {
  position: sticky;
  z-index: 20;
  bottom: 0;
  margin-top: 14px;
  padding: 10px 10px calc(10px + env(safe-area-inset-bottom));
  border: 1px solid rgb(40 120 232 / 14%);
  border-radius: var(--pm-radius);
  background: rgb(247 250 255 / 92%);
  box-shadow: 0 -10px 28px rgb(15 39 71 / 12%);
  backdrop-filter: blur(14px);
}

.section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.section-heading > div {
  min-width: 0;
}

.section-heading > span {
  flex-shrink: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.section-heading .compact-title {
  margin-bottom: 0;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.summary-grid article {
  display: grid;
  align-content: start;
  gap: 7px;
  min-width: 0;
  min-height: 72px;
  padding: 12px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #f8fbff;
}

.summary-grid span,
.description-list dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.summary-grid strong {
  color: var(--ui-navy-950);
  font-size: 15px;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.description-list {
  margin: 14px 0 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: white;
}

.description-list > div {
  display: grid;
  grid-template-columns: 88px minmax(0, 1fr);
  gap: 12px;
  align-items: start;
  padding: 11px 12px;
}

.description-list > div + div {
  border-top: 1px solid var(--ui-border);
}

.description-list dt,
.description-list dd {
  margin: 0;
  line-height: 1.55;
}

.description-list dd {
  min-width: 0;
  color: var(--ui-navy-950);
  font-size: 14px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.context-list + .context-list {
  margin-top: 10px;
}

.detail-action-dock > p {
  margin: 0;
  color: var(--pm-muted);
  font-size: 12px;
}

.detail-hero,
.approval-detail-header,
.detail-panel {
  padding: 16px;
}

.detail-heading {
  display: flex;
  gap: 14px;
  align-items: flex-start;
  justify-content: space-between;
}

.detail-heading > div {
  min-width: 0;
}

.detail-heading :deep(.van-tag),
.ai-heading :deep(.van-tag) {
  flex-shrink: 0;
}

.detail-title {
  margin: 0;
  color: var(--pm-text);
  font-size: 23px;
  font-weight: 800;
  line-height: 1.25;
  letter-spacing: 0;
}

.compact-title {
  margin: 0 0 12px;
  font-size: 15px;
}

.ai-panel {
  border-color: rgba(161, 98, 7, 0.28);
  background: linear-gradient(180deg, #fffdf8 0%, rgba(255, 255, 255, 0.98) 100%);
}

.ai-heading {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
}

.ai-heading .compact-title {
  margin-bottom: 0;
}

.ai-summary {
  margin: 12px 0 0;
  color: var(--pm-text);
  font-size: 14px;
  line-height: 1.7;
}

.ai-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.ai-meta span {
  min-height: 28px;
  padding: 6px 9px;
  border: 1px solid rgba(185, 151, 91, 0.16);
  border-radius: 999px;
  background: rgba(255, 250, 239, 0.9);
  color: var(--pm-muted);
  font-size: 12px;
  line-height: 1.3;
}

.ai-collapse {
  margin-top: 12px;
  overflow: hidden;
  border: 1px solid rgba(185, 151, 91, 0.16);
  border-radius: var(--pm-radius);
}

.ai-evidence {
  max-height: 260px;
  margin: 0;
  overflow: auto;
  color: var(--pm-text);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.info-item,
.version-row,
.history-row {
  border: 1px solid rgba(185, 151, 91, 0.14);
  border-radius: var(--pm-radius);
  background: rgba(255, 250, 240, 0.78);
}

.info-item {
  min-height: 72px;
  padding: 12px;
}

.info-item span,
.version-main span,
.version-side span,
.history-main span {
  display: block;
  color: var(--pm-muted);
  font-size: 12px;
}

.info-item strong,
.version-main strong,
.history-main strong {
  display: block;
  margin-top: 8px;
  color: var(--pm-text);
  font-size: 14px;
  line-height: 1.4;
  word-break: break-word;
}

.version-list,
.history-list {
  display: grid;
  gap: 10px;
}

.version-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding: 12px;
}

.version-main {
  min-width: 0;
}

.version-main strong {
  margin-top: 0;
}

.version-main span {
  margin-top: 6px;
  word-break: break-all;
}

.version-side {
  display: grid;
  flex-shrink: 0;
  justify-items: end;
  gap: 6px;
  max-width: 42%;
}

.history-row {
  display: grid;
  grid-template-columns: 10px minmax(0, 1fr);
  gap: 10px;
  padding: 12px;
}

.history-dot {
  width: 8px;
  height: 8px;
  margin-top: 7px;
  border-radius: 999px;
  background: var(--pm-gold-strong);
  box-shadow: 0 0 0 4px rgba(196, 163, 106, 0.16);
}

.history-main {
  min-width: 0;
}

.history-main strong {
  margin-top: 0;
}

.history-main span {
  margin-top: 6px;
}

.history-main p {
  margin: 8px 0 0;
  color: var(--pm-text);
  font-size: 13px;
  line-height: 1.55;
}

.remark-text {
  margin: 0;
  color: var(--pm-muted);
  font-size: 14px;
  line-height: 1.65;
}

.detail-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 10px;
}

.detail-actions :deep(.van-button) {
  min-height: 48px;
}

@media (max-width: 374px) {
  .page-with-action-bar {
    padding-bottom: calc(180px + env(safe-area-inset-bottom));
  }

  .detail-heading {
    gap: 8px;
  }

  .detail-title {
    font-size: 20px;
  }

  .detail-actions {
    grid-template-columns: 1fr;
  }
}

@media (min-width: 410px) {
  .approval-detail-page {
    padding-right: 18px;
    padding-left: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .approval-detail-header,
  .detail-action-dock {
    transition: none;
  }
}
</style>
