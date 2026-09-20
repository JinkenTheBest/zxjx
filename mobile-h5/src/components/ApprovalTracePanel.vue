<template>
  <section class="approval-trace" aria-label="审批轨迹" aria-live="polite">
    <header><h3>审批轨迹</h3><span v-if="currentTrace?.started">{{ processStatusText(currentTrace.status) }}</span></header>
    <p v-if="loading" role="status">正在加载审批轨迹…</p>
    <div v-else-if="error" role="alert">
      <p>{{ error }}</p>
      <button type="button" data-testid="approval-trace-retry" @click="loadTrace">重试</button>
    </div>
    <template v-else-if="currentTrace">
      <p v-if="currentTrace.sourceNo">来源单号：{{ currentTrace.sourceNo }}</p>
      <p v-if="!currentTrace.started">尚未发起审批</p>
      <p v-else-if="!currentTrace.activityNodes.length">暂无审批节点记录</p>
      <ol v-else class="trace-nodes">
        <li v-for="(node, index) in currentTrace.activityNodes" :key="node.id || index"
          :data-current="node.status === 1">
          <div class="node-heading"><strong>{{ node.name || '节点名称不可用' }}</strong><span>{{ taskStatusText(node.status) }}</span></div>
          <p v-if="node.status === -1">预计节点，实际办理路径以流程运行为准</p>
          <p>{{ timeRange(node.startTime, node.endTime, node.status === -1 ? '尚未开始' : '时间未记录') }}</p>
          <p v-if="node.candidateUsers?.length">候选人：{{ node.candidateUsers.map(userName).join('、') }}</p>
          <p v-if="!node.tasks?.length && !node.candidateUsers?.length">{{ handlerPlaceholder(node.nodeType, node.status) }}</p>
          <div v-for="(task, taskIndex) in node.tasks || []" :key="task.id || taskIndex" class="trace-task">
            <p>{{ task.assigneeUser ? `办理人：${userName(task.assigneeUser)}` : handlerPlaceholder(node.nodeType, task.status, true) }} · {{ taskStatusText(task.status) }}</p>
            <p v-if="task.ownerUser">任务所属人：{{ userName(task.ownerUser) }}</p>
            <p v-if="task.createTime || task.endTime">{{ timeRange(task.createTime, task.endTime, '时间未记录') }}</p>
            <p v-if="task.reason" class="task-reason">意见：{{ task.reason }}</p>
            <FileUploadField v-if="task.attachments?.length" :model-value="task.attachments" label="节点附件" readonly />
          </div>
        </li>
      </ol>
    </template>
    <p v-else>请选择申请记录查看审批轨迹</p>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { getMyApprovalTrace, type ApprovalTrace, type ApprovalTraceUser, type MyApprovalTraceType } from '@/api/approvalTrace'
import FileUploadField from '@/components/FileUploadField.vue'
import { formatDisplayDateTime } from '@/utils/dateDisplay'

const props = defineProps<{ businessType?: MyApprovalTraceType; businessId?: string; trace?: ApprovalTrace }>()
const loadedTrace = ref<ApprovalTrace>()
const loading = ref(false)
const error = ref('')
let requestGeneration = 0
const currentTrace = computed(() => props.trace ?? loadedTrace.value)

const loadTrace = async () => {
  const generation = ++requestGeneration
  loadedTrace.value = undefined
  error.value = ''
  loading.value = false
  if (props.trace || !props.businessType || !props.businessId) return
  const { businessType, businessId } = props
  loading.value = true
  try {
    const result = await getMyApprovalTrace(businessType, businessId)
    if (typeof result?.started !== 'boolean' || !Array.isArray(result.activityNodes)) {
      throw new Error('审批轨迹数据格式异常，请重试')
    }
    if (generation === requestGeneration) loadedTrace.value = result
  } catch (cause) {
    if (generation === requestGeneration) error.value = cause instanceof Error && cause.message ? cause.message : '审批轨迹加载失败，请重试'
  } finally {
    if (generation === requestGeneration) loading.value = false
  }
}

const userName = (user: ApprovalTraceUser) => user.nickname?.trim() || '名称不可用'
// Numeric node types follow BpmSimpleModelNodeTypeEnum; end reason records are not human tasks.
const handlerPlaceholder = (nodeType?: number, status?: number, hasTask = false) => {
  if (nodeType === 1) return '结束节点，无需人工办理'
  if ([10, 11, 12, 13].includes(nodeType ?? -1)) {
    return !hasTask && [-1, 0, 1, 7].includes(status ?? -999) ? '处理人待确定' : '办理人：未提供'
  }
  if ([0, 14, 15, 20, 50, 51, 52, 53, 54].includes(nodeType ?? -1)) return '自动节点，无需人工办理'
  return hasTask ? '办理人：未提供' : '处理人信息不可用'
}
const taskStatuses: Record<number, string> = {
  [-2]: '已跳过', [-1]: '预计 · 未开始', 0: '待审批', 1: '审批中', 2: '已通过', 3: '已驳回',
  4: '已取消', 5: '已退回', 7: '通过处理中'
}
const processStatuses: Record<number, string> = {
  [-1]: '未开始', 1: '审批中', 2: '已通过', 3: '已驳回', 4: '已取消'
}
const taskStatusText = (status?: number) => taskStatuses[status ?? -999] || '状态未知'
const processStatusText = (status?: number) => processStatuses[status ?? -999] || '状态未知'
const timeRange = (start: unknown, end: unknown, empty: string) =>
  [start, end].filter(value => value != null && value !== '').map(value => formatDisplayDateTime(value, '时间异常')).join(' → ') || empty

watch(() => [props.businessType, props.businessId, props.trace], loadTrace, { immediate: true })
onBeforeUnmount(() => { requestGeneration += 1 })
</script>

<style scoped>
.approval-trace { margin-top: 14px; color: var(--ui-text, #25334e); font-size: 13px; overflow-wrap: anywhere; }
.approval-trace header, .node-heading { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; }
.approval-trace h3 { margin: 0; font-size: 15px; }
.approval-trace p { margin: 8px 0; line-height: 1.6; }
.trace-nodes { display: grid; gap: 10px; padding: 0; list-style: none; }
.trace-nodes > li { padding: 12px; border: 1px solid var(--ui-border, #e5e7eb); border-radius: 12px; background: #fafbfd; }
.trace-nodes > li[data-current="true"] { border-color: #2878e8; }
.node-heading span { flex-shrink: 0; }
.trace-task { padding-top: 4px; border-top: 1px solid var(--ui-border, #e5e7eb); }
.task-reason { white-space: pre-wrap; }
.approval-trace button { min-height: 44px; padding: 0 16px; color: #286fc9; border: 1px solid #dbe6f4; border-radius: 10px; background: #f6f9fd; }
</style>
