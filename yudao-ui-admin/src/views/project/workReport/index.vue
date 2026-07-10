<template>
  <ProjectDemoPage
    title="项目报工"
    subtitle="汇总人员工时、本次进度和工作内容。"
    icon="ep:timer"
    endpoint="/project/work-report"
    :columns="workReportColumns"
    :search-fields="workReportSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { workReportColumns, workReportSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectWorkReport' })
</script>
