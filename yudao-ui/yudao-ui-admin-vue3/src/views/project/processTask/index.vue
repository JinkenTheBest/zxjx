<template>
  <div class="process-task-page">
    <header class="process-task-hero">
      <div class="process-task-hero__copy">
        <p class="process-task-hero__eyebrow">生产执行 · 工序管理</p>
        <div class="process-task-hero__title-row">
          <span class="process-task-hero__icon" aria-hidden="true">
            <Icon icon="ep:operation" :size="24" />
          </span>
          <div>
            <h1>工序任务</h1>
            <p>统一查看工序计划、责任归属和执行进度，并完成派工、改派与撤回。</p>
          </div>
        </div>
      </div>
      <div class="process-task-hero__actions">
        <el-button
          v-if="canCreate"
          data-test="generate-from-template"
          type="primary"
          @click="openGenerateDialog"
        >
          <Icon class="mr-5px" icon="ep:plus" />从模板生成工序
        </el-button>
      </div>
      <div class="process-task-hero__trail" aria-hidden="true">
        <i></i><i></i><i></i>
      </div>
    </header>

    <ContentWrap class="process-task-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="process-task-card-heading">
        <div>
          <span>FILTERS</span>
          <h2>筛选工序任务</h2>
        </div>
        <p>支持按项目、工序和执行状态组合查询</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="process-task-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="88px"
      >
        <el-form-item :error="projectIdError" label="项目" prop="projectId">
          <ProjectSelect
            v-model="queryParams.projectId"
            data-field="projectId"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item label="工序编号" prop="processCode">
          <el-input
            v-model="queryParams.processCode"
            class="!w-200px"
            clearable
            placeholder="请输入工序编号"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="工序名称" prop="processName">
          <el-input
            v-model="queryParams.processName"
            class="!w-200px"
            clearable
            placeholder="请输入工序名称"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="执行状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-180px" clearable placeholder="全部状态">
            <el-option
              v-for="option in statusOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item class="process-task-filter-form__actions">
          <el-button data-test="query" type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button data-test="reset" @click="resetQuery">
            <Icon class="mr-5px" icon="ep:refresh" />重置
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="process-task-data-card" :body-style="{ padding: '0' }">
      <div class="process-task-data-card__header">
        <div>
          <span>PROCESS REGISTER</span>
          <h2>工序任务列表</h2>
        </div>
        <div class="process-task-result-count" aria-live="polite">
          <span>筛选结果</span>
          <strong>{{ total }}</strong>
          <small>条</small>
        </div>
      </div>

      <section v-if="errorMessage" class="process-task-state process-task-state--error" role="alert">
          <span class="process-task-state__icon"><Icon icon="ep:warning" :size="28" /></span>
          <div>
            <strong>工序任务暂时无法加载</strong>
            <p>{{ errorMessage }}</p>
          </div>
          <el-button data-test="list-retry" plain type="primary" @click="getList">重新加载</el-button>
        </section>

        <div v-if="!errorMessage || list.length" class="process-task-table-shell">
          <el-table
            v-loading="loading"
            class="process-task-table"
            :data="list"
            empty-text="暂无工序任务"
          >
            <el-table-column align="center" label="序号" type="index" width="70" />
            <el-table-column align="center" label="项目" prop="projectName" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.projectName?.trim() || (row.projectId ? '名称不可用' : '—') }}</template>
            </el-table-column>
          <el-table-column align="center" label="工序编号" prop="processCode" width="120" show-overflow-tooltip />
            <el-table-column label="工序名称" min-width="150" prop="processName" show-overflow-tooltip>
              <template #default="{ row }"><strong class="process-task-name">{{ row.processName }}</strong></template>
            </el-table-column>
            <el-table-column align="center" label="排序" prop="sortNo" width="72" />
            <el-table-column align="right" label="权重" prop="weightPercent" width="90">
              <template #default="{ row }">{{ row.weightPercent == null ? '-' : `${formatDecimalDisplay(row.weightPercent)}%` }}</template>
            </el-table-column>
            <el-table-column align="center" label="责任部门" prop="ownerDeptName" min-width="130">
              <template #default="{ row }">{{ row.ownerDeptName?.trim() || (row.ownerDeptId ? '名称不可用' : '未分配') }}</template>
            </el-table-column>
            <el-table-column align="center" label="责任人" prop="ownerUserName" min-width="120">
              <template #default="{ row }">{{ row.ownerUserName?.trim() || (row.ownerUserId ? '名称不可用' : '未分配') }}</template>
            </el-table-column>
            <el-table-column align="center" label="状态" width="112">
              <template #default="{ row }">
                <el-tag class="process-task-status" :type="getStatusMeta(row.status).type" effect="light">
                  {{ getStatusMeta(row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column align="right" label="进度" prop="progressPercent" width="90">
              <template #default="{ row }">
                <strong class="process-task-progress">
                  {{ row.progressPercent == null ? '-' : `${formatDecimalDisplay(row.progressPercent)}%` }}
                </strong>
              </template>
            </el-table-column>
            <el-table-column align="center" label="实际开始时间" prop="startTime" width="178">
              <template #default="{ row }">{{ displayTime(row.startTime) }}</template>
            </el-table-column>
            <el-table-column align="center" label="实际完成时间" prop="finishTime" width="178">
              <template #default="{ row }">{{ displayTime(row.finishTime) }}</template>
            </el-table-column>
            <el-table-column align="right" label="初始总工费" width="132" show-overflow-tooltip><template #default="{ row }">{{ row.netInitialLaborAmount ?? row.initialLaborAmount ?? '—' }}</template></el-table-column>
            <el-table-column align="right" label="累计追加工费" width="132" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.additionalLaborAmount, 2, true) }}</template></el-table-column>
            <el-table-column align="right" label="工序总工费" width="132" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.totalLaborAmount, 2, true) }}</template></el-table-column>
            <el-table-column align="right" label="目标产出数量" width="132"><template #default="{ row }">{{ row.targetQty ?? '—' }}</template></el-table-column>
            <el-table-column align="center" label="计划开始日期" prop="planStartDate" width="132">
              <template #default="{ row }">{{ displayDate(row.planStartDate) }}</template>
            </el-table-column>
            <el-table-column align="center" label="计划完成日期" prop="planFinishDate" width="132">
              <template #default="{ row }">{{ displayDate(row.planFinishDate) }}</template>
            </el-table-column>
            <el-table-column align="center" label="是否逾期" width="112">
              <template #default="{ row }"><el-tag :type="row.overdue ? 'danger' : 'info'">{{ row.overdue == null ? '日期缺失' : row.overdue ? '已逾期' : '未逾期' }}</el-tag></template>
            </el-table-column>
            <el-table-column align="right" label="逾期天数" width="100">
              <template #default="{ row }">{{ row.overdueDays == null ? '—' : `${row.overdueDays} 天` }}</template>
            </el-table-column>
            <el-table-column align="center" fixed="right" label="操作" width="260">
              <template #default="{ row }">
                <el-button :data-test="`detail-${row.id}`" link type="primary" @click="openDetail(row)">
                  详情
                </el-button>
                <template v-if="canUpdate && canAssign(row)">
                  <el-button
                    :data-test="`${row.ownerUserId ? 'reassign' : 'assign'}-${row.id}`"
                    link
                    type="primary"
                    v-hasPermi="['project:process-task:update']"
                    @click="openAssignment(row, 'assign')"
                  >
                    {{ row.ownerUserId ? '改派' : '派工' }}
                  </el-button>
                </template>
                <el-button
                  v-if="canUpdate && canWithdraw(row)"
                  :data-test="`withdraw-${row.id}`"
                  link
                  type="warning"
                  v-hasPermi="['project:process-task:update']"
                  @click="openAssignment(row, 'withdraw')"
                >
                  撤回
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <div class="process-task-empty" role="status">
                <span class="process-task-empty__icon"><Icon icon="ep:finished" :size="30" /></span>
                <strong>当前筛选下没有工序任务</strong>
                <p>可调整项目、工序或状态条件后重新搜索。</p>
                <el-button
                  v-if="canCreate"
                  data-test="generate-from-template-empty"
                  link
                  type="primary"
                  @click="openGenerateDialog"
                >
                  从模板生成工序
                </el-button>
              </div>
            </template>
          </el-table>
        </div>
        <div v-if="!errorMessage || list.length" class="process-task-pagination">
          <span>共 {{ total }} 条</span>
          <Pagination
            v-model:limit="queryParams.pageSize"
            v-model:page="queryParams.pageNo"
            :total="total"
            @pagination="getList"
          />
        </div>
    </ContentWrap>

  <Dialog v-model="generateDialogVisible" title="从模板生成工序" width="560px">
    <el-alert
      v-if="generateErrorMessage"
      :closable="false"
      :title="generateErrorMessage"
      show-icon
      type="error"
    />
    <el-alert
      v-if="generateOptionErrorMessage"
      class="mt-12px"
      :closable="false"
      :title="generateOptionErrorMessage"
      show-icon
      type="error"
    />
    <el-form :model="generateForm" label-width="100px">
      <el-form-item label="项目" required>
        <ProjectSelect
          v-model="generateForm.projectId"
          project-type="PROCESS"
          data-field="projectId"
          class="w-full"
        />
      </el-form-item>
      <el-form-item label="工序模板" required>
        <el-select
          v-model="generateForm.templateId"
          data-field="templateId"
          class="w-full"
          filterable
          placeholder="请选择工序模板"
        >
          <el-option
            v-for="template in templateOptions"
            :key="template.id"
            :label="`${template.templateCode} - ${template.templateName}`"
            :value="String(template.id)"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button data-test="generate-cancel" :disabled="generateLoading" @click="closeGenerateDialog()">取消</el-button>
      <el-button
        data-test="generate-submit"
        :loading="generateLoading"
        type="primary"
        @click="submitGenerate"
      >
        确认生成
      </el-button>
    </template>
  </Dialog>

    <Dialog
      v-model="detailDialogVisible"
      :fullscreen="false"
      max-height="calc(100vh - 190px)"
      scroll
      title="工序任务详情"
      width="920px"
      @close="closeDetail"
    >
      <template #title>
        <div class="process-task-detail-title">
          <span>工序任务详情</span>
          <small v-if="detail">{{ detail.processCode }} · {{ detail.processName }}</small>
        </div>
      </template>
      <div v-loading="detailLoading" class="process-task-detail">
        <section v-if="detailErrorMessage" class="process-task-detail__error" role="alert">
          <span class="process-task-state__icon"><Icon icon="ep:warning" :size="26" /></span>
          <div>
            <strong>工序任务详情暂时无法加载</strong>
            <p>{{ detailErrorMessage }}</p>
          </div>
          <el-button data-test="process-task-detail-retry" plain type="primary" @click="retryDetail">
            重试
          </el-button>
        </section>

        <template v-else-if="detail">
          <div class="process-task-detail__summary">
            <article>
              <span>执行状态</span>
              <el-tag :type="getStatusMeta(detail.status).type">{{ getStatusMeta(detail.status).label }}</el-tag>
            </article>
            <article>
              <span>当前进度</span>
              <strong>{{ detail.progressPercent == null ? '-' : `${formatDecimalDisplay(detail.progressPercent)}%` }}</strong>
            </article>
            <article>
              <span>工序权重</span>
              <strong>{{ detail.weightPercent == null ? '-' : `${formatDecimalDisplay(detail.weightPercent)}%` }}</strong>
            </article>
            <article>
              <span>执行顺序</span>
              <strong>{{ detail.sortNo ?? '-' }}</strong>
            </article>
          </div>

          <section class="process-task-detail__section">
            <header><Icon icon="ep:tickets" /><h3>任务基础信息</h3></header>
            <dl class="process-task-detail-grid">
              <div><dt>项目名称</dt><dd :title="detail.projectName || ''">{{ detail.projectName?.trim() || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
              <div><dt>工序编号</dt><dd :title="detail.processCode">{{ detail.processCode }}</dd></div>
              <div><dt>工序名称</dt><dd :title="detail.processName">{{ detail.processName }}</dd></div>
              <div><dt>含税原工费</dt><dd :title="formatTaxMoney(detail.initialLaborAmount)">{{ formatTaxMoney(detail.initialLaborAmount) }}</dd></div>
              <div><dt>税率</dt><dd>{{ detail.taxRate == null ? '—' : `${taxRateText(detail.taxRate)}%` }}</dd></div>
              <div><dt>税后工费</dt><dd :title="formatTaxMoney(detail.netInitialLaborAmount)">{{ formatTaxMoney(detail.netInitialLaborAmount) }}</dd></div>
              <div><dt>有效初始工费</dt><dd :title="formatTaxMoney(detail.netInitialLaborAmount ?? detail.initialLaborAmount)">{{ formatTaxMoney(detail.netInitialLaborAmount ?? detail.initialLaborAmount) }}</dd></div>
              <div><dt>累计追加工费</dt><dd :title="formatTaxMoney(detail.additionalLaborAmount, 2, true)">{{ formatTaxMoney(detail.additionalLaborAmount, 2, true) }}</dd></div>
              <div><dt>工序总工费</dt><dd :title="formatTaxMoney(detail.totalLaborAmount, 2, true)">{{ formatTaxMoney(detail.totalLaborAmount, 2, true) }}</dd></div>
              <div><dt>目标产出数量</dt><dd>{{ detail.targetQty ?? '—' }}</dd></div>
              <div><dt>工序模板</dt><dd>{{ detail.templateName?.trim() || (detail.templateId ? '名称不可用' : '—') }}</dd></div>
              <div><dt>责任部门</dt><dd>{{ detail.ownerDeptName?.trim() || (detail.ownerDeptId ? '名称不可用' : '未分配') }}</dd></div>
              <div><dt>责任人</dt><dd>{{ detail.ownerUserName?.trim() || (detail.ownerUserId ? '名称不可用' : '未分配') }}</dd></div>
            </dl>
          </section>

          <section class="process-task-detail__section">
            <header><Icon icon="ep:calendar" /><h3>计划与实际进度</h3></header>
            <dl class="process-task-detail-grid">
              <div><dt>是否逾期</dt><dd><el-tag :type="detail.overdue ? 'danger' : 'info'">{{ detail.overdue == null ? '日期缺失' : detail.overdue ? '已逾期' : '未逾期' }}</el-tag></dd></div>
              <div><dt>逾期天数</dt><dd>{{ detail.overdueDays == null ? '—' : `${detail.overdueDays} 天` }}</dd></div>
            </dl>
            <div class="process-task-schedule" aria-label="工序时间轨迹">
              <article>
                <i></i><span>计划开始</span><strong>{{ displayDate(detail.planStartDate) }}</strong>
              </article>
              <article>
                <i></i><span>实际开始</span><strong>{{ displayTime(detail.startTime) }}</strong>
              </article>
              <article>
                <i></i><span>实际完成</span><strong>{{ displayTime(detail.finishTime) }}</strong>
              </article>
              <article>
                <i></i><span>计划完成</span><strong>{{ displayDate(detail.planFinishDate) }}</strong>
              </article>
            </div>
          </section>

          <section class="process-task-detail__section">
            <header><Icon icon="ep:grid" /><h3>自定义字段</h3></header>
            <div v-if="getReadonlyCustomFields(detail.customData).length" class="process-task-custom-fields">
              <div v-for="field in getReadonlyCustomFields(detail.customData)" :key="field.name">
                <span>{{ field.name }}</span>
                <strong>{{ field.value }}</strong>
              </div>
            </div>
            <p v-else class="process-task-detail__empty-copy">暂无自定义字段</p>
          </section>

          <section class="process-task-detail__section">
            <header><Icon icon="ep:document" /><h3>任务备注</h3></header>
            <p class="process-task-detail__remark">{{ detail.remark || '暂无备注' }}</p>
          </section>
        </template>
        <div v-else class="process-task-detail__loading-copy">正在加载工序任务详情…</div>
      </div>
      <template #footer>
        <div class="process-task-detail__footer">
          <span>本详情仅展示当前工序任务的只读信息。</span>
          <el-button data-test="detail-close" @click="closeDetail">关闭</el-button>
        </div>
      </template>
    </Dialog>

    <Dialog v-model="assignmentDialogVisible" :title="assignmentTitle" width="min(660px, calc(100vw - 32px))">
    <el-form :model="assignmentForm" label-width="100px">
      <el-form-item v-if="assignmentMode !== 'withdraw'" label="部门" required>
        <el-select
          v-model="assignmentForm.ownerDeptId"
          data-field="ownerDeptId"
          class="w-full"
          clearable
          placeholder="请选择责任部门"
        >
          <el-option v-for="dept in deptOptions" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="assignmentMode !== 'withdraw'" label="负责人" required>
        <el-select
          v-model="assignmentForm.ownerUserId"
          data-field="ownerUserId"
          class="w-full"
          clearable
          placeholder="请选择负责人"
        >
          <el-option
            v-for="user in userOptions"
            :key="user.id"
            :label="user.nickname || user.username"
            :value="user.id"
          />
        </el-select>
      </el-form-item>
      <template v-if="assignmentMode !== 'withdraw'">
        <TaxMoneyFields
          v-model:tax-rate="assignmentForm.taxRate"
          :amount="assignmentForm.additionalLaborAmount"
          :disabled="actionLoading || !assignmentForm.additionalLaborAmount.trim()"
          net-label="税后追加工费（元）"
        >
          <el-form-item label="本次追加工费（含税，元）" label-position="top">
            <el-input v-model="assignmentForm.additionalLaborAmount" data-field="additionalLaborAmount" maxlength="19" inputmode="decimal" placeholder="选填" :disabled="actionLoading" />
          </el-form-item>
        </TaxMoneyFields>
        <el-form-item v-if="assignmentForm.additionalLaborAmount.trim()" label="工费日期" required>
          <el-date-picker v-model="assignmentForm.feeDate" data-field="feeDate" type="date" value-format="YYYY-MM-DD" :disabled-date="date => formatDisplayDate(date) < laborToday()" placeholder="请选择当天或未来日期" />
        </el-form-item>
        <el-alert :title="laborTimingNote(assignmentTarget?.startTime)" type="info" :closable="false" class="mb-4" />
      </template>
      <el-form-item :label="assignmentMode === 'withdraw' ? '撤回原因' : '派工原因'" :required="assignmentMode === 'withdraw'">
        <el-input
          v-model="assignmentForm.reason"
          data-field="reason"
          :maxlength="500"
          :rows="4"
          show-word-limit
          type="textarea"
        />
      </el-form-item>
      <p v-if="actionErrorMessage" class="process-task-assignment-error" role="alert">{{ actionErrorMessage }}</p>
    </el-form>
    <template #footer>
      <el-button data-test="assignment-cancel" :disabled="actionLoading" @click="() => closeAssignment()">取消</el-button>
      <el-button
        data-test="assignment-submit"
        :loading="actionLoading"
        type="primary"
        @click="submitAssignment"
      >
        确认
      </el-button>
    </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import { createLaborSubmission, laborTimingNote, validateLabor } from './assignmentLabor'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import type { ProjectProcessTaskAssignmentReqVO, ProjectProcessTaskVO } from '@/api/project/processTask'
import { ProjectProcessTaskApi } from '@/api/project/processTask'
import { ProjectBaseApi } from '@/api/project/base'
import { ProjectProcessTemplateApi, type ProjectProcessTemplateVO } from '@/api/project/processTemplate'
import * as DeptApi from '@/api/system/dept'
import * as UserApi from '@/api/system/user'
import { checkPermi } from '@/utils/permission'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

defineOptions({ name: 'ProjectProcessTask' })

type AssignmentMode = 'assign' | 'supplement' | 'withdraw'

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/

const normalizePositiveLong = (value: unknown) => {
  const normalized = String(value ?? '').trim().replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return null
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return null
  return normalized
}

const statusOptions = [
  { value: 'pending', label: '待开工', type: 'warning' as const },
  { value: 'in_progress', label: '进行中', type: 'primary' as const },
  { value: 'paused', label: '已暂停', type: 'warning' as const },
  { value: 'pending_review', label: '待交接审核', type: 'warning' as const },
  { value: 'finished', label: '已完工', type: 'success' as const },
  { value: 'rework', label: '返工', type: 'danger' as const },
  { value: 'canceled', label: '已取消', type: 'info' as const }
]

const getStatusMeta = (status: string) =>
  statusOptions.find((option) => option.value === status) ?? {
    label: '未知状态',
    type: 'info' as const
  }

const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '-' : '时间异常')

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

const canCreate = computed(() => checkPermi(['project:process-task:create']))
const canUpdate = computed(() => checkPermi(['project:process-task:update']))
const message = useMessage()
const loading = ref(false)
const errorMessage = ref('')
const projectIdError = ref('')
const total = ref(0)
const list = ref<ProjectProcessTaskVO[]>([])
const queryFormRef = ref()
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined as string | undefined,
  processCode: undefined as string | undefined,
  processName: undefined as string | undefined,
  status: undefined as string | undefined
})

