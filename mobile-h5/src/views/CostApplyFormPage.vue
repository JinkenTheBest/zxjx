<template>
  <main class="page page-with-nav cost-form-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="费用申请" class="form-nav" @click-left="goBack(router)">
      <template #right><span class="draft-state">草稿</span></template>
    </van-nav-bar>

    <section class="workflow-progress" aria-label="费用申请流程">
      <div class="workflow-step is-active"><span>1</span><strong>填写申请</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>2</span><strong>确认信息</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>3</span><strong>提交审批</strong></div>
    </section>

    <section class="page-intro" aria-labelledby="cost-form-title">
      <div class="intro-icon" aria-hidden="true"><van-icon name="gold-coin-o" /></div>
      <div>
        <h1 id="cost-form-title">新建费用申请</h1>
        <p>先保存草稿，再到“我的申请”核对并提交审批。</p>
      </div>
    </section>

    <section v-if="!canCreate" class="permission-empty" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <strong>暂无费用申请创建权限</strong>
      <span>如需办理，请联系管理员开通对应权限。</span>
    </section>

    <van-form v-else ref="formElement" class="apply-form" @submit="submit">
      <section class="mobile-section-card" aria-labelledby="cost-basic-title">
        <header class="section-heading">
          <span class="section-icon" aria-hidden="true"><van-icon name="notes-o" /></span>
          <div>
            <h2 id="cost-basic-title">申请信息</h2>
            <p>带 * 的项目为必填项</p>
          </div>
        </header>

        <div class="identity-strip">
          <span>申请人 / 所属部门</span>
          <strong>由当前登录账号自动确定</strong>
        </div>

        <div class="field-stack">
          <van-field
            id="cost-apply-applyNo"
            data-accessibility-field="applyNo"
            v-model.trim="form.applyNo"
            label="单据号"
            placeholder="例如：FY-2026-001"
            required
            :error-message="fieldErrors.applyNo"
            :aria-invalid="fieldErrors.applyNo ? 'true' : undefined"
          />
          <ProjectSelectField
            id="cost-apply-projectId"
            data-accessibility-field="projectId"
            v-model="form.projectId"
            label="项目"
            placeholder="请选择或检索项目"
            required
            :error-message="fieldErrors.projectId"
            :aria-invalid="fieldErrors.projectId ? 'true' : undefined"
          />
          <van-field
            id="cost-apply-costType"
            data-accessibility-field="costType"
            v-model.trim="form.costType"
            label="费用类型"
            placeholder="例如：运输费"
            required
            :error-message="fieldErrors.costType"
            :aria-invalid="fieldErrors.costType ? 'true' : undefined"
          />
          <van-field
            id="cost-apply-occurDate"
            data-accessibility-field="occurDate"
            v-model="form.occurDate"
            label="发生日期"
            type="date"
            required
            :error-message="fieldErrors.occurDate"
            :aria-invalid="fieldErrors.occurDate ? 'true' : undefined"
          />
        </div>
      </section>

      <section class="mobile-section-card" aria-labelledby="cost-detail-title">
        <header class="section-heading">
          <span class="section-icon is-gold" aria-hidden="true"><van-icon name="balance-list-o" /></span>
          <div>
            <h2 id="cost-detail-title">费用明细</h2>
            <p>金额最多保留两位小数</p>
          </div>
        </header>
        <div class="amount-field">
          <van-field
            id="cost-apply-amount"
            data-accessibility-field="amount"
            v-model="form.amount"
            label="金额（元）"
            type="text"
            inputmode="decimal"
            placeholder="0.00"
            required
            :error-message="fieldErrors.amount"
            :aria-invalid="fieldErrors.amount ? 'true' : undefined"
          />
          <div class="amount-preview" aria-live="polite">
            <span>本次申请金额</span>
            <strong>{{ amountPreview }}</strong>
          </div>
        </div>
        <van-field
          v-model="form.description"
          label="费用说明"
          type="textarea"
          rows="4"
          maxlength="300"
          show-word-limit
          placeholder="填写费用用途、发生原因和必要说明"
        />
      </section>

      <CustomFieldsEditor
        ref="customFieldsEditor"
        v-model="form.customData"
        class="custom-data-editor"
      />

      <div v-if="submitError" class="submit-error" role="alert">
        <div>
          <strong>{{ saved ? '草稿已保存' : '草稿保存失败' }}</strong>
          <p data-test="submit-error">{{ submitError }}</p>
        </div>
        <button type="button" data-test="submit-retry" :disabled="submitting" @click="submit">{{ saved ? '重试返回' : '重试保存' }}</button>
      </div>

      <footer class="fixed-action-bar" aria-label="费用申请操作">
        <van-button block native-type="button" class="secondary-action" :disabled="submitting" @click="goBack(router)">
          取消
        </van-button>
        <van-button block native-type="submit" class="primary-action submit-button" :loading="submitting" :disabled="submitting">
          {{ saved ? '返回申请列表' : '保存草稿' }}
        </van-button>
      </footer>
    </van-form>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'

