<template>
  <div class="signoff-page" aria-labelledby="signoff-page-title">
    <header class="signoff-hero">
      <div class="signoff-hero__copy">
        <p>DELIVERY TRACE · 交付凭证</p>
        <div class="signoff-hero__title">
          <span aria-hidden="true"><Icon icon="ep:document-checked" :size="25" /></span>
          <div>
            <h1 id="signoff-page-title">交付签收</h1>
            <small>关联出库、客户签收凭证与质保周期。</small>
          </div>
        </div>
      </div>
      <div class="signoff-hero__actions">
        <div class="signoff-hero__context"><span>业务终态</span><strong>确认 / 取消</strong></div>
        <el-button
          v-if="canCreate"
          v-hasPermi="['project:delivery-signoff:create']"
          data-test="signoff-create"
          type="primary"
          @click="openForm"
        ><Icon class="mr-5px" icon="ep:plus" />新增客户签收</el-button>
      </div>
      <div class="signoff-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="signoff-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="signoff-section-heading"><div><span>FILTERS</span><h2>筛选签收记录</h2></div><p>按签收单、项目、出库来源和状态查询</p></div>
      <el-form ref="queryFormRef" class="signoff-filter-form -mb-15px" :inline="true" :model="queryParams" label-width="80px" @submit.prevent>
        <el-form-item label="签收单号" prop="signoffNo"><el-input v-model="queryParams.signoffNo" class="!w-220px" clearable placeholder="请输入签收单号" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId"><ProjectSelect v-model="queryParams.projectId" class="!w-240px" data-field="query-projectId" /></el-form-item>
        <el-form-item :error="queryErrors.outboundId" label="出库单" prop="outboundId"><OutboundFilterSelect v-model="queryParams.outboundId" :project-id="queryParams.projectId" class="!w-190px" data-field="query-outboundId" /></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="queryParams.status" class="!w-140px" clearable placeholder="全部状态"><el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select></el-form-item>
        <el-form-item class="signoff-filter-form__actions"><el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="signoff-data-card" :body-style="{ padding: '0' }">
      <div class="signoff-data-card__header">
        <div><span>SIGN-OFF REGISTER</span><h2>客户签收列表</h2><p>列表只呈现真实签收数据，不从出库或质保状态反向推断。</p></div>
        <div class="signoff-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>
      <section v-if="errorMessage" class="signoff-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>签收记录暂时无法加载</strong><p>{{ errorMessage }}</p></div><el-button plain type="primary" @click="getList">重新加载</el-button></section>
      <section v-if="actionErrorMessage" class="signoff-state signoff-state--warning" role="alert"><span><Icon icon="ep:circle-close" :size="26" /></span><div><strong>签收操作未完成</strong><p>{{ actionErrorMessage }}</p></div></section>

      <div v-if="!errorMessage || list.length" class="signoff-table-shell">
        <el-table v-loading="loading" class="signoff-table" :data="list">
          <el-table-column label="签收单号" min-width="175" prop="signoffNo" show-overflow-tooltip />
          <el-table-column align="center" label="项目名称" min-width="150"><template #default="{ row }">{{ formatBusinessName(row.projectName, row.projectId) }}</template></el-table-column>
          <el-table-column align="center" label="出库单号" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ formatBusinessName(row.outboundNo, row.outboundId) }}</template></el-table-column>
          <el-table-column label="客户名称" min-width="160" prop="customerName" show-overflow-tooltip />
          <el-table-column label="签收人" min-width="110" prop="signoffUser" />
          <el-table-column align="center" label="签收日期" prop="signoffDate" width="120" :formatter="(row) => formatDate(row.signoffDate)" />
          <el-table-column align="center" label="状态" prop="status" width="104"><template #default="{ row }"><el-tag effect="light" :type="statusTagType(row.status)">{{ statusLabel(row.status) }}</el-tag></template></el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="280">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
              <template v-if="canUpdate && row.status === 'pending'">
                <el-button :data-test="`signoff-edit-${row.id}`" :disabled="actionLoading" link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button :data-test="`signoff-confirm-${row.id}`" :disabled="actionLoading" :loading="actionLoadingId === row.id" link type="success" @click="executeAction(row.id, 'confirm')">确认</el-button>
                <el-button :data-test="`signoff-cancel-${row.id}`" :disabled="actionLoading" :loading="actionLoadingId === row.id" link type="danger" @click="executeAction(row.id, 'cancel')">取消</el-button>
              </template>
            </template>
          </el-table-column>
          <template #empty><div class="signoff-empty"><span><Icon icon="ep:document-checked" :size="30" /></span><strong>当前没有匹配的签收记录</strong><p>调整筛选条件，或新建客户签收记录。</p></div></template>
        </el-table>
      </div>
      <div class="signoff-pagination"><span>共 {{ total }} 条签收记录</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="signoff-drawer" destroy-on-close size="min(720px, 100%)"
      :close-on-press-escape="!relatedDetailVisible" :close-on-click-modal="!relatedDetailVisible"
      @close="relatedDetailVisible = false" @closed="clearDetail">
      <template #header><div class="signoff-drawer__header"><span>客户签收详情</span><strong>{{ detail?.signoffNo || '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading" class="signoff-detail">
        <section v-if="detailErrorMessage" class="signoff-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>签收详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试加载</el-button></section>
        <template v-if="detail">
