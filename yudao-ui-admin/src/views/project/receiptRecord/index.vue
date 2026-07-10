<template>
  <ProjectDemoPage
    title="回款记录"
    subtitle="查看项目回款金额、付款方和审批状态。"
    icon="ep:wallet"
    endpoint="/project/receipt-record"
    :columns="receiptColumns"
    :search-fields="receiptSearchFields"
  />
</template>

<script lang="ts" setup>
import ProjectDemoPage from '../components/ProjectDemoPage.vue'
import { receiptColumns, receiptSearchFields } from '../components/pagePresets'

defineOptions({ name: 'ProjectReceiptRecord' })
</script>
