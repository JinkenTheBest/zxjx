<template>
  <ProjectDemoPage
    title="成品入库"
    subtitle="按项目登记验收后的成品入库，确认后同步增加库存并沉淀库存流水。"
    icon="ep:download"
    endpoint="/project/product-inbound"
    :columns="productInboundColumns"
    :search-fields="productInboundSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { productInboundColumns, productInboundSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectProductInbound' })
</script>
