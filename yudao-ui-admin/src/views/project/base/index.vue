<template>
  <ProjectDemoPage
    title="项目档案"
    subtitle="展示客户、合同金额、项目进度和回款核心信息。"
    icon="ep:folder-opened"
    endpoint="/project/base"
    :columns="projectColumns"
    :search-fields="projectSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { projectColumns, projectSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectBase' })
</script>
