<template>
  <Dialog
    v-model="dialogVisible"
    class="material-requisition-dialog"
    :before-close="beforeClose"
    :title="dialogTitle"
    width="min(1120px, calc(100vw - 32px))"
  >
    <div class="form-intro">
      <span>领料申请</span>
      <div>
        <strong>{{ mode === 'change' ? '建立申请的新版本' : mode === 'update' ? '维护领料申请草稿' : '创建项目领料申请' }}</strong>
        <p>先确认申请归属和原因，再逐项录入物料、数量与单价；带 * 的字段为必填项。</p>
      </div>
    </div>

    <div v-if="loadErrorMessage" class="form-error-state" role="alert">
      <el-alert :closable="false" :title="loadErrorMessage" show-icon type="error" />
      <el-button plain type="primary" @click="retryLoad">重新加载</el-button>
    </div>

    <el-form
      v-else
      ref="formRef"
      v-loading="loadLoading"
      class="requisition-form"
      :model="formData"
      :rules="formRules"
      label-position="top"
      @submit.prevent
    >
      <el-alert
        v-if="mode === 'change'"
        class="change-notice"
        :closable="false"
        show-icon
        title="变更将废弃当前审批中版本，并以新申请单号创建和提交下一版本。"
        type="warning"
      />
      <el-alert
        v-if="submitErrorMessage"
        class="submit-error"
        :closable="false"
        :title="submitErrorMessage"
        show-icon
        type="error"
      />

      <section class="form-section">
        <div class="section-heading">
          <span>01</span>
          <div>
            <strong>申请归属</strong>
            <small>明确项目、申请人、部门与可选计划依据</small>
          </div>
        </div>
        <div class="form-grid form-grid--three">
          <el-form-item label="申请单号" prop="requisitionNo">
            <el-input v-model="formData.requisitionNo" data-field="requisitionNo" maxlength="64" placeholder="例如：LL-2026-001" />
          </el-form-item>
          <el-form-item label="项目名称" prop="projectId">
            <ProjectSelect v-model="formData.projectId" class="!w-100%" data-field="projectId" :disabled="mode === 'change'" placeholder="请选择或检索项目/订单" />
          </el-form-item>
          <el-form-item label="计划审批单 ID（可选）" prop="planApprovalId">
            <el-input v-model="formData.planApprovalId" data-field="planApprovalId" inputmode="numeric" maxlength="19" placeholder="仅需关联已通过计划时填写" />
            <p class="field-help">非必填；填写时必须为同项目已通过的计划审批单。</p>
          </el-form-item>
          <ApplicantDeptFields
            v-model:user-id="formData.applicantUserId"
            v-model:dept-id="formData.applicantDeptId"
            disabled
          />
          <el-form-item label="AI 风险等级" prop="aiRiskLevel">
            <el-input :model-value="riskText" data-field="aiRiskLevel" readonly />
          </el-form-item>
        </div>
      </section>

      <section class="form-section">
        <div class="section-heading">
          <span>02</span>
          <div>
            <strong>申请说明</strong>
            <small>说明领料用途，并维护业务补充字段</small>
          </div>
        </div>
        <el-form-item label="领料原因" prop="reason">
          <el-input v-model="formData.reason" data-field="reason" :maxlength="1000" :rows="4" placeholder="说明领料用途、生产环节和紧急程度" show-word-limit type="textarea" />
        </el-form-item>
        <el-form-item :error="customDataError" label="自定义字段">
          <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
        </el-form-item>
      </section>

      <section class="form-section form-section--items">
        <div class="section-heading section-heading--items">
          <span>03</span>
          <div>
            <strong>领料明细</strong>
            <small>数量保留最多 4 位小数，单价保留最多 2 位小数</small>
          </div>
          <el-button data-test="requisition-add-item" plain type="primary" @click="addItem"><Icon icon="ep:plus" />新增明细</el-button>
        </div>
        <el-table class="item-table" :data="formData.items" empty-text="请新增领料明细" table-layout="fixed">
          <el-table-column align="center" label="序号" type="index" width="64" />
          <el-table-column label="物料 *" min-width="220">
            <template #default="{ row: item, $index }"><MaterialSelect v-model="item.materialId" :data-field="`items.${$index}.materialId`" @update:model-value="onMaterialSelection(item)" @change="onMaterialLoaded(item, $event)" /></template>
          </el-table-column>
          <el-table-column label="数量 *" min-width="190">
            <template #default="{ row: item, $index }"><el-input v-model="item.qty" :data-field="`items.${$index}.qty`" inputmode="decimal" maxlength="23" placeholder="最多 14 位整数、4 位小数" /></template>
          </el-table-column>
          <el-table-column label="单价" min-width="190">
            <template #default="{ row: item, $index }">
              <el-input v-model="item.unitPrice" :data-field="`items.${$index}.unitPrice`" inputmode="decimal" maxlength="23" placeholder="最多 16 位整数、2 位小数">
                <template #prepend>¥</template>
              </el-input>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="220">
            <template #default="{ row: item, $index }"><el-input v-model="item.remark" :data-field="`items.${$index}.remark`" :maxlength="500" placeholder="选填" /></template>
          </el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="88">
            <template #default="{ $index }"><el-button :data-test="`requisition-remove-item-${$index}`" :disabled="formData.items.length === 1" link type="danger" @click="removeItem($index)">删除</el-button></template>
          </el-table-column>
        </el-table>
        <p class="table-help">至少保留一条明细。请确认每条明细的物料和数量。</p>
      </section>
    </el-form>

    <template #footer>
      <div class="form-action-bar">
        <span>{{ mode === 'change' ? '新版本会在确认后立即提交审批。' : '保存失败时，当前填写内容会保留。' }}</span>
        <div>
          <el-button :disabled="submitLoading" @click="dialogVisible = false">取消</el-button>
          <el-button data-test="requisition-submit" :disabled="submitLoading || loadLoading || !!loadErrorMessage" :loading="submitLoading" type="primary" @click="submitForm">
            {{ mode === 'change' ? '确认变更并提交' : '保存领料申请' }}
          </el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectMaterialRequisitionApi,
  type ProjectMaterialRequisitionChangeReqVO,
  type ProjectMaterialRequisitionSaveReqVO,
  type ProjectMaterialRequisitionUpdateReqVO,
  type ProjectMaterialRequisitionVO
} from '@/api/project/materialRequisition'
import ApplicantDeptFields from '@/components/ApplicantDeptFields/index.vue'
import { useUserStore } from '@/store/modules/user'
import MaterialSelect from '@/components/MaterialSelect/index.vue'
import type { ProjectMaterialVO } from '@/api/project/material'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import { buildRequisitionItemPayloads, createAtomicActionLock, createDetailSession } from './materialRequisitionRules.mjs'

