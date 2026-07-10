<template>
  <ProjectDemoPage
    title="领料申请"
    subtitle="领料申请接入 BPM 审批节点，采购/财务确认均在流程内完成。"
    icon="ep:box"
    endpoint="/project/material-requisition"
    :columns="materialReqColumns"
    :search-fields="materialReqSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { materialReqColumns, materialReqSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectMaterialRequisition' })
</script>
