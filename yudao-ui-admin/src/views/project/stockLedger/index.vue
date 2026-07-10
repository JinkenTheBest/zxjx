<template>
  <ProjectDemoPage
    title="库存台账"
    subtitle="按物料与项目追踪出入库变化，支撑库存预警演示。"
    icon="ep:goods"
    endpoint="/project/stock-ledger"
    :columns="stockLedgerColumns"
    :search-fields="stockLedgerSearchFields"
    detail-from-row
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { stockLedgerColumns, stockLedgerSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectStockLedger' })
</script>
