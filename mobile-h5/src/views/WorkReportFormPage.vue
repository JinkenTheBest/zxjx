<template>
  <main class="page page-with-nav work-report-form-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow :title="isEditMode ? '编辑报工' : '新增报工'" class="form-nav" @click-left="goBack(router)">
      <template #right><span class="form-state">{{ isEditMode ? '正常记录' : '现场填报' }}</span></template>
    </van-nav-bar>

    <section class="workflow-progress" aria-label="报工流程">
      <div class="workflow-step is-active"><span>1</span><strong>填写报工</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>2</span><strong>核对进度</strong></div>
      <div class="workflow-line" aria-hidden="true"></div>
      <div class="workflow-step"><span>3</span><strong>保存记录</strong></div>
    </section>

    <section class="process-summary" aria-labelledby="work-report-title">
      <span class="process-icon" aria-hidden="true"><van-icon name="records-o" /></span>
      <div>
        <h1 id="work-report-title">{{ processTitle }}</h1>
        <p>{{ projectName || processContext }}</p>
      </div>
    </section>

    <van-loading v-if="detailLoading" class="page-loading" color="#2878e8" vertical>读取报工记录</van-loading>

    <section v-else-if="detailError" class="failure-card" role="alert">
      <van-icon name="warning-o" aria-hidden="true" />
      <div>
        <strong>报工记录加载失败</strong>
        <p>{{ detailError }}</p>
      </div>
      <button type="button" :disabled="detailLoading" @click="retryLoadDetail">重新加载</button>
    </section>

    <van-form v-else class="report-form" @submit="submit">
      <section class="mobile-section-card" aria-labelledby="report-data-title">
        <header class="section-heading">
          <span class="section-icon" aria-hidden="true"><van-icon name="clock-o" /></span>
          <div>
            <h2 id="report-data-title">报工数据</h2>
          </div>
        </header>
        <p class="report-identity-note" role="note">
          <van-icon name="manager-o" aria-hidden="true" />
          报工人和所属部门将使用当前账号信息，无需填写
        </p>
        <van-field v-model="form.reportDate" label="报工日期" type="date" required />
        <van-field
          v-model="form.workHours"
          label="工时"
          type="text"
          inputmode="decimal"
          placeholder="请输入工时，最多 4 位小数"
          required
        />
        <van-field
          v-model="form.completedQty"
          label="完成数量"
          type="text"
          inputmode="decimal"
          placeholder="可选，最多 4 位小数"
        />
        <van-field
          v-model="form.progressPercent"
          label="进度"
          type="text"
          inputmode="decimal"
          placeholder="0-100"
          required
        />
        <div class="slider-row">
          <div class="slider-label"><span>当前进度</span><strong>{{ formatDisplayNumber(form.progressPercent || '0') }}%</strong></div>
          <div class="progress-preview" role="progressbar" aria-label="当前进度" :aria-valuetext="`${formatDisplayNumber(form.progressPercent || '0')}%`">
            <span :style="{ width: progressWidth(form.progressPercent) }"></span>
          </div>
        </div>
      </section>

      <section class="mobile-section-card" aria-labelledby="report-content-title">
        <header class="section-heading">
          <span class="section-icon is-gold" aria-hidden="true"><van-icon name="edit" /></span>
          <div>
            <h2 id="report-content-title">现场记录</h2>
            <p>说明本次完成内容、问题和下一步计划</p>
          </div>
        </header>
        <van-field
          v-model="form.reportContent"
          label="工作内容"
          type="textarea"
          rows="4"
          maxlength="500"
          show-word-limit
          placeholder="填写本次完成内容"
          required
        />
        <van-field
          v-model="form.problemDesc"
          label="问题说明"
          type="textarea"
          rows="3"
          maxlength="300"
          show-word-limit
          placeholder="如有问题，请说明影响与所需支持"
        />
        <van-field
          v-model="form.nextPlan"
          label="下一步计划"
          type="textarea"
          rows="3"
          maxlength="300"
          show-word-limit
          placeholder="填写下一步安排"
        />
      </section>

      <section class="mobile-section-card upload-section" aria-labelledby="report-photo-title">
        <header class="section-heading">
          <span class="section-icon" aria-hidden="true"><van-icon name="photograph" /></span>
          <div>
            <h2 id="report-photo-title">现场照片</h2>
            <p>最多上传 6 张；失败文件保留，可单独重试</p>
          </div>
        </header>
        <FileUploadField
          ref="photoField"
          v-model="form.attachmentUrls"
          class="work-report-photo-field"
          label="现场照片"
          hint="最多上传 6 张；失败文件保留，可单独重试。"
          accept="image/*"
          capture="environment"
          multiple
          :max-count="6"
          :upload="uploadWorkReportPhoto"
        />
      </section>

      <CustomFieldsEditor ref="customFieldsEditor" v-model="form.customData" class="custom-data-editor" />

      <section v-if="submitError" class="submit-error" role="alert">
        <div>
          <strong>{{ isEditMode ? '报工修改保存失败' : '报工提交失败' }}</strong>
          <p>{{ submitError }}</p>
        </div>
        <button type="button" :disabled="submitting" data-testid="work-report-submit-retry" @click="retrySubmit">重试</button>
      </section>

      <footer class="fixed-action-bar" aria-label="报工操作">
        <van-button block native-type="button" class="secondary-action" :disabled="submitting" @click="goBack(router)">
          取消
        </van-button>
        <van-button block native-type="submit" class="primary-action submit-button" :loading="submitting" :disabled="submitting">
          {{ isEditMode ? '保存修改' : '提交报工' }}
        </van-button>
      </footer>
    </van-form>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import {
  createMyWorkReport,
  getMyWorkReport,
  normalizeLongId,
  updateMyWorkReport,
  uploadWorkReportPhoto,
  type WorkReport,
  type WorkReportCreateReq,
  type WorkReportUpdateReq
} from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

