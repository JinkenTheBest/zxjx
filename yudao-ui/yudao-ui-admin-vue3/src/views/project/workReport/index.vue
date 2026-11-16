<template>
  <div class="work-report-page">
    <header class="work-report-hero">
      <div class="work-report-hero__copy">
        <p class="work-report-hero__eyebrow">生产执行 · 现场报工</p>
        <div class="work-report-hero__title-row">
          <span class="work-report-hero__icon" aria-hidden="true">
            <Icon icon="ep:notebook" :size="24" />
          </span>
          <div>
            <h1>工作汇报</h1>
            <p>按项目、工序和人员追踪完成数量、进度与现场记录。</p>
          </div>
        </div>
      </div>
      <div class="work-report-hero__actions">
        <el-button
          v-if="canCreateReport"
          data-test="work-report-create"
          type="primary"
          v-hasPermi="['project:work-report:create']"
          @click="openCreate"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增工作汇报
        </el-button>
      </div>
      <div class="work-report-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="work-report-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="work-report-card-heading">
        <div><span>FILTERS</span><h2>筛选工作汇报</h2></div>
        <p>选择工序任务并搜索后，将同步校验当前用户的新增资格</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="work-report-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="94px"
      >
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId">
          <ProjectSelect
            v-model="queryParams.projectId"
            data-field="query-projectId"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item :error="queryErrors.processTaskId" label="工序任务" prop="processTaskId">
          <FilterProcessTaskSelect v-model="queryParams.processTaskId" :project-id="queryParams.projectId" data-field="query-processTaskId" />
        </el-form-item>
        <el-form-item :error="queryErrors.reportUserId" label="汇报人" prop="reportUserId">
          <FilterUserSelect v-model="queryParams.reportUserId" data-field="query-reportUserId" />
        </el-form-item>
        <el-form-item label="开始日期" prop="reportDateBegin">
          <el-date-picker
            v-model="queryParams.reportDateBegin"
            class="!w-170px"
            placeholder="选择开始日期"
            type="date"
            value-format="YYYY-MM-DD"
          />
        </el-form-item>
        <el-form-item :error="queryErrors.reportDateEnd" label="结束日期" prop="reportDateEnd">
          <el-date-picker
            v-model="queryParams.reportDateEnd"
            class="!w-170px"
            placeholder="选择结束日期"
            type="date"
            value-format="YYYY-MM-DD"
          />
        </el-form-item>
        <el-form-item label="汇报状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-150px" clearable placeholder="全部状态">
            <el-option label="正常" value="normal" />
            <el-option label="已撤销" value="revoked" />
          </el-select>
        </el-form-item>
        <el-form-item class="work-report-filter-form__actions">
          <el-button data-test="work-report-query" type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button data-test="work-report-reset" @click="resetQuery">
            <Icon class="mr-5px" icon="ep:refresh" />重置
          </el-button>
        </el-form-item>
      </el-form>
      <div v-if="createTaskErrorMessage" class="work-report-create-notice" role="status">
        <Icon icon="ep:info-filled" />
        <span>{{ createTaskErrorMessage }}</span>
      </div>
    </ContentWrap>

    <ContentWrap class="work-report-data-card" :body-style="{ padding: '0' }">
      <div class="work-report-data-card__header">
        <div>
          <span>REPORT REGISTER</span>
          <h2>工作汇报列表</h2>
        </div>
        <div class="work-report-result-count" aria-live="polite">
          <span>筛选结果</span><strong>{{ total }}</strong><small>条</small>
        </div>
      </div>

        <section v-if="errorMessage" class="work-report-state work-report-state--error" role="alert">
          <span class="work-report-state__icon"><Icon icon="ep:warning" :size="28" /></span>
          <div><strong>工作汇报暂时无法加载</strong><p>{{ errorMessage }}</p></div>
          <el-button
            data-test="work-report-list-retry"
            plain
            type="primary"
            @click="getList"
          >
            重新加载
          </el-button>
        </section>

        <div v-if="!errorMessage || list.length" class="work-report-table-shell">
          <el-table v-loading="loading" class="work-report-table" :data="list" empty-text="暂无工作汇报">
            <el-table-column align="center" label="序号" type="index" width="70" />
            <el-table-column align="center" label="项目名称" prop="projectName" width="180" show-overflow-tooltip>
              <template #default="{ row }"><span class="work-report-mono">{{ row.projectName?.trim() || (row.projectId ? '名称不可用' : '—') }}</span></template>
            </el-table-column>
            <el-table-column align="center" label="工序名称" prop="processName" width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ row.processName?.trim() || '名称不可用' }}</template>
            </el-table-column>
            <el-table-column align="center" label="汇报人" prop="reportUserName" width="130" show-overflow-tooltip>
              <template #default="{ row }">{{ row.reportUserName?.trim() || '名称不可用' }}</template>
            </el-table-column>
            <el-table-column align="center" label="汇报日期" prop="reportDate" width="118" :formatter="(row) => displayDate(row.reportDate)" />
            <el-table-column align="right" label="本次数量" prop="completedQty" width="110">
              <template #default="{ row }"><strong class="work-report-number">{{ row.completedQty ?? '—' }}</strong></template>
            </el-table-column>
            <el-table-column align="right" label="进度" prop="progressPercent" width="90">
              <template #default="{ row }">
                <strong class="work-report-number">
                  {{ row.currentProgressPercent == null ? '-' : `${formatDecimalDisplay(row.currentProgressPercent)}%` }}
                </strong>
              </template>
            </el-table-column>
            <el-table-column label="汇报内容" min-width="240" prop="reportContent" show-overflow-tooltip />
            <el-table-column align="center" label="状态" prop="status" width="96">
              <template #default="{ row }">
                <el-tag class="work-report-status" :type="getStatusType(row.status)" effect="light">
                  {{ getStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column align="center" label="创建时间" prop="createTime" width="170" :formatter="(row) => displayTime(row.createTime)" />
            <el-table-column align="center" fixed="right" label="操作" width="150">
              <template #default="{ row }">
                <el-button
                  :data-test="`work-report-detail-${row.id}`"
                  link
                  type="primary"
                  @click="openDetail(row.id)"
                >
                  详情
                </el-button>
                <el-button
                  v-if="canUpdate && canEditReport(row)"
                  :data-test="`work-report-edit-${row.id}`"
                  link
                  type="primary"
                  v-hasPermi="['project:work-report:update']"
                  @click="openEdit(row.id)"
                >
                  编辑
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <div class="work-report-empty" role="status">
                <span class="work-report-empty__icon"><Icon icon="ep:document-checked" :size="30" /></span>
                <strong>当前筛选下没有工作汇报</strong>
                <p>可调整项目、工序、人员、日期或状态后重新搜索。</p>
              </div>
            </template>
          </el-table>
        </div>
        <div v-if="!errorMessage || list.length" class="work-report-pagination">
          <span>共 {{ total }} 条</span>
          <Pagination
            v-model:limit="queryParams.pageSize"
            v-model:page="queryParams.pageNo"
            :total="total"
            @pagination="getList"
          />
        </div>
    </ContentWrap>

    <Dialog
      v-model="detailDialogVisible"
      :fullscreen="false"
      max-height="calc(100vh - 190px)"
      scroll
      title="工作汇报详情"
      width="920px"
      @close="clearDetail"
    >
      <template #title>
        <div class="work-report-detail-title">
          <span>工作汇报详情</span><small v-if="detail">{{ detail.processName?.trim() || '工序名称不可用' }} · {{ displayDate(detail.reportDate) }}</small>
        </div>
      </template>
      <div v-loading="detailLoading" class="work-report-detail">
        <section v-if="detailErrorMessage" class="work-report-detail__error" role="alert">
          <span class="work-report-state__icon"><Icon icon="ep:warning" :size="26" /></span>
          <div><strong>工作汇报详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
          <el-button data-test="work-report-detail-retry" plain type="primary" @click="retryDetail">重试</el-button>
        </section>

        <template v-else-if="detail">
          <div class="work-report-detail__summary">
            <article>
              <span>汇报状态</span>
              <el-tag :type="getStatusType(detail.status)">{{ getStatusLabel(detail.status) }}</el-tag>
            </article>
            <article><span>本次数量</span><strong>{{ detail.completedQty ?? '—' }}</strong></article>
            <article>
              <span>当前工序进度</span>
              <strong>{{ detail.currentProgressPercent == null ? '-' : `${formatDecimalDisplay(detail.currentProgressPercent)}%` }}</strong>
            </article>
          </div>

          <section class="work-report-detail__section">
            <header><Icon icon="ep:tickets" /><h3>汇报基础信息</h3></header>
            <dl class="work-report-detail-grid">
              <div><dt>项目名称</dt><dd :title="detail.projectName">{{ detail.projectName?.trim() || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
              <div><dt>工序名称</dt><dd :title="detail.processName">{{ detail.processName?.trim() || '名称不可用' }}</dd></div>
              <div><dt>汇报人</dt><dd :title="detail.reportUserName">{{ detail.reportUserName?.trim() || '名称不可用' }}</dd></div>
              <div><dt>汇报部门</dt><dd :title="detail.reportDeptName">{{ detail.reportDeptName?.trim() || '名称不可用' }}</dd></div>
              <div><dt>汇报日期</dt><dd>{{ displayDate(detail.reportDate) }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ displayTime(detail.createTime) }}</dd></div>
            </dl>
          </section>

          <section class="work-report-detail__section">
            <header><Icon icon="ep:document" /><h3>现场汇报内容</h3></header>
            <div class="work-report-copy-grid">
              <article><span>汇报内容</span><p>{{ detail.reportContent || '暂无汇报内容' }}</p></article>
              <article><span>问题说明</span><p>{{ detail.problemDesc || '暂无问题说明' }}</p></article>
              <article><span>下一步计划</span><p>{{ detail.nextPlan || '暂无下一步计划' }}</p></article>
            </div>
          </section>

          <section class="work-report-detail__section">
            <header><Icon icon="ep:grid" /><h3>自定义字段</h3></header>
            <div v-if="getReadonlyCustomFields(detail.customData).length" class="work-report-readonly-fields">
              <div v-for="field in getReadonlyCustomFields(detail.customData)" :key="field.name">
                <span>{{ field.name }}</span><strong>{{ field.value }}</strong>
              </div>
            </div>
            <p v-else class="work-report-detail__empty-copy">暂无自定义字段</p>
          </section>

          <section class="work-report-detail__section">
            <header><Icon icon="ep:paperclip" /><h3>现场照片与附件</h3></header>
            <div v-if="detail.attachmentUrls?.length" class="work-report-attachments">
              <el-link
                v-for="(url, index) in detail.attachmentUrls"
                :key="url"
                :href="url"
                target="_blank"
                type="primary"
              >
                <Icon icon="ep:document" />附件 {{ index + 1 }}
              </el-link>
            </div>
            <p v-else class="work-report-detail__empty-copy">暂无现场照片或附件</p>
          </section>

          <section class="work-report-detail__section">
            <header><Icon icon="ep:clock" /><h3>操作记录</h3></header>
            <ProjectOperationLogPanel
              :scope="{
                type: 'object',
                projectId: detail.projectId,
                objectCode: 'project_work_report',
                bizId: detail.id
              }"
            />
          </section>
        </template>
        <div v-else class="work-report-detail__loading-copy">正在加载工作汇报详情…</div>
      </div>
      <template #footer>
        <div class="work-report-detail__footer">
          <span>详情仅展示只读内容，不提供编辑入口。</span>
          <el-button data-test="work-report-detail-close" @click="closeDetail">关闭</el-button>
        </div>
      </template>
    </Dialog>

    <Dialog
      v-model="formDialogVisible"
      :fullscreen="false"
      :title="formTitle"
      max-height="calc(100vh - 190px)"
      scroll
      width="900px"
    >
      <section v-if="formErrorMessage" class="work-report-form-error" role="alert">
        <Icon icon="ep:warning" :size="24" />
        <div><strong>工作汇报保存失败</strong><p>{{ formErrorMessage }}</p></div>
        <el-button
          data-test="work-report-form-error-dismiss"
          plain
          type="primary"
          @click="formErrorMessage = ''"
        >
          关闭提示
        </el-button>
      </section>

      <el-form ref="formRef" v-loading="formLoading" class="work-report-form" :model="formData" label-width="110px">
        <section class="work-report-form__section">
          <header><span>01</span><div><h3>汇报对象</h3><p>以下对象信息由当前工序与登录账号确定，不在此处修改。</p></div></header>
          <div class="work-report-form-grid">
            <el-form-item label="项目名称">
              <el-input :model-value="formProjectName || '项目名称不可用'" data-field="projectId" disabled />
            </el-form-item>
            <el-form-item label="工序任务 ID">
              <el-input v-model="formData.processTaskId" data-field="processTaskId" disabled />
            </el-form-item>
            <el-form-item label="汇报人 ID">
              <el-input v-model="formData.reportUserId" data-field="reportUserId" disabled />
            </el-form-item>
            <el-form-item label="汇报部门 ID">
              <el-input v-model="formData.reportDeptId" data-field="reportDeptId" disabled />
            </el-form-item>
            <el-form-item v-if="formMode === 'update'" label="状态">
              <el-input v-model="formData.status" disabled />
            </el-form-item>
          </div>
        </section>

        <section class="work-report-form__section">
          <header><span>02</span><div><h3>数量与进度</h3><p>按累计有效数量自动计算进度，报满后仍需点击完成工序。</p></div></header>
          <dl class="work-report-quantity-context">
            <div><dt>目标数量</dt><dd>{{ formTask?.targetQty ?? '—' }}</dd></div>
            <div><dt>累计已报</dt><dd>{{ formTask?.reportedQty ?? '—' }}</dd></div>
            <div><dt>剩余数量</dt><dd>{{ formTask?.remainingQty ?? '—' }}</dd></div>
            <div><dt>当前进度</dt><dd>{{ formTask?.progressPercent == null ? '—' : `${formatDecimalDisplay(formTask.progressPercent)}%` }}</dd></div>
          </dl>
          <div class="work-report-form-grid work-report-form-grid--three">
            <el-form-item label="汇报日期">
              <el-input
                :model-value="formData.reportDate"
                data-field="reportDate"
                readonly
              />
            </el-form-item>
            <el-form-item :error="fieldErrors.completedQty" label="完成数量" required>
              <el-input v-model="formData.completedQty" data-field="completedQty" inputmode="decimal" placeholder="本次数量，最多4位小数" />
            </el-form-item>
          </div>
          <p v-if="formQuantityFull" class="work-report-create-notice">数量已报满，请到工序详情点击“完成工序”。</p>
        </section>

        <details class="work-report-optional">
          <summary>补充信息（选填）</summary>
        <section class="work-report-form__section">
          <header><span>03</span><div><h3>现场内容</h3><p>记录已完成工作、现场问题和下一步安排。</p></div></header>
          <el-form-item label="汇报内容">
            <el-input
              v-model="formData.reportContent"
              data-field="reportContent"
              :rows="4"
              maxlength="4000"
              show-word-limit
              type="textarea"
            />
          </el-form-item>
          <div class="work-report-form-grid">
            <el-form-item label="问题说明">
              <el-input
                v-model="formData.problemDesc"
                data-field="problemDesc"
                :rows="3"
                maxlength="4000"
                type="textarea"
              />
            </el-form-item>
            <el-form-item label="下一步计划">
              <el-input
                v-model="formData.nextPlan"
                data-field="nextPlan"
                :rows="3"
                maxlength="4000"
                type="textarea"
              />
            </el-form-item>
          </div>
        </section>

        <section class="work-report-form__section">
          <header><span>04</span><div><h3>附件与扩展信息</h3><p>上传现场照片或附件，并以字段名称和字段内容维护自定义信息。</p></div></header>
          <el-form-item label="现场照片/附件">
            <UploadFile v-model="formData.attachmentUrls" :limit="10" />
          </el-form-item>
          <el-form-item :error="fieldErrors.customData" label="自定义字段">
            <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
          </el-form-item>
        </section>
        </details>
      </el-form>

      <template #footer>
        <div class="work-report-form__footer">
          <span>必填项校验通过后方可保存。</span>
          <div>
            <el-button :disabled="submitLoading || formLoading" @click="closeForm">取消</el-button>
            <el-button
              data-test="work-report-submit"
              :disabled="submitLoading || formLoading || !formTask || (formMode === 'create' && formQuantityFull)"
              :loading="submitLoading"
              type="primary"
              @click="submitForm"
            >
              保存
            </el-button>
          </div>
        </div>
      </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import FilterUserSelect from '@/views/project/shared/FilterUserSelect.vue'
import FilterProcessTaskSelect from '@/views/project/shared/FilterProcessTaskSelect.vue'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance } from 'element-plus'
import {
  ProjectWorkReportApi,
  type ProjectWorkReportPageReqVO,
  type ProjectWorkReportSaveReqVO,
  type ProjectWorkReportVO
} from '@/api/project/workReport'
import { ProjectProcessTaskApi, type ProjectProcessTaskVO } from '@/api/project/processTask'
import { checkPermi } from '@/utils/permission'
import { generateUUID } from '@/utils'
import { useUserStore } from '@/store/modules/user'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'

defineOptions({ name: 'ProjectWorkReport' })
type FormMode = 'create' | 'update'
const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const DECIMAL_PATTERN = /^(?:0|[1-9]\d*)(?:\.\d+)?$/
const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (
    !normalized ||
    !POSITIVE_LONG_PATTERN.test(normalized) ||
    (normalized.length === LONG_MAX.length && normalized > LONG_MAX)
  )
    return undefined
  return normalized
}
const normalizeDecimal = (value: unknown) => {
  const normalized = typeof value === 'string' ? value.trim() : ''
  return normalized && DECIMAL_PATTERN.test(normalized) ? normalized : undefined
}
const isPositiveDecimal = (value: unknown) => {
  const normalized = normalizeDecimal(value)
  if (!normalized) return false
  const [integerPart, fractionPart = ''] = normalized.split('.')
  return integerPart !== '0' || fractionPart.replace(/0+$/, '').length > 0
}
const getStatusLabel = (status: string) => ({ normal: '正常', revoked: '已撤销' })[status] ?? '未知状态'
const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '-' : '时间异常')
const getStatusType = (status: string) => {
  if (status === 'normal') return 'success' as const
  if (status === 'revoked') return 'info' as const
  return 'warning' as const
}
const formatReadonlyValue = (value: unknown): string => {
  if (value === null || value === undefined || value === '') return '-'
  if (Array.isArray(value)) {
    return value.length ? value.map((item) => formatReadonlyValue(item)).join('、') : '-'
  }
  if (typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>)
    return entries.length
      ? entries.map(([key, nestedValue]) => `${key}：${formatReadonlyValue(nestedValue)}`).join('；')
      : '-'
  }
  if (typeof value === 'boolean') return value ? '是' : '否'
  return typeof value === 'number' ? formatDecimalDisplay(value) : String(value)
}
const getReadonlyCustomFields = (customData?: Record<string, unknown>) =>
  Object.entries(customData ?? {}).map(([name, value]) => ({
    name,
    value: formatReadonlyValue(value)
  }))
