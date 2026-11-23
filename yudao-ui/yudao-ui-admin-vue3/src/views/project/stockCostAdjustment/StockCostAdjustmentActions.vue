<template>
  <section v-if="currentTask && active !== false" class="stock-cost-actions" aria-label="成本调整当前节点办理">
    <header><div><small>审批操作</small><strong>{{ currentTask.taskName }}</strong></div><span>{{ detail.statusName }} · 第 {{ detail.checkRound }} 轮</span></header>
    <el-alert v-if="error" :title="error" :closable="false" type="error" show-icon />
    <el-alert v-if="taskExpired" title="审批任务已失效，正在读取最新状态…" :closable="false" type="info" show-icon />
    <template v-else-if="canApprove || canReject">
      <el-input v-model="reason" type="textarea" :rows="2" :maxlength="500" show-word-limit :disabled="busy" :placeholder="requiresReason ? '请输入办理意见（通过或拒绝时必填）' : '请输入办理意见（拒绝时必填）'" />
      <div v-if="requiresSignature" class="stock-cost-actions__signature">
        <el-button :disabled="busy" plain @click="openSignature">签名</el-button>
        <el-image v-if="signature" :src="signature" fit="contain" class="stock-cost-actions__image" />
      </div>
      <div v-for="(node, index) in selectionNodes" :key="node.id" class="stock-cost-actions__people">
        <span>{{ node.name }}</span><span>{{ (node.candidateUsers?.length ? node.candidateUsers : selectedUsers[node.id] || []).map(person => person.nickname || '未记录人员').join('、') || '待选择办理人' }}</span>
        <el-button v-if="!node.candidateUsers?.length" plain :disabled="busy" @click="openNextUsers(index)">选择办理人</el-button>
      </div>
      <div class="stock-cost-actions__buttons">
        <el-button v-if="canReject" type="danger" plain :disabled="busy" :loading="busy && action === 'reject'" @click="runAction('reject')">拒绝</el-button>
        <el-button v-if="canApprove" type="primary" :disabled="busy" :loading="busy && action === 'approve'" @click="runAction('approve')">{{ detail.status === 'warehouse_pending' ? '核对通过' : '审核入账' }}</el-button>
      </div>
    </template>
    <p v-else>当前没有可办理的本人任务或阶段权限。</p>
    <UserSelectForm v-if="canApprove" :key="contextKey" ref="userSelectRef" @confirm="handleNextUsers" />
    <SignDialog v-if="canApprove" :key="contextKey" ref="signRef" @success="handleSigned" />
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ProjectStockCostAdjustmentApi, type StockCostAdjustmentDetail, type StockCostAdjustmentActionRequest } from '@/api/project/stockCostAdjustment'
import { checkPermi } from '@/utils/permission'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import SignDialog from '@/views/bpm/processInstance/detail/SignDialog.vue'
import UserSelectForm from '@/components/UserSelectForm/index.vue'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { CandidateStrategy } from '@/components/SimpleProcessDesignerV2/src/consts'
import { formatCostPrice, formatTargetUnitPrice, stockCostError } from './stockCostAdjustmentDisplay'

const TASK_NOT_EXISTS = 1009005002
const PROCESS_INSTANCE_NOT_EXISTS = 1009004000

const props = defineProps<{ detail: StockCostAdjustmentDetail; active?: boolean }>()
const emit = defineEmits<{ completed: [] }>()
const message = useMessage()
const reason = ref('')
const signature = ref('')
const error = ref('')
const busy = ref(false)
const taskExpired = ref(false)
const action = ref<'approve' | 'reject'>()
const signRef = ref<InstanceType<typeof SignDialog>>()
const preview = ref<StockCostAdjustmentDetail>()
const userSelectRef = ref<InstanceType<typeof UserSelectForm>>()
const selectedUsers = ref<Record<string, Array<{ id: string; nickname: string; rawId: string | number }>>>({})
let signatureGeneration = -1
let selectionGeneration = -1
let generation = 0
const currentTask = computed(() => props.detail.task)
const stagePermission = computed(() => props.detail.status === 'warehouse_pending'
  ? 'project:stock-cost-adjustment:check'
  : props.detail.status === 'finance_pending' ? 'project:stock-cost-adjustment:finance' : undefined)