interface FileUploadFieldHandle {
  readonly busy: boolean
  readonly valid: boolean
}

const router = useRouter()
const route = useRoute()

const firstQueryValue = (value: unknown) => Array.isArray(value) ? value[0] : value
const today = new Date().toISOString().slice(0, 10)
const rawReportId = computed(() => firstQueryValue(route.query.reportId))
const rawProcessTaskId = computed(() => firstQueryValue(route.query.processTaskId))
const isEditMode = computed(() => rawReportId.value !== undefined && rawReportId.value !== null && String(rawReportId.value).trim() !== '')
const reportId = computed(() => isEditMode.value ? normalizeLongId(rawReportId.value) : null)
const detail = ref<WorkReport>()
const processTaskId = computed(() => normalizeLongId(detail.value?.processTaskId ?? rawProcessTaskId.value))
const processName = computed(() => String(firstQueryValue(route.query.processName) || ''))
const projectName = computed(() => String(firstQueryValue(route.query.projectName) || ''))
const processContext = computed(() => processTaskId.value ? `工序任务 #${processTaskId.value}` : '现场工序')
const processTitle = computed(() => processName.value || (isEditMode.value && reportId.value ? `报工记录 #${reportId.value}` : '未选择工序'))

const submitting = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const photoField = ref<FileUploadFieldHandle | null>(null)
const submitError = ref('')
const form = reactive({
  reportDate: today,
  workHours: '',
  completedQty: '',
  progressPercent: String(firstQueryValue(route.query.progressPercent) || '0'),
  reportContent: '',
  problemDesc: '',
  nextPlan: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>
})