const getList = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectProcessTaskApi.getProcessTaskPage(queryParams)
    list.value = data.list
    total.value = data.total
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '工序任务加载失败，请重试'
    message.error(errorMessage.value)
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  const rawProjectId = queryParams.projectId?.trim() ?? ''
  if (rawProjectId) {
    const normalizedProjectId = normalizePositiveLong(rawProjectId)
    if (normalizedProjectId == null) {
      projectIdError.value = '所选项目无效，请重新选择'
      return
    }
    queryParams.projectId = normalizedProjectId
  } else {
    queryParams.projectId = undefined
  }
  projectIdError.value = ''
  queryParams.pageNo = 1
  void getList()
}

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  projectIdError.value = ''
  handleQuery()
}

const generateDialogVisible = ref(false)
const generateLoading = ref(false)
const generateErrorMessage = ref('')
const generateOptionErrorMessage = ref('')
const generateForm = reactive({
  projectId: '',
  templateId: ''
})
const templateOptions = ref<ProjectProcessTemplateVO[]>([])

const loadGenerateOptions = async () => {
  generateOptionErrorMessage.value = ''
  try {
    const templates = await ProjectProcessTemplateApi.getProcessTemplatePage({ pageNo: 1, pageSize: 100 })
    templateOptions.value = templates.list
  } catch (error) {
    generateOptionErrorMessage.value = error instanceof Error ? error.message : '模板加载失败，请重试'
    message.error(generateOptionErrorMessage.value)
  }
}

