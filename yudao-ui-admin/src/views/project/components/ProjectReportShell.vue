<template>
  <ProjectDemoPage
    title="项目报表"
    subtitle="报表定义与运行时查询入口，当前基于 schema 中的列表视图和已有报表导出数据。"
    icon="ep:download"
    endpoint="/project/report/def"
    :columns="columns"
    :search-fields="searchFields"
    detail-from-row
    row-hint="报表查询和导出接口已接入；复杂分组聚合按后端已支持能力展示。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from './ProjectDemoPage.vue'
import type { ProjectColumnConfig, ProjectSearchFieldConfig } from './types'

defineOptions({ name: 'ProjectReportShell' })

const columns: ProjectColumnConfig[] = [
  { prop: 'reportCode', label: '报表编码', minWidth: 180 },
  { prop: 'reportName', label: '报表名称', minWidth: 180 },
  { prop: 'objectCode', label: '对象编码', minWidth: 160 },
  { prop: 'ownerType', label: '归属类型', type: 'number', width: 110 },
  { prop: 'defaultFlag', label: '默认', type: 'boolean', width: 90 },
  { prop: 'pageSize', label: '分页', type: 'number', width: 90 },
  { prop: 'createTime', label: '创建时间', type: 'datetime', minWidth: 170 }
]

const searchFields: ProjectSearchFieldConfig[] = [
  { prop: 'reportCode', label: '报表编码' },
  { prop: 'reportName', label: '报表名称' },
  { prop: 'objectCode', label: '对象编码' }
]
</script>
