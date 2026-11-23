<template>
  <section class="repair-labor" :class="{ 'repair-labor--standalone': standalone }" aria-label="维修普通工费">
    <header>
      <div class="repair-labor__heading">
        <span v-if="standalone" class="repair-labor__eyebrow">工费台账</span>
        <h3>{{ standalone ? '维修工费记录' : '维修普通工费' }}</h3>
        <p v-if="standalone" class="repair-labor__context" :title="projectName">{{ projectName }}</p>
      </div>
      <el-button v-if="canAdd" type="primary" :size="standalone ? 'default' : 'small'" :disabled="saving" @click="open"><Icon v-if="standalone" icon="ep:plus" class="mr-5px" />新增工费</el-button>
    </header>
    <div v-if="error" class="repair-labor__error" role="alert">{{ error }}<el-button link type="primary" @click="load">重试</el-button></div>
    <p v-else-if="loading" class="repair-labor__hint">正在读取工费记录…</p>
    <template v-else-if="summary">
      <div class="repair-labor__total"><span>普通工费累计</span><strong>{{ formatTaxMoney(summary.totalAmount, 2, true) }}</strong><span>元</span></div>
      <p v-if="summary.locked" class="repair-labor__hint" role="status">{{ summary.lockReason }}</p>
      <p v-else class="repair-labor__hint">费用日期用于归属月份；普通工费与返工费用分别记录。</p>
      <p v-if="summary.locked" class="repair-labor__hint">返工工费仍在返工记录中按权限单独登记。</p>
      <el-table :data="rows" :size="standalone ? 'default' : 'small'" empty-text="暂无普通工费记录">
        <el-table-column label="费用日期" min-width="115"><template #default="{ row }">{{ formatDisplayDate(row.feeDate) }}</template></el-table-column>
        <el-table-column label="部门" min-width="120" show-overflow-tooltip><template #default="{ row }">{{ row.ownerDeptName || (row.ownerDeptId ? '名称不可用' : '历史未记录') }}</template></el-table-column>
        <el-table-column label="负责人" min-width="100" show-overflow-tooltip><template #default="{ row }">{{ row.ownerUserName || (row.ownerUserId ? '名称不可用' : '历史未记录') }}</template></el-table-column>
        <el-table-column label="有效工费（元）" min-width="235" align="right">
          <template #default="{ row }">
            <strong class="repair-labor__amount">{{ formatTaxMoney(row.netAmount ?? row.amount) }}</strong>
            <dl class="repair-labor__tax-values">
              <dt>含税原工费</dt><dd>{{ formatTaxMoney(row.amount) }}</dd>
              <dt>税率</dt><dd>{{ row.taxRate == null ? '—' : `${taxRateText(row.taxRate)}%` }}</dd>
              <dt>税后工费</dt><dd>{{ formatTaxMoney(row.netAmount) }}</dd>
            </dl>
          </template>
        </el-table-column>
        <el-table-column label="记录人" min-width="100" show-overflow-tooltip><template #default="{ row }">{{ row.operatorName || '名称不可用' }}</template></el-table-column>
        <el-table-column label="记录时间" min-width="165" show-overflow-tooltip><template #default="{ row }">{{ formatDisplayDateTime(row.createTime) }}</template></el-table-column>
      </el-table>
      <el-pagination v-if="total > 10" v-model:current-page="page" :page-size="10" :total="total" layout="total, prev, pager, next" small @current-change="load" />
    </template>
    <p v-if="notice" class="repair-labor__hint" role="status">{{ notice }}</p>
    <Dialog v-model="formOpen" title="新增维修普通工费" width="min(660px, calc(100vw - 32px))" :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving">
      <p class="repair-labor__project" :title="projectName">{{ projectName }}</p>
      <el-form label-position="top" @submit.prevent="save">
        <el-form-item label="部门" required><el-select v-model="ownerDeptId" filterable placeholder="请选择部门" :loading="ownersLoading" :disabled="saving || ownersLoading" class="w-full"><el-option v-for="item in deptOptions" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="负责人" required><el-select v-model="ownerUserId" filterable placeholder="请选择负责人" :disabled="saving || ownersLoading || !ownerDeptId" no-data-text="该部门暂无可选负责人" class="w-full"><el-option v-for="item in userOptions" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <TaxMoneyFields v-model:tax-rate="taxRate" :amount="amount" :disabled="saving" net-label="税后工费（元）">
          <el-form-item label="含税工费（元）" required><el-input v-model="amount" inputmode="decimal" maxlength="19" placeholder="填写本次普通工费" :disabled="saving" /></el-form-item>
        </TaxMoneyFields>
        <el-form-item label="费用日期" required><el-date-picker v-model="feeDate" type="date" value-format="YYYY-MM-DD" :clearable="false" :disabled="saving" :disabled-date="date => date.getTime() < new Date(`${today()}T00:00:00`).getTime()" /></el-form-item>
        <p v-if="formError" class="repair-labor__error" role="alert">{{ formError }}</p>
      </el-form>
      <template #footer><el-button :disabled="saving" @click="formOpen = false">取消</el-button><el-button type="primary" :loading="saving" :disabled="!canAdd || saving || ownersLoading" @click="save">保存工费</el-button></template>
    </Dialog>
  </section>
