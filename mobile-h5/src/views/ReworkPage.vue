<template>
  <main class="page page-with-nav rework-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="返工复验" class="process-nav" @click-left="goBack(router)" />

    <section class="screen-intro" aria-labelledby="rework-page-title">
      <div class="intro-copy">
        <span class="context-label">返工复验</span>
        <h1 id="rework-page-title">整改记录与复验入口</h1>
        <p>逐项查看不合格原因和整改要求，完成返工后按原验收来源进入复验。</p>
      </div>
      <ol class="flow-track" aria-label="返工处理流程">
        <li><span aria-hidden="true"></span>整改处理</li>
        <li><span aria-hidden="true"></span>完成返工</li>
        <li><span aria-hidden="true"></span>进入复验</li>
      </ol>
    </section>

    <section v-if="loadError" class="state-card state-error" role="alert">
      <strong>返工记录暂时无法加载</strong>
      <p>{{ loadError }}</p>
      <van-button
        class="secondary-action"
        :disabled="loading"
        :loading="loading"
        @click="retryLoad"
      >重新加载</van-button>
    </section>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      class="records-list"
      finished-text="没有更多返工记录"
      @load="loadRecords"
    >
      <van-empty v-if="!loading && !loadError && records.length === 0" description="暂无返工记录" />

      <section v-if="records.length > 0" class="rework-list" aria-live="polite">
        <article v-for="item in records" :key="recordKey(item.id)" class="rework-card">
          <div class="rework-heading">
            <div class="record-identity">
              <span class="record-label">返工单</span>
              <h2>{{ item.displayName || item.reworkNo }}</h2>
              <p>项目名称 {{ item.projectName || (item.projectId ? '项目名称不可用' : '—') }} · 第 {{ item.roundNo }} 轮</p>
            </div>
            <span class="status-pill" :data-tone="statusTone(item.status)">
              {{ statusText(item.status) }}
            </span>
          </div>

          <dl class="rework-facts">
            <div>
              <dt>原验收单</dt>
              <dd>{{ item.acceptanceNo || (item.acceptanceId ? '验收单号不可用' : '—') }}</dd>
            </div>
            <div v-if="item.verifyAcceptanceId || item.verifyAcceptanceNo">
              <dt>复验单</dt>
              <dd>{{ item.verifyAcceptanceNo || '验收单号不可用' }}</dd>
            </div>
            <div>
              <dt>不合格原因</dt>
              <dd>{{ item.reason || '未记录' }}</dd>
            </div>
            <div>
              <dt>整改要求</dt>
              <dd>{{ item.requirement || '未记录' }}</dd>
            </div>
          </dl>

          <dl v-if="(item.startTime != null && item.startTime !== '') || (item.finishTime != null && item.finishTime !== '') || item.costAmount != null" class="record-progress">
            <div v-if="item.startTime != null && item.startTime !== ''">
              <dt>开始整改</dt>
              <dd>{{ formatDateTime(item.startTime) }}</dd>
            </div>
            <div v-if="item.finishTime != null && item.finishTime !== ''">
              <dt>完成整改</dt>
              <dd>{{ formatDateTime(item.finishTime) }}</dd>
            </div>
            <div v-if="item.costAmount != null">
              <dt>返工成本</dt>
              <dd>{{ formatDisplayNumber(item.costAmount) }}</dd>
            </div>
          </dl>

          <FileUploadField
            v-if="item.attachmentUrls?.length"
            :model-value="item.attachmentUrls"
            label="返工附件"
            multiple
            readonly
          />
          <p v-if="item.remark" class="record-remark">{{ item.remark }}</p>
          <CustomFieldsEditor
            :model-value="item.customData"
            readonly
          />

          <section v-if="isFinishable(item.status)" class="rework-actions">
            <div class="action-heading">
              <strong>登记整改结果</strong>
              <span>完成后状态将进入待复验</span>
            </div>
            <van-field
              v-model="finishForms[recordKey(item.id)].costAmount"
              label="返工成本"
              type="number"
              inputmode="decimal"
              placeholder="可选"
            />
            <FileUploadField
              :ref="(field) => setAttachmentField(recordKey(item.id), field)"
              v-model="finishForms[recordKey(item.id)].attachmentUrls"
              label="返工附件"
              multiple
              :max-count="5"
              :disabled="submittingId != null && submittingId !== recordKey(item.id)"
              :upload="uploadReworkAttachment"
            />
            <CustomFieldsEditor
              :ref="(editor) => setCustomFieldsEditor(recordKey(item.id), editor)"
              v-model="finishForms[recordKey(item.id)].customData"
            />
            <van-field
              v-model="finishForms[recordKey(item.id)].remark"
              label="完成备注"
              type="textarea"
              rows="2"
              maxlength="500"
              placeholder="说明已完成的整改内容"
            />
            <van-button
              block
              class="primary-action action-button"
              :aria-label="`完成返工${item.displayName || item.reworkNo}`"
              :loading="submittingId === recordKey(item.id)"
              :disabled="(submittingId != null && submittingId !== recordKey(item.id)) || attachmentFields[recordKey(item.id)]?.busy"
              @click="finish(item)"
            >完成返工</van-button>
          </section>

          <van-button
            v-else-if="item.status === 'pending_recheck'"
            block
            class="primary-action action-button"
            :aria-label="`进入复验${item.displayName || item.reworkNo}`"
            :disabled="submittingId != null"
            @click="enterReinspection(item)"
          >进入复验</van-button>
        </article>
      </section>
    </van-list>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { reactive, ref, type ComponentPublicInstance } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import {
  finishRework,
  getReworkRecordPage,
  type ReworkRecord,
  type ReworkStatus
} from '@/api/mobileRework'
import { normalizeLongId, type LongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { request } from '@/utils/request'
import { formatDisplayDateTime } from '@/utils/dateDisplay'

interface FinishForm {
  costAmount: string
  attachmentUrls: string[]
  customData: Record<string, unknown>
  remark: string
}

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

interface FileUploadFieldHandle {
  readonly busy: boolean
  readonly valid: boolean
}

type TemplateRefValue = Element | ComponentPublicInstance | null
type ExposedFileUploadField = ComponentPublicInstance & FileUploadFieldHandle
type ExposedCustomFieldsEditor = ComponentPublicInstance & CustomFieldsEditorHandle

const isFileUploadFieldHandle = (field: TemplateRefValue): field is ExposedFileUploadField => {
  if (field === null || (typeof Element !== 'undefined' && field instanceof Element)) return false
  return 'busy' in field && typeof field.busy === 'boolean'
    && 'valid' in field && typeof field.valid === 'boolean'
}

const isCustomFieldsEditorHandle = (field: TemplateRefValue): field is ExposedCustomFieldsEditor => {
  if (field === null || (typeof Element !== 'undefined' && field instanceof Element)) return false
  return 'isValid' in field && typeof field.isValid === 'boolean'
    && 'validate' in field && typeof field.validate === 'function'
}

const router = useRouter()
const records = ref<ReworkRecord[]>([])
const loading = ref(false)
const finished = ref(false)
const pageNo = ref(1)
const loadError = ref('')
const submittingId = ref<string>()
const finishForms = reactive<Record<string, FinishForm>>({})
const attachmentFields = reactive<Record<string, FileUploadFieldHandle | null>>({})
const customFieldsEditors = reactive<Record<string, CustomFieldsEditorHandle | null>>({})

const uploadReworkAttachment = (file: File, onProgress: (progress: number) => void) => request.upload<string>({
  url: '/infra/file/upload',
  file,
  onProgress
})

const setAttachmentField = (id: string, field: TemplateRefValue) => {
  if (isFileUploadFieldHandle(field)) {
    attachmentFields[id] = field
    return
  }
  delete attachmentFields[id]
}

const setCustomFieldsEditor = (id: string, editor: TemplateRefValue) => {
  if (isCustomFieldsEditorHandle(editor)) {
    customFieldsEditors[id] = editor
    return
  }
  delete customFieldsEditors[id]
}

const recordKey = (id: LongId) => normalizeLongId(id) ?? String(id)

const isFinishable = (status: ReworkStatus) =>
  ['pending_rectification', 'rectifying'].includes(status)

const loadRecords = async (replace = false) => {
  if (loadError.value) {
    loading.value = false
    return
  }
  loading.value = true
  loadError.value = ''
  const requestedPageNo = replace ? 1 : pageNo.value
  try {
    const page = await getReworkRecordPage({ pageNo: requestedPageNo, pageSize: 20 })
    const pageRecords = page.list || page.records || []
    const existingIds = new Set(replace ? [] : records.value.map((item) => recordKey(item.id)))
    const uniqueRecords = pageRecords.filter((item) => {
      const id = recordKey(item.id)
      if (existingIds.has(id)) return false
      existingIds.add(id)
      return true
    })
    const nextRecords = replace ? uniqueRecords : [...records.value, ...uniqueRecords]
    const nextFinished = nextRecords.length >= page.total || pageRecords.length === 0
    const nextPageNo = nextFinished ? requestedPageNo : requestedPageNo + 1
    for (const item of uniqueRecords) {
      const id = recordKey(item.id)
      if (isFinishable(item.status) && !finishForms[id]) {
        finishForms[id] = { costAmount: '', attachmentUrls: [], customData: {}, remark: '' }
      }
    }
    records.value = nextRecords
    pageNo.value = nextPageNo
    finished.value = nextFinished
  } catch {
    loadError.value = '返工记录加载失败，请重试'
    showFailToast(loadError.value)
  } finally {
    loading.value = false
  }
}

const reload = async () => {
  if (loading.value) return
  loadError.value = ''
  await loadRecords(true)
}

const retryLoad = () => {
  if (loading.value && !loadError.value) return
  loadError.value = ''
  void loadRecords()
}

const finish = async (item: ReworkRecord) => {
  const id = normalizeLongId(item.id)
  if (id === null) {
    showFailToast('返工记录 ID 无效')
    return
  }
  const form = finishForms[id]
  const costAmount = String(form.costAmount ?? '').trim()
  if (costAmount.startsWith('-')) {
    showFailToast('返工成本不能小于零')
    return
  }
  if (costAmount && !/^\d+(?:\.\d+)?$/.test(costAmount)) {
    showFailToast('返工成本必须是十进制数')
    return
  }
  const attachmentField = attachmentFields[id]
  if (attachmentField?.busy) {
    showFailToast('附件正在上传，请稍候')
    return
  }
  if (attachmentField && !attachmentField.valid) {
    showFailToast('附件上传失败，请重试或移除附件')
    return
  }
  const customFieldsEditor = customFieldsEditors[id]
  if (!customFieldsEditor || !customFieldsEditor.validate()) {
    showFailToast('请先修正自定义字段后再完成返工')
    return
  }
  const confirmed = await confirmProjectAction({
    title: '确认完成返工',
    message: `返工单 ${item.displayName || item.reworkNo} 完成后将进入待复验状态。`
  })
  if (!confirmed) return

  submittingId.value = id
  try {
    await finishRework(id, {
      costAmount: costAmount || undefined,
      attachmentUrls: [...form.attachmentUrls],
      customData: { ...form.customData },
      remark: form.remark.trim()
    })
    showSuccessToast('返工已完成，等待复验')
    await reload()
  } finally {
    submittingId.value = undefined
  }
}

const enterReinspection = (item: ReworkRecord) => {
  const projectId = normalizeLongId(item.projectId)
  const sourceAcceptanceId = normalizeLongId(item.acceptanceId)
  const reworkId = normalizeLongId(item.id)
  if (projectId === null || sourceAcceptanceId === null || reworkId === null) {
    showFailToast('返工记录关联 ID 无效')
    return
  }
  router.push({
    path: '/acceptance/batch',
    query: {
      projectId,
      sourceAcceptanceId,
      reworkId,
      acceptanceType: 'reinspection'
    }
  })
}

const statusText = (status: ReworkStatus) => ({
  pending_rectification: '待整改',
  rectifying: '整改中',
  pending_recheck: '待复验',
  recheck_qualified: '复验合格',
  recheck_unqualified: '复验不合格'
}[status] || '未知状态')

const statusTone = (status: ReworkStatus) => ({
  pending_rectification: 'warning',
  rectifying: 'warning',
  pending_recheck: 'info',
  recheck_qualified: 'success',
  recheck_unqualified: 'danger'
}[status] || 'warning')

const formatDateTime = (value: unknown) => value == null || value === ''
  ? '未记录' : formatDisplayDateTime(value, '日期异常')

</script>

<style scoped>
.rework-page {
  padding: calc(72px + env(safe-area-inset-top)) 12px calc(28px + env(safe-area-inset-bottom));
  background:
    linear-gradient(180deg, rgb(255 255 255 / 92%) 0, rgb(244 247 251 / 98%) 260px),
    var(--ui-canvas);
}

.process-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 97%);
}