const openGenerateDialog = () => {
  if (!canCreate.value) return
  generateForm.projectId = ''
  generateForm.templateId = ''
  generateErrorMessage.value = ''
  generateOptionErrorMessage.value = ''
  generateDialogVisible.value = true
  void loadGenerateOptions()
}

const closeGenerateDialog = (force = false) => {
  if (generateLoading.value && !force) return
  generateDialogVisible.value = false
  generateErrorMessage.value = ''
}

const submitGenerate = async () => {
  if (generateLoading.value) return
  const projectId = normalizePositiveLong(generateForm.projectId)
  const templateId = normalizePositiveLong(generateForm.templateId)
  if (projectId == null) {
    generateErrorMessage.value = '请选择项目'
    return
  }
  if (templateId == null) {
    generateErrorMessage.value = '工序模板 ID 必须是有效的正整数'
    return
  }
  generateForm.projectId = projectId
  generateForm.templateId = templateId
  generateLoading.value = true
  generateErrorMessage.value = ''
  try {
    const project = await ProjectBaseApi.getProject(projectId)
    if (project.projectType !== 'PROCESS') {
      generateErrorMessage.value = '工序生成失败：仅加工项目可以生成工序，请重新选择项目'
      return
    }
    const result = await ProjectProcessTaskApi.generateFromTemplate({ projectId, templateId })
    if (result === false) throw new Error('从模板生成工序失败')
    message.success('工序任务生成成功')
    closeGenerateDialog(true)
    await getList()
  } catch (error) {
    generateErrorMessage.value = error instanceof Error ? error.message : '工序任务生成失败，请重试'
    message.error(generateErrorMessage.value)
  } finally {
    generateLoading.value = false
  }
}

