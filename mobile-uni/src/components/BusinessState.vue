<script setup lang="ts">
withDefaults(defineProps<{
  type: 'loading' | 'empty' | 'error' | 'denied' | 'submitting'
  title: string
  description?: string
}>(), {
  description: ''
})
</script>

<template>
  <view class="business-state" :class="`business-state--${type}`">
    <view class="business-state__mark" aria-hidden="true">
      {{ type === 'loading' || type === 'submitting' ? '···' : type === 'empty' ? '○' : '!' }}
    </view>
    <view class="business-state__copy">
      <text class="business-state__title">{{ title }}</text>
      <text v-if="description" class="business-state__description">{{ description }}</text>
    </view>
  </view>
</template>

<style scoped>
.business-state {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 36rpx 28rpx;
  border: 0;
  border-radius: 24rpx;
  background: rgba(255,255,255,.65);
}

.business-state__mark {
  display: flex;
  flex: 0 0 54rpx;
  align-items: center;
  justify-content: center;
  width: 54rpx;
  height: 54rpx;
  border-radius: 18rpx;
  background: var(--zx-color-primary-soft);
  color: var(--zx-color-primary-dark);
  font-size: 26rpx;
  font-weight: 800;
}

.business-state__copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 6rpx;
}

.business-state__title {
  color: var(--zx-color-title);
  font-size: 28rpx;
  font-weight: 600;
}

.business-state__description {
  color: var(--zx-color-muted);
  font-size: 24rpx;
  line-height: 1.5;
}

.business-state--error .business-state__mark,
.business-state--denied .business-state__mark {
  background: var(--zx-color-danger-soft);
  color: var(--zx-color-danger);
}
</style>
