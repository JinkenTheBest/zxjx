<template>
  <StockLedger :key="warehouseId" :warehouse-id="warehouseId" embedded />
</template>
<script setup lang="ts">
import StockLedger from '@/views/project/stockLedger/index.vue'
defineProps<{ warehouseId: string }>()
</script>
