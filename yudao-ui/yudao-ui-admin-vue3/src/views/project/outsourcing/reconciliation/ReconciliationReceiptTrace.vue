<template>
  <section class="receipt-trace">
    <h3>{{ frozen ? '确认时收货快照' : '已确认收货' }}</h3>
    <el-alert v-if="receipts == null" title="当前无收货明细查看权限" type="info" :closable="false" />
    <p v-else-if="!receipts.length" class="receipt-trace__empty">暂无已确认收货记录</p>
    <article v-for="receipt in receipts || []" :key="receipt.id" class="receipt-trace__document">
      <el-descriptions title="收货基础信息" :column="2" border size="small">
        <el-descriptions-item label="收货单号">{{ receipt.receiptNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabels[receipt.status] || '未知状态' }}</el-descriptions-item>
        <el-descriptions-item label="建单时间">{{ displayTime(receipt.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="确认时间">{{ displayTime(receipt.confirmedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="receipt.reversedAt" label="冲销时间">{{ displayTime(receipt.reversedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="receipt.remark" label="备注" :span="2">{{ receipt.remark }}</el-descriptions-item>
      </el-descriptions>
      <h4>返回数量</h4>
      <el-table :data="receipt.items" border size="small" empty-text="暂无返回明细">
        <el-table-column label="返回类型" min-width="135">
          <template #default="{ row }">{{ itemTypeLabels[row.itemType] || '未知返回类型' }}</template>
        </el-table-column>
        <el-table-column label="返回数量" align="right" min-width="120">
          <template #default="{ row }">{{ formatQuantityDisplay(row.quantity, '—') }}</template>
        </el-table-column>
        <el-table-column label="单位" min-width="90">
          <template #default="{ row }">{{ row.unitSnapshot || '—' }}</template>
        </el-table-column>
      </el-table>
    </article>
  </section>
</template>

<script setup lang="ts">
import type { ProjectOutsourcingReconciliationReceiptTraceVO } from '@/api/project/outsourcing/reconciliation'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatQuantityDisplay } from '@/utils/numberDisplay'

defineProps<{ receipts: ProjectOutsourcingReconciliationReceiptTraceVO[] | null; frozen?: boolean }>()

const statusLabels: Record<string, string> = { DRAFT: '草稿', CONFIRMED: '已确认', REVERSED: '已冲销' }
const itemTypeLabels: Record<string, string> = {
  REPAIRED_RETURN: '修好返回',
  UNUSED_INPUT_RETURN: '未修好返回',
  PROCESSED_OUTPUT: '加工产出',
  INPUT_CONSUMPTION: '投料消耗'
}
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
</script>

<style scoped>
.receipt-trace { display: grid; gap: 12px; }
.receipt-trace h3, .receipt-trace h4 { margin: 0; color: var(--ui-text); }
.receipt-trace h4 { margin: 12px 0 8px; font-size: 13px; }
.receipt-trace__document { padding: 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.receipt-trace__empty { margin: 0; color: var(--ui-text-secondary); }
</style>