const fillEditForm = (value: WorkReport) => {
  detail.value = value
  form.reportDate = value.reportDate || today
  form.workHours = String(value.workHours ?? '')
  form.completedQty = value.completedQty === undefined ? '' : String(value.completedQty)
  form.progressPercent = String(value.progressPercent ?? '0')
  form.reportContent = value.reportContent || ''
  form.problemDesc = value.problemDesc || ''
  form.nextPlan = value.nextPlan || ''
  form.customData = { ...(value.customData || {}) }
  form.attachmentUrls = value.attachmentUrls ? [...value.attachmentUrls] : []
}

const loadDetail = async () => {
  if (!isEditMode.value) return
  const id = reportId.value
  if (!id) {
    detailError.value = '报工记录 ID 无效，请返回列表重新选择'
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    const value = await getMyWorkReport(id)
    if (value.status === 'revoked') throw new Error('已撤销的报工记录不可编辑')
    if (!value.reportDate && value.rawReportDate != null && value.rawReportDate !== '') {
      throw new Error('报工日期异常，请核实原记录后重新加载')
    }
    fillEditForm(value)
  } catch (error) {
    detail.value = undefined
    detailError.value = error instanceof Error && error.message
      ? error.message
      : '报工记录加载失败，请重试'
  } finally {
    detailLoading.value = false
  }
}