.screen-intro,
.rework-card,
.state-card {
  border: 1px solid var(--ui-border);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.screen-intro {
  overflow: hidden;
  padding: 18px 16px 16px;
  border-radius: var(--ui-radius-lg);
}

.context-label,
.record-label {
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
}

.screen-intro h1 {
  margin: 6px 0 0;
  color: var(--ui-navy-950);
  font-size: 23px;
  line-height: 1.3;
}

.screen-intro p {
  margin: 8px 0 0;
  color: var(--ui-text-secondary);
  font-size: 14px;
  line-height: 1.65;
}

.flow-track {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 16px 0 0;
  padding: 0;
  list-style: none;
}

.flow-track li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 7px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  text-align: center;
}

.flow-track li:not(:last-child)::after {
  position: absolute;
  top: 5px;
  left: calc(50% + 8px);
  width: calc(100% - 16px);
  height: 1px;
  background: var(--ui-gold-400);
  content: '';
}

.flow-track span {
  z-index: 1;
  width: 11px;
  height: 11px;
  border: 3px solid var(--ui-gold-050);
  border-radius: 50%;
  background: var(--ui-gold-600);
  box-shadow: 0 0 0 1px var(--ui-gold-400);
}

.records-list {
  margin-top: 12px;
}

.rework-list {
  display: grid;
  gap: 12px;
}

