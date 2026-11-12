<template>
  <div class="technical-page">
    <section class="technical-hero">
      <div>
        <span class="technical-eyebrow">PROJECT ENGINEERING · 技术交付</span>
        <h1>技术准备</h1>
        <p>在生产派工前集中管理图纸、工艺、技术与安全要求，上传并保存后立即生效，后续可随时编辑。</p>
      </div>
      <div class="technical-flow" aria-hidden="true">
        <span class="technical-flow__line"></span>
        <i class="technical-flow__node technical-flow__node--one"></i>
        <i class="technical-flow__node technical-flow__node--two"></i>
        <i class="technical-flow__node technical-flow__node--three"></i>
      </div>
      <div class="technical-hero__actions">
        <span class="technical-hero__metric"><strong>{{ total }}</strong><small>准备记录</small></span>
        <el-button v-if="canCreate" data-test="technical-create" type="primary" v-hasPermi="['project:technical-prepare:create']" @click="openForm('create')">
          <Icon icon="ep:plus" />新增技术准备
        </el-button>
      </div>
    </section>

    <section class="technical-filter-card app-filter-card" aria-label="技术准备筛选">
      <div class="app-filter-heading">
        <div><span>FILTERS</span><h2>筛选技术准备</h2></div><p>按单号和项目快速定位</p>
      </div>
      <el-form ref="queryFormRef" class="technical-filter app-filter-form" :inline="true" :model="queryParams" label-position="top">
        <el-form-item label="技术准备单号" prop="prepareNo">
          <el-input v-model="queryParams.prepareNo" clearable placeholder="输入技术准备单号" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item :error="queryProjectIdError" label="项目" prop="projectId">
          <ProjectSelect v-model="queryParams.projectId" class="!w-240px" data-field="query-projectId" />
        </el-form-item>
        <el-form-item class="technical-filter__actions">
          <el-button data-test="technical-query" type="primary" @click="handleQuery"><Icon icon="ep:search" />搜索</el-button>
          <el-button data-test="technical-reset" @click="resetQuery"><Icon icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </section>

    <section class="technical-data-card">
      <div class="section-heading">
        <div><span>准备单列表</span><small>图纸与关键要求一览</small></div>
        <span class="section-heading__count">{{ total }} 条</span>
      </div>
      <div v-if="errorMessage" class="technical-error-state">
          <el-alert :closable="false" :title="errorMessage" show-icon type="error" />
          <el-button data-test="technical-list-retry" plain type="primary" @click="getList">重新加载</el-button>
        </div>
        <el-table v-loading="loading" :data="list" empty-text="暂无技术准备记录" table-layout="fixed">
          <el-table-column label="准备单" min-width="210">
            <template #default="{ row }">
              <button class="technical-record-link" type="button" :data-test="`technical-detail-${row.id}`" @click="openDetail(row.id)">{{ row.prepareNo }}</button>
            </template>
          </el-table-column>
          <el-table-column label="项目名称" min-width="180" prop="projectName" show-overflow-tooltip>
            <template #default="{ row }">{{ row.projectName?.trim() || (row.projectId ? '名称不可用' : '—') }}</template>
          </el-table-column>
          <el-table-column label="图纸" width="116">
            <template #default="{ row }">
              <el-button v-if="getTechnicalDrawings(row).length" link type="primary" @click="openDetail(row.id)"><Icon icon="ep:paperclip" />{{ getTechnicalDrawings(row).length }} 份图纸</el-button>
              <span v-else class="muted-text">未上传</span>
            </template>
          </el-table-column>
          <el-table-column label="工艺要求" min-width="230" prop="processRequirement" show-overflow-tooltip />
          <el-table-column label="技术要求" min-width="230" prop="technicalRequirement" show-overflow-tooltip />
          <el-table-column align="right" fixed="right" label="操作" width="160">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
              <el-button v-if="canUpdate" :data-test="`technical-edit-${row.id}`" link type="primary" v-hasPermi="['project:technical-prepare:update']" @click="openForm('update', row.id)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
        <Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" />
    </section>
  </div>

  <Dialog v-model="detailDialogVisible" class="technical-dialog" title="技术准备详情" width="min(960px, calc(100vw - 32px))">
    <div v-loading="detailLoading" class="technical-detail">
      <div v-if="detailErrorMessage" class="technical-error-state">
        <el-alert :closable="false" :title="detailErrorMessage" show-icon type="error" />
        <el-button plain type="primary" @click="retryDetail">重试</el-button>
      </div>
      <template v-else-if="detail">
        <header class="detail-summary">
          <div><span>技术准备单</span><strong>{{ detail.prepareNo }}</strong><small>项目名称 · {{ detail.projectName?.trim() || (detail.projectId ? '名称不可用' : '—') }}</small></div>
        </header>
        <TechnicalProjectInfo :project-id="detail.projectId" />
        <section class="detail-section">
          <div class="section-heading section-heading--compact"><div><span>技术责任</span><small>技术负责人信息</small></div></div>
          <dl class="detail-grid">
            <div><dt>技术负责人</dt><dd>{{ detail.technicalOwnerUserName?.trim() || (detail.technicalOwnerUserId ? '名称不可用' : '未分配') }}</dd></div>
          </dl>
        </section>
        <section class="detail-section detail-section--drawing">
          <div class="section-heading section-heading--compact"><div><span>技术图纸</span><small>正式上传文件</small></div></div>
          <a v-for="file in getTechnicalDrawings(detail)" :key="file.url" class="drawing-file" :href="file.url" rel="noopener noreferrer" target="_blank"><Icon icon="ep:document" /><span><strong>{{ file.name }}</strong><small>查看 / 下载</small></span><Icon icon="ep:top-right" /></a>
          <div v-if="!getTechnicalDrawings(detail).length" class="detail-empty">暂未上传技术图纸</div>
          <p v-if="detail.drawingDescription" class="drawing-description"><span>兼容说明</span>{{ detail.drawingDescription }}</p>
        </section>
        <section class="detail-section">
          <div class="section-heading section-heading--compact"><div><span>生产要求</span><small>工艺、技术与安全要求</small></div></div>
          <dl class="requirement-grid">
            <div><dt>工艺要求</dt><dd>{{ detail.processRequirement || '-' }}</dd></div>
            <div><dt>技术要求</dt><dd>{{ detail.technicalRequirement || '-' }}</dd></div>
            <div><dt>安全要求</dt><dd>{{ detail.safetyRequirement || '-' }}</dd></div>
          </dl>
        </section>
        <section class="detail-section">
          <div class="section-heading section-heading--compact"><div><span>扩展信息</span><small>结构化业务字段</small></div></div>
          <div class="readonly-custom-fields" inert>
            <CustomFieldsEditor :model-value="detail.customData || {}" readonly />
          </div>
          <div v-if="!Object.keys(detail.customData || {}).length" class="detail-empty">暂无自定义字段</div>
        </section>
        <section class="detail-section"><div class="section-heading section-heading--compact"><div><span>备注</span></div></div><p class="detail-note">{{ detail.remark || '暂无备注' }}</p></section>
      </template>
    </div>
  </Dialog>

  <Dialog v-model="formDialogVisible" class="technical-dialog technical-form-dialog" :title="formTitle" width="min(1040px, calc(100vw - 32px))">
    <div class="form-intro"><span class="form-intro__index">技术准备</span><div><strong>{{ formMode === 'create' ? '建立生产前置资料' : '更新生产前置资料' }}</strong><p>带 * 的字段为必填项；技术图纸必须通过正式上传控件提交。</p></div></div>
    <div v-if="formErrorMessage" class="technical-error-state">
      <el-alert :closable="false" :title="formErrorMessage" show-icon type="error" />
      <el-button plain type="primary" @click="formErrorMessage = ''">关闭提示</el-button>
    </div>
    <el-form ref="formRef" v-loading="formLoading" class="technical-form" :model="formData" label-position="top">
      <section class="form-section">
        <div class="form-section__heading"><span>01</span><div><strong>单据信息</strong><small>确认准备单归属和技术责任人</small></div></div>
        <div class="form-grid form-grid--three">
          <el-form-item :error="fieldErrors.prepareNo" label="技术准备单号" required>
            <el-input v-model="formData.prepareNo" data-field="prepareNo" maxlength="64" placeholder="例如：TP-2026-001" />
          </el-form-item>
          <el-form-item :error="fieldErrors.projectId" label="项目" required>
            <ProjectSelect :disabled="formMode === 'update'" :load-disabled-project-ids="formMode === 'create' ? ProjectTechnicalPrepareApi.getUploadedProjectIds : undefined" disabled-option-text="已上传" v-model="formData.projectId" class="!w-100%" data-field="projectId" />
          </el-form-item>
          <el-form-item label="技术负责人">
            <el-select v-model="formData.technicalOwnerUserId" data-field="technicalOwnerUserId" clearable placeholder="请选择技术负责人">
              <el-option v-for="user in userOptions" :key="user.id" :label="user.nickname || user.username" :value="user.id" />
            </el-select>
          </el-form-item>
        </div>
      </section>

      <TechnicalProjectInfo :project-id="formDialogVisible ? formData.projectId : undefined" />
      <section class="form-section form-section--drawing">
        <div class="form-section__heading"><span>02</span><div><strong>技术图纸</strong><small>上传正式图纸文件，不以文本说明代替</small></div></div>
        <el-form-item class="drawing-upload-field" label="图纸文件">
          <UploadFile v-if="formDialogVisible && !formLoading" :key="formRequestId" v-model="drawingUrls" :file-names="drawingFileNames" :disabled="submitLoading" :file-size="16" :file-type="acceptedUploadTypes" @uploaded="handleDrawingUploaded" @uploading="drawingUploading = $event" />
        </el-form-item>
        <el-form-item label="图纸补充说明（兼容字段）">
          <el-input v-model="formData.drawingDescription" data-field="drawingDescription" maxlength="500" :rows="3" show-word-limit type="textarea" placeholder="补充图纸版本、适用范围等说明；文件请使用上方上传控件提交" />
          <p class="field-help">此字段仅保存文字说明，不接受文件地址，也不能替代正式图纸上传。</p>
        </el-form-item>
      </section>

      <section class="form-section">
        <div class="form-section__heading"><span>03</span><div><strong>生产要求</strong><small>将关键要求分栏填写，便于生产人员逐项确认</small></div></div>
        <div class="form-grid form-grid--three">
          <el-form-item label="工艺要求"><el-input v-model="formData.processRequirement" data-field="processRequirement" maxlength="2000" :rows="6" show-word-limit type="textarea" placeholder="填写工序、工法、精度或表面处理要求" /></el-form-item>
          <el-form-item label="技术要求"><el-input v-model="formData.technicalRequirement" data-field="technicalRequirement" maxlength="2000" :rows="6" show-word-limit type="textarea" placeholder="填写材料、尺寸、检验标准等技术要求" /></el-form-item>
          <el-form-item label="安全要求"><el-input v-model="formData.safetyRequirement" data-field="safetyRequirement" maxlength="2000" :rows="6" show-word-limit type="textarea" placeholder="填写设备、人员或现场安全注意事项" /></el-form-item>
        </div>
      </section>

      <section class="form-section">
        <div class="form-section__heading"><span>04</span><div><strong>扩展信息</strong><small>使用统一字段编辑器维护业务补充信息</small></div></div>
        <el-form-item :error="fieldErrors.customData" label="自定义字段">
          <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="formData.remark" data-field="remark" :rows="4" maxlength="500" show-word-limit type="textarea" placeholder="补充本次技术准备的说明" /></el-form-item>
      </section>

      <section v-if="formData.id" class="form-section">
        <div class="form-section__heading"><span>05</span><div><strong>其他附件</strong><small>编辑状态下可追加与当前准备单关联的文件</small></div></div>
        <div v-if="attachmentErrorMessage" class="technical-error-state">
          <el-alert :closable="false" :title="attachmentErrorMessage" show-icon type="error" />
          <el-button plain type="primary" @click="loadAttachments(formData.id)">重新加载</el-button>
        </div>
        <div class="attachment-uploader">
          <UploadFile v-model="uploadedUrl" :disabled="attachmentLoading" :file-size="16" :file-type="acceptedUploadTypes" :limit="1" @uploaded="handleUploaded" />
          <div v-if="uploadedFile" class="uploaded-file">
            <span><strong>{{ uploadedFile.name }}</strong><small>文件已上传，待关联</small></span>
            <el-button data-test="technical-attachment-submit" :loading="attachmentLoading" type="primary" @click="submitAttachment">关联到技术准备</el-button>
          </div>
        </div>
        <el-table v-loading="attachmentLoading" :data="attachments" empty-text="暂无其他附件" size="small">
          <el-table-column label="文件名" prop="fileName" />
        </el-table>
      </section>
    </el-form>

    <template #footer>
      <div class="dialog-action-bar">
        <span>上传并保存后立即生效，无需另行确认；后续可随时编辑</span>
        <div><el-button :disabled="submitLoading || formLoading" @click="closeForm">取消</el-button><el-button data-test="technical-submit" :disabled="submitLoading || formLoading || drawingUploading" :loading="submitLoading" type="primary" @click="submitForm">{{ drawingUploading ? '图纸上传中…' : '保存技术准备' }}</el-button></div>
      </div>
    </template>
  </Dialog>

