<template>
  <ProjectDemoPage
    title="表单定义"
    subtitle="查看项目业务表单定义和启用状态。"
    icon="ep:document"
    endpoint="/project/form-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectFormDef' })
</script>
