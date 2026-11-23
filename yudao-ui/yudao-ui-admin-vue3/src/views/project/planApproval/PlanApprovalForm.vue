<template>
  <Dialog
    v-model="dialogVisible"
    :before-close="handleDialogBeforeClose"
    :close-on-press-escape="!submitLoading"
    :title="dialogTitle"
    width="min(1080px, calc(100vw - 32px))"
  >
    <div
      v-if="detailError"
      class="plan-approval-form__error flex items-center gap-12px"
      aria-live="polite"
    >
      <el-alert :closable="false" :title="detailError" show-icon type="error" />
      <el-button plain type="primary" @click="retryLoad">重新加载</el-button>
    </div>
    <el-form
      v-else
      ref="formRef"
      class="plan-approval-form"
      v-loading="detailLoading"
      :model="formData"
      :rules="formRules"
      label-width="100px"
    >
      <div class="plan-approval-form__intro">
        <div>
          <span class="plan-approval-form__eyebrow">PLAN REQUEST</span>
          <strong>{{ dialogTitle }}</strong>
        </div>
        <p>填写{{ purchase ? '采购' : '计划' }}基础信息与审批依据；保存为草稿后，可从列表提交审批。</p>
      </div>

      <div class="plan-approval-form__layout">
        <div class="plan-approval-form__main">
          <section class="plan-approval-form__section" aria-labelledby="plan-approval-form-basic">
            <div class="plan-approval-form__section-header">
              <div>
                <span>01</span>
                <h2 id="plan-approval-form-basic">基础信息</h2>
              </div>
              <small>带 * 字段为必填</small>
            </div>
            <div class="plan-approval-form__grid">
              <el-form-item :label="purchase ? '采购名称' : '计划名称'" prop="planNo">
                <el-input
                  v-model="formData.planNo"
                  :maxlength="64"
                  :placeholder="purchase ? '请输入采购名称' : '请输入计划名称'"
                />
              </el-form-item>
              <el-form-item v-if="!isPurchase" label="项目" prop="projectId">
                <ProjectSelect
                  v-model="formData.projectId"
                  class="!w-100%"
                />
              </el-form-item>
              <el-form-item v-if="!purchase" label="计划类型" prop="planType">
                <el-select
                  v-model="formData.planType"
                  class="!w-100%"
                  filterable
                  :allow-create="formMode === 'update'"
                  default-first-option
                  placeholder="请选择计划类型"
                >
                  <el-option
                    v-for="option in availablePlanTypes"
                    :key="option.value"
                    :label="option.label"
                    :value="option.value"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="供应商" prop="supplier">
                <el-input v-model="formData.supplier" maxlength="200" placeholder="请输入供应商" />
              </el-form-item>
              <el-form-item v-if="!isOutsourcing" label="申请金额" prop="amount">
                <span v-if="isPurchase">待采购定价</span>
                <el-input v-else
                  v-model="formData.amount"
                  inputmode="decimal"
                  maxlength="19"
                  placeholder="请输入申请金额"
                />
              </el-form-item>
              <el-form-item label="预算金额" prop="budget">
                <el-input
                  v-model="formData.budget"
                  inputmode="decimal"
                  maxlength="19"
                  placeholder="请输入预算金额"
                />
              </el-form-item>
            </div>
          </section>

          <section v-if="isPurchase" class="plan-approval-form__section">
            <PurchaseItems v-model="formData.purchaseItems" :new-manual-material="formMode === 'create' || editingManualMaterial" />
          </section>

          <section class="plan-approval-form__section" aria-labelledby="plan-approval-form-context">
            <div class="plan-approval-form__section-header">
              <div>
                <span>02</span>
                <h2 id="plan-approval-form-context">{{ purchase ? '采购依据' : '计划依据' }}</h2>
              </div>
              <small>说明申请内容与业务原因</small>
            </div>
            <div class="plan-approval-form__grid plan-approval-form__grid--single">
              <el-form-item :label="purchase ? '采购内容' : '计划内容'" prop="content">
                <el-input
                  v-model="formData.content"
                  :rows="5"
                  maxlength="2000"
                  :placeholder="purchase ? '请输入采购内容' : '请输入计划内容'"
                  show-word-limit
                  type="textarea"
                />
              </el-form-item>
              <el-form-item label="申请原因" prop="reason">
                <el-input
                  v-model="formData.reason"
                  :rows="4"
                  maxlength="2000"
                  placeholder="请输入申请原因"
                  show-word-limit
                  type="textarea"
                />
              </el-form-item>
            </div>
          </section>

          <section class="plan-approval-form__section" aria-labelledby="plan-approval-form-attachments">
            <div class="plan-approval-form__section-header">
              <div>
                <span>03</span>
                <h2 id="plan-approval-form-attachments">附件与扩展</h2>
              </div>
              <small>附件和自定义字段随审批记录保留</small>
            </div>
            <el-form-item label="附件" prop="attachmentUrls">
              <UploadFile v-model="formData.attachmentUrls" :limit="10" />
            </el-form-item>
            <el-form-item
              :error="customFieldsValid ? '' : '请先修正自定义字段'"
              label="自定义字段"
              prop="customData"
            >
              <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
            </el-form-item>
            <el-form-item label="备注" prop="remark">
              <el-input
                v-model="formData.remark"
                :rows="3"
                maxlength="500"
                placeholder="请输入备注"
                show-word-limit
                type="textarea"
              />
            </el-form-item>
          </section>
        </div>

        <aside class="plan-approval-form__rail" aria-label="计划摘要与流程说明">
          <section>
            <header><Icon icon="ep:wallet" /><h3>金额摘要</h3></header>
            <dl>
              <div v-if="!isOutsourcing"><dt>申请金额</dt><dd>{{ amountSummary }}</dd></div>
              <div><dt>预算金额</dt><dd>{{ budgetSummary }}</dd></div>
            </dl>
            <p>{{ isOutsourcing ? '请核对预算金额。' : '请核对申请金额与预算金额。' }}</p>
          </section>
          <section>
            <header><Icon icon="ep:connection" /><h3>审批路径</h3></header>
            <ol>
              <li class="is-current"><i>1</i><div><strong>保存草稿</strong><span>可继续编辑或删除</span></div></li>
              <li><i>2</i><div><strong>提交审批</strong><span>进入正式审批流程</span></div></li>
              <li><i>3</i><div><strong>审批结果</strong><span>通过、驳回或按规则撤回</span></div></li>
            </ol>
          </section>
          <section class="plan-approval-form__tip">
            <header><Icon icon="ep:info-filled" /><h3>填写提示</h3></header>
            <ul>
              <li>请核对项目信息，确保填写无误。</li>
              <li>{{ isOutsourcing ? '提交前请核对供应商和预算。' : '提交前请核对供应商、金额和预算。' }}</li>
              <li>可按字段添加补充信息。</li>
            </ul>
          </section>
        </aside>
      </div>
    </el-form>
    <template #footer>
      <div class="plan-approval-form__footer">
        <span class="plan-approval-form__footer-hint">
          {{ formMode === 'create' ? '保存后生成草稿' : '保存会更新当前草稿' }}
        </span>
        <div class="plan-approval-form__actions">
          <el-button :disabled="submitLoading" @click="closeDialog">取消</el-button>
          <el-button
            :disabled="submitLoading || detailLoading || Boolean(detailError)"
            :loading="submitLoading"
            type="primary"
            @click="submitForm"
          >
            保存草稿
          </el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import PurchaseItems from './PurchaseItems.vue'
