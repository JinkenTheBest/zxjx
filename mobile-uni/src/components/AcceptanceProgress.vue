<script setup lang="ts">
import { computed } from 'vue'
import type { AcceptanceProgress } from '@/api/quality'
const props = defineProps<{ progress?: AcceptanceProgress }>()
const inboundLabels: Record<string, string> = { completed: '已全部入库', partial: '部分入库', pending: '待入库', not_required: '本轮无合格品', pending_inspection: '待检验', canceled: '申请已取消', voided: '验收记录已作废', unavailable: '关联数据不可用' }
const reworkLabels: Record<string, string> = { not_required: '本轮无需返工', pending_rectification: '待返工', rectifying: '返工中', pending_recheck: '待复验', recheck_qualified: '已复验合格', recheck_unqualified: '复验未通过', voided: '已作废', pending_inspection: '待检验', canceled: '申请已取消', unavailable: '关联数据不可用' }
const inboundLabel = computed(() => inboundLabels[props.progress?.inboundStatus || ''] || '当前进度暂不可用')
const reworkLabel = computed(() => reworkLabels[props.progress?.reworkStatus || ''] || '当前进度暂不可用')
const quantity = (value: string | number) => String(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')
const showQuantity = computed(() => props.progress?.qualifiedQty != null && props.progress?.inboundQty != null && ['completed', 'partial', 'pending'].includes(props.progress.inboundStatus))
</script>
<template>
  <view class="acceptance-progress">
    <text class="acceptance-progress__title">当前进度</text>
    <view class="acceptance-progress__row"><text class="acceptance-progress__label">本轮合格品</text><view class="acceptance-progress__value"><text :class="{ 'is-complete': progress?.inboundStatus === 'completed' }">{{ inboundLabel }}</text><text v-if="showQuantity" class="acceptance-progress__quantity">{{ quantity(progress!.inboundQty!) }} / {{ quantity(progress!.qualifiedQty!) }}</text></view></view>
    <view class="acceptance-progress__row"><text class="acceptance-progress__label">关联返工</text><text class="acceptance-progress__value" :class="{ 'is-complete': progress?.reworkStatus === 'recheck_qualified' }">{{ reworkLabel }}</text></view>
  </view>
</template>
<style scoped>
.acceptance-progress{margin-top:24rpx;padding:24rpx;border-radius:14rpx;background:#f5f7fa}.acceptance-progress__title{display:block;margin-bottom:18rpx;font-size:26rpx;font-weight:600;color:var(--zx-color-title)}.acceptance-progress__row{display:flex;align-items:baseline;gap:20rpx;margin-top:12rpx;font-size:25rpx;line-height:1.6}.acceptance-progress__label{flex:0 0 145rpx;color:var(--zx-color-muted)}.acceptance-progress__value{display:flex;flex:1;min-width:0;flex-wrap:wrap;gap:6rpx 16rpx;overflow-wrap:anywhere;color:var(--zx-color-title)}.acceptance-progress__quantity{font-weight:600}.is-complete{color:var(--zx-color-primary-dark);font-weight:600}
</style>
