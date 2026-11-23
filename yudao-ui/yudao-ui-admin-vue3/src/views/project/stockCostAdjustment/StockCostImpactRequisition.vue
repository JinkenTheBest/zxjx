<template>
  <article class="impact-requisition">
    <header class="impact-requisition__heading">
      <div><strong>{{ impact.requisitionNo }}</strong><p>{{ impact.ownerType === 'company' ? '公司' : impact.projectName || '项目名称未记录' }} · {{ formatDisplayDate(impact.occurDate, '日期未记录') }}</p></div>
      <span>全部领用批次{{ impact.batchDetailsError ? '读取失败' : ' · ' + impact.batches.length + ' 批' }}</span>
    </header>
    <el-alert v-if="impact.batchDetailsError" :title="impact.batchDetailsError" type="error" :closable="false" show-icon />
    <el-table v-else :data="impact.batches" row-key="batchId" :row-class-name="batchRowClass">
      <el-table-column label="领用批次 / 物料" min-width="230"><template #default="{ row, $index }">
        <div class="batch-title"><strong>批次 {{ $index + 1 }} · {{ row.materialName || '物料名称未记录' }}</strong><span class="batch-state">{{ row.adjusted ? '本次调价' : '未调整' }}</span></div>
        <small>{{ row.sourceDocumentNo || '来源单号未记录' }} · {{ row.warehouseName || '仓库未记录' }}</small>
      </template></el-table-column>
      <el-table-column label="领用数量" min-width="90" align="right"><template #default="{ row }">{{ formatCostQuantity(row.consumedQty) }} {{ row.unit }}</template></el-table-column>
      <el-table-column label="调整前单价 / 元" min-width="140" align="right"><template #default="{ row }"><span :class="{ 'price-before': row.adjusted }">{{ formatCostPrice(row.beforeUnitPrice) }}</span></template></el-table-column>
      <el-table-column label="调整后单价 / 元" min-width="140" align="right"><template #default="{ row }"><span :class="{ 'price-after': row.adjusted }">{{ formatCostPrice(row.afterUnitPrice) }}</span></template></el-table-column>
      <el-table-column label="本批原金额 / 元" min-width="120" align="right"><template #default="{ row }"><span :class="{ 'price-before': row.adjusted }" :title="row.beforeCalculationAmount">{{ formatTaxMoney(row.beforeAmount) }}</span></template></el-table-column>
      <el-table-column :label="estimated ? '本批预计金额 / 元' : '本批新金额 / 元'" min-width="125" align="right"><template #default="{ row }"><span :class="{ 'price-after': row.adjusted }" :title="row.afterCalculationAmount">{{ formatTaxMoney(row.afterAmount) }}</span></template></el-table-column>
      <el-table-column label="本批差额 / 元" min-width="110" align="right"><template #default="{ row }"><strong v-if="row.adjusted" class="price-after">{{ formatTaxMoney(row.differenceAmount) }}</strong><span v-else>无变动</span></template></el-table-column>
    </el-table>
    <footer class="impact-requisition__total">
      <strong>领料单合计</strong>
      <span>调整前 <b class="price-before">{{ formatCostAmount(impact.beforeAmount) }}</b> 元</span>
      <span>{{ estimated ? '预计调整后' : '调整后' }} <b class="price-after">{{ formatCostAmount(impact.afterAmount) }}</b> 元</span>
      <span>整单差额 <b>{{ formatCostAmount(impact.differenceAmount) }}</b> 元</span>
    </footer>
    <p class="impact-requisition__note">每批金额按本批领用数量与有效单价计算，整单金额汇总后显示两位小数。</p>
    <p v-if="!estimated" class="impact-requisition__note">入账：{{ impact.operatorName || '人员未记录' }} · {{ formatDisplayDateTime(impact.operateTime, '时间未记录') }}</p>
  </article>
</template>

<script setup lang="ts">
import type { StockCostAdjustmentImpact, StockCostImpactBatch } from '@/api/project/stockCostAdjustment'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import { formatCostQuantity, formatCostPrice, formatCostAmount } from './stockCostAdjustmentDisplay'
type Impact = Omit<StockCostAdjustmentImpact, 'id' | 'operatorUserId' | 'operatorName' | 'operateTime'> & Partial<Pick<StockCostAdjustmentImpact, 'operatorName' | 'operateTime'>>
defineProps<{ impact: Impact; estimated: boolean }>()
const batchRowClass = ({ row }: { row: StockCostImpactBatch }) => row.adjusted ? 'batch-adjusted' : 'batch-unchanged'
</script>

<style scoped lang="scss">
.impact-requisition { margin-top: 20px; border: 1px solid #dce5f0; border-radius: 12px; overflow: hidden; }
.impact-requisition__heading { padding: 18px 20px; display: flex; align-items: center; justify-content: space-between; gap: 12px; color: #17345a; background: #f7f9fc; }
.impact-requisition__heading strong { font-size: 17px; }
.impact-requisition__heading p, .impact-requisition__heading > span { margin: 6px 0 0; font-size: 13px; color: #637691; }
.batch-title { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
.batch-state { font-size: 12px; border: 1px solid currentColor; border-radius: 4px; padding: 0 5px; white-space: nowrap; }
.impact-requisition small { display: block; margin-top: 5px; line-height: 1.5; }
.impact-requisition :deep(.batch-adjusted) { --el-table-tr-bg-color: #eef5ff; --el-table-row-hover-bg-color: #e8f1ff; color: #17345a; }
.impact-requisition :deep(.batch-adjusted td:first-child) { border-left: 3px solid #2878e8; }
.impact-requisition :deep(.batch-adjusted .batch-state) { color: #2165c4; background: #e3efff; }
.impact-requisition :deep(.batch-unchanged) { --el-table-tr-bg-color: #f8f9fb; --el-table-row-hover-bg-color: #f2f4f7; color: #707b8a; }
.impact-requisition__total { display: flex; justify-content: flex-end; align-items: center; flex-wrap: wrap; gap: 16px 24px; padding: 18px 20px 10px; color: #17345a; }
.impact-requisition__total > strong { margin-right: auto; }
.impact-requisition__note { color: #637691; font-size: 12px; line-height: 1.6; margin: 8px 20px 14px; }
.price-before { color: #2878e8; font-weight: 600; }
.price-after { color: #dc3939; font-weight: 600; }
</style>