const retryLoadDetail = () => {
  if (!detailLoading.value) void loadDetail()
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

const normalizeProgress = (value: string) => {
  const normalized = normalizeDecimal(value, 4, false)
  if (!normalized) return null
  const [integerPart, fractionPart = ''] = normalized.split('.')
  if (integerPart.length > 3 || (integerPart.length === 3 && integerPart > '100')) return null
  if (integerPart === '100' && /[1-9]/.test(fractionPart)) return null
  return normalized
}

const progressWidth = (value: string) => {
  const match = /^(\d+)(?:\.(\d+))?$/.exec(value.trim())
  if (!match) return '0%'
  const integerPart = match[1].replace(/^0+/, '') || '0'
  if (integerPart.length > 3 || (integerPart.length === 3 && integerPart >= '100')) return '100%'
  return `${integerPart}${match[2] ? `.${match[2]}` : ''}%`
}

const isValidDate = (value: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const parsed = new Date(`${value}T00:00:00Z`)
  return parsed.getTime() === parsed.getTime() && parsed.toISOString().slice(0, 10) === value
}

const submit = async () => {
  if (submitting.value) return
  const normalizedProcessTaskId = processTaskId.value
  if (!normalizedProcessTaskId) {
    showFailToast(rawProcessTaskId.value === undefined ? '请选择工序' : '工序标识无效')
    return
  }
  const workHours = normalizeDecimal(form.workHours, 4, true)
  if (!workHours) {
    showFailToast('工时必须大于 0，且最多保留 4 位小数')
    return
  }
  const completedQty = normalizeDecimal(form.completedQty, 4, false, true)
  if (completedQty === null) {
    showFailToast('完成数量不能为负数，且最多保留 4 位小数')
    return
  }
  const progressPercent = normalizeProgress(form.progressPercent)
  if (!progressPercent) {
    showFailToast('进度必须在 0-100 之间，且最多保留 4 位小数')
    return
  }
  if (!isValidDate(form.reportDate)) {
    showFailToast('请选择有效报工日期')
    return
  }
  if (!form.reportContent.trim()) {
    showFailToast('请填写工作内容')
    return
  }
  if (photoField.value?.busy) {
    showFailToast('照片仍在上传，请稍候')
    return
  }
  if (photoField.value && !photoField.value.valid) {
    showFailToast('照片上传失败，请先重试或移除照片')
    return
  }
  if (customFieldsEditor.value?.validate() !== true) return
  const customData = Object.keys(form.customData).length ? form.customData : undefined
  const payload = {
    processTaskId: normalizedProcessTaskId,
    reportDate: form.reportDate,
    workHours,
    ...(completedQty !== undefined ? { completedQty } : {}),
    progressPercent,
    reportContent: form.reportContent.trim(),
    problemDesc: form.problemDesc,
    nextPlan: form.nextPlan,
    attachmentUrls: [...form.attachmentUrls],
    ...(customData ? { customData } : {})
  }

  submitError.value = ''
  submitting.value = true
  try {
    if (isEditMode.value) {
      const id = reportId.value
      const reportUserId = normalizeLongId(detail.value?.reportUserId)
      const reportDeptId = normalizeLongId(detail.value?.reportDeptId)
      if (!id || !detail.value || !reportUserId || !reportDeptId) {
        throw new Error('报工记录缺少编辑所需身份信息，请重新加载')
      }
      const updatePayload: WorkReportUpdateReq = {
        id,
        reportUserId,
        reportDeptId,
        ...payload
      }
      await updateMyWorkReport(updatePayload)
      showSuccessToast('报工修改已保存')
    } else {
      const createPayload: WorkReportCreateReq = payload
      await createMyWorkReport(createPayload)
      showSuccessToast('报工已提交')
    }
    await router.replace('/work-reports')
  } catch (error) {
    submitError.value = error instanceof Error && error.message
      ? error.message
      : isEditMode.value ? '报工修改保存失败，请重试' : '报工提交失败，请重试'
  } finally {
    submitting.value = false
  }
}

const retrySubmit = () => {
  if (!submitting.value) void submit()
}

onMounted(() => {
  if (isEditMode.value) void loadDetail()
})
</script>

<style scoped>
.work-report-form-page {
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

.form-state {
  color: var(--ui-gold-700);
  font-size: 13px;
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

.process-summary,
.mobile-section-card,
.failure-card,
.submit-error {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.process-summary {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  padding: 14px 16px;
  background:
    linear-gradient(110deg, rgb(40 120 232 / 7%), transparent 58%),
    var(--ui-surface);
}

.process-icon,
.section-icon {
  display: grid;
  flex: 0 0 auto;
  width: 44px;
  height: 44px;
  place-items: center;
  border-radius: 13px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 10%);
  font-size: 24px;
}

.process-summary h1,
.section-heading h2 {
  margin: 0;
  color: var(--ui-navy-950);
}

.process-summary h1 {
  font-size: 18px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.process-summary p,
.section-heading p {
  margin: 4px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.page-loading {
  margin: 64px 0;
}

.report-form {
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

.report-identity-note {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 0 8px;
  padding: 10px 11px;
  border-radius: var(--ui-radius-sm);
  color: var(--ui-text-secondary);
  background: #f5f8fd;
  font-size: 12px;
  line-height: 1.5;
}

.report-identity-note :deep(.van-icon) {
  flex: 0 0 auto;
  color: var(--ui-blue-600);
  font-size: 17px;
}

.mobile-section-card :deep(.van-cell) {
  min-height: 54px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ui-border);
  background: transparent;
}

.mobile-section-card :deep(.van-field__label) {
  width: 96px;
  color: var(--ui-text);
  font-size: 14px;
  font-weight: 600;
}

.mobile-section-card :deep(.van-field__control) {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.slider-row {
  padding: 14px 4px 8px;
}

.slider-label {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.slider-label span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.slider-label strong {
  color: var(--ui-blue-600);
  font: 700 18px/1 var(--ui-font-number);
}

.progress-preview {
  height: 8px;
  overflow: hidden;
  border-radius: 999px;
  background: #dfe7f1;
}

.progress-preview span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--ui-blue-600), var(--ui-blue-500));
}

.work-report-photo-field {
  margin-top: 2px;
}

.custom-data-editor {
  border-radius: var(--ui-radius-lg);
  box-shadow: var(--ui-shadow-card);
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
  .work-report-form-page {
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

  .failure-card,
  .submit-error {
    align-items: flex-start;
    flex-direction: column;
  }

  .failure-card button,
  .submit-error button {
    width: 100%;
  }

  .failure-card button,
  .submit-error button {
    margin-left: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .workflow-step span,
  .fixed-action-bar {
    transition: none;
  }
}
</style>
