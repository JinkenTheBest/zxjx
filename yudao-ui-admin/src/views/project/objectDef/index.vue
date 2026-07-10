<template>
  <ProjectDemoPage
    title="对象定义"
    subtitle="项目动态对象元数据，用于表单和列表配置。"
    icon="ep:collection"
    endpoint="/project/object-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectObjectDef' })
</script>
