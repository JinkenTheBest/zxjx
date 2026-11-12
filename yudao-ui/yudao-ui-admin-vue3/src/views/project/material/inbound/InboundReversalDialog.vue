<template>
  <Dialog :model-value="visible" title="入库数量冲销" width="min(1060px, calc(100vw - 32px))" @update:model-value="value => { if (!value) close() }">
    <div class="reversal-dialog" v-loading="loading">
      <dl v-if="target" class="reversal-dialog__source">
        <div><dt>原入库单</dt><dd :title="target.inboundNo">{{ target.inboundNo }}</dd></div>
        <div><dt>入库来源</dt><dd>{{ target.inboundType === 'purchase' ? '采购入库' : '验收入库' }}</dd></div>
      </dl>
      <el-alert title="提交及审批中不回退库存；审批通过后执行数量冲销，拒绝不改变库存。原单已有领用不能冲销。" type="info" :closable="false" show-icon />
      <el-alert v-if="notice" :title="notice" type="success" :closable="false" show-icon />
      <div v-if="historyError" class="reversal-dialog__error" role="alert">
        <el-alert :title="historyError" type="error" :closable="false" show-icon />
        <el-button :disabled="loading || submitting" @click="loadHistory">重新查询历史</el-button>
      </div>
      <div v-if="refreshError" class="reversal-dialog__error" role="alert">
        <el-alert :title="refreshError" type="warning" :closable="false" show-icon />
        <el-button :disabled="loading || submitting" @click="retryRefresh">重试刷新</el-button>
      </div>
      <InboundReversalHistory v-if="loaded" :history="history" />
      <el-alert v-if="blockedReason" :title="blockedReason" type="info" :closable="false" />
      <el-form v-if="canApply" label-position="top" @submit.prevent="submit">
        <el-alert v-if="submitError" class="mb-12px" :title="submitError" type="error" :closable="false" show-icon />
        <el-form-item label="冲销原因" required>
          <el-input v-model="reason" type="textarea" :rows="4" :maxlength="500" show-word-limit :disabled="submitting" placeholder="请填写本次冲销原因" />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="close">关闭</el-button>
      <el-button v-if="canApply" type="primary" :loading="submitting" :disabled="loading || submitting" @click="submit">提交冲销申请</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { InboundReversalApi, inboundReversalSourceType, type InboundReversalApplication, type InboundReversalContext } from '@/api/project/material/inboundReversal'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { checkPermi } from '@/utils/permission'
import { generateUUID } from '@/utils'
import InboundReversalHistory from './InboundReversalHistory.vue'

interface InboundTarget { id: string; inboundNo: string; inboundType?: 'purchase' | 'acceptance'; status: string }
const props = defineProps<{ warehouseId?: string; refreshList: () => Promise<boolean> }>()
const message = useMessage()
const visible = ref(false), loading = ref(false), submitting = ref(false), loaded = ref(false)
const target = ref<InboundTarget>(), history = ref<InboundReversalApplication[]>([])
const reason = ref(''), historyError = ref(''), submitError = ref(''), refreshError = ref(''), notice = ref('')
const submittedId = ref<string>()
let generation = 0, historySequence = 0
let request: { signature: string; key: string } | undefined
const canQuery = computed(() => checkPermi(['project:product-inbound:query']))
const canUpdate = computed(() => checkPermi(['project:product-inbound:update']))
const blockedReason = computed(() => {
  if (!loaded.value) return ''
  if (target.value?.status === 'reversed' || history.value.some(item => item.approvalStatus === 'approved')) return '原入库单已冲销，只能查看冲销记录。'
  if (history.value.some(item => item.approvalStatus === 'processing')) return '原入库单已有待审批冲销申请，请等待审批结果。'
  return ''
})
const canApply = computed(() => visible.value && loaded.value && !historyError.value && !loading.value
  && canQuery.value && canUpdate.value && target.value?.status === 'confirmed' && !blockedReason.value && !submittedId.value)
