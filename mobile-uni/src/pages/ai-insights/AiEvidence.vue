<script setup lang="ts">
import { onUnmounted } from 'vue'
import type { AiEvidenceKey } from '@/api/aiDashboard'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { useAiEvidence } from './useAiInsights'
import { sourceLabel, sourceNumber } from './insightPresentation'

const props = defineProps<AiEvidenceKey & { count: number }>()
const state = useAiEvidence(() => ({ runId: props.runId, sectionKey: props.sectionKey, findingId: props.findingId }))
const { rows, total, expanded, loaded, loading, error, toggle, load } = state
onUnmounted(state.dispose)
</script>

<template>
  <view class="evidence">
    <button class="evidence-toggle" data-action="evidence-toggle" :aria-expanded="expanded" @click="toggle"><text>业务依据</text><text>{{ count }} 条 {{ expanded ? '⌃' : '⌄' }}</text></button>
    <view v-if="expanded" class="evidence-body">
      <text v-if="error" class="evidence-error" role="alert">{{ error }}</text>
      <view v-for="row in rows" :key="row.id" class="source-row">
        <text class="source-title">{{ sourceLabel(row.label || row.sourceType) }}</text>
        <text v-if="row.projectName" class="source-name">{{ row.projectName }}</text>
        <text v-if="sourceNumber(row)" class="source-number">业务编号 {{ sourceNumber(row) }}</text>
        <view class="source-field"><text>指标值</text><text>{{ formatNumber(row.value) }}</text></view>
        <view class="source-field"><text>采集时间</text><text>{{ formatDate(row.capturedAt, true) }}</text></view>
      </view>
      <text v-if="loaded && !rows.length && !error" class="evidence-note">当前结论没有来源明细</text>
      <button v-if="!loaded || error || rows.length < total" class="evidence-more" data-action="evidence-more" :disabled="loading" @click="load">{{ loading ? '正在读取依据' : error ? '重试当前页' : loaded ? '加载更多' : '读取业务依据' }}</button>
      <text v-else class="evidence-note">已显示全部 {{ total }} 条依据</text>
    </view>
  </view>
</template>

<style scoped>
.evidence{margin-top:24rpx;border-top:1rpx solid var(--zx-color-border)}.evidence-toggle{display:flex;justify-content:space-between;align-items:center;min-height:88rpx;margin:0;padding:12rpx 0;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:25rpx;text-align:left}.evidence-toggle text:last-child{font-size:23rpx;font-weight:400}.source-row{margin-bottom:18rpx;padding:22rpx;background:var(--zx-color-primary-soft);border-radius:14rpx}.source-title,.source-name,.source-number{display:block;overflow-wrap:anywhere;line-height:1.6}.source-title{font-size:25rpx;font-weight:600;color:var(--zx-color-title)}.source-name{margin-top:8rpx;font-size:24rpx}.source-number{font-size:22rpx;color:var(--zx-color-muted)}.source-field{display:flex;justify-content:space-between;gap:20rpx;margin-top:16rpx;font-size:22rpx;line-height:1.5}.source-field text:first-child{flex-shrink:0;color:var(--zx-color-muted)}.source-field text:last-child{min-width:0;text-align:right;overflow-wrap:anywhere}.evidence-note,.evidence-error{display:block;margin:14rpx 0;font-size:23rpx;line-height:1.6;color:var(--zx-color-muted)}.evidence-error{color:var(--zx-color-danger)}.evidence-more{min-height:76rpx;margin:18rpx 0 0;padding:16rpx;border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:1.6;border-radius:14rpx}.evidence-more[disabled]{opacity:.6}
</style>