const userStore = useUserStore()
const currentUserId = computed(() => String(userStore.getUser?.id || ''))
const currentDeptId = computed(() => String(userStore.getUser?.deptId || ''))
const canCreate = computed(() => checkPermi(['project:work-report:create']))
const canUpdate = computed(() => checkPermi(['project:work-report:update']))
const createTask = ref<ProjectProcessTaskVO>()
const createTaskErrorMessage = ref('')
let createTaskRequestId = 0
const canCreateReport = computed(
  () =>
    canCreate.value &&
    createTask.value?.status === 'in_progress' &&
    String(createTask.value.ownerUserId ?? '') === currentUserId.value
)
const message = useMessage()

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectWorkReportVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive({ projectId: '', processTaskId: '', reportUserId: '', reportDateEnd: '' })
const queryParams = reactive<ProjectWorkReportPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  processTaskId: undefined,
  reportUserId: undefined,
  reportDateBegin: undefined,
  reportDateEnd: undefined,
  status: undefined
})
const runLatestListRequest = createLatestRequest()
const validateQueryDate = () => {
  const { reportDateBegin, reportDateEnd } = queryParams
  const reversed = reportDateBegin && reportDateEnd && reportDateBegin > reportDateEnd
  queryErrors.reportDateEnd = reversed ? '结束日期不能早于开始日期' : ''
  return !reversed
}
const getList = async () => {
  if (!validateQueryDate()) return
  await runLatestListRequest({
    request: ProjectWorkReportApi.getWorkReportPage,
    args: [queryParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectWorkReportVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: (error) => {
      errorMessage.value = getBusinessErrorMessage(error, '报工列表加载')
      message.error(errorMessage.value)
    },
    onFinish: () => {
      loading.value = false
    }
  })
}
const handleQuery = () => {
  Object.assign(queryErrors, { projectId: '', processTaskId: '', reportUserId: '', reportDateEnd: '' })
  for (const field of ['projectId', 'processTaskId', 'reportUserId'] as const) {
    const value = queryParams[field]
    if (value?.trim()) {
      const normalized = normalizePositiveLong(value)
      if (!normalized) queryErrors[field] = '必须是有效的正整数'
      else queryParams[field] = normalized
    } else queryParams[field] = undefined
  }
  validateQueryDate()
  if (Object.values(queryErrors).some(Boolean)) return
  queryParams.pageNo = 1
  if (queryParams.processTaskId && canCreate.value) {
    const requestId = ++createTaskRequestId
    void loadCreateTask(queryParams.processTaskId, requestId)
  } else {
    createTaskRequestId += 1
    createTask.value = undefined
    createTaskErrorMessage.value = ''
  }
  void getList()
}
const loadCreateTask = async (id: string, requestId: number) => {
  createTask.value = undefined
  createTaskErrorMessage.value = ''
  try {
    const task = await ProjectProcessTaskApi.getProcessTask(id)
    if (requestId !== createTaskRequestId) return
    if (task.status !== 'in_progress' || String(task.ownerUserId ?? '') !== currentUserId.value) {
      createTaskErrorMessage.value = '当前工序不在进行中或不属于当前用户，不能新增工作汇报'
      return
    }
    const quantityIssue = getReportQuantityIssue(task)
    if (quantityIssue) {
      createTaskErrorMessage.value = quantityIssue
      return
    }
    createTask.value = task
  } catch (error) {
    if (requestId !== createTaskRequestId) return
    createTaskErrorMessage.value = getBusinessErrorMessage(error, '报工工序校验')
  }
}
watch(() => queryParams.projectId, () => {
  queryParams.processTaskId = undefined
}, { flush: 'sync' })

watch(() => queryParams.processTaskId, () => {
  createTaskRequestId += 1
  createTask.value = undefined
  createTaskErrorMessage.value = ''
}, { flush: 'sync' })

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}
watch(() => [queryParams.reportDateBegin, queryParams.reportDateEnd], validateQueryDate)
const canEditReport = (row: ProjectWorkReportVO) =>
  row.status === 'normal' && row.processStatus === 'in_progress' && String(row.reportUserId ?? '') === currentUserId.value

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectWorkReportVO>()
let detailRequestId = 0
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  await runLatestDetailRequest({
    request: ProjectWorkReportApi.getWorkReport,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
      detail.value = undefined
    },
    onSuccess: (data: ProjectWorkReportVO) => {
      if (requestId === detailRequestId) detail.value = data
    },
    onError: (error) => {
      if (requestId === detailRequestId)
        detailErrorMessage.value = getBusinessErrorMessage(error, '报工详情加载')
    },
    onFinish: () => {
      if (requestId === detailRequestId) detailLoading.value = false
    }
  })
}
const openDetail = async (id: string) => {
  detailId.value = id
  detailDialogVisible.value = true
  await loadDetail(id)
}
const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}
const clearDetail = () => {
  detailRequestId += 1
  detailLoading.value = false
  detailId.value = undefined
  detail.value = undefined
  detailErrorMessage.value = ''
}
const closeDetail = () => {
  detailDialogVisible.value = false
  clearDetail()
}

