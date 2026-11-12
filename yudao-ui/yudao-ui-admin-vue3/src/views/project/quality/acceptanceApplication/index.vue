<template>
  <div class="quality-page acceptance-application-page">
    <header class="quality-page__hero" aria-labelledby="acceptance-application-title">
      <div class="quality-page__heading">
        <span class="quality-page__heading-icon" aria-hidden="true">
          <Icon icon="ep:document-checked" :size="25" />
        </span>
        <div>
          <p class="quality-page__eyebrow">质量与交付 / 验收申请</p>
          <h1 id="acceptance-application-title" class="quality-page__title">验收申请</h1>
          <p class="quality-page__description">
            统一管理初验与复验申请，串联合格入库、不合格返修和复验历史。
          </p>
        </div>
      </div>
      <div class="quality-page__hero-actions">
        <div class="quality-page__hero-meta" aria-label="验收申请说明">
          <span class="quality-page__meta-chip">初验 / 复验</span>
        </div>
        <el-button
          v-if="canCreate"
          v-hasPermi="['project:acceptance-application:create']"
          data-test="acceptance-application-create"
          type="primary"
          @click="openCreate"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增验收申请
        </el-button>
      </div>
    </header>

  <ContentWrap class="quality-page__filter-card">
    <div class="quality-card__heading">
      <div>
        <span class="quality-card__kicker">查询条件</span>
        <h2>筛选验收申请</h2>
      </div>
      <span class="quality-card__hint">支持业务编号、项目名称与状态结果组合查询</span>
    </div>
    <el-form
      ref="queryFormRef"
      class="application-filter-form"
      :inline="true"
      :model="queryParams"
      label-position="top"
    >
      <el-form-item :error="queryErrors.acceptanceNo" label="验收单号" prop="acceptanceNo">
        <el-input
          v-model="queryParams.acceptanceNo"
          data-field="query-acceptanceNo"
          clearable
          placeholder="请输入验收单号"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId">
        <ProjectSelect
          v-model="queryParams.projectId"
          data-field="query-projectId"
          class="!w-240px"
          scope="tenant"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" data-field="query-status" clearable placeholder="全部状态">
          <el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="结果" prop="result">
        <el-select v-model="queryParams.result" data-field="query-result" clearable placeholder="全部结果">
          <el-option v-for="option in resultOptions" :key="option.value" :label="option.label" :value="option.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button data-test="acceptance-application-reset" @click="resetQuery">重置</el-button>
        <el-button data-test="acceptance-application-query" type="primary" @click="handleQuery">
          <Icon class="mr-5px" icon="ep:search" />查询
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap class="quality-page__data-card">
    <div class="application-data__toolbar">
      <div>
        <span class="quality-card__kicker">申请台账</span>
        <h2>验收申请列表</h2>
      </div>
    </div>
    <section
        v-if="errorMessage"
        class="application-state application-state--error"
        data-state="error"
        role="alert"
      >
        <span class="application-state__icon"><Icon icon="ep:warning" :size="24" /></span>
        <div>
          <strong>验收申请暂时无法加载</strong>
          <p>{{ errorMessage }}</p>
        </div>
        <el-button data-test="acceptance-application-retry" plain type="primary" @click="getList">
          重新加载
        </el-button>
      </section>
      <section
        v-else-if="!loading && !list.length"
        class="application-state application-state--empty"
        data-state="empty"
      >
        <span class="application-state__icon"><Icon icon="ep:document" :size="24" /></span>
        <div>
          <strong>暂无验收申请</strong>
          <p>调整筛选条件，或创建第一条验收申请。</p>
        </div>
      </section>
      <div v-else class="application-table-shell">
      <el-table v-loading="loading" :data="list" empty-text="暂无验收申请">
            <el-table-column align="center" label="验收单号" prop="acceptanceNo" width="180" show-overflow-tooltip />
        <el-table-column align="center" label="轮次" prop="roundNo" width="70" />
        <el-table-column align="center" label="验收类型" prop="acceptanceType" width="100">
          <template #default="{ row }">{{ getAcceptanceTypeLabel(row.acceptanceType) }}</template>
        </el-table-column>
        <el-table-column align="center" label="项目名称" prop="projectName" width="190" show-overflow-tooltip><template #default="{ row }">{{ row.projectName || (row.projectId ? '名称不可用' : '—') }}</template></el-table-column>
        <el-table-column align="center" label="申请人" prop="applicantUserName" width="110"><template #default="{ row }">{{ row.applicantUserName || (row.applicantUserId ? '名称不可用' : '未记录申请人') }}</template></el-table-column>
        <el-table-column align="center" label="申请时间" prop="applyTime" width="180" :formatter="(row) => displayDateTime(row.applyTime, '未记录申请时间')" />
        <el-table-column align="right" label="批次数量" prop="batchQty" width="120" show-overflow-tooltip />
        <el-table-column align="center" label="结果" prop="result" width="90">
          <template #default="{ row }"><span :class="`quality-status quality-status--${row.result || 'unknown'}`">{{ getInspectionResult(row) }}</span></template>
        </el-table-column>
        <el-table-column align="center" label="原申请状态" prop="status" width="120">
          <template #default="{ row }"><span :class="`quality-status quality-status--${row.status}`">{{ getStatusLabel(row.status) }}</span></template>
        </el-table-column>
        <el-table-column label="当前进度" min-width="260">
          <template #default="{ row }"><AcceptanceProgress :progress="row.currentProgress" /></template>
        </el-table-column>
        <el-table-column align="center" fixed="right" label="操作" width="210">
          <template #default="{ row }">
            <el-button
              :data-test="`acceptance-application-detail-${row.id}`"
              link
              type="primary"
              @click="openDetail(row.id)"
              >详情</el-button
            >
            <el-button
              v-if="canCreate && row.status === 'draft'"
              :data-test="`acceptance-application-submit-${row.id}`"
              v-hasPermi="['project:acceptance-application:create']"
              link
              type="primary"
              @click="submitApplication(row.id)"
              >提交历史草稿</el-button
            >
            <el-button
              v-if="canProcess && isProcessable(row.status)"
              :data-test="`acceptance-application-process-${row.id}`"
              v-hasPermi="['project:acceptance-application:process']"
              link
              type="primary"
              @click="openProcess(row.id)"
              >处理</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <div class="application-pagination">
        <span>共 {{ total }} 条验收申请</span>
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </div>
      </div>
  </ContentWrap>

  <Dialog v-model="detailDialogVisible" title="验收申请详情" width="900px" @close="clearDetail">
    <div v-loading="detailLoading">
      <div v-if="detailErrorMessage" class="mb-12px flex items-center gap-12px">
        <el-alert :closable="false" :title="detailErrorMessage" show-icon type="error" />
        <el-button plain type="primary" @click="retryDetail">重试</el-button>
      </div>
      <article v-if="detail" class="application-detail">
