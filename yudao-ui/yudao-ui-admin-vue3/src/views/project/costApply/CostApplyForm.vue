<template>
  <Dialog v-model="dialogVisible" class="cost-apply-dialog" :title="dialogTitle" width="min(980px, calc(100vw - 32px))">
    <div class="form-intro">
      <span>费用申请</span>
      <div>
        <strong>{{ formMode === 'change' ? '创建申请的新版本' : formMode === 'update' ? '维护费用申请草稿' : '登记项目费用' }}</strong>
        <p>按申请归属、费用信息和补充资料分组填写；带 * 的字段为必填项。</p>
      </div>
    </div>
    <el-alert
      v-if="formMode === 'change'"
      class="change-notice"
      :closable="false"
      show-icon
      title="请填写新的申请单号。变更将废弃原版本，并创建、立即提交一个新版本。"
      type="warning"
    />
    <div v-if="loadErrorMessage || submitErrorMessage" class="form-error-state">
      <el-alert :closable="false" :title="loadErrorMessage || submitErrorMessage" show-icon type="error" />
      <el-button v-if="loadErrorMessage" plain type="primary" @click="retryLoad">重新加载</el-button>
      <el-button v-else plain type="primary" @click="submitForm">重试保存</el-button>
    </div>

    <el-form ref="formRef" v-loading="formLoading" class="cost-apply-form" :model="formData" :rules="formRules" label-position="top">
      <section class="form-section">
        <div class="section-heading"><span>01</span><div><strong>申请归属</strong><small>确定费用属于哪个项目、申请人和部门</small></div></div>
        <div class="form-grid form-grid--three">
          <el-form-item label="申请单号" prop="applyNo">
            <el-input v-model="formData.applyNo" data-field="applyNo" maxlength="64" placeholder="例如：FY-2026-001" />
          </el-form-item>
          <el-form-item label="项目" prop="projectId">
            <ProjectSelect v-model="formData.projectId" class="!w-100%" data-field="projectId" :disabled="formMode === 'change'" />
          </el-form-item>
          <el-form-item label="计划审批单 ID（可选）" prop="planApprovalId">
            <el-input v-model="formData.planApprovalId" data-field="planApprovalId" inputmode="numeric" maxlength="19" placeholder="仅在需要关联已通过计划时填写" />
            <p class="field-help">非必填；填写时应为同项目已通过的计划审批单。</p>
          </el-form-item>
          <ApplicantDeptFields
            v-model:user-id="formData.applicantUserId"
            v-model:dept-id="formData.applicantDeptId"
            disabled
          />
        </div>
      </section>

      <section class="form-section">
        <div class="section-heading"><span>02</span><div><strong>费用信息</strong><small>录入费用类型、金额和实际发生日期</small></div></div>
        <div class="form-grid form-grid--three">
          <el-form-item label="费用类型" prop="costType">
            <el-input v-model="formData.costType" data-field="costType" maxlength="64" placeholder="例如：运输费、材料费" />
          </el-form-item>
          <el-form-item label="发生日期" prop="occurDate">
            <el-date-picker v-model="formData.occurDate" data-field="occurDate" placeholder="请选择发生日期" type="date" value-format="YYYY-MM-DD" />
          </el-form-item>
          <TaxMoneyFields v-model:tax-rate="formData.taxRate" :amount="formData.amount" :locked="taxRateLocked" :disabled="formLoading || submitState.submitting" net-label="税后费用金额">
            <el-form-item label="含税费用金额" prop="amount">
              <el-input v-model="formData.amount" data-field="amount" inputmode="decimal" maxlength="19" placeholder="0.00">
                <template #prepend>¥</template>
              </el-input>
            </el-form-item>
          </TaxMoneyFields>
        </div>
      </section>

      <section class="form-section">
        <div class="section-heading"><span>03</span><div><strong>说明与扩展信息</strong><small>说明费用用途，并用统一字段编辑器维护补充信息</small></div></div>
        <el-form-item label="费用说明" prop="description">
          <el-input v-model="formData.description" data-field="description" maxlength="500" :rows="4" show-word-limit type="textarea" placeholder="说明费用发生背景、用途和必要性" />
        </el-form-item>
        <el-form-item :error="customDataError" label="自定义字段">
          <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
        </el-form-item>
      </section>
    </el-form>

    <template #footer>
      <div class="form-action-bar">
        <span>{{ formMode === 'change' ? '新版本将立即提交，请确认内容完整。' : '保存失败时，当前填写内容会保留。' }}</span>
        <div>
          <el-button :disabled="formLoading || submitState.submitting" @click="dialogVisible = false">取消</el-button>
          <el-button data-test="cost-apply-submit" :disabled="formLoading || submitState.submitting || Boolean(loadErrorMessage)" :loading="submitState.submitting" type="primary" @click="submitForm">
            {{ formMode === 'change' ? '创建并提交新版本' : '保存费用申请' }}
          </el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectCostApplyApi,
  type ProjectCostApplySaveReqVO,
  type ProjectCostApplyVO
} from '@/api/project/costApply'
import ApplicantDeptFields from '@/components/ApplicantDeptFields/index.vue'
import TaxMoneyFields from '../shared/TaxMoneyFields.vue'
import { isTaxRateLocked, taxRateError, taxRateText } from '../shared/taxMoney'
import { useUserStore } from '@/store/modules/user'
import {
  isValidCostAmount,
  runCostApplyAction,
  runCostApplySubmission
} from './costApplyActions.mjs'

