<script setup lang="ts">
import { computed } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import PageHeader from '@/components/PageHeader.vue'
import BusinessState from '@/components/BusinessState.vue'
import { formatDate } from '@/domain/businessDisplay'
import AiEvidence from './AiEvidence.vue'
import { useAiInsights } from './useAiInsights'
import { categories, analysisMessage, findingTitle, riskLabel, ruleVersionText, statusLabel, statusTone, visibleMetrics } from './insightPresentation'

const state = useAiInsights()
const { dashboard, loading, error, allowed, load } = state
const sections = computed(() => categories.map(category => ({ ...dashboard.value?.sections?.find(item => item.key === category.key), ...category })))
onShow(state.activate)
onHide(state.deactivate)
onUnload(state.dispose)
</script>

<template>
  <view class="business-page secondary-page ai-insights-page">
    <PageHeader title="AI洞察" eyebrow="经营分析" back />
    <view class="intro"><text>看清风险，找到依据</text><text>项目、成本、库存与费用的最新分析结论</text></view>
    <view class="result-heading"><text>最新分析</text><button v-if="allowed" data-action="refresh" :disabled="loading" @click="load">{{ loading ? '正在读取' : '刷新结果' }}</button></view>
    <BusinessState v-if="!allowed" type="denied" title="没有AI洞察查看权限" description="请联系管理员核对当前账号权限。" />
    <BusinessState v-else-if="loading" type="loading" title="正在读取分析结果" />
    <BusinessState v-else-if="error" type="error" title="AI分析读取失败" :description="error" />
    <BusinessState v-else-if="!dashboard || dashboard.status==='empty'" type="empty" title="暂无分析结果" description="请先在PC端生成分析，再刷新查看。" />
    <template v-else>
      <view class="snapshot-meta">
        <view><text>最近生成</text><text>{{ formatDate(dashboard.generatedAt, true) }}</text></view>
        <view><text>分析范围</text><text>{{ dashboard.scopeLabel || '按当前账号数据范围' }}</text></view>
        <view><text>分析状态</text><text>{{ statusLabel(dashboard.status) }}</text></view>
        <view><text>规则版本</text><text>{{ ruleVersionText(dashboard.ruleVersions) }}</text></view>
      </view>
      <text v-if="dashboard.errorMessage" class="analysis-error" role="alert">{{ analysisMessage(dashboard.errorMessage) }}</text>
      <view v-for="section in sections" :key="section.key" class="insight-section">
        <view class="section-heading"><text>{{ section.title }}</text><text :class="'status status--'+statusTone(section.status)">{{ statusLabel(section.status || 'empty') }}</text></view>
        <text class="conclusion">{{ analysisMessage(section.summary) || '本次未返回该项分析结论。' }}</text>
        <view v-if="visibleMetrics(section.metrics).length" class="metric-list"><view v-for="(metric,index) in visibleMetrics(section.metrics)" :key="index"><text>{{ metric.label }}</text><text>{{ metric.value }}</text></view></view>
        <view v-for="(finding,index) in section.findings || []" :key="finding.id || index" class="finding">
          <view class="finding-heading"><text>{{ findingTitle(finding.title) }}</text><text v-if="finding.level" class="risk-level">{{ riskLabel(finding.level) }}</text></view>
          <text v-if="finding.detail" class="finding-copy">{{ analysisMessage(finding.detail) }}</text>
          <view class="metric-list"><view v-for="(metric,metricIndex) in visibleMetrics(finding.metrics)" :key="metricIndex"><text>{{ metric.label }}</text><text>{{ metric.value }}</text></view></view>
          <AiEvidence v-if="dashboard.runId && finding.id && (finding.sourceCount || 0)>0" :key="dashboard.runId+':'+section.key+':'+finding.id" :run-id="dashboard.runId" :section-key="section.key" :finding-id="finding.id" :count="finding.sourceCount || 0" />
          <text v-else-if="(finding.sourceCount || 0)>0" class="source-note">业务依据关联信息不完整，请刷新重试。</text>
        </view>
        <AiEvidence v-if="dashboard.runId && section.key!=='management-advice' && (section.sourceCount || 0)>0" :key="dashboard.runId+':'+section.key" :run-id="dashboard.runId" :section-key="section.key" :finding-id="section.key+':summary'" :count="section.sourceCount || 0" />
        <text v-else-if="!section.sourceCount" class="source-note">本次未提供业务来源明细</text>
      </view>
    </template>
    <text class="disclaimer">分析仅供辅助判断，业务操作仍需人工确认。</text>
  </view>
