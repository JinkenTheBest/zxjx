<template>
  <ProjectDemoPage
    title="物料档案"
    subtitle="查看物料编码、规格、库存和预警状态。"
    icon="ep:box"
    endpoint="/project/material"
    :columns="materialColumns"
    :search-fields="materialSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { materialColumns, materialSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectMaterial' })
</script>
