<script setup lang="ts">
import type { ApplicationItem, InboundReversalApplication } from '@/api/applications'
import { formatNumber } from '@/domain/businessDisplay'

defineProps<{ materialItems?: ApplicationItem[]; reversal?: InboundReversalApplication }>()
</script>

<template>
  <view v-if="materialItems?.length" class="form-card zx-card">
    <text class="form-card__title">领料明细</text>
    <view v-for="(item, index) in materialItems" :key="item.id || index" class="material-detail">
      <text>{{ index + 1 }}. {{ item.materialName || '物料名称不可用' }}</text>
      <text>领料仓库：{{ item.warehouseName || '仓库信息不可用' }}</text>
      <text>规格：{{ item.specModel || '—' }} · 单位：{{ item.unit || '—' }}</text>
      <text>申请数量：{{ formatNumber(item.qty) }}</text>
      <text v-if="item.remark">备注：{{ item.remark }}</text>
    </view>
  </view>
  <view v-if="reversal" class="form-card zx-card">
    <text class="form-card__title">入库数量冲销申请</text>
    <view class="material-detail">
      <text>原入库单：{{ reversal.sourceNo || '单号不可用' }}</text>
      <text>仓库：{{ reversal.warehouseName || '仓库信息不可用' }}</text>
      <text>申请原因：{{ reversal.reason || '未填写' }}</text>
    </view>
    <view v-for="(item, index) in reversal.items" :key="index" class="material-detail">
      <text>{{ index + 1 }}. {{ item.materialName || '物料名称不可用' }}</text>
      <text>规格：{{ item.specModel || '—' }} · 单位：{{ item.unit || '—' }}</text>
      <text>冲销数量：{{ formatNumber(item.quantity) }}</text>
    </view>
  </view>
</template>

<style scoped>
.material-detail{display:flex;flex-direction:column;gap:14rpx;margin-top:20rpx;padding:22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;font-size:25rpx;line-height:1.6;overflow-wrap:anywhere}.material-detail>text:first-child{color:var(--zx-color-title);font-weight:600}
</style>
