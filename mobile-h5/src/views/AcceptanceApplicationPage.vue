<template>
  <main class="page page-with-nav acceptance-application-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="申请验收" class="luxury-nav" @click-left="goBack(router)" />

    <header class="screen-intro" aria-labelledby="acceptance-page-title">
      <div class="intro-heading">
        <span class="context-label">质量验收</span>
        <h1 id="acceptance-page-title">
          {{ submissionCompleted ? '申请已提交' : '验收申请' }}
        </h1>
        <p>{{ canCreate && !submissionCompleted ? '选择项目，填写本次验收数量后提交。' : '查看验收申请与处理记录。' }}</p>
      </div>
    </header>

    <section v-if="pageError" class="state-card state-error" role="alert">
      <span class="state-mark" aria-hidden="true">!</span>
      <div>
        <strong>当前验收入口不可用</strong>
        <p>{{ pageError }}</p>
      </div>
    </section>

    <section v-if="canCreate && !submissionCompleted" class="workspace-card task-selection" data-testid="acceptance-project-selector">
      <div class="section-heading"><h2>验收项目</h2></div>
      <ProjectSelectField v-model="selectedProjectId" data-testid="acceptance-project-field" label="项目" required />
      <div v-if="selectedProjectId" class="project-context" data-testid="acceptance-application-hero">
        <div class="application-type"><span>申请类型</span><strong>{{ isReinspection ? '返工复验' : '初次验收' }}</strong></div>
        <dl v-if="isReinspection" class="source-facts">
          <div><dt>来源验收</dt><dd>{{ sourceAcceptanceNo || '名称不可用' }}</dd></div>
          <div><dt>返工记录</dt><dd>{{ sourceReworkNo || '名称不可用' }}</dd></div>
        </dl>
        <p v-if="sourceContextError" class="source-error" role="alert">{{ sourceContextError }} <button type="button" class="secondary-action touch-target" @click="loadSourceNames">重试来源信息</button></p>
      </div>
    </section>

    <section v-if="submissionCompleted" class="completion-card" role="status">
      <span class="completion-mark" aria-hidden="true"></span>
      <div>
        <span class="record-kicker">验收申请已提交</span>
        <h2>申请已提交</h2>
        <p>该申请已提交验收，不能重复提交。后续处理以验收申请记录为准。</p>
      </div>
      <van-button block class="primary-action touch-target" @click="router.replace('/business/acceptance-applications')">返回验收申请列表</van-button>
    </section>

    <template v-if="selectedProjectId && canCreate && !submissionCompleted">
      <van-form class="acceptance-form" @submit="submitApplication()">
        <section class="form-section" data-testid="acceptance-form-summary" aria-labelledby="acceptance-basic-title">
          <div class="section-heading"><h2 id="acceptance-basic-title">验收信息</h2></div>
          <van-field
            v-model="form.batchQty"
            :readonly="isReinspection"
            name="acceptance-batch-qty"
            label="申请数量"
            required
            type="text"
            inputmode="decimal"
            placeholder="大于 0，最多 4 位小数"
          />
          <p class="field-help">仅填写本次申请验收的数量，不包含之前已提交批次。</p>
          <van-field
            v-model="form.remark"
            name="acceptance-remark"
            label="申请备注"
            type="textarea"
            rows="3"
            maxlength="500"
            show-word-limit
            placeholder="补充验收范围、现场情况或注意事项"
          />
        </section>

        <section class="attachment-section" aria-label="申请附件">
          <FileUploadField
            ref="attachmentField"
            v-model="form.attachmentUrls"
            class="acceptance-file-upload"
            data-testid="acceptance-attachment-select"
            label="申请附件"
            :upload="uploadAcceptanceAttachment"
          />
        </section>

        <section class="custom-fields-stage" aria-label="申请自定义字段">
          <CustomFieldsEditor
            ref="customFieldsEditor"
            v-model="form.customData"
            class="custom-data-editor"
          />
        </section>

        <section v-if="formError" class="state-card state-error form-error" role="alert">
          <span class="state-mark" aria-hidden="true">!</span>
          <div>
            <strong>提交失败</strong>
            <p>{{ formError }}</p>
          </div>
        </section>

        <div class="action-dock touch-target-panel" data-testid="acceptance-application-action-panel">
          <div class="action-buttons">
            <van-button
              block
              class="primary-action touch-target"
              native-type="submit"
              aria-label="提交验收申请"
              :loading="submitting"
              :disabled="submitting || attachmentField?.busy"
            >提交验收申请</van-button>
          </div>
          <van-button
            v-if="formError"
            block
            class="ghost-button touch-target retry-action"
            aria-label="重试提交验收申请"
            :disabled="submitting"
            @click.stop.prevent="submitApplication()"
          >重新提交</van-button>
        </div>
      </van-form>
    </template>

  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'