import { createCostApply } from '@/api/mobileApply'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import { hasStoredPermission } from '@/utils/permissions'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

const router = useRouter()
const formElement = ref<{ $el?: HTMLElement } | null>(null)
const canCreate = hasStoredPermission('project:cost-apply:create')
const submitting = ref(false)
const saved = ref(false)
const submitError = ref('')
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const fieldErrors = reactive({
  applyNo: '',
  projectId: '',
  costType: '',
  amount: '',
  occurDate: ''
})
const form = reactive({
  applyNo: '',
  projectId: '',
  costType: '',
  amount: '',
  occurDate: '',
  description: '',
  customData: {} as Record<string, unknown>
})

const syncFieldAccessibility = () => {
  const root = formElement.value?.$el
  if (!root) return
  Object.entries(fieldErrors).forEach(([name, error]) => {
    const field = root.querySelector(`[data-accessibility-field="${name}"]`)
    const input = field?.querySelector('.van-field__control')
    if (!(input instanceof HTMLInputElement || input instanceof HTMLTextAreaElement)) return
    const inputId = `cost-apply-${name}`
    const errorId = `${inputId}-error`
    const errorElement = field?.querySelector('.van-field__error-message')
    if (error && errorElement instanceof HTMLElement) {
      errorElement.id = errorId
      input.setAttribute('aria-invalid', 'true')
      input.setAttribute('aria-describedby', errorId)
    } else {
      input.removeAttribute('aria-invalid')
      input.removeAttribute('aria-describedby')
      errorElement?.removeAttribute('id')
    }
  })
}

watch(fieldErrors, syncFieldAccessibility, { deep: true, flush: 'post' })

const returnToList = async () => {
  submitting.value = true
  submitError.value = ''
  try {
    await router.replace('/applies')
  } catch {
    submitError.value = '草稿已保存，返回列表失败，请重试返回，无需重复保存'
  } finally {
    submitting.value = false
  }
}

const submit = async () => {
  if (submitting.value) return
  if (saved.value) {
    await returnToList()
    return
  }
  Object.keys(fieldErrors).forEach((field) => {
    fieldErrors[field as keyof typeof fieldErrors] = ''
  })
  submitError.value = ''
  const applyNo = form.applyNo.trim()
  const projectId = normalizeProjectId(form.projectId)
  const costType = form.costType.trim()
  const amount = normalizeAmount(form.amount)
  if (!applyNo) fieldErrors.applyNo = '请输入单据号'
  if (!projectId) {
    fieldErrors.projectId = '请选择项目'
  }
  if (!costType) fieldErrors.costType = '请输入费用类型'
  fieldErrors.amount = getAmountError(form.amount)
  if (!isValidDate(form.occurDate)) fieldErrors.occurDate = '请输入有效发生日期'
  if (Object.values(fieldErrors).some(Boolean)) return
  if (!projectId || !amount) return
  if (customFieldsEditor.value?.validate() !== true) return
  const customData = Object.keys(form.customData).length ? form.customData : undefined
  submitting.value = true
  try {
    await createCostApply({
      applyNo,
      projectId,
      costType,
      amount,
      occurDate: form.occurDate,
      description: form.description,
      ...(customData ? { customData } : {})
    })
    saved.value = true
  } catch (error) {
    submitError.value = error instanceof Error && error.message
      ? error.message
      : '保存失败，请稍后重试'
    return
  } finally {
    submitting.value = false
  }
  showSuccessToast('费用申请已保存')
  await returnToList()
}