</template>

<style scoped>
.ai-insights-page{padding-bottom:calc(52rpx + env(safe-area-inset-bottom))}.intro{display:flex;flex-direction:column;gap:12rpx;margin:22rpx 0 36rpx;padding:6rpx 4rpx}.intro text:first-child{color:var(--zx-color-title);font-size:32rpx;font-weight:600}.intro text:last-child{color:var(--zx-color-muted);font-size:24rpx;line-height:1.7}.result-heading{display:flex;align-items:center;justify-content:space-between;margin:0 4rpx 20rpx}.result-heading>text{font-size:28rpx;font-weight:600;color:var(--zx-color-title)}.result-heading button{margin:0;padding:12rpx 22rpx;min-height:72rpx;border-radius:14rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:24rpx;line-height:1.8}.result-heading button[disabled]{opacity:.6}.snapshot-meta{padding:6rpx 0 24rpx;margin-bottom:20rpx;border-bottom:1rpx solid var(--zx-color-border)}.snapshot-meta>view{display:flex;gap:24rpx;justify-content:space-between;margin-top:16rpx;font-size:23rpx;line-height:1.6}.snapshot-meta text:first-child{flex-shrink:0;color:var(--zx-color-muted)}.snapshot-meta text:last-child{min-width:0;text-align:right;overflow-wrap:anywhere;color:var(--zx-color-title)}.insight-section{padding:28rpx;margin-bottom:26rpx;border-radius:22rpx;background:#fff}.section-heading,.finding-heading{display:flex;justify-content:space-between;align-items:flex-start;gap:18rpx}.section-heading>text:first-child{font-size:30rpx;line-height:1.5;font-weight:600;color:var(--zx-color-title)}.status{flex-shrink:0;padding:6rpx 12rpx;border-radius:8rpx;background:var(--zx-color-warning-soft);font-size:21rpx;color:var(--zx-color-warning);line-height:1.5}.status--success{color:var(--zx-color-primary-dark);background:var(--zx-color-primary-soft)}.status--danger{color:var(--zx-color-danger);background:var(--zx-color-danger-soft)}.conclusion{display:block;margin:24rpx 0;font-size:27rpx;line-height:1.8;white-space:pre-wrap;overflow-wrap:anywhere;color:var(--zx-color-title)}.metric-list>view{display:flex;justify-content:space-between;gap:24rpx;margin-top:16rpx;font-size:23rpx;line-height:1.6}.metric-list text:first-child{min-width:0;color:var(--zx-color-muted);overflow-wrap:anywhere}.metric-list text:last-child{min-width:0;text-align:right;color:var(--zx-color-title);font-variant-numeric:tabular-nums;overflow-wrap:anywhere}.finding{margin-top:28rpx;padding-top:26rpx;border-top:1rpx solid var(--zx-color-border)}.finding-heading>text:first-child{font-size:26rpx;font-weight:600;line-height:1.6;color:var(--zx-color-title)}.risk-level{flex-shrink:0;font-size:22rpx;color:var(--zx-color-warning);line-height:1.8}.finding-copy{display:block;margin-top:14rpx;white-space:pre-wrap;overflow-wrap:anywhere;font-size:25rpx;line-height:1.8}.source-note,.disclaimer{display:block;font-size:22rpx;color:var(--zx-color-muted);line-height:1.7}.source-note{margin-top:24rpx}.disclaimer{margin:30rpx 4rpx;text-align:center}.analysis-error{display:block;margin-bottom:22rpx;padding:20rpx;color:var(--zx-color-danger);background:var(--zx-color-danger-soft);border-radius:14rpx;font-size:24rpx;line-height:1.7}@media(max-width:359px){.section-heading{flex-wrap:wrap}.metric-list>view{gap:14rpx}.insight-section{padding:24rpx}}
</style>