defineOptions({ name: 'ProjectMaterialRequisitionForm' })

type FormMode = 'create' | 'update' | 'change'
interface FormItem {
  id?: string
  materialId: string
  qty: string
  unitPrice: string
  remark: string
}
interface FormData {
  id?: string
  requisitionNo: string
  projectId: string
  planApprovalId: string
  applicantUserId: string
  applicantDeptId: string
  reason: string
  aiRiskLevel?: string
  customData: Record<string, unknown>
  items: FormItem[]
}

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const DECIMAL_PATTERN = /^[+-]?\d+(?:\.\d+)?$/
const MAX_DECIMAL_18_2_SCALED = 10n ** 18n - 1n

const normalizePositiveLong = (value: unknown) => {
  const normalized = String(value ?? '').trim().replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}

const inspectDecimal = (value: string, precision: number, scale: number) => {
  const text = value.trim()
  if (!DECIMAL_PATTERN.test(text)) return undefined
  const sign = text.startsWith('-') ? -1n : 1n
  const unsigned = text.replace(/^[+-]/, '')
  const [integerPart, fractionPart = ''] = unsigned.split('.')
  const significantInteger = integerPart.replace(/^0+/, '') || '0'
  if (fractionPart.length > scale || significantInteger.length > precision - scale) return undefined
  const scaled = BigInt(`${integerPart}${fractionPart.padEnd(scale, '0')}`)
  return sign * scaled
}