</template>

<script lang="ts" setup>
import type { FormInstance } from 'element-plus'
import TechnicalProjectInfo from './TechnicalProjectInfo.vue'
import {
  ProjectTechnicalPrepareApi,
  getTechnicalDrawings,
  type TechnicalDrawingFile,
  type ProjectTechnicalPreparePageReqVO,
  type ProjectTechnicalPrepareSaveReqVO,
  type ProjectTechnicalPrepareVO
} from '@/api/project/technicalPrepare'
import { ProjectAttachmentApi, type ProjectAttachmentCreateReqVO, type ProjectAttachmentVO } from '@/api/project/attachment'
import * as UserApi from '@/api/system/user'
import { checkPermi } from '@/utils/permission'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'

defineOptions({ name: 'ProjectTechnicalPrepare' })

type FormMode = 'create' | 'update'
const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const OBJECT_CODE = 'project_technical_prepare'
const normalizePositiveLong = (value: unknown) => {
  const normalized = String(value ?? '').trim().replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return null
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return null
  return normalized
}

const canCreate = computed(() => checkPermi(['project:technical-prepare:create']))
const canUpdate = computed(() => checkPermi(['project:technical-prepare:update']))
const message = useMessage()
const loading = ref(false)
const errorMessage = ref('')
const queryProjectIdError = ref('')
const total = ref(0)
const list = ref<ProjectTechnicalPrepareVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectTechnicalPreparePageReqVO>({ pageNo: 1, pageSize: 10, prepareNo: undefined, projectId: undefined })
const runLatestListRequest = createLatestRequest()

