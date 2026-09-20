<script lang="ts" setup>
defineProps<{
  title: string
  eyebrow?: string
  loading?: boolean
  empty?: boolean
  emptyText?: string
  emptyAction?: string
}>()

defineEmits<{ emptyAction: [] }>()
</script>

<template>
  <section class="dashboard-panel">
    <header class="dashboard-panel__header">
      <div>
        <p v-if="eyebrow">{{ eyebrow }}</p>
        <h2>{{ title }}</h2>
      </div>
      <slot name="extra"></slot>
    </header>
    <el-skeleton v-if="loading" :rows="5" animated class="dashboard-panel__skeleton" />
    <div v-else-if="empty" class="dashboard-panel__empty">
      <Icon icon="ep:circle-check" :size="28" />
      <strong>{{ emptyText || '当前没有需要关注的内容' }}</strong>
      <span>您可以继续处理其他项目工作，稍后回来查看最新变化。</span>
      <el-button v-if="emptyAction" link @click="$emit('emptyAction')">{{ emptyAction }}</el-button>
    </div>
    <div v-else class="dashboard-panel__body"><slot></slot></div>
  </section>
</template>

<style lang="scss" scoped>
.dashboard-panel {
  position: relative;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out);

  &::before {
    position: absolute;
    top: 0;
    right: 0;
    left: 0;
    z-index: 1;
    height: 2px;
    background: linear-gradient(90deg, var(--ui-gold-400), var(--ui-blue-600) 46%, transparent 82%);
    content: '';
  }

  &:hover {
    border-color: #c7d5e5;
    box-shadow: var(--ui-shadow-float);
  }

  &__header {
    display: flex;
    min-height: 66px;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    padding: 14px 18px 13px;
    border-bottom: 1px solid var(--ui-border);
  }

  &__header p {
    margin: 0 0 4px;
    color: var(--ui-gold-700);
    font-size: 9px;
    font-weight: 800;
    letter-spacing: 0.13em;
    text-transform: uppercase;
  }

  &__header h2 {
    margin: 0;
    color: var(--ui-navy-950);
    font-size: 16px;
    font-weight: 700;
  }

  &__body { min-height: 148px; padding: 16px 18px; }
  &__skeleton { padding: 18px; }

  &__empty {
    display: flex;
    min-height: 176px;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 20px;
    color: var(--ui-text-secondary);
    text-align: center;
  }

  &__empty .el-icon {
    margin-bottom: 10px;
    color: var(--ui-blue-600);
  }

  &__empty strong { color: var(--ui-navy-900); font-size: 14px; }
  &__empty span { max-width: 340px; margin-top: 6px; font-size: 11px; line-height: 1.65; }
  &__empty .el-button { min-height: 36px; margin-top: 6px; color: var(--ui-blue-600); }

  :deep(.el-button:focus-visible) {
    outline: 3px solid rgb(40 120 232 / 22%);
    outline-offset: 2px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .dashboard-panel,
  .dashboard-panel :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