type FormMode = 'create' | 'update' | 'change'
type CostApplyFormData = Omit<Partial<ProjectCostApplySaveReqVO>, 'id' | 'projectId' | 'planApprovalId' | 'applicantUserId' | 'applicantDeptId' | 'amount' | 'customData'> & {
  id?: string
  projectId?: string
  planApprovalId?: string
  applicantUserId?: string
  applicantDeptId?: string
  amount?: string
  taxRate: string
  customData: Record<string, unknown>
}

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return null
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return null
  return normalized
}
const requirePositiveLongResult = (value: unknown, action: string) => {
  const id = normalizePositiveLong(value)
  if (!id) throw new Error(`${action}后未取得有效的费用申请 ID`)
  return id
}

const message = useMessage()
const userStore = useUserStore()
const dialogVisible = ref(false)
const formLoading = ref(false)
const submitState = reactive({ submitting: false })
const formMode = ref<FormMode>('create')
const currentId = ref<string>()
const loadErrorMessage = ref('')
const submitErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formData = ref<CostApplyFormData>({ customData: {}, taxRate: '0' })
const taxRateLocked = ref(false)
const customFieldsValid = ref(true)
const customDataError = computed(() => customFieldsValid.value ? '' : '请先修正自定义字段中的空名称或重复名称')
let loadSessionId = 0
const startLoadSession = () => ++loadSessionId
const isCurrentLoadSession = (sessionId: number) =>
  dialogVisible.value && sessionId === loadSessionId

watch(dialogVisible, (visible) => {
  if (visible) return
  startLoadSession()
  formLoading.value = false
}, { flush: 'sync' })

const dialogTitle = computed(() => ({
  create: '新增费用申请',
  update: '编辑费用申请草稿',
  change: '变更费用申请'
})[formMode.value])

const validateAmount = (_rule: unknown, value: string | undefined, callback: (error?: Error) => void) => {
  if (value === undefined || value === '') {
    callback()
    return
  }
  callback(isValidCostAmount(value) ? undefined : new Error('费用金额必须大于 0，且最多 16 位整数和 2 位小数'))
}

const validateRequiredLong = (rule: { field?: string }, value: string | undefined, callback: (error?: Error) => void) => {
  const messages: Record<string, string> = {
    projectId: '请选择有效项目',
    applicantUserId: '申请人信息无效，请重新登录后重试',
    applicantDeptId: '申请人未配置有效的所属部门，请联系管理员完善人员部门信息后重试'
  }
  callback(normalizePositiveLong(value) ? undefined : new Error(messages[rule.field ?? ''] || '请选择有效记录'))
}

const validateOptionalLong = (_rule: unknown, value: string | undefined, callback: (error?: Error) => void) => {
  if (!String(value ?? '').trim()) return callback()
  callback(normalizePositiveLong(value) ? undefined : new Error('请输入有效的正整数 ID'))
}