const canAssign = (row: ProjectProcessTaskVO) =>
  !loading.value && !errorMessage.value && row.projectType === 'PROCESS' &&
  ['pending', 'in_progress', 'paused'].includes(row.status)

const canWithdraw = (row: ProjectProcessTaskVO) =>
  !loading.value && !errorMessage.value && row.projectType === 'PROCESS' &&
  row.status === 'pending' && row.ownerDeptId != null && row.ownerUserId != null

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectProcessTaskVO>()
let detailRequestId = 0

const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  detailLoading.value = true
  detailErrorMessage.value = ''
  detail.value = undefined
  try {
    const data = await ProjectProcessTaskApi.getProcessTask(id)
    if (requestId === detailRequestId) detail.value = data
  } catch (error) {
    if (requestId === detailRequestId) {
      detailErrorMessage.value = getBusinessErrorMessage(error, '工序任务详情加载')
    }
  } finally {
    if (requestId === detailRequestId) detailLoading.value = false
  }
}

const openDetailById = async (id: string) => {
  detailId.value = id
  detailDialogVisible.value = true
  await loadDetail(id)
}
const openDetail = (row: ProjectProcessTaskVO) => openDetailById(row.id)

const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}

const closeDetail = () => {
  detailRequestId += 1
  detailDialogVisible.value = false
  detailLoading.value = false
  detailId.value = undefined
  detail.value = undefined
  detailErrorMessage.value = ''
}

