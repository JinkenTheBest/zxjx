<script setup lang="ts">
import { computed } from 'vue'
import { approvalStatusLabel } from '@/domain/approvalDisplay'
import { businessStatusLabel, businessStatusTone } from '@/domain/businessLabels'

const props = defineProps<{ status?: string | number }>()
const value = computed(() => typeof props.status === 'string' ? props.status.trim().toLowerCase() : props.status)
const label = computed(() => {
  if (typeof value.value === 'number') return approvalStatusLabel(value.value)
  if (value.value === 'processing') return '审批中'
  if (value.value === 'confirmed') return '已通过'
  return businessStatusLabel(value.value, '待审批')
})
const tone = computed(() => {
  if (typeof value.value !== 'number') return value.value === 'pending' ? 'warning' : businessStatusTone(value.value)
  if (value.value === 2) return 'success'
  if ([3, 5].includes(value.value)) return 'danger'
  if ([0, 1, 7].includes(value.value)) return 'warning'
  return 'neutral'
})
</script>

<template>
  <view class="approval-status-badge" :class="`approval-status-badge--${tone}`" :aria-label="`审批状态：${label}`"><text class="approval-status-badge__caption">审批状态</text><text class="approval-status-badge__value">{{ label }}</text></view>
</template>

<style scoped>
.approval-status-badge{display:flex;flex-shrink:0;flex-direction:column;align-items:center;justify-content:center;gap:6rpx;min-width:136rpx;max-width:210rpx;padding:14rpx 18rpx;border:1rpx solid #c7d4df;border-radius:14rpx;background:#edf2f6;color:#344350;text-align:center;line-height:1.4}.approval-status-badge__caption{font-size:21rpx;font-weight:500}.approval-status-badge__value{font-size:30rpx;font-weight:750;overflow-wrap:anywhere}.approval-status-badge--success{border-color:#82b59c;background:#e2f1e8;color:#19553d}.approval-status-badge--warning{border-color:#d5aa58;background:#fff2d5;color:#805415}.approval-status-badge--danger{border-color:#d28a8a;background:#ffeded;color:#9f2d2d}
</style>
