<template>
  <ProjectDemoPage
    title="表单字段"
    subtitle="查看表单字段绑定关系和展示顺序。"
    icon="ep:menu"
    endpoint="/project/form-field-def"
    :columns="simpleConfigColumns"
    :search-fields="configSearchFields"
    row-hint="配置页用于演示元数据查询能力，新增/编辑仍建议按后续低频管理流程补齐。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { configSearchFields, simpleConfigColumns } from '../components/pagePresets'

defineOptions({ name: 'ProjectFormFieldDef' })
</script>
