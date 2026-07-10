<template>
  <ProjectDemoPage
    title="成本台账"
    subtitle="费用、领料和报工产生的项目成本汇总查询。"
    icon="ep:notebook"
    endpoint="/project/cost-ledger"
    :columns="ledgerColumns"
    :search-fields="ledgerSearchFields"
    detail-from-row
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { ledgerColumns, ledgerSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectCostLedger' })
</script>
