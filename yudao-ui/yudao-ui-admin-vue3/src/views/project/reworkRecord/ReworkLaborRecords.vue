<template>
  <section class="rework-labor" aria-label="月度实际返工工费">
    <header class="rework-labor__heading"><div><h3>返工工费</h3><p>按实际金额逐笔登记，费用日期确定归属月份；保存后计入实际成本。</p></div><el-button v-if="canAdd && !createOpen" type="primary" :disabled="creating || revising" @click="openCreate">登记返工工费</el-button></header>
    <p v-if="notice" class="rework-labor__notice" role="status">{{ notice }}</p>
    <p v-if="readOnly" class="rework-labor__hint" role="status">已作废返工，仅可查看详情和工费明细。</p>
    <div v-if="error" class="rework-labor__error" role="alert">{{ error }} <el-button link type="primary" :disabled="loading" @click="load">重试</el-button></div>
    <p v-else-if="loading" class="rework-labor__hint">正在读取月度实际工费…</p>
    <el-table v-else :data="rows" size="small" empty-text="暂无月度实际工费记录">
      <el-table-column label="费用年月" prop="laborMonth" width="100" />
      <el-table-column label="工费日期" prop="feeDate" width="115" />
      <el-table-column label="实际金额（元）" min-width="235" align="right">
        <template #default="{ row }">
          <strong class="rework-labor__amount">{{ formatTaxMoney(row.costAmount) }}</strong>
          <dl class="rework-labor__tax-values">
            <dt>含税原工费</dt><dd>{{ formatTaxMoney(row.originalCostAmount ?? row.costAmount) }}</dd>
            <dt>税率</dt><dd>{{ formatTaxMoney(row.taxRate ?? 0) }}%</dd>
            <dt>税后工费</dt><dd>{{ formatTaxMoney(row.netCostAmount) }}</dd>
          </dl>
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="120" show-overflow-tooltip><template #default="{ row }">{{ row.remark || '—' }}</template></el-table-column>
      <el-table-column label="记录人" min-width="100" show-overflow-tooltip><template #default="{ row }">{{ row.creatorName || '名称不可用' }}</template></el-table-column>
      <el-table-column label="记录时间" min-width="165" show-overflow-tooltip><template #default="{ row }">{{ formatDisplayDateTime(row.createTime) }}</template></el-table-column>
      <el-table-column v-if="canRevise" label="操作" width="80" fixed="right"><template #default="{ row }"><el-button link type="primary" :disabled="creating || revising" :aria-label="`更正${row.laborMonth}工费`" @click="openRevise(row)">更正</el-button></template></el-table-column>
    </el-table>
    <el-pagination v-if="!error && total > 10" v-model:current-page="page" :page-size="10" :total="total" layout="total, prev, pager, next" small :disabled="loading || creating || revising" @current-change="load" />
    <el-config-provider :locale="zhCn">
      <el-form v-if="createOpen && !readOnly" class="rework-labor__form" label-position="top" :disabled="creating" @submit.prevent="create">
        <h4>上报月度实际工费</h4>
        <TaxMoneyFields class="rework-labor__tax" v-model:tax-rate="createForm.taxRate" :amount="createForm.costAmount" :disabled="creating" net-label="税后工费（元）">
          <el-form-item label="含税工费（元）" required>
            <el-input v-model="createForm.costAmount" inputmode="decimal" maxlength="19" placeholder="非负金额，最多2位小数" />
          </el-form-item>
        </TaxMoneyFields>
        <el-form-item class="rework-labor__date" label="工费日期" required><el-date-picker v-model="createForm.feeDate" type="date" value-format="YYYY-MM-DD" format="YYYY年MM月DD日" placeholder="请选择工费日期" :clearable="false" :disabled-date="pastDate" /></el-form-item>
        <el-form-item label="工费备注"><el-input v-model="createForm.remark" type="textarea" :rows="2" maxlength="500" show-word-limit /></el-form-item>
        <p v-if="createError" class="rework-labor__error" role="alert">{{ createError }}</p>
        <div class="rework-labor__actions"><el-button :disabled="creating" @click="closeCreate">取消</el-button><el-button type="primary" :loading="creating" :disabled="!canAdd || revising" @click="create">保存工费</el-button></div>
      </el-form>
      <el-form v-if="revisionTarget && !readOnly" class="rework-labor__form" label-position="top" :disabled="revising" @submit.prevent="revise">
        <h4>更正 {{ revisionTarget.laborMonth }} 实际工费</h4>
        <p class="rework-labor__hint">当前有效工费 {{ formatTaxMoney(revisionTarget.costAmount) }} 元 · 工费日期 {{ revisionTarget.feeDate }}</p>
        <TaxMoneyFields
          class="rework-labor__tax"
          v-model:tax-rate="reviseForm.taxRate"
          :amount="reviseForm.costAmount"
          :locked="isTaxRateLocked(revisionTarget.taxRate)"
          :disabled="revising"
          net-label="税后工费（元）"
        >
          <el-form-item label="更正后含税工费（元）" required>
            <el-input v-model="reviseForm.costAmount" inputmode="decimal" maxlength="19" />
          </el-form-item>
        </TaxMoneyFields>
        <el-form-item class="rework-labor__date" label="更正后日期" required><el-date-picker v-model="reviseForm.feeDate" type="date" value-format="YYYY-MM-DD" format="YYYY年MM月DD日" placeholder="请选择工费日期" :clearable="false" :disabled-date="pastDate" /></el-form-item>
        <el-form-item label="更正原因" required><el-input v-model="reviseForm.reason" type="textarea" :rows="2" maxlength="500" show-word-limit /></el-form-item>
        <p v-if="reviseError" class="rework-labor__error" role="alert">{{ reviseError }}</p>
        <div class="rework-labor__actions"><el-button :disabled="revising || creating || loading" @click="restartRevise">放弃本次更正，按最新值重新填写</el-button><el-button :disabled="revising" @click="closeRevise">取消更正</el-button><el-button type="primary" :loading="revising" :disabled="!canRevise || creating || loading" @click="revise">保存更正</el-button></div>
      </el-form>
    </el-config-provider>
  </section>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import type { ProjectReworkRecordVO } from '@/api/project/quality/reworkRecord'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, isTaxRateLocked } from '@/views/project/shared/taxMoney'
