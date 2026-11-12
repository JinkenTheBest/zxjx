<script setup lang="ts">
withDefaults(defineProps<{ label: string; aboveTabBar?: boolean; disabled?: boolean }>(), { aboveTabBar: false, disabled: false })
const emit = defineEmits<{ (event: 'click'): void }>()
</script>

<template>
  <view class="floating-action-space" :class="{ 'floating-action-space--tabs': aboveTabBar }" />
  <view class="floating-action" :class="{ 'floating-action--tabs': aboveTabBar }">
    <view class="floating-action__inner"><button class="floating-action__button zx-pressable" :disabled="disabled" @click="emit('click')"><text class="floating-action__plus">＋</text><text>{{ label }}</text></button></view>
  </view>
</template>

<style scoped>
.floating-action-space{height:calc(120rpx + env(safe-area-inset-bottom))}.floating-action-space--tabs{height:calc(230rpx + env(safe-area-inset-bottom))}.floating-action{position:fixed;z-index:80;right:0;bottom:0;left:0;pointer-events:none}.floating-action__inner{width:100%;max-width:520px;margin:0 auto;padding:18rpx 28rpx calc(18rpx + env(safe-area-inset-bottom));background:linear-gradient(180deg,rgba(244,247,251,0),rgba(244,247,251,.96) 40%)}.floating-action__button{display:flex;align-items:center;justify-content:center;gap:10rpx;width:100%;height:88rpx;margin:0;padding:0 24rpx;border:0;border-radius:22rpx;background:var(--zx-color-primary);box-shadow:0 10rpx 26rpx rgba(19,138,114,.22);color:#fff;font-size:28rpx;font-weight:600;line-height:88rpx;pointer-events:auto}.floating-action__button::after{border:0}.floating-action__plus{font-size:34rpx;font-weight:400}.floating-action__button[disabled]{opacity:.5}.floating-action--tabs{bottom:calc(110rpx + env(safe-area-inset-bottom))}.floating-action--tabs .floating-action__inner{padding-bottom:12rpx}
</style>