const assignmentDialogVisible = ref(false)
const assignmentLoading = ref(false)
const actionLoading = computed(() => assignmentLoading.value)
const actionErrorMessage = ref('')
const assignmentMode = ref<AssignmentMode>('assign')
const assignmentTarget = ref<ProjectProcessTaskVO>()
const assignmentForm = reactive({
  ownerDeptId: undefined as string | undefined,
  ownerUserId: undefined as string | undefined,
  reason: '',
  additionalLaborAmount: '',
  taxRate: '0',
  feeDate: ''
})
const laborSubmission = createLaborSubmission(() => crypto.randomUUID())
const laborToday = () => formatDisplayDate(new Date())
interface DeptOption {
  id: string
  name: string
}

interface UserOption {
  id: string
  username: string
  nickname?: string
}

const deptOptions = ref<DeptOption[]>([])
const userOptions = ref<UserOption[]>([])

const assignmentTitle = computed(() => {
  if (assignmentMode.value === 'withdraw') return '撤回工序派工'
  if (assignmentMode.value === 'supplement') return '补派工序任务'
  return assignmentTarget.value?.ownerUserId ? '改派工序任务' : '派工工序任务'
})

const loadOwnerOptions = async () => {
  const [depts, users] = await Promise.all([DeptApi.getSimpleDeptList(), UserApi.getSimpleUserList()])
  deptOptions.value = depts.map((dept) => ({ id: String(dept.id), name: dept.name }))
  userOptions.value = users.map((user) => ({
    id: String(user.id),
    username: user.username,
    nickname: user.nickname
  }))
}