interface WorkReportFormData {
  id?: string
  requestId?: string
  projectId: string
  processTaskId: string
  reportUserId: string
  reportDeptId: string
  reportDate: string
  completedQty: string
  reportContent: string
  problemDesc: string
  nextPlan: string
  attachmentUrls: string[]
  customData: Record<string, unknown>
  status: string
}
const formDialogVisible = ref(false)
const formTitle = ref('')
const formMode = ref<FormMode>('create')
const formLoading = ref(false)
const submitLoading = ref(false)
const formErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formRequestId = ref(0)
const customFieldsValid = ref(true)
const formTask = ref<ProjectProcessTaskVO>()
const formQuantityFull = computed(() => formTask.value?.remainingQty != null && /^0(?:\.0+)?$/.test(String(formTask.value.remainingQty)))
const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const fieldErrors = reactive({
  reportDate: '',
  completedQty: '',
  customData: ''
})
const formData = reactive<WorkReportFormData>({
  projectId: '',
  processTaskId: '',
  reportUserId: '',
  reportDeptId: '',
  reportDate: '',
  completedQty: '',
  reportContent: '',
  problemDesc: '',
  nextPlan: '',
  attachmentUrls: [],
  customData: {},
  status: ''
})
const resetForm = () => {
  formTask.value = undefined
  formProjectName.value = ''
  Object.assign(formData, {
    id: undefined,
    requestId: undefined,
    projectId: '',
    processTaskId: '',
    reportUserId: currentUserId.value,
    reportDeptId: currentDeptId.value,
    reportDate: today(),
    completedQty: '',
    reportContent: '',
    problemDesc: '',
    nextPlan: '',
    attachmentUrls: [],
    customData: {},
    status: ''
  })
  customFieldsValid.value = true
  Object.assign(fieldErrors, {
    reportDate: '',
    completedQty: '',
    customData: ''
  })
  formErrorMessage.value = ''
  formRef.value?.resetFields()
}
const formProjectName = ref('')
const fillForm = (data: ProjectWorkReportVO, mode: FormMode) => {
  formProjectName.value = data.projectName || ''
  Object.assign(formData, {
    id: mode === 'update' ? data.id : undefined,
    requestId: mode === 'update' ? data.requestId : generateUUID(),
    projectId: data.projectId,
    processTaskId: data.processTaskId,
    reportUserId: data.reportUserId,
    reportDeptId: data.reportDeptId,
    reportDate: data.reportDate,
    completedQty: data.completedQty == null ? '' : String(data.completedQty),
    reportContent: data.reportContent ?? '',
    problemDesc: data.problemDesc ?? '',
    nextPlan: data.nextPlan ?? '',
    attachmentUrls: [...(data.attachmentUrls ?? [])],
    customData: { ...(data.customData ?? {}) },
    status: data.status
  })
}
const fillCreateForm = (task: ProjectProcessTaskVO) =>
  Object.assign(formData, {
    id: undefined,
    requestId: generateUUID(),
    projectId: task.projectId,
    processTaskId: task.id,
    reportUserId: currentUserId.value,
    reportDeptId: currentDeptId.value,
    status: 'normal'
  })