const validateItemValues = (items: FormItem[]) => {
  if (!items.length) return '至少需要一条领料明细'
  for (const [index, item] of items.entries()) {
    const row = index + 1
    if (!normalizePositiveLong(item.materialId)) return `第 ${row} 条明细请选择物料`
    const quantity = inspectDecimal(item.qty, 18, 4)
    if (quantity === undefined) return `第 ${row} 条明细的数量格式不正确或数值过大，最多 4 位小数`
    if (quantity <= 0n) return `第 ${row} 条明细的数量必须大于 0`
    if (item.unitPrice) {
      const unitPrice = inspectDecimal(item.unitPrice, 18, 2)
      if (unitPrice === undefined) return `第 ${row} 条明细的单价格式不正确或数值过大，最多 2 位小数`
      if (unitPrice < 0n) return `第 ${row} 条明细的单价不能小于 0`
      const amount = (quantity * unitPrice + 5000n) / 10000n
      if (amount > MAX_DECIMAL_18_2_SCALED) return `第 ${row} 条明细的金额过大，请调整数量或单价`
    }
  }
  return undefined
}

const message = useMessage()
const userStore = useUserStore()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const mode = ref<FormMode>('create')
const sourceId = ref<string>()
const sourceRequisitionNo = ref('')
const loadLoading = ref(false)
const loadErrorMessage = ref('')
const submitLoading = ref(false)
const submitErrorMessage = ref('')
const formRef = ref<FormInstance>()
const detailSession = createDetailSession()
const formActionLock = createAtomicActionLock()
const formSessionId = ref(formActionLock.startSession())
const customFieldsValid = ref(true)
const customDataError = computed(() => customFieldsValid.value ? '' : '请先修正自定义字段中的空名称或重复名称')

const pendingMaterialPrices = new WeakSet<FormItem>()
const onMaterialSelection = (item: FormItem) => {
  item.unitPrice = ''
  pendingMaterialPrices.add(item)
}
const onMaterialLoaded = (item: FormItem, material?: ProjectMaterialVO) => {
  if (!pendingMaterialPrices.has(item)) return
  if (material && String(material.id) !== item.materialId) return
  item.unitPrice = material?.referencePrice == null ? '' : String(material.referencePrice)
  pendingMaterialPrices.delete(item)
}

const createItem = (): FormItem => ({ materialId: '', qty: '', unitPrice: '', remark: '' })
const createFormData = (): FormData => ({
  requisitionNo: '',
  projectId: '',
  planApprovalId: '',
  applicantUserId: String(userStore.getUser.id || ''),
  applicantDeptId: String(userStore.getUser.deptId || ''),
  reason: '',
  aiRiskLevel: undefined,
  customData: {},
  items: [createItem()]
})
const formData = reactive<FormData>(createFormData())
const riskText = computed(() => {
  const risk = formData.aiRiskLevel
  const labels: Record<string, string> = { low: '低', medium: '中', high: '高' }
  return labels[risk || ''] || (risk ? '未知风险' : '未评估')
})

const validateRequiredLong = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  callback(normalizePositiveLong(value) ? undefined : new Error('请输入有效的正整数 ID'))
}
const validateOptionalLong = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  if (!value.trim()) return callback()
  callback(normalizePositiveLong(value) ? undefined : new Error('请输入有效的正整数 ID'))
}
const formRules = reactive<FormRules>({
  requisitionNo: [{ required: true, message: '请输入申请单号', trigger: 'blur' }],
  projectId: [{ required: true, validator: validateRequiredLong, trigger: 'blur' }],
  planApprovalId: [{ validator: validateOptionalLong, trigger: 'blur' }],
  applicantUserId: [{ required: true, validator: validateRequiredLong, trigger: ['blur', 'change'] }],
  applicantDeptId: [{ required: true, validator: validateRequiredLong, trigger: ['blur', 'change'] }]
})

