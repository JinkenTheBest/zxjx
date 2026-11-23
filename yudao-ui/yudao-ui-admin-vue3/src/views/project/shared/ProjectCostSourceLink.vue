<template>
  <el-button v-if="isMonthly && row.sourceDocumentId && checkPermi(['project:monthly-expense:query'])" link type="primary" @click="openMonthly">{{ label }}</el-button>
  <router-link v-else-if="destination" :to="destination" class="text-primary">{{ label }}</router-link>
  <span v-else>{{ label }}</span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ProjectCostLedgerVO } from '@/api/project/costLedger'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'

const props = defineProps<{ row: ProjectCostLedgerVO }>()
const emit = defineEmits<{ 'open-monthly': [id: string] }>()
const openMonthly = () => { if (props.row.sourceDocumentId) emit('open-monthly', props.row.sourceDocumentId) }
const isMonthly = computed(() => ['monthly_manufacturing_allocation', 'monthly_social_insurance_allocation'].includes(props.row.sourceType))
const label = computed(() => {
  if (props.row.sourceType === 'repair_labor' && props.row.occurDate) return `${formatDisplayDate(props.row.occurDate)} 维修工费`
  return formatBusinessName(props.row.sourceNo || props.row.sourceDescription, props.row.sourceId)
})
const destination = computed(() => {
  if (props.row.sourceType === 'cost_apply' && checkPermi(['project:cost-apply:query'])) {
    const id = normalizePositiveLong(props.row.sourceDocumentId ?? props.row.sourceId)
    return id ? { path: '/project/cost-apply', query: { sourceCostApplyId: id } } : undefined
  }
  if (props.row.sourceType === 'repair_labor' && props.row.projectId && checkPermi(['project:repair-labor:create']))
    return { path: '/project/repair-labor', query: { sourceProjectId: String(props.row.projectId) } }
  const id = props.row.sourceDocumentId
  if (!id) return undefined
  if (props.row.sourceType === 'freight_allocation' && checkPermi(['project:freight:query']))
    return { path: '/project/freight', query: { freightId: String(id) } }
  if (['process_initial_labor', 'process_dispatch_labor'].includes(props.row.sourceType) && checkPermi(['project:process-task:query']))
    return { path: '/project/process-task', query: { sourceTaskId: String(id) } }
  if (props.row.sourceType === 'rework_labor' && checkPermi(['project:rework-record:query']))
    return { path: '/project/rework-record', query: { sourceReworkId: String(id) } }
  return undefined
})
</script>