const isValidDate = (value: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const parsed = new Date(`${value}T00:00:00Z`)
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value
}

const normalizeProjectId = (value: string) => {
  const normalized = value.trim()
  if (!/^\d+$/.test(normalized)) return null
  const withoutLeadingZeroes = normalized.replace(/^0+/, '')
  if (!withoutLeadingZeroes || withoutLeadingZeroes.length > 19) return null
  if (
    withoutLeadingZeroes.length === 19 &&
    withoutLeadingZeroes > '9223372036854775807'
  ) return null
  return withoutLeadingZeroes
}

const normalizeAmount = (value: string) => {
  const normalized = value.trim()
  const match = /^(\d+)(?:\.(\d{1,2}))?$/.exec(normalized)
  if (!match) return null
  const integerPart = match[1].replace(/^0+/, '') || '0'
  const fractionPart = match[2] || ''
  if (integerPart.length > 16) return null
  if (integerPart === '0' && !/[1-9]/.test(fractionPart)) return null
  return fractionPart ? `${integerPart}.${fractionPart}` : integerPart
}

const getAmountError = (value: string) => {
  const normalized = value.trim()
  if (!normalized) return '请输入金额'
  if (normalizeAmount(normalized)) return ''
  if (/^\d+\.\d{3,}$/.test(normalized)) return '金额最多保留两位小数'
  if (/^\d+(?:\.\d{1,2})?$/.test(normalized)) {
    const integerPart = normalized.split('.')[0].replace(/^0+/, '')
    if (integerPart.length > 16) return '金额整数部分最多 16 位'
    return '金额必须大于 0'
  }
  return '请输入大于 0 的有效金额，最多两位小数'
}

const amountPreview = computed(() => {
  if (!form.amount.trim()) return '¥ 0'
  const amount = normalizeAmount(form.amount)
  if (!amount) return '—'
  return `¥ ${formatDisplayNumber(amount)}`
})

watch(() => form.amount, (value) => {
  fieldErrors.amount = getAmountError(value)
})
</script>

<style scoped>
.cost-form-page {
  padding: calc(64px + env(safe-area-inset-top)) 12px calc(104px + env(safe-area-inset-bottom));
  background:
    radial-gradient(circle at 100% 0, rgb(40 120 232 / 8%), transparent 28%),
    var(--ui-canvas);
}

.form-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
  backdrop-filter: blur(14px);
}

.form-nav :deep(.van-nav-bar__title) {
  color: var(--ui-navy-950);
  font-size: 18px;
  font-weight: 700;
}

.form-nav :deep(.van-icon) {
  color: var(--ui-navy-950);
  font-size: 22px;
}

.draft-state {
  color: var(--ui-gold-700);
  font-size: 14px;
  font-weight: 700;
}

.workflow-progress {
  display: grid;
  grid-template-columns: auto 1fr auto 1fr auto;
  align-items: start;
  gap: 7px;
  margin: 4px 2px 12px;
  padding: 12px 8px 4px;
}

.workflow-step {
  display: grid;
  justify-items: center;
  gap: 6px;
  min-width: 64px;
  color: var(--ui-text-disabled);
  font-size: 12px;
}

.workflow-step span {
  display: grid;
  width: 28px;
  height: 28px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: #aeb9ca;
  font: 700 14px/1 var(--ui-font-number);
}

.workflow-step.is-active {
  color: var(--ui-gold-700);
}

.workflow-step.is-active span {
  background: linear-gradient(135deg, var(--ui-gold-600), var(--ui-gold-700));
  box-shadow: 0 5px 12px rgb(185 119 18 / 22%);
}

.workflow-line {
  height: 2px;
  margin-top: 13px;
  background: linear-gradient(90deg, var(--ui-gold-600), var(--ui-border));
}

