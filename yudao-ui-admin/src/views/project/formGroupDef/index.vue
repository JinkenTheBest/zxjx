<template>
  <ProjectDemoPage
    title="表单分组"
    subtitle="查看表单分组与布局配置。"
    icon="ep:grid"
    endpoint="/project/form-group-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectFormGroupDef' })
</script>
