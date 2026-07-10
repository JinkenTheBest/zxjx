<template>
  <ProjectDemoPage
    title="成品出库"
    subtitle="按项目登记送货与提货，确认后同步扣减库存并记录出库流水。"
    icon="ep:upload"
    endpoint="/project/product-outbound"
    :columns="productOutboundColumns"
    :search-fields="productOutboundSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { productOutboundColumns, productOutboundSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectProductOutbound' })
</script>