import { today } from './useReworkCostForm'
import { useReworkLabor } from './useReworkLabor'
const props = defineProps<{ record: ProjectReworkRecordVO }>()
const emit = defineEmits<{ saved: [] }>()
const { rows, page, total, loading, error, notice, readOnly, canAdd, canRevise, load,
  createOpen, createForm, createError, creating, openCreate, closeCreate, create,
  revisionTarget, reviseForm, reviseError, revising, openRevise, closeRevise, restartRevise, revise } = useReworkLabor(
  () => props.record, () => checkPermi(['project:rework-record:update']), () => emit('saved')
)
const pastDate = (date: Date) => date.getTime() < new Date(`${today()}T00:00:00`).getTime()
const completionBlocker = () => {
  if (loading.value || creating.value || revising.value) return '请等待工费读取或保存完成'
  if (error.value) return '工费明细读取失败，请重试后核对'
  if (createOpen.value || revisionTarget.value) return '请先保存或取消正在编辑的工费'
  return ''
}
const saving = computed(() => creating.value || revising.value)
defineExpose({ completionBlocker, saving })
</script>
<style scoped>
.rework-labor { min-width: 0; padding-top: 16px; border-top: 1px solid var(--ui-border); }
.rework-labor__heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 12px; }
.rework-labor h3, .rework-labor h4 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.rework-labor__heading p, .rework-labor__hint { margin: 6px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.rework-labor__notice { color: var(--el-color-success); font-size: 13px; }
.rework-labor__error { color: var(--ui-danger); font-size: 13px; }
.rework-labor__form { margin-top: 16px; padding-top: 16px; border-top: 1px solid var(--ui-border); }
.rework-labor__form .rework-labor__hint { overflow-wrap: anywhere; }
.rework-labor__tax { margin-top: 14px; }
.rework-labor__tax-values { display: grid; grid-template-columns: max-content minmax(0, 1fr); column-gap: 8px; margin: 4px 0 0; }
.rework-labor__tax-values dt { color: var(--ui-text-secondary); text-align: left; }
.rework-labor__tax-values dd { margin: 0; }
.rework-labor__amount, .rework-labor__tax-values dd { overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.rework-labor__date :deep(.el-date-editor.el-input) { width: min(100%, 320px); }
.rework-labor__actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; }
.rework-labor .el-pagination { margin-top: 12px; }
</style>
