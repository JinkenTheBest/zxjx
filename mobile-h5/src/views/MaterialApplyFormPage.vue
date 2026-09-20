<template>
  <main class="page page-with-nav material-form-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow :title="isEditMode ? '编辑领料申请' : '领料申请'" class="form-nav" @click-left="goBack(router)">
      <template #right><span class="draft-state">草稿</span></template>
    </van-nav-bar>

    <section class="workflow-progress" aria-label="领料申请流程">
      <div class="workflow-step is-active"><span>1</span><strong>填写申请</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>2</span><strong>确认明细</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>3</span><strong>提交审批</strong></div>
    </section>

    <section class="page-intro" aria-labelledby="material-form-title">
      <div class="intro-icon" aria-hidden="true"><van-icon name="shopping-cart-o" /></div>
      <div>
        <h1 id="material-form-title">{{ isEditMode ? '编辑领料草稿' : '新建领料申请' }}</h1>
        <p>逐项选择物料并填写数量，参考单价自动带入，保存后再提交审批。</p>
      </div>
    </section>

    <van-loading v-if="detailLoading" class="page-loading" color="#2878e8" vertical>读取领料草稿</van-loading>

    <section v-else-if="detailLoadError" class="failure-card" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <div>
        <strong>领料草稿加载失败</strong>
        <p>{{ detailLoadError }}</p>
      </div>
      <button type="button" :disabled="detailLoading" @click="retryLoadEdit">重新加载</button>
    </section>

    <section v-else-if="!canUseForm" class="permission-empty" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <strong>暂无领料申请{{ isEditMode ? '编辑' : '创建' }}权限</strong>
      <span>如需办理，请联系管理员开通对应权限。</span>
    </section>

    <van-form v-else ref="formElement" class="apply-form" @submit="submit">
      <section class="mobile-section-card" aria-labelledby="material-basic-title">
        <header class="section-heading">
          <span class="section-icon" aria-hidden="true"><van-icon name="notes-o" /></span>
          <div>
            <h2 id="material-basic-title">申请信息</h2>
            <p>申请人和部门由当前登录账号自动确定</p>
          </div>
        </header>
        <div class="identity-strip">
          <span>申请身份</span>
          <strong>当前登录账号</strong>
        </div>
        <van-field
          id="material-apply-requisitionNo"
          v-model.trim="form.requisitionNo"
          data-accessibility-field="requisitionNo"
          label="单据号"
          placeholder="例如：LL-2026-001"
          required
          :error-message="fieldErrors.requisitionNo"
        />
        <ProjectSelectField
          id="material-apply-projectId"
          v-model="form.projectId"
          data-accessibility-field="projectId"
          label="项目"
          placeholder="请选择或检索项目"
          required
          :error-message="fieldErrors.projectId"
        />
        <van-field
          v-model="form.reason"
          label="领料原因"
          type="textarea"
          rows="3"
          maxlength="500"
          show-word-limit
          placeholder="填写材料用途和领料原因"
        />
      </section>

      <section class="mobile-section-card material-items-card" aria-labelledby="material-items-title">
        <header class="section-heading items-heading">
          <span class="section-icon is-gold" aria-hidden="true"><van-icon name="records-o" /></span>
          <div>
            <h2 id="material-items-title">物料明细</h2>
            <p>数量最多 4 位小数，单价最多 2 位小数</p>
          </div>
          <button type="button" class="add-item-button" @click="addItem">
            <van-icon name="plus" aria-hidden="true" /> 新增
          </button>
        </header>

        <article v-for="(item, index) in form.items" :key="index" class="line-item">
          <div class="line-item-heading">
            <div>
              <span>物料 {{ index + 1 }}</span>
              <strong>{{ item.materialId ? '已选择' : '待选择' }}</strong>
            </div>
            <button
              v-if="form.items.length > 1"
              type="button"
              class="remove-item-button"
              :aria-label="`删除物料明细${index + 1}`"
              @click="removeItem(index)"
            ><van-icon name="delete-o" aria-hidden="true" /></button>
          </div>
          <MaterialSelectField
            :id="`material-apply-item-${index}-materialId`"
            v-model="item.materialId"
            :data-accessibility-field="`materialId-${index}`"
            required
            :error-message="fieldErrors[`materialId-${index}`]"
            @select="item.unitPrice = $event.referencePrice ?? ''"
          />
          <div class="quantity-grid">
            <van-field
              :id="`material-apply-item-${index}-qty`"
              v-model="item.qty"
              :data-accessibility-field="`qty-${index}`"
              label="数量"
              type="text"
              inputmode="decimal"
              placeholder="0"
              required
              :error-message="fieldErrors[`qty-${index}`]"
            />
            <van-field
              :model-value="displayUnitPrice(item.unitPrice)"
              :data-accessibility-field="`unitPrice-${index}`"
              label="参考单价"
              type="text"
              readonly
              :placeholder="item.materialId ? '暂无参考价' : '选择物料后带入'"
              :error-message="fieldErrors[`unitPrice-${index}`]"
            />
          </div>
          <div class="item-amount" :data-test="`item-amount-${index}`">
            <span>明细小计</span>
            <strong>{{ calculateAmount(item) === '-' ? '待计算' : `¥ ${formatDisplayNumber(calculateAmount(item))}` }}</strong>
          </div>
          <van-field v-model="item.remark" label="明细备注" placeholder="可选" />
        </article>
      </section>

      <section class="summary-card" aria-label="领料金额汇总">
        <header>
          <van-icon name="balance-o" aria-hidden="true" />
          <strong>金额汇总</strong>
        </header>
        <div class="summary-grid">
          <div><span>物料种类</span><strong>{{ form.items.length }} 项</strong></div>
          <div><span>预计总金额</span><strong>{{ materialSummaryAmount }}</strong></div>
        </div>
        <p>金额为参考价格计算，最终成本以实际库存出库为准。</p>
      </section>

      <CustomFieldsEditor
        ref="customFieldsEditor"
        v-model="form.customData"
        class="custom-data-editor"
      />

      <div v-if="submitError" class="submit-error" role="alert">
        <div>
          <strong>草稿保存失败</strong>
          <p data-test="submit-error">{{ submitError }}</p>
        </div>
        <button type="button" data-test="submit-retry" :disabled="submitting" @click="retrySubmit">重试保存</button>
      </div>

      <footer class="fixed-action-bar" aria-label="领料申请操作">
        <van-button block native-type="button" class="secondary-action" :disabled="submitting" @click="goBack(router)">
          取消
        </van-button>
        <van-button block native-type="submit" class="primary-action submit-button" :loading="submitting" :disabled="submitting">
          {{ isEditMode ? '保存修改' : '保存草稿' }}
        </van-button>
      </footer>
    </van-form>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import MaterialSelectField from '@/components/MaterialSelectField.vue'

