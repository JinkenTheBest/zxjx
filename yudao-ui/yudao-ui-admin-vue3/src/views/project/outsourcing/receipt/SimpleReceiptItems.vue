<template>
  <div v-loading="loading" class="simple-receipt">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon>
      <el-button link type="primary" @click="load">重新加载订单</el-button>
    </el-alert>
    <el-empty v-else-if="!orderId" description="选择外协订单后，自动带出需要收回的物料" :image-size="64" />
    <template v-else-if="order">
      <div class="order-summary">
        <span>供应商 <strong>{{ order.vendorNameSnapshot || '供应商名称不可用' }}</strong></span>
        <el-tag>{{ repair ? '外协维修' : '外协加工' }}</el-tag>
      </div>
      <section>
        <header><h3>{{ repair ? '本次修好收回' : '本次收回的物料' }}</h3><p>填写这次实际收到的数量，不收的物料留空。</p></header>
        <div class="table-scroll">
          <el-table :data="receiving" row-key="key" border>
            <el-table-column label="物料" min-width="240"><template #default="{ row }"><strong>{{ name(row.orderItemId) }}</strong><div class="hint">订单数量：{{ planned(row.orderItemId) }}</div></template></el-table-column>
            <el-table-column label="本次收回数量" min-width="160"><template #default="{ row }"><el-input v-model="row.quantity" inputmode="decimal" placeholder="未收回可留空" /></template></el-table-column>
            <el-table-column label="入库仓库" width="130"><template #default>默认仓库</template></el-table-column>
          </el-table>
        </div>
      </section>
      <section v-if="!repair">
        <header><h3>本次实际用了多少材料</h3><p>按收回物料填写实际耗用量；系统按先发先用关联发料记录。</p></header>
        <p v-if="!activeReceiving.length" class="empty-hint">先填写上方收回数量，再填写对应的材料耗用。</p>
        <article v-for="row in activeReceiving" :key="row.key" class="usage-card">
          <h4>用于：{{ name(row.orderItemId) }}</h4>
          <div class="table-scroll">
            <el-table :data="row.usages" row-key="orderItemId" border>
              <el-table-column label="材料" min-width="240"><template #default="{ row: usage }">{{ name(usage.orderItemId) }}</template></el-table-column>
              <el-table-column label="本次实际耗用" min-width="170"><template #default="{ row: usage }"><el-input v-model="usage.quantity" inputmode="decimal" placeholder="未使用可留空" /></template></el-table-column>
            </el-table>
          </div>
        </article>
      </section>
      <section>
        <header class="return-heading"><div><h3>还有未用完的材料退回？</h3><p>只有实际退回材料时才填写。</p></div><el-switch v-model="showReturns" active-text="有余料退回" /></header>
        <div v-if="showReturns" class="table-scroll">
          <el-table :data="returns" row-key="key" border>
            <el-table-column label="退回材料" min-width="240"><template #default="{ row }">{{ name(row.orderItemId) }}</template></el-table-column>
            <el-table-column label="本次退回数量" min-width="160"><template #default="{ row }"><el-input v-model="row.quantity" inputmode="decimal" placeholder="未退回可留空" /></template></el-table-column>
            <el-table-column label="退回仓库" width="130"><template #default>默认仓库</template></el-table-column>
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
const { order, receiving, returns, showReturns, loading, error, repair, activeReceiving, name, planned, load, prepare } = useSimpleReceipt(props)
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
.usage-card + .usage-card { margin-top: 18px; }
h4 { margin: 0 0 10px; font-size: 14px; color: var(--ui-navy-900); }
.empty-hint { color: var(--ui-text-secondary); background: var(--ui-canvas); padding: 16px; border-radius: 8px; margin: 0; }
.return-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
@media (max-width: 767px) { section { padding: 12px; } .return-heading { align-items: flex-start; flex-direction: column; } }
</style>