import {
  createAcceptanceApplication,
  getAcceptanceRecord,
  uploadAcceptanceAttachment,
  type AcceptanceApplicationCreateReq
} from '@/api/mobileAcceptance'
import { normalizeLongId } from '@/api/mobileReport'
import { getReworkRecord } from '@/api/mobileRework'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import { hasStoredPermission } from '@/utils/permissions'


interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

interface FileUploadFieldHandle {
  readonly busy: boolean
  readonly valid: boolean
}

const route = useRoute()
const router = useRouter()
const canCreate = computed(() => hasStoredPermission('project:acceptance-application:create'))
const routeSourceAcceptanceId = computed(() => route.query.sourceAcceptanceId === undefined
  ? null
  : normalizeLongId(route.query.sourceAcceptanceId))
const routeReworkId = computed(() => route.query.reworkId === undefined
  ? null
  : normalizeLongId(route.query.reworkId))
const isReinspection = computed(() => route.query.sourceAcceptanceId !== undefined || route.query.reworkId !== undefined)
const reinspectionContextError = computed(() => {
  if (!isReinspection.value) return ''
  if (!routeSourceAcceptanceId.value || !routeReworkId.value) return '复验申请必须同时提供原验收 ID 和返工 ID'
  return ''
})
const selectedProjectId = ref(normalizeLongId(route.query.projectId) || '')
const pageError = ref('')
const formError = ref('')
const sourceAcceptanceNo = ref('')
const sourceReworkNo = ref('')
const sourceContextError = ref('')
let sourceRequestId = 0
const submissionCompleted = ref(false)
const submitting = ref(false)
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const attachmentField = ref<FileUploadFieldHandle | null>(null)
const requestId = ref(`h5-acceptance-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`)
const form = reactive({
  batchQty: '',
  remark: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>
})

const errorMessage = (error: unknown) => {
  const responseMessage = (error as { response?: { data?: { msg?: unknown } } })?.response?.data?.msg
  if (typeof responseMessage === 'string' && responseMessage) return responseMessage
  return error instanceof Error && error.message ? error.message : '操作失败，请重试'
}

const loadSourceNames = async () => {
  const request = ++sourceRequestId
  sourceAcceptanceNo.value = ''
  sourceReworkNo.value = ''
  if (isReinspection.value) form.batchQty = ''
  sourceContextError.value = ''
  const failures: string[] = []
  const reads: Promise<void>[] = []
  const read = <T,>(promise: Promise<T>, apply: (value: T) => void) => {
    reads.push(promise.then(value => { if (request === sourceRequestId) apply(value) })
      .catch(error => { failures.push(errorMessage(error)) }))
  }
  if (routeSourceAcceptanceId.value) {
    read(getAcceptanceRecord(routeSourceAcceptanceId.value), value => { sourceAcceptanceNo.value = value?.acceptanceNo || ''; if (isReinspection.value) form.batchQty = value?.unqualifiedQty == null ? '' : String(value.unqualifiedQty) })
  }
  if (routeReworkId.value) {
    read(getReworkRecord(routeReworkId.value), value => { sourceReworkNo.value = value?.reworkNo || '' })
  }
  await Promise.all(reads)
  if (request === sourceRequestId) sourceContextError.value = failures.join('；')
}

