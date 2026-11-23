<template>
  <Dialog v-model="visible" title="新增公司费用" width="min(720px, calc(100vw - 32px))" :before-close="beforeClose" :close-on-press-escape="!saving">
    <div class="company-cost-intro"><span class="company-cost-eyebrow">手工登记</span><h3>登记公司运营支出</h3><p>提交后直接计入公司成本，无需审批，已提交记录不可修改。</p></div>
    <p v-if="error" class="company-cost-form-error" role="alert">{{ error }}</p>
    <el-form :model="form" :disabled="saving" label-width="90px" @submit.prevent="save">
      <div class="company-cost-form-grid">
        <el-form-item label="费用日期" required><el-date-picker v-model="form.occurDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择费用日期" class="!w-full" /></el-form-item>
        <el-form-item label="费用类型" required><el-input v-model="form.costType" placeholder="请填写费用类型，如水电费、办公用品" /></el-form-item>
      </div>
      <TaxMoneyFields v-model:tax-rate="form.taxRate" :amount="form.amount" :disabled="saving">
        <el-form-item label="含税金额" label-position="top" required>
          <el-input v-model="form.amount" inputmode="decimal" placeholder="请输入金额"><template #append>元</template></el-input>
        </el-form-item>
      </TaxMoneyFields>
      <el-form-item label="用途"><el-input v-model="form.purpose" type="textarea" :autosize="{ minRows: 2, maxRows: 4 }" placeholder="填写费用用途" /></el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :autosize="{ minRows: 2, maxRows: 4 }" placeholder="填写补充说明（选填）" /></el-form-item>
    </el-form>
    <template #footer><el-button :disabled="saving" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">提交费用</el-button></template>
  </Dialog>
</template>
<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { useCompanyCostForm } from './useCompanyCostForm'
const emit = defineEmits(['success'])
const message = useMessage()
const { visible, saving, error, form, open, save, beforeClose } = useCompanyCostForm(
  () => checkPermi(['project:company-cost:create']),
  () => { message.success('公司费用提交成功'); emit('success') }
)
defineExpose({ open })
</script>
<style scoped lang="scss">@use './companyCost.scss';</style>
