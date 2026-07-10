<template>
  <ProjectDemoPage
    title="字段权限"
    subtitle="查看字段级可见、可编辑等权限配置。"
    icon="ep:key"
    endpoint="/project/field-permission"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectFieldPermission' })
</script>
