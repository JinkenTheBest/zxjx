<script setup lang="ts">
import BusinessState from '@/components/BusinessState.vue'
import type { DashboardSectionState } from './useDashboard'
defineProps<{ title: string; sectionKey: string; state: DashboardSectionState; eyebrow?: string; bare?: boolean }>()
defineEmits<{ retry: [] }>()
</script>
<template>
  <view class="dashboard-panel" :class="{ 'dashboard-panel--bare': bare }">
    <view class="dashboard-panel__heading"><view class="dashboard-panel__copy"><text v-if="eyebrow" class="dashboard-panel__eyebrow">{{ eyebrow }}</text><text class="dashboard-panel__title">{{ title }}</text></view><slot name="heading" /></view>
    <BusinessState v-if="state.status === 'loading' || state.status === 'idle'" type="loading" :title="`正在读取${title}`" />
    <view v-else-if="state.status === 'error'" class="dashboard-panel__error">
      <BusinessState type="error" :title="`${title}暂未读取`" :description="state.error" />
      <button class="dashboard-panel__retry" :data-retry="sectionKey" @click="$emit('retry')">重新读取{{ title }}</button>
    </view>
    <slot v-else-if="state.status === 'ready'" />
  </view>
</template>
<style scoped>
.dashboard-panel { margin: 24rpx 0; padding: 28rpx; border: 1rpx solid #e1e8ef; border-radius: 24rpx; background: #fff; box-shadow: 0 5rpx 18rpx rgba(25,52,70,.025); }
.dashboard-panel--bare { padding: 0; border: 0; background: transparent; box-shadow: none; }
.dashboard-panel__heading { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 16rpx; margin-bottom: 28rpx; padding-bottom: 22rpx; border-bottom: 1rpx solid #edf1f5; }
.dashboard-panel--bare .dashboard-panel__heading { margin-bottom: 20rpx; padding: 0; border: 0; }
.dashboard-panel__copy { display: flex; min-width: 0; flex-direction: column; gap: 7rpx; }
.dashboard-panel__eyebrow { color: #a37a34; font-size: 20rpx; line-height: 1.4; }
.dashboard-panel__title { color: var(--zx-color-title); font-size: 31rpx; font-weight: 650; line-height: 1.4; }
.dashboard-panel__retry { margin: 16rpx 0 0 auto; padding: 0 22rpx; width: fit-content; background: var(--zx-color-primary-soft); color: var(--zx-color-primary-dark); font-size: 24rpx; line-height: 68rpx; border: 0; border-radius: 12rpx; }
.dashboard-panel__retry::after { border: 0; }
</style>