<ProjectTechnicalFiles :project-id="detail.projectId" :refresh-key="detail" />
        <header class="application-detail__header">
          <div>
            <span>验收申请</span>
            <strong class="application-ellipsis" :title="detail.acceptanceNo">{{ detail.acceptanceNo || '单号不可用' }}</strong>
            <small>第 {{ detail.roundNo || '-' }} 轮</small>
          </div>
          <div class="application-detail__status">
            <span :class="`quality-status quality-status--${detail.status}`">原申请状态：{{ getStatusLabel(detail.status) }}</span>
            <span :class="`quality-status quality-status--${detail.result || 'unknown'}`">{{ getInspectionResult(detail) }}</span>
          </div>
        </header>

        <section class="application-detail__section">
          <h3>当前进度</h3>
          <AcceptanceProgress :progress="detail.currentProgress" />
        </section>
        <div class="application-detail__metrics">
          <div><span>批次数量</span><strong>{{ detail.batchQty ?? '—' }}</strong></div>
          <div><span>合格数量</span><strong>{{ detail.qualifiedQty ?? '—' }}</strong></div>
          <div><span>不合格数量</span><strong>{{ detail.unqualifiedQty ?? '—' }}</strong></div>
          <div><span>整单返修</span><strong>{{ detail.fullRework ? '是' : '否' }}</strong></div>
        </div>

        <p v-if="detailCapacity">项目数量 {{ displayQuantity(detailCapacity.productQty) }} · 累计已申请 {{ displayQuantity(detailCapacity.appliedQty) }} · 剩余可申请 {{ displayQuantity(detailCapacity.remainingQty) }}</p>
        <el-alert v-if="detailCapacityError" :title="detailCapacityError" type="error" :closable="false" />
        <section class="application-detail__section">
          <div class="application-detail__section-title"><span>01</span><h3>申请与来源</h3></div>
          <dl class="application-detail__grid">
            <div><dt>申请类型</dt><dd>{{ getAcceptanceTypeLabel(detail.acceptanceType) }}</dd></div>
            <div><dt>项目名称</dt><dd class="application-ellipsis" :title="detail.projectName">{{ detail.projectName || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
            <div v-if="detail.processTaskId"><dt>来源工序</dt><dd class="application-ellipsis" :title="detail.processName || detail.processTaskId">{{ detail.processName || detail.processTaskId }}</dd></div>
            <div><dt>申请人</dt><dd>{{ detail.applicantUserName || (detail.applicantUserId ? '名称不可用' : '未记录申请人') }}</dd></div>
            <div><dt>申请时间</dt><dd>{{ displayDateTime(detail.applyTime, '未记录申请时间') }}</dd></div>
            <div><dt>来源验收申请单号</dt><dd>{{ detail.sourceAcceptanceNo || (detail.sourceAcceptanceId ? '单号不可用' : '—') }}</dd></div>
            <div><dt>返工单号</dt><dd>{{ detail.reworkNo || (detail.reworkId ? '单号不可用' : '—') }}</dd></div>
            <div><dt>验收记录单号</dt><dd>{{ detail.acceptanceRecordNo || (detail.acceptanceRecordId ? '单号不可用' : '—') }}</dd></div>
          </dl>
        </section>

        <section class="application-detail__section">
          <div class="application-detail__section-title"><span>02</span><h3>验收处理</h3></div>
          <dl class="application-detail__grid">
            <div><dt>处理状态</dt><dd>{{ getInspectionStage(detail.status) }}</dd></div>
            <div><dt>检验结果</dt><dd>{{ getInspectionResult(detail) }}</dd></div>
            <div><dt>检验人</dt><dd>{{ detail.inspectorUserName?.trim() || (detail.inspectorUserId ? '名称不可用' : isInspectionPending(detail.status) ? '检验人待确定' : '未记录检验人') }}</dd></div>
            <div><dt>检验时间</dt><dd>{{ displayDateTime(detail.inspectTime, isInspectionPending(detail.status) ? '尚未检验' : '未记录检验时间') }}</dd></div>
            <div class="application-detail__wide"><dt>独立检验意见</dt><dd>{{ isInspectionPending(detail.status) ? '尚无检验意见' : '未提供独立检验意见' }}</dd></div>
            <div class="application-detail__wide"><dt>问题描述</dt><dd>{{ detail.problemDesc || '-' }}</dd></div>
          </dl>
        </section>

        <section class="application-detail__section">
          <div class="application-detail__section-title"><span>03</span><h3>附件与补充信息</h3></div>
          <div class="application-detail__block">
            <span class="application-detail__label">附件</span>
            <div v-if="detail.attachmentUrls?.length" class="application-attachments">
              <el-link v-for="(url, index) in detail.attachmentUrls" :key="url" :href="url" target="_blank">
                <Icon icon="ep:paperclip" :size="14" />附件 {{ index + 1 }}
              </el-link>
            </div>
            <span v-else>-</span>
          </div>
          <div class="application-detail__block">
            <span class="application-detail__label">自定义字段</span>
            <dl v-if="getCustomFieldEntries(detail.customData).length" class="application-custom-fields">
              <div
                v-for="([name, value], index) in getCustomFieldEntries(detail.customData)"
                :key="`${name}-${index}`"
                class="application-custom-fields__row"
              >
                <dt>{{ name }}</dt>
                <dd>{{ formatCustomFieldValue(value) }}</dd>
              </div>
            </dl>
            <span v-else>-</span>
          </div>
          <div class="application-detail__block">
            <span class="application-detail__label">备注</span>
            <p>{{ detail.remark || '-' }}</p>
          </div>
        </section>
      </article>
    </div>
    <template #footer>
      <el-button
        v-if="canCreate && detail?.status === 'draft'"
        :loading="Boolean(actionLoading)"
        data-test="acceptance-application-detail-submit"
        type="primary"
        @click="submitApplication(detail.id)"
        >提交历史草稿</el-button
      >
      <el-button
        v-if="canProcess && detail && isProcessable(detail.status)"
        data-test="acceptance-application-detail-process"
        type="primary"
        @click="openProcess(detail.id)"
        >处理</el-button
      >
    </template>
  </Dialog>

  <Dialog v-model="formDialogVisible" :title="formTitle" width="820px" @close="handleFormClose">
    <div class="application-form__intro">
      <span><Icon icon="ep:document-add" :size="22" /></span>
      <div>
        <strong>{{ formMode === 'create' ? '建立验收申请' : '登记验收处理结果' }}</strong>
        <p>附件与自定义字段随申请一并保存。</p>
      </div>
    </div>
    <el-alert v-if="formErrorMessage" :closable="false" :title="formErrorMessage" show-icon type="error" />
    <el-form
      ref="formRef"
      v-loading="formLoading"
      class="application-form"
      :model="formData"
      label-position="top"
    >
      <section class="application-form__section application-form__grid">
        <div class="application-form__section-title">
          <span>01</span>
          <div><strong>{{ formMode === 'create' ? '申请信息' : '验收结果' }}</strong><small>填写业务主数据与数量结果</small></div>
        </div>
      <template v-if="formMode === 'create'">
        <el-form-item label="申请类型" prop="acceptanceType">
          <el-select
            v-model="formData.acceptanceType"
            data-field="form-acceptanceType"
            @change="handleAcceptanceTypeChange"
          >
            <el-option label="初验" value="initial" />
            <el-option label="复验" value="reinspection" />
          </el-select>
        </el-form-item>
        <el-form-item :error="formErrors.projectId" label="项目" prop="projectId">
          <ProjectSelect
            v-model="formData.projectId"
            :project-type="formData.acceptanceType === 'initial' ? 'REPAIR' : undefined"
            data-field="form-projectId"
            placeholder="请先选择项目"
            scope="tenant"
            @change="handleAcceptanceProjectChange"
          />
        </el-form-item>
        <div v-if="formData.acceptanceType === 'initial'" class="application-form__wide application-capacity">
          <div class="application-capacity__note">
            <p>加工初验在末道工序完成时自动提交；此处办理维修分批初验。</p>
            <p>维修首批提交即锁定整个项目普通工费，未验收部分也不能追加；返工工费另行登记。</p>
          </div>
          <p v-if="capacityLoading">正在读取验收申请数量…</p>
          <el-alert v-else-if="capacityError" :title="capacityError" type="error" :closable="false" />
          <el-button v-if="capacityError" data-test="acceptance-capacity-retry" @click="reloadCapacity">重试数量读取</el-button>
          <div v-if="applicationCapacity" class="application-capacity__metrics">
            <div><span>项目数量</span><strong>{{ displayQuantity(applicationCapacity.productQty) }}</strong></div>
            <div><span>累计已申请</span><strong>{{ displayQuantity(applicationCapacity.appliedQty) }}</strong></div>
            <div class="application-capacity__remaining"><span>剩余可申请</span><strong>{{ displayQuantity(applicationCapacity.remainingQty) }}</strong></div>
          </div>
        </div>
        <el-form-item :error="formErrors.batchQty" label="批次数量" prop="batchQty">
          <el-input v-model="formData.batchQty" :disabled="formData.acceptanceType === 'reinspection'" :placeholder="formData.acceptanceType === 'reinspection' ? '由返工记录回填' : '请输入初验批次数量'" data-field="form-batchQty" inputmode="decimal" />
        </el-form-item>
        <template v-if="formData.acceptanceType === 'reinspection'">
          <el-form-item :error="formErrors.sourceAcceptanceId" label="来源验收记录" prop="sourceAcceptanceId">
            <el-select
              v-model="formData.sourceAcceptanceId"
              data-field="form-sourceAcceptanceId"
              :loading="reinspectionOptionsLoading"
              :no-data-text="reinspectionNoDataText"
              placeholder="请选择来源验收记录"
              @change="handleSourceAcceptanceChange"
            >
              <el-option
                v-for="option in sourceAcceptanceOptions"
                :key="option.sourceAcceptanceId"
                :label="sourceAcceptanceLabel(option)"
                :value="option.sourceAcceptanceId"
              />
            </el-select>
          </el-form-item>
          <el-form-item :error="formErrors.reworkId" label="返工记录" prop="reworkId">
            <el-select
              v-model="formData.reworkId"
              data-field="form-reworkId"
              :disabled="!formData.sourceAcceptanceId"
              :loading="reinspectionOptionsLoading"
              :no-data-text="reinspectionNoDataText"
              placeholder="请选择返工记录"
              @change="handleReworkChange"
            >
              <el-option
                v-for="option in filteredReworkOptions"
                :key="option.reworkId"
                :label="option.displayName || option.reworkNo"
                :value="option.reworkId"
              />
            </el-select>
          </el-form-item>
        </template>
      </template>
      <template v-else>
        <el-form-item label="验收申请 ID"><el-input :model-value="formData.id" disabled /></el-form-item>
        <el-form-item label="批次数量"><el-input :model-value="formData.batchQty" disabled /></el-form-item>
        <el-form-item :error="formErrors.qualifiedQty" label="合格数量" prop="qualifiedQty">
          <el-input v-model="formData.qualifiedQty" data-field="form-qualifiedQty" :disabled="formData.fullRework" inputmode="decimal" />
        </el-form-item>
        <el-form-item :error="formErrors.unqualifiedQty" label="不合格数量" prop="unqualifiedQty">
          <el-input v-model="formData.unqualifiedQty" data-field="form-unqualifiedQty" :disabled="formData.fullRework" inputmode="decimal" />
        </el-form-item>
        <el-form-item class="application-form__wide" :error="formErrors.problemDesc" label="问题描述" prop="problemDesc">
          <el-input v-model="formData.problemDesc" data-field="form-problemDesc" :maxlength="1000" type="textarea" />
        </el-form-item>
        <el-form-item class="application-form__wide" :error="formErrors.reworkRequirement" label="返修要求" prop="reworkRequirement">
          <el-input v-model="formData.reworkRequirement" data-field="form-reworkRequirement" :maxlength="1000" type="textarea" />
        </el-form-item>
        <el-form-item label="是否整单返修" prop="fullRework">
          <el-switch v-model="formData.fullRework" data-field="form-fullRework" @change="applyWholeOrderQuantities" />
        </el-form-item>
      </template>
      </section>
      <section class="application-form__section">
        <div class="application-form__section-title">
          <span>02</span>
          <div><strong>附件与补充信息</strong><small>维护验收依据、扩展字段和备注</small></div>
        </div>
      <el-form-item class="application-form__wide" label="附件" prop="attachmentUrls">
        <UploadFile v-model="formData.attachmentUrls" :limit="10" />
      </el-form-item>
      <el-form-item class="application-form__wide" :error="formErrors.customData" label="自定义字段" prop="customData">
        <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
      </el-form-item>
      <el-form-item class="application-form__wide" label="备注" prop="remark">
        <el-input v-model="formData.remark" data-field="form-remark" :maxlength="500" type="textarea" />
      </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button :disabled="submitLoading" @click="handleFormClose">取消</el-button>
      <el-button
        :loading="submitLoading"
        data-test="acceptance-application-submit"
        type="primary"
        @click="submitForm"
        >{{ formMode === 'create' ? '提交验收申请' : '提交处理' }}</el-button
      >
    </template>
  </Dialog>
  </div>
</template>

<script lang="ts" setup>
import AcceptanceProgress from './AcceptanceProgress.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import ProjectTechnicalFiles from '@/views/project/shared/ProjectTechnicalFiles.vue'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance } from 'element-plus'
import {
  ProjectAcceptanceApplicationApi,
  ACCEPTANCE_APPLICATION_CHANGED,
  type ProjectAcceptanceApplicationCreateReqVO,
  type ProjectAcceptanceApplicationPageReqVO,
  type ProjectAcceptanceApplicationProcessReqVO,
  type ProjectAcceptanceReinspectionOptionVO,
  type ProjectAcceptanceApplicationVO
} from '@/api/project/quality/acceptanceApplication'
import { generateUUID } from '@/utils'
import { checkPermi } from '@/utils/permission'
import { sumScaledQuantities, toScaledQuantity } from '@/views/project/shared/quantity.mjs'
import { useApplicationCapacity } from './useApplicationCapacity'

defineOptions({ name: 'ProjectAcceptanceApplication' })

const LONG_MAX = '9223372036854775807'
const displayQuantity = (value: string | number) => String(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')
const { emitter } = useEmitt()
const statusOptions = [
  { value: 'draft', label: '草稿' },
  { value: 'submitted', label: '待检验' },
  { value: 'processing', label: '处理中' },
  { value: 'wait_inbound', label: '待入库' },
  { value: 'rework_pending', label: '待返工' },
  { value: 'completed', label: '已完成' },
  { value: 'canceled', label: '已取消' }
]
const statusLabels = Object.fromEntries(statusOptions.map((option) => [option.value, option.label]))
const resultOptions = [
  { value: 'qualified', label: '合格' },
  { value: 'unqualified', label: '不合格' },
  { value: 'mixed', label: '部分合格' }
]
const resultLabels: Record<string, string> = { qualified: '合格', unqualified: '不合格', mixed: '部分合格' }
const getStatusLabel = (status?: string) => (status ? statusLabels[status] || '未知状态' : '—')
const getResultLabel = (result?: string) => (result ? resultLabels[result] || '未知结果' : '—')
const getAcceptanceTypeLabel = (value?: string) =>
  ({ initial: '初验', reinspection: '复验' })[value || ''] ?? (value ? '未知类型' : '—')
const displayDateTime = (value: unknown, emptyText = '—') => value == null || value === '' ? emptyText : formatDisplayDateTime(value, '日期异常')
const isInspectionPending = (status: string) => ['draft', 'submitted', 'processing'].includes(status)
const getInspectionStage = (status: string) => ({ draft: '待提交', submitted: '待检验', processing: '检验处理中', wait_inbound: '已处理', rework_pending: '已处理', completed: '已处理', canceled: '已取消' })[status] || '处理状态未知'
const getInspectionResult = (data: ProjectAcceptanceApplicationVO) => data.result ? getResultLabel(data.result) : isInspectionPending(data.status) ? '待检验' : '未记录检验结果'
const isProcessable = (status: string) => status === 'submitted' || status === 'processing'
const getCustomFieldEntries = (value?: Record<string, unknown>) => Object.entries(value || {})
const formatCustomFieldValue = (value: unknown) => {
  if (value == null || value === '') return '-'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (Array.isArray(value)) {
    const items = value.map((item) => formatCustomFieldValue(item)).filter((item) => item !== '-')
    return items.length ? items.join('、') : '-'
  }
  if (typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>)
    return entries.length
      ? entries.map(([key, item]) => `${key}：${formatCustomFieldValue(item)}`).join('；')
      : '-'
  }
  return typeof value === 'number' ? formatDecimalDisplay(value) : String(value)
}

const canCreate = checkPermi(['project:acceptance-application:create'])
const canProcess = checkPermi(['project:acceptance-application:process'])
const canQuery = checkPermi(['project:acceptance-application:query'])
const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectAcceptanceApplicationVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectAcceptanceApplicationPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  acceptanceNo: undefined,
  projectId: undefined,
  status: undefined,
  result: undefined
})
const queryErrors = reactive({ acceptanceNo: '', projectId: '' })

