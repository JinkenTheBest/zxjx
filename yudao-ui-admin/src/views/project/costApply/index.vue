<template>
  <ProjectDemoPage
    title="费用申请"
    subtitle="费用申请单只能发起一次审批，变更需撤回后重新提交新版本。"
    icon="ep:money"
    endpoint="/project/cost-apply"
    :columns="costApplyColumns"
    :search-fields="costApplySearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { costApplyColumns, costApplySearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectCostApply' })
</script>
