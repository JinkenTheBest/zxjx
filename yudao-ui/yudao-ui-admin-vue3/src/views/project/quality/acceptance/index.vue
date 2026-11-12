<template>
  <div class="quality-page quality-record-page">
    <header class="quality-page__hero" aria-labelledby="quality-acceptance-title">
      <div class="quality-page__heading">
        <span class="quality-page__heading-icon" aria-hidden="true">
          <Icon icon="ep:circle-check" :size="25" />
        </span>
        <div>
          <p class="quality-page__eyebrow">质量与交付 / 分批验收</p>
          <h1 id="quality-acceptance-title" class="quality-page__title">质量验收</h1>
          <p class="quality-page__description">
            按项目与验收单跟踪每个批次，保留合格、不合格与返工处理依据。
          </p>
        </div>
      </div>
      <div class="quality-page__hero-actions">
        <div class="quality-page__hero-meta" aria-label="质量验收说明">
          <span class="quality-page__meta-chip">分批可追溯</span>
          <small>验收记录由已提交的验收申请处理后生成</small>
        </div>
      </div>
    </header>

  <ContentWrap class="quality-page__filter-card">
    <div class="quality-card__heading">
      <div>
        <span class="quality-card__kicker">查询条件</span>
        <h2>筛选验收记录</h2>
      </div>
      <span class="quality-card__hint">项目名称、工序任务、验收单号与状态可组合查询</span>
    </div>
    <el-form
      ref="queryFormRef"
      class="quality-filter-form"
      :inline="true"
      :model="queryParams"
      label-position="top"
    >
      <el-form-item :error="queryProjectError" label="项目/订单" prop="projectId">
        <ProjectSelect
          v-model="queryParams.projectId"
          data-field="query-projectId"
          class="!w-240px"
          placeholder="请选择或检索项目/订单"
        />
      </el-form-item>
      <el-form-item :error="queryProcessTaskError" label="工序任务" prop="processTaskId">
        <FilterProcessTaskSelect v-model="queryParams.processTaskId" :project-id="queryParams.projectId" data-field="query-processTaskId" />
      </el-form-item>
      <el-form-item label="验收单号" prop="acceptanceNo">
        <el-input
          v-model="queryParams.acceptanceNo"
          clearable
          placeholder="请输入验收单号"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="验收状态" prop="status">
        <el-select v-model="queryParams.status" clearable placeholder="全部状态">
          <el-option label="验收合格" value="qualified" />
          <el-option label="部分合格" value="mixed" />
          <el-option label="验收不合格" value="unqualified" />
          <el-option label="已作废" value="voided" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button data-test="quality-acceptance-reset" @click="resetQuery">
          <Icon class="mr-5px" icon="ep:refresh" />重置
        </el-button>
        <el-button data-test="quality-acceptance-query" type="primary" @click="handleQuery">
          <Icon class="mr-5px" icon="ep:search" />查询
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap
    v-if="capacityLoaded && capacity.projectId === queryParams.projectId"
    class="quality-page__capacity-card"
  >
    <div class="quality-capacity__heading">
      <div>
        <span class="quality-card__kicker">项目验收概览</span>
        <h2>订单 {{ capacity.projectName || (capacity.projectId ? '名称不可用' : '—') }}</h2>
      </div>
      <span class="quality-capacity__status">
        <i aria-hidden="true"></i>
        {{ getCapacityStatusMeta(capacity.acceptanceStatus).label }}
      </span>
    </div>
    <div class="quality-capacity__grid">
      <article class="quality-capacity__item">
        <span>订单生产数量</span>
        <strong>{{ formatDecimalDisplay(capacity.productQty) }}</strong>
      </article>
      <article class="quality-capacity__item">
        <span>累计已验收</span>
        <strong>{{ formatDecimalDisplay(capacity.acceptedQty) }}</strong>
        <small>全部历史批次累计</small>
      </article>
      <article class="quality-capacity__item quality-capacity__item--accent">
        <span>本次可验收</span>
        <strong>{{ formatDecimalDisplay(capacity.remainingQty) }}</strong>
        <small>创建批次的数量上限</small>
      </article>
      <article class="quality-capacity__item quality-capacity__item--status">
        <span>订单验收进度</span>
        <el-tag :type="getCapacityStatusMeta(capacity.acceptanceStatus).type">
          {{ getCapacityStatusMeta(capacity.acceptanceStatus).label }}
        </el-tag>
        <small>由全部验收记录计算</small>
      </article>
    </div>
  </ContentWrap>
  <div v-if="capacityErrorMessage && queryParams.projectId" class="quality-capacity-error" role="alert">
    <span><Icon icon="ep:warning" :size="18" /></span>
    <p>验收概览暂时无法加载：{{ capacityErrorMessage }}</p>
    <el-button link type="primary" @click="retryCapacity">重试概览</el-button>
  </div>

  <ContentWrap class="quality-page__data-card">
    <div class="quality-data__toolbar">
      <div>
        <span class="quality-card__kicker">验收明细</span>
        <h2>分批验收记录</h2>
      </div>
    </div>
    <el-alert
      class="quality-data__notice"
      :closable="false"
      show-icon
      title="本页只展示验收结果；请先在“验收申请”创建并提交申请，再由验收人员处理。"
      type="info"
    />
    <div v-if="errorMessage" class="quality-page__state quality-page__state--error" data-state="error">
      <strong>验收记录暂时无法加载</strong>
      <span>{{ errorMessage }}</span>
      <el-button data-test="quality-acceptance-retry" plain type="primary" @click="getList">重新加载</el-button>
    </div>
    <div v-else-if="!loading && !list.length" class="quality-page__state quality-page__state--empty" data-state="empty">
      <strong>暂无质量验收记录</strong>
      <span>请先在“验收申请”创建并提交申请，处理完成后会在这里生成验收记录。</span>
    </div>
    <div v-if="!errorMessage || list.length" class="quality-table-shell">
    <el-table v-if="loading || list.length" v-loading="loading" :data="list" empty-text="暂无质量验收记录">
          <el-table-column label="验收单号" min-width="150" prop="acceptanceNo" show-overflow-tooltip />
      <el-table-column align="center" label="项目名称" prop="projectName" width="125"><template #default="{ row }">{{ row.projectName || (row.projectId ? '名称不可用' : '—') }}</template></el-table-column>
      <el-table-column align="center" label="检验人" prop="inspectorUserName" width="130"><template #default="{ row }">{{ row.inspectorUserName?.trim() || (row.inspectorUserId ? '名称不可用' : '未记录检验人') }}</template></el-table-column>
      <el-table-column align="right" label="本批数量" prop="batchQty" width="105" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
      <el-table-column align="right" label="合格数量" prop="qualifiedQty" width="105" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
      <el-table-column align="right" label="不合格数量" prop="unqualifiedQty" width="115" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
      <el-table-column align="center" label="验收日期" prop="acceptanceDate" width="120" :formatter="(row) => displayDate(row.acceptanceDate)" />
      <el-table-column align="center" label="状态" prop="status" width="90">
        <template #default="{ row }">
          <el-tag class="quality-status" :type="getRecordStatusMeta(row.status).type">
            {{ getRecordStatusMeta(row.status).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column align="center" label="结果" prop="result" width="90">
        <template #default="{ row }">
          {{ getResultLabel(row.result) }}
        </template>
      </el-table-column>
      <el-table-column label="检验备注" min-width="180" prop="remark" show-overflow-tooltip><template #default="{ row }">{{ row.remark?.trim() || '未记录意见' }}</template></el-table-column>
      <el-table-column align="center" fixed="right" label="操作" width="90">
        <template #default="{ row }">
          <el-button
            :data-test="`quality-acceptance-detail-${row.id}`"
            link
            type="primary"
            @click="openDetail(row.id)"
          >
            详情
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="quality-pagination">
      <span>共 {{ total }} 条验收记录</span>
      <Pagination
        v-model:limit="queryParams.pageSize"
        v-model:page="queryParams.pageNo"
        :total="total"
        @pagination="getList"
      />
    </div>
    </div>
  </ContentWrap>

  <el-drawer
    v-model="detailDrawerVisible"
    class="quality-detail-drawer"
    destroy-on-close
    size="min(760px, 100%)"
    @closed="clearDetail"
  >
    <template #header>
      <div class="quality-detail-drawer__header">
        <span>质量验收详情</span>
        <strong>{{ detail ? detail.acceptanceNo : '正在加载' }}</strong>
      </div>
    </template>
    <div v-loading="detailLoading" class="quality-detail">
      <section v-if="detailErrorMessage" class="quality-detail__state quality-detail__state--error" role="alert">
        <span class="quality-detail__state-icon"><Icon icon="ep:warning" :size="24" /></span>
        <div>
          <strong>验收详情暂时无法加载</strong>
          <p>{{ detailErrorMessage }}</p>
        </div>
        <el-button plain type="primary" @click="retryDetail">重试详情</el-button>
      </section>
      <template v-if="detail">
<ProjectTechnicalFiles :project-id="detail.projectId" :refresh-key="detail" />
        <section class="quality-detail__summary">
          <div>
            <span>验收单号</span>
            <strong>{{ detail.acceptanceNo }}</strong>
          </div>
          <el-tag :type="getRecordStatusMeta(detail.status).type">
            {{ getRecordStatusMeta(detail.status).label }}
          </el-tag>
        </section>

        <section class="quality-detail__section">
          <header class="quality-detail__section-heading">
            <span>01</span>
            <div><strong>批次结果</strong><small>数量与结果保留验收记录原始值</small></div>
          </header>
          <div class="quality-detail__metrics">
            <div><span>本批数量</span><strong>{{ formatDecimalDisplay(detail.batchQty) }}</strong></div>
            <div><span>合格数量</span><strong>{{ formatDecimalDisplay(detail.qualifiedQty) }}</strong></div>
            <div><span>不合格数量</span><strong>{{ formatDecimalDisplay(detail.unqualifiedQty) }}</strong></div>
            <div><span>验收结果</span><strong>{{ getResultLabel(detail.result) }}</strong></div>
          </div>
        </section>

        <section class="quality-detail__section">
          <header class="quality-detail__section-heading">
            <span>02</span>
            <div><strong>基础信息</strong><small>只读展示，不从当前项目状态反推历史内容</small></div>
          </header>
          <dl class="quality-detail__grid">
            <div><dt>项目名称</dt><dd>{{ detail.projectName || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
            <div><dt>工序名称</dt><dd>{{ detail.processName || (detail.processTaskId ? '名称不可用' : '—') }}</dd></div>
            <div><dt>验收类型</dt><dd>{{ getAcceptanceTypeLabel(detail.acceptanceType) }}</dd></div>
            <div><dt>验收日期</dt><dd>{{ displayDate(detail.acceptanceDate) }}</dd></div>
            <div><dt>检验人</dt><dd>{{ detail.inspectorUserName?.trim() || (detail.inspectorUserId ? '名称不可用' : '未记录检验人') }}</dd></div>
            <div><dt>来源验收单号</dt><dd>{{ detail.sourceAcceptanceNo || (detail.sourceAcceptanceId ? '单号不可用' : '—') }}</dd></div>
            <div><dt>返修单号</dt><dd>{{ detail.reworkNo || (detail.reworkId ? '单号不可用' : '—') }}</dd></div>
            <div class="quality-detail__grid-wide"><dt>检验备注</dt><dd>{{ detail.remark?.trim() || '未记录意见' }}</dd></div>
          </dl>
        </section>

        <section class="quality-detail__section">
          <header class="quality-detail__section-heading">
            <span>03</span>
            <div><strong>验收依据</strong><small>附件与扩展字段保留原始记录</small></div>
          </header>
          <div v-if="detail.attachmentUrls?.length" class="quality-detail__attachments">
            <el-link
              v-for="(url, index) in detail.attachmentUrls"
              :key="`${url}-${index}`"
              :href="url"
              :underline="false"
              target="_blank"
              type="primary"
            >
              <Icon icon="ep:paperclip" :size="15" />附件 {{ index + 1 }}
            </el-link>
          </div>
          <p v-else class="quality-detail__muted">暂无验收附件</p>
          <dl v-if="getCustomFieldEntries(detail.customData).length" class="quality-detail__custom-fields">
            <div v-for="([key, value], index) in getCustomFieldEntries(detail.customData)" :key="`${key}-${index}`">
              <dt>{{ key }}</dt>
              <dd>{{ formatCustomFieldValue(value) }}</dd>
            </div>
          </dl>
          <p v-else class="quality-detail__muted">暂无自定义字段</p>
        </section>
      </template>
      <div v-else-if="!detailErrorMessage && !detailLoading" class="quality-detail__empty">暂无验收详情</div>
    </div>
  </el-drawer>

  <Dialog v-model="dialogVisible" title="新增分批验收" width="760px">
    <div class="quality-dialog__intro">
      <span class="quality-dialog__intro-icon"><Icon icon="ep:document-add" :size="22" /></span>
      <div>
        <strong>登记真实验收批次</strong>
        <p>数量最多保留 4 位小数；提交后将进入后续入库或返工流程。</p>
      </div>
    </div>
    <el-alert
      v-if="formErrorMessage"
      class="quality-form__error"
      :closable="false"
      show-icon
      :title="formErrorMessage"
      type="error"
    >
      <template #default>
        <el-button link type="danger" @click="submitCreate">重试保存</el-button>
      </template>
    </el-alert>
    <el-alert
      v-if="formCapacityErrorMessage"
      class="quality-form__error"
      :closable="false"
      show-icon
      title="验收概览未加载，无法校验剩余可验收数量"
      type="warning"
    >
      <template #default>
        <el-button link type="warning" @click="loadFormCapacity">重试概览</el-button>
      </template>
    </el-alert>
    <el-alert
      v-if="formCapacityLoaded"
      class="mb-16px"
      :closable="false"
      :title="`该订单已验收 ${formCapacity.acceptedQty}，本次最多可验收 ${formCapacity.remainingQty}`"
      show-icon
      type="success"
    />
    <el-form
      ref="formRef"
      class="quality-form"
      :model="formData"
      :rules="formRules"
      label-position="top"
    >
      <section class="quality-form__section">
        <div class="quality-form__section-heading">
          <span>01</span>
          <div><strong>批次基础信息</strong><small>标识验收对象与发生日期</small></div>
        </div>
        <div class="quality-form__grid">
      <el-form-item label="验收单号" prop="acceptanceNo">
        <el-input v-model="formData.acceptanceNo" maxlength="64" placeholder="请输入验收单号" />
      </el-form-item>
      <el-form-item :error="formProjectError" label="项目/订单" prop="projectId">
        <ProjectSelect
          v-model="formData.projectId"
          data-field="form-projectId"
          class="!w-100%"
          placeholder="请选择或检索项目/订单"
          @change="handleFormProjectChange"
        />
      </el-form-item>
      <el-form-item label="验收日期" prop="acceptanceDate">
        <el-date-picker
          v-model="formData.acceptanceDate"
          class="!w-100%"
          placeholder="请选择验收日期"
          type="date"
          value-format="YYYY-MM-DD"
        />
      </el-form-item>
        </div>
      </section>
      <section class="quality-form__section">
        <div class="quality-form__section-heading">
          <span>02</span>
          <div><strong>数量与结果</strong><small>合格与不合格数量之和必须等于本批数量</small></div>
        </div>
      <el-row :gutter="16">
        <el-col :span="8">
          <el-form-item label="本批数量" prop="batchQty">
            <el-input
              v-model="formData.batchQty"
              data-field="form-batchQty"
              class="!w-100%"
              inputmode="decimal"
              placeholder="0.0000"
            />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="合格数量" prop="qualifiedQty">
            <el-input
              v-model="formData.qualifiedQty"
              data-field="form-qualifiedQty"
              class="!w-100%"
              inputmode="decimal"
              placeholder="0.0000"
            />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="不合格数量" prop="unqualifiedQty">
            <el-input
              v-model="formData.unqualifiedQty"
              data-field="form-unqualifiedQty"
              class="!w-100%"
              inputmode="decimal"
              placeholder="0.0000"
            />
          </el-form-item>
        </el-col>
      </el-row>
      </section>
      <template v-if="hasUnqualifiedQuantity">
        <section class="quality-form__section quality-form__section--warning">
          <div class="quality-form__section-heading">
            <span>03</span>
            <div><strong>返工处理</strong><small>存在不合格数量时必须填写</small></div>
          </div>
        <el-form-item label="返工原因" required>
          <el-input
            v-model="formData.reworkReason"
            :maxlength="500"
            :rows="3"
            placeholder="请输入不合格原因"
            show-word-limit
            type="textarea"
          />
        </el-form-item>
        <el-form-item label="返工要求" required>
          <el-input
            v-model="formData.reworkRequirement"
            :maxlength="500"
            :rows="3"
            placeholder="请输入返工处理要求"
            show-word-limit
            type="textarea"
          />
        </el-form-item>
        </section>
      </template>
      <section class="quality-form__section">
        <div class="quality-form__section-heading">
          <span>{{ hasUnqualifiedQuantity ? '04' : '03' }}</span>
          <div><strong>附件与补充信息</strong><small>上传验收依据并维护扩展字段</small></div>
        </div>
      <el-form-item label="验收附件" prop="attachmentUrls">
        <UploadFile v-model="formData.attachmentUrls" :limit="5" />
      </el-form-item>
      <el-form-item label="自定义字段" prop="customData">
        <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          :maxlength="500"
          :rows="3"
          show-word-limit
          type="textarea"
        />
      </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button
        :loading="submitLoading"
        data-test="quality-acceptance-submit"
        type="primary"
        @click="submitCreate"
      >保存验收</el-button>
    </template>
  </Dialog>
  </div>
</template>

<script lang="ts" setup>
import ProjectTechnicalFiles from '@/views/project/shared/ProjectTechnicalFiles.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import FilterProcessTaskSelect from '@/views/project/shared/FilterProcessTaskSelect.vue'
import { formatDisplayDate } from '@/utils/dateDisplay'
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectAcceptanceApi,
  type ProjectAcceptanceCapacityVO,
  type ProjectAcceptancePageReqVO,
  type ProjectAcceptanceSaveReqVO,
  type ProjectAcceptanceVO
} from '@/api/project/quality/acceptance'
import { clearReworkDetailsWhenQualified } from './reworkDetails.mjs'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import {
  quantityExceeds,
  sumScaledQuantities,
  toScaledQuantity
} from '@/views/project/shared/quantity.mjs'

defineOptions({ name: 'ProjectAcceptanceRecord' })

type StatusTagType = 'success' | 'warning' | 'danger' | 'info'
type AcceptanceQueryParams = Omit<ProjectAcceptancePageReqVO, 'projectId'> & {
  projectId?: string
}
type AcceptanceCapacity = Omit<
  ProjectAcceptanceCapacityVO,
  'projectId' | 'productQty' | 'acceptedQty' | 'remainingQty'
> & {
  projectId: string
  productQty: string
  acceptedQty: string
  remainingQty: string
}
type AcceptanceFormData = Omit<
  ProjectAcceptanceSaveReqVO,
  'attachmentUrls' | 'projectId' | 'batchQty' | 'qualifiedQty' | 'unqualifiedQty' | 'customData'
> & {
  attachmentUrls: string[]
  projectId: string
  batchQty: string
  qualifiedQty: string
  unqualifiedQty: string
  customData: Record<string, unknown>
}

const message = useMessage()
const confirmAction = (content: string) =>
  confirmProjectAction((messageContent) => message.confirm(messageContent), content)
const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectAcceptanceVO[]>([])
const listRequestId = ref(0)
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<AcceptanceQueryParams>({
  pageNo: 1,
  pageSize: 10,
  acceptanceNo: undefined,
  projectId: undefined,
  processTaskId: undefined,
  status: undefined
})

const capacity = reactive<AcceptanceCapacity>({
  projectId: '',
  productQty: '0',
  acceptedQty: '0',
  remainingQty: '0',
  acceptanceStatus: 'pending'
})
const capacityLoaded = ref(false)
const capacityErrorMessage = ref('')
const capacityRequestId = ref(0)
const queryProjectError = ref('')
const queryProcessTaskError = ref('')
const formProjectError = ref('')
const customFieldsValid = ref(true)
const LONG_MAX = '9223372036854775807'

const capacityStatusMeta: Record<string, { label: string; type: StatusTagType }> = {
  pending: { label: '未验收', type: 'info' },
  partial: { label: '部分验收', type: 'warning' },
  completed: { label: '全部验收', type: 'success' }
}
const recordStatusMeta: Record<string, { label: string; type: StatusTagType }> = {
  qualified: { label: '验收合格', type: 'success' },
  mixed: { label: '部分合格', type: 'warning' },
  unqualified: { label: '验收不合格', type: 'danger' },
  voided: { label: '已作废', type: 'info' }
}

const getCapacityStatusMeta = (status: string) =>
  capacityStatusMeta[status] ?? { label: status ? '未知状态' : '—', type: 'info' as const }
const getRecordStatusMeta = (status: string) =>
  recordStatusMeta[status] ?? { label: status ? '未知状态' : '—', type: 'info' as const }
const getResultLabel = (result: string) =>
  ({ qualified: '合格', mixed: '部分合格', unqualified: '不合格' })[result] ?? (result ? '未知结果' : '未记录检验结果')
const getAcceptanceTypeLabel = (value?: string) =>
  ({ initial: '初验', reinspection: '复验' })[value || ''] ?? (value ? '未知类型' : '—')
const displayDate = (value: unknown) => value == null || value === '' ? '未记录检验日期' : formatDisplayDate(value, '日期异常')

const getCustomFieldEntries = (customData?: Record<string, unknown>) =>
  Object.entries(customData ?? {})

const formatCustomFieldValue = (value: unknown): string => {
  if (value == null || value === '') return '-'
  if (Array.isArray(value)) return value.map((item) => formatCustomFieldValue(item)).join('、')
  if (typeof value === 'object') {
    return Object.entries(value as Record<string, unknown>)
      .map(([key, item]) => `${key}：${formatCustomFieldValue(item)}`)
      .join('；')
  }
  return typeof value === 'number' ? formatDecimalDisplay(value) : String(value)
}

const normalizeLong = (value: string | undefined) => {
  const trimmed = value?.trim() || ''
  if (!trimmed) return { value: undefined, error: '' }
  if (!/^\d+$/.test(trimmed) || /^0+$/.test(trimmed)) {
    return { value: trimmed, error: '请输入有效的正整数 ID' }
  }
  const normalized = trimmed.replace(/^0+(?=\d)/, '')
  if (
    normalized.length > LONG_MAX.length ||
    (normalized.length === LONG_MAX.length && normalized > LONG_MAX)
  ) {
    return { value: trimmed, error: '请输入有效的正整数 ID' }
  }
  return { value: normalized, error: '' }
}

const isDecimal = (value: string, positive: boolean) => {
  const normalized = value.trim()
  const match = /^(\d+)(?:\.(\d{1,4}))?$/.exec(normalized)
  if (!match || match[1].length > 14) return false
  if (positive && /^0(?:\.0*)?$/.test(normalized)) return false
  return true
}

const assignCapacity = (target: AcceptanceCapacity, data: ProjectAcceptanceCapacityVO) => {
  Object.assign(target, {
    projectId: String(data.projectId),
    projectName: data.projectName,
    productQty: String(data.productQty),
    acceptedQty: String(data.acceptedQty),
    remainingQty: String(data.remainingQty),
    acceptanceStatus: data.acceptanceStatus
  })
}

const loadCapacity = async (projectId?: string) => {
  const requestId = ++capacityRequestId.value
  capacityLoaded.value = false
  capacityErrorMessage.value = ''
  if (!projectId) return

  try {
    const data = await ProjectAcceptanceApi.getAcceptanceCapacity(projectId)
    if (requestId === capacityRequestId.value && queryParams.projectId === projectId) {
      assignCapacity(capacity, data)
      capacityLoaded.value = true
    }
  } catch (error) {
    if (requestId === capacityRequestId.value && queryParams.projectId === projectId) {
      capacityErrorMessage.value = error instanceof Error ? error.message : '验收概览加载失败，请重试'
    }
    throw error
  }
}

const getList = async () => {
  const requestId = ++listRequestId.value
  const project = normalizeLong(queryParams.projectId)
  queryProjectError.value = project.error
  if (project.error) {
    loading.value = false
    return
  }
  queryParams.projectId = project.value
  const processTask = normalizeLong(queryParams.processTaskId)
  queryProcessTaskError.value = processTask.error
  if (processTask.error) {
    loading.value = false
    return
  }
  queryParams.processTaskId = processTask.value
  const requestParams: ProjectAcceptancePageReqVO = { ...queryParams }
  loading.value = true
  errorMessage.value = ''
  const listRequest = ProjectAcceptanceApi.getAcceptancePage(requestParams)
  const capacityRequest = loadCapacity(queryParams.projectId).catch(() => undefined)
  try {
    const data = await listRequest
    if (requestId === listRequestId.value) {
      list.value = data.list
      total.value = data.total
    }
  } catch (error) {
    if (requestId === listRequestId.value) {
      errorMessage.value = error instanceof Error ? error.message : '验收记录加载失败，请重试'
    }
  } finally {
    await capacityRequest
    if (requestId === listRequestId.value) loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

watch(() => queryParams.projectId, () => {
  queryParams.processTaskId = undefined
}, { flush: 'sync' })

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const retryCapacity = () => {
  if (queryParams.projectId) void loadCapacity(queryParams.projectId).catch(() => undefined)
}

const detailDrawerVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectAcceptanceVO>()
const detailRequestId = ref(0)

const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId.value
  detailLoading.value = true
  detailErrorMessage.value = ''
  try {
    const data = await ProjectAcceptanceApi.getAcceptance(id)
    if (requestId === detailRequestId.value) detail.value = data
  } catch (error) {
    if (requestId === detailRequestId.value) {
      detailErrorMessage.value = error instanceof Error ? error.message : '验收详情加载失败，请重试'
    }
  } finally {
    if (requestId === detailRequestId.value) detailLoading.value = false
  }
}

const openDetail = async (id: string) => {
  if (detailId.value !== id) detail.value = undefined
  detailId.value = id
  detailDrawerVisible.value = true
  await loadDetail(id)
}

const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}

const clearDetail = () => {
  detailRequestId.value += 1
  detailId.value = undefined
  detail.value = undefined
  detailErrorMessage.value = ''
  detailLoading.value = false
}

const dialogVisible = ref(false)
const submitLoading = ref(false)
const formErrorMessage = ref('')
const formCapacityLoaded = ref(false)
const formCapacityErrorMessage = ref('')
const formCapacityRequestId = ref(0)
const formCapacity = reactive<AcceptanceCapacity>({
  projectId: '',
  productQty: '0',
  acceptedQty: '0',
  remainingQty: '0',
  acceptanceStatus: 'pending'
})
const formRef = ref<FormInstance>()
const formData = reactive<AcceptanceFormData>({
  acceptanceNo: '',
  projectId: '',
  batchQty: '',
  acceptanceType: 'initial',
  acceptanceDate: '',
  qualifiedQty: '',
  unqualifiedQty: '',
  reworkReason: '',
  reworkRequirement: '',
  attachmentUrls: [],
  customData: {},
  remark: ''
})

const hasUnqualifiedQuantity = computed(() => {
  try {
    return toScaledQuantity(formData.unqualifiedQty) > 0n
  } catch {
    return false
  }
})

watch(
  () => formData.unqualifiedQty,
  () => clearReworkDetailsWhenQualified(formData)
)
const formRules = reactive<FormRules>({
  acceptanceNo: [{ required: true, message: '请输入验收单号', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目/订单', trigger: 'change' }],
  acceptanceDate: [{ required: true, message: '请选择验收日期', trigger: 'change' }]
})

const resetFormData = () => {
  Object.assign(formData, {
    acceptanceNo: '',
    projectId: queryParams.projectId || '',
    batchQty: '',
    acceptanceType: 'initial',
    acceptanceDate: '',
    qualifiedQty: '',
    unqualifiedQty: '',
    reworkReason: '',
    reworkRequirement: '',
    attachmentUrls: [],
    customData: {},
    remark: ''
  })
  formProjectError.value = ''
  formErrorMessage.value = ''
  formCapacityErrorMessage.value = ''
  formCapacityLoaded.value = false
  formCapacityRequestId.value += 1
  customFieldsValid.value = true
}

const loadFormCapacity = async () => {
  const requestId = ++formCapacityRequestId.value
  formCapacityLoaded.value = false
  formCapacityErrorMessage.value = ''
  const project = normalizeLong(formData.projectId)
  formProjectError.value = project.value ? project.error : ''
  if (!project.value || project.error) return

  formData.projectId = project.value
  try {
    const data = await ProjectAcceptanceApi.getAcceptanceCapacity(project.value)
    if (requestId === formCapacityRequestId.value && formData.projectId === project.value) {
      assignCapacity(formCapacity, data)
      formCapacityLoaded.value = true
    }
  } catch (error) {
    if (requestId === formCapacityRequestId.value && formData.projectId === project.value) {
      formCapacityErrorMessage.value = error instanceof Error ? error.message : '验收概览加载失败，请重试'
    }
  }
}

const openCreate = async () => {
  resetFormData()
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  await loadFormCapacity()
}

const handleFormProjectChange = async () => {
  await loadFormCapacity()
}

const submitCreate = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (valid === false) return
  formErrorMessage.value = ''
  formData.acceptanceNo = formData.acceptanceNo.trim()
  if (!formData.acceptanceNo) {
    message.warning('验收单号不能为空')
    return
  }
  const normalizedProject = normalizeLong(formData.projectId)
  formProjectError.value = normalizedProject.value ? normalizedProject.error : '请选择项目/订单'
  if (!normalizedProject.value || normalizedProject.error) {
    message.warning(formProjectError.value)
    return
  }
  formData.projectId = normalizedProject.value
  const projectId = normalizedProject.value
  if (!formCapacityLoaded.value || formCapacity.projectId !== formData.projectId) {
    await loadFormCapacity()
  }
  if (formCapacityErrorMessage.value || !formCapacityLoaded.value) {
    formErrorMessage.value = '验收概览未加载，无法确认本批数量。请点击“重试概览”后再保存。'
    message.warning(formErrorMessage.value)
    return
  }
  if (!isDecimal(formData.batchQty, true)) {
    message.warning('本批验收数量必须大于 0，且最多填写 4 位小数')
    return
  }
  if (!isDecimal(formData.qualifiedQty, false)) {
    message.warning('合格数量必须是非负数，且最多填写 4 位小数')
    return
  }
  if (!isDecimal(formData.unqualifiedQty, false)) {
    message.warning('不合格数量必须是非负数，且最多填写 4 位小数')
    return
  }
  if (
    toScaledQuantity(formData.batchQty) !==
    sumScaledQuantities([formData.qualifiedQty, formData.unqualifiedQty])
  ) {
    message.warning('合格数量与不合格数量之和必须等于本批数量')
    return
  }
  if (quantityExceeds(formData.batchQty, formCapacity.remainingQty)) {
    message.warning('本批验收数量不能超过订单剩余可验收数量')
    return
  }
  if (hasUnqualifiedQuantity.value) {
    formData.reworkReason = (formData.reworkReason ?? '').trim()
    if (!formData.reworkReason) {
      message.warning('返工原因不能为空')
      return
    }
    formData.reworkRequirement = (formData.reworkRequirement ?? '').trim()
    if (!formData.reworkRequirement) {
      message.warning('返工要求不能为空')
      return
    }
  } else {
    clearReworkDetailsWhenQualified(formData)
  }
  if (!customFieldsValid.value) {
    message.warning('请先修正自定义字段')
    return
  }

  const confirmed = await confirmAction(
    `确认提交验收单 ${formData.acceptanceNo} 吗？提交后验收结果将直接影响后续入库或返工流程，请确认数据无误。`
  )
  if (!confirmed) return

  submitLoading.value = true
  try {
    const payload = {
      ...formData,
      acceptanceType: 'initial' as const,
      attachmentUrls: [...(formData.attachmentUrls ?? [])],
      customData: { ...formData.customData },
      projectId
    }
    void payload
    message.warning('请从“验收申请”创建并提交申请，由验收人员在申请中登记结果')
    dialogVisible.value = false
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '验收记录保存失败，请重试'
    message.error(formErrorMessage.value)
  } finally {
    submitLoading.value = false
  }
}

onMounted(getList)
</script>

<style scoped>
.quality-page {
  min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas);
}

.quality-page__hero {
  display: flex; align-items: center; justify-content: space-between; gap: 24px;
  min-height: 112px; margin-bottom: 16px; padding: 22px 24px;
  border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg);
  background: var(--ui-surface); box-shadow: var(--ui-shadow-card);
}

.quality-page__heading,
.quality-page__hero-actions,
.quality-card__heading,
.quality-capacity__heading,
.quality-data__toolbar,
.quality-capacity__status,
.quality-dialog__intro,
.quality-form__section-heading,
.quality-pagination {
  display: flex; align-items: center;
}

.quality-page__heading, .quality-page__hero-actions { gap: 16px; }

.quality-page__heading-icon,
.quality-dialog__intro-icon,
.quality-form__section-heading > span {
  display: grid; place-items: center;
}

.quality-page__heading-icon {
  flex: 0 0 52px; height: 52px; border: 1px solid rgb(40 120 232 / 18%);
  border-radius: 14px; color: var(--ui-blue-600); background: #eef5ff;
}

.quality-page__eyebrow,
.quality-card__kicker {
  display: block; margin: 0 0 5px; color: var(--ui-gold-700);
  font-size: 12px; font-weight: 700; letter-spacing: .08em;
}

.quality-page__title {
  margin: 0; color: var(--ui-navy-950); font-size: 28px; line-height: 1.2;
}

.quality-page__description {
  margin: 7px 0 0; font-size: 13px; line-height: 1.6;
}

.quality-page__description,
.quality-page__hero-meta,
.quality-card__hint,
.quality-capacity__status,
.quality-capacity__item > span,
.quality-capacity__item small,
.quality-page__state span,
.quality-dialog__intro p,
.quality-form__section-heading small,
.quality-pagination {
  color: var(--ui-text-secondary);
}

.quality-page__hero-meta {
  display: grid; justify-items: end; gap: 6px; font-size: 12px; text-align: right;
}

.quality-page__meta-chip {
  padding: 6px 10px; border: 1px solid rgb(200 138 36 / 24%); border-radius: 999px;
  color: var(--ui-gold-700); background: var(--ui-gold-050); font-weight: 600;
}

.quality-page__filter-card,
.quality-page__capacity-card,
.quality-page__data-card {
  border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg);
  background: var(--ui-surface); box-shadow: var(--ui-shadow-card);
}

.quality-card__heading,
.quality-capacity__heading,
.quality-data__toolbar {
  justify-content: space-between; gap: 18px; margin-bottom: 18px;
}

.quality-card__heading h2,
.quality-capacity__heading h2,
.quality-data__toolbar h2 {
  margin: 0; color: var(--ui-navy-950); font-size: 17px;
}

.quality-card__hint { font-size: 12px; }

.quality-filter-form {
  display: grid; grid-template-columns: minmax(210px, 1fr) minmax(210px, 1fr) minmax(180px, .8fr) auto;
  gap: 14px 16px; align-items: end;
}

.quality-filter-form :deep(.el-form-item) {
  display: block; min-width: 0; margin: 0;
}

.quality-filter-form :deep(.el-form-item__label) {
  height: auto; margin-bottom: 7px; color: var(--ui-text);
  font-size: 13px; font-weight: 600; line-height: 20px;
}

.quality-filter-form :deep(.el-form-item__content), .quality-filter-form :deep(.el-input),
.quality-filter-form :deep(.el-select) { width: 100%; }

.quality-filter-form :deep(.el-form-item:last-child .el-form-item__content) {
  display: flex; flex-wrap: nowrap; gap: 8px;
}

.quality-filter-form :deep(.el-button + .el-button) { margin-left: 0; }

.quality-capacity__status {
  gap: 7px; font-size: 12px; font-weight: 600;
}

.quality-capacity__status i {
  width: 8px; height: 8px; border-radius: 50%; background: var(--ui-success);
}

.quality-capacity__grid {
  display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px;
}

.quality-capacity__item {
  display: grid; gap: 7px; min-height: 112px; padding: 16px;
  border: 1px solid var(--ui-border); border-radius: 12px; background: #fbfcfe;
}

.quality-capacity__item > span, .quality-capacity__item small { font-size: 12px; }

.quality-capacity__item strong {
  color: var(--ui-navy-950); font-size: 25px; font-variant-numeric: tabular-nums; line-height: 1.1;
}

.quality-capacity__item--accent {
  border-color: rgb(200 138 36 / 24%); background: var(--ui-gold-050);
}

.quality-capacity__item--accent strong { color: var(--ui-gold-700); }

.quality-capacity__item--status { align-content: center; }

.quality-capacity__item--status :deep(.el-tag) { justify-self: start; }

.quality-data__notice {
  margin-bottom: 16px; border: 1px solid rgb(40 120 232 / 14%); background: #f5f9ff;
}

.quality-table-shell { overflow-x: auto; }

.quality-page__state {
  display: grid; justify-items: center; gap: 8px; min-height: 210px; padding: 36px 20px;
  border: 1px dashed var(--ui-border); border-radius: 12px; background: #fafbfd; text-align: center;
}

.quality-page__state strong,
.quality-dialog__intro strong,
.quality-form__section-heading strong {
  color: var(--ui-navy-950);
}

.quality-page__state strong { font-size: 16px; }
.quality-page__state span { font-size: 13px; }

.quality-page__state--error {
  border-color: rgb(227 73 73 / 28%); background: #fff8f8;
}

.quality-page__state--error strong {
  color: var(--ui-danger);
}

.quality-pagination {
  justify-content: space-between; gap: 16px; min-height: 64px; padding-top: 14px; font-size: 12px;
}

.quality-pagination :deep(.pagination-container) {
  flex: 1;
  margin: 0;
}

.quality-dialog__intro {
  gap: 12px; margin-bottom: 16px; padding: 14px 16px;
  border: 1px solid var(--ui-border); border-radius: 12px; background: #f8fafc;
}

.quality-dialog__intro-icon {
  flex: 0 0 42px; height: 42px; border-radius: 11px;
  color: var(--ui-blue-600); background: #eaf3ff;
}

.quality-dialog__intro strong { font-size: 14px; }

.quality-dialog__intro p {
  margin: 3px 0 0; font-size: 12px;
}

.quality-form {
  display: grid; gap: 14px;
}

.quality-form__section {
  padding: 16px; border: 1px solid var(--ui-border);
  border-radius: 12px; background: var(--ui-surface);
}

.quality-form__section--warning {
  border-color: rgb(229 150 34 / 28%); background: #fffcf6;
}

.quality-form__section-heading {
  gap: 10px; margin-bottom: 14px;
}

.quality-form__section-heading > span {
  width: 30px; height: 30px; border-radius: 9px;
  color: var(--ui-gold-700); background: var(--ui-gold-050); font-size: 11px; font-weight: 700;
}

.quality-form__section-heading div {
  display: grid; gap: 2px;
}

.quality-form__section-heading strong { font-size: 14px; }
.quality-form__section-heading small { font-size: 12px; }

.quality-form__grid {
  display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px;
}

.quality-form__grid :deep(.el-form-item:last-child) {
  grid-column: span 2;
}

.quality-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.quality-form__section > :deep(.el-form-item:last-child),
.quality-form__section > :deep(.el-row:last-child .el-form-item) {
  margin-bottom: 0;
}

.quality-form :deep(.el-form-item__label) {
  color: var(--ui-text); font-size: 13px; font-weight: 600;
}

.quality-page :deep(.el-table) {
  --el-table-border-color: var(--ui-border); --el-table-header-bg-color: #f6f8fb;
  --el-table-row-hover-bg-color: var(--ui-gold-050); min-width: 1160px; color: var(--ui-text);
}

.quality-page :deep(.el-table th.el-table__cell) {
  height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700;
}

.quality-page :deep(.el-table td.el-table__cell) {
  height: 46px;
}

.quality-page :deep(.el-table td:nth-child(4) .cell),
.quality-page :deep(.el-table td:nth-child(5) .cell),
.quality-page :deep(.el-table td:nth-child(6) .cell) {
  font-variant-numeric: tabular-nums; font-weight: 600;
}

.quality-capacity-error {
  display: flex; align-items: center; gap: 10px; margin: -4px 0 16px; padding: 10px 14px;
  border: 1px solid rgb(229 150 34 / 28%); border-radius: 10px; color: var(--ui-text-secondary);
  background: #fffcf6; font-size: 12px;
}

.quality-capacity-error > span { color: var(--ui-warning); }
.quality-capacity-error p { flex: 1; margin: 0; }

.quality-detail-drawer :deep(.el-drawer__header) { margin-bottom: 0; padding-bottom: 16px; border-bottom: 1px solid var(--ui-border); }
.quality-detail-drawer__header { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; color: var(--ui-navy-950); }
.quality-detail-drawer__header span { color: var(--ui-text-secondary); font-size: 13px; }
.quality-detail-drawer__header strong { min-width: 0; overflow: hidden; color: var(--ui-navy-950); font-size: 17px; text-overflow: ellipsis; white-space: nowrap; }
.quality-detail { display: grid; gap: 14px; }
.quality-detail__state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; gap: 12px; align-items: center; padding: 16px; border: 1px solid rgb(227 73 73 / 28%); border-left: 4px solid var(--ui-danger); border-radius: 12px; background: #fff8f8; }
.quality-detail__state-icon { display: grid; width: 40px; height: 40px; place-items: center; border-radius: 50%; color: var(--ui-danger); background: #fff; }
.quality-detail__state strong { color: var(--ui-danger); font-size: 14px; }
.quality-detail__state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.quality-detail__summary { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 18px; border-radius: 14px; color: #fff; background: var(--ui-navy-950); }
.quality-detail__summary div { display: grid; gap: 4px; min-width: 0; }
.quality-detail__summary span { color: rgb(255 255 255 / 68%); font-size: 12px; }
.quality-detail__summary strong { overflow: hidden; font-size: 20px; text-overflow: ellipsis; white-space: nowrap; }
.quality-detail__summary :deep(.el-tag) { flex: 0 0 auto; border-color: rgb(255 255 255 / 16%); }
.quality-detail__section { padding: 16px; border: 1px solid var(--ui-border); border-radius: 12px; background: var(--ui-surface); }
.quality-detail__section-heading { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; }
.quality-detail__section-heading > span { display: grid; width: 30px; height: 30px; place-items: center; border-radius: 9px; color: var(--ui-gold-700); background: var(--ui-gold-050); font-size: 11px; font-weight: 700; }
.quality-detail__section-heading div { display: grid; gap: 2px; }
.quality-detail__section-heading strong { color: var(--ui-navy-950); font-size: 14px; }
.quality-detail__section-heading small { color: var(--ui-text-secondary); font-size: 12px; }
.quality-detail__metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.quality-detail__metrics > div { display: grid; gap: 6px; min-width: 0; padding: 13px; border: 1px solid var(--ui-border); border-radius: 10px; background: #fbfcfe; }
.quality-detail__metrics span { color: var(--ui-text-secondary); font-size: 12px; }
.quality-detail__metrics strong { overflow: hidden; color: var(--ui-navy-950); font-size: 20px; font-variant-numeric: tabular-nums; text-overflow: ellipsis; white-space: nowrap; }
.quality-detail__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); margin: 0; border-top: 1px solid var(--ui-border); border-left: 1px solid var(--ui-border); }
.quality-detail__grid > div { display: grid; grid-template-columns: 116px minmax(0, 1fr); min-width: 0; border-right: 1px solid var(--ui-border); border-bottom: 1px solid var(--ui-border); }
.quality-detail__grid dt, .quality-detail__grid dd { margin: 0; padding: 10px 12px; overflow-wrap: anywhere; font-size: 13px; line-height: 1.5; }
.quality-detail__grid dt { color: var(--ui-text-secondary); background: #f7f9fc; }
.quality-detail__grid dd { color: var(--ui-text); }
.quality-detail__grid-wide { grid-column: span 2; }
.quality-detail__attachments { display: flex; flex-wrap: wrap; gap: 8px; }
.quality-detail__attachments :deep(.el-link) { display: inline-flex; align-items: center; gap: 5px; padding: 7px 10px; border: 1px solid var(--ui-border); border-radius: 8px; }
.quality-detail__custom-fields { display: grid; gap: 8px; margin: 14px 0 0; }
.quality-detail__custom-fields > div { display: grid; grid-template-columns: minmax(120px, .7fr) minmax(0, 1.3fr); border: 1px solid var(--ui-border); border-radius: 9px; overflow: hidden; }
.quality-detail__custom-fields dt, .quality-detail__custom-fields dd { margin: 0; padding: 9px 11px; overflow-wrap: anywhere; font-size: 13px; line-height: 1.5; }
.quality-detail__custom-fields dt { color: var(--ui-text-secondary); background: #f7f9fc; }
.quality-detail__custom-fields dd { color: var(--ui-text); }
.quality-detail__muted, .quality-detail__empty { margin: 0; color: var(--ui-text-secondary); font-size: 13px; }
.quality-form__error { margin-bottom: 14px; }

.quality-page :deep(.quality-status) {
  min-width: 76px; justify-content: center; font-weight: 600;
}

.quality-page :deep(.el-button),
.quality-page :deep(.el-input__wrapper),
.quality-page :deep(.el-select__wrapper),
.quality-page :deep(.el-date-editor) {
  min-height: 38px;
}

.quality-page :deep(.el-button:focus-visible),
.quality-page :deep(.el-input__wrapper:focus-within),
.quality-page :deep(.el-select:focus-within),
.quality-page :deep(.el-date-editor:focus-within) {
  outline: 2px solid var(--ui-gold-400); outline-offset: 2px;
}

@media (max-width: 1023px) {
  .quality-page { padding: 0 0 24px; }
  .quality-page__hero,
  .quality-card__heading,
  .quality-capacity__heading,
  .quality-data__toolbar,
  .quality-pagination { align-items: flex-start; flex-direction: column; }
  .quality-page__hero { padding: 20px; }
  .quality-page__hero-actions { align-items: flex-start; flex-wrap: wrap; }
  .quality-page__hero-meta { justify-items: start; text-align: left; }
  .quality-filter-form,
  .quality-capacity__grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 767px) {
  .quality-page__heading { align-items: flex-start; }
  .quality-page__heading-icon { display: none; }
  .quality-page__title { font-size: 24px; }
  .quality-filter-form,
  .quality-capacity__grid,
  .quality-form__grid { grid-template-columns: 1fr; }
  .quality-form__grid :deep(.el-form-item:last-child) { grid-column: auto; }
  .quality-filter-form :deep(.el-form-item:last-child .el-form-item__content),
  .quality-filter-form :deep(.el-button) { width: 100%; }
  .quality-detail__state { align-items: flex-start; grid-template-columns: 1fr; }
  .quality-detail__summary { align-items: flex-start; flex-direction: column; }
  .quality-detail__metrics,
  .quality-detail__grid { grid-template-columns: 1fr; }
  .quality-detail__grid-wide { grid-column: auto; }
  .quality-detail__grid > div { grid-template-columns: 104px minmax(0, 1fr); }
  .quality-detail__custom-fields > div { grid-template-columns: 1fr; }
}

@media (prefers-reduced-motion: reduce) {
  .quality-page *,
  .quality-page *::before,
  .quality-page *::after {
    animation-duration: .01ms !important; animation-iteration-count: 1 !important;
    scroll-behavior: auto !important; transition-duration: .01ms !important;
  }
}
</style>
