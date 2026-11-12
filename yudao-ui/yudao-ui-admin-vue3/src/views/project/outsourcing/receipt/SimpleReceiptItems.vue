<template>
  <div v-loading="loading" class="simple-receipt">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon>
      <el-button link type="primary" @click="load">重新加载订单</el-button>
    </el-alert>
    <el-empty v-else-if="!orderId" description="选择外协订单后，自动带出需要收回的产品" :image-size="64" />
    <template v-else-if="order">
      <div class="order-summary">
        <span>供应商 <strong>{{ order.vendorNameSnapshot || '供应商名称不可用' }}</strong></span>
        <el-tag>外协维修 · 虚拟收发</el-tag>
      </div>
      <section>
        <header><h3>本次修好返回</h3><p>填写这次实际收到的数量，不收的产品留空。</p></header>
        <div class="table-scroll">
          <el-table :data="receiving" row-key="key" border>
            <el-table-column label="产品" min-width="240"><template #default="{ row }"><strong class="material-name" :title="name(row.orderItemId)">{{ name(row.orderItemId) }}</strong><div class="hint">订单数量：{{ planned(row.orderItemId) }}</div></template></el-table-column>
            <el-table-column label="本次收回数量" min-width="160"><template #default="{ row }"><el-input v-model="row.quantity" inputmode="decimal" placeholder="未收回可留空" /></template></el-table-column>
          </el-table>
        </div>
      </section>
      <section>
        <header class="return-heading"><div><h3>本次未修好返回</h3><p>未修好但已返回的产品不计损耗。</p></div><el-switch v-model="showReturns" active-text="有未修好返回" /></header>
        <div v-if="showReturns" class="table-scroll">
          <el-table :data="returns" row-key="key" border>
            <el-table-column label="维修产品" min-width="240"><template #default="{ row }">{{ name(row.orderItemId) }}</template></el-table-column>
            <el-table-column label="本次退回数量" min-width="160"><template #default="{ row }"><el-input v-model="row.quantity" inputmode="decimal" placeholder="未退回可留空" /></template></el-table-column>
          </el-table>
        </div>
      </section>
    </template>
  </div>
</template>
<script setup lang="ts">
import type { ProjectOutsourcingReceiptItemReqVO } from '@/api/project/outsourcing/receipt'
import { useSimpleReceipt } from './useSimpleReceipt'
const props = defineProps<{ orderId?: string; initialItems: ProjectOutsourcingReceiptItemReqVO[] }>()
const { order, receiving, returns, showReturns, loading, error, name, planned, load, prepare } = useSimpleReceipt(props)
defineExpose({ prepare })
</script>
<style scoped>
.simple-receipt { display: grid; gap: 20px; min-width: 0; }
.order-summary { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 16px; border-radius: 8px; background: var(--ui-canvas); color: var(--ui-text-secondary); }
.order-summary strong { margin-left: 12px; color: var(--ui-navy-900); }
section { border: 1px solid var(--ui-border); border-radius: 12px; padding: 18px; background: var(--ui-surface); min-width: 0; }
header { margin-bottom: 14px; }
h3 { margin: 0; font-size: 17px; color: var(--ui-navy-900); }
header p, .hint { margin: 6px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.table-scroll { overflow-x: auto; }
.material-name { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.usage-card + .usage-card { margin-top: 18px; }
h4 { margin: 0 0 10px; font-size: 14px; color: var(--ui-navy-900); }
.empty-hint { color: var(--ui-text-secondary); background: var(--ui-canvas); padding: 16px; border-radius: 8px; margin: 0; }
.return-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
@media (max-width: 767px) { section { padding: 12px; } .return-heading { align-items: flex-start; flex-direction: column; } }
</style>