const dialogTitle = computed(() => mode.value === 'create' ? '新增领料申请' : mode.value === 'change' ? '变更领料申请' : '编辑领料申请')

const resetForm = () => {
  Object.assign(formData, createFormData())
  delete formData.id
  sourceId.value = undefined
  sourceRequisitionNo.value = ''
  loadLoading.value = false
  loadErrorMessage.value = ''
  submitLoading.value = false
  submitErrorMessage.value = ''
  customFieldsValid.value = true
  formRef.value?.resetFields()
}

const asLongString = (value: unknown) => value == null ? '' : String(value)

const assignDetail = (detail: ProjectMaterialRequisitionVO) => {
  sourceRequisitionNo.value = detail.requisitionNo
  Object.assign(formData, {
    id: asLongString(detail.id),
    requisitionNo: mode.value === 'change' ? '' : detail.requisitionNo,
    projectId: asLongString(detail.projectId),
    planApprovalId: asLongString(detail.planApprovalId),
    applicantUserId: asLongString(detail.applicantUserId),
    applicantDeptId: asLongString(detail.applicantDeptId),
    reason: detail.reason ?? '',
    aiRiskLevel: detail.aiRiskLevel,
    customData: detail.customData ? { ...detail.customData } : {},
    items: (detail.items ?? []).map((item) => ({
      id: asLongString(item.id),
      materialId: asLongString(item.materialId),
      qty: asLongString(item.qty),
      unitPrice: asLongString(item.unitPrice),
      remark: item.remark ?? ''
    }))
  })
  if (!formData.items.length) formData.items = [createItem()]
}

const loadDetail = async (sessionId: number, id: string) => {
  await detailSession.run({
    sessionId,
    request: () => ProjectMaterialRequisitionApi.getRequisition(id),
    onStart: () => {
      loadLoading.value = true
      loadErrorMessage.value = ''
    },
    onSuccess: (data: ProjectMaterialRequisitionVO) => assignDetail(data),
    onError: () => {
      loadErrorMessage.value = '领料申请未加载，当前表单内容未被覆盖。请重试。'
    },
    onFinish: () => {
      loadLoading.value = false
    }
  })
}

const retryLoad = async () => {
  if (sourceId.value) await loadDetail(detailSession.start(), sourceId.value)
}

const open = async (formMode: FormMode, id?: string) => {
  formSessionId.value = formActionLock.startSession()
  const sessionId = detailSession.start()
  resetForm()
  mode.value = formMode
  sourceId.value = id
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  if (formMode !== 'create') {
    if (!sourceId.value) throw new Error('未选择领料申请')
    await loadDetail(sessionId, sourceId.value)
  }
}

const beforeClose = (done: () => void) => {
  if (submitLoading.value) {
    message.warning('领料申请正在提交，请等待处理完成')
    return
  }
  formSessionId.value = formActionLock.startSession()
  detailSession.start()
  done()
}

const addItem = () => formData.items.push(createItem())
const removeItem = (index: number) => {
  if (formData.items.length > 1) formData.items.splice(index, 1)
}

