<template>
  <Dialog
    :model-value="dialogVisible"
    :before-close="handleBeforeClose"
    :title="dialogTitle"
    width="min(940px, calc(100vw - 32px))"
    @update:model-value="handleDialogVisibility"
  >
    <div class="material-form" v-loading="detailLoading">
      <header class="material-form__hero">
        <div class="material-form__hero-icon" aria-hidden="true">
          <Icon icon="ep:box" />
        </div>
        <div>
          <span class="material-form__eyebrow">MATERIAL MASTER DATA</span>
          <h2>{{ formType === 'create' ? '建立物料档案' : '维护物料档案' }}</h2>
          <p>统一维护物料身份、库存边界和计价基准，保存后供领料、入库与成本业务使用。</p>
        </div>
        <div class="material-form__status-note">
          <span>档案状态</span>
          <strong>{{ formData.status === 0 ? '启用' : '停用' }}</strong>
        </div>
      </header>

      <section v-if="formLoadErrorMessage || formSubmitErrorMessage" class="material-form__state" role="alert">
        <Icon icon="ep:warning" :size="22" />
        <div>
          <strong>{{ formLoadErrorMessage ? '物料档案未加载' : '物料档案未保存' }}</strong>
          <p>{{ formLoadErrorMessage || formSubmitErrorMessage }}</p>
        </div>
        <el-button v-if="formLoadErrorMessage" plain type="primary" @click="retryLoad">重新加载</el-button>
      </section>

      <el-form
        ref="formRef"
        :model="formData"
        :rules="formRules"
        label-position="top"
      >
        <section class="material-form__section" aria-labelledby="material-basic-title">
          <div class="material-form__section-heading">
            <div>
              <h3 id="material-basic-title">基础信息</h3>
              <p>编码、名称、规格和单位共同确定物料身份。</p>
            </div>
            <span>必填项请完整填写</span>
          </div>
          <el-row :gutter="18">
            <el-col :xs="24" :sm="12">
              <el-form-item label="物料编码" prop="materialCode">
                <el-input
                  v-model="formData.materialCode"
                  :maxlength="64"
                  placeholder="请输入物料编码"
                  show-word-limit
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="物料名称" prop="materialName">
                <el-input
                  v-model="formData.materialName"
                  :maxlength="200"
                  placeholder="请输入物料名称"
                  show-word-limit
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="规格型号" prop="specModel">
                <el-input
                  v-model="formData.specModel"
                  :maxlength="200"
                  placeholder="请输入规格型号"
                  show-word-limit
                />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="计量单位" prop="unit">
                <el-input
                  v-model="formData.unit"
                  :maxlength="32"
                  placeholder="请输入计量单位"
                  show-word-limit
                />
              </el-form-item>
            </el-col>
          </el-row>
        </section>

        <section class="material-form__section" aria-labelledby="material-stock-title">
          <div class="material-form__section-heading">
            <div>
              <h3 id="material-stock-title">库存边界</h3>
              <p>安全库存设为 0 时不启用自动库存预警。当前、可用库存由库存业务计算。</p>
            </div>
            <span>最多 4 位小数</span>
          </div>
          <el-row :gutter="18">
            <el-col :xs="24" :sm="12">
              <el-form-item label="安全库存" prop="safeStock">
                <el-input v-model="formData.safeStock" inputmode="decimal" placeholder="请输入安全库存" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="最大库存" prop="maxStock">
                <el-input v-model="formData.maxStock" inputmode="decimal" placeholder="请输入最大库存" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="当前库存" prop="currentStock">
                <el-input :model-value="formData.currentStock" readonly placeholder="暂无库存数据" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="可用库存" prop="availableStock">
                <el-input :model-value="formData.availableStock" readonly placeholder="暂无库存数据" />
              </el-form-item>
            </el-col>
          </el-row>
        </section>

        <section class="material-form__section" aria-labelledby="material-control-title">
          <div class="material-form__section-heading">
            <div>
              <h3 id="material-control-title">计价与预警</h3>
              <p>参考单价用于业务录入提示，预警等级用于库存风险识别。</p>
            </div>
          </div>
          <TaxMoneyFields
            v-model:tax-rate="formData.taxRate"
            :amount="formData.referencePrice"
            :locked="taxRateLocked"
            :disabled="detailLoading || submitLoading || !!formLoadErrorMessage"
            net-label="税后参考单价"
          >
            <el-form-item label="含税参考单价" prop="referencePrice" label-position="top">
              <el-input v-model="formData.referencePrice" inputmode="decimal" placeholder="请输入参考单价">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </TaxMoneyFields>
          <el-row :gutter="18">
            <el-col :xs="24" :sm="12">
              <el-form-item label="预警等级" prop="warningLevel">
                <el-select v-model="formData.warningLevel" clearable placeholder="请选择预警等级">
                  <el-option label="高" value="high" />
                  <el-option label="中" value="medium" />
                  <el-option label="低" value="low" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="档案状态" prop="status">
                <el-radio-group v-model="formData.status" class="material-form__status-options">
                  <el-radio :value="0">启用，可用于后续业务</el-radio>
                  <el-radio :value="1">停用，停止后续选用</el-radio>
                </el-radio-group>
              </el-form-item>
            </el-col>
          </el-row>
        </section>

        <section class="material-form__section" aria-labelledby="material-custom-title">
          <div class="material-form__section-heading">
            <div>
              <h3 id="material-custom-title">补充字段</h3>
              <p>按字段名称和内容补充扩展信息即可。</p>
            </div>
          </div>
          <el-form-item class="material-form__custom-fields" prop="customData">
            <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
          </el-form-item>
        </section>
      </el-form>
    </div>
    <template #footer>
      <div class="material-form__footer">
        <span>保存前请核对档案信息与状态。</span>
        <div>
          <el-button @click="requestClose">取消</el-button>
          <el-button
            :disabled="detailLoading || submitLoading || !!formLoadErrorMessage"
            :loading="submitLoading"
            type="primary"
            @click="submitForm"
          >
            保存物料
          </el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'
