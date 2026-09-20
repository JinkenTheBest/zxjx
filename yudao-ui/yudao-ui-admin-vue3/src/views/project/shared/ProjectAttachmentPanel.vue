<template>
  <div class="project-attachment-panel">
    <header class="project-attachment-panel__header">
      <div class="project-attachment-panel__title">
        <span class="project-attachment-panel__title-icon" aria-hidden="true">
          <Icon icon="ep:paperclip" />
        </span>
        <div>
          <h3>业务附件</h3>
          <p>上传、预览并维护与当前业务对象关联的正式文件</p>
        </div>
      </div>
      <el-button
        v-if="!readonly"
        :disabled="createLoading"
        plain
        type="primary"
        v-hasPermi="['project:attachment:create']"
        @click="openCreate"
      >
        <Icon class="mr-5px" icon="ep:plus" />新增附件
      </el-button>
    </header>

    <div v-if="errorMessage" class="project-attachment-panel__error" role="alert">
      <el-alert :closable="false" :title="errorMessage" show-icon type="error" />
      <el-button plain type="primary" @click="retryLoadAttachments">重新加载</el-button>
    </div>

    <div v-loading="loading" class="project-attachment-panel__body">
      <div v-if="attachments.length" class="project-attachment-panel__list">
        <article v-for="attachment in attachments" :key="attachment.id" class="project-attachment-panel__file">
          <div class="project-attachment-panel__file-icon" aria-hidden="true">
            <Icon icon="ep:document" />
          </div>
          <div class="project-attachment-panel__file-main">
            <div class="project-attachment-panel__file-heading">
              <el-link
                :href="attachment.fileUrl"
                rel="noopener noreferrer"
                target="_blank"
                type="primary"
              >
                {{ attachment.fileName }}
              </el-link>
              <span>{{ formatFileTypeLabel(attachment.fileName) }}</span>
            </div>
            <dl class="project-attachment-panel__file-meta">
              <div>
                <dt>上传人</dt>
                <dd>{{ formatBusinessName(attachment.uploadUserName, attachment.uploadUserId) }}</dd>
              </div>
              <div>
                <dt>上传时间</dt>
                <dd>{{ formatAttachmentTime(attachment) }}</dd>
              </div>
            </dl>
            <p class="project-attachment-panel__remark">
              <span>备注</span>{{ attachment.remark || '无备注' }}
            </p>
          </div>
          <div class="project-attachment-panel__actions">
            <el-link
              :href="attachment.fileUrl"
              rel="noopener noreferrer"
              target="_blank"
              type="primary"
            >
              <Icon class="mr-4px" icon="ep:view" />预览
            </el-link>
          <el-button
            v-if="!readonly"
            :disabled="deletingId !== undefined"
            :loading="deletingId === attachment.id"
            link
            type="danger"
            v-hasPermi="['project:attachment:delete']"
            @click="handleDelete(attachment)"
          >
            删除
          </el-button>
          </div>
        </article>
      </div>
      <el-empty v-else-if="!loading" description="暂无业务附件" :image-size="72" />
    </div>

    <Dialog v-model="createVisible" title="新增业务附件" width="min(680px, calc(100vw - 32px))">
      <div class="attachment-create">
        <header class="attachment-create__intro">
          <span aria-hidden="true"><Icon icon="ep:upload-filled" /></span>
          <div>
            <h3>上传并关联文件</h3>
            <p>选择文件后会显示文件名和文件格式，并与当前业务记录关联。</p>
          </div>
        </header>
        <el-form :model="formData" label-position="top">
          <el-form-item label="选择文件">
          <UploadFile
            v-model="uploadedUrl"
            :disabled="createLoading"
            :file-size="16"
            :file-type="acceptedUploadTypes"
            :is-show-tip="false"
            :limit="1"
            @uploaded="handleUploaded"
          />
          </el-form-item>
          <div v-if="uploadedFile" class="attachment-create__metadata">
            <div>
              <span>文件名</span>
              <strong>{{ uploadedFile.name }}</strong>
            </div>
            <div>
              <span>文件格式</span>
              <strong>{{ formatFileTypeLabel(uploadedFile.name) }}</strong>
            </div>
          </div>
          <el-alert
            v-if="uploadedFile && !uploadedFile.type"
            :closable="false"
            show-icon
            title="无法识别文件格式，暂时不能建立附件关联。"
            type="error"
          />
          <el-form-item label="附件备注" prop="remark">
            <el-input v-model="formData.remark" :disabled="createLoading" :maxlength="500" :rows="3" placeholder="请输入便于识别该文件的说明" show-word-limit type="textarea" />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button :disabled="createLoading" @click="createVisible = false">取消</el-button>
        <el-button
          :disabled="!uploadedFile || !uploadedFile.type || createLoading"
          :loading="createLoading"
          type="primary"
          @click="submitCreate"
        >
          保存附件关联
        </el-button>
      </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from './businessDisplay'
