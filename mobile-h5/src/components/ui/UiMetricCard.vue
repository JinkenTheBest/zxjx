<template>
  <article class="ui-metric-card">
    <div class="ui-metric-card__label">{{ label }}</div>
    <div class="ui-metric-card__value">
      {{ value }}
      <span v-if="unit" class="ui-metric-card__unit">{{ unit }}</span>
    </div>
    <div v-if="trend" class="ui-metric-card__trend">{{ trend }}</div>
  </article>
</template>

<script setup lang="ts">
defineProps<{
  label: string
  value: string
  unit?: string
  trend?: string
}>()
</script>
