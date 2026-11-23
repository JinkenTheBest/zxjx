<template>
  <Dialog v-model="visible" title="新增运费" width="min(860px, calc(100vw - 32px))" :before-close="beforeClose" :close-on-press-escape="!saving && !uploading">
    <div class="freight-intro"><span class="freight-eyebrow">运费登记</span><h3>填写凭据与项目分配</h3><p>提交后直接计入各项目成本，无需审批，已提交记录不可修改。</p></div>
    <p v-if="error" class="freight-form-error" role="alert">{{ error }}</p>
    <el-form :model="form" :disabled="saving" label-width="96px" class="freight-form">
      <div class="freight-form-grid">
        <el-form-item label="发生日期" required><el-date-picker v-model="form.occurDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择发生日期" class="!w-full" /></el-form-item>
        <el-form-item label="运费方向" required><el-radio-group v-model="form.direction"><el-radio value="INBOUND">回厂</el-radio><el-radio value="OUTBOUND">出厂</el-radio></el-radio-group></el-form-item>
      </div>
      <el-form-item label="凭据附件">
        <div>
          <UploadFile v-if="visible" ref="attachmentUpload" v-model="form.attachmentUrls" :directory="`project/freight/${requestId}`" :prevent-duplicate-names="true" :disabled="saving" @uploading="uploading = $event" @upload-error="uploadFailure = $event" />
          <div v-if="uploadFailure" class="freight-upload-failure" role="alert">
            <span>{{ uploadFailure }}，请重新上传或放弃该附件，然后确认已处理。</span>
            <el-button link type="primary" :disabled="uploading || saving" @click="clearUploadFailure">已处理失败附件</el-button>
          </div>
        </div>
      </el-form-item>
      <div class="freight-section-heading"><h3>项目分配</h3><el-button :disabled="saving" plain type="primary" @click="addAllocation"><Icon icon="ep:plus" class="mr-5px" />添加项目</el-button></div>
      <p class="freight-note">可选择已完成项目，运费根据各项目分配金额自动汇总。</p>
      <p class="freight-tax-hint">{{ TAX_LOCK_HINT }}</p>
      <div v-for="(row, index) in form.allocations" :key="row.key" class="freight-allocation-row" role="group" :aria-label="`项目分配第 ${index + 1} 行`">
        <div class="freight-allocation-field">
          <span class="freight-allocation-label">项目</span>
          <ProjectSelect v-model="row.projectId" :disabled="saving" aria-label="项目" class="!w-full" />
        </div>
        <div class="freight-allocation-field">
          <label class="freight-allocation-label" :for="`freight-amount-${row.key}`">含税分配金额（元）</label>
          <el-input :id="`freight-amount-${row.key}`" v-model="row.allocatedAmount" :disabled="saving" inputmode="decimal" placeholder="请输入金额" />
        </div>
        <div class="freight-allocation-field">
          <span class="freight-allocation-label">税率</span>
          <TaxRateInput v-model="row.taxRate" :disabled="saving" />
        </div>
        <div class="freight-allocation-field">
          <span class="freight-allocation-label">税后分配金额（元）</span>
          <TaxNetInput :amount="row.allocatedAmount" :tax-rate="row.taxRate" label="税后分配金额" />
        </div>
        <el-button class="freight-allocation-remove" :disabled="saving || form.allocations.length === 1" type="danger" link @click="form.allocations.splice(index, 1)">移除</el-button>
      </div>
      <div class="freight-allocation-total" aria-live="polite"><span>有效运费总额 <strong>{{ effectiveTotal }}</strong> 元</span></div>
    </el-form>
    <template #footer><el-button :disabled="saving || uploading" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" :disabled="uploading" @click="save">提交运费</el-button></template>
  </Dialog>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { checkPermi } from '@/utils/permission'
import TaxNetInput from '@/views/project/shared/TaxNetInput.vue'
import TaxRateInput from '@/views/project/shared/TaxRateInput.vue'
import { TAX_LOCK_HINT } from '@/views/project/shared/taxMoney'
import { useFreightForm } from './useFreightForm'
const emit = defineEmits(['success'])
const message = useMessage()
const { visible, saving, uploading, uploadFailure, requestId, error, form, effectiveTotal, addAllocation, open, save } = useFreightForm(
  () => checkPermi(['project:freight:create']),
  () => { message.success('运费提交成功'); emit('success') }
)
defineExpose({ open })
const attachmentUpload = ref<{ clearUploadError: () => void }>()
const clearUploadFailure = () => { uploadFailure.value = ''; attachmentUpload.value?.clearUploadError() }
const beforeClose = (done: () => void) => { if (!saving.value && !uploading.value) done() }
</script>
<style scoped lang="scss">
@use './freight.scss';

.freight-form-error { margin: 0 0 16px; color: var(--el-color-danger); overflow-wrap: anywhere; }
.freight-upload-failure { color: var(--el-color-danger); line-height: 1.5; }
.freight-allocation-row {
  display: grid;
  grid-template-columns: minmax(0, 1.3fr) minmax(0, 1fr) minmax(0, .85fr) minmax(0, 1fr) max-content;
  align-items: start;
  gap: 6px 10px;
  padding: 10px 0;
  border-bottom: 1px solid var(--ui-border);
}
.freight-allocation-field, .freight-allocation-remove { min-width: 0; }
.freight-allocation-label {
  display: block;
  margin-bottom: 6px;
  color: var(--el-text-color-regular);
  font-size: 12px;
  line-height: 18px;
}
.freight-tax-hint {
  margin: 8px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}
.freight-allocation-remove { margin-top: 24px; min-height: 32px; }
.freight-allocation-total { flex-wrap: wrap; overflow-wrap: anywhere; }
.freight-allocation-total > span { min-width: 0; }

@media (max-width: 700px) {
  .freight-allocation-row { grid-template-columns: repeat(2, minmax(0, 1fr)); row-gap: 8px; }
  .freight-allocation-remove { justify-self: start; margin-top: 0; }
}
@media (max-width: 420px) {
  .freight-allocation-row { grid-template-columns: minmax(0, 1fr); }
}
</style>
