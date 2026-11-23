<template>
  <section class="monthly-preview">
    <h3>确认后分摊预览 <el-tag type="warning">尚未生效</el-tag></h3>
    <p>当月同类型已确认 {{ formatTaxMoney(preview.confirmedAmount, 2, true) }} 元 · 本笔 {{ formatTaxMoney(preview.recordAmount) }} 元 · 预计总额 <strong>{{ formatTaxMoney(preview.totalAmount, 2, true) }} 元</strong></p>
    <p>当月工费总基数 {{ formatTaxMoney(preview.totalBasis, 2, true) }} 元，项目预计分摊 {{ formatTaxMoney(preview.projectAmount, 2, true) }} 元，公司成本预计转入 {{ formatTaxMoney(preview.companyAmount, 2, true) }} 元。</p>
    <el-table v-if="preview.allocations.length" :data="preview.allocations" row-key="projectId">
      <el-table-column label="项目名称" prop="projectName" min-width="160" show-overflow-tooltip />
      <el-table-column label="工费基数（元）" min-width="130" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.basis) }}</template></el-table-column>
      <el-table-column label="分摊比例" min-width="100" align="right"><template #default="{ row }">{{ formatDecimalDisplay(row.ratio, '—', 2) }}%</template></el-table-column>
      <el-table-column label="尾差调整（元）" min-width="130" align="right" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.tailAdjustment) }}</template></el-table-column>
      <el-table-column label="预计分摊（元）" min-width="140" align="right" show-overflow-tooltip><template #default="{ row }"><strong>{{ formatTaxMoney(row.amount) }}</strong></template></el-table-column>
    </el-table>
    <el-alert v-else title="当月没有有效工费基数，确认后费用将归入公司成本。" type="warning" :closable="false" show-icon />
    <p class="preview-note">此处为本笔确认后的月度合计分摊，不含其他待确认费用。请先核对项目及金额；正式确认时按最新费用和工费基数重新核算。</p>
  </section>
</template>
<script setup lang="ts">
import type { MonthlyExpensePreview } from '@/api/project/monthlyExpense'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
defineProps<{ preview: MonthlyExpensePreview }>()
</script>
<style scoped>
.monthly-preview { padding: 20px; margin: 20px 0; border: 1px solid var(--ui-border); border-radius: 12px; background: var(--ui-surface); }
h3 { display: flex; align-items: center; gap: 12px; margin: 0 0 14px; color: var(--ui-navy-900); }
p { margin: 12px 0; line-height: 1.7; color: var(--ui-text-secondary); overflow-wrap: anywhere; }
strong { color: var(--ui-navy-900); }.preview-note { font-size: 12px; }
</style>
