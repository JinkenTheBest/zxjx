<template>
  <section class="project-approval-trace" aria-label="审批轨迹" :aria-busy="loading">
    <header class="project-approval-trace__header">
      <h3>{{ title || (businessType === 'outsourcing-order' ? '关联计划审批' : '审批轨迹') }}</h3>
      <span v-if="trace?.sourceNo">来源单号：{{ trace.sourceNo }}</span>
      <el-button v-if="businessId && !errorMessage" size="small" plain :loading="loading" :disabled="loading" @click="loadTrace">刷新轨迹</el-button>
    </header>
    <p v-if="loading" role="status">正在加载审批轨迹…</p>
    <div v-else-if="errorMessage" class="project-approval-trace__error" role="alert">
      <p>{{ errorMessage }}</p>
      <el-button size="small" plain type="primary" @click="loadTrace">重试</el-button>
    </div>
    <p v-else-if="!businessId && !trace" class="project-approval-trace__empty">请选择业务记录</p>
    <p v-else-if="trace && !trace.started" class="project-approval-trace__empty">尚未发起审批流程</p>
    <template v-else-if="trace">
      <p class="project-approval-trace__status">流程状态：{{ statusLabel(trace.status) }}</p>
      <p v-if="!trace.activityNodes.length" class="project-approval-trace__empty">流程已发起，暂无审批节点记录</p>
      <ol v-else class="project-approval-trace__nodes">
        <li
          v-for="(node, index) in trace.activityNodes"
          :key="`${node.id ?? 'node'}-${index}`"
          :data-current="node.status === 0 || node.status === 1 || node.status === 7"
          class="project-approval-trace__node"
        >
          <div class="project-approval-trace__node-heading">
            <strong>{{ node.name || '节点名称不可用' }}</strong>
            <span>{{ statusLabel(node.status) }}</span>
          </div>
          <p v-if="node.startTime != null && node.startTime !== ''">开始：{{ displayTime(node.startTime) }}</p>
          <p v-if="node.endTime != null && node.endTime !== ''">结束：{{ displayTime(node.endTime) }}</p>
          <ul v-if="node.tasks?.length" class="project-approval-trace__tasks">
            <li v-for="(task, taskIndex) in node.tasks" :key="`${task.id ?? 'task'}-${taskIndex}`">
              <p>办理人：{{ task.assigneeUser ? task.assigneeUser.nickname || '名称不可用' : handlerPlaceholder(node.nodeType, task.status) }}</p>
              <p v-if="task.ownerUser">
                任务归属人：{{ task.ownerUser.nickname || '名称不可用' }}
              </p>
              <p>任务状态：{{ statusLabel(task.status) }}</p>
              <p v-if="task.reason" class="project-approval-trace__reason">意见：{{ task.reason }}</p>
            </li>
          </ul>
          <p v-if="node.candidateUsers?.length">候选人：{{ node.candidateUsers.map((user) => user.nickname || '名称不可用').join('、') }}</p>
          <p v-else-if="!node.tasks?.length">{{ handlerPlaceholder(node.nodeType, node.status) }}</p>
        </li>
      </ol>
    </template>
  </section>
</template>

<script lang="ts" setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import {
  ProjectApprovalTraceApi,
  type ProjectApprovalBusinessType,
  type ProjectApprovalTraceVO
} from '@/api/project/approvalTrace'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { NodeType } from '@/components/SimpleProcessDesignerV2/src/consts'

defineOptions({ name: 'ProjectApprovalTracePanel' })
const props = defineProps<{ businessType?: ProjectApprovalBusinessType; businessId?: string; traceData?: ProjectApprovalTraceVO; title?: string }>()
const trace = ref<ProjectApprovalTraceVO>()
const loading = ref(false)
const errorMessage = ref('')
let requestSequence = 0
const statusLabels: Record<number, string> = {
  [-2]: '已跳过',
  [-1]: '未开始（预计）',
  0: '待审批',
  1: '审批中',
  2: '已通过',
  3: '不通过',
  4: '已取消',
  5: '已退回',
  7: '通过中'
}
const statusLabel = (status?: number) => status == null ? '未知状态' : statusLabels[status] || '未知状态'
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '时间异常')
const handlerPlaceholder = (nodeType?: number, status?: number) => {
  if (nodeType === NodeType.END_EVENT_NODE) return '不适用（结束节点，无需人工办理）'
  if ([NodeType.START_USER_NODE, NodeType.USER_TASK_NODE, NodeType.COPY_TASK_NODE, NodeType.TRANSACTOR_NODE].includes(nodeType as NodeType)) {
    return status === -1 || status === 0 || status === 1 || status === 7 ? '处理人待确定' : '办理人未记录'
  }
  if ([NodeType.DELAY_TIMER_NODE, NodeType.TRIGGER_NODE, NodeType.CHILD_PROCESS_NODE, NodeType.CONDITION_NODE, NodeType.CONDITION_BRANCH_NODE, NodeType.PARALLEL_BRANCH_NODE, NodeType.INCLUSIVE_BRANCH_NODE, NodeType.ROUTER_BRANCH_NODE].includes(nodeType as NodeType)) {
    return '不适用（非人工节点）'
  }
  return '处理人信息不可用'
}

const loadTrace = async () => {
  const sequence = ++requestSequence
  trace.value = undefined
  errorMessage.value = ''
  loading.value = false
  if (props.traceData) {
    trace.value = props.traceData
    return
  }
  if (!props.businessId || !props.businessType) return
  loading.value = true
  try {
    const result = await ProjectApprovalTraceApi.getTrace(props.businessType, props.businessId)
    if (sequence !== requestSequence) return
    if (!result || typeof result.started !== 'boolean' || !Array.isArray(result.activityNodes)) {
      throw new Error('审批轨迹响应不完整')
    }
    trace.value = result
  } catch {
    if (sequence === requestSequence) errorMessage.value = '审批轨迹加载失败，请重试。'
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

watch(() => [props.businessType, props.businessId, props.traceData], loadTrace, { immediate: true, flush: 'sync' })
onBeforeUnmount(() => { requestSequence += 1 })
</script>

<style scoped>
.project-approval-trace { min-width: 0; color: var(--ui-text); }
.project-approval-trace__header { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px 16px; margin-bottom: 14px; }
.project-approval-trace h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.project-approval-trace p, .project-approval-trace__header span { margin: 6px 0; font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.project-approval-trace__header span, .project-approval-trace__empty { color: var(--ui-text-secondary); }
.project-approval-trace__error { color: var(--ui-danger); }
.project-approval-trace__nodes { display: grid; gap: 12px; padding-left: 20px; margin: 12px 0 0; }
.project-approval-trace__node { min-width: 0; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.project-approval-trace__node[data-current='true'] { border-left: 3px solid var(--ui-blue-600); background: var(--ui-canvas); }
.project-approval-trace__node-heading { display: flex; flex-wrap: wrap; align-items: baseline; gap: 6px 12px; font-size: 13px; overflow-wrap: anywhere; }
.project-approval-trace__node-heading span { color: var(--ui-text-secondary); }
.project-approval-trace__tasks { padding: 0; list-style: none; }
.project-approval-trace__tasks li { margin-top: 10px; padding-top: 6px; border-top: 1px dashed var(--ui-border); }
.project-approval-trace__reason { white-space: pre-wrap; }
.project-approval-trace :deep(.el-button:focus-visible) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
</style>