const openAssignment = async (row: ProjectProcessTaskVO, mode: AssignmentMode) => {
  if (!canUpdate.value || !(mode === 'withdraw' ? canWithdraw(row) : canAssign(row))) return
  assignmentTarget.value = row
  assignmentMode.value = mode
  actionErrorMessage.value = ''
  assignmentForm.ownerDeptId = mode === 'assign' && row.ownerDeptId != null
    ? String(row.ownerDeptId) : undefined
  assignmentForm.ownerUserId = mode === 'assign' && row.ownerUserId != null
    ? String(row.ownerUserId) : undefined
  assignmentForm.reason = ''
  assignmentForm.additionalLaborAmount = ''
  assignmentForm.taxRate = '0'
  assignmentForm.feeDate = laborToday()
  laborSubmission.reset()
  assignmentDialogVisible.value = true
  if (mode !== 'withdraw') await loadOwnerOptions()
}

const closeAssignment = (force = false) => {
  if (assignmentLoading.value && !force) return
  assignmentDialogVisible.value = false
  assignmentTarget.value = undefined
  actionErrorMessage.value = ''
}

const hasSelectedOwner = () => {
  const hasDept = deptOptions.value.some((dept) => dept.id === assignmentForm.ownerDeptId)
  const hasUser = userOptions.value.some((user) => user.id === assignmentForm.ownerUserId)
  return hasDept && hasUser
}