.rework-card {
  overflow: hidden;
  padding: 16px;
  border-radius: var(--ui-radius-lg);
}

.rework-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.record-identity {
  min-width: 0;
}

.record-identity h2 {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-navy-950);
  font-size: 18px;
  line-height: 1.35;
}

.record-identity p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-family: var(--ui-font-number);
  font-size: 12px;
  line-height: 1.5;
}

.status-pill {
  flex: 0 0 auto;
  min-height: 26px;
  padding: 4px 10px;
  border-radius: 999px;
  color: var(--ui-warning);
  background: rgb(229 150 34 / 12%);
  font-size: 12px;
  font-weight: 700;
}

.status-pill[data-tone='info'] {
  color: var(--ui-info);
  background: rgb(40 120 232 / 10%);
}

.status-pill[data-tone='success'] {
  color: var(--ui-success);
  background: rgb(31 157 106 / 11%);
}

.status-pill[data-tone='danger'] {
  color: var(--ui-danger);
  background: rgb(227 73 73 / 10%);
}

.rework-facts {
  display: grid;
  gap: 8px;
  margin: 14px 0 0;
}

.rework-facts div {
  padding: 12px;
  border: 1px solid rgb(40 120 232 / 10%);
  border-radius: var(--ui-radius-md);
  background: rgb(247 250 255 / 96%);
}

