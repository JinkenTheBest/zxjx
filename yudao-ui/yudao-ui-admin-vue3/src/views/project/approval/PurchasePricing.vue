<template>
  <section class="purchase-pricing">
    <PurchaseItems v-model="draft" readonly :pricing="enabled" :disabled="saving || disabled" />
    <div v-if="enabled" class="purchase-pricing__actions">
      <p class="purchase-pricing__hint"><template v-if="hasManualMaterial">请确认物料名称、规格型号和单位。</template>填写全部正单价（最多八位小数），整单按原精度汇总后四舍五入至两位。保存采购定价后即可办理审批。</p>
      <el-alert v-if="error" class="purchase-pricing__feedback" type="error" show-icon :closable="false" title="采购定价未保存或刷新未完成" :description="error" />
      <div v-else-if="success && !blocked" role="status" aria-live="polite">
        <el-alert class="purchase-pricing__feedback" type="success" show-icon :closable="false" title="采购定价已保存" description="采购明细与金额已更新，可以继续办理下方审批。" />
      </div>
      <div class="purchase-pricing__buttons">
        <el-button :loading="saving" :disabled="saving || disabled" type="primary" @click="save">保存采购定价</el-button>
      </div>
    </div>
  </section>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import PurchaseItems from '../planApproval/PurchaseItems.vue'
import { ProjectPlanApprovalApi, type ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import { manualMaterialValues, validatePurchasePricing } from '../planApproval/purchaseItems'
import { ProjectApprovalApi, type ProjectApprovalTaskDetailVO } from '@/api/project/approval'
const props = defineProps<{ items: ProjectPlanPurchaseItem[]; taskId: string; processInstanceId: string; enabled: boolean; disabled?: boolean }>()
const emit = defineEmits<{ refreshed: [detail: ProjectApprovalTaskDetailVO] }>()
const draft = ref<ProjectPlanPurchaseItem[]>([])
const saved = ref('')
const saving = ref(false)
const error = ref('')
const success = ref(false)
let generation = 0
const hasManualMaterial = computed(() => draft.value.some(item => item.manualMaterial === true))
const pricingRows = (items: ProjectPlanPurchaseItem[]) => items.map(item => ({
  id: String(item.id), unitPrice: String(item.unitPrice),
  ...(item.manualMaterial === true ? manualMaterialValues(item) : {})
}))
const pricingSignature = (items: ProjectPlanPurchaseItem[]) => JSON.stringify(pricingRows(items))
const blocked = computed(() => props.enabled && (saving.value || !!error.value || pricingSignature(draft.value) !== saved.value || !!validatePurchasePricing(draft.value)))
watch(() => [props.taskId, props.processInstanceId, props.items, props.enabled] as const, (current, previous) => {
  generation += 1
  draft.value = props.items.map(item => ({ ...item }))
  saved.value = pricingSignature(draft.value)
  saving.value = false
  error.value = ''
  if (!previous || current[0] !== previous[0] || current[1] !== previous[1]) success.value = false
}, { immediate: true })
onBeforeUnmount(() => { generation += 1 })
const save = async () => {
  if (!props.enabled || !props.taskId || props.disabled || saving.value) return
  error.value = validatePurchasePricing(draft.value)
  success.value = false
  if (error.value) return
  const current = generation
  const taskId = props.taskId
  const processInstanceId = props.processInstanceId
  saving.value = true
  let persisted = false
  try {
    const result = await ProjectPlanApprovalApi.savePurchasePricing({ taskId, items: pricingRows(draft.value) })
    if (current !== generation) return
    if (result !== true) throw new Error('定价命令未返回成功')
    persisted = true
    const detail = await ProjectApprovalApi.getDetail(processInstanceId, taskId)
    if (current !== generation) return
    if (!detail.purchaseItems?.length) throw new Error('采购明细刷新结果缺失')
    draft.value = detail.purchaseItems.map(item => ({ ...item }))
    saved.value = pricingSignature(draft.value)
    success.value = true
    emit('refreshed', detail)
  } catch (cause) {
    console.error('采购定价保存或详情刷新失败', cause)
    if (current === generation) error.value = persisted
      ? '采购定价已保存，但详情刷新失败；输入已保留，请重新保存以刷新后再审批。'
      : '采购定价保存失败，输入已保留，请根据错误提示处理后重试。'
  } finally {
    if (current === generation) saving.value = false
  }
}
defineExpose({ blocked })
</script>
<style scoped>
.purchase-pricing__actions { display: grid; gap: 16px; margin: 20px 0 24px; }
.purchase-pricing__hint { margin: 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.purchase-pricing__feedback { padding: 16px 20px; border: 1px solid; border-radius: 10px; }
.purchase-pricing__feedback.el-alert--success { color: #176b50; background: #edf8f2; border-color: #c4e6d3; }
.purchase-pricing__feedback.el-alert--error { color: #a52d35; background: #fff2f2; border-color: #f3ced1; }
.purchase-pricing__feedback :deep(.el-alert__title) { font-size: 15px; font-weight: 600; line-height: 1.6; }
.purchase-pricing__feedback :deep(.el-alert__description) { margin: 4px 0 0; color: inherit; font-size: 13px; line-height: 1.6; }
.purchase-pricing__buttons { display: flex; align-items: center; }
</style>
