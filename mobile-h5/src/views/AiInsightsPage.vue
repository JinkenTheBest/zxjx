<template>
  <main class="page ai-page">
    <van-nav-bar title="AI 洞察" left-arrow @click-left="goBack($router)" />
    <header class="ai-hero">
      <p>经营分析</p><h1>看清风险，找到依据</h1>
      <span>项目、成本、库存与费用的最新分析结论</span>
      <div><small>最近生成</small><strong>{{ formatDisplayDateTime(dashboard?.generatedAt, '暂无分析') }}</strong></div>
      <span v-if="dashboard?.scopeLabel">{{ dashboard.scopeLabel }}</span>
    </header>
    <div class="heading"><h2>最新分析</h2><van-button type="primary" plain size="small" :loading="loading" @click="load">刷新结果</van-button></div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="dashboard?.errorMessage" class="error" role="alert">{{ analysisMessage(dashboard.errorMessage) }}</p>
    <van-loading v-if="loading && !dashboard" class="loading">读取分析结果</van-loading>
    <van-empty v-if="!loading && !error && (!dashboard || dashboard.status === 'empty')" description="暂无分析结果，请先在 PC 端生成分析" />
    <template v-if="dashboard && dashboard.status !== 'empty'">
      <article v-for="section in sections" :key="section.key" class="insight-card">
        <header class="card-heading"><div><span class="icon"><van-icon :name="section.icon" /></span><h2>{{ section.title }}</h2></div><van-tag :type="statusTone(section.status)">{{ statusLabel(section.status) }}</van-tag></header>
        <p class="conclusion">{{ analysisMessage(section.summary) || '本次没有返回该项分析结论。' }}</p>
        <div v-if="visibleMetrics(section.metrics).length" class="metrics"><div v-for="metric in visibleMetrics(section.metrics)" :key="metric.label"><span>{{ metric.label }}</span><strong>{{ metric.value }}</strong></div></div>
        <section v-for="(finding, index) in section.findings" :key="finding.id || index" class="finding">
          <div class="finding-heading"><strong>{{ findingTitle(finding.title) }}</strong><van-tag v-if="finding.level" :type="riskTone(finding.level)">{{ riskLabel(finding.level) }}</van-tag></div>
          <p v-if="finding.detail">{{ analysisMessage(finding.detail) }}</p>
          <dl v-if="visibleMetrics(finding.metrics).length"><div v-for="metric in visibleMetrics(finding.metrics)" :key="metric.label"><dt>{{ metric.label }}</dt><dd>{{ metric.value }}</dd></div></dl>
          <AiEvidence v-if="runId && finding.id && (finding.sourceCount || 0) > 0" :key="runId + ':' + finding.id" :run-id="runId" :section-key="section.key" :finding-id="String(finding.id)" :count="finding.sourceCount || 0" />
        </section>
        <AiEvidence v-if="runId && section.key !== 'management-advice' && (section.sourceCount || 0) > 0" :key="runId + ':' + section.key" :run-id="runId" :section-key="section.key" :finding-id="section.key + ':summary'" :count="section.sourceCount || 0" />
        <p v-else-if="!section.sourceCount" class="no-source">本次未提供业务来源明细</p>
      </article>
    </template>
    <p class="disclaimer">分析仅供辅助判断，业务操作仍需人工确认。</p>
    <BottomTabs active="home" />
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, ref } from 'vue'
import { ProjectAiDashboardApi, type ProjectAiDashboardVO, type ProjectAiDashboardSectionKey } from '@/api/mobileAiDashboard'
import { formatDisplayDateTime, formatDisplayDate } from '@/utils/dateDisplay'
import AiEvidence from './ai/AiEvidence.vue'
import BottomTabs from '@/views/components/BottomTabs.vue'
import { metricLabels, reportLabels } from './ai/insightPresentation'
const dashboard = ref<ProjectAiDashboardVO>()
const loading = ref(false), error = ref('')
const categories: { key: ProjectAiDashboardSectionKey; title: string; icon: string }[] = [
  { key: 'project-summary', title: '项目经营摘要', icon: 'bar-chart-o' },
  { key: 'cost-risk', title: '成本风险提醒', icon: 'balance-o' },
  { key: 'inventory-warning', title: '库存预警分析', icon: 'logistics' },
  { key: 'expense-anomaly', title: '费用异常提示', icon: 'gold-coin-o' },
  { key: 'management-advice', title: '管理建议', icon: 'bulb-o' }
]
const runId = computed(() => String(dashboard.value?.runId || dashboard.value?.id || ''))
const sections = computed(() => categories.map(category => {
  const section = dashboard.value?.sections?.find(item => item.key === category.key)
  return { ...section, ...category, status: section?.status || 'empty', findings: section?.findings || [] }
}))
async function load() {
  if (loading.value) return
  loading.value = true; error.value = ''
  try { dashboard.value = await ProjectAiDashboardApi.getLatest() }
  catch (err) { error.value = err instanceof Error ? err.message : '分析读取失败，请重试' }
  finally { loading.value = false }
}
const statuses: Record<string, string> = { empty: '暂无结论', pending: '等待分析', running: '分析中', success: '分析完成', partial: '部分完成', failed: '分析失败' }
const statusLabel = (value?: string) => statuses[value || ''] || '状态未返回'
const statusTone = (value?: string) => value === 'success' ? 'success' : value === 'failed' ? 'danger' : 'warning'
const riskLabel = (value: string) => ({ high: '高风险', medium: '需关注', low: '低风险', normal: '正常' }[value.toLowerCase()] || '风险未评估')
const riskTone = (value: string) => value.toLowerCase() === 'high' ? 'danger' : value.toLowerCase() === 'medium' ? 'warning' : value.toLowerCase() === 'normal' || value.toLowerCase() === 'low' ? 'success' : 'primary'
const messages: Record<string, string> = {
  SNAPSHOT_EXECUTION_FAILED: '本次分析执行失败，请在 PC 端重新分析。', ANALYZER_UNAVAILABLE: '该项分析暂不可用，请在 PC 端重新分析。', ANALYZER_FAILED: '该项分析执行失败，暂未生成有效结论。',
  AI_MANAGEMENT_SUGGESTION_UNAVAILABLE: '管理建议暂未生成，请检查 AI 连接后重新分析。', AI_QUOTA_EXHAUSTED: 'AI 服务额度不足，管理建议暂不可用。', AI_RESPONSE_INVALID: 'AI 返回内容不完整，请重新分析。', AI_CREDENTIAL_MISSING: 'AI 服务尚未配置，请联系管理员。'
}
const analysisMessage = (value?: string) => value ? messages[value] || (/^AI snapshot sections|^snapshot-lifecycle/i.test(value) ? '本次未返回可读的业务结论，请在 PC 端重新分析。' : value) : ''
const actions: Record<string, string> = { REVIEW_PROGRESS: '复核进度', REVIEW_COST: '复核成本', REVIEW_MATERIAL: '复核物料', REVIEW_INVENTORY: '复核库存', REVIEW_REPORT: '复核报表' }
const findingTitle = (title?: string) => actions[title || ''] || title || '分析结论'
function visibleMetrics(metrics?: Array<{ label: string; value: string | number }>) {
  return (metrics || []).flatMap(metric => {
    const parts = metric.label.split(' · '), key = parts[parts.length - 1]
    if (/(?:Id|Ids)$/.test(key)) return []
    const label = metricLabels[key] || (/[\u4e00-\u9fff]/.test(key) ? key : '')
    if (!label) return []
    let value = formatDisplayNumber(metric.value)
    if ((key === 'profitRate' || key === 'averageProfitRate') && metric.value != null && metric.value !== '') value = `${formatDisplayNumber(metric.value, '—', 2)}%`
    if (key === 'reportCode') value = reportLabels[String(value)] || '业务报表'
    if (key === 'planFinishDate' || key === 'bizDate') value = formatDisplayDate(value, '—')
    if (key === 'latestOutboundTime') value = formatDisplayDateTime(value, '—')
    return [{ label: parts.length > 1 ? `${reportLabels[parts[0]] || parts[0]} · ${label}` : label, value }]
  })
}
onMounted(load)
</script>
<style scoped>
.ai-page { max-width: 520px; width: 100%; box-sizing: border-box; margin-left: auto; margin-right: auto; padding-left: 18px; padding-right: 18px; background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%); padding-top: 0; padding-bottom: calc(100px + env(safe-area-inset-bottom)); color: var(--ui-text); }
:deep(.van-nav-bar) { margin: 0 -18px; }
.ai-hero { position: relative; overflow: hidden; margin-top: 16px; padding: 18px 16px 15px; color: var(--ui-text); border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }
.ai-hero::before { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%)); content: ""; }
.ai-hero p { color: var(--ui-gold-700); font-size: 12px; margin: 0; }.ai-hero h1 { font-size: 24px; margin: 10px 0; }.ai-hero > span { font-size: 13px; line-height: 1.7; color: var(--ui-text-secondary); display: block; }.ai-hero div { display: grid; gap: 6px; border-top: 1px solid var(--ui-border); padding-top: 16px; margin-top: 18px; }.ai-hero small { color: var(--ui-text-secondary); }.ai-hero strong { font-size: 14px; }
.heading { display: flex; justify-content: space-between; align-items: center; margin: 22px 0 12px; }.heading h2 { font-size: 18px; margin: 0; }
.insight-card { padding: 16px; margin-bottom: 16px; overflow-wrap: anywhere; border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }
.card-heading, .card-heading > div, .finding-heading { display: flex; align-items: center; gap: 10px; justify-content: space-between; }.card-heading > div { justify-content: flex-start; min-width: 0; }.card-heading h2 { margin: 0; font-size: 17px; }.card-heading :deep(.van-tag), .finding-heading :deep(.van-tag) { flex-shrink: 0; }.icon { display: grid; place-items: center; background: #edf4ff; border-radius: 10px; width: 36px; height: 36px; color: #2878e8; flex-shrink: 0; font-size: 21px; }
.conclusion { font-size: 15px; line-height: 1.8; margin: 18px 0; }.metrics { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 10px; }.metrics > div { background: #f4f8fe; padding: 12px; border: 1px solid #e0e8f4; border-radius: 10px; }.metrics span { display: block; font-size: 12px; line-height: 1.5; color: #607a9c; }.metrics strong { display: block; margin-top: 7px; font-size: 16px; }
.finding { border-top: 1px solid #e3eaf4; margin-top: 18px; padding-top: 16px; }.finding-heading strong { font-size: 14px; }.finding p { font-size: 14px; line-height: 1.8; color: #435f80; }.finding dl { margin: 10px 0; }.finding dl div { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; padding: 9px 0; font-size: 13px; }.finding dt { color: #637a98; }.finding dd { margin: 0; text-align: right; }.no-source,.disclaimer { font-size: 12px; color: #7184a0; line-height: 1.6; }.no-source { margin-bottom: 0; }.disclaimer { text-align: center; }.error { padding: 14px; border-radius: 10px; color: #a8392c; background: #fff0ea; font-size: 14px; line-height: 1.7; }.loading { text-align: center; padding: 30px; }
@media(max-width:359px) { .card-heading h2 { font-size: 15px; }.insight-card { padding: 14px; }.metrics { grid-template-columns: 1fr; } }
</style>
