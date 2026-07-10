<template>
  <ProjectDemoPage
    title="项目工序"
    subtitle="展示项目下工序权重、进度和状态。"
    icon="ep:list"
    endpoint="/project/process-task"
    :columns="processTaskColumns"
    :search-fields="processTaskSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { processTaskColumns, processTaskSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectProcessTask' })
</script>