const normalizeLong = (value: unknown) => {
  const trimmed = String(value ?? '').trim()
  if (!trimmed) return { value: undefined, error: '' }
  if (!/^\d+$/.test(trimmed) || /^0+$/.test(trimmed)) return { value: trimmed, error: '请输入有效的正整数 ID' }
  const normalized = trimmed.replace(/^0+(?=\d)/, '')
  if (normalized.length > LONG_MAX.length || (normalized.length === LONG_MAX.length && normalized > LONG_MAX))
    return { value: trimmed, error: '请输入有效的正整数 ID' }
  return { value: normalized, error: '' }
}

const validateQuery = () => {
  const project = normalizeLong(queryParams.projectId)
  queryParams.projectId = project.value
  queryErrors.projectId = project.error
  return !project.error
}

const getList = async () => {
  if (!validateQuery()) return
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectAcceptanceApplicationApi.getAcceptanceApplicationPage(queryParams)
    list.value = data.list
    total.value = data.total
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '验收申请列表加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const handleQuery = () => {
  queryParams.pageNo = 1
  void getList()
}
const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectAcceptanceApplicationVO>()
const { capacity: detailCapacity, error: detailCapacityError } = useApplicationCapacity(
  () => detail.value?.projectId,
  () => detailDialogVisible.value && detail.value?.acceptanceType === 'initial'
)
const detailRequestId = ref(0)
const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId.value
  detailLoading.value = true
  detailErrorMessage.value = ''
  try {
    const data = await ProjectAcceptanceApplicationApi.getAcceptanceApplication(id)
    if (requestId === detailRequestId.value) detail.value = data
  } catch (error) {
    if (requestId === detailRequestId.value)
      detailErrorMessage.value = error instanceof Error ? error.message : '验收申请详情加载失败，请重试'
  } finally {
    if (requestId === detailRequestId.value) detailLoading.value = false
  }
}
const openDetail = async (id: string) => {
  detailId.value = id
  detail.value = undefined
  detailDialogVisible.value = true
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
  detailDialogVisible.value = false
}