<ProjectTechnicalFiles :project-id="detail.projectId" :refresh-key="detail" />
          <div class="signoff-detail__summary">
            <article><span>签收状态</span><strong>{{ statusLabel(detail.status) }}</strong><small>业务状态</small></article>
            <article><span>签收日期</span><strong>{{ formatDate(detail.signoffDate) }}</strong><small>{{ detail.signoffUser || '未填写签收人' }}</small></article>
            <article><span>质保周期</span><strong>{{ formatDate(detail.warrantyStartDate) }}</strong><small>至 {{ formatDate(detail.warrantyEndDate) }}</small></article>
          </div>
          <section class="signoff-detail__section">
            <header><Icon icon="ep:document" /><h3>签收基础信息</h3></header>
            <dl class="signoff-detail-grid">
              <div><dt>签收单号</dt><dd>{{ detail.signoffNo }}</dd></div>
              <div><dt>客户名称</dt><dd>{{ detail.customerName || '-' }}</dd></div>
              <div><dt>项目名称</dt><dd>
                <el-button v-if="normalizePositiveLong(detail.projectId)" class="signoff-related-link" link type="primary"
                  @click="relatedDetailRef?.open('project')">{{ formatBusinessName(detail.projectName, detail.projectId) }}</el-button>
                <span v-else>{{ formatBusinessName(detail.projectName, detail.projectId) }}</span>
              </dd></div>
              <div><dt>出库单号</dt><dd>
                <el-button v-if="normalizePositiveLong(detail.outboundId)" class="signoff-related-link" link type="primary"
                  @click="relatedDetailRef?.open('outbound')">{{ formatBusinessName(detail.outboundNo, detail.outboundId) }}</el-button>
                <span v-else>{{ formatBusinessName(detail.outboundNo, detail.outboundId) }}</span>
              </dd></div>
              <div><dt>客户签收人</dt><dd>{{ detail.signoffUser || '-' }}</dd></div><div><dt>签收日期</dt><dd>{{ formatDate(detail.signoffDate) }}</dd></div>
            </dl>
          </section>
          <section class="signoff-detail__section">
            <ProjectReviewRecordPanel title="系统确认 / 取消记录" :records="toReviewRecords(detail.reviewRecords)" />
            <el-alert v-if="detail.reviewRecordMessage" class="mt-12px" :title="detail.reviewRecordMessage" type="info" :closable="false" show-icon />
          </section>
          <section class="signoff-detail__section"><header><Icon icon="ep:paperclip" /><h3>正式签收附件</h3></header><div v-if="detail.attachmentUrls?.length" class="signoff-attachments"><el-link v-for="(url, index) in detail.attachmentUrls" :key="`${url}-${index}`" :href="url" target="_blank" type="primary"><Icon icon="ep:document" />附件 {{ index + 1 }}</el-link></div><el-empty v-else :image-size="54" description="暂无签收附件" /></section>
          <section class="signoff-detail__section"><header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header><dl v-if="getCustomFieldEntries(detail.customData).length" class="signoff-custom-grid"><div v-for="([name, value], index) in getCustomFieldEntries(detail.customData)" :key="`${name}-${index}`"><dt>{{ name }}</dt><dd>{{ formatCustomFieldValue(value) }}</dd></div></dl><el-empty v-else :image-size="54" description="暂无自定义字段" /></section>
          <section class="signoff-detail__section"><header><Icon icon="ep:chat-line-square" /><h3>备注</h3></header><p class="signoff-detail__copy">{{ detail.remark || '暂无备注' }}</p></section>
          <ProjectOperationLogPanel :biz-id="detail.id" object-code="project_delivery_signoff" :project-id="detail.projectId" />
        </template>
      </div>
    </el-drawer>

    <SignoffRelatedDetailDrawer ref="relatedDetailRef" v-model="relatedDetailVisible"
      :active="detailDrawerVisible" :source="detail" />
    <DeliverySignoffForm ref="formRef" @success="getList" />
  </div>
