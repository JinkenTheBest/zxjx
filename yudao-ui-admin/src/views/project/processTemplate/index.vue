<template>
  <ProjectDemoPage
    title="工序模板"
    subtitle="维护项目执行工序模板，为进度和报工提供基础定义。"
    icon="ep:operation"
    endpoint="/project/process-template"
    :columns="processTemplateColumns"
    :search-fields="processTemplateSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { processTemplateColumns, processTemplateSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectProcessTemplate' })
</script>