import {
  createMaterialRequisition,
  getMaterialRequisition,
  updateMaterialRequisition,
  type MaterialRequisition
} from '@/api/mobileApply'
import { normalizeLongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import { hasStoredPermission } from '@/utils/permissions'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

const route = useRoute()
const router = useRouter()
const canCreate = hasStoredPermission('project:material-requisition:create')
const canUpdate = hasStoredPermission('project:material-requisition:update')
const rawEditId = computed(() => {
  const value = route.query.id
  return Array.isArray(value) ? value[0] : value
})
const isEditMode = computed(() => rawEditId.value !== undefined && rawEditId.value !== null && String(rawEditId.value).trim() !== '')
const editingId = computed(() => isEditMode.value ? normalizeLongId(rawEditId.value) : null)
const canUseForm = computed(() => isEditMode.value ? canUpdate : canCreate)
const submitting = ref(false)
const submitAttempted = ref(false)
const submitError = ref('')
const detailLoading = ref(false)
const detailLoadError = ref('')
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const formElement = ref<{ $el?: HTMLElement } | null>(null)
const fieldErrors = reactive<Record<string, string>>({
  requisitionNo: '',
  projectId: '',
  'materialId-0': '',
  'qty-0': ''
})
const form = reactive({
  requisitionNo: '',
  projectId: '',
  reason: '',
  items: [
    {
      materialId: '',
      qty: '',
      unitPrice: '',
      remark: ''
    }
  ],
  customData: {} as Record<string, unknown>
})

const resetItemErrors = () => {
  Object.keys(fieldErrors).forEach((field) => delete fieldErrors[field])
  fieldErrors.requisitionNo = ''
  fieldErrors.projectId = ''
  form.items.forEach((_, index) => {
    fieldErrors[`materialId-${index}`] = ''
    fieldErrors[`qty-${index}`] = ''
    fieldErrors[`unitPrice-${index}`] = ''
  })
}

const fillEditForm = (value: MaterialRequisition) => {
  form.requisitionNo = value.requisitionNo || ''
  form.projectId = String(value.projectId || '')
  form.reason = value.reason || ''
  form.customData = { ...(value.customData || {}) }
  form.items = value.items?.length
    ? value.items.map((item) => ({
      materialId: String(item.materialId || ''),
      qty: String(item.qty || ''),
      unitPrice: item.unitPrice == null ? '' : String(item.unitPrice),
      remark: item.remark || ''
    }))
    : [{ materialId: '', qty: '', unitPrice: '', remark: '' }]
  resetItemErrors()
}

const loadEditDraft = async () => {
  if (!isEditMode.value) return
  const id = editingId.value
  if (!id) {
    detailLoadError.value = '领料申请 ID 无效，请返回列表重新选择'
    return
  }
  detailLoading.value = true
  detailLoadError.value = ''
  try {
    const detail = await getMaterialRequisition(id)
    if (detail.approvalStatus !== 'draft') {
      throw new Error('仅草稿状态的领料申请可以编辑')
    }
    fillEditForm(detail)
  } catch (error) {
    detailLoadError.value = error instanceof Error && error.message
      ? error.message
      : '领料草稿加载失败，请重试'
  } finally {
    detailLoading.value = false
  }
}

const retryLoadEdit = () => {
  if (!detailLoading.value) void loadEditDraft()
}

const syncFieldAccessibility = () => {
  const root = formElement.value?.$el
  if (!root) return

  root.querySelectorAll<HTMLElement>('[data-accessibility-field]').forEach((field) => {
    const name = field.dataset.accessibilityField
    if (!name) return
    const input = field.querySelector('.van-field__control')
    if (!(input instanceof HTMLInputElement || input instanceof HTMLTextAreaElement)) return

    const errorId = `${input.id}-error`
    const errorElement = field.querySelector('.van-field__error-message')
    const error = fieldErrors[name]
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
watch(
  [
    () => form.requisitionNo,
    () => form.projectId,
    () => form.items.map((item) => item.materialId),
    () => form.items.map((item) => item.qty)
  ],
  ([requisitionNo, projectId, materialIds, quantities]) => {
    if (requisitionNo.trim()) fieldErrors.requisitionNo = ''
    if (normalizeLongId(projectId)) fieldErrors.projectId = ''
    materialIds.forEach((materialId, index) => {
      if (normalizeLongId(materialId)) fieldErrors[`materialId-${index}`] = ''
    })
    quantities.forEach((quantity, index) => {
      if (normalizeDecimal(quantity, 4, true)) fieldErrors[`qty-${index}`] = ''
    })
  },
  { flush: 'post' }
)

const addItem = () => {
  const index = form.items.length
  form.items.push({ materialId: '', qty: '', unitPrice: '', remark: '' })
  fieldErrors[`materialId-${index}`] = ''
  fieldErrors[`qty-${index}`] = ''
  fieldErrors[`unitPrice-${index}`] = ''
}

const removeItem = (index: number) => {
  form.items.splice(index, 1)
  const nextErrors: Record<string, string> = {
    requisitionNo: fieldErrors.requisitionNo || '',
    projectId: fieldErrors.projectId || ''
  }
  form.items.forEach((_, nextIndex) => {
    const previousIndex = nextIndex >= index ? nextIndex + 1 : nextIndex
    nextErrors[`materialId-${nextIndex}`] = fieldErrors[`materialId-${previousIndex}`] || ''
    nextErrors[`qty-${nextIndex}`] = fieldErrors[`qty-${previousIndex}`] || ''
    nextErrors[`unitPrice-${nextIndex}`] = fieldErrors[`unitPrice-${previousIndex}`] || ''
  })
  Object.keys(fieldErrors).forEach((field) => delete fieldErrors[field])
  Object.assign(fieldErrors, nextErrors)
}

const submit = async () => {
  if (submitting.value || submitAttempted.value) return
  Object.keys(fieldErrors).forEach((field) => {
    fieldErrors[field] = ''
  })
  submitError.value = ''
  const projectId = normalizeLongId(form.projectId)
  const missingHeader = !form.requisitionNo.trim() || !projectId
  if (!form.requisitionNo.trim()) fieldErrors.requisitionNo = '请输入单据号'
  if (!projectId) fieldErrors.projectId = '请选择项目'

  const items = form.items.map((item, index) => {
    const materialId = normalizeLongId(item.materialId)
    const qty = normalizeDecimal(item.qty, 4, true)
    const unitPrice = normalizeDecimal(item.unitPrice, 2, false, true)
    if (!materialId) fieldErrors[`materialId-${index}`] = '请选择物料'
    if (!qty) fieldErrors[`qty-${index}`] = '请输入有效数量（最多 4 位小数）'
    if (item.unitPrice.trim() && unitPrice === null) fieldErrors[`unitPrice-${index}`] = '请输入有效单价（最多 2 位小数）'
    return {
      materialId: materialId || '',
      qty: qty || '',
      ...(unitPrice ? { unitPrice } : {}),
      remark: item.remark
    }
  })
  const invalidItems = items.some((item, index) => !item.materialId || !item.qty || Boolean(fieldErrors[`unitPrice-${index}`]))

  if (missingHeader) {
    await nextTick()
    syncFieldAccessibility()
    showFailToast('请补全单据号和项目')
    return
  }
  if (!projectId) return
  if (invalidItems) {
    await nextTick()
    syncFieldAccessibility()
    showFailToast('请填写有效物料和数量')
    return
  }
  if (customFieldsEditor.value?.validate() !== true) return
  const customData = Object.keys(form.customData).length ? form.customData : undefined
  const payload = {
    requisitionNo: form.requisitionNo.trim(),
    projectId,
    reason: form.reason,
    ...(customData ? { customData } : {}),
    items
  }
  submitAttempted.value = true
  submitting.value = true
  try {
    if (isEditMode.value) {
      const id = editingId.value
      if (!id) throw new Error('领料申请 ID 无效，请返回列表重试')
      await updateMaterialRequisition({ id, ...payload })
      showSuccessToast('领料草稿已更新')
    } else {
      await createMaterialRequisition(payload)
      showSuccessToast('领料申请已保存')
    }
    await router.replace('/applies')
  } catch (error) {
    submitError.value = error instanceof Error && error.message ? error.message : '保存失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

const retrySubmit = () => {
  if (submitting.value) return
  submitAttempted.value = false
  void submit()
}

const normalizeDecimal = (value: string, maxFraction: number, positive: boolean, allowEmpty = false) => {
  const text = value.trim()
  if (!text && allowEmpty) return undefined
  const match = /^(\d+)(?:\.(\d+))?$/.exec(text)
  if (!match || (match[2] || '').length > maxFraction) return null
  const integerPart = match[1].replace(/^0+/, '') || '0'
  const fractionPart = match[2] || ''
  if (positive && integerPart === '0' && !/[1-9]/.test(fractionPart)) return null
  return fractionPart ? `${integerPart}.${fractionPart}` : integerPart
}

const incrementDigits = (value: string) => {
  const digits = value.split('')
  for (let index = digits.length - 1; index >= 0; index -= 1) {
    if (digits[index] !== '9') {
      digits[index] = String.fromCharCode(digits[index].charCodeAt(0) + 1)
      return digits.join('')
    }
    digits[index] = '0'
  }
  return `1${digits.join('')}`
}

const multiplyDecimal = (left: string, right: string) => {
  const leftParts = left.split('.')
  const rightParts = right.split('.')
  const leftDigits = `${leftParts[0]}${leftParts[1] || ''}`
  const rightDigits = `${rightParts[0]}${rightParts[1] || ''}`
  const product = Array.from({ length: leftDigits.length + rightDigits.length }, () => 0)
  for (let leftIndex = leftDigits.length - 1; leftIndex >= 0; leftIndex -= 1) {
    for (let rightIndex = rightDigits.length - 1; rightIndex >= 0; rightIndex -= 1) {
      const productIndex = leftIndex + rightIndex + 1
      product[productIndex] += (leftDigits.charCodeAt(leftIndex) - 48) * (rightDigits.charCodeAt(rightIndex) - 48)
      product[productIndex - 1] += Math.floor(product[productIndex] / 10)
      product[productIndex] %= 10
    }
  }
  let digits = product.join('').replace(/^0+(?=\d)/, '')
  const scale = (leftParts[1] || '').length + (rightParts[1] || '').length
  if (!scale) return `${digits}.00`
  if (digits.length <= scale) digits = digits.padStart(scale + 1, '0')
  const splitAt = digits.length - scale
  const integerPart = digits.slice(0, splitAt)
  const fractionPart = digits.slice(splitAt)
  let rounded = fractionPart.padEnd(2, '0').slice(0, 2)
  if (fractionPart.length > 2 && fractionPart[2] >= '5') {
    const incremented = incrementDigits(`${integerPart}${rounded}`)
    const padded = incremented.padStart(integerPart.length + 2, '0')
    return `${padded.slice(0, -2)}.${padded.slice(-2)}`
  }
  return `${integerPart}.${rounded}`
}

const calculateAmount = (item: { qty: string; unitPrice: string }) => {
  const qty = normalizeDecimal(item.qty, 4, true)
  const unitPrice = normalizeDecimal(item.unitPrice, 2, false, true)
  if (!qty || unitPrice === undefined || unitPrice === null) return '-'
  return multiplyDecimal(qty, unitPrice)
}

const displayUnitPrice = (value: string) => {
  const price = normalizeDecimal(value, 2, false, true)
  if (price == null) return ''
  const [integer, fraction = ''] = price.split('.')
  return `${integer}.${fraction.padEnd(2, '0')}`
}

const addUnsignedIntegers = (left: string, right: string) => {
  let carry = 0
  let result = ''
  let leftIndex = left.length - 1
  let rightIndex = right.length - 1
  while (leftIndex >= 0 || rightIndex >= 0 || carry) {
    const sum = (leftIndex >= 0 ? left.charCodeAt(leftIndex) - 48 : 0)
      + (rightIndex >= 0 ? right.charCodeAt(rightIndex) - 48 : 0)
      + carry
    result = `${sum % 10}${result}`
    carry = Math.floor(sum / 10)
    leftIndex -= 1
    rightIndex -= 1
  }
  return result.replace(/^0+(?=\d)/, '')
}

const materialSummaryAmount = computed(() => {
  let cents = '0'
  let calculatedCount = 0
  form.items.forEach((item) => {
    const amount = calculateAmount(item)
    if (amount === '-') return
    const [integerPart, fractionPart = ''] = amount.split('.')
    cents = addUnsignedIntegers(cents, `${integerPart}${fractionPart.padEnd(2, '0').slice(0, 2)}`)
    calculatedCount += 1
  })
  if (!calculatedCount) return '待计算'
  const padded = cents.padStart(3, '0')
  return `¥ ${formatDisplayNumber(`${padded.slice(0, -2)}.${padded.slice(-2)}`)}`
})

onMounted(() => {
  if (isEditMode.value) void loadEditDraft()
})
</script>

<style scoped>
.material-form-page {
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
.summary-card,
.permission-empty,
.failure-card,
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

.page-loading {
  margin: 64px 0;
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
}

.identity-strip span {
  color: var(--ui-text-secondary);
}

.identity-strip strong {
  color: var(--ui-navy-800);
}

.mobile-section-card :deep(.van-cell) {
  min-height: 54px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ui-border);
  background: transparent;
}

.mobile-section-card :deep(.van-field__label) {
  width: 92px;
  color: var(--ui-text);
  font-size: 14px;
  font-weight: 600;
}

.mobile-section-card :deep(.van-field__control) {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.items-heading {
  align-items: flex-start;
}

.items-heading > div:nth-child(2) {
  min-width: 0;
}

.add-item-button,
.remove-item-button {
  border: 0;
  background: transparent;
  font-family: var(--ui-font-body);
}

.add-item-button {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  gap: 4px;
  margin-left: auto;
  padding: 0 4px;
  color: var(--ui-blue-600);
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.line-item {
  overflow: hidden;
  margin-top: 12px;
  border: 1px solid rgb(40 120 232 / 20%);
  border-radius: var(--ui-radius-md);
  background: #fbfdff;
}

.line-item:first-of-type {
  margin-top: 0;
}

.line-item-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 12px;
  border-bottom: 1px solid rgb(40 120 232 / 14%);
  background: linear-gradient(90deg, rgb(40 120 232 / 8%), transparent);
}

.line-item-heading div {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.line-item-heading span {
  color: var(--ui-blue-600);
  font-size: 13px;
  font-weight: 700;
}

.line-item-heading strong {
  overflow: hidden;
  color: var(--ui-text-secondary);
  font: 500 12px/1.4 var(--ui-font-number);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.remove-item-button {
  display: grid;
  width: 44px;
  height: 44px;
  place-items: center;
  color: var(--ui-danger);
  font-size: 20px;
}

.line-item :deep(.van-cell) {
  padding-right: 12px;
  padding-left: 12px;
}

.quantity-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.quantity-grid :deep(.van-cell:first-child) {
  border-right: 1px solid var(--ui-border);
}

.quantity-grid :deep(.van-field__label) {
  width: auto;
  margin-right: 8px;
}

.item-amount {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 12px;
  border-bottom: 1px solid var(--ui-border);
  background: var(--ui-gold-050);
}

.item-amount span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.item-amount strong {
  min-width: 0;
  color: var(--ui-navy-950);
  font: 700 17px/1.3 var(--ui-font-number);
  overflow-wrap: anywhere;
}

.summary-card {
  overflow: hidden;
  padding: 14px;
}

.summary-card header {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.summary-card header :deep(.van-icon) {
  color: var(--ui-gold-700);
  font-size: 21px;
}

.summary-grid {
  display: grid;
  grid-template-columns: .8fr 1.2fr;
  margin-top: 14px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: #f8fbff;
}

.summary-grid div {
  display: grid;
  gap: 6px;
  min-width: 0;
  padding: 14px 12px;
  text-align: center;
}

.summary-grid div + div {
  border-left: 1px solid var(--ui-border);
}

.summary-grid span,
.summary-card > p {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.summary-grid strong {
  min-width: 0;
  color: var(--ui-blue-600);
  font: 700 20px/1.25 var(--ui-font-number);
  overflow-wrap: anywhere;
}

.summary-card > p {
  margin: 10px 0 0;
  line-height: 1.5;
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

.failure-card,
.submit-error {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
  border-color: rgb(227 73 73 / 28%);
  background: #fff7f7;
  color: var(--ui-danger);
}

.failure-card :deep(.van-icon) {
  flex: 0 0 auto;
  font-size: 25px;
}

.failure-card div,
.submit-error div {
  min-width: 0;
}

.failure-card strong,
.failure-card p,
.submit-error strong,
.submit-error p {
  margin: 0;
}

.failure-card p,
.submit-error p {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.45;
}

.failure-card button,
.submit-error button {
  flex: 0 0 auto;
  min-height: 44px;
  margin-left: auto;
  padding: 0 12px;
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
  .material-form-page {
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

@media (max-width: 374px) {
  .workflow-step {
    min-width: 56px;
  }

  .quantity-grid {
    grid-template-columns: 1fr;
  }

  .quantity-grid :deep(.van-cell:first-child) {
    border-right: 0;
  }

  .items-heading {
    flex-wrap: wrap;
  }

  .add-item-button {
    width: 100%;
    justify-content: center;
    margin-left: 0;
    border: 1px solid rgb(40 120 232 / 24%);
    border-radius: var(--ui-radius-sm);
  }

  .failure-card,
  .submit-error {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .failure-card button,
  .submit-error button {
    width: 100%;
    margin-left: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .workflow-step span,
  .line-item,
  .fixed-action-bar {
    transition: none;
  }
}
</style>
