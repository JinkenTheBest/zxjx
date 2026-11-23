<template>
  <Dialog v-model="visible" :title="title" :width="mode === 'confirm' ? 'min(1000px, calc(100vw - 32px))' : 'min(680px, calc(100vw - 32px))'" :before-close="beforeClose" :close-on-press-escape="!busy">
    <div class="monthly-expense-intro">
      <span class="monthly-expense-eyebrow">月度费用登记</span>
      <h3>{{ mode === 'confirm' ? '核对本笔费用' : mode === 'update' ? '修改本笔费用金额' : '填写月份、类型与金额' }}</h3>
      <p>{{ mode === 'confirm' ? '确认后计入该月同类型费用总额并分摊，无需审批。' : mode === 'update' ? '已确认费用修改后自动重算当月分摊，原结果保留在历史中。' : '同月同类型可录入多笔，保存后由有权限人员确认。' }}</p>
    </div>
    <p v-if="error" class="monthly-expense-form-error" role="alert">{{ error }}</p>
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" class="mb-16px" />
    <el-form v-loading="loading" data-test="monthly-expense-form" :model="form" :disabled="busy" label-width="100px">
      <div class="monthly-expense-form-grid">
        <el-form-item label="费用月份" required>
          <el-date-picker v-if="mode === 'create'" v-model="form.expenseMonth" type="month" value-format="YYYY-MM" format="YYYY年MM月" placeholder="请选择费用月份" class="!w-full" />
          <span v-else>{{ form.expenseMonth || '—' }}</span>
        </el-form-item>
        <el-form-item label="费用类型" required>
          <el-select v-if="mode === 'create'" v-model="form.expenseType" placeholder="请选择费用类型" class="!w-full"><el-option label="制造费用" value="manufacturing" /><el-option label="五险一金" value="social_insurance" /></el-select>
          <span v-else>{{ form.expenseType ? monthlyExpenseTypeLabel(form.expenseType) : '—' }}</span>
        </el-form-item>
      </div>
      <TaxMoneyFields v-if="mode !== 'confirm'" v-model:tax-rate="form.taxRate" :amount="form.totalAmount" :locked="isTaxRateLocked(target?.taxRate)" :disabled="busy">
        <el-form-item label="本笔含税金额" label-position="top" required>
          <el-input v-model="form.totalAmount" inputmode="decimal" placeholder="请输入本笔费用金额"><template #append>元</template></el-input>
        </el-form-item>
      </TaxMoneyFields>
      <el-form-item v-else label="本笔金额">
        <strong class="monthly-expense-amount">{{ formatTaxMoney(target && monthlyExpenseEffectiveAmount(target)) }} 元</strong>
      </el-form-item>
      <p v-if="target" class="monthly-expense-note">当前状态：{{ monthlyExpenseStatusLabel(target.status) }}。当月同类型已确认总额：{{ formatTaxMoney(target.monthlyTotalAmount, 2, true) }} 元。</p>
    </el-form>
    <MonthlyExpensePreview v-if="mode === 'confirm' && preview && !loading" :preview="preview" />
    <template #footer>
      <el-button v-if="error && mode !== 'create'" data-test="monthly-expense-restart" :disabled="busy" @click="restart">{{ mode === 'update' ? '放弃本次修改，按最新金额重新填写' : '按最新金额重新核对' }}</el-button>
      <el-button data-test="monthly-expense-cancel" :disabled="busy" @click="close">取消</el-button>
      <el-button data-test="monthly-expense-save" type="primary" :loading="saving" :disabled="loading || (mode !== 'create' && !target) || (mode === 'confirm' && !preview)" @click="save">{{ mode === 'confirm' ? '确认费用' : mode === 'update' ? '保存修改' : '保存费用' }}</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount } from 'vue'
import { monthlyExpenseEffectiveAmount, monthlyExpenseTypeLabel, monthlyExpenseStatusLabel, type MonthlyExpenseAction } from '@/api/project/monthlyExpense'
import { checkPermi } from '@/utils/permission'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, isTaxRateLocked } from '@/views/project/shared/taxMoney'
import MonthlyExpensePreview from './MonthlyExpensePreview.vue'
import { useMonthlyExpenseForm } from './useMonthlyExpenseForm'

const emit = defineEmits(['success'])
const message = useMessage()
const { preview, visible, loading, saving, busy, error, notice, mode, target, form, open, close, restart, save, dispose } = useMonthlyExpenseForm(
  action => checkPermi([`project:monthly-expense:${action}`]),
  action => { message.success(({ create: '月度费用录入成功，待确认', update: '月度费用修改成功', confirm: '月度费用确认成功' })[action]); emit('success') }
)
const title = computed(() => ({ create: '新增月度费用', update: '修改月度费用', confirm: '确认月度费用' })[mode.value])
const beforeClose = (done: () => void) => { if (!busy.value) { close(); done() } }
defineExpose({ open: (action: MonthlyExpenseAction, id?: string | number) => open(action, id) })
onBeforeUnmount(dispose)
</script>
<style scoped lang="scss">@use './monthlyExpense.scss';</style>
