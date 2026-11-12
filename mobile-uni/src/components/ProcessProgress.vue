<script setup lang="ts">
import { computed } from 'vue'
import { progressPresentation } from '@/domain/businessDisplay'

const props = withDefaults(defineProps<{ value?: string | number | null; summary?: boolean; label?: string }>(), { summary: false, label: '当前进度' })
const progress = computed(() => progressPresentation(props.value))
</script>

<template>
  <view class="process-progress" :class="{ 'process-progress--summary': summary }">
    <view class="process-progress__head"><text>{{ label }}</text><text>{{ progress.label }}</text></view>
    <view class="process-progress__track" :role="progress.available ? 'progressbar' : undefined" :aria-valuenow="progress.available ? progress.width : undefined" aria-valuemin="0" aria-valuemax="100" :aria-label="label">
      <view :style="{ width: `${progress.width}%` }" />
    </view>
  </view>
</template>

<style scoped>
.process-progress{margin-top:28rpx}.process-progress__head{display:flex;align-items:baseline;justify-content:space-between;gap:20rpx;color:var(--zx-color-muted);font-size:24rpx}.process-progress__head text:last-child{color:var(--zx-color-title);font-size:29rpx;font-weight:500;font-variant-numeric:tabular-nums}.process-progress__track{height:9rpx;overflow:hidden;margin-top:14rpx;border-radius:99rpx;background:#e1eae2}.process-progress__track>view{height:100%;border-radius:inherit;background:var(--zx-color-primary);transition:width .25s ease}.process-progress--summary{padding:28rpx;border-radius:18rpx;background:var(--zx-color-primary-soft)}.process-progress--summary .process-progress__head{align-items:flex-start;flex-direction:column;gap:12rpx}.process-progress--summary .process-progress__head text:last-child{font-size:58rpx;line-height:1.2}.process-progress--summary .process-progress__track{margin-top:22rpx}
@media(prefers-reduced-motion:reduce){.process-progress__track>view{transition:none}}
</style>