const getList = async () => {
  await runLatestListRequest({
    request: ProjectTechnicalPrepareApi.getTechnicalPreparePage,
    args: [queryParams],
    onStart: () => { loading.value = true; errorMessage.value = '' },
    onSuccess: (data: PageResult<ProjectTechnicalPrepareVO[]>) => { list.value = data.list; total.value = data.total },
    onError: (error) => { errorMessage.value = error instanceof Error ? error.message : '技术准备记录加载失败，请重试'; message.error(errorMessage.value) },
    onFinish: () => { loading.value = false }
  })
}
const handleQuery = () => {
  const rawProjectId = queryParams.projectId?.trim() ?? ''
  if (rawProjectId) {
    const normalizedProjectId = normalizePositiveLong(rawProjectId)
    if (normalizedProjectId == null) { queryProjectIdError.value = '请输入有效的正整数 ID'; return }
    queryParams.projectId = normalizedProjectId
  } else queryParams.projectId = undefined
  queryProjectIdError.value = ''
  queryParams.pageNo = 1
  void getList()
}
const resetQuery = () => { queryFormRef.value?.resetFields(); queryProjectIdError.value = ''; handleQuery() }
const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detail = ref<ProjectTechnicalPrepareVO>()
const detailId = ref<string>()
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => await runLatestDetailRequest({
  request: ProjectTechnicalPrepareApi.getTechnicalPrepare,
  args: [id],
  onStart: () => { detailLoading.value = true; detailErrorMessage.value = '' },
  onSuccess: (data: ProjectTechnicalPrepareVO) => { detail.value = data },
  onError: (error) => { detailErrorMessage.value = error instanceof Error ? error.message : '技术准备详情加载失败，请重试' },
  onFinish: () => { detailLoading.value = false }
})
const openDetail = async (id: string) => {
  if (detailId.value !== id) detail.value = undefined
  detailId.value = id
  detailDialogVisible.value = true
  await loadDetail(id)
}
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }

interface TechnicalPrepareFormData {
  id?: string; prepareNo: string; projectId: string; technicalOwnerUserId?: string; drawingFiles: TechnicalDrawingFile[]
  drawingDescription: string; processRequirement: string; technicalRequirement: string; safetyRequirement: string
  customData: Record<string, unknown>; remark: string
}
interface UserOption { id: string; username: string; nickname?: string }
interface UploadedFileMetadata { url: string; name: string; type: string; size: number }
const formDialogVisible = ref(false)
const formTitle = ref('')
const formMode = ref<FormMode>('create')
const formLoading = ref(false)
const submitLoading = ref(false)
const drawingUploading = ref(false)
const drawingFileNames = ref<Record<string, string>>({})
const formErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formRequestId = ref(0)
const userOptions = ref<UserOption[]>([])
const fieldErrors = reactive({ prepareNo: '', projectId: '', customData: '' })
const customFieldsValid = ref(true)
const formData = reactive<TechnicalPrepareFormData>({
  id: undefined, prepareNo: '', projectId: '', technicalOwnerUserId: undefined, drawingFiles: [],
  drawingDescription: '', processRequirement: '', technicalRequirement: '', safetyRequirement: '', customData: {}, remark: ''
})
const acceptedUploadTypes = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'pdf', 'csv', 'zip', 'rar', '7z']
const drawingUrls = computed({
  get: () => formData.drawingFiles.map((file) => file.url),
  set: (urls: string | string[]) => {
    const list = Array.isArray(urls) ? urls : urls ? [urls] : []
    formData.drawingFiles = list.map((url) => ({ url, name: drawingFileNames.value[url] || getTechnicalDrawings({ drawingUrl: url })[0].name }))
  }
})
const handleDrawingUploaded = (file: UploadedFileMetadata) => { drawingFileNames.value[file.url] = file.name }
const attachments = ref<ProjectAttachmentVO[]>([])
const attachmentLoading = ref(false)
const attachmentErrorMessage = ref('')
const uploadedUrl = ref('')
const uploadedFile = ref<UploadedFileMetadata>()