const actionLoading = ref<string>()
const submitApplication = async (id: string) => {
  if (actionLoading.value) return
  actionLoading.value = id
  try {
    if ((await ProjectAcceptanceApplicationApi.submitAcceptanceApplication({ id })) !== true)
      throw new Error('验收申请提交未成功')
    message.success('验收申请已提交')
    emitter.emit(ACCEPTANCE_APPLICATION_CHANGED)
    await getList()
    if (detailId.value === id) await loadDetail(id)
  } catch (error) {
    message.error(error instanceof Error ? error.message : '验收申请提交失败，请重试')
  } finally {
    actionLoading.value = undefined
  }
}

type FormMode = 'create' | 'process'
type FormData = {
  id?: string
  acceptanceType: 'initial' | 'reinspection'
  projectId: string
  batchQty: string
  sourceAcceptanceId: string
  reworkId: string
  qualifiedQty: string
  unqualifiedQty: string
  problemDesc: string
  reworkRequirement: string
  fullRework: boolean
  attachmentUrls: string[]
  customData: Record<string, unknown>
  remark: string
}
const formDialogVisible = ref(false)
const formTitle = ref('')
const formMode = ref<FormMode>('create')
const formLoading = ref(false)
const submitLoading = ref(false)
const formErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formRequestId = ref(0)
const createRequestId = ref('')
const customFieldsValid = ref(true)
const formErrors = reactive({ projectId: '', batchQty: '', sourceAcceptanceId: '', reworkId: '', qualifiedQty: '', unqualifiedQty: '', problemDesc: '', reworkRequirement: '', customData: '' })
const formErrorKeys = ['projectId', 'batchQty', 'sourceAcceptanceId', 'reworkId', 'qualifiedQty', 'unqualifiedQty', 'problemDesc', 'reworkRequirement', 'customData'] as const
const formData = reactive<FormData>({
  acceptanceType: 'initial',
  projectId: '',
  batchQty: '',
  sourceAcceptanceId: '',
  reworkId: '',
  qualifiedQty: '',
  unqualifiedQty: '',
  problemDesc: '',
  reworkRequirement: '',
  fullRework: false,
  attachmentUrls: [],
  customData: {},
  remark: ''
})
const { capacity: applicationCapacity, loading: capacityLoading, error: capacityError, reload: reloadCapacity } = useApplicationCapacity(
  () => formData.projectId,
  () => formDialogVisible.value && formMode.value === 'create' && formData.acceptanceType === 'initial'
)
const reinspectionOptions = ref<ProjectAcceptanceReinspectionOptionVO[]>([])
const reinspectionOptionsLoading = ref(false)
const reinspectionOptionsError = ref('')
let reinspectionRequestSequence = 0
const reinspectionNoDataText = computed(() =>
  reinspectionOptionsError.value ? '候选记录加载失败，请重新选择项目' : '当前项目没有待复验记录'
)
const sourceAcceptanceOptions = computed(() => {
  const unique = new Map<string, ProjectAcceptanceReinspectionOptionVO>()
  reinspectionOptions.value.forEach((option) => {
    if (!unique.has(String(option.sourceAcceptanceId))) {
      unique.set(String(option.sourceAcceptanceId), option)
    }
  })
  return [...unique.values()]
})
const filteredReworkOptions = computed(() => reinspectionOptions.value.filter(
  (option) => String(option.sourceAcceptanceId) === formData.sourceAcceptanceId
))
const sourceAcceptanceLabel = (option: ProjectAcceptanceReinspectionOptionVO) => {
  const type = option.sourceAcceptanceType === 'reinspection' ? '复验' : '初验'
  return `${option.projectName || '项目名称不可用'} · ${type} · ${option.sourceAcceptanceNo || '验收单号不可用'}`
}
const clearReinspectionSelection = () => {
  formData.sourceAcceptanceId = ''
  formData.reworkId = ''
  formData.batchQty = ''
  reinspectionOptions.value = []
  reinspectionOptionsError.value = ''
}
const loadReinspectionOptions = async () => {
  const projectId = normalizeLong(formData.projectId).value
  if (!projectId || formData.acceptanceType !== 'reinspection') return
  const sequence = ++reinspectionRequestSequence
  reinspectionOptionsLoading.value = true
  reinspectionOptionsError.value = ''
  try {
    const data = await ProjectAcceptanceApplicationApi.getReinspectionOptionList(projectId)
    if (sequence === reinspectionRequestSequence) {
      reinspectionOptions.value = (data || []).map((option) => ({
        ...option,
        reworkId: String(option.reworkId ?? ''),
        sourceAcceptanceId: String(option.sourceAcceptanceId ?? ''),
        projectId: String(option.projectId ?? '')
      }))
    }
  } catch (error) {
    if (sequence === reinspectionRequestSequence) {
      reinspectionOptions.value = []
      reinspectionOptionsError.value = error instanceof Error ? error.message : '候选记录加载失败'
    }
  } finally {
    if (sequence === reinspectionRequestSequence) reinspectionOptionsLoading.value = false
  }
}
const handleAcceptanceProjectChange = () => {
  reinspectionRequestSequence += 1
  clearReinspectionSelection()
  if (formData.acceptanceType === 'reinspection') void loadReinspectionOptions()
}
const handleAcceptanceTypeChange = () => {
  reinspectionRequestSequence += 1
  clearReinspectionSelection()
  if (formData.acceptanceType === 'reinspection') void loadReinspectionOptions()
}
const handleSourceAcceptanceChange = () => {
  if (!filteredReworkOptions.value.some((option) => String(option.reworkId) === formData.reworkId)) {
    formData.reworkId = ''
    formData.batchQty = ''
  }
}
const handleReworkChange = (value: unknown) => {
  const selected = reinspectionOptions.value.find((option) => String(option.reworkId) === String(value ?? ''))
  if (selected) formData.sourceAcceptanceId = String(selected.sourceAcceptanceId)
  formData.batchQty = selected?.reworkQty == null ? '' : String(selected.reworkQty)
}
const applyWholeOrderQuantities = () => {
  if (!formData.fullRework) return
  formData.qualifiedQty = '0'
  formData.unqualifiedQty = formData.batchQty
}
const resetForm = () => {
  reinspectionRequestSequence += 1
  Object.assign(formData, {
    id: undefined,
    acceptanceType: 'initial',
    projectId: '',
    batchQty: '',
    sourceAcceptanceId: '',
    reworkId: '',
    qualifiedQty: '',
    unqualifiedQty: '',
    problemDesc: '',
    reworkRequirement: '',
    fullRework: false,
    attachmentUrls: [],
    customData: {},
    remark: ''
  })
  customFieldsValid.value = true
  reinspectionOptions.value = []
  reinspectionOptionsLoading.value = false
  reinspectionOptionsError.value = ''
  formErrorKeys.forEach((key) => { formErrors[key] = '' })
  formErrorMessage.value = ''
  formRef.value?.resetFields()
}
const openCreate = () => {
  resetForm()
  createRequestId.value = generateUUID()
  formMode.value = 'create'
  formTitle.value = '新增验收申请'
  formDialogVisible.value = true
}
const fillProcessForm = (data: ProjectAcceptanceApplicationVO) => {
  Object.assign(formData, {
    id: String(data.id ?? ''),
    projectId: String(data.projectId ?? ''),
    batchQty: String(data.batchQty ?? ''),
    qualifiedQty: String(data.qualifiedQty ?? ''),
    unqualifiedQty: String(data.unqualifiedQty ?? ''),
    problemDesc: data.problemDesc || '',
    reworkRequirement: '',
    fullRework: Boolean(data.fullRework),
    attachmentUrls: [...(data.attachmentUrls || [])],
    customData: { ...(data.customData || {}) },
    remark: data.remark || ''
  })
  applyWholeOrderQuantities()
}
const openProcess = async (id: string) => {
  const requestId = ++formRequestId.value
  resetForm()
  formMode.value = 'process'
  formTitle.value = '处理验收申请'
  formDialogVisible.value = true
  formLoading.value = true
  try {
    const data = await ProjectAcceptanceApplicationApi.getAcceptanceApplication(id)
    if (requestId === formRequestId.value) fillProcessForm(data)
  } catch (error) {
    if (requestId === formRequestId.value)
      formErrorMessage.value = error instanceof Error ? error.message : '验收申请加载失败，请重试'
  } finally {
    if (requestId === formRequestId.value) formLoading.value = false
  }
}
const closeForm = (force = false) => {
  if (!force && (submitLoading.value || formLoading.value)) return
  formRequestId.value += 1
  createRequestId.value = ''
  formDialogVisible.value = false
  resetForm()
}
const handleFormClose = () => closeForm()

