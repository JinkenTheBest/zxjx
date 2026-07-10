<template>
  <ProjectDemoPage
    title="列表字段"
    subtitle="查看列表列定义、排序和展示配置。"
    icon="ep:scale-to-original"
    endpoint="/project/list-column-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectListColumnDef' })
</script>