const failureText = (node: string, cause: unknown) => {
  const text = typeof cause === 'string' ? cause : cause instanceof Error ? cause.message : ''
  const safe = /^入库数量冲销.*失败：/.test(text) && text.length < 300 && !/[\r\n]|exception|\bSQL\b|stack|java\./i.test(text)
  console.error(`${node}：${safe ? text : '请求未完成，请核对网络或权限后重试'}`, cause)
  return `${node}：${safe ? text : '请求未完成，请核对网络或权限后重试，当前输入已保留。'}`
}
const currentContext = (): InboundReversalContext => {
  if (!canQuery.value) throw new Error('入库数量冲销查询失败：没有查看权限')
  const warehouseId = normalizeWarehouseId(props.warehouseId), sourceDocumentId = normalizeWarehouseId(target.value?.id)
  if (!warehouseId || !sourceDocumentId) throw new Error('入库数量冲销查询失败：原单或当前仓库无效，请从仓库详情重新进入')
  return { sourceType: inboundReversalSourceType(target.value?.inboundType), sourceDocumentId, warehouseId }
}
const isCurrent = (session: number) => visible.value && generation === session
const loadHistory = async () => {
  const session = generation, sequence = ++historySequence
  loading.value = true; loaded.value = false; historyError.value = ''
  try {
    const data = await InboundReversalApi.history(currentContext())
    if (!isCurrent(session) || sequence !== historySequence) return
    history.value = data; loaded.value = true
    if (submittedId.value && data.some(item => item.id === submittedId.value && item.approvalStatus === 'rejected')) {
      submittedId.value = undefined; request = undefined; reason.value = ''
    }
  } catch (cause) {
    if (isCurrent(session) && sequence === historySequence) historyError.value = `${submittedId.value ? '冲销申请已提交；' : ''}${failureText('冲销历史加载失败', cause)}`
  } finally { if (isCurrent(session) && sequence === historySequence) loading.value = false }
}
const close = () => { visible.value = false; generation++; historySequence++; loading.value = false; submitting.value = false }
const open = async (row: InboundTarget) => {
  generation++; historySequence++; visible.value = true; target.value = { ...row }
  history.value = []; loaded.value = false; loading.value = false; submitting.value = false
  reason.value = ''; historyError.value = ''; submitError.value = ''; refreshError.value = ''; notice.value = ''
  submittedId.value = undefined; request = undefined
  await loadHistory()
}
const retryRefresh = async () => {
  const session = generation
  await loadHistory()
  if (!isCurrent(session)) return
  refreshError.value = ''
  try {
    const refreshed = await props.refreshList()
    if (isCurrent(session) && refreshed !== true) refreshError.value = '冲销申请已提交，但入库列表刷新失败，请重试刷新。'
  } catch (cause) {
    console.error('冲销申请提交后入库列表刷新失败', cause)
    if (isCurrent(session)) refreshError.value = '冲销申请已提交，但入库列表刷新失败，请重试刷新。'
  }
}
const submit = async () => {
  if (!canApply.value || submitting.value) return
  const trimmed = reason.value.trim()
  if (!trimmed || [...trimmed].length > 500) { submitError.value = '冲销申请提交失败：请填写500字以内的冲销原因'; return }
  const session = generation
  submitting.value = true; submitError.value = ''
  try {
    const content = { ...currentContext(), reason: trimmed }
    const signature = JSON.stringify({ ...content, history: history.value.map(item => [item.id, item.approvalStatus]) })
    if (request?.signature !== signature) request = { signature, key: generateUUID() }
    const id = await InboundReversalApi.submit({ ...content, requestKey: request.key })
    if (!isCurrent(session)) return
    submittedId.value = id; notice.value = '冲销申请已提交，可在下方查询审批结果。'
    message.success('冲销申请已提交')
    await retryRefresh()
  } catch (cause) { if (isCurrent(session)) submitError.value = failureText('冲销申请提交失败', cause) }
  finally { if (isCurrent(session)) submitting.value = false }
}
watch(() => props.warehouseId, close)
onBeforeUnmount(close)
defineExpose({ open })
</script>

<style scoped>
.reversal-dialog { display: grid; min-width: 0; gap: 16px; color: var(--ui-text); }
.reversal-dialog__source { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 1fr); gap: 16px; margin: 0; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.reversal-dialog__source > div { min-width: 0; }
.reversal-dialog__source dt { margin-bottom: 6px; color: var(--ui-text-secondary); font-size: 12px; }
.reversal-dialog__source dd { overflow: hidden; margin: 0; white-space: nowrap; text-overflow: ellipsis; font-size: 14px; }
.reversal-dialog__error { display: flex; align-items: flex-start; gap: 12px; }
.reversal-dialog__error :deep(.el-alert) { flex: 1; }
@media (max-width: 760px) { .reversal-dialog__source { grid-template-columns: minmax(0, 1fr); } .reversal-dialog__error { flex-direction: column; } }
</style>
