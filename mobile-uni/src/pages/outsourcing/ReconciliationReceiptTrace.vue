<script setup lang="ts">
import type { OutsourcingReceiptTrace } from '@/api/outsourcing'
import { formatDate, formatNumber } from '@/domain/businessDisplay'

defineProps<{ receipts: OutsourcingReceiptTrace[]; frozen?: boolean }>()
const receiptStatus = (value: string) => ({ DRAFT: '草稿', CONFIRMED: '已确认', REVERSED: '已冲销' }[value] || '未知状态')
const returnType = (value: string) => ({ REPAIRED_RETURN: '修好返回', UNUSED_INPUT_RETURN: '未修好返回' }[value] || '返回数量')
</script>

<template>
  <view class="form-card zx-card info-section">
    <text class="info-section-title">{{ frozen ? '返回数量与历史追溯' : '收货基础信息与返回数量' }}</text>
    <text v-if="!receipts.length" class="receipt-note">{{ frozen ? '本次对账没有参与结算的收货单' : '该订单暂无已确认收货记录' }}</text>
    <view v-for="receipt in receipts" :key="receipt.id" class="receipt-card">
      <view class="receipt-head"><text>{{ receipt.receiptNo }}</text><text>{{ receiptStatus(receipt.status) }}</text></view>
      <text v-if="receipt.createTime">创建时间 {{ formatDate(receipt.createTime, true) }}</text>
      <text v-if="receipt.confirmedAt">确认时间 {{ formatDate(receipt.confirmedAt, true) }}</text>
      <text v-if="receipt.reversedAt">冲销时间 {{ formatDate(receipt.reversedAt, true) }}</text>
      <text v-if="receipt.remark">收货备注 {{ receipt.remark }}</text>
      <view v-for="item in receipt.items" :key="item.id" class="receipt-quantity">
        <text>{{ returnType(item.itemType) }}</text>
        <text>{{ formatNumber(item.quantity) }} {{ item.unitSnapshot || '' }}</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.receipt-card{display:flex;flex-direction:column;gap:12rpx;margin-top:20rpx;padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;font-size:24rpx;line-height:1.6;overflow-wrap:anywhere}
.receipt-head,.receipt-quantity{display:flex;justify-content:space-between;gap:16rpx}.receipt-head{font-weight:600;color:var(--zx-color-title)}
.receipt-note{font-size:24rpx;color:var(--zx-color-muted)}
</style>