</template>

<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, taxRateText } from '@/views/project/shared/taxMoney'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { useRepairLabor } from './useRepairLabor'
const props = withDefaults(defineProps<{ projectId: string; projectCode: string; projectName: string; allowCreate?: boolean; standalone?: boolean }>(), { allowCreate: true, standalone: false })
const emit = defineEmits<{ saved: [] }>()
const { rows, summary, page, total, loading, error, formOpen, amount, taxRate, feeDate, formError, saving, notice, canAdd, today, open, save, load, ownerDeptId, ownerUserId, deptOptions, userOptions, ownersLoading } = useRepairLabor(() => props.projectId, () => props.allowCreate && checkPermi(['project:repair-labor:create']), () => emit('saved'))
</script>

<style scoped>
.repair-labor { min-width: 0; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.repair-labor header { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.repair-labor h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.repair-labor__total { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px; color: var(--ui-text-secondary); font-size: 12px; }
.repair-labor__total strong { color: var(--ui-navy-900); font-size: 20px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.repair-labor__hint { margin: 8px 0; color: var(--ui-text-secondary); font-size: 12px; }
.repair-labor__error { color: var(--ui-danger); font-size: 13px; }
.repair-labor__project { overflow: hidden; color: var(--ui-text-secondary); text-overflow: ellipsis; white-space: nowrap; }
.repair-labor :deep(.el-table .cell) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.repair-labor__tax-values { display: grid; grid-template-columns: max-content minmax(0, 1fr); column-gap: 8px; margin: 4px 0 0; }
.repair-labor__tax-values dt { color: var(--ui-text-secondary); text-align: left; }
.repair-labor__tax-values dd { margin: 0; }
.repair-labor__amount, .repair-labor__tax-values dd { overflow-wrap: anywhere; white-space: normal; font-variant-numeric: tabular-nums; }
.repair-labor--standalone { padding: 0; overflow: hidden; box-shadow: var(--ui-shadow-card); }
.repair-labor--standalone > header { min-height: 82px; margin: 0; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.repair-labor__heading { min-width: 0; }
.repair-labor__eyebrow { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.repair-labor--standalone h3 { margin-top: 4px; font-size: 17px; }
.repair-labor__context { overflow: hidden; margin: 8px 0 0; color: var(--ui-navy-900); font-size: 13px; text-overflow: ellipsis; white-space: nowrap; }
.repair-labor--standalone > header > .el-button { flex-shrink: 0; }
.repair-labor--standalone > .repair-labor__total { margin: 18px 22px 10px; }
.repair-labor--standalone .repair-labor__total strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; line-height: 1; }
.repair-labor--standalone > .repair-labor__hint, .repair-labor--standalone > .repair-labor__error { margin: 10px 22px 16px; }
.repair-labor--standalone :deep(.el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.repair-labor--standalone :deep(.el-table__row td.el-table__cell) { height: 48px; color: var(--ui-text); font-size: 13px; }
.repair-labor--standalone :deep(.el-table .cell) { padding-inline: 22px; }
.repair-labor--standalone :deep(.el-table__empty-block) { min-height: 150px; }
.repair-labor--standalone > .el-pagination { padding: 16px 22px; }
@media (max-width: 767px) { .repair-labor--standalone > header { align-items: flex-start; flex-wrap: wrap; } }
</style>