const submitAssignment = async () => {
  if (assignmentLoading.value) return
  const target = assignmentTarget.value
  if (!target) throw new Error('未选择工序任务')
  if (!canUpdate.value || !(assignmentMode.value === 'withdraw' ? canWithdraw(target) : canAssign(target))) return
  const reason = assignmentForm.reason.trim()
  if (assignmentMode.value === 'withdraw') {
    if (!reason) {
      message.warning('撤回原因不能为空')
      return
    }
  } else if (!hasSelectedOwner()) {
    message.warning('请选择有效的责任部门和负责人')
    return
  }

  if (assignmentMode.value !== 'withdraw') {
    const issue = validateLabor(assignmentForm.additionalLaborAmount, assignmentForm.feeDate, laborToday())
      || (assignmentForm.additionalLaborAmount.trim() ? taxRateError(assignmentForm.taxRate) : '')
    if (issue) { actionErrorMessage.value = `工序派工：${issue}`; return }
  }
  assignmentLoading.value = true
  actionErrorMessage.value = ''
  try {
    if (assignmentMode.value === 'withdraw') {
      await ProjectProcessTaskApi.withdrawProcessTask({ id: target.id, reason })
      message.success('工序派工已撤回')
    } else {
      const ownerDeptId = assignmentForm.ownerDeptId
      const ownerUserId = assignmentForm.ownerUserId
      if (ownerDeptId == null || ownerUserId == null) {
        message.warning('请选择有效的责任部门和负责人')
        return
      }
      const params: ProjectProcessTaskAssignmentReqVO = {
        id: target.id,
        ownerDeptId,
        ownerUserId,
        reason: reason || undefined,
        ...laborSubmission.prepare({
          id: target.id,
          action: assignmentMode.value,
          ownerDeptId,
          ownerUserId,
          reason: reason || undefined,
          additionalLaborAmount: assignmentForm.additionalLaborAmount,
          taxRate: taxRateText(assignmentForm.taxRate),
          feeDate: assignmentForm.feeDate
        })
      }
      if (assignmentMode.value === 'supplement') {
        await ProjectProcessTaskApi.supplementProcessTask(params)
        message.success('工序任务已补派')
      } else {
        await ProjectProcessTaskApi.assignProcessTask(params)
        message.success(target.ownerUserId ? '工序任务已改派' : '工序任务已派工')
      }
    }
    closeAssignment(true)
    await getList()
  } catch (error) {
    actionErrorMessage.value = error instanceof Error ? error.message : '派工操作失败，请重试'
    message.error(actionErrorMessage.value)
  } finally {
    assignmentLoading.value = false
  }
}

onMounted(() => {
  const route = useRoute(), sourcePath = route.fullPath
  let stop: (() => void) | undefined
  const activate = () => {
    if (stop || route.fullPath !== sourcePath) return
    stop = watch(() => route.query.sourceTaskId, value => {
      if (route.fullPath !== sourcePath || value == null) return
      closeDetail(); detailDialogVisible.value = true
      if (!checkPermi(['project:process-task:query'])) { detailErrorMessage.value = '工序来源查询失败：没有查看权限'; return }
      const id = typeof value === 'string' ? normalizePositiveLong(value) : null
      if (!id) { detailErrorMessage.value = '工序来源查询失败：来源标识无效'; return }
      void openDetailById(id)
    }, { immediate: true })
  }
  const deactivate = () => { stop?.(); stop = undefined; closeDetail() }
  onActivated(activate); onDeactivated(deactivate); onBeforeUnmount(deactivate); activate()
  void getList()
})
</script>

