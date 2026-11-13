<template>
  <el-badge
    v-if="failed || (count !== undefined && count > 0)"
    class="approval-todo-badge"
    :value="failed ? '?' : count"
    :max="99"
    :type="failed ? 'warning' : 'danger'"
    :title="description"
    :aria-label="description"
  />
</template>

<script setup lang="ts">
import { useApprovalTodoBadge } from './useApprovalTodoBadge'

const { count, failed, description } = useApprovalTodoBadge()
</script>

<style scoped>
.approval-todo-badge { margin-left: 8px; vertical-align: middle; line-height: 1; }
.approval-todo-badge :deep(.el-badge__content) { min-width: 18px; height: 18px; padding: 0 5px; border: 0; border-radius: 10px; line-height: 18px; font-size: 11px; color: #fff; }
</style>