const buildPayload = (): ProjectMaterialRequisitionSaveReqVO => {
  const projectId = normalizePositiveLong(formData.projectId)
  const planApprovalId = formData.planApprovalId.trim() ? normalizePositiveLong(formData.planApprovalId) : undefined
  const applicantUserId = normalizePositiveLong(formData.applicantUserId)
  const applicantDeptId = normalizePositiveLong(formData.applicantDeptId)
  if (!projectId || (formData.planApprovalId.trim() && !planApprovalId) || !applicantUserId || !applicantDeptId) {
    throw new Error('领料申请主体信息不完整，请检查项目、申请人和部门信息')
  }
  return {
    id: sourceId.value,
    requisitionNo: formData.requisitionNo.trim(),
    projectId,
    planApprovalId,
    applicantUserId,
    applicantDeptId,
    reason: formData.reason.trim() || undefined,
    customData: Object.keys(formData.customData).length ? { ...formData.customData } : undefined,
    items: buildRequisitionItemPayloads(formData.items).map((item) => ({
      ...(item.id ? { id: item.id } : {}),
      materialId: normalizePositiveLong(item.materialId)!,
      qty: item.qty,
      unitPrice: item.unitPrice,
      remark: item.remark
    }))
  }
}

const submitForm = async () => {
  const sessionId = formSessionId.value
  await formActionLock.run({
    sessionId,
    action: async () => {
      submitLoading.value = true
      submitErrorMessage.value = ''
      try {
        let valid = false
        try {
          valid = (await formRef.value?.validate()) === true
        } catch {
          valid = false
        }
        if (!valid || !formActionLock.isCurrent(sessionId)) return
        if (!customFieldsValid.value) {
          message.warning(customDataError.value)
          return
        }

        formData.requisitionNo = formData.requisitionNo.trim()
        formData.projectId = formData.projectId.trim()
        formData.planApprovalId = formData.planApprovalId.trim()
        formData.applicantUserId = formData.applicantUserId.trim()
        formData.applicantDeptId = formData.applicantDeptId.trim()
        for (const item of formData.items) {
          item.materialId = item.materialId.trim()
          item.qty = item.qty.trim()
          item.unitPrice = item.unitPrice.trim()
          item.remark = item.remark.trim()
        }
        if (!formData.requisitionNo) {
          message.warning('申请单号不能为空')
          return
        }
        if (mode.value === 'change' && formData.requisitionNo === sourceRequisitionNo.value) {
          message.warning('变更版本必须使用新的申请单号')
          return
        }
        const itemError = validateItemValues(formData.items)
        if (itemError) {
          message.warning(itemError)
          return
        }
        if (mode.value === 'change') {
          const confirmed = await confirmProjectAction(
            (content) => message.confirm(content),
            `确认变更领料申请 ${sourceRequisitionNo.value} 吗？当前审批中版本将废弃，新版本 ${formData.requisitionNo} 会立即提交审批。`
          )
          if (!formActionLock.isCurrent(sessionId) || !confirmed) return
        }

        const payload = buildPayload()
        if (mode.value === 'create') {
          const id = await ProjectMaterialRequisitionApi.createRequisition(payload)
          if (!normalizePositiveLong(id)) throw new Error('领料申请创建未返回有效 ID')
        } else if (mode.value === 'update') {
          if (!sourceId.value) throw new Error('缺少领料申请 ID')
          const result = await ProjectMaterialRequisitionApi.updateRequisition({
            ...payload,
            id: sourceId.value
          } as ProjectMaterialRequisitionUpdateReqVO)
          if (result !== true) throw new Error('领料申请更新未成功')
        } else {
          if (!sourceId.value) throw new Error('缺少原版本 ID')
          const id = await ProjectMaterialRequisitionApi.changeRequisition({
            ...payload,
            id: sourceId.value
          } as ProjectMaterialRequisitionChangeReqVO)
          if (!normalizePositiveLong(id)) throw new Error('领料变更未返回有效新版本 ID')
        }
        if (!formActionLock.isCurrent(sessionId)) return
        message.success(mode.value === 'change' ? '领料变更版本已创建并提交' : mode.value === 'create' ? '领料申请已创建' : '领料申请已更新')
        dialogVisible.value = false
        emit('success')
      } catch (error) {
        if (formActionLock.isCurrent(sessionId)) {
          submitErrorMessage.value = error instanceof Error ? error.message : '领料申请保存失败，已填写内容仍保留。请重试。'
        }
      } finally {
        if (formActionLock.isCurrent(sessionId)) submitLoading.value = false
      }
    }
  })
}