<style scoped>
.process-task-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.process-task-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.process-task-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.process-task-hero__copy { min-width: 0; }
.process-task-hero__eyebrow, .process-task-card-heading span, .process-task-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.process-task-hero__title-row { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.process-task-hero__icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.process-task-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.process-task-hero__title-row p { max-width: 720px; margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.process-task-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.process-task-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.process-task-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.process-task-hero__trail i:nth-child(1) { left: 0; } .process-task-hero__trail i:nth-child(2) { left: 48%; } .process-task-hero__trail i:nth-child(3) { right: 0; }

.process-task-filter-card, .process-task-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.process-task-data-card { overflow: hidden; }
.process-task-card-heading, .process-task-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.process-task-card-heading { margin-bottom: 18px; }
.process-task-card-heading h2, .process-task-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.process-task-card-heading p, .process-task-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.process-task-filter-form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; }
.process-task-assignment-error { color: var(--el-color-danger); overflow-wrap: anywhere; }
.process-task-filter-form__actions { margin-left: auto; }
.process-task-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.process-task-result-count { display: flex; min-width: 118px; align-items: baseline; justify-content: flex-end; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.process-task-result-count span, .process-task-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.process-task-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; line-height: 1; }

.process-task-state, .process-task-detail__error { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.process-task-state--permission { grid-template-columns: auto minmax(0, 1fr); border-left-color: var(--ui-gold-600); }
.process-task-state--permission > strong, .process-task-state--permission > p { grid-column: 2; }
.process-task-state__icon { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.process-task-state--permission .process-task-state__icon { color: var(--ui-blue-600); }
.process-task-state strong, .process-task-detail__error strong { color: var(--ui-text); font-size: 14px; }
.process-task-state p, .process-task-detail__error p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.process-task-table-shell { min-width: 0; overflow: hidden; }
.process-task-page :deep(.process-task-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.process-task-page :deep(.process-task-table .el-table__row td.el-table__cell) { height: 48px; color: var(--ui-text); font-size: 13px; }
.process-task-mono, .process-task-detail-grid dd { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.process-task-name, .process-task-progress { color: var(--ui-navy-800); font-weight: 600; }
.process-task-status { min-width: 76px; justify-content: center; font-weight: 600; }
.process-task-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.process-task-empty__icon { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.process-task-empty strong { color: var(--ui-text); font-size: 15px; } .process-task-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.process-task-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.process-task-pagination :deep(.pagination-container) { margin: 0; }

.process-task-detail-title { display: flex; align-items: baseline; gap: 12px; color: var(--ui-navy-950); font-size: 18px; font-weight: 700; }
.process-task-detail-title small { color: var(--ui-text-secondary); font-size: 12px; font-weight: 500; }
.process-task-detail { display: grid; gap: 16px; min-width: 0; }
.process-task-detail__error { margin: 0; }
.process-task-detail__summary { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.process-task-detail__summary article { display: grid; min-height: 84px; align-content: center; gap: 8px; padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.process-task-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.process-task-detail__summary span, .process-task-detail-grid dt, .process-task-custom-fields span, .process-task-schedule span { color: var(--ui-text-secondary); font-size: 12px; }
.process-task-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 20px; }
.process-task-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.process-task-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.process-task-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.process-task-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }
.process-task-detail-grid > div { display: grid; grid-template-columns: 112px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.process-task-detail-grid dt, .process-task-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.process-task-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.process-task-schedule { position: relative; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.process-task-schedule::before { position: absolute; top: 5px; right: 12%; left: 12%; height: 1px; background: var(--ui-border); content: ''; }
.process-task-schedule article { position: relative; z-index: 1; display: grid; justify-items: center; gap: 7px; text-align: center; }
.process-task-schedule i { width: 11px; height: 11px; border: 2px solid var(--ui-blue-600); border-radius: 50%; background: var(--ui-surface); }
.process-task-schedule article:first-child i, .process-task-schedule article:last-child i { border-color: var(--ui-gold-600); }
.process-task-schedule strong { color: var(--ui-text); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 12px; }
.process-task-custom-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 20px; }
.process-task-custom-fields > div { display: grid; grid-template-columns: minmax(100px, .7fr) minmax(0, 1.3fr); gap: 12px; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.process-task-custom-fields strong { color: var(--ui-text); font-size: 13px; overflow-wrap: anywhere; }
.process-task-detail__remark, .process-task-detail__empty-copy, .process-task-detail__loading-copy { margin: 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.process-task-detail__loading-copy { display: grid; min-height: 160px; place-items: center; }
.process-task-detail__footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.process-task-detail__footer span { color: var(--ui-text-secondary); font-size: 12px; }
.process-task-page :deep(.el-button:focus-visible), .process-task-page :deep(.el-input__wrapper:focus-within), .process-task-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }

@media (max-width: 1279px) { .process-task-page { padding: 0 0 24px; } .process-task-hero { padding: 20px 20px 24px; } .process-task-filter-form__actions { margin-left: 0; } }
@media (max-width: 960px) { .process-task-hero, .process-task-card-heading, .process-task-data-card__header, .process-task-pagination { align-items: flex-start; flex-direction: column; } .process-task-hero__actions { width: 100%; justify-content: flex-end; } .process-task-result-count { justify-content: flex-start; padding-left: 0; border-left: 0; } .process-task-detail__summary, .process-task-custom-fields { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 767px) {
  .process-task-hero { margin-inline: -4px; border-radius: 0 0 var(--ui-radius-lg) var(--ui-radius-lg); }
  .process-task-hero h1 { font-size: 25px; }
  .process-task-hero__actions, .process-task-state, .process-task-detail__error, .process-task-detail__footer { display: flex; align-items: stretch; flex-direction: column; }
  .process-task-detail__summary, .process-task-detail-grid, .process-task-custom-fields, .process-task-schedule { grid-template-columns: 1fr; }
  .process-task-schedule::before { display: none; }
  .process-task-schedule article { grid-template-columns: auto 1fr auto; justify-items: start; text-align: left; }
  .process-task-detail-grid > div { grid-template-columns: 1fr; gap: 5px; }
}
@media (prefers-reduced-motion: reduce) { .process-task-page *, .process-task-page *::before, .process-task-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>