import { ElMessageBox } from 'element-plus'
import {
  ProjectAttachmentApi,
  type ProjectAttachmentCreateReqVO,
  type ProjectAttachmentVO
} from '@/api/project/attachment'
import {
  createProjectAttachmentPayload,
  deleteProjectAttachment,
  normalizeAttachmentDeleteReason
} from '@/views/project/shared/projectAttachmentActions.mjs'
import { createAttachmentListSession } from '@/views/project/shared/projectAttachmentListSession.mjs'

defineOptions({ name: 'ProjectAttachmentPanel' })

const props = defineProps<{
  objectCode: string
  bizId: string | number
  readonly?: boolean
}>()

const message = useMessage()
const acceptedUploadTypes = [
  'jpg',
  'jpeg',
  'png',
  'gif',
  'webp',
  'doc',
  'docx',
  'xls',
  'xlsx',
  'ppt',
  'pptx',
  'txt',
  'pdf',
  'csv',
  'zip',
  'rar',
  '7z'
]

const loading = ref(false)
const errorMessage = ref('')
const attachments = ref<ProjectAttachmentVO[]>([])
const listSession = createAttachmentListSession()

const loadAttachments = async (throwOnError = false) => {
  const requestId = listSession.start(() => {
    loading.value = true
    errorMessage.value = ''
  })
  try {
    const data = await ProjectAttachmentApi.list(props.objectCode, props.bizId)
    return listSession.runIfLatest(requestId, () => {
      attachments.value = data
    })
  } catch (error) {
    const isLatest = listSession.runIfLatest(requestId, () => {
      errorMessage.value = '附件加载失败，请重试'
    })
    if (!isLatest) return false
    if (throwOnError) throw error
    return false
  } finally {
    listSession.runIfLatest(requestId, () => {
      loading.value = false
    })
  }
}
const retryLoadAttachments = () => void loadAttachments()

const formatAttachmentTime = (attachment: ProjectAttachmentVO) => {
  const time = attachment.uploadTime == null || attachment.uploadTime === ''
    ? attachment.createTime : attachment.uploadTime
  return formatDisplayDateTime(time, time == null || time === '' ? '—' : '日期异常')
}

const formatFileTypeLabel = (fileName: string | null | undefined) => {
  const extension = fileName?.trim().match(/\.([a-z0-9]{1,10})$/i)?.[1]
  return extension ? `${extension.toUpperCase()} 文件` : '文件'
}

const createVisible = ref(false)
const createLoading = ref(false)
interface UploadedFileMetadata {
  url: string
  name: string
  type: string
  size: number
}
const uploadedUrl = ref('')
const uploadedFile = ref<UploadedFileMetadata>()
const formData = reactive({
  remark: ''
})

const resetForm = () => {
  uploadedUrl.value = ''
  uploadedFile.value = undefined
  formData.remark = ''
}

const openCreate = () => {
  if (props.readonly) return
  resetForm()
  createVisible.value = true
}

const handleUploaded = (metadata: UploadedFileMetadata) => {
  uploadedFile.value = metadata
}

watch(uploadedUrl, (fileUrl) => {
  if (!fileUrl || uploadedFile.value?.url !== fileUrl) uploadedFile.value = undefined
})

const submitCreate = async () => {
  if (props.readonly) return
  if (createLoading.value) return
  let data: ProjectAttachmentCreateReqVO
  try {
    data = createProjectAttachmentPayload({
      objectCode: props.objectCode,
      bizId: props.bizId,
      uploadedFile: uploadedFile.value,
      remark: formData.remark
    })
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '上传文件元数据不完整')
    return
  }

  createLoading.value = true
  try {
    await ProjectAttachmentApi.create(data)
    createVisible.value = false
    const refreshed = await loadAttachments(true)
    if (refreshed) message.success('附件已关联')
  } finally {
    createLoading.value = false
  }
}

const deletingId = ref<number>()

const handleDelete = async (attachment: ProjectAttachmentVO) => {
  if (props.readonly) return
  if (deletingId.value !== undefined) return
  deletingId.value = attachment.id
  try {
    await deleteProjectAttachment({
      attachment,
      prompt: (content: string) =>
        ElMessageBox.prompt(content, '删除附件', {
          confirmButtonText: '确定删除',
          cancelButtonText: '取消',
          inputPlaceholder: '请输入删除原因',
          inputValidator: (value) => {
            try {
              normalizeAttachmentDeleteReason(value)
              return true
            } catch (error) {
              return error instanceof Error ? error.message : '删除原因不合法'
            }
          },
          type: 'warning'
        }),
      remove: ProjectAttachmentApi.delete,
      afterDelete: async () => {
        const refreshed = await loadAttachments(true)
        if (refreshed) message.success(`附件“${attachment.fileName}”已删除`)
      }
    })
  } finally {
    deletingId.value = undefined
  }
}

