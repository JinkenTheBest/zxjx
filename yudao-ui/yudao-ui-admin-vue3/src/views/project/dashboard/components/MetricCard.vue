<script lang="ts" setup>
withDefaults(
  defineProps<{
    label: string
    value: string | number
    note: string
    icon: string
    tone?: 'gold' | 'green' | 'blue' | 'red'
  }>(),
  { tone: 'gold' }
)
</script>

<template>
  <article
    class="metric-card"
    :class="`metric-card--${tone}`"
    :aria-label="`${label}：${value}；${note}`"
  >
    <div class="metric-card__top">
      <span>{{ label }}</span>
      <i class="metric-card__icon" aria-hidden="true"><Icon :icon="icon" :size="18" /></i>
    </div>
    <strong>{{ value }}</strong>
    <p>{{ note }}</p>
  </article>
</template>

<style lang="scss" scoped>
.metric-card {
  --metric-accent: var(--ui-gold-600);
  --metric-soft: var(--ui-gold-050);
  position: relative;
  min-width: 0;
  min-height: 118px;
  padding: 16px 18px 15px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background:
    radial-gradient(circle at 96% 0%, var(--metric-soft), transparent 44%),
    var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  animation: metric-in 0.34s var(--ui-ease-out) both;
  transition:
    border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out),
    transform var(--ui-motion-fast) var(--ui-ease-out);

  &::before {
    position: absolute;
    inset: 0 auto 0 0;
    width: 3px;
    background: var(--metric-accent);
    content: '';
  }

  &:hover {
    border-color: #c7d5e5;
    box-shadow: var(--ui-shadow-float);
    transform: translateY(-2px);
  }

  &__top {
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: var(--ui-text-secondary);
    font-size: 12px;
  }

  &__icon {
    display: grid;
    width: 30px;
    height: 30px;
    place-items: center;
    border-radius: 8px;
    color: var(--metric-accent);
    background: var(--metric-soft);
    font-style: normal;
  }

  strong {
    display: block;
    margin-top: 9px;
    overflow-wrap: anywhere;
    color: var(--ui-navy-950);
    font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif;
    font-size: clamp(25px, 2vw, 32px);
    font-variant-numeric: tabular-nums;
    line-height: 1.05;
  }

  p {
    margin: 7px 0 0;
    color: var(--ui-text-secondary);
    font-size: 10px;
    line-height: 1.45;
  }

  &--gold {
    --metric-accent: var(--ui-gold-700);
    --metric-soft: var(--ui-gold-050);
  }

  &--green {
    --metric-accent: #248866;
    --metric-soft: #edf8f3;
  }

  &--blue {
    --metric-accent: var(--ui-blue-600);
    --metric-soft: #edf4fd;
  }

  &--red {
    --metric-accent: #bf5343;
    --metric-soft: #fcefeb;
  }
}

@keyframes metric-in {
  from { opacity: 0; transform: translate3d(0, 18px, 0) scale(0.98); }
  to { opacity: 1; transform: translate3d(0, 0, 0) scale(1); }
}

@media (prefers-reduced-motion: reduce) {
  .metric-card {
    animation-duration: 0.01ms !important;
    transition-duration: 0.01ms !important;
  }

  .metric-card:hover {
    transform: none;
  }
}
</style>
