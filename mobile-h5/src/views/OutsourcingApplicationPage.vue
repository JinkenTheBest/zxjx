<template>
  <main class="page page-with-nav outsourcing-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="外协申请" class="form-nav" @click-left="goBack(router)">
      <template #right><span class="draft-state">{{ submitted ? '已提交' : draftId ? '草稿已保存' : '新申请' }}</span></template>
    </van-nav-bar>

    <header class="page-intro" aria-labelledby="outsourcing-title">
      <span class="intro-icon" aria-hidden="true"><van-icon name="records-o" /></span>
      <div>
        <span class="section-kicker">OUTSOURCING</span>
        <h1 id="outsourcing-title">外协计划申请</h1>
        <p>表单字段与 PC 计划申请一致，计划类型由申请人填写。</p>
      </div>
    </header>

    <section v-if="!canAccess" class="state-card" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <div><strong>暂无外协申请权限</strong><p>请联系管理员开通计划申请{{ hasRequestedId ? '修改' : '创建' }}权限。</p></div>
    </section>

    <section v-else-if="loadingExisting" class="state-card" role="status">
      <van-loading />
      <div><strong>正在加载计划申请</strong><p>请稍候…</p></div>
    </section>

    <section v-else-if="loadError" class="state-card" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <div><strong>计划申请加载失败</strong><p>{{ loadError }}</p></div>
      <van-button block class="secondary-action" @click="loadExistingPlan">重新加载</van-button>
    </section>

    <section v-else-if="submitted" class="state-card completion-card" role="status">
      <van-icon name="passed" aria-hidden="true" />
      <div><strong>外协申请已提交</strong><p>申请已进入计划审批流程，可在“我的申请 - 计划”中查看记录。</p></div>
      <van-button block class="primary-action" @click="router.replace({ path: '/applies', query: { type: 'plan' } })">查看申请记录</van-button>
      <van-button block class="primary-action" @click="resetForm">继续新建</van-button>
      <van-button block class="secondary-action" @click="router.replace('/home')">返回首页</van-button>
    </section>

    <van-form v-else class="application-form" @submit.prevent>
      <section class="form-card" aria-labelledby="outsourcing-basic-title">
        <header class="card-heading">
          <span class="card-icon" aria-hidden="true"><van-icon name="description" /></span>
          <div><h2 id="outsourcing-basic-title">基础信息</h2><p>填写便于识别和关联的计划名称</p></div>
        </header>

        <van-field id="outsourcing-planNo" v-model.trim="planNo" label="计划名称" required maxlength="64" placeholder="请输入计划名称" :error-message="fieldErrors.planNo" />
        <ProjectSelectField
          v-if="!isPurchasePlan(form.planType)"
          id="outsourcing-projectId"
          v-model="form.projectId"
          label="项目"
          placeholder="请选择或检索项目"
          required
          :error-message="fieldErrors.projectId"
        />
        <van-field
          id="outsourcing-sourceId"
          v-model.trim="form.sourceId"
          label="来源 ID"
          inputmode="numeric"
          maxlength="19"
          placeholder="选填，请输入业务来源 ID"
          :error-message="fieldErrors.sourceId"
        />
        <PlanTypeSelectField v-model="form.planType" :error-message="fieldErrors.planType" />
        <PlanPurchaseItems v-if="isPurchasePlan(form.planType)" v-model="form.purchaseItems" />
        <van-field v-model.trim="form.supplier" label="供应商" maxlength="200" placeholder="请输入供应商" />
        <van-field
          id="outsourcing-amount"
          v-model.trim="form.amount"
          label="申请金额"
          :readonly="isPurchasePlan(form.planType)"
          type="text"
          inputmode="decimal"
          maxlength="19"
          placeholder="请输入申请金额"
          :error-message="fieldErrors.amount"
        />
        <van-field
          id="outsourcing-budget"
          v-model.trim="form.budget"
          label="预算金额"
          type="text"
          inputmode="decimal"
          maxlength="19"
          placeholder="请输入预算金额"
          :error-message="fieldErrors.budget"
        />
      </section>

      <section class="form-card" aria-labelledby="outsourcing-content-title">
        <header class="card-heading">
          <span class="card-icon is-gold" aria-hidden="true"><van-icon name="edit" /></span>
          <div><h2 id="outsourcing-content-title">申请说明</h2><p>填写计划内容和申请原因</p></div>
        </header>
        <van-field
          v-model="form.content"
          label="计划内容"
          type="textarea"
          rows="5"
          maxlength="2000"
          show-word-limit
          placeholder="请输入计划内容"
        />
        <van-field
          v-model="form.reason"
          label="申请原因"
          type="textarea"
          rows="4"
          maxlength="2000"
          show-word-limit
          placeholder="请输入申请原因"
        />
      </section>

      <section class="form-card" aria-labelledby="outsourcing-attachment-title">
        <header class="card-heading">
          <span class="card-icon" aria-hidden="true"><van-icon name="link-o" /></span>
          <div><h2 id="outsourcing-attachment-title">补充资料</h2><p>附件和自定义字段将随审批记录保留</p></div>
        </header>
        <FileUploadField
          ref="attachmentField"
          v-model="form.attachmentUrls"
          :upload="uploadPlanApprovalAttachment"
          multiple
          :max-count="10"
          label="附件"
          hint="最多上传 10 个文件"
        />
        <CustomFieldsEditor ref="customFieldsEditor" v-model="form.customData" class="custom-fields" />
        <van-field
          v-model="form.remark"
          label="备注"
          type="textarea"
          rows="3"
          maxlength="500"
          show-word-limit
          placeholder="请输入备注"
        />
      </section>

      <section v-if="formError" class="inline-error" role="alert">
        <div><strong>操作未完成</strong><p>{{ formError }}</p></div>
      </section>

      <footer class="fixed-action-bar" :class="{ 'is-single': !canSubmit }" aria-label="外协申请操作">
        <van-button
          block
          class="secondary-action"
          :loading="savingIntent === 'save'"
          :disabled="savingIntent !== null"
          @click="saveOrSubmit('save')"
        >保存草稿</van-button>
        <van-button
          v-if="canSubmit"
          block
          class="primary-action"
          :loading="savingIntent === 'submit'"
          :disabled="savingIntent !== null"
          @click="saveOrSubmit('submit')"
        >提交审批</van-button>
      </footer>
    </van-form>
  </main>
