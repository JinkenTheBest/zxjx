<template>
  <details class="evidence" @toggle="onToggle">
    <summary>业务依据 <span>{{ count }} 条</span></summary>
    <p v-if="error" role="alert">{{ error }}</p>
    <article v-for="row in rows" :key="row.id">
      <strong>{{ sourceLabel(row.label || row.sourceType) }}</strong>
      <p>{{ row.projectName || row.sourceNo || '业务记录' }}</p>
      <dl><div><dt>指标值</dt><dd>{{ formatDisplayNumber(row.value) }}</dd></div><div><dt>采集时间</dt><dd>{{ formatDisplayDateTime(row.capturedAt, '—') }}</dd></div></dl>
    </article>
    <p v-if="loaded && !rows.length && !error">当前结论没有来源明细</p>
    <van-button v-if="!loaded || error || rows.length < total" block plain size="small" :loading="loading" @click="load">{{ error ? '重新加载' : loaded ? '加载更多' : '读取业务依据' }}</van-button>
  </details>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { ref } from 'vue'
import { ProjectAiDashboardApi, type ProjectAiDashboardSectionKey, type ProjectAiDashboardSourceVO } from '@/api/mobileAiDashboard'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { reportLabels } from './insightPresentation'
const props = defineProps<{ runId: string; sectionKey: ProjectAiDashboardSectionKey; findingId: string; count: number }>()
const rows = ref<ProjectAiDashboardSourceVO[]>([])
const loaded = ref(false), loading = ref(false), error = ref(''), total = ref(0)
const pageNo = ref(1)
const sourceNames: Record<string, string> = { material: '领料', labor: '报工', expense: '费用申请', outsourcing: '外协', rework: '返工' }
const sourceLabel = (value?: string) => reportLabels[value || ''] || sourceNames[value || ''] || (value && /[\u4e00-\u9fff]/.test(value) ? value : '业务来源')
async function load() {
  if (loading.value) return
  loading.value = true; error.value = ''
  try {
    const result = await ProjectAiDashboardApi.getSources({ runId: props.runId, sectionKey: props.sectionKey, findingId: props.findingId, pageNo: pageNo.value, pageSize: 10 })
    rows.value.push(...result.list); total.value = result.total; loaded.value = true; pageNo.value++
  } catch (err) { error.value = err instanceof Error ? err.message : '业务依据读取失败，请重试' }
  finally { loading.value = false }
}
function onToggle(event: Event) { if ((event.target as HTMLDetailsElement).open && !loaded.value) void load() }
</script>
<style scoped>
.evidence { margin-top: 16px; border-top: 1px solid #dce5f1; padding-top: 12px; }
summary { min-height: 32px; cursor: pointer; color: #174578; font-weight: 600; font-size: 14px; }
summary span { float: right; color: #637a98; font-weight: 400; }
article { margin: 10px 0; padding: 12px; border-radius: 10px; background: #f4f8fe; overflow-wrap: anywhere; }
strong { font-size: 14px; } p { color: #637a98; font-size: 13px; line-height: 1.6; }
dl { margin: 0; } dl div { display: flex; justify-content: space-between; gap: 12px; margin-top: 8px; font-size: 12px; } dt { color: #637a98; flex-shrink: 0; } dd { margin: 0; text-align: right; }
[role=alert] { color: #b74431; }
</style>