const resetForm = () => {
  Object.assign(formData, { id: undefined, prepareNo: '', projectId: '', technicalOwnerUserId: undefined, drawingFiles: [], drawingDescription: '', processRequirement: '', technicalRequirement: '', safetyRequirement: '', customData: {}, remark: '' })
  drawingFileNames.value = {}; drawingUploading.value = false
  Object.assign(fieldErrors, { prepareNo: '', projectId: '', customData: '' })
  customFieldsValid.value = true
  formErrorMessage.value = ''; formLoading.value = false; submitLoading.value = false; attachmentErrorMessage.value = ''
  attachments.value = []; uploadedUrl.value = ''; uploadedFile.value = undefined; formRef.value?.resetFields()
}
const fillForm = (data: ProjectTechnicalPrepareVO) => {
  const drawingFiles = getTechnicalDrawings(data)
  drawingFileNames.value = Object.fromEntries(drawingFiles.map((file) => [file.url, file.name]))
  Object.assign(formData, {
  id: String(data.id), prepareNo: data.prepareNo, projectId: String(data.projectId), technicalOwnerUserId: data.technicalOwnerUserId == null ? undefined : String(data.technicalOwnerUserId),
  drawingFiles, drawingDescription: data.drawingDescription ?? '', processRequirement: data.processRequirement ?? '',
  technicalRequirement: data.technicalRequirement ?? '', safetyRequirement: data.safetyRequirement ?? '',
  customData: data.customData ? { ...data.customData } : {}, remark: data.remark ?? ''
  })
}
const loadUsers = async () => {
  const users = await UserApi.getSimpleUserList()
  userOptions.value = users.map((user) => ({ id: String(user.id), username: user.username, nickname: user.nickname }))
}
const loadAttachments = async (id: string, requestId = formRequestId.value) => {
  attachmentLoading.value = true; attachmentErrorMessage.value = ''
  try {
    const data = await ProjectAttachmentApi.list(OBJECT_CODE, id)
    if (requestId === formRequestId.value) attachments.value = data
    return true
  } catch (error) {
    if (requestId === formRequestId.value) attachmentErrorMessage.value = error instanceof Error ? error.message : '附件加载失败，请重试'
    return false
  } finally { if (requestId === formRequestId.value) attachmentLoading.value = false }
}
const loadFormDetail = async (id: string, requestId: number) => {
  formLoading.value = true; formErrorMessage.value = ''
  try {
    const data = await ProjectTechnicalPrepareApi.getTechnicalPrepare(id)
    if (requestId !== formRequestId.value) return
    fillForm(data); await loadAttachments(id, requestId)
  } catch (error) { if (requestId === formRequestId.value) formErrorMessage.value = error instanceof Error ? error.message : '技术准备详情加载失败，请重试' }
  finally { if (requestId === formRequestId.value) formLoading.value = false }
}
const openForm = async (mode: FormMode, id?: string) => {
  const requestId = ++formRequestId.value
  resetForm(); formMode.value = mode; formTitle.value = mode === 'create' ? '新增技术准备' : '编辑技术准备'; formDialogVisible.value = true
  if (mode === 'update' && id) await loadFormDetail(id, requestId)
  if (requestId === formRequestId.value) await nextTick()
}
const closeForm = () => { if (submitLoading.value || formLoading.value) return; formRequestId.value += 1; formDialogVisible.value = false }
const validateForm = () => {
  Object.assign(fieldErrors, { prepareNo: '', projectId: '', customData: '' }); formData.prepareNo = formData.prepareNo.trim()
  const normalizedProjectId = normalizePositiveLong(formData.projectId)
  if (!formData.prepareNo) fieldErrors.prepareNo = '请输入技术准备单号'
  if (!normalizedProjectId) fieldErrors.projectId = '请输入有效的正整数 ID'
  if (!customFieldsValid.value) fieldErrors.customData = '请先修正自定义字段'
  if (fieldErrors.prepareNo || !normalizedProjectId || fieldErrors.customData) return false
  formData.projectId = normalizedProjectId
  return true
}
const submitForm = async () => {
  if (submitLoading.value || formLoading.value || drawingUploading.value) return
  if (!validateForm()) return
  submitLoading.value = true; formErrorMessage.value = ''
  const data: ProjectTechnicalPrepareSaveReqVO = {
    ...(formMode.value === 'update' && formData.id ? { id: formData.id } : {}),
    prepareNo: formData.prepareNo,
    projectId: formData.projectId,
    technicalOwnerUserId: formData.technicalOwnerUserId || null,
    drawingFiles: formData.drawingFiles.map((file) => ({ ...file })),
    drawingDescription: formData.drawingDescription.trim(),
    processRequirement: formData.processRequirement.trim(),
    technicalRequirement: formData.technicalRequirement.trim(),
    safetyRequirement: formData.safetyRequirement.trim(),
    customData: formData.customData,
    remark: formData.remark.trim()
  }
  try {
    if (formMode.value === 'create') {
      const id = await ProjectTechnicalPrepareApi.createTechnicalPrepare(data)
      const createdId = normalizePositiveLong(id)
      if (!createdId) throw new Error('技术准备创建未返回有效 ID')
      formData.id = createdId
      message.success('技术准备已创建')
    } else {
      const result = await ProjectTechnicalPrepareApi.updateTechnicalPrepare(data)
      if (result !== true) throw new Error('技术准备更新未成功')
      message.success('技术准备已更新')
    }
    formRequestId.value += 1; formDialogVisible.value = false; await getList()
  } catch (error) { formErrorMessage.value = error instanceof Error ? error.message : '技术准备保存失败，请重试'; message.error(formErrorMessage.value) }
  finally { submitLoading.value = false }
}
const handleUploaded = (metadata: UploadedFileMetadata) => { uploadedFile.value = metadata }
const submitAttachment = async () => {
  if (attachmentLoading.value || !formData.id || !uploadedFile.value) return
  const file = uploadedFile.value
  const data: ProjectAttachmentCreateReqVO = { objectCode: OBJECT_CODE, bizId: formData.id, fileName: file.name, fileUrl: file.url, fileType: file.type, fileSize: file.size }
  attachmentLoading.value = true; attachmentErrorMessage.value = ''
  try {
    const id = await ProjectAttachmentApi.create(data)
    if (!normalizePositiveLong(id)) throw new Error('附件关联未返回有效 ID')
    uploadedUrl.value = ''; uploadedFile.value = undefined; await loadAttachments(formData.id); message.success('附件已关联')
  } catch (error) { attachmentErrorMessage.value = error instanceof Error ? error.message : '附件关联失败，请重试'; message.error(attachmentErrorMessage.value) }
  finally { attachmentLoading.value = false }
}