const hasStagePermission = computed(() => !!stagePermission.value && checkPermi([stagePermission.value]))
const contextKey = computed(() => props.detail.id + ':' + (currentTask.value?.taskId || '') + ':' + props.detail.checkRound)
const canApprove = computed(() => !taskExpired.value && props.active !== false && hasStagePermission.value && currentTask.value?.canApprove === true)
const canReject = computed(() => !taskExpired.value && props.active !== false && hasStagePermission.value && currentTask.value?.canReject === true)
const approvalInfo = computed(() => preview.value?.approvalDetail || props.detail.approvalDetail)
const requiresReason = computed(() => approvalInfo.value?.todoTask?.reasonRequire === true)
const requiresSignature = computed(() => approvalInfo.value?.todoTask?.signEnable === true)
const selectionNodes = computed(() => (preview.value?.nextApprovalNodes || []).filter(node =>
  node.candidateStrategy === CandidateStrategy.APPROVE_USER_SELECT ||
  (node.candidateStrategy === CandidateStrategy.START_USER_SELECT && !node.tasks?.length && !node.candidateUsers?.length)))
const openNextUsers = async (index: number) => {
  if (!canApprove.value || busy.value) return
  const node = selectionNodes.value[index]
  if (!node || node.candidateUsers?.length) return
  selectionGeneration = generation
  const token = generation, key = contextKey.value
  try { await userSelectRef.value?.open(index, (selectedUsers.value[node.id] || []).map(person => ({ id: person.rawId, nickname: person.nickname }))) }
  catch (cause) { if (current(token, key)) error.value = stockCostError('成本调整办理人加载失败', cause) }
}
const handleNextUsers = (index: unknown, users: unknown) => {
  if (selectionGeneration !== generation || !canApprove.value || typeof index !== 'number' || !Array.isArray(users)) return
  const node = selectionNodes.value[index]
  if (!node || node.candidateUsers?.length) return
  const values: Array<{ id: string; nickname: string; rawId: string | number }> = []
  for (const value of users) {
    if (!value || typeof value !== 'object') { error.value = '成本调整办理失败：办理人选择无效'; return }
    const person = value as Record<string, unknown>
    const rawId = person.id
    const id = normalizeWarehouseId(rawId)
    if ((typeof rawId !== 'number' && typeof rawId !== 'string') || !id || typeof person.nickname !== 'string' || !person.nickname.trim()) { error.value = '成本调整办理失败：办理人选择无效'; return }
    values.push({ id, nickname: person.nickname, rawId })
  }
  selectedUsers.value[node.id] = values
}
const current = (token: number, key: string) => token === generation && contextKey.value === key && props.active !== false && hasStagePermission.value
watch(() => [props.detail, props.active, hasStagePermission.value], () => {
  generation++
  reason.value = ''
  signature.value = ''
  error.value = ''
  busy.value = false
  taskExpired.value = false
  action.value = undefined
  preview.value = undefined
  selectedUsers.value = {}
  selectionGeneration = -1
  signatureGeneration = -1
}, { flush: 'sync' })
const handleSigned = (url: unknown) => {
  if (signatureGeneration !== generation || !canApprove.value || typeof url !== 'string' || !url.trim()) return
  signature.value = url
}
const openSignature = async () => {
  if (!canApprove.value || busy.value) return
  signatureGeneration = generation
  const token = generation, key = contextKey.value
  try { await signRef.value?.open() }
  catch (cause) { if (current(token, key)) error.value = stockCostError('成本调整签名打开失败', cause) }
}
const runAction = async (kind: 'approve' | 'reject') => {
  if (busy.value || !(kind === 'approve' ? canApprove.value : canReject.value)) return
  const task = currentTask.value
  if (!task) return
  const text = reason.value.trim()
  if (text.length > 500 || ((kind === 'reject' || requiresReason.value) && !text)) {
    error.value = '成本调整办理失败：请填写不超过500字的办理意见'
    return
  }
  if (kind === 'approve' && requiresSignature.value && !signature.value) {
    error.value = '成本调整办理失败：请先完成当前节点要求的签名'
    return
  }
  const token = generation, key = contextKey.value
  busy.value = true
  action.value = kind
  error.value = ''
  try {
    if (kind === 'approve' && !preview.value) {
      const result = await ProjectStockCostAdjustmentApi.getNextApprovalNodes(props.detail.id, task.taskId)
      if (!current(token, key)) return
      if (result.approvalDetail?.todoTask?.id !== task.taskId || result.nextApprovalNodes === null) throw new Error('当前审批节点信息不完整')
      preview.value = result
      for (const node of selectionNodes.value) {
        selectedUsers.value[node.id] = (node.candidateUsers || []).map(person => ({ id: person.id, nickname: person.nickname || '未记录人员', rawId: person.id }))
      }
    }
    if (kind === 'approve' && selectionNodes.value.some(node => !node.candidateUsers?.length && !selectedUsers.value[node.id]?.length)) {
      error.value = '成本调整办理失败：请为下一节点选择办理人后再确认'
      return
    }
    if (kind === 'approve' && requiresSignature.value && !signature.value) {
      error.value = '成本调整办理失败：请先完成当前节点要求的签名'
      return
    }
    if (kind === 'approve' && requiresReason.value && !text) { error.value = '成本调整办理失败：请填写当前节点要求的办理意见'; return }
    const priceNote = kind === 'approve' && preview.value ? '当前批次有效单价为' + formatCostPrice(preview.value.currentUnitPrice) + '，本单有效单价为' + formatTargetUnitPrice(preview.value) + '。' : ''
    const confirmed = await confirmProjectAction(content => message.confirm(content), priceNote + '确认' + (kind === 'reject' ? '拒绝' : props.detail.status === 'warehouse_pending' ? '核对通过' : '审核入账') + '成本调整单【' + props.detail.adjustmentNo + '】吗？')
    if (!confirmed || !current(token, key) || !(kind === 'approve' ? canApprove.value : canReject.value)) return
    const data: StockCostAdjustmentActionRequest = { adjustmentId: props.detail.id, taskId: task.taskId, reason: text }
    if (kind === 'approve' && requiresSignature.value) data.signPicUrl = signature.value
    if (kind === 'approve' && selectionNodes.value.length) data.nextAssignees = Object.fromEntries(selectionNodes.value.map(node => [node.id, (node.candidateUsers?.length ? node.candidateUsers : selectedUsers.value[node.id]).map(person => person.id)]))
    if (kind === 'approve') {
      const result = await ProjectStockCostAdjustmentApi.approve(data)
      if (!current(token, key)) return
      if (result.status === 'warehouse_pending') message.success('批次价格已变化，已转回仓库重新核对')
      else if (result.status === 'posted') message.success('成本调整已审核入账')
      else if (result.status === 'finance_pending') message.success('仓库核对已通过，待财务审核')
      else throw new Error('办理结果状态异常')
    } else {
      const result = await ProjectStockCostAdjustmentApi.reject(data)
      if (!current(token, key)) return
      if (result !== true) throw new Error('拒绝操作未成功')
      message.success('成本调整已拒绝，原申请保留')
    }
    reason.value = ''
    signature.value = ''
    emit('completed')
  } catch (cause) {
    if (current(token, key)) {
      preview.value = undefined
      selectedUsers.value = {}
      if (cause instanceof Error && 'code' in cause
        && (cause.code === TASK_NOT_EXISTS || cause.code === PROCESS_INSTANCE_NOT_EXISTS)) {
        taskExpired.value = true
        emit('completed')
        return
      }
      error.value = stockCostError('成本调整办理失败', cause)
    }
  } finally {
    if (token === generation) { busy.value = false; action.value = undefined }
  }
}
</script>

<style scoped>
.stock-cost-actions { display: grid; gap: 18px; margin: 28px 0; padding: 22px; border: 1px solid var(--ui-blue-600); border-top: 4px solid var(--ui-blue-600); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.stock-cost-actions header, .stock-cost-actions__buttons, .stock-cost-actions__signature { display: flex; align-items: center; gap: 12px; }
.stock-cost-actions header { justify-content: space-between; flex-wrap: wrap; color: var(--ui-navy-900); }
.stock-cost-actions header > div { display: grid; gap: 6px; }
.stock-cost-actions header small { color: var(--ui-blue-600); font-size: 12px; font-weight: 600; }
.stock-cost-actions header strong { font-size: 18px; }
.stock-cost-actions header span, .stock-cost-actions p { color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-actions__buttons { justify-content: flex-end; padding-top: 16px; border-top: 1px solid var(--ui-border); }
.stock-cost-actions__buttons :deep(.el-button) { min-height: 42px; min-width: 100px; font-weight: 600; }
.stock-cost-actions__people { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; color: var(--ui-text-secondary); }
.stock-cost-actions__image { width: 100px; height: 48px; }
</style>