const openCreate = async () => {
  const requestId = ++formRequestId.value
  const task = createTask.value
  if (!task) {
    message.warning('请先查询一个当前用户负责且进行中的工序任务')
    return
  }
  resetForm()
  formMode.value = 'create'
  formTitle.value = '新增工作汇报'
  formDialogVisible.value = true
  formLoading.value = true
  try {
    const currentTask = await ProjectProcessTaskApi.getProcessTask(task.id)
    if (requestId !== formRequestId.value) return
    validateFormTask(currentTask)
    formTask.value = currentTask
    formProjectName.value = currentTask.projectName || ''
    fillCreateForm(currentTask)
  } catch (error) {
    if (requestId === formRequestId.value)
      formErrorMessage.value = getBusinessErrorMessage(error, '报工工序校验')
  } finally {
    if (requestId === formRequestId.value) formLoading.value = false
  }
}
const validateFormTask = (task: ProjectProcessTaskVO) => {
  if (task.status !== 'in_progress' || String(task.ownerUserId ?? '') !== currentUserId.value)
    throw new Error('报工加载失败：工序已完成、不在进行中或不属于当前用户')
  const quantityIssue = getReportQuantityIssue(task)
  if (quantityIssue) throw new Error(quantityIssue)
}
const getReportQuantityIssue = (task: ProjectProcessTaskVO) => {
  if (task.quantitySummaryError)
    return task.quantitySummaryError.replace(/^数量报工失败[：:]\s*/, '')
  if (task.targetQty == null || task.reportedQty == null || task.remainingQty == null)
    return '工序数量信息不完整，请核实工序目标及历史报工'
  return ''
}
const openEdit = async (id: string) => {
  const requestId = ++formRequestId.value
  resetForm()
  formMode.value = 'update'
  formTitle.value = '编辑工作汇报'
  formDialogVisible.value = true
  formLoading.value = true
  try {
    const data = await ProjectWorkReportApi.getWorkReport(id)
    if (requestId !== formRequestId.value) return
    if (!canEditReport(data)) throw new Error('报工编辑失败：仅可编辑本人进行中工序的正常报工')
    const task = await ProjectProcessTaskApi.getProcessTask(data.processTaskId)
    if (requestId !== formRequestId.value) return
    validateFormTask(task)
    formTask.value = task
    fillForm(data, 'update')
  } catch (error) {
    if (requestId === formRequestId.value)
      formErrorMessage.value = getBusinessErrorMessage(error, '报工编辑加载')
  } finally {
    if (requestId === formRequestId.value) formLoading.value = false
  }
}
const closeForm = (eventOrForce?: MouseEvent | boolean) => {
  const force = eventOrForce === true
  if (!force && (submitLoading.value || formLoading.value)) return
  formRequestId.value += 1
  formDialogVisible.value = false
  resetForm()
}
const validateForm = () => {
  Object.assign(fieldErrors, {
    reportDate: '',
    completedQty: '',
    customData: ''
  })
  formData.reportDate = formData.reportDate.trim()
  formData.completedQty = formData.completedQty.trim()
  formData.reportContent = formData.reportContent.trim()
  if (!formData.reportDate) fieldErrors.reportDate = '请选择汇报日期'
  if (!isPositiveDecimal(formData.completedQty) || (formData.completedQty.split('.')[1]?.length ?? 0) > 4)
    fieldErrors.completedQty = '报工提交失败：完成数量必须大于0，且最多保留4位小数'
  if (!customFieldsValid.value) fieldErrors.customData = '请修正空字段名称或重复字段名称'
  if (Object.values(fieldErrors).some(Boolean)) return undefined
  return Object.keys(formData.customData).length ? { ...formData.customData } : undefined
}
const submitForm = async () => {
  if (submitLoading.value || formLoading.value || !formTask.value || (formMode.value === 'create' && formQuantityFull.value)) return
  const customData = validateForm()
  if (Object.values(fieldErrors).some(Boolean)) return
  const data: ProjectWorkReportSaveReqVO = {
    ...(formMode.value === 'update' && formData.id ? { id: formData.id } : {}),
    requestId: formData.requestId,
    processTaskId: formData.processTaskId,
    reportUserId: formData.reportUserId,
    reportDeptId: formData.reportDeptId,
    reportDate: formData.reportDate,
    completedQty: formData.completedQty,
    reportContent: formData.reportContent,
    problemDesc: formData.problemDesc.trim() || undefined,
    nextPlan: formData.nextPlan.trim() || undefined,
    attachmentUrls: [...formData.attachmentUrls],
    customData
  }
  submitLoading.value = true
  formErrorMessage.value = ''
  try {
    if (formMode.value === 'create') {
      const id = await ProjectWorkReportApi.createWorkReport(data)
      if (!normalizePositiveLong(id)) throw new Error('工作汇报创建未返回有效 ID')
      message.success('工作汇报已创建')
    } else {
      if ((await ProjectWorkReportApi.updateWorkReport(data)) !== true)
        throw new Error('工作汇报更新未成功')
      message.success('工作汇报已更新')
    }
    closeForm(true)
    await getList()
  } catch (error) {
    formErrorMessage.value = getBusinessErrorMessage(error, '报工保存')
    message.error(formErrorMessage.value)
  } finally {
    submitLoading.value = false
  }
}

