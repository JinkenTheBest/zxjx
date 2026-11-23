<template>
  <Dialog :model-value="visible" title="更正返工工费" width="min(560px, calc(100vw - 24px))" :before-close="beforeClose" :close-on-click-modal="!saving" :close-on-press-escape="!saving" @update:model-value="close">
    <p class="cost-note">更新当前有效工费，保留原值与更正记录；不会再次计入原工序工费。</p>
    <el-alert v-if="!writable" title="已作废返工仅可查看，不能更正工费" type="info" :closable="false" />
    <p v-if="error" class="cost-error" role="alert">{{ error }}</p>
    <el-form v-if="writable" label-position="top" :model="form" :disabled="saving">
      <TaxMoneyFields v-model:tax-rate="form.taxRate" :amount="form.costAmount" :locked="taxLocked" :disabled="saving" net-label="税后工费（元）">
        <el-form-item label="含税工费（元）" required>
          <el-input v-model="form.costAmount" inputmode="decimal" placeholder="非负金额，最多2位小数" />
        </el-form-item>
      </TaxMoneyFields>
      <el-form-item label="工费日期" required><el-date-picker v-model="form.feeDate" type="date" value-format="YYYY-MM-DD" :disabled-date="pastDate" /></el-form-item>
      <el-form-item label="更正原因" required><el-input v-model="form.reason" type="textarea" :rows="2" :maxlength="500" show-word-limit /></el-form-item>
    </el-form>
    <template #footer><el-button :disabled="saving" @click="close">{{ writable ? '取消' : '关闭' }}</el-button><el-button v-if="writable" type="primary" :loading="saving" @click="save">保存更正</el-button></template>
  </Dialog>
</template>
<script setup lang="ts">
import { ProjectReworkRecordApi } from '@/api/project/quality/reworkRecord'
import { computed, ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { today, useReworkCostForm } from './useReworkCostForm'
const emit = defineEmits<{ saved: [] }>()
const props = defineProps<{ canWrite?: (id: string) => boolean }>()
const targetId = ref('')
const writable = computed(() => !props.canWrite || props.canWrite(targetId.value))
const message = useMessage()
const { visible, saving, error, form, taxLocked, open: openForm, close, save: saveForm } = useReworkCostForm(
  ProjectReworkRecordApi.reviseCost, () => checkPermi(['project:rework-record:update']) && writable.value,
  () => { message.success('返工工费已更正'); emit('saved') }
)
const open = (row: Parameters<typeof openForm>[0]) => { targetId.value = String(row.id); openForm(row) }
const save = async () => {
  if (!writable.value) { error.value = '返工工费更正失败：已作废返工仅可查看'; return }
  await saveForm()
}
const pastDate = (date: Date) => date.getTime() < new Date(`${today()}T00:00:00`).getTime()
const beforeClose = (done: () => void) => { if (!saving.value) done() }
defineExpose({ open })
</script>
<style scoped>
.cost-note { color: var(--el-text-color-secondary); line-height: 1.6; margin: 0 0 16px; }
.cost-error { color: var(--el-color-danger); line-height: 1.6; overflow-wrap: anywhere; }
</style>
