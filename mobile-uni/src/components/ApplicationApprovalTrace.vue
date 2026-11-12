<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import type { ApplicationKind } from '@/api/applications'
import { getApplicationApprovalTrace, type ApplicationApprovalTrace } from '@/api/approvalTrace'
import ApprovalTimeline from '@/components/ApprovalTimeline.vue'
import { authState } from '@/stores/auth'

const props = withDefaults(defineProps<{ kind: ApplicationKind; applicationId: string; sourceContext?: boolean; active?: boolean }>(), { active: true })
const trace = ref<ApplicationApprovalTrace>()
const loading = ref(false)
const error = ref('')
let sequence = 0, disposed = false
const load = async () => {
  const current = ++sequence
  trace.value = undefined
  error.value = ''
  loading.value = false
  if (!props.active || disposed) return
  loading.value = true
  try {
    const result = await getApplicationApprovalTrace(props.kind, props.applicationId, props.sourceContext)
    if (current === sequence && props.active && !disposed) trace.value = result
  } catch (reason) {
    if (current === sequence && props.active && !disposed) error.value = reason instanceof Error ? reason.message : '审批流程读取失败，请重新读取'
  } finally { if (current === sequence && props.active && !disposed) loading.value = false }
}
watch(() => [props.kind, props.applicationId, props.sourceContext, props.active], load, { immediate: true, flush: 'sync' })
watch(() => [authState.token, authState.permissions, authState.ready], load, { flush: 'sync' })
onBeforeUnmount(() => { disposed = true; sequence++; trace.value = undefined })
</script>

<template>
  <view v-if="loading || error" class="form-card zx-card application-approval-trace" :aria-busy="loading">
    <text class="form-card__title">审批流程</text>
    <text v-if="loading" class="trace-message">正在读取审批流程…</text>
    <text v-else class="trace-message trace-message--error" role="alert">{{ error }}</text>
    <button v-if="error" class="secondary-submit" @click="load">重新读取审批流程</button>
  </view>
  <ApprovalTimeline v-else-if="trace" :nodes="trace.activityNodes" :status="trace.status" :started="trace.started" />
</template>

<style scoped>
.trace-message{display:block;margin-top:20rpx;color:var(--zx-color-muted);font-size:25rpx;line-height:1.6;overflow-wrap:anywhere}.trace-message--error{color:var(--zx-color-danger)}.application-approval-trace button{margin-top:20rpx}
</style>
