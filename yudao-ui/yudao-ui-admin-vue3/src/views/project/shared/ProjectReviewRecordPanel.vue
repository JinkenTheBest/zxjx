<template>
  <section class="project-review-record" :aria-label="title">
    <h3>{{ title }}</h3>
    <p v-if="!records.length" class="project-review-record__empty">暂无审核记录</p>
    <ol v-else>
      <li v-for="record in records" :key="record.key" :data-pending="record.pending === true">
        <div class="project-review-record__heading"><strong>{{ record.title }}</strong><span>{{ record.status }}</span></div>
        <p>审核人：{{ record.actorName?.trim() || (record.pending ? '处理人待确定' : '未记录审核人') }}</p>
        <p>时间：{{ formatDisplayDateTime(record.occurredAt, record.occurredAt == null || record.occurredAt === '' ? '未记录时间' : '日期异常') }}</p>
        <p class="project-review-record__reason">意见：{{ record.reason?.trim() || '未记录意见' }}</p>
      </li>
    </ol>
  </section>
</template>

<script lang="ts" setup>
import { formatDisplayDateTime } from '@/utils/dateDisplay'

defineOptions({ name: 'ProjectReviewRecordPanel' })
withDefaults(defineProps<{
  title?: string
  records: Array<{
    key: string
    title: string
    status: string
    actorName?: string
    occurredAt?: unknown
    reason?: string
    pending?: boolean
  }>
}>(), { title: '审核记录' })
</script>

<style scoped>
.project-review-record { min-width: 0; color: var(--ui-text); }
.project-review-record h3 { margin: 0 0 14px; color: var(--ui-navy-900); font-size: 15px; }
.project-review-record ol { display: grid; gap: 12px; margin: 0; padding-left: 20px; }
.project-review-record li { min-width: 0; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.project-review-record li[data-pending='true'] { border-left: 3px solid var(--ui-blue-600); }
.project-review-record__heading { display: flex; flex-wrap: wrap; gap: 6px 12px; font-size: 13px; overflow-wrap: anywhere; }
.project-review-record__heading span, .project-review-record__empty { color: var(--ui-text-secondary); }
.project-review-record p { margin: 6px 0; font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.project-review-record__reason { white-space: pre-wrap; }
</style>