watch(
  () => [props.objectCode, props.bizId],
  () => {
    createVisible.value = false
    attachments.value = []
    void loadAttachments()
  },
  { immediate: true }
)
</script>

<style scoped>
.project-attachment-panel {
  color: var(--ui-text);
}

.project-attachment-panel__header,
.project-attachment-panel__title,
.project-attachment-panel__file-heading,
.project-attachment-panel__actions {
  display: flex;
  align-items: center;
}

.project-attachment-panel__header {
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.project-attachment-panel__title {
  gap: 10px;
}

.project-attachment-panel__title-icon {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border-radius: 10px;
  background: var(--ui-gold-050);
  color: var(--ui-gold-700);
  font-size: 18px;
}

.project-attachment-panel__title h3,
.attachment-create__intro h3 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 16px;
}

.project-attachment-panel__title p,
.attachment-create__intro p {
  margin: 3px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.project-attachment-panel__error {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.project-attachment-panel__error :deep(.el-alert) {
  flex: 1;
}

.project-attachment-panel__body {
  min-height: 96px;
}

.project-attachment-panel__list {
  display: grid;
  gap: 10px;
}

.project-attachment-panel__file {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 14px;
  align-items: start;
  padding: 14px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  transition: border-color var(--ui-motion-fast) var(--ui-ease-out),
    box-shadow var(--ui-motion-fast) var(--ui-ease-out);
}

.project-attachment-panel__file:hover {
  border-color: rgb(40 120 232 / 34%);
  box-shadow: var(--ui-shadow-card);
}

.project-attachment-panel__file-icon {
  display: grid;
  width: 38px;
  height: 42px;
  place-items: center;
  border: 1px solid #dbe8fb;
  border-radius: 9px;
  background: #f4f8ff;
  color: var(--ui-blue-600);
  font-size: 20px;
}

.project-attachment-panel__file-main {
  min-width: 0;
}

.project-attachment-panel__file-heading {
  flex-wrap: wrap;
  gap: 8px 12px;
}

.project-attachment-panel__file-heading :deep(.el-link) {
  max-width: 100%;
  font-weight: 700;
}

.project-attachment-panel__file-heading > span {
  padding: 2px 7px;
  border-radius: 999px;
  background: #f1f5f9;
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.project-attachment-panel__file-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px 16px;
  margin: 10px 0 0;
}

.project-attachment-panel__file-meta > div {
  min-width: 0;
}

.project-attachment-panel__file-meta dt,
.project-attachment-panel__remark span,
.attachment-create__metadata span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.project-attachment-panel__file-meta dd {
  margin: 3px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.project-attachment-panel__remark {
  margin: 9px 0 0;
  color: var(--ui-text);
  font-size: 12px;
  line-height: 1.55;
}

.project-attachment-panel__remark span {
  margin-right: 8px;
}

.project-attachment-panel__actions {
  gap: 10px;
  white-space: nowrap;
}

.attachment-create {
  display: grid;
  gap: 16px;
  color: var(--ui-text);
}

.attachment-create__intro {
  display: flex;
  gap: 12px;
  padding: 16px;
  border: 1px solid rgb(40 120 232 / 18%);
  border-radius: var(--ui-radius-md);
  background: #f5f9ff;
}

.attachment-create__intro > span {
  display: grid;
  width: 38px;
  height: 38px;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 11px;
  background: var(--ui-surface);
  color: var(--ui-blue-600);
  font-size: 20px;
}

.attachment-create :deep(.el-form-item__label) {
  color: var(--ui-text);
  font-weight: 600;
}

.attachment-create__metadata {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1px;
  overflow: hidden;
  margin-bottom: 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-border);
}

.attachment-create__metadata > div {
  display: grid;
  min-width: 0;
  gap: 4px;
  padding: 12px;
  background: var(--ui-surface);
}

.attachment-create__metadata strong {
  overflow-wrap: anywhere;
  color: var(--ui-navy-800);
  font-size: 12px;
}

.project-attachment-panel :deep(.el-button:focus-visible),
.project-attachment-panel :deep(.el-link:focus-visible),
.attachment-create :deep(.el-button:focus-visible),
.attachment-create :deep(.el-textarea__inner:focus) {
  outline: 3px solid rgb(40 120 232 / 20%);
  outline-offset: 2px;
}

@media (max-width: 760px) {
  .project-attachment-panel__header,
  .project-attachment-panel__file {
    align-items: flex-start;
  }

  .project-attachment-panel__file {
    grid-template-columns: auto minmax(0, 1fr);
  }

  .project-attachment-panel__actions {
    grid-column: 2;
  }

  .project-attachment-panel__file-meta,
  .attachment-create__metadata {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (prefers-reduced-motion: reduce) {
  .project-attachment-panel,
  .project-attachment-panel :deep(*),
  .attachment-create,
  .attachment-create :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