defineExpose({ open })
</script>

<style scoped>
.form-intro { display: flex; align-items: flex-start; gap: 14px; padding: 17px 19px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: linear-gradient(112deg, var(--ui-canvas), var(--ui-gold-050)); }
.form-intro > span { flex: none; padding: 5px 10px; border-radius: 999px; color: var(--ui-surface); background: var(--ui-navy-800); font-size: 12px; letter-spacing: .08em; }
.form-intro > div { display: grid; gap: 4px; }.form-intro strong { color: var(--ui-navy-950); font-size: 18px; }.form-intro p { margin: 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.6; }
.change-notice, .submit-error { margin-top: 16px; }.form-error-state { display: flex; align-items: center; gap: 12px; margin-top: 16px; }.form-error-state :deep(.el-alert) { flex: 1; }
.requisition-form { padding-top: 2px; }.form-section { margin-top: 18px; padding: 21px 22px 5px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.form-section--items { overflow: hidden; padding-bottom: 18px; }
.section-heading { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; padding-bottom: 14px; border-bottom: 1px solid var(--ui-border); }.section-heading > span { display: grid; width: 34px; height: 34px; flex: none; place-items: center; border: 1px solid var(--ui-gold-400); border-radius: 50%; color: var(--ui-gold-700); font-family: 'DIN Alternate', sans-serif; font-weight: 700; }.section-heading > div { display: grid; gap: 3px; }.section-heading strong { color: var(--ui-navy-900); font-size: 16px; }.section-heading small { color: var(--ui-text-secondary); font-size: 12px; }.section-heading--items > div { flex: 1; }
.form-grid { display: grid; gap: 0 18px; }.form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }.requisition-form :deep(.el-form-item__label) { color: var(--ui-text); font-weight: 600; }.requisition-form :deep(.el-input), .requisition-form :deep(.el-select) { width: 100%; }.field-help, .table-help { color: var(--ui-text-secondary); font-size: 12px; line-height: 1.5; }.field-help { margin: 7px 0 0; }.table-help { margin: 12px 0 0; }
.item-table { --el-table-header-bg-color: var(--ui-canvas); --el-table-row-hover-bg-color: var(--ui-gold-050); border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); }.item-table :deep(th.el-table__cell) { color: var(--ui-navy-800); font-weight: 700; }.item-table :deep(.el-input__wrapper) { box-shadow: none; }
.form-action-bar { display: flex; align-items: center; justify-content: space-between; gap: 20px; text-align: left; }.form-action-bar > span { color: var(--ui-text-secondary); font-size: 12px; }.form-action-bar > div { display: flex; gap: 10px; }.material-requisition-dialog :deep(.el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid var(--ui-border); background: color-mix(in srgb, var(--ui-surface) 96%, transparent); backdrop-filter: blur(8px); }.material-requisition-dialog :deep(.el-button:focus-visible), .material-requisition-dialog :deep(.el-input__wrapper:focus-within), .material-requisition-dialog :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1023px) { .form-grid--three { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 767px) { .form-intro, .form-error-state, .form-action-bar { align-items: stretch; flex-direction: column; }.form-section { padding: 17px 16px 3px; }.form-grid--three { grid-template-columns: 1fr; }.section-heading--items { align-items: flex-start; flex-wrap: wrap; }.section-heading--items .el-button { width: 100%; }.form-action-bar > div { display: grid; grid-template-columns: 1fr 1.35fr; }.form-action-bar > div .el-button { min-height: 40px; } }
@media (prefers-reduced-motion: reduce) { :deep(.material-requisition-dialog *), :deep(.material-requisition-dialog *::before), :deep(.material-requisition-dialog *::after) { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>