const isDecimal = (value: string, positive: boolean) => {
  const normalized = value.trim()
  const match = /^(\d+)(?:\.(\d{1,4}))?$/.exec(normalized)
  if (!match || match[1].length > 14) return false
  if (positive && /^0(?:\.0*)?$/.test(normalized)) return false
  return true
}
const validateForm = () => {
  formErrorKeys.forEach((key) => { formErrors[key] = '' })
  formData.projectId = formData.projectId.trim()
  formData.batchQty = formData.batchQty.trim()
  applyWholeOrderQuantities()
  formData.sourceAcceptanceId = formData.sourceAcceptanceId.trim()
  formData.reworkId = formData.reworkId.trim()
  formData.qualifiedQty = formData.qualifiedQty.trim()
  formData.unqualifiedQty = formData.unqualifiedQty.trim()
  if (formMode.value === 'create') {
    const project = normalizeLong(formData.projectId)
    if (!project.value || project.error) formErrors.projectId = '请选择有效项目'
    else formData.projectId = project.value
  }
  if (!isDecimal(formData.batchQty, true)) formErrors.batchQty = '批次数量必须大于 0，且最多填写 4 位小数'
  if (formMode.value === 'create' && formData.acceptanceType === 'initial') {
    if (capacityLoading.value || capacityError.value || !applicationCapacity.value) {
      formErrors.projectId = capacityError.value || '请等待验收数量读取完成后再提交'
    } else if (applicationCapacity.value.projectType !== 'REPAIR') {
      formErrors.projectId = '加工初验在末道工序完成时自动提交'
    } else if (!formErrors.batchQty && toScaledQuantity(formData.batchQty) > toScaledQuantity(applicationCapacity.value.remainingQty)) {
    formErrors.batchQty = `本次数量超过剩余可申请数量 ${displayQuantity(applicationCapacity.value.remainingQty)}`
    }
  }
  if (formMode.value === 'create' && formData.acceptanceType === 'reinspection') {
    const sourceAcceptance = normalizeLong(formData.sourceAcceptanceId)
    const rework = normalizeLong(formData.reworkId)
    if (!sourceAcceptance.value || sourceAcceptance.error) formErrors.sourceAcceptanceId = '复验必须选择来源验收记录'
    else formData.sourceAcceptanceId = sourceAcceptance.value
    if (!rework.value || rework.error) formErrors.reworkId = '复验必须选择返工记录'
    else formData.reworkId = rework.value
  }
  if (formMode.value === 'process') {
    if (!isDecimal(formData.qualifiedQty, false)) formErrors.qualifiedQty = '合格数量必须是非负数，且最多填写 4 位小数'
    if (!isDecimal(formData.unqualifiedQty, false)) formErrors.unqualifiedQty = '不合格数量必须是非负数，且最多填写 4 位小数'
    if (!formErrors.batchQty && !formErrors.qualifiedQty && !formErrors.unqualifiedQty) {
      try {
        if (toScaledQuantity(formData.batchQty) !== sumScaledQuantities([formData.qualifiedQty, formData.unqualifiedQty]))
          formErrors.qualifiedQty = '合格数量与不合格数量之和必须等于批次数量'
      } catch (error) {
        formErrors.qualifiedQty = error instanceof Error ? error.message : '数量格式错误'
      }
    }
    if (formData.unqualifiedQty && !/^0(?:\.0*)?$/.test(formData.unqualifiedQty)) {
      if (!formData.problemDesc.trim()) formErrors.problemDesc = '存在不合格数量时必须填写问题描述'
      if (!formData.reworkRequirement.trim()) formErrors.reworkRequirement = '存在不合格数量时必须填写返修要求'
    }
    if (formData.fullRework && /^0(?:\.0*)?$/.test(formData.unqualifiedQty))
      formErrors.unqualifiedQty = '整单返修时不合格数量必须大于 0'
  }
  if (!customFieldsValid.value) formErrors.customData = '请先修正自定义字段'
  return !Object.values(formErrors).some(Boolean)
}
const submitForm = async () => {
  if (submitLoading.value || formLoading.value) return
  if (!validateForm()) return
  submitLoading.value = true
  formErrorMessage.value = ''
  try {
    if (formMode.value === 'create') {
      const data: ProjectAcceptanceApplicationCreateReqVO = {
        projectId: formData.projectId,
        requestId: createRequestId.value,
        batchQty: formData.batchQty,
        ...(formData.acceptanceType === 'reinspection'
          ? { sourceAcceptanceId: formData.sourceAcceptanceId, reworkId: formData.reworkId }
          : {}),
        attachmentUrls: [...formData.attachmentUrls],
        customData: { ...formData.customData },
        remark: formData.remark.trim() || undefined
      }
      const id = await ProjectAcceptanceApplicationApi.createAcceptanceApplication(data)
      if (!id || !normalizeLong(id).value) throw new Error('验收申请创建未返回有效 ID')
      message.success('验收申请已提交，等待检验')
      emitter.emit(ACCEPTANCE_APPLICATION_CHANGED)
    } else {
      const data: ProjectAcceptanceApplicationProcessReqVO = {
        id: formData.id || '',
        batchQty: formData.batchQty,
        qualifiedQty: formData.qualifiedQty,
        unqualifiedQty: formData.unqualifiedQty,
        problemDesc: formData.problemDesc.trim() || undefined,
        reworkRequirement: formData.reworkRequirement.trim() || undefined,
        fullRework: formData.fullRework,
        attachmentUrls: [...formData.attachmentUrls],
        customData: { ...formData.customData },
        remark: formData.remark.trim() || undefined
      }
      if ((await ProjectAcceptanceApplicationApi.processAcceptanceApplication(data)) !== true)
        throw new Error('验收申请处理未成功')
      message.success('验收申请已处理')
      emitter.emit(ACCEPTANCE_APPLICATION_CHANGED)
    }
    const updatedId = formData.id
    closeForm(true)
    await getList()
    if (updatedId && detailId.value === updatedId) await loadDetail(updatedId)
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '验收申请保存失败，请重试'
    message.error(formErrorMessage.value)
  } finally {
    submitLoading.value = false
  }
}

