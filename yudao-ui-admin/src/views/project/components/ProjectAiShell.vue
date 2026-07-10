<template>
  <ProjectDemoPage
    title="AI 洞察"
    subtitle="展示项目、费用、领料、库存、报表规则分析结果，向量检索和聊天编排仍按后续 AI 决策推进。"
    icon="ep:magic-stick"
    endpoint="/project/ai/result"
    :columns="columns"
    :search-fields="searchFields"
    detail-from-row
    row-hint="当前 AI 结果来自确定性规则引擎和已存分析结果；模型、检索和聊天能力需要独立验收。"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from './ProjectDemoPage.vue'
import type { ProjectColumnConfig, ProjectSearchFieldConfig } from './types'

defineOptions({ name: 'ProjectAiShell' })

const columns: ProjectColumnConfig[] = [
  { prop: 'id', label: '结果 ID', width: 100 },
  { prop: 'taskId', label: '任务 ID', width: 100 },
  { prop: 'bizType', label: '业务类型', minWidth: 130 },
  { prop: 'bizId', label: '业务 ID', width: 110 },
  { prop: 'riskLevel', label: '风险等级', type: 'risk', width: 120 },
  { prop: 'summary', label: '分析摘要', minWidth: 260 },
  { prop: 'modelName', label: '模型/规则', minWidth: 160 },
  { prop: 'createTime', label: '分析时间', type: 'datetime', minWidth: 170 }
]

const searchFields: ProjectSearchFieldConfig[] = [
  { prop: 'bizType', label: '业务类型' },
  { prop: 'bizId', label: '业务 ID' },
  {
    prop: 'riskLevel',
    label: '风险等级',
    type: 'select',
    options: [
      { label: '高风险', value: 'high' },
      { label: '中风险', value: 'medium' },
      { label: '低风险', value: 'low' },
      { label: '正常', value: 'normal' }
    ]
  }
]
</script>