.rework-facts dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.rework-facts dd {
  margin: 5px 0 0;
  color: var(--ui-text);
  font-size: 14px;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.record-progress {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin: 12px 0 0;
}

.record-progress div {
  min-width: 0;
  padding: 10px 12px;
  border-left: 3px solid var(--ui-gold-400);
  background: var(--ui-gold-050);
}

.record-progress dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.record-progress dd {
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 13px;
  font-weight: 700;
}

.record-remark {
  margin: 12px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.rework-actions {
  margin-top: 14px;
  padding: 14px 0 0;
  border-top: 1px solid var(--ui-border);
}

.action-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.action-heading strong {
  color: var(--ui-navy-950);
  font-size: 15px;
}

.action-heading span {
  max-width: 150px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.45;
  text-align: right;
}

.rework-actions :deep(.van-field) {
  min-height: 48px;
  margin-top: 8px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-sm);
  background: var(--ui-surface);
}

.action-button {
  min-height: 48px;
  margin-top: 14px;
}

.state-card {
  margin-top: 12px;
  padding: 16px;
  border-radius: var(--ui-radius-md);
}

.state-error {
  border-color: rgb(227 73 73 / 30%);
}

.state-card strong {
  color: var(--ui-danger);
  font-size: 15px;
}

.state-card p {
  margin: 6px 0 12px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.state-card :deep(.van-button) {
  min-width: 112px;
  min-height: 44px;
}

@media (min-width: 410px) {
  .rework-page {
    padding-right: 16px;
    padding-left: 16px;
  }
}

@media (max-width: 374px) {
  .record-progress {
    grid-template-columns: 1fr;
  }

  .action-heading {
    display: block;
  }

  .action-heading span {
    display: block;
    max-width: none;
    margin-top: 4px;
    text-align: left;
  }
}
</style>