</template>

<style lang="scss" scoped>
.signoff-page, .signoff-state, .signoff-detail { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.signoff-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.signoff-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.signoff-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.signoff-hero__copy > p, .signoff-section-heading span, .signoff-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.signoff-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.signoff-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.signoff-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.signoff-hero__title small { display: block; max-width: 680px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.signoff-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.signoff-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }
.signoff-hero__context span { color: var(--ui-text-secondary); font-size: 11px; } .signoff-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.signoff-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.signoff-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.signoff-hero__trail i:nth-child(1) { left: 0; } .signoff-hero__trail i:nth-child(2) { left: 48%; } .signoff-hero__trail i:nth-child(3) { right: 0; }
.signoff-filter-card, .signoff-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.signoff-data-card { overflow: hidden; }
.signoff-section-heading, .signoff-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.signoff-section-heading { margin-bottom: 18px; } .signoff-section-heading h2, .signoff-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.signoff-section-heading p, .signoff-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.signoff-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; } .signoff-filter-form__actions { margin-left: auto; }
.signoff-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.signoff-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.signoff-result-count span, .signoff-result-count small { color: var(--ui-text-secondary); font-size: 12px; } .signoff-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', sans-serif; font-size: 26px; }
.signoff-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.signoff-state--warning { border-left-color: var(--ui-warning); } .signoff-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.signoff-state strong { font-size: 14px; } .signoff-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.signoff-table-shell { min-width: 0; overflow: hidden; }
.signoff-page :deep(.signoff-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .signoff-page :deep(.signoff-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.signoff-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; } .signoff-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .signoff-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.signoff-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .signoff-pagination :deep(.pagination-container) { margin: 0; }
.signoff-drawer__header { display: grid; gap: 4px; } .signoff-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; } .signoff-drawer__header strong { color: var(--ui-navy-950); font-size: 18px; }
.signoff-detail { display: grid; gap: 16px; } .signoff-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.signoff-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .signoff-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.signoff-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; } .signoff-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 19px; } .signoff-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.signoff-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .signoff-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); } .signoff-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.signoff-detail-grid, .signoff-custom-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; } .signoff-detail-grid > div, .signoff-custom-grid > div { display: grid; grid-template-columns: 112px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.signoff-detail-grid dt, .signoff-detail-grid dd, .signoff-custom-grid dt, .signoff-custom-grid dd { margin: 0; overflow-wrap: anywhere; } .signoff-detail-grid dt, .signoff-custom-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .signoff-detail-grid dd, .signoff-custom-grid dd { color: var(--ui-text); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 13px; font-weight: 600; font-variant-numeric: tabular-nums; }
.signoff-related-link { height: auto; max-width: 100%; padding: 0; white-space: normal; overflow-wrap: anywhere; text-align: left; }
.signoff-attachments { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; } .signoff-attachments .el-link { justify-content: flex-start; padding: 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); }
.signoff-detail__copy { margin: 0; font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.signoff-page :deep(.el-button:focus-visible), .signoff-page :deep(.el-input__wrapper:focus-within), .signoff-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .signoff-page { padding: 0 0 24px; } }
@media (max-width: 960px) { .signoff-hero, .signoff-section-heading, .signoff-data-card__header, .signoff-pagination { align-items: flex-start; flex-direction: column; } .signoff-hero__actions { width: 100%; justify-content: space-between; } .signoff-hero__context { padding-right: 0; border-right: 0; text-align: left; } .signoff-result-count { padding-left: 0; border-left: 0; } }
@media (max-width: 767px) { .signoff-hero__actions, .signoff-state { align-items: stretch; flex-direction: column; } .signoff-state { display: flex; } .signoff-detail__summary, .signoff-detail-grid, .signoff-custom-grid, .signoff-attachments { grid-template-columns: 1fr; } .signoff-detail-grid > div, .signoff-custom-grid > div { grid-template-columns: 1fr; gap: 5px; } }
@media (prefers-reduced-motion: reduce) { .signoff-page *, .signoff-page *::before, .signoff-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import ProjectTechnicalFiles from '@/views/project/shared/ProjectTechnicalFiles.vue'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance } from 'element-plus'
import { ElMessageBox } from 'element-plus'
import {
  ProjectDeliverySignoffApi,
  type ProjectDeliverySignoffReviewRecord,
  type ProjectDeliverySignoffPageReqVO,
  type ProjectDeliverySignoffVO
} from '@/api/project/deliverySignoff'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { checkPermi } from '@/utils/permission'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import DeliverySignoffForm from './DeliverySignoffForm.vue'
import OutboundFilterSelect from './OutboundFilterSelect.vue'
import SignoffRelatedDetailDrawer from './SignoffRelatedDetailDrawer.vue'