import {
  ProjectMaterialApi,
  type ProjectMaterialSaveReqVO
} from '@/api/project/material'
import {
  buildMaterialSavePayload,
  createMaterialFormAccessGuard,
  createMaterialFormSession,
  createMaterialSubmitLock,
  runMaterialSaveForSession,
  validateMaterialDecimal
} from './deleteMaterialWithReason.mjs'

defineOptions({ name: 'ProjectMaterialForm' })

type FormType = 'create' | 'update'
type MaterialFormData = Omit<ProjectMaterialSaveReqVO, 'id' | 'taxRate'> & { id?: string; taxRate: string }

const LONG_MAX = '9223372036854775807'
const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const detailLoading = ref(false)
const submitLoading = ref(false)
const formLoadErrorMessage = ref('')
const formSubmitErrorMessage = ref('')
const formType = ref<FormType>('create')
const materialId = ref<string>()
const taxRateLocked = ref(false)
const formRef = ref<FormInstance>()
const customFieldsValid = ref(true)
const formSession = createMaterialFormSession()
const materialSubmitLock = createMaterialSubmitLock()
const formAccessGuard = createMaterialFormAccessGuard({
  isBusy: () => submitLoading.value,
  onBlocked: () => message.warning('物料档案正在保存，请等待完成后再关闭或打开其他物料')
})

const handleDialogVisibility = (visible: boolean) => {
  if (!visible) {
    formSession.startSession()
    detailLoading.value = false
    submitLoading.value = false
    formLoadErrorMessage.value = ''
    formSubmitErrorMessage.value = ''
    materialId.value = undefined
  }
  dialogVisible.value = visible
}

const closeDialog = () => handleDialogVisibility(false)
const requestClose = () => formAccessGuard.requestClose(closeDialog)
const handleBeforeClose = (done: () => void) => {
  formAccessGuard.requestClose(done)
}

const createEmptyForm = (): MaterialFormData => ({
  id: undefined,
  materialCode: '',
  materialName: '',
  specModel: '',
  unit: '',
  safeStock: '0.0000',
  maxStock: '0.0000',
  currentStock: '0.0000',
  availableStock: '0.0000',
  referencePrice: '0.00',
  taxRate: '0',
  warningLevel: undefined,
  status: 0,
  customData: {}
})

