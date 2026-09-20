<template>
  <section
    class="ui-state-panel"
    :data-state="state"
    :role="state === 'error' ? 'alert' : undefined"
    :aria-busy="state === 'loading' ? 'true' : undefined"
    aria-live="polite"
  >
    <strong class="ui-state-panel__title">{{ title }}</strong>
    <p v-if="description" class="ui-state-panel__description">{{ description }}</p>
    <div v-if="$slots.actions" class="ui-state-panel__actions">
      <slot name="actions" />
    </div>
  </section>
</template>

<script setup lang="ts">
defineProps<{
  state: 'loading' | 'empty' | 'error' | 'readonly'
  title: string
  description?: string
}>()
</script>
