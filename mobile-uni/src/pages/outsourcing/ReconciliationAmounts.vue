<script setup lang="ts">
import { computed } from 'vue'
import type { ReconciliationAmounts } from '@/api/outsourcing'
import { formatNumber } from '@/domain/businessDisplay'

const props = defineProps<{ detail: ReconciliationAmounts; preview?: boolean }>()
const amounts = computed(() => {
  const detail = props.detail
  const rows = [
    { label: '服务费（含税）', value: detail.serviceGrossAmount },
    { label: '服务费（未税）', value: detail.serviceNetAmount },
    { label: '服务税额', value: detail.serviceTaxAmount }
  ]
  if (detail.finalPayableAmount != null) {
    rows.push({ label: '最终含税应付总额', value: detail.finalPayableAmount })
  } else {
    rows.push({ label: '调整金额', value: detail.adjustmentAmount }, { label: '应付合计', value: detail.payableAmount })
  }
  return rows
})
const chargeLabel = (type?: string) => ({ SERVICE_FEE: '维修服务费', OTHER_ADJUSTMENT: '其他调整', LOSS_DEDUCTION: '供应商责任扣款' }[type || ''] || '费用明细')
</script>

<template>
  <view class="form-card zx-card info-section">
    <text class="info-section-title">{{ preview ? '预计费用组成' : '对账费用组成' }}</text>
    <view class="detail-list">
      <view v-for="row in amounts" :key="row.label" class="detail-row">
        <text>{{ row.label }}</text><text>{{ formatNumber(row.value) }} 元</text>
      </view>
    </view>
    <view v-for="(charge, index) in detail.charges" :key="charge.id || index" class="charge-card">
      <text>{{ index + 1 }}. {{ chargeLabel(charge.chargeType) }}</text>
      <template v-if="charge.chargeType === 'SERVICE_FEE'">
        <text>{{ charge.settlementBasis === 'REPAIRED_RETURN' ? '本次对账修好返回数量' : '结算数量' }}：{{ formatNumber(charge.quantity) }} {{ detail.productUnitSnapshot || '' }}</text>
        <text>含税单价：{{ formatNumber(charge.taxIncludedUnitPrice) }} 元</text>
        <text>税率：{{ formatNumber(charge.taxRate) }}%</text>
      </template>
      <text>含税金额：{{ formatNumber(charge.grossAmount) }} 元</text>
      <text>未税金额：{{ formatNumber(charge.netAmount) }} 元</text>
      <text>税额：{{ formatNumber(charge.taxAmount) }} 元</text>
      <text v-if="charge.chargeType === 'OTHER_ADJUSTMENT'">调整原因：{{ charge.remark || '未提供' }}</text>
      <text v-else-if="charge.remark">说明：{{ charge.remark }}</text>
    </view>
  </view>
</template>

<style scoped>
.charge-card{display:flex;flex-direction:column;gap:12rpx;margin-top:20rpx;padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;font-size:24rpx;line-height:1.6;overflow-wrap:anywhere}.charge-card>text:first-child{font-weight:600;color:var(--zx-color-title)}
</style>