import { manualMaterialValues, validatePurchaseItems } from './purchaseItems'
import type { ProjectPlanPurchaseItem } from '@/api/project/planApproval'
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectPlanApprovalApi,
  type ProjectPlanApprovalSaveReqVO,
  type ProjectPlanApprovalVO
} from '@/api/project/planApproval'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import { createFormSessionGuard, runSessionMutation } from './planApprovalActions.mjs'
import { normalizePlanApprovalType, planApprovalTypeOptions } from './planApprovalTypes'

defineOptions({ name: 'ProjectPlanApprovalForm' })
const props = withDefaults(defineProps<{ purchase?: boolean }>(), { purchase: false })

type FormMode = 'create' | 'update'
interface PlanApprovalFormData {
  purchaseItems: ProjectPlanPurchaseItem[]
  id?: string
  planNo: string
  projectId: string
  planType: string
  supplier: string
  amount: string
  budget: string
  content: string
  reason: string
  attachmentUrls: string[]
  customData: Record<string, unknown>
  remark: string
}

const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formMode = ref<FormMode>('create')
const editingId = ref<string>()
const editingManualMaterial = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const submitLoading = ref(false)
const customFieldsValid = ref(true)
const formRef = ref<FormInstance>()
const formData = reactive<PlanApprovalFormData>({
  purchaseItems: [],
  id: undefined,
  planNo: '',
  projectId: '',
  planType: '',
  supplier: '',
  amount: '',
  budget: '',
  content: '',
  reason: '',
  attachmentUrls: [],
  customData: {},
  remark: ''
})
const availablePlanTypes = computed(() => planApprovalTypeOptions.filter(item =>
  formMode.value === 'create' ? item.value === 'outsourcing' : item.value !== 'purchase'
))
const normalizedType = computed(() => normalizePlanApprovalType(formData.planType))
const isPurchase = computed(() => normalizedType.value === 'purchase')
const isOutsourcing = computed(() => normalizedType.value === 'outsourcing')
const amountSummary = computed(() => isPurchase.value ? '待采购定价' : formatTaxMoney(formData.amount, 2))
const budgetSummary = computed(() => formatTaxMoney(formData.budget, 2))
const formRules = reactive<FormRules>({
  planNo: [{ required: true, whitespace: true, message: props.purchase ? '请输入采购名称' : '请输入计划名称', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  planType: [{ required: true, message: '请输入计划类型', trigger: 'blur' }]
})
const MAX_LONG = '9223372036854775807'
const isPositiveLong = (value: string) => {
  if (!/^[1-9]\d*$/.test(value) || value.length > MAX_LONG.length) return false
  return value.length < MAX_LONG.length || value <= MAX_LONG
}
const runLatestFormDetailRequest = createLatestRequest()
const formSessions = createFormSessionGuard()
const activeFormSessionId = ref(0)

watch(
  dialogVisible,
  (visible) => {
    if (!visible) formSessions.invalidate()
  },
  { flush: 'sync' }
)

const resetForm = () => {
  editingManualMaterial.value = false
  Object.assign(formData, {
    purchaseItems: [],
  id: undefined,
    planNo: '',
    projectId: '',
    planType: '',
    supplier: '',
    amount: '',
    budget: '',
    content: '',
    reason: '',
    attachmentUrls: [],
    customData: {},
    remark: ''
  })
  customFieldsValid.value = true
  detailLoading.value = false
  detailError.value = ''
  submitLoading.value = false
  formRef.value?.resetFields()
}

const loadEditingPlan = async (id: string, sessionId: number) => {
  await runLatestFormDetailRequest({
    request: ProjectPlanApprovalApi.getPlan,
    args: [id],
    onStart: () => {
      if (!formSessions.isActive(sessionId)) return
      detailLoading.value = true
      detailError.value = ''
    },
    onSuccess: (plan: ProjectPlanApprovalVO) => {
      if (!formSessions.isActive(sessionId)) return
      const purchaseItems = plan.purchaseItems || []
      const planType = normalizePlanApprovalType(plan.planType ?? '')
      editingManualMaterial.value = purchaseItems.some(item => item.manualMaterial === true)
      Object.assign(formData, {
        purchaseItems: purchaseItems.map(item => ({ ...item, projectId: item.projectId == null ? undefined : String(item.projectId), materialId: item.materialId == null ? undefined : String(item.materialId), qty: String(item.qty), unitPrice: undefined })),
        id: String(plan.id),
        planNo: plan.planNo,
        projectId: String(plan.projectId ?? ''),
        planType,
        supplier: plan.supplier ?? '',
        amount: String(plan.amountText ?? plan.amount ?? ''),
        budget: String(plan.budgetText ?? plan.budget ?? ''),
        content: plan.content ?? '',
        reason: plan.reason ?? '',
        attachmentUrls: [...(plan.attachmentUrls ?? [])],
        customData: { ...(plan.customData ?? {}) },
        remark: plan.remark ?? ''
      })
    },
    onError: () => {
      if (!formSessions.isActive(sessionId)) return
      detailError.value = `${props.purchase ? '采购审批' : '计划审批'}明细加载失败，请重试`
    },
    onFinish: () => {
      if (!formSessions.isActive(sessionId)) return
      detailLoading.value = false
    }
  })
}

const open = async (mode: FormMode, id?: string) => {
  const sessionId = formSessions.startSession()
  activeFormSessionId.value = sessionId
  resetForm()
  formMode.value = mode
  editingId.value = mode === 'update' ? id : undefined
  if (props.purchase) formData.planType = 'purchase'
  else if (mode === 'create') formData.planType = 'outsourcing'
  dialogTitle.value = `${mode === 'create' ? '新增' : '编辑'}${props.purchase ? '采购审批' : '计划审批'}`
  dialogVisible.value = true
  if (editingId.value) await loadEditingPlan(editingId.value, sessionId)
  if (!formSessions.isActive(sessionId)) return
  await nextTick()
  formRef.value?.clearValidate()
}
defineExpose({ open })

const retryLoad = () => {
  if (!editingId.value) return
  const sessionId = formSessions.startSession()
  activeFormSessionId.value = sessionId
  void loadEditingPlan(editingId.value, sessionId)
}

const handleDialogBeforeClose = (done: () => void) => {
  if (submitLoading.value) return
  done()
}

const closeDialog = () => {
  if (submitLoading.value) return
  dialogVisible.value = false
}

const submitForm = async () => {
  if (submitLoading.value || detailLoading.value || detailError.value) return
  const sessionId = activeFormSessionId.value
  if (!formSessions.isActive(sessionId)) return
  submitLoading.value = true
  try {
    await formRef.value?.validate()
  } catch {
    if (formSessions.isActive(sessionId)) submitLoading.value = false
    return
  }
  if (!formSessions.isActive(sessionId)) return

  const planType = normalizedType.value
  if (isPurchase.value !== props.purchase) {
    submitLoading.value = false
    message.warning('保存申请失败：申请类型与当前页面不一致，请从对应入口操作')
    return
  }
  if (!props.purchase && formMode.value === 'create' && !isOutsourcing.value) {
    submitLoading.value = false
    message.warning('保存计划失败：新增计划仅支持外协')
    return
  }
  const projectId = formData.projectId.trim()
  if (!planType || (planType !== 'purchase' && !projectId)) {
    submitLoading.value = false
    message.warning('项目和计划类型不能为空')
    return
  }
  if (planType !== 'purchase' && !isPositiveLong(projectId)) {
    submitLoading.value = false
    message.warning('所选项目无效，请重新选择')
    return
  }
  if (!customFieldsValid.value) {
    submitLoading.value = false
    message.warning('请先修正自定义字段')
    return
  }

  const purchaseError = planType === 'purchase' ? validatePurchaseItems(formData.purchaseItems) : ''
  if (purchaseError) {
    submitLoading.value = false
    message.warning(purchaseError)
    return
  }
  const customData = { ...formData.customData }

  const data: ProjectPlanApprovalSaveReqVO = {
    id: formMode.value === 'update' ? editingId.value : undefined,
    projectId: planType === 'purchase' ? undefined : projectId,
    purchaseItems: planType === 'purchase' ? formData.purchaseItems.map(item => ({
      ownerType: item.ownerType, projectId: item.projectId, qty: item.qty,
      ...(item.manualMaterial === true ? manualMaterialValues(item) : { materialId: item.materialId })
    })) : [],
    planNo: formData.planNo.trim(),
    planType,
    supplier: formData.supplier.trim() || undefined,
    ...(planType === 'purchase' || isOutsourcing.value ? {} : { amount: formData.amount.trim() || undefined }),
    budget: formData.budget.trim() || undefined,
    content: formData.content.trim(),
    reason: formData.reason.trim() || undefined,
    attachmentUrls: [...formData.attachmentUrls],
    remark: formData.remark.trim(),
    customData
  }
  const submittingMode = formMode.value
  await runSessionMutation({
    sessionGuard: formSessions,
    sessionId,
    request: () =>
      submittingMode === 'create'
        ? ProjectPlanApprovalApi.createPlan(data)
        : ProjectPlanApprovalApi.updatePlan(data),
    isSuccessful: (result: string | number | boolean) =>
      submittingMode === 'create'
        ? isPositiveLong(String(result ?? ''))
        : result === true,
    onStart: () => undefined,
    onFinish: () => {
      submitLoading.value = false
    },
    onUnsuccessful: () => {
      message.error(
        `${props.purchase ? '采购审批' : '计划审批'}${submittingMode === 'create' ? '创建' : '更新'}未成功，请重试`
      )
    },
    onSuccess: () => {
      message.success(`${props.purchase ? '采购审批' : '计划审批'}${submittingMode === 'create' ? '已创建' : '已更新'}`)
      dialogVisible.value = false
      emit('success')
    }
  })
}
</script>

<style scoped>
.plan-approval-form {
  color: var(--ui-text);
}

.plan-approval-form__error {
  min-height: 160px;
  align-items: flex-start;
}

.plan-approval-form__intro {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 16px;
  padding: 15px 18px;
  border: 1px solid var(--ui-border);
  border-left: 3px solid var(--ui-gold-600);
  border-radius: var(--ui-radius-md);
  background: linear-gradient(112deg, var(--ui-gold-050), #fff 58%);
}

.plan-approval-form__intro > div {
  display: grid;
  gap: 3px;
}

.plan-approval-form__intro strong {
  color: var(--ui-navy-950);
  font-size: 18px;
}

.plan-approval-form__eyebrow {
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.14em;
}

.plan-approval-form__intro p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
  text-align: right;
}

.plan-approval-form__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 248px;
  gap: 16px;
  align-items: start;
}

.plan-approval-form__main {
  min-width: 0;
}

.plan-approval-form__section {
  margin-bottom: 16px;
  padding: 18px 20px 4px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.plan-approval-form__section:last-child {
  margin-bottom: 0;
}

.plan-approval-form__section-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.plan-approval-form__section-header > div {
  display: flex;
  align-items: center;
  gap: 10px;
}

.plan-approval-form__section-header span {
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 6px;
  background: var(--ui-navy-950);
  color: #fff;
  font-size: 10px;
  font-weight: 800;
}

.plan-approval-form__section-header h2 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 15px;
}

.plan-approval-form__section-header small {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-form__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 22px;
}

.plan-approval-form__grid--single {
  grid-template-columns: minmax(0, 1fr);
}

.plan-approval-form__rail {
  position: sticky;
  top: 0;
  display: grid;
  gap: 12px;
}

.plan-approval-form__rail section {
  padding: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.plan-approval-form__rail header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  color: var(--ui-blue-600);
}

.plan-approval-form__rail h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 14px;
}

