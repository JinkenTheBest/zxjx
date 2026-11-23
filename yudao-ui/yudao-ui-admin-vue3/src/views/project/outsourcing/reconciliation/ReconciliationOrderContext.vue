<template>
  <div v-loading="loading">
    <p v-if="errorMessage" class="order-context-error" role="alert">{{ errorMessage }}</p>
    <el-button v-if="errorMessage" class="mt-8px" plain type="primary" @click="loadContext">重新加载订单信息</el-button>
    <template v-else-if="context">
      <el-descriptions title="外协订单信息" :column="2" border>
        <el-descriptions-item label="外协单号">{{ context.order.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">{{ orderStatusLabels[context.order.status] || '未知状态' }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ formatBusinessName(context.order.projectName, context.order.projectId) }}</el-descriptions-item>
        <el-descriptions-item v-if="context.order.vendorNameSnapshot" label="供应商">{{ context.order.vendorNameSnapshot }}</el-descriptions-item>
        <el-descriptions-item v-if="context.order.productNameSnapshot" label="产品">{{ context.order.productNameSnapshot }}</el-descriptions-item>
        <el-descriptions-item v-if="context.order.productQtySnapshot != null" label="产品数量">
          {{ formatQuantityDisplay(context.order.productQtySnapshot, '—') }} {{ context.order.productUnitSnapshot || '' }}
        </el-descriptions-item>
        <el-descriptions-item v-if="context.order.plannedStartDate" label="计划开始">{{ formatDisplayDate(context.order.plannedStartDate, '日期异常') }}</el-descriptions-item>
        <el-descriptions-item v-if="context.order.plannedEndDate" label="计划完成">{{ formatDisplayDate(context.order.plannedEndDate, '日期异常') }}</el-descriptions-item>
      </el-descriptions>
      <ReconciliationReceiptTrace class="mt-16px" :receipts="context.receipts" />
    </template>
    <p v-else-if="loading" class="m-0" role="status">正在加载外协订单与收货信息…</p>
  </div>
</template>

<script setup lang="ts">
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import {
  ProjectOutsourcingReconciliationApi,
  type ProjectOutsourcingReconciliationOrderContextVO
} from '@/api/project/outsourcing/reconciliation'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatQuantityDisplay } from '@/utils/numberDisplay'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import ReconciliationReceiptTrace from './ReconciliationReceiptTrace.vue'

const props = defineProps<{ orderId: string }>()
const context = ref<ProjectOutsourcingReconciliationOrderContextVO>()
const loading = ref(false)
const errorMessage = ref('')
const runLatest = createLatestRequest()
const orderStatusLabels: Record<string, string> = {
  DRAFT: '草稿', RELEASED: '已发布', IN_PROGRESS: '进行中', PARTIALLY_RECEIVED: '部分收货',
  PENDING_RECONCILIATION: '待对账', RECONCILED: '已对账', CANCELLED: '已取消'
}

const loadContext = () => runLatest({
  request: ProjectOutsourcingReconciliationApi.getOrderContext,
  args: [props.orderId],
  onStart: () => { loading.value = true; errorMessage.value = ''; context.value = undefined },
  onSuccess: (data: ProjectOutsourcingReconciliationOrderContextVO) => { context.value = data },
  onError: (error: unknown) => { errorMessage.value = getBusinessErrorMessage(error, '外协订单信息加载') },
  onFinish: () => { loading.value = false }
})

watch(() => props.orderId, loadContext, { immediate: true })
</script>

<style scoped>
.order-context-error { margin: 0; color: var(--el-color-danger); overflow-wrap: anywhere; }
</style>