const formRules = reactive<FormRules<CostApplyFormData>>({
  applyNo: [{ required: true, message: '申请单号不能为空', trigger: 'blur' }],
  projectId: [{ required: true, validator: validateRequiredLong, trigger: 'blur' }],
  planApprovalId: [{ validator: validateOptionalLong, trigger: 'blur' }],
  applicantUserId: [{ required: true, validator: validateRequiredLong, trigger: 'blur' }],
  applicantDeptId: [{ required: true, validator: validateRequiredLong, trigger: 'blur' }],
  costType: [{ required: true, message: '费用类型不能为空', trigger: 'blur' }],
  amount: [
    { required: true, message: '费用金额不能为空', trigger: 'blur' },
    { validator: validateAmount, trigger: 'blur' }
  ],
  occurDate: [{ required: true, message: '发生日期不能为空', trigger: 'change' }]
})

const resetForm = () => {
  formData.value = {
    id: undefined,
    applyNo: undefined,
    projectId: undefined,
    planApprovalId: undefined,
    applicantUserId: String(userStore.getUser.id || ''),
    applicantDeptId: String(userStore.getUser.deptId || ''),
    costType: undefined,
    amount: undefined,
    taxRate: '0',
    occurDate: undefined,
    description: undefined,
    aiRiskLevel: undefined,
    customData: {}
  }
  customFieldsValid.value = true
  loadErrorMessage.value = ''
  submitErrorMessage.value = ''
  formRef.value?.resetFields()
}

const trimFormInput = () => {
  formData.value.id = formData.value.id?.trim()
  formData.value.applyNo = formData.value.applyNo?.trim()
  formData.value.projectId = formData.value.projectId?.trim()
  formData.value.planApprovalId = formData.value.planApprovalId?.trim()
  formData.value.applicantUserId = formData.value.applicantUserId?.trim()
  formData.value.applicantDeptId = formData.value.applicantDeptId?.trim()
  formData.value.costType = formData.value.costType?.trim()
  formData.value.amount = formData.value.amount?.trim()
  formData.value.description = formData.value.description?.trim()
}

const toSavePayload = (): ProjectCostApplySaveReqVO => ({
  id: formData.value.id,
  applyNo: formData.value.applyNo?.trim() ?? '',
  projectId: normalizePositiveLong(formData.value.projectId)!,
  planApprovalId: String(formData.value.planApprovalId ?? '').trim()
    ? normalizePositiveLong(formData.value.planApprovalId)!
    : undefined,
  applicantUserId: normalizePositiveLong(formData.value.applicantUserId)!,
  applicantDeptId: normalizePositiveLong(formData.value.applicantDeptId)!,
  costType: formData.value.costType?.trim() ?? '',
  amount: formData.value.amount?.trim() ?? '',
  taxRate: formData.value.taxRate.trim() || '0',
  occurDate: formData.value.occurDate!,
  description: formData.value.description?.trim(),
  aiRiskLevel: formData.value.aiRiskLevel,
  customData: Object.keys(formData.value.customData).length ? { ...formData.value.customData } : undefined
})

const loadCostApply = async (id: string, sessionId: number) => {
  if (!isCurrentLoadSession(sessionId)) return
  formLoading.value = true
  loadErrorMessage.value = ''
  try {
    const detail: ProjectCostApplyVO = await ProjectCostApplyApi.getCostApply(id)
    if (!isCurrentLoadSession(sessionId)) return
    formData.value = {
      id: String(detail.id),
      applyNo: formMode.value === 'change' ? undefined : detail.applyNo,
      projectId: String(detail.projectId),
      planApprovalId: detail.planApprovalId == null ? undefined : String(detail.planApprovalId),
      applicantUserId: String(detail.applicantUserId),
      applicantDeptId: String(detail.applicantDeptId),
      costType: detail.costType,
      amount: String(detail.amount ?? ''),
      taxRate: taxRateText(detail.taxRate),
      occurDate: detail.occurDate,
      description: detail.description,
      aiRiskLevel: detail.aiRiskLevel,
      customData: detail.customData ? { ...detail.customData } : {}
    }
    taxRateLocked.value = isTaxRateLocked(detail.taxRate)
  } catch {
    if (isCurrentLoadSession(sessionId)) loadErrorMessage.value = '费用申请加载失败，请重试'
  } finally {
    if (isCurrentLoadSession(sessionId)) formLoading.value = false
  }
}

const open = async (mode: FormMode, id?: string) => {
  const sessionId = startLoadSession()
  formMode.value = mode
  currentId.value = id
  formLoading.value = false
  taxRateLocked.value = false
  resetForm()
  dialogVisible.value = true
  if (currentId.value !== undefined) await loadCostApply(currentId.value, sessionId)
}
defineExpose({ open })

