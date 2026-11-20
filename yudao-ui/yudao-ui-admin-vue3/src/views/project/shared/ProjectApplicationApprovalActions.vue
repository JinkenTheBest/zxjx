<template>
  <section
    v-if="currentTask || loadError || actionError"
    class="project-application-approval-actions"
    aria-label="当前审批节点操作"
  >
    <header>
      <div>
        <span>CURRENT APPROVAL</span>
        <h3>当前节点办理</h3>
        <p v-if="currentTask">当前节点：{{ currentTask.name || '审批节点' }}</p>
      </div>
      <el-tag v-if="currentTask" type="warning">待我审批</el-tag>
    </header>

    <div v-if="loadError" class="approval-action-error" role="alert">
      <el-alert :closable="false" :title="loadError" show-icon type="error" />
      <el-button plain type="primary" @click="loadContext">重新加载</el-button>
    </div>

    <el-alert v-if="actionError && !loadError" :title="actionError" :closable="false" show-icon type="error" />
    <template v-if="currentTask">
      <el-input
        v-model="reason"
        :disabled="submitting"
        :maxlength="500"
        :rows="3"
        placeholder="请输入审批意见；通过时可不填，驳回时必填"
        show-word-limit
        type="textarea"
      />
      <p v-if="approveDisabled">采购定价：请先完整保存采购价格，再通过审批。</p>
      <div class="approval-action-buttons">
        <el-button
          v-hasPermi="['project:approval:update']"
          :disabled="submitting"
          :loading="submitting && activeAction === 'reject'"
          type="danger"
          @click="handleReject"
        >驳回</el-button>
        <el-button
          v-hasPermi="['project:approval:update']"
          :disabled="submitting || approveDisabled"
          :loading="submitting && activeAction === 'approve'"
          type="success"
          @click="handleApprove"
        >通过</el-button>
      </div>
    </template>
  </section>
</template>

<script lang="ts" setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import {
  ProjectApprovalApi,
  approveApprovalTask,
  rejectApprovalTask,
  type ProjectApprovalTaskDetailVO
} from '@/api/project/approval'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'

defineOptions({ name: 'ProjectApplicationApprovalActions' })

const TASK_NOT_EXISTS = 1009005002
const PROCESS_INSTANCE_NOT_EXISTS = 1009004000
const APPROVAL_CONCURRENT_CONFLICT = 1050200009

const props = defineProps<{
  processInstanceId?: string
  applicationNo?: string
  approveDisabled?: boolean
}>()
const emit = defineEmits<{ completed: []; 'busy-change': [busy: boolean] }>()

const message = useMessage()
const approvalContext = ref<ProjectApprovalTaskDetailVO>()
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const reason = ref('')
const submitting = ref(false)
const activeAction = ref<'approve' | 'reject'>()
watch(submitting, busy => emit('busy-change', busy))
let requestSequence = 0

const currentTask = computed(() => approvalContext.value?.approvalDetail?.todoTask)

const loadContext = async () => {
  const processInstanceId = props.processInstanceId
  const sequence = ++requestSequence
  approvalContext.value = undefined
  loadError.value = ''
  if (!processInstanceId) return
  loading.value = true
  try {
    const data = await ProjectApprovalApi.getDetail(processInstanceId)
    if (sequence === requestSequence) approvalContext.value = data
  } catch {
    if (sequence === requestSequence) loadError.value = '当前审批节点加载失败，请重试。'
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

const runAction = async (action: 'approve' | 'reject') => {
  if (submitting.value) return
  if (action === 'approve' && props.approveDisabled) {
    message.warning('采购定价：请先完整保存采购价格，再通过审批')
    return
  }
  const task = currentTask.value
  if (!task?.id) return
  const approvalReason = reason.value.trim()
  if (action === 'reject' && !approvalReason) {
    message.warning('驳回时请填写审批意见')
    return
  }
  const actionLabel = action === 'approve' ? '通过' : '驳回'
  const confirmed = await confirmProjectAction(
    (content) => message.confirm(content),
    `确认${actionLabel}申请【${props.applicationNo || '当前申请'}】吗？`
  )
  if (!confirmed || submitting.value || currentTask.value?.id !== task.id) return
  if (action === 'approve' && props.approveDisabled) {
    message.warning('采购定价：价格已变化，请先保存再通过审批')
    return
  }

  submitting.value = true
  activeAction.value = action
  actionError.value = ''
  const sequence = requestSequence
  try {
    const request = action === 'approve' ? approveApprovalTask : rejectApprovalTask
    const succeeded = await request({ id: task.id, reason: approvalReason || '同意' })
    if (sequence !== requestSequence) return
    if (succeeded !== true) throw new Error(`申请${actionLabel}未成功`)
    message.success(`申请已${actionLabel}`)
    reason.value = ''
    await loadContext()
    if (sequence + 1 === requestSequence) emit('completed')
  } catch (error) {
    if (sequence !== requestSequence) return
    if (error instanceof Error && 'code' in error
      && (error.code === TASK_NOT_EXISTS || error.code === PROCESS_INSTANCE_NOT_EXISTS
        || error.code === APPROVAL_CONCURRENT_CONFLICT)) {
      await loadContext()
      if (sequence + 1 !== requestSequence) return
      if (!approvalContext.value) {
        // 即使任务详情未读到，也重新查询外层单据和列表的实际状态。
        emit('completed')
        return
      }
      if (approvalContext.value.approvalDetail && currentTask.value?.id !== task.id) {
        reason.value = ''
        message.info('审批任务状态已更新，请查看最新进度。')
        emit('completed')
        return
      }
    }
    const failure = error instanceof Error ? error.message : '操作失败，请重试'
    actionError.value = `${action === 'approve' ? '提交审批' : '审批驳回'}：${failure}`
  } finally {
    submitting.value = false
    activeAction.value = undefined
  }
}

const handleApprove = () => void runAction('approve')
const handleReject = () => void runAction('reject')

onBeforeUnmount(() => { requestSequence += 1 })

watch(
  () => props.processInstanceId,
  () => {
    reason.value = ''
    actionError.value = ''
    void loadContext()
  },
  { immediate: true }
)
</script>

<style scoped>
.project-application-approval-actions {
  display: grid;
  gap: 14px;
  padding: 18px;
  border: 1px solid rgb(200 138 36 / 34%);
  border-left: 4px solid var(--ui-gold-600);
  border-radius: var(--ui-radius-md);
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface));
}

.project-application-approval-actions header,
.approval-action-error,
.approval-action-buttons {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.project-application-approval-actions header span {
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: .12em;
}

.project-application-approval-actions h3 {
  margin: 4px 0 0;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.project-application-approval-actions p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.approval-action-error :deep(.el-alert) {
  flex: 1;
}

.approval-action-buttons {
  justify-content: flex-end;
}

.approval-action-buttons .el-button {
  min-width: 108px;
}
</style>
