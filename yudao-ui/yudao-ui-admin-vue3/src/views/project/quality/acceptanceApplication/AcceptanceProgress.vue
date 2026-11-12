<script setup lang="ts">
import { computed } from 'vue'
import type { AcceptanceProgress } from '@/api/project/quality/acceptanceApplication'
const props = defineProps<{ progress?: AcceptanceProgress }>()
const inboundLabels: Record<string, string> = { completed: '已全部入库', partial: '部分入库', pending: '待入库', not_required: '本轮无合格品', pending_inspection: '待检验', canceled: '申请已取消', voided: '验收记录已作废', unavailable: '关联数据不可用' }
const reworkLabels: Record<string, string> = { not_required: '本轮无需返工', pending_rectification: '待返工', rectifying: '返工中', pending_recheck: '待复验', recheck_qualified: '已复验合格', recheck_unqualified: '复验未通过', voided: '已作废', pending_inspection: '待检验', canceled: '申请已取消', unavailable: '关联数据不可用' }
const inboundLabel = computed(() => inboundLabels[props.progress?.inboundStatus || ''] || '当前进度暂不可用')
const reworkLabel = computed(() => reworkLabels[props.progress?.reworkStatus || ''] || '当前进度暂不可用')
const quantity = (value: string | number) => String(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')
const showQuantity = computed(() => props.progress?.qualifiedQty != null && props.progress?.inboundQty != null && ['completed', 'partial', 'pending'].includes(props.progress.inboundStatus))
</script>
<template>
  <div class="acceptance-progress">
    <div><span class="acceptance-progress__label">本轮合格品</span><strong :class="{ 'is-complete': progress?.inboundStatus === 'completed' }">{{ inboundLabel }}</strong><span v-if="showQuantity">{{ quantity(progress!.inboundQty!) }} / {{ quantity(progress!.qualifiedQty!) }}</span></div>
    <div><span class="acceptance-progress__label">关联返工</span><span :class="{ 'is-complete': progress?.reworkStatus === 'recheck_qualified' }">{{ reworkLabel }}</span></div>
  </div>
</template>
<style scoped>
.acceptance-progress{display:flex;flex-direction:column;gap:8px;line-height:1.6;font-size:13px}.acceptance-progress>div{display:flex;align-items:baseline;flex-wrap:wrap;gap:6px 10px}.acceptance-progress__label{color:var(--ui-text-secondary,#60738d);font-size:12px}.acceptance-progress strong{font-weight:600}.is-complete{color:#167458}
</style>