const message = useMessage()
onMounted(() => {
  if (canQuery) void getList()
})
</script>

<style scoped>
.quality-page {
  min-height: 100%;
  padding: 4px 4px 28px;
  color: var(--ui-text, #102a4c);
  background: var(--ui-canvas, #f4f7fb);
}

.quality-page__hero {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  min-height: 116px;
  margin-bottom: 16px;
  padding: 22px 24px 22px 28px;
  overflow: hidden;
  border: 1px solid var(--ui-border, #dde5ef);
  border-radius: var(--ui-radius-lg, 16px);
  background: var(--ui-surface, #fff);
  box-shadow: var(--ui-shadow-card, 0 2px 8px rgb(14 42 82 / 6%));
}

.quality-page__hero::before {
  position: absolute;
  inset: 0 auto 0 0;
  width: 4px;
  content: '';
  background: linear-gradient(180deg, var(--ui-gold-400, #e6b95c), var(--ui-gold-700, #b97712));
}

.quality-page__hero::after {
  position: absolute;
  right: -48px;
  bottom: -72px;
  width: 250px;
  height: 126px;
  border: 1px solid rgb(200 138 36 / 16%);
  border-radius: 50%;
  content: '';
}

.quality-page__heading,
.quality-page__hero-actions {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 16px;
}

.quality-page__heading-icon {
  display: grid;
  flex: 0 0 52px;
  width: 52px;
  height: 52px;
  place-items: center;
  border: 1px solid rgb(40 120 232 / 18%);
  border-radius: 14px;
  color: var(--ui-blue-600, #2878e8);
  background: #eef5ff;
}

.quality-page__eyebrow,
.quality-card__kicker {
  display: block;
  margin: 0 0 5px;
  color: var(--ui-gold-700, #b97712);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: .08em;
}

.quality-page__title { margin: 0; color: var(--ui-navy-950, #06244a); font-size: 28px; line-height: 1.2; }
.quality-page__description { margin: 7px 0 0; color: var(--ui-text-secondary, #60738d); font-size: 13px; line-height: 1.6; }
.quality-page__hero-meta { display: grid; justify-items: end; gap: 6px; color: var(--ui-text-secondary, #60738d); font-size: 12px; text-align: right; }
.quality-page__meta-chip { padding: 6px 10px; border: 1px solid rgb(200 138 36 / 24%); border-radius: 999px; color: var(--ui-gold-700, #b97712); background: var(--ui-gold-050, #fff7e8); font-weight: 600; }
.quality-page__filter-card,
.quality-page__data-card { border: 1px solid var(--ui-border, #dde5ef); border-radius: var(--ui-radius-lg, 16px); background: var(--ui-surface, #fff); box-shadow: var(--ui-shadow-card, 0 2px 8px rgb(14 42 82 / 6%)); }
.quality-page__data-card { overflow: hidden; }

.quality-card__heading,
.application-data__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 18px;
}

.quality-card__heading h2,
.application-data__toolbar h2 { margin: 0; color: var(--ui-navy-950, #06244a); font-size: 17px; }
.quality-card__hint { color: var(--ui-text-secondary, #60738d); font-size: 12px; }

.application-filter-form {
  display: grid;
  grid-template-columns: repeat(3, minmax(170px, 1fr)) repeat(2, minmax(150px, .8fr)) auto;
  gap: 14px 16px;
  align-items: end;
}

.application-filter-form :deep(.el-form-item) { display: block; min-width: 0; margin: 0; }
.application-filter-form :deep(.el-form-item__label) { height: auto; margin-bottom: 7px; color: var(--ui-text, #102a4c); font-size: 13px; font-weight: 600; line-height: 20px; }
.application-filter-form :deep(.el-form-item__content),
.application-filter-form :deep(.el-input),
.application-filter-form :deep(.el-select) { width: 100%; }
.application-filter-form :deep(.el-form-item:last-child .el-form-item__content) { display: flex; flex-wrap: nowrap; gap: 8px; }
.application-filter-form :deep(.el-button + .el-button) { margin-left: 0; }

.application-state {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 14px;
  align-items: center;
  min-height: 110px;
  padding: 20px;
  border: 1px dashed var(--ui-border, #dde5ef);
  border-radius: 12px;
  background: #fafbfd;
}

.application-state__icon { display: grid; width: 44px; height: 44px; place-items: center; border-radius: 12px; color: var(--ui-blue-600, #2878e8); background: #eef5ff; }
.application-state strong { color: var(--ui-navy-950, #06244a); font-size: 15px; }
.application-state p { margin: 4px 0 0; color: var(--ui-text-secondary, #60738d); font-size: 13px; }
.application-state--error { border-color: rgb(227 73 73 / 28%); background: #fff8f8; }
.application-state--error .application-state__icon { color: var(--ui-danger, #e34949); background: #fff0f0; }
.application-state--permission { border-color: rgb(229 150 34 / 28%); background: #fffcf6; }
.application-state--permission .application-state__icon { color: var(--ui-warning, #e59622); background: var(--ui-gold-050, #fff7e8); }

.application-table-shell { overflow-x: auto; }
.application-pagination { display: flex; align-items: center; justify-content: space-between; gap: 16px; min-height: 64px; padding-top: 14px; color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.application-pagination :deep(.pagination-container) { flex: 1; margin: 0; }

.quality-status { display: inline-flex; align-items: center; min-height: 24px; padding: 2px 9px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.quality-status--qualified,
.quality-status--completed { color: #176c4b; background: #e8f7ef; }
.quality-status--mixed,
.quality-status--processing { color: #8c5a08; background: var(--ui-gold-050, #fff7e8); }
.quality-status--unqualified,
.quality-status--rework_pending { color: #a93636; background: #fff0f0; }
.quality-status--draft,
.quality-status--submitted,
.quality-status--wait_inbound,
.quality-status--canceled,
.quality-status--unknown { color: var(--ui-navy-800, #173f73); background: #edf3fb; }

.application-detail { display: grid; gap: 14px; }
.application-ellipsis { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.application-detail__header > div:first-child { min-width: 0; }
.application-detail__header { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 18px; border-radius: 14px; color: #fff; background: var(--ui-navy-950, #06244a); }
.application-detail__header > div:first-child { display: grid; gap: 4px; }
.application-detail__header span,
.application-detail__header small { color: rgb(255 255 255 / 68%); font-size: 12px; }
.application-detail__header strong { font-size: 19px; }
.application-detail__status { display: flex; flex-wrap: wrap; gap: 8px; }
.application-detail__status .quality-status { border: 1px solid rgb(255 255 255 / 16%); color: #000; }
.application-detail__metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.application-detail__metrics > div { display: grid; gap: 6px; padding: 14px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 11px; background: #fbfcfe; }
.application-detail__metrics span { color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.application-detail__metrics strong { color: var(--ui-navy-950, #06244a); font-size: 20px; font-variant-numeric: tabular-nums; }
.application-detail__section { padding: 16px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 12px; background: #fff; }
.application-detail__section-title { display: flex; align-items: center; gap: 9px; margin-bottom: 14px; }
.application-detail__section-title span,
.application-form__section-title > span { display: grid; width: 30px; height: 30px; place-items: center; border-radius: 9px; color: var(--ui-gold-700, #b97712); background: var(--ui-gold-050, #fff7e8); font-size: 11px; font-weight: 700; }
.application-detail__section-title h3 { margin: 0; color: var(--ui-navy-950, #06244a); font-size: 15px; }
.application-detail__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0; margin: 0; border-top: 1px solid var(--ui-border, #dde5ef); border-left: 1px solid var(--ui-border, #dde5ef); }
.application-detail__grid > div { display: grid; grid-template-columns: 126px 1fr; min-width: 0; border-right: 1px solid var(--ui-border, #dde5ef); border-bottom: 1px solid var(--ui-border, #dde5ef); }
.application-detail__grid dt,
.application-detail__grid dd { margin: 0; padding: 10px 12px; font-size: 13px; line-height: 1.5; }
.application-detail__grid dt { color: var(--ui-text-secondary, #60738d); background: #f7f9fc; }
.application-detail__grid dd { min-width: 0; overflow-wrap: anywhere; color: var(--ui-text, #102a4c); }
.application-detail__grid .application-detail__wide { grid-column: span 2; }
.application-detail__block { display: grid; gap: 8px; padding: 12px 0; border-top: 1px solid var(--ui-border, #dde5ef); }
.application-detail__block:first-of-type { border-top: 0; }
.application-detail__block p { margin: 0; color: var(--ui-text, #102a4c); line-height: 1.7; }
.application-detail__label { color: var(--ui-text-secondary, #60738d); font-size: 12px; font-weight: 600; }
.application-attachments { display: flex; flex-wrap: wrap; gap: 8px; }
.application-attachments :deep(.el-link) { gap: 5px; padding: 7px 10px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 8px; }
.application-custom-fields { display: grid; gap: 8px; margin: 0; }
.application-custom-fields__row { display: grid; grid-template-columns: minmax(130px, .7fr) minmax(0, 1.3fr); border: 1px solid var(--ui-border, #dde5ef); border-radius: 9px; overflow: hidden; }
.application-custom-fields__row dt,
.application-custom-fields__row dd { margin: 0; padding: 9px 11px; overflow-wrap: anywhere; font-size: 13px; }
.application-custom-fields__row dt { color: var(--ui-text-secondary, #60738d); background: #f7f9fc; }

.application-form__intro { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; padding: 14px 16px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 12px; background: #f8fafc; }
.application-form__intro > span { display: grid; flex: 0 0 42px; width: 42px; height: 42px; place-items: center; border-radius: 11px; color: var(--ui-blue-600, #2878e8); background: #eaf3ff; }
.application-form__intro strong { color: var(--ui-navy-950, #06244a); font-size: 14px; }
.application-form__intro p { margin: 3px 0 0; color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.application-form { display: grid; gap: 14px; margin-top: 14px; }
.application-form__section { padding: 16px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 12px; background: #fff; }
.application-form__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }
.application-form__section-title { display: flex; grid-column: 1 / -1; align-items: center; gap: 10px; margin-bottom: 14px; }
.application-form__section-title div { display: grid; gap: 2px; }
.application-form__section-title strong { color: var(--ui-navy-950, #06244a); font-size: 14px; }
.application-form__section-title small { color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.application-form__wide { grid-column: 1 / -1; }
.application-capacity { display: grid; gap: 16px; margin-bottom: 24px; }
.application-capacity__note { display: grid; gap: 8px; padding: 14px 16px; border-radius: 8px; background: #f8fafc; color: var(--ui-text-secondary, #60738d); font-size: 13px; line-height: 1.8; }
.application-capacity__note p { margin: 0; }
.application-capacity__metrics { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.application-capacity__metrics > div { display: grid; align-content: start; gap: 10px; min-width: 0; padding: 16px; border-radius: 8px; background: #f6f8fb; }
.application-capacity__metrics span { color: var(--ui-text-secondary, #60738d); font-size: 13px; }
.application-capacity__metrics strong { color: var(--ui-navy-950, #06244a); font-size: 24px; line-height: 1.3; overflow-wrap: anywhere; }
.application-capacity__metrics .application-capacity__remaining { background: #eaf3ff; }
.application-capacity__remaining strong { color: var(--ui-blue-600, #2878e8); }
.application-form :deep(.el-form-item__label) { color: var(--ui-text, #102a4c); font-size: 13px; font-weight: 600; }
.application-form__section > :deep(.el-form-item:last-child) { margin-bottom: 0; }

.quality-page :deep(.el-table) { --el-table-border-color: var(--ui-border, #dde5ef); --el-table-header-bg-color: #f6f8fb; --el-table-row-hover-bg-color: var(--ui-gold-050, #fff7e8); min-width: 1260px; color: var(--ui-text, #102a4c); }
.quality-page :deep(.el-table th.el-table__cell) { height: 44px; color: var(--ui-navy-800, #173f73); font-size: 12px; font-weight: 700; }
.quality-page :deep(.el-table td.el-table__cell) { height: 46px; }
.quality-page :deep(.el-button),
.quality-page :deep(.el-input__wrapper),
.quality-page :deep(.el-select__wrapper) { min-height: 38px; }
.quality-page :deep(.el-button:focus-visible),
.quality-page :deep(.el-input__wrapper:focus-within),
.quality-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400, #e6b95c); outline-offset: 2px; }

@media (max-width: 1279px) {
  .quality-page { padding: 0 0 24px; }
  .quality-page__hero { padding: 20px; }
  .application-filter-form { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}

@media (max-width: 1023px) {
  .quality-page__hero,
  .quality-card__heading,
  .application-data__toolbar,
  .application-pagination { align-items: flex-start; flex-direction: column; }
  .quality-page__hero-actions { align-items: flex-start; flex-wrap: wrap; }
  .quality-page__hero-meta { justify-items: start; text-align: left; }
  .application-filter-form,
  .application-detail__metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 767px) {
  .quality-page__heading { align-items: flex-start; }
  .quality-page__heading-icon { display: none; }
  .quality-page__title { font-size: 24px; }
  .application-filter-form,
  .application-detail__metrics,
  .application-detail__grid,
  .application-form__grid { grid-template-columns: 1fr; }
  .application-filter-form :deep(.el-form-item:last-child .el-form-item__content),
  .application-filter-form :deep(.el-button) { width: 100%; }
  .application-state { grid-template-columns: 1fr; }
  .application-detail__header { align-items: flex-start; flex-direction: column; }
  .application-detail__grid > div { grid-template-columns: 110px 1fr; }
  .application-detail__grid .application-detail__wide { grid-column: auto; }
  .application-custom-fields__row { grid-template-columns: 1fr; }
}

@media (prefers-reduced-motion: reduce) {
  .quality-page *, .quality-page *::before, .quality-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; }
}
</style>
