<script setup lang="ts">
import { computed } from 'vue'
import type { DashboardNumber } from '@/api/dashboard'
import { barGeometry } from './dashboardPresentation'
const props = defineProps<{ rows: { label: string; value: DashboardNumber; valueLabel: string; detail?: string }[]; maximum?: number }>()
const numbers = computed(() => props.rows.map(row => Number(row.value)).filter(Number.isFinite))
const minimum = computed(() => Math.min(0, ...numbers.value))
const maximum = computed(() => Math.max(0, props.maximum ?? 0, ...numbers.value))
const zeroLine = computed(() => barGeometry(0, minimum.value, maximum.value).left)
const colors = ['#338a73', '#4d82c8', '#cb9b42', '#8876b0', '#58a3aa', '#bd765b']
</script>
<template>
  <view class="dashboard-bars" data-chart="bars">
    <view v-for="(row, index) in rows" :key="index" class="dashboard-bars__row">
      <view class="dashboard-bars__caption"><view class="dashboard-bars__label"><view class="dashboard-bars__dot" :style="{ background: colors[index % colors.length] }" /><text>{{ row.label }}</text></view><text class="dashboard-bars__value">{{ row.valueLabel }}</text></view>
      <view class="dashboard-bars__track"><view v-if="minimum < 0 && maximum > 0" class="dashboard-bars__zero" :style="{ left: zeroLine }" /><view class="dashboard-bars__fill" :style="{ ...barGeometry(row.value, minimum, maximum), background: Number(row.value) < 0 ? '#bd765b' : colors[index % colors.length] }" /></view>
      <text v-if="row.detail" class="dashboard-bars__detail">{{ row.detail }}</text>
    </view>
    <text v-if="minimum < 0" class="dashboard-bars__detail">{{ maximum > 0 ? '零线左侧为负值' : '右端为零，左侧为负值' }}</text>
  </view>
</template>
<style scoped>
.dashboard-bars { display: flex; flex-direction: column; gap: 28rpx; }
.dashboard-bars__caption { display: flex; align-items: baseline; justify-content: space-between; gap: 20rpx; font-size: 25rpx; color: var(--zx-color-title); overflow-wrap: anywhere; }
.dashboard-bars__label { display: flex; align-items: center; gap: 12rpx; flex: 1; min-width: 0; }
.dashboard-bars__label > text { min-width: 0; }
.dashboard-bars__dot { width: 12rpx; height: 12rpx; flex: 0 0 12rpx; border-radius: 4rpx; }
.dashboard-bars__value { text-align: right; font-weight: 600; max-width: 65%; font-variant-numeric: tabular-nums; }
.dashboard-bars__track { position: relative; height: 14rpx; background: #f0f3f7; border-radius: 8rpx; margin: 14rpx 0 8rpx; }
.dashboard-bars__fill { position: absolute; height: 100%; border-radius: 6rpx; background: var(--zx-color-primary); }
.dashboard-bars__zero { position: absolute; z-index: 1; top: -4rpx; height: 20rpx; width: 2rpx; background: #858f88; }
.dashboard-bars__detail { display: block; color: var(--zx-color-muted); font-size: 21rpx; line-height: 1.6; }
</style>