onMounted(() => {
  void getList()
})
</script>

<style scoped>
.work-report-quantity-context { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; padding: 12px 0; }
.work-report-quantity-context dt { color: var(--ui-text-secondary); font-size: 12px; }
.work-report-quantity-context dd { margin: 6px 0 0; color: var(--ui-navy-950); font-weight: 700; overflow: hidden; text-overflow: ellipsis; }
.work-report-optional > summary { padding: 14px 0; color: var(--ui-navy-950); cursor: pointer; font-weight: 600; }
.work-report-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.work-report-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.work-report-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.work-report-hero__copy { min-width: 0; }
.work-report-hero__eyebrow, .work-report-card-heading span, .work-report-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.work-report-hero__title-row { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.work-report-hero__icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.work-report-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.work-report-hero__title-row p { max-width: 680px; margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.work-report-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.work-report-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.work-report-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.work-report-hero__trail i:nth-child(1) { left: 0; } .work-report-hero__trail i:nth-child(2) { left: 48%; } .work-report-hero__trail i:nth-child(3) { right: 0; }

.work-report-filter-card, .work-report-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.work-report-data-card { overflow: hidden; }
.work-report-card-heading, .work-report-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.work-report-card-heading { margin-bottom: 18px; }
.work-report-card-heading h2, .work-report-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.work-report-card-heading p, .work-report-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.work-report-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; }
.work-report-filter-form__actions { margin-left: auto; }
.work-report-create-notice { display: flex; align-items: center; gap: 8px; margin: 0 0 15px; padding: 10px 12px; border-left: 3px solid var(--ui-warning); border-radius: var(--ui-radius-sm); color: var(--ui-text-secondary); background: var(--ui-gold-050); font-size: 12px; }
.work-report-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.work-report-result-count { display: flex; min-width: 118px; align-items: baseline; justify-content: flex-end; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.work-report-result-count span, .work-report-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.work-report-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; line-height: 1; }

.work-report-state, .work-report-detail__error, .work-report-form-error { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.work-report-state--permission { grid-template-columns: auto minmax(0, 1fr); border-left-color: var(--ui-gold-600); }
.work-report-state__icon { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.work-report-state--permission .work-report-state__icon { color: var(--ui-blue-600); }
.work-report-state strong, .work-report-detail__error strong, .work-report-form-error strong { color: var(--ui-text); font-size: 14px; }
.work-report-state p, .work-report-detail__error p, .work-report-form-error p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.work-report-table-shell { min-width: 0; overflow: hidden; }
.work-report-page :deep(.work-report-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.work-report-page :deep(.work-report-table .el-table__row td.el-table__cell) { height: 48px; color: var(--ui-text); font-size: 13px; }
.work-report-mono, .work-report-number, .work-report-detail-grid dd { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.work-report-number { color: var(--ui-navy-800); }
.work-report-status { min-width: 64px; justify-content: center; font-weight: 600; }
.work-report-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.work-report-empty__icon { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.work-report-empty strong { color: var(--ui-text); font-size: 15px; } .work-report-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.work-report-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.work-report-pagination :deep(.pagination-container) { margin: 0; }

.work-report-detail-title { display: flex; align-items: baseline; gap: 12px; color: var(--ui-navy-950); font-size: 18px; font-weight: 700; }
.work-report-detail-title small { color: var(--ui-text-secondary); font-size: 12px; font-weight: 500; }
.work-report-detail { display: grid; gap: 16px; min-width: 0; }
.work-report-detail__error { margin: 0; }
.work-report-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.work-report-detail__summary article { position: relative; display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.work-report-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.work-report-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; }
.work-report-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 22px; }
.work-report-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.work-report-detail__section, .work-report-form__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.work-report-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.work-report-detail__section h3, .work-report-form__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.work-report-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }
.work-report-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.work-report-detail-grid dt, .work-report-detail-grid dd { margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.work-report-detail-grid dt, .work-report-readonly-fields span, .work-report-copy-grid span { color: var(--ui-text-secondary); font-size: 12px; }
.work-report-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.work-report-copy-grid { display: grid; grid-template-columns: 1.3fr 1fr 1fr; gap: 12px; }
.work-report-copy-grid article { min-width: 0; padding: 13px; border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.work-report-copy-grid p { margin: 8px 0 0; color: var(--ui-text); font-size: 13px; line-height: 1.7; white-space: pre-wrap; overflow-wrap: anywhere; }
.work-report-readonly-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 20px; }
.work-report-readonly-fields > div { display: grid; grid-template-columns: minmax(100px, .7fr) minmax(0, 1.3fr); gap: 12px; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.work-report-readonly-fields strong { color: var(--ui-text); font-size: 13px; overflow-wrap: anywhere; }
.work-report-attachments { display: flex; flex-wrap: wrap; gap: 10px; }
.work-report-attachments :deep(.el-link) { gap: 6px; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.work-report-detail__empty-copy, .work-report-detail__loading-copy { margin: 0; color: var(--ui-text-secondary); font-size: 13px; }
.work-report-detail__loading-copy { display: grid; min-height: 160px; place-items: center; }
.work-report-detail__footer, .work-report-form__footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.work-report-detail__footer > span, .work-report-form__footer > span { color: var(--ui-text-secondary); font-size: 12px; }

.work-report-form-error { margin: 0 0 16px; }
.work-report-form { display: grid; gap: 16px; }
.work-report-form__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.work-report-form__section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.work-report-form__section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.work-report-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 18px; }
.work-report-form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.work-report-form :deep(.el-form-item) { margin-bottom: 16px; }
.work-report-form :deep(.el-form-item:last-child) { margin-bottom: 0; }
.work-report-form__footer > div { display: flex; gap: 10px; }

.work-report-page :deep(.el-button:focus-visible), .work-report-page :deep(.el-input__wrapper:focus-within), .work-report-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }

@media (max-width: 1279px) {
  .work-report-page { padding: 0 0 24px; }
  .work-report-hero { padding: 20px 20px 24px; }
  .work-report-filter-form__actions { margin-left: 0; }
  .work-report-form-grid--three { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 960px) {
  .work-report-hero, .work-report-card-heading, .work-report-data-card__header, .work-report-pagination { align-items: flex-start; flex-direction: column; }
  .work-report-hero__actions { width: 100%; justify-content: flex-end; }
  .work-report-result-count { justify-content: flex-start; padding-left: 0; border-left: 0; }
  .work-report-copy-grid { grid-template-columns: 1fr; }
}
@media (max-width: 767px) {
  .work-report-hero { margin-inline: -4px; border-radius: 0 0 var(--ui-radius-lg) var(--ui-radius-lg); }
  .work-report-hero h1 { font-size: 25px; }
  .work-report-hero__actions, .work-report-detail__footer, .work-report-form__footer { align-items: stretch; flex-direction: column; }
  .work-report-state, .work-report-detail__error, .work-report-form-error { display: flex; align-items: stretch; flex-direction: column; }
  .work-report-detail__summary, .work-report-detail-grid, .work-report-readonly-fields, .work-report-form-grid, .work-report-form-grid--three { grid-template-columns: 1fr; }
  .work-report-detail-grid > div { grid-template-columns: 1fr; gap: 5px; }
  .work-report-form__footer > div { justify-content: flex-end; }
}
@media (prefers-reduced-motion: reduce) {
  .work-report-page *, .work-report-page *::before, .work-report-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; }
}
</style>