defineOptions({ name: 'ProjectDeliverySignoff' })

const canCreate = computed(() => checkPermi(['project:delivery-signoff:create']))
const canUpdate = computed(() => checkPermi(['project:delivery-signoff:update']))
const formRef = ref<{ open: (initialData?: ProjectDeliverySignoffVO) => void }>()
const message = useMessage()
const statusOptions = [{ label: '待签收', value: 'pending' }, { label: '已签收', value: 'signed' }, { label: '已作废', value: 'voided' }] as const
const statusLabel = (status: unknown) => statusOptions.find((option) => option.value === status)?.label ?? (status == null || status === '' ? '未记录状态' : '未知状态')
const statusTagType = (status: ProjectDeliverySignoffVO['status']) => status === 'signed' ? 'success' : status === 'voided' ? 'info' : 'warning'
const formatDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')
const toReviewRecords = (records?: ProjectDeliverySignoffReviewRecord[]) => (records || []).map((record, index) => ({
  key: String(index),
  title: record.actionName || '签收操作',
  status: statusLabel(record.status),
  actorName: record.operatorUserName || undefined,
  occurredAt: record.operateTime,
  reason: record.reason || undefined
}))
const getCustomFieldEntries = (value?: Record<string, unknown>) => Object.entries(value || {})
const formatCustomFieldValue = (value: unknown): string => { if (value == null || value === '') return '-'; if (typeof value === 'boolean') return value ? '是' : '否'; if (Array.isArray(value)) { const items = value.map(formatCustomFieldValue).filter((item) => item !== '-'); return items.length ? items.join('、') : '-' }; if (typeof value === 'object') { const entries = Object.entries(value as Record<string, unknown>); return entries.length ? entries.map(([key, item]) => `${key}：${formatCustomFieldValue(item)}`).join('；') : '-' }; return String(value) }

const loading = ref(false)
const errorMessage = ref('')
const list = ref<ProjectDeliverySignoffVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive({ projectId: '', outboundId: '' })
const queryParams = reactive<ProjectDeliverySignoffPageReqVO>({ pageNo: 1, pageSize: 10 })
watch(() => queryParams.projectId, () => { queryParams.outboundId = undefined; queryErrors.outboundId = '' }, { flush: 'sync' })
const runLatestListRequest = createLatestRequest()
const getList = async () => {
  for (const field of ['projectId', 'outboundId'] as const) {
    const raw = queryParams[field]
    if (!raw?.trim()) { queryParams[field] = undefined; queryErrors[field] = ''; continue }
    const normalized = normalizePositiveLong(raw)
    queryErrors[field] = normalized ? '' : '请输入有效的正整数 ID'
    if (!normalized) return
    queryParams[field] = normalized
  }
  await runLatestListRequest({
    request: ProjectDeliverySignoffApi.getSignoffPage, args: [queryParams],
    onStart: () => { loading.value = true; errorMessage.value = '' },
    onSuccess: (data: PageResult<ProjectDeliverySignoffVO[]>) => { list.value = data.list; total.value = data.total },
    onError: () => { errorMessage.value = '客户签收列表未更新，已保留当前页面数据。请重新加载。' },
    onFinish: () => { loading.value = false }
  })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); queryErrors.projectId = ''; queryErrors.outboundId = ''; handleQuery() }

