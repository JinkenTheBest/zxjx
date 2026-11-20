<template>
  <section class="reconciliation-preview">
    <div class="reconciliation-preview__header">
      <strong>确认前费用预览</strong>
      <el-button link type="primary" :loading="loading" @click="loadPreview">刷新预览</el-button>
    </div>
    <el-alert type="info" :closable="false" title="按已保存草稿和当前已确认返回计算，尚未入账；正式确认时重新计算。" />
    <p v-if="loading">正在计算费用预览…</p>
    <el-alert v-else-if="errorMessage" class="mt-12px" type="error" :closable="false" :title="errorMessage" />
    <template v-else-if="preview">
      <el-descriptions class="mt-12px" :column="2" border>
        <el-descriptions-item label="预计服务含税">{{ formatDecimalDisplay(preview.serviceGrossAmount) }}</el-descriptions-item>
        <el-descriptions-item label="预计服务未税">{{ formatDecimalDisplay(preview.serviceNetAmount) }}</el-descriptions-item>
        <el-descriptions-item label="预计服务税额">{{ formatDecimalDisplay(preview.serviceTaxAmount) }}</el-descriptions-item>
        <el-descriptions-item v-if="preview.finalPayableAmount == null" label="调整金额">{{ formatDecimalDisplay(preview.adjustmentAmount) }}</el-descriptions-item>
        <el-descriptions-item :label="preview.finalPayableAmount == null ? '预计应付金额' : '最终含税应付金额'">{{ formatDecimalDisplay(preview.finalPayableAmount ?? preview.payableAmount) }}</el-descriptions-item>
      </el-descriptions>
      <el-table class="mt-12px" :data="preview.charges" border size="small" empty-text="暂无费用明细">
        <el-table-column label="费用类型" min-width="100">
          <template #default="{ row }">{{ row.chargeType === 'SERVICE_FEE' ? '维修服务费' : row.chargeType === 'OTHER_ADJUSTMENT' ? '其他调整' : row.chargeType }}</template>
        </el-table-column>
        <el-table-column label="计费修好数量" min-width="115">
          <template #default="{ row }">{{ formatQuantityDisplay(row.quantity, '—') }}</template>
        </el-table-column>
        <el-table-column label="含税单价" min-width="100">
          <template #default="{ row }">{{ row.taxIncludedUnitPrice == null ? '—' : formatDecimalDisplay(row.taxIncludedUnitPrice) }}</template>
        </el-table-column>
        <el-table-column label="含税金额" min-width="100">
          <template #default="{ row }">{{ formatDecimalDisplay(row.grossAmount) }}</template>
        </el-table-column>
        <el-table-column label="说明 / 调整原因" prop="remark" min-width="150" show-overflow-tooltip />
      </el-table>
    </template>
  </section>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ProjectOutsourcingReconciliationApi, type ProjectOutsourcingReconciliationPreviewVO } from '@/api/project/outsourcing/reconciliation'
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'

const props = defineProps<{ reconciliationId: string }>()
const loading = ref(false)
const errorMessage = ref('')
const preview = ref<ProjectOutsourcingReconciliationPreviewVO>()
const runLatest = createLatestRequest()
const loadPreview = () => runLatest({
  request: ProjectOutsourcingReconciliationApi.previewReconciliation,
  args: [props.reconciliationId],
  onStart: () => { loading.value = true; errorMessage.value = ''; preview.value = undefined },
  onSuccess: (value: ProjectOutsourcingReconciliationPreviewVO) => { preview.value = value },
  onError: (error: unknown) => { errorMessage.value = error instanceof Error ? error.message : '外协费用预览失败，请重新加载' },
  onFinish: () => { loading.value = false }
})
watch(() => props.reconciliationId, loadPreview, { immediate: true })
</script>

<style scoped>
.reconciliation-preview { margin: 16px 0; }
.reconciliation-preview__header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
</style>