</template>

<script setup lang="ts">
import PlanTypeSelectField from '@/components/PlanTypeSelectField.vue'
import PlanPurchaseItems from '@/components/PlanPurchaseItems.vue'
import { isPurchasePlan, purchaseItemsError, purchaseAmount, type PlanPurchaseItem } from '@/api/mobilePlanApproval'
import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'

import {
  createPlanApproval,
  getPlanApproval,
  submitPlanApproval,
  updatePlanApproval,
  uploadPlanApprovalAttachment,
  type PlanApprovalSaveReq
} from '@/api/mobilePlanApproval'
import { normalizeLongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import { hasStoredPermission } from '@/utils/permissions'

type SaveIntent = 'save' | 'submit'

interface CustomFieldsEditorHandle {
  validate: () => boolean
}

interface FileUploadFieldHandle {
  readonly busy: boolean
  readonly valid: boolean
}

const router = useRouter()
const route = useRoute()
const canCreate = computed(() => hasStoredPermission('project:plan-approval:create'))
const canUpdate = computed(() => hasStoredPermission('project:plan-approval:update'))
const canSubmit = canUpdate
const hasRequestedId = computed(() => route.query.id != null && String(route.query.id).trim() !== '')
const requestedDraftId = computed(() => normalizeLongId(route.query.id))
const canAccess = computed(() => hasRequestedId.value ? canUpdate.value : canCreate.value)
const draftId = ref('')
const planNo = ref('')
const submitted = ref(false)
const savingIntent = ref<SaveIntent | null>(null)
const formError = ref('')
const loadingExisting = ref(false)
const loadError = ref('')
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const attachmentField = ref<FileUploadFieldHandle | null>(null)
const fieldErrors = reactive({ planNo: '', projectId: '', sourceId: '', planType: '', amount: '', budget: '' })
const form = reactive({
  projectId: '',
  sourceId: '',
  planType: '',
  purchaseItems: [] as PlanPurchaseItem[],
  supplier: '',
  amount: '',
  budget: '',
  content: '',
  reason: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>,
  remark: ''
})

const errorMessage = (error: unknown) => {
  const responseMessage = (error as { response?: { data?: { msg?: unknown } } })?.response?.data?.msg
  if (typeof responseMessage === 'string' && responseMessage) return responseMessage
  return error instanceof Error && error.message ? error.message : '操作失败，请稍后重试'
}

const decimalError = (value: string) => {
  const normalized = value.trim()
  if (!normalized) return ''
  return /^-?\d+(?:\.\d+)?$/.test(normalized) ? '' : '请输入有效金额'
}

const validateForm = () => {
  fieldErrors.planNo = !planNo.value.trim() ? '请输入计划名称' : planNo.value.trim().length > 64 ? '计划名称最多 64 个字符' : ''
  fieldErrors.projectId = isPurchasePlan(form.planType) || normalizeLongId(form.projectId) ? '' : '请选择项目'
  fieldErrors.sourceId = form.sourceId && !normalizeLongId(form.sourceId) ? '请输入允许范围内的正整数来源 ID' : ''
  fieldErrors.planType = form.planType.trim() ? '' : '请输入计划类型'
  fieldErrors.amount = decimalError(form.amount)
  fieldErrors.budget = decimalError(form.budget)
  if (Object.values(fieldErrors).some(Boolean)) return false
  if (isPurchasePlan(form.planType)) {
    formError.value = purchaseItemsError(form.purchaseItems)
    if (formError.value) return false
  }
  if (attachmentField.value?.busy) {
    formError.value = '附件正在上传，请稍候'
    return false
  }
  if (attachmentField.value && !attachmentField.value.valid) {
    formError.value = '附件上传失败，请重试或移除附件'
    return false
  }
  return customFieldsEditor.value?.validate() === true
}

const buildPayload = (): PlanApprovalSaveReq => {
  const customData = Object.keys(form.customData).length ? { ...form.customData } : undefined
  return {
    planNo: planNo.value.trim(),
    projectId: isPurchasePlan(form.planType) ? undefined : normalizeLongId(form.projectId) as string,
    ...(form.sourceId ? { sourceId: normalizeLongId(form.sourceId) as string } : {}),
    planType: form.planType.trim(),
    purchaseItems: isPurchasePlan(form.planType) ? form.purchaseItems : [],
    ...(form.supplier.trim() ? { supplier: form.supplier.trim() } : {}),
    ...(isPurchasePlan(form.planType) ? { amount: purchaseAmount(form.purchaseItems) } : form.amount.trim() ? { amount: form.amount.trim() } : {}),
    ...(form.budget.trim() ? { budget: form.budget.trim() } : {}),
    content: form.content.trim(),
    ...(form.reason.trim() ? { reason: form.reason.trim() } : {}),
    attachmentUrls: [...form.attachmentUrls],
    ...(customData ? { customData } : {}),
    remark: form.remark.trim()
  }
}

const loadExistingPlan = async () => {
  if (!hasRequestedId.value) return
  const id = requestedDraftId.value
  loadError.value = ''
  if (!id) {
    loadError.value = '计划申请 ID 无效'
    return
  }
  if (!canUpdate.value) {
    loadError.value = '当前账号没有计划申请修改权限'
    return
  }
  loadingExisting.value = true
  try {
    const detail = await getPlanApproval(id)
    if (!detail.availableActions?.includes('EDIT')) {
      throw new Error('当前计划申请不是可编辑草稿')
    }
    draftId.value = id
    planNo.value = detail.planNo || ''
    Object.assign(form, {
      projectId: String(detail.projectId || ''),
      sourceId: detail.sourceId == null ? '' : String(detail.sourceId),
      planType: detail.planType || '',
      purchaseItems: (detail.purchaseItems || []).map(item => ({ ...item, projectId: String(item.projectId || detail.projectId || ''), projectName: item.projectName || detail.projectName, materialId: String(item.materialId) })),
      supplier: detail.supplier || '',
      amount: detail.amount == null ? '' : String(detail.amount),
      budget: detail.budget == null ? '' : String(detail.budget),
      content: detail.content || '',
      reason: detail.reason || '',
      attachmentUrls: [...(detail.attachmentUrls || [])],
      customData: { ...(detail.customData || {}) },
      remark: detail.remark || ''
    })
  } catch (error) {
    loadError.value = errorMessage(error)
  } finally {
    loadingExisting.value = false
  }
}

const saveOrSubmit = async (intent: SaveIntent) => {
  if (savingIntent.value || submitted.value || !canAccess.value) return
  if (draftId.value && !canUpdate.value) {
    formError.value = '当前账号没有计划申请修改权限'
    return
  }
  if (intent === 'submit' && !canSubmit.value) {
    formError.value = '当前账号没有计划申请提交权限'
    return
  }
  formError.value = ''
  if (!validateForm()) return
  savingIntent.value = intent
  try {
    const payload = buildPayload()
    if (draftId.value) {
      await updatePlanApproval({ ...payload, id: draftId.value })
    } else {
      const createdId = normalizeLongId(await createPlanApproval(payload))
      if (!createdId) throw new Error('草稿保存未返回有效申请 ID')
      draftId.value = createdId
    }
    if (intent === 'submit') {
      await submitPlanApproval(draftId.value)
      submitted.value = true
      showSuccessToast('外协申请已提交')
    } else {
      showSuccessToast('外协申请草稿已保存')
    }
  } catch (error) {
    formError.value = errorMessage(error)
  } finally {
    savingIntent.value = null
  }
}

const resetForm = () => {
  Object.assign(form, {
    projectId: '', sourceId: '', planType: '', supplier: '', amount: '', budget: '', content: '', reason: '',
    purchaseItems: [], attachmentUrls: [], customData: {}, remark: ''
  })
  Object.assign(fieldErrors, { planNo: '', projectId: '', sourceId: '', planType: '', amount: '', budget: '' })
  draftId.value = ''
  planNo.value = ''
  submitted.value = false
  formError.value = ''
  loadError.value = ''
  if (hasRequestedId.value) void router.replace('/apply/outsourcing/create')
}

onMounted(() => void loadExistingPlan())
watch(() => [isPurchasePlan(form.planType), purchaseAmount(form.purchaseItems)], () => {
  if (isPurchasePlan(form.planType)) form.amount = purchaseAmount(form.purchaseItems)
}, { immediate: true })
</script>

<style scoped>
.outsourcing-page {
  display: grid;
  align-content: start;
  gap: 12px;
  padding: calc(62px + env(safe-area-inset-top)) 12px calc(94px + env(safe-area-inset-bottom));
  background: linear-gradient(180deg, #fbfdff 0, var(--ui-canvas) 220px);
}

.form-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
}

.form-nav :deep(.van-nav-bar__title),
.form-nav :deep(.van-icon) {
  color: var(--ui-navy-950);
}

.draft-state,
.section-kicker {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: .06em;
}

.page-intro,
.form-card,
.state-card,
.inline-error {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.page-intro,
.card-heading,
.state-card {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-intro {
  padding: 15px 16px;
}

.page-intro > div,
.card-heading > div,
.state-card > div {
  min-width: 0;
}

.page-intro h1,
.card-heading h2,
.state-card strong,
.state-card p,
.inline-error p {
  margin: 0;
}

.page-intro h1 {
  margin-top: 3px;
  color: var(--ui-navy-950);
  font-size: 20px;
}

.page-intro p,
.card-heading p,
.state-card p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.intro-icon,
.card-icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
}

.intro-icon {
  width: 44px;
  height: 44px;
  border-radius: 14px;
  font-size: 24px;
}

.application-form {
  display: grid;
  gap: 12px;
}

.form-card {
  overflow: hidden;
  padding: 14px;
}

.card-heading {
  margin-bottom: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.card-icon {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  font-size: 19px;
}

.card-icon.is-gold {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.card-heading h2 {
  color: var(--ui-navy-950);
  font-size: 16px;
}

.form-card :deep(.van-cell) {
  min-height: 54px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ui-border);
  background: transparent;
}

.form-card :deep(.van-field__label) {
  width: 92px;
  color: var(--ui-text);
  font-weight: 600;
}

.form-card :deep(.van-field__control) {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.form-card :deep(.van-field__control:read-only) {
  color: var(--ui-text-secondary);
}

.form-card :deep(.file-upload-field),
.custom-fields {
  margin-top: 12px;
  box-shadow: none;
}

.state-card {
  flex-wrap: wrap;
  padding: 20px 16px;
}

.state-card > .van-icon {
  color: var(--ui-warning);
  font-size: 28px;
}

.completion-card > .van-icon {
  color: var(--ui-success);
}

.completion-card :deep(.van-button) {
  min-height: 46px;
}

.inline-error {
  padding: 13px 14px;
  border-color: rgb(227 73 73 / 28%);
  color: var(--ui-danger);
  background: #fff7f7;
}

.inline-error strong {
  font-size: 14px;
}

.inline-error p {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
}

.fixed-action-bar {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 20;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  padding: 10px 12px calc(10px + env(safe-area-inset-bottom));
  border-top: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
  box-shadow: 0 -8px 24px rgb(14 42 82 / 9%);
}

.fixed-action-bar :deep(.van-button) {
  min-height: 50px;
  border-radius: 9px;
}

.fixed-action-bar.is-single {
  grid-template-columns: minmax(0, 1fr);
}

@media (min-width: 410px) {
  .outsourcing-page {
    padding-right: 18px;
    padding-left: 18px;
  }

  .fixed-action-bar {
    right: 50%;
    left: auto;
    width: min(100%, 520px);
    transform: translateX(50%);
  }
}
</style>