.page-intro,
.mobile-section-card,
.permission-empty,
.submit-error {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.page-intro {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  padding: 14px 16px;
}

.intro-icon,
.section-icon {
  display: grid;
  flex: 0 0 auto;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 13px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 23px;
}

.page-intro h1,
.section-heading h2 {
  margin: 0;
  color: var(--ui-navy-950);
}

.page-intro h1 {
  font-size: 19px;
  line-height: 1.35;
}

.page-intro p,
.section-heading p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.apply-form {
  display: grid;
  gap: 12px;
}

.mobile-section-card {
  overflow: hidden;
  padding: 14px;
}

.section-heading {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.section-heading h2 {
  font-size: 16px;
}

.section-icon {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  font-size: 19px;
}

.section-icon.is-gold {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.identity-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  padding: 11px 12px;
  border: 1px solid rgb(40 120 232 / 14%);
  border-radius: var(--ui-radius-sm);
  background: #f5f8fd;
}

.identity-strip span,
.identity-strip strong {
  font-size: 12px;
  line-height: 1.45;
}

.identity-strip span {
  color: var(--ui-text-secondary);
}

.identity-strip strong {
  color: var(--ui-navy-800);
  text-align: right;
}

.field-stack {
  display: grid;
}

.mobile-section-card :deep(.van-cell) {
  min-height: 54px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ui-border);
  background: transparent;
}

.mobile-section-card :deep(.van-cell:last-child) {
  border-bottom: 0;
}

.mobile-section-card :deep(.van-field__label) {
  width: 94px;
  color: var(--ui-text);
  font-size: 14px;
  font-weight: 600;
}

.mobile-section-card :deep(.van-field__control) {
  min-height: 28px;
  color: var(--ui-navy-950);
  font-size: 15px;
}

.amount-field {
  overflow: hidden;
  border: 1px solid rgb(40 120 232 / 22%);
  border-radius: var(--ui-radius-md);
  background: #f8fbff;
}

.amount-field :deep(.van-cell) {
  padding-right: 12px;
  padding-left: 12px;
}

.amount-preview {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-top: 1px dashed rgb(40 120 232 / 24%);
}

.amount-preview span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.amount-preview strong {
  min-width: 0;
  color: var(--ui-blue-600);
  font: 700 22px/1.2 var(--ui-font-number);
  overflow-wrap: anywhere;
}

.custom-data-editor {
  border-radius: var(--ui-radius-lg);
  box-shadow: var(--ui-shadow-card);
}

.permission-empty {
  display: grid;
  justify-items: center;
  gap: 8px;
  padding: 32px 18px;
  color: var(--ui-text-secondary);
  text-align: center;
}

.permission-empty :deep(.van-icon) {
  color: var(--ui-warning);
  font-size: 30px;
}

.permission-empty strong {
  color: var(--ui-text);
  font-size: 16px;
}

.permission-empty span {
  font-size: 13px;
}

.submit-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 13px 14px;
  border-color: rgb(227 73 73 / 28%);
  background: #fff7f7;
  color: var(--ui-danger);
}

.submit-error strong,
.submit-error p {
  margin: 0;
}

.submit-error strong {
  font-size: 14px;
}

.submit-error p {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.45;
}

.submit-error button {
  flex: 0 0 auto;
  min-height: 44px;
  padding: 0 13px;
  border: 1px solid currentColor;
  border-radius: var(--ui-radius-sm);
  color: inherit;
  background: #fff;
  font: 700 13px/1 var(--ui-font-body);
}

.fixed-action-bar {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 20;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.35fr);
  gap: 10px;
  padding: 10px 12px calc(10px + env(safe-area-inset-bottom));
  border-top: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
  box-shadow: 0 -8px 24px rgb(14 42 82 / 9%);
  backdrop-filter: blur(14px);
}

.fixed-action-bar :deep(.van-button) {
  min-height: 50px;
  border-radius: 9px;
}

.submit-button {
  margin: 0;
}

@media (min-width: 410px) {
  .cost-form-page {
    padding-right: 16px;
    padding-left: 16px;
  }

  .fixed-action-bar {
    right: 50%;
    left: auto;
    width: min(100%, 520px);
    transform: translateX(50%);
  }
}

@media (max-width: 359px) {
  .workflow-step {
    min-width: 56px;
  }

  .identity-strip,
  .submit-error {
    align-items: flex-start;
    flex-direction: column;
  }

  .identity-strip strong {
    text-align: left;
  }

  .submit-error button {
    width: 100%;
  }
}

@media (prefers-reduced-motion: reduce) {
  .workflow-step span,
  .fixed-action-bar {
    transition: none;
  }
}
</style>
