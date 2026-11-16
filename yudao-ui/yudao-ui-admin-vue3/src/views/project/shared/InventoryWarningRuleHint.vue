<template>
  <el-tooltip placement="top" :content="ruleText">
    <button type="button" class="inventory-rule-hint" :aria-label="ruleText">
      <Icon icon="ep:warning" :size="16" />
    </button>
  </el-tooltip>
</template>

<script setup lang="ts">
const ruleText = '安全库存为 0 时不启用预警。安全库存大于 0 时，可用库存 ≤ 安全库存 × 1.3 即预警。例如安全库存为 60，可用库存降到 78（含）即预警，低于 60 为库存不足，高于 78 解除预警。'
</script>

<style scoped>
.inventory-rule-hint {
  display: inline-flex;
  vertical-align: middle;
  align-items: center;
  justify-content: center;
  margin-left: 6px;
  padding: 2px;
  border: 0;
  border-radius: 4px;
  color: var(--ui-gold-700, #b8780c);
  background: transparent;
  cursor: help;
}
.inventory-rule-hint:focus-visible { outline: 2px solid currentColor; }
</style>