const retryLoad = () => {
  if (currentId.value !== undefined) {
    void loadCostApply(currentId.value, startLoadSession())
  }
}

const emit = defineEmits<{ success: [] }>()
const completeSuccess = async (successMessage: string) => {
  message.success(successMessage)
  dialogVisible.value = false
  emit('success')
}

const submitForm = async () => {
  await runCostApplySubmission(submitState, async () => {
    submitErrorMessage.value = ''
    trimFormInput()
    try {
      const valid = await formRef.value?.validate()
      if (!valid || !customFieldsValid.value) return
      if (taxRateError(formData.value.taxRate)) {
        formRef.value?.scrollToField('amount')
        return
      }

      const payload = toSavePayload()
      if (formMode.value === 'create') {
        const createdId = await ProjectCostApplyApi.createCostApply(payload)
        requirePositiveLongResult(createdId, '创建')
        await completeSuccess('费用申请创建成功')
      } else if (formMode.value === 'update') {
        const updated = await ProjectCostApplyApi.updateCostApply(payload)
        if (updated !== true) throw new Error('费用申请未保存成功')
        await completeSuccess('费用申请更新成功')
      } else {
        await runCostApplyAction({
          confirm: () => message.confirm(
            `确认变更费用申请【${payload.applyNo}】吗？原版本将废弃并创建、提交新版本。`
          ),
          request: async () => {
            const changedId = await ProjectCostApplyApi.changeCostApply({ ...payload, id: payload.id! })
            requirePositiveLongResult(changedId, '变更')
          },
          onSuccess: () => completeSuccess('费用申请变更版本已提交')
        })
      }
    } catch (error) {
      submitErrorMessage.value = error instanceof Error ? error.message : '费用申请保存失败，请重试。'
    }
  })
}
</script>

<style scoped>
.form-intro { display: flex; align-items: flex-start; gap: 14px; padding: 17px 19px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-navy-900); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.form-intro > span { flex: none; padding: 5px 10px; border-radius: 999px; background: var(--ui-navy-900); color: var(--ui-surface); font-size: 12px; letter-spacing: .08em; }
.form-intro > div { display: grid; gap: 4px; }
.form-intro strong { color: var(--ui-navy-950); font-size: 18px; }
.form-intro p { margin: 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.6; }
.change-notice { margin-top: 16px; }
.form-error-state { display: flex; align-items: center; gap: 12px; margin-top: 16px; }
.form-error-state :deep(.el-alert) { flex: 1; }
.cost-apply-form { padding-bottom: 2px; }
.form-section { margin-top: 18px; padding: 21px 22px 5px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.section-heading { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; padding-bottom: 14px; border-bottom: 1px solid var(--ui-border); }
.section-heading > span { display: grid; width: 34px; height: 34px; flex: none; place-items: center; border: 1px solid var(--ui-gold-400); border-radius: 50%; color: var(--ui-gold-700); font-family: 'DIN Alternate', sans-serif; font-weight: 700; }
.section-heading > div { display: grid; gap: 3px; }
.section-heading strong { color: var(--ui-navy-900); font-size: 16px; }
.section-heading small { color: var(--ui-text-secondary); font-size: 12px; }
.form-grid { display: grid; gap: 0 18px; }
.form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.cost-apply-form :deep(.el-form-item__label) { color: var(--ui-text); font-weight: 600; }
.cost-apply-form :deep(.el-input), .cost-apply-form :deep(.el-select), .cost-apply-form :deep(.el-date-editor) { width: 100%; }
.field-help { margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.5; }
.form-action-bar { display: flex; align-items: center; justify-content: space-between; gap: 20px; text-align: left; }
.form-action-bar > span { color: var(--ui-text-secondary); font-size: 12px; }
:deep(.cost-apply-dialog .el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid var(--ui-border); background: var(--ui-surface); }

@media (max-width: 1023px) {
  .form-grid--three { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 767px) {
  .form-section { padding: 17px 16px 3px; }
  .form-grid--three { grid-template-columns: 1fr; }
  .form-action-bar { align-items: stretch; flex-direction: column; }
  .form-action-bar > div { display: grid; grid-template-columns: 1fr 1.35fr; }
}
@media (prefers-reduced-motion: reduce) {
  :deep(.cost-apply-dialog *), :deep(.cost-apply-dialog *::before), :deep(.cost-apply-dialog *::after) { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; }
}
</style>