const formData = ref<MaterialFormData>(createEmptyForm())
const createDecimalValidator = (scale: number, label: string) =>
  (_rule: unknown, value: unknown, callback: (error?: Error) => void) => {
    if (validateMaterialDecimal(value, scale)) {
      callback()
      return
    }
    callback(new Error(`${label}数值过大或格式不正确，最多保留 ${scale} 位小数`))
  }
const formRules = reactive<FormRules>({
  materialCode: [{ required: true, message: '物料编码不能为空', trigger: 'blur' }],
  materialName: [{ required: true, message: '物料名称不能为空', trigger: 'blur' }],
  unit: [{ required: true, message: '计量单位不能为空', trigger: 'blur' }],
  safeStock: [{ validator: createDecimalValidator(4, '安全库存'), trigger: 'blur' }],
  maxStock: [{ validator: createDecimalValidator(4, '最大库存'), trigger: 'blur' }],
  referencePrice: [{ validator: createDecimalValidator(2, '参考单价'), trigger: 'blur' }],
  status: [{ required: true, message: '状态不能为空', trigger: 'change' }]
})

const resetForm = () => {
  formData.value = createEmptyForm()
  taxRateLocked.value = false
  customFieldsValid.value = true
  formLoadErrorMessage.value = ''
  formSubmitErrorMessage.value = ''
  materialId.value = undefined
  formRef.value?.resetFields()
}

const loadDetail = async (sessionId: number, id: string) => {
  detailLoading.value = true
  formLoadErrorMessage.value = ''
  formSubmitErrorMessage.value = ''
  try {
    const data = await ProjectMaterialApi.getMaterial(id)
    if (!formSession.isCurrent(sessionId)) return
    const responseId = normalizePositiveLong(data.id)
    if (!responseId) throw new Error('物料档案详情返回了无效的物料 ID')
    materialId.value = responseId
    taxRateLocked.value = isTaxRateLocked(data.taxRate)
    const { netReferencePrice, ...editableData } = data
    formData.value = {
      ...editableData,
      id: responseId,
      safeStock: data.safeStock == null ? '' : String(data.safeStock),
      maxStock: data.maxStock == null ? '' : String(data.maxStock),
      currentStock: data.currentStock == null ? '' : String(data.currentStock),
      availableStock: data.availableStock == null ? '' : String(data.availableStock),
      referencePrice: data.referencePrice == null ? '' : String(data.referencePrice),
      taxRate: taxRateText(data.taxRate),
      customData: data.customData ? { ...data.customData } : {}
    }
  } catch (error) {
    if (formSession.isCurrent(sessionId)) {
      formLoadErrorMessage.value = error instanceof Error ? error.message : '物料档案未加载，请重新加载。'
    }
  } finally {
    if (formSession.isCurrent(sessionId)) detailLoading.value = false
  }
}

const open = async (type: FormType, id?: string) => {
  if (!formAccessGuard.ensureIdle()) return
  const openSessionId = formSession.startSession()
  detailLoading.value = false
  resetForm()
  formType.value = type
  dialogTitle.value = type === 'create' ? '新增物料' : '编辑物料'
  dialogVisible.value = true

  if (type === 'update') {
    const normalizedId = normalizePositiveLong(id)
    if (!normalizedId) {
      formLoadErrorMessage.value = '缺少有效的物料 ID'
      return
    }
    materialId.value = normalizedId
    await loadDetail(openSessionId, normalizedId)
  }
}

const retryLoad = () => {
  if (formType.value !== 'update' || !materialId.value) return
  void loadDetail(formSession.currentSession(), materialId.value)
}

defineExpose({ open })

const emit = defineEmits<{ success: [] }>()

