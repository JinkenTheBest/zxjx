<template>
  <ProjectDemoPage
    title="字段定义"
    subtitle="查看动态字段编码、名称和启用状态。"
    icon="ep:edit-pen"
    endpoint="/project/field-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectFieldDef' })
</script>
