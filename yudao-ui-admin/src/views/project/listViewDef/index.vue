<template>
  <ProjectDemoPage
    title="列表视图"
    subtitle="查看列表视图定义和适用对象。"
    icon="ep:tickets"
    endpoint="/project/list-view-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectListViewDef' })
</script>