const submitForm = async () => {
  if (detailLoading.value || submitLoading.value) return
  const rateError = taxRateError(formData.value.taxRate)
  if (rateError) {
    message.warning(`物料档案保存失败：${rateError}`)
    return
  }
  if (!customFieldsValid.value) {
    message.warning('请先修正补充字段中的空名称或重复名称')
    return
  }
  await materialSubmitLock.run(async () => {
    const submitSessionId = formSession.currentSession()
    submitLoading.value = true
    formSubmitErrorMessage.value = ''
    try {
      await formRef.value?.validate()
      if (!formSession.isCurrent(submitSessionId)) return
      const submittingFormType = formType.value
      const data = buildMaterialSavePayload(formData.value) as ProjectMaterialSaveReqVO
      data.taxRate = formData.value.taxRate.trim() || '0'
      await runMaterialSaveForSession({
        formSession,
        sessionId: submitSessionId,
        save: async () => {
          if (submittingFormType === 'create') {
            const createdId = await ProjectMaterialApi.createMaterial(data)
            if (!normalizePositiveLong(createdId)) throw new Error('物料档案创建未返回有效的物料 ID')
          } else {
            if (!materialId.value) throw new Error('缺少有效的物料 ID')
            data.id = materialId.value
            const updated = await ProjectMaterialApi.updateMaterial(data)
            if (updated !== true) throw new Error('物料档案更新未成功')
          }
        },
        onCurrentSuccess: async () => {
          message.success(
            submittingFormType === 'create' ? '物料档案已新增' : '物料档案已更新'
          )
          emit('success')
          closeDialog()
        }
      })
    } catch (error) {
      if (formSession.isCurrent(submitSessionId)) {
        formSubmitErrorMessage.value = error instanceof Error ? error.message : '物料档案保存失败，当前输入已保留。'
      }
    } finally {
      if (formSession.isCurrent(submitSessionId)) submitLoading.value = false
    }
  })
}

</script>

<style scoped>
.material-form {
  display: grid;
  gap: 16px;
  color: var(--ui-text);
}

.material-form__hero,
.material-form__section {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.material-form__hero {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 16px;
  align-items: center;
  padding: 18px 20px;
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface) 62%);
}

.material-form__hero-icon {
  display: grid;
  width: 46px;
  height: 46px;
  place-items: center;
  border: 1px solid rgb(200 138 36 / 24%);
  border-radius: 14px;
  background: var(--ui-surface);
  color: var(--ui-gold-700);
  font-size: 24px;
}

.material-form__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.material-form__hero h2,
.material-form__section-heading h3 {
  margin: 0;
  color: var(--ui-navy-950);
}

.material-form__hero h2 {
  margin-top: 4px;
  font-size: 21px;
}

.material-form__hero p,
.material-form__section-heading p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.material-form__status-note {
  display: grid;
  min-width: 112px;
  gap: 5px;
  padding-left: 18px;
  border-left: 1px solid var(--ui-border);
  text-align: right;
}

.material-form__status-note span,
.material-form__section-heading > span,
.material-form__footer > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.material-form__status-note strong {
  color: var(--ui-success);
  font-size: 15px;
}

.material-form__state {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
  border: 1px solid rgb(227 73 73 / 28%);
  border-left: 4px solid var(--ui-danger);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  color: var(--ui-danger);
}

.material-form__state strong,
.material-form__state p {
  margin: 0;
}

.material-form__state p {
  margin-top: 3px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.material-form__section {
  padding: 18px 20px 4px;
}

.material-form__section-heading {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.material-form__section-heading h3 {
  font-size: 16px;
}

.material-form__section :deep(.el-form-item__label) {
  color: var(--ui-text);
  font-weight: 600;
}

.material-form__section :deep(.el-input),
.material-form__section :deep(.el-select) {
  width: 100%;
}

.material-form__status-options {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
}

.material-form__custom-fields :deep(.el-form-item__content) {
  display: block;
}

.material-form__footer {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.material-form :deep(.el-input__wrapper:focus-within),
.material-form :deep(.el-select__wrapper:focus-within),
.material-form :deep(.el-button:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 20%);
  outline-offset: 2px;
}

@media (max-width: 700px) {
  .material-form__hero {
    grid-template-columns: auto minmax(0, 1fr);
  }

  .material-form__status-note {
    grid-column: 1 / -1;
    padding: 12px 0 0;
    border-top: 1px solid var(--ui-border);
    border-left: 0;
    text-align: left;
  }

  .material-form__section-heading,
  .material-form__footer,
  .material-form__state {
    align-items: flex-start;
    flex-direction: column;
  }

  .material-form__state {
    display: flex;
  }

  .material-form__footer > div {
    align-self: flex-end;
  }
}

@media (prefers-reduced-motion: reduce) {
  .material-form,
  .material-form :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