.plan-approval-form__rail dl {
  display: grid;
  gap: 8px;
  margin: 0;
}

.plan-approval-form__rail dl > div {
  display: grid;
  gap: 4px;
  padding: 10px 12px;
  border-radius: 7px;
  background: var(--ui-canvas);
}

.plan-approval-form__rail dt {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.plan-approval-form__rail dd {
  margin: 0;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 17px;
  font-variant-numeric: tabular-nums;
  font-weight: 750;
}

.plan-approval-form__rail p,
.plan-approval-form__rail li span {
  color: var(--ui-text-secondary);
  font-size: 11px;
  line-height: 1.6;
}

.plan-approval-form__rail p {
  margin: 12px 0 0;
}

.plan-approval-form__rail ol,
.plan-approval-form__rail ul {
  display: grid;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.plan-approval-form__rail ol li {
  display: grid;
  grid-template-columns: 24px minmax(0, 1fr);
  gap: 9px;
  position: relative;
}

.plan-approval-form__rail ol li:not(:last-child)::after {
  position: absolute;
  top: 25px;
  bottom: -10px;
  left: 11px;
  width: 1px;
  background: var(--ui-border);
  content: '';
}

.plan-approval-form__rail ol i {
  z-index: 1;
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border: 1px solid var(--ui-border);
  border-radius: 50%;
  background: #fff;
  color: var(--ui-text-secondary);
  font-size: 11px;
  font-style: normal;
}

.plan-approval-form__rail ol .is-current i {
  border-color: var(--ui-blue-600);
  background: var(--ui-blue-600);
  color: #fff;
}

.plan-approval-form__rail ol li > div {
  display: grid;
  gap: 2px;
}

.plan-approval-form__rail ol strong {
  color: var(--ui-navy-900);
  font-size: 12px;
}

.plan-approval-form__tip {
  border-top: 3px solid var(--ui-gold-400) !important;
}

.plan-approval-form__tip ul {
  padding-left: 16px;
  list-style: disc;
}

.plan-approval-form__tip li {
  color: var(--ui-text-secondary);
  font-size: 11px;
  line-height: 1.6;
}

.plan-approval-form :deep(.el-form-item__label) {
  color: var(--ui-navy-800);
  font-weight: 650;
}

.plan-approval-form :deep(.el-input__wrapper),
.plan-approval-form :deep(.el-textarea__inner) {
  transition:
    box-shadow var(--ui-motion-fast) var(--ui-ease-out),
    border-color var(--ui-motion-fast) var(--ui-ease-out);
}

.plan-approval-form :deep(.el-input__wrapper:focus-within),
.plan-approval-form :deep(.el-textarea__inner:focus) {
  border-color: var(--ui-blue-600);
  box-shadow: 0 0 0 3px rgb(40 120 232 / 16%);
}

.plan-approval-form :deep(.el-button:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 22%);
  outline-offset: 2px;
}

.plan-approval-form__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
}

.plan-approval-form__footer-hint {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.plan-approval-form__actions {
  display: flex;
  gap: 10px;
}

@media (max-width: 900px) {
  .plan-approval-form__layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .plan-approval-form__rail {
    position: static;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .plan-approval-form__tip {
    grid-column: 1 / -1;
  }
}

@media (max-width: 640px) {
  .plan-approval-form__intro {
    align-items: flex-start;
    flex-direction: column;
  }

  .plan-approval-form__intro p {
    text-align: left;
  }

  .plan-approval-form__grid,
  .plan-approval-form__rail {
    grid-template-columns: minmax(0, 1fr);
  }

  .plan-approval-form__tip {
    grid-column: auto;
  }

  .plan-approval-form__section {
    padding-inline: 14px;
  }

  .plan-approval-form__section-header small {
    display: none;
  }

  .plan-approval-form__footer {
    align-items: flex-start;
    flex-direction: column;
  }

  .plan-approval-form__actions {
    width: 100%;
  }

  .plan-approval-form__actions :deep(.el-button) {
    flex: 1;
    min-height: 40px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .plan-approval-form,
  .plan-approval-form :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