const openForm = () => { if (canCreate.value) formRef.value?.open() }
const openEdit = (row: ProjectDeliverySignoffVO) => { if (canUpdate.value) formRef.value?.open(row) }

const actionLoading = ref(false)
const actionLoadingId = ref<string>()
const actionErrorMessage = ref('')
const getSignoffConfirmationMessage = (signoff: ProjectDeliverySignoffVO) => {
  const warrantyStart = formatDisplayDate(signoff.warrantyStartDate, '')
  const warrantyEnd = formatDisplayDate(signoff.warrantyEndDate, '')
  let warranty = '质保起止日期需同时填写，请返回编辑并核对日期。'
  if (warrantyStart && warrantyEnd) {
    warranty = `本次签收的质保周期为 ${warrantyStart} 至 ${warrantyEnd}。`
  } else if (!signoff.warrantyStartDate && !signoff.warrantyEndDate) {
    warranty = '质保日期未填写，将从出库日起计算六个月，结束日为满六个月的前一天。'
  }
  const missingFields = [
    !signoff.customerName?.trim() && '客户名称',
    !signoff.signoffUser?.trim() && '签收人'
  ].filter(Boolean)
  const missingCustomer = missingFields.length ? `本单未填写${missingFields.join('、')}。` : ''
  const missingAttachment = signoff.attachmentUrls?.length ? '' : '本单未上传正式签收附件。'
  return `${warranty}${missingCustomer}${missingAttachment}请输入确认原因（可选）。`
}

const executeAction = async (id: string, kind: 'confirm' | 'cancel') => {
  if (actionLoading.value || !canUpdate.value) return
  actionLoading.value = true; actionLoadingId.value = id; actionErrorMessage.value = ''
  try {
    const actionId = normalizePositiveLong(id)
    if (!actionId) throw new Error('签收记录 ID 无效')
    const current = await ProjectDeliverySignoffApi.getSignoff(actionId)
    if (current.status !== 'pending') throw new Error('签收状态已变化，仅待签收记录可以确认或取消')
    const result = await ElMessageBox.prompt(kind === 'confirm' ? getSignoffConfirmationMessage(current) : '请输入取消原因（必填）', kind === 'confirm' ? '确认客户签收' : '取消客户签收', {
      confirmButtonText: kind === 'confirm' ? '确认签收' : '确定', cancelButtonText: '取消', inputType: 'textarea',
      inputValidator: (value) => kind === 'confirm' || Boolean(value?.trim()) || '请输入取消原因'
    })
    const reason = String(result.value || '').trim()
    if (kind === 'cancel' && !reason) throw new Error('取消原因不能为空')
    const response = kind === 'confirm' ? await ProjectDeliverySignoffApi.confirmSignoff(actionId, reason || undefined) : await ProjectDeliverySignoffApi.cancelSignoff(actionId, reason)
    if (response !== true) throw new Error(kind === 'confirm' ? '确认客户签收未成功' : '取消客户签收未成功')
    message.success(kind === 'confirm' ? '客户签收已确认' : '客户签收已取消')
    await getList()
    if (detailDrawerVisible.value && detailId.value === id) await loadDetail(id)
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') actionErrorMessage.value = error instanceof Error ? error.message : '客户签收操作失败，页面数据已保留。'
  } finally { actionLoading.value = false; actionLoadingId.value = undefined }
}

const detailDrawerVisible = ref(false)
const relatedDetailVisible = ref(false)
const relatedDetailRef = ref<InstanceType<typeof SignoffRelatedDetailDrawer>>()
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectDeliverySignoffVO>()
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: ProjectDeliverySignoffApi.getSignoff, args: [id],
    onStart: () => { detailLoading.value = true; detailErrorMessage.value = '' },
    onSuccess: (data: ProjectDeliverySignoffVO) => { detail.value = data },
    onError: () => { detailErrorMessage.value = '客户签收详情未加载，业务数据没有变化。' },
    onFinish: () => { detailLoading.value = false }
  })
}
const openDetail = async (id: string) => {
  if (detailId.value !== id) detail.value = undefined
  detailId.value = id
  detailDrawerVisible.value = true
  await loadDetail(id)
}
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const clearDetail = () => { detailId.value = undefined; detail.value = undefined; detailErrorMessage.value = ''; detailLoading.value = false }

onMounted(() => { void getList() })
</script>