const buildPayload = (): AcceptanceApplicationCreateReq => {
  if (reinspectionContextError.value) throw new Error(reinspectionContextError.value)
  const batchQty = form.batchQty.trim()
  if (!/^\d+(?:\.\d{1,4})?$/.test(batchQty) || /^0+(?:\.0{1,4})?$/.test(batchQty)) {
    throw new Error('申请数量必须是大于 0 的数字，最多 4 位小数')
  }
  if (attachmentField.value?.busy) throw new Error('附件正在上传，请稍候')
  if (attachmentField.value && !attachmentField.value.valid) throw new Error('附件上传失败，请重试或移除附件')
  const customData = Object.keys(form.customData).length ? form.customData : undefined
  return {
    projectId: selectedProjectId.value,
    requestId: requestId.value,
    batchQty,
    ...(isReinspection.value
      ? {
          sourceAcceptanceId: routeSourceAcceptanceId.value as string,
          reworkId: routeReworkId.value as string
        }
      : {}),
    ...(form.attachmentUrls.length ? { attachmentUrls: [...form.attachmentUrls] } : {}),
    ...(customData ? { customData } : {}),
    remark: form.remark.trim()
  }
}

const submitApplication = async () => {
  if (submissionCompleted.value || submitting.value || !normalizeLongId(selectedProjectId.value)) return
  if (!canCreate.value) {
    formError.value = '当前账号没有新增验收申请权限'
    return
  }
  if (customFieldsEditor.value?.validate() !== true) return
  formError.value = ''
  submitting.value = true
  try {
    const id = normalizeLongId(await createAcceptanceApplication(buildPayload()))
    if (!id) throw new Error('提交未返回有效申请 ID')
    submissionCompleted.value = true
    showSuccessToast('申请已提交，等待检验')
  } catch (error) {
    formError.value = errorMessage(error)
  } finally {
    submitting.value = false
  }
}

watch([routeSourceAcceptanceId, routeReworkId], loadSourceNames, { immediate: true })

onMounted(() => {
  if (reinspectionContextError.value) {
    pageError.value = reinspectionContextError.value
  }
})
</script>

<style scoped>
.acceptance-application-page { display: grid; align-content: start; gap: 16px; background: var(--ui-canvas); }
.screen-intro, .workspace-card, .form-section, .completion-card { padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); min-width: 0; }
.screen-intro { position: relative; overflow: hidden; padding-top: 20px; }
.screen-intro::before { position: absolute; inset: 0 0 auto; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), transparent); content: ''; }
.context-label, .record-kicker { color: var(--ui-gold-700); font-size: 12px; font-weight: 700; }
.screen-intro h1 { margin: 6px 0; color: var(--ui-navy-950); font-size: 24px; line-height: 1.4; }
.screen-intro p, .completion-card p { margin: 6px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.6; }
.section-heading { padding-bottom: 12px; margin-bottom: 14px; border-bottom: 1px solid var(--ui-border); }
.section-heading h2, .completion-card h2 { margin: 0; font-size: 18px; color: var(--ui-navy-950); }
.acceptance-form { display: grid; gap: 16px; min-width: 0; }
.project-context { margin-top: 12px; padding: 12px; background: #f6f9ff; border: 1px solid var(--ui-border); border-radius: 12px; }
.application-type { display: flex; align-items: center; gap: 20px; font-size: 14px; }
.application-type span { color: var(--ui-text-secondary); }
.application-type strong { color: var(--ui-navy-950); }
.source-facts { display: grid; gap: 12px; margin: 12px 0 0; }
.source-facts > div { display: grid; grid-template-columns: 80px minmax(0, 1fr); gap: 12px; font-size: 13px; }
.source-facts dt { color: var(--ui-text-secondary); }
.source-facts dd { margin: 0; overflow-wrap: anywhere; }
.form-section :deep(.van-field) { padding: 12px; border: 1px solid var(--ui-border); border-radius: 12px; background: #f7faff; }
.form-section :deep(.van-cell::after) { display: none; }
.form-section :deep(.van-field__label) { width: 76px; color: var(--ui-text-secondary); }
.field-help { margin: 8px 0 16px; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.action-dock { position: sticky; bottom: 0; padding: 12px 0 calc(12px + env(safe-area-inset-bottom)); background: var(--ui-canvas); z-index: 2; }
.action-buttons { display: grid; grid-template-columns: 1fr 1.35fr; gap: 12px; }
.touch-target { min-height: 44px; border-radius: 10px; }
.draft-notice { margin: 0 0 10px; font-size: 13px; color: var(--ui-text-secondary); }
.retry-action { margin-top: 10px; }
.state-card { display: flex; gap: 12px; padding: 16px; border-radius: 12px; color: var(--ui-danger); background: #fff4f4; }
.state-card p, .source-error { font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.completion-card { display: grid; gap: 16px; }
</style>