onMounted(() => { void loadUsers(); void getList() })
</script>

<style scoped>
.technical-page { --technical-ink: var(--ui-text, #102a4c); --technical-muted: var(--ui-text-secondary, #60738d); --technical-line: var(--ui-border, #dde5ef); --technical-gold: var(--ui-gold-600, #c88a24); display: grid; grid-template-columns: minmax(0, 1fr); min-width: 0; gap: 18px; color: var(--technical-ink); }
.technical-hero { position: relative; display: flex; min-height: 154px; align-items: center; justify-content: space-between; gap: 32px; overflow: hidden; padding: 30px 34px; border: 1px solid var(--technical-line); border-radius: var(--ui-radius-lg, 16px); background: linear-gradient(118deg, var(--ui-surface, #fff) 0%, var(--ui-canvas, #f4f7fb) 63%, var(--ui-gold-050, #fff7e8) 100%); box-shadow: var(--ui-shadow-card, 0 2px 8px rgb(14 42 82 / 6%), 0 12px 30px rgb(14 42 82 / 5%)); }
.technical-hero::after { position: absolute; top: -86px; right: 20%; width: 210px; height: 210px; border: 1px solid rgb(184 138 59 / 24%); border-radius: 50%; content: ''; }
.technical-eyebrow { color: var(--technical-gold); font-size: 12px; font-weight: 700; letter-spacing: .12em; }
.technical-hero h1 { margin: 8px 0 7px; color: #0b2740; font-family: Georgia, 'Noto Serif SC', serif; font-size: 30px; font-weight: 600; letter-spacing: .04em; }
.technical-hero p { max-width: 660px; margin: 0; color: var(--technical-muted); line-height: 1.7; }
.technical-hero__actions { z-index: 1; display: flex; align-items: center; gap: 22px; }
.technical-hero__metric { display: grid; min-width: 86px; text-align: right; }
.technical-hero__metric strong { font-family: Georgia, serif; font-size: 30px; font-weight: 500; }
.technical-hero__metric small { color: var(--technical-muted); }
.technical-flow { position: absolute; right: 150px; bottom: 24px; width: 260px; height: 42px; opacity: .7; transform: rotate(-7deg); }
.technical-flow__line { position: absolute; top: 20px; right: 0; left: 0; height: 1px; background: linear-gradient(90deg, transparent, var(--ui-gold-400, #e6b95c), var(--ui-gold-600, #c88a24), transparent); transform: skewX(-24deg); transform-origin: center; }
.technical-flow__node { position: absolute; top: 15px; width: 11px; height: 11px; border: 2px solid var(--ui-gold-600, #c88a24); border-radius: 50%; background: var(--ui-gold-050, #fff7e8); box-shadow: 0 0 0 4px rgb(200 138 36 / 10%); }
.technical-flow__node--one { left: 18%; }
.technical-flow__node--two { left: 54%; top: 8px; }
.technical-flow__node--three { right: 12%; top: 23px; }
.technical-filter-card, .technical-data-card { border: 1px solid var(--technical-line); border-radius: 16px; background: #fff; box-shadow: 0 10px 30px rgb(15 42 67 / 5%); }
.technical-filter-card { padding: 20px 22px; }
.technical-data-card { overflow: hidden; padding: 0 24px 18px; }
.section-heading { display: flex; min-height: 72px; align-items: center; justify-content: space-between; border-bottom: 1px solid #e8eef3; }
.section-heading > div { display: grid; gap: 4px; }
.section-heading span { color: #17324d; font-size: 16px; font-weight: 650; }
.section-heading small { color: var(--technical-muted); font-size: 12px; font-weight: 400; }
.section-heading--compact { min-height: auto; margin-bottom: 16px; padding-bottom: 12px; }
.section-heading__count { color: var(--technical-gold) !important; font-family: Georgia, serif; }
.technical-filter { display: grid; grid-template-columns: minmax(200px, 1.25fr) minmax(190px, 1fr) auto; gap: 12px 18px; align-items: end; }
.technical-filter :deep(.el-form-item) { margin: 0 0 16px; }
.technical-filter :deep(.el-form-item__content), .technical-filter :deep(.el-select) { width: 100%; }
.technical-filter__actions { min-width: 180px; }
.technical-error-state { display: flex; align-items: center; gap: 12px; padding: 16px 0; }
.technical-error-state :deep(.el-alert) { flex: 1; }
.technical-record-link { overflow: hidden; max-width: 100%; text-overflow: ellipsis; white-space: nowrap; display: block; padding: 0; border: 0; background: transparent; color: #174f78; cursor: pointer; font: inherit; font-weight: 650; text-align: left; }
.technical-record-link:hover { color: #b17e27; text-decoration: underline; text-underline-offset: 3px; }
.technical-record-id, .muted-text { display: block; margin-top: 4px; color: #8492a3; font-size: 12px; }
.technical-data-card :deep(.el-table) { --el-table-header-bg-color: #f4f7fa; --el-table-row-hover-bg-color: #f8fbfd; margin-top: 16px; }
.technical-data-card :deep(.el-table th.el-table__cell) { color: #476079; font-weight: 650; }
.technical-detail { min-height: 120px; }
.detail-summary { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 22px 24px; border: 1px solid #dce6ee; border-radius: 14px; background: linear-gradient(120deg, #f7fafc, #eef4f7); }
.detail-summary > div { display: grid; gap: 5px; }
.detail-summary span, .detail-summary small { color: var(--technical-muted); font-size: 12px; }
.detail-summary strong { color: #102f49; font-family: Georgia, 'Noto Serif SC', serif; font-size: 24px; }
.detail-section, .form-section { margin-top: 18px; padding: 20px 22px; border: 1px solid #e1e9f0; border-radius: 14px; background: #fff; }
.detail-section--drawing, .form-section--drawing { background: #fbfaf7; }
.detail-grid { display: grid; grid-template-columns: minmax(0, 1fr); margin: 0; }
.detail-grid > div { display: flex; align-items: baseline; flex-wrap: wrap; gap: 8px 24px; padding: 14px 16px; border-radius: 8px; background: #f3f8f6; }
.detail-grid dt, .requirement-grid dt { margin-bottom: 6px; color: #718096; font-size: 12px; }
.detail-grid dt { margin-bottom: 0; }
.detail-grid dd { font-weight: 600; }
.detail-grid dd, .requirement-grid dd { margin: 0; color: #203a53; line-height: 1.65; overflow-wrap: anywhere; }
.drawing-file { display: flex; align-items: center; gap: 14px; padding: 16px 18px; border: 1px solid #dfc693; border-radius: 12px; background: #fff; color: #6f4d14; text-decoration: none; }
.drawing-file + .drawing-file { margin-top: 8px; }
.drawing-file > span { display: grid; flex: 1; min-width: 0; gap: 3px; overflow-wrap: anywhere; }
.drawing-file small { color: #8a7654; }
.drawing-description { display: flex; gap: 8px; margin: 12px 2px 0; color: var(--technical-muted); font-size: 13px; line-height: 1.7; }
.drawing-description span { flex: 0 0 auto; color: #8a7654; font-weight: 650; }
.requirement-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; margin: 0; }
.requirement-grid > div { min-height: 128px; padding: 15px 16px; border-left: 3px solid #c59b55; border-radius: 8px; background: #f6f8fa; }
.detail-empty { padding: 18px; border: 1px dashed #ccd7e1; border-radius: 10px; color: var(--technical-muted); text-align: center; }
.detail-note { min-height: 56px; margin: 0; color: #42576c; line-height: 1.7; white-space: pre-wrap; }
.readonly-custom-fields { pointer-events: none; }
.readonly-custom-fields :deep(.custom-field-add), .readonly-custom-fields :deep(.custom-field-remove) { display: none; }
.form-intro { display: flex; align-items: flex-start; gap: 14px; padding: 16px 18px; border: 1px solid #dbe5ed; border-radius: 12px; background: #f6f9fb; }
.form-intro__index { padding: 5px 9px; border-radius: 999px; background: #143a58; color: #fff; font-size: 12px; }
.form-intro > div { display: grid; gap: 4px; }
.form-intro strong { color: #17324d; }
.form-intro p { margin: 0; color: var(--technical-muted); font-size: 13px; }
.technical-form { padding-bottom: 4px; }
.form-section__heading { display: flex; align-items: center; gap: 12px; margin-bottom: 18px; }
.form-section__heading > span { display: grid; width: 34px; height: 34px; place-items: center; border: 1px solid #dbc18e; border-radius: 50%; color: #9a6b1f; font-family: Georgia, serif; }
.form-section__heading > div { display: grid; gap: 3px; }
.form-section__heading strong { color: #17324d; font-size: 16px; }
.form-section__heading small { color: var(--technical-muted); font-size: 12px; }
.form-grid { display: grid; gap: 0 18px; }
.form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.technical-form :deep(.el-form-item__label) { color: #40566b; font-weight: 600; }
.technical-form :deep(.el-input), .technical-form :deep(.el-select) { width: 100%; }
.drawing-upload-field :deep(.el-form-item__content) { display: block; }
.attachment-uploader { padding: 16px; border: 1px dashed #c8d4df; border-radius: 12px; background: #f9fbfc; }
.uploaded-file { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-top: 12px; padding-top: 12px; border-top: 1px solid #e3e9ef; }
.uploaded-file > span { display: grid; gap: 3px; }
.uploaded-file small { color: var(--technical-muted); }
.dialog-action-bar { display: flex; align-items: center; justify-content: space-between; gap: 20px; text-align: left; }
.dialog-action-bar > span { color: var(--technical-muted); font-size: 12px; }
:deep(.technical-form-dialog .el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid #e5ebf0; background: rgb(255 255 255 / 96%); backdrop-filter: blur(8px); }
.technical-page :deep(button:focus-visible), .technical-page :deep(a:focus-visible), .technical-page :deep(.el-button:focus-visible) { outline: 3px solid rgb(40 120 232 / 28%); outline-offset: 2px; }

@media (max-width: 1023px) {
  .technical-filter { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .form-grid--three, .requirement-grid { grid-template-columns: 1fr; }
}
@media (max-width: 767px) {
  .technical-page { gap: 12px; }
  .technical-hero { min-height: auto; align-items: flex-start; padding: 22px 20px; }
  .technical-hero__metric { display: none; }
  .technical-hero h1 { font-size: 25px; }
  .technical-flow { right: 12px; bottom: 14px; width: 150px; opacity: .45; }
  .technical-filter-card, .technical-data-card { border-radius: 12px; }
  .technical-filter-card { padding: 18px 16px 2px; }
  .technical-data-card { padding: 0 14px 14px; }
  .technical-filter { grid-template-columns: 1fr; gap: 0; }
  .technical-filter__actions { min-width: 0; }
  .detail-grid, .form-grid--three { grid-template-columns: 1fr; }
  .detail-section, .form-section { padding: 16px; }
  .dialog-action-bar { align-items: stretch; flex-direction: column; }
  .dialog-action-bar > div { display: grid; grid-template-columns: 1fr 1fr; }
  .uploaded-file { align-items: stretch; flex-direction: column; }
}
@media (prefers-reduced-motion: reduce) {
  .technical-page *, .technical-page *::before, .technical-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; }
}
</style>
