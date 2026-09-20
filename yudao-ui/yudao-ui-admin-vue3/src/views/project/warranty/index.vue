<template>
  <div class="warranty-page" aria-labelledby="warranty-page-title">
    <header class="warranty-hero">
      <div class="warranty-hero__copy"><p>PROJECT CARE · 质保售后</p><div class="warranty-hero__title"><span aria-hidden="true"><Icon icon="ep:medal" :size="25" /></span><div><h1 id="warranty-page-title">质保与售后</h1><small>以真实签收记录建立质保周期，持续追踪问题登记、处理、解决与关闭全过程。</small></div></div></div>
      <div class="warranty-hero__actions"><div class="warranty-hero__context"><span>状态规则</span><strong>当前状态决定合法动作</strong></div><el-button v-if="canCreate" type="primary" data-test="warranty-create" @click="openCreate"><Icon class="mr-5px" icon="ep:plus" />新增质保记录</el-button></div>
      <div class="warranty-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="warranty-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="warranty-section-heading"><div><span>FILTERS</span><h2>筛选质保记录</h2></div><p>按项目、签收来源、质保状态和售后状态组合查询</p></div>
      <el-form ref="queryFormRef" class="warranty-filter-form -mb-15px" :inline="true" :model="queryParams" label-width="92px" @submit.prevent>
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId"><ProjectSelect v-model="queryParams.projectId" data-field="query-projectId" class="!w-240px" /></el-form-item>
        <el-form-item :error="queryErrors.signoffId" label="签收来源" prop="signoffId"><SignoffFilterSelect v-model="queryParams.signoffId" :project-id="queryParams.projectId" data-field="query-signoffId" class="!w-190px" /></el-form-item>
        <el-form-item label="质保状态" prop="warrantyStatus"><el-select v-model="queryParams.warrantyStatus" data-field="query-warrantyStatus" class="!w-150px" clearable placeholder="全部状态"><el-option v-for="option in warrantyStatusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select></el-form-item>
        <el-form-item label="售后状态" prop="afterSaleStatus"><el-select v-model="queryParams.afterSaleStatus" data-field="query-afterSaleStatus" class="!w-150px" clearable placeholder="全部状态"><el-option v-for="option in afterSaleStatusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select></el-form-item>
        <el-form-item class="warranty-filter-form__actions"><el-button data-test="warranty-query" type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button data-test="warranty-reset" @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="warranty-data-card" :body-style="{ padding: '0' }">
      <div class="warranty-data-card__header"><div><span>WARRANTY REGISTER</span><h2>质保与售后列表</h2><p>质保周期来自签收，售后动作严格按当前状态依次推进。</p></div><div class="warranty-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div></div>
      <section v-if="listError" class="warranty-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>质保记录暂时无法加载</strong><p>{{ listError }}</p></div><el-button data-test="warranty-list-retry" plain type="primary" @click="getList">重新加载</el-button></section>
        <div v-if="!listError || list.length" class="warranty-table-shell">
          <el-table v-loading="loading" :data="list">
            <el-table-column align="center" label="序号" type="index" width="70" />
            <el-table-column align="center" label="项目名称" min-width="155"><template #default="{ row }">{{ formatBusinessName(row.projectName, row.projectId) }}</template></el-table-column>
            <el-table-column align="center" label="签收单号" min-width="155" show-overflow-tooltip><template #default="{ row }">{{ formatBusinessName(row.signoffNo, row.signoffId) }}</template></el-table-column>
            <el-table-column label="质保周期" min-width="210"><template #default="{ row }"><div class="warranty-period"><strong>{{ formatDate(row.warrantyStartDate) }}</strong><span>至</span><strong>{{ formatDate(row.warrantyEndDate) }}</strong></div></template></el-table-column>
            <el-table-column align="center" label="质保状态" width="108"><template #default="{ row }"><el-tag effect="light" :type="getWarrantyStatusMeta(row.warrantyStatus).type">{{ getWarrantyStatusMeta(row.warrantyStatus).label }}</el-tag></template></el-table-column>
            <el-table-column align="center" label="售后状态" width="108"><template #default="{ row }"><el-tag effect="light" :type="getAfterSaleStatusMeta(row.afterSaleStatus).type">{{ getAfterSaleStatusMeta(row.afterSaleStatus).label }}</el-tag></template></el-table-column>
            <el-table-column label="问题摘要" min-width="200" show-overflow-tooltip><template #default="{ row }">{{ row.problem || '暂无问题' }}</template></el-table-column>
            <el-table-column align="center" fixed="right" label="操作" width="310"><template #default="{ row }"><el-button :data-test="`warranty-detail-${row.id}`" link type="primary" @click="openDetail(row.id)">详情</el-button><el-button v-if="canUpdate && canOpenCase(row)" :data-test="`warranty-open-case-${row.id}`" link type="warning" @click="openAction(row, 'open-case')">登记问题</el-button><el-button v-if="canUpdate && canStartHandling(row)" :data-test="`warranty-start-handling-${row.id}`" link type="warning" @click="openAction(row, 'start-handling')">开始处理</el-button><el-button v-if="canUpdate && canResolve(row)" :data-test="`warranty-resolve-${row.id}`" link type="success" @click="openAction(row, 'resolve')">标记解决</el-button><el-button v-if="canUpdate && canClose(row)" :data-test="`warranty-close-${row.id}`" link type="danger" @click="openAction(row, 'close')">关闭售后</el-button></template></el-table-column>
            <template #empty><div class="warranty-empty"><span><Icon icon="ep:medal" :size="30" /></span><strong>当前没有匹配的质保记录</strong><p>可调整筛选条件，或从真实签收来源创建记录。</p></div></template>
          </el-table>
        </div>
        <div class="warranty-pagination"><span>共 {{ total }} 条</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="warranty-drawer" destroy-on-close size="min(780px, 100%)" @closed="clearDetail">
      <template #header><div class="warranty-drawer__header"><span>质保与售后详情</span><strong>{{ detail ? formatBusinessName(detail.signoffNo, detail.signoffId) : '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading" class="warranty-detail">
        <section v-if="detailError" class="warranty-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>质保详情暂时无法加载</strong><p>{{ detailError }}</p></div><el-button data-test="warranty-detail-retry" plain type="primary" @click="retryDetail">重试详情</el-button></section>
        <template v-if="detail">
          <div class="warranty-detail__summary"><article><span>质保状态</span><strong><el-tag :type="getWarrantyStatusMeta(detail.warrantyStatus).type" effect="light">{{ getWarrantyStatusMeta(detail.warrantyStatus).label }}</el-tag></strong><small>{{ formatDate(detail.warrantyStartDate) }} 至 {{ formatDate(detail.warrantyEndDate) }}</small></article><article><span>售后状态</span><strong><el-tag :type="getAfterSaleStatusMeta(detail.afterSaleStatus).type" effect="light">{{ getAfterSaleStatusMeta(detail.afterSaleStatus).label }}</el-tag></strong><small>责任人 {{ formatBusinessName(detail.responsibleUserName, detail.responsibleUserId) }}</small></article><article><span>处理记录</span><strong>{{ detailHandlingRecords.length }}</strong><small>历史事件 {{ detailHistory.length }} 条</small></article></div>
          <div v-if="canUpdate" class="warranty-detail__actions"><span>当前合法动作</span><el-button v-if="canOpenCase(detail)" type="warning" @click="openAction(detail, 'open-case')">登记问题</el-button><el-button v-if="canStartHandling(detail)" type="warning" @click="openAction(detail, 'start-handling')">开始处理</el-button><el-button v-if="canResolve(detail)" type="success" @click="openAction(detail, 'resolve')">标记解决</el-button><el-button v-if="canClose(detail)" type="danger" @click="openAction(detail, 'close')">关闭售后</el-button><small v-if="!hasAvailableAction(detail)">当前状态无可执行动作</small></div>
          <section class="warranty-detail__section"><header><Icon icon="ep:document" /><h3>质保信息</h3></header><dl class="warranty-detail-grid"><div><dt>项目名称</dt><dd>{{ formatBusinessName(detail.projectName, detail.projectId) }}</dd></div><div><dt>签收单号</dt><dd>{{ formatBusinessName(detail.signoffNo, detail.signoffId) }}</dd></div><div><dt>版本</dt><dd>V{{ detail.version }}</dd></div><div><dt>质保开始</dt><dd>{{ formatDate(detail.warrantyStartDate) }}</dd></div><div><dt>质保结束</dt><dd>{{ formatDate(detail.warrantyEndDate) }}</dd></div><div><dt>责任人</dt><dd>{{ formatBusinessName(detail.responsibleUserName, detail.responsibleUserId) }}</dd></div></dl></section>
          <section class="warranty-detail__section"><header><Icon icon="ep:chat-line-square" /><h3>当前问题</h3></header><p class="warranty-detail__copy">{{ detail.problem || '暂无售后问题' }}</p><div v-if="detailAttachmentRefs.length" class="warranty-attachments"><el-link v-for="reference in detailAttachmentRefs" :key="reference" :href="reference" target="_blank" rel="noopener noreferrer" type="primary">{{ reference }}</el-link></div><el-empty v-else :image-size="48" description="暂无附件记录引用" /></section>
          <section class="warranty-detail__section"><header><Icon icon="ep:finished" /><h3>处理记录</h3></header><el-empty v-if="!detailHandlingRecords.length" :image-size="54" description="暂无处理记录" /><ol v-else class="warranty-record-list"><li v-for="(record, index) in detailHandlingRecords" :key="`handling-${index}`"><span>{{ String(index + 1).padStart(2, '0') }}</span><dl><div v-for="([name, value], entryIndex) in getRecordEntries(record)" :key="`${name}-${entryIndex}`"><dt>{{ getRecordFieldLabel(name) }}</dt><dd>{{ formatRecordValue(value, name, record) }}</dd></div></dl></li></ol></section>
          <section class="warranty-detail__section"><header><Icon icon="ep:clock" /><h3>操作历史</h3></header><el-empty v-if="!detailHistory.length" :image-size="54" description="暂无操作历史" /><ol v-else class="warranty-record-list"><li v-for="(record, index) in detailHistory" :key="`history-${index}`"><span>{{ String(index + 1).padStart(2, '0') }}</span><dl><div v-for="([name, value], entryIndex) in getRecordEntries(record)" :key="`${name}-${entryIndex}`"><dt>{{ getRecordFieldLabel(name) }}</dt><dd>{{ formatRecordValue(value, name, record) }}</dd></div></dl></li></ol></section>
        </template>
      </div>
    </el-drawer>

    <Dialog v-model="formDialogVisible" title="新增质保记录" width="min(560px, calc(100vw - 32px))">
      <section v-if="formError" class="warranty-state" role="alert"><span><Icon icon="ep:warning" :size="24" /></span><div><strong>质保记录未创建</strong><p>{{ formError }}</p></div></section>
      <el-alert :closable="false" show-icon title="项目、质保日期和初始状态由签收来源确定。" type="info" />
      <el-form ref="formRef" class="mt-18px" :model="formData" label-position="top" @submit.prevent><el-form-item :error="formErrors.signoffId" label="签收来源 ID" required><el-input v-model="formData.signoffId" data-field="form-signoffId" inputmode="numeric" maxlength="19" placeholder="请输入签收记录 ID" /></el-form-item></el-form>
      <template #footer><el-button :disabled="submitLoading" @click="closeForm">取消</el-button><el-button data-test="warranty-create-submit" :loading="submitLoading" type="primary" @click="submitCreate">创建记录</el-button></template>
    </Dialog>

    <Dialog v-model="actionDialogVisible" :title="actionTitle" width="min(640px, calc(100vw - 32px))">
      <section v-if="actionError" class="warranty-state" role="alert"><span><Icon icon="ep:warning" :size="24" /></span><div><strong>售后状态未更新</strong><p>{{ actionError }}</p></div></section>
      <el-alert :closable="false" show-icon :title="actionHint" type="info" />
      <el-form class="mt-18px" label-position="top" @submit.prevent><el-form-item v-if="actionMode === 'open-case'" :error="actionErrors.responsibleUserId" label="责任人 ID" required><el-input v-model="actionForm.responsibleUserId" data-field="action-responsibleUserId" inputmode="numeric" maxlength="19" placeholder="请输入系统用户 ID" /></el-form-item><el-form-item v-if="actionMode !== 'close'" :error="actionErrors.content" label="问题/处理记录" required><el-input v-model="actionForm.content" data-field="action-content" :maxlength="1000" :rows="4" show-word-limit type="textarea" /></el-form-item><el-form-item label="附件"><UploadFile v-model="actionForm.attachmentRefs" data-field="action-attachmentRefs" :limit="5" /></el-form-item></el-form>
      <template #footer><el-button :disabled="actionLoading" @click="closeAction">取消</el-button><el-button data-test="warranty-action-submit" :loading="actionLoading" type="primary" @click="submitAction">{{ actionSubmitLabel }}</el-button></template>
    </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.warranty-page, .warranty-state, .warranty-detail { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.warranty-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }.warranty-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.warranty-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }.warranty-hero__copy > p, .warranty-section-heading span, .warranty-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }.warranty-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }.warranty-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }.warranty-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; letter-spacing: -.025em; }.warranty-hero small { display: block; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }.warranty-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }.warranty-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }.warranty-hero__context span { color: var(--ui-text-secondary); font-size: 11px; }.warranty-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }.warranty-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }.warranty-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }.warranty-hero__trail i:nth-child(1) { left: 0; }.warranty-hero__trail i:nth-child(2) { left: 48%; }.warranty-hero__trail i:nth-child(3) { right: 0; }
.warranty-filter-card, .warranty-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.warranty-data-card { margin-top: 16px; overflow: hidden; }.warranty-section-heading, .warranty-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }.warranty-section-heading { margin-bottom: 18px; }.warranty-section-heading h2, .warranty-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 18px; }.warranty-section-heading p, .warranty-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }.warranty-filter-form__actions { margin-left: auto; }.warranty-data-card__header { padding: 20px 22px 17px; border-bottom: 1px solid var(--ui-border); }.warranty-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 20px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); }.warranty-result-count strong { color: var(--ui-blue-700); font-size: 28px; }.warranty-result-count span, .warranty-result-count small { font-size: 11px; }.warranty-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 13px; margin: 16px 22px; padding: 14px 16px; border: 1px solid var(--ui-danger-border); border-radius: var(--ui-radius-md); color: var(--ui-danger); background: var(--ui-danger-bg); }.warranty-state--permission { border-color: var(--ui-warning-border); color: var(--ui-warning); background: var(--ui-warning-bg); }.warranty-state > span { display: inline-flex; }.warranty-state strong, .warranty-state p { margin: 0; }.warranty-state p { margin-top: 3px; color: var(--ui-text-secondary); font-size: 12px; }.warranty-table-shell { overflow-x: auto; }.warranty-period { display: flex; align-items: center; gap: 6px; }.warranty-period span { color: var(--ui-text-secondary); font-size: 11px; }.warranty-empty { display: grid; justify-items: center; gap: 7px; padding: 36px; color: var(--ui-text-secondary); }.warranty-empty span { display: inline-flex; color: var(--ui-blue-500); }.warranty-empty strong { color: var(--ui-navy-800); }.warranty-empty p { margin: 0; font-size: 12px; }.warranty-pagination { display: flex; min-height: 66px; align-items: center; justify-content: space-between; gap: 16px; padding: 8px 22px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.warranty-drawer__header { display: grid; gap: 4px; }.warranty-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; }.warranty-drawer__header strong { color: var(--ui-navy-950); font-size: 20px; }.warranty-detail { padding: 0 4px 24px; }.warranty-detail__summary { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }.warranty-detail__summary article { min-width: 0; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }.warranty-detail__summary span, .warranty-detail__summary small { display: block; overflow: hidden; color: var(--ui-text-secondary); font-size: 11px; text-overflow: ellipsis; }.warranty-detail__summary strong { display: block; margin: 7px 0 4px; overflow: hidden; color: var(--ui-navy-900); font-size: 20px; text-overflow: ellipsis; }.warranty-detail__actions { display: flex; align-items: center; gap: 8px; margin-top: 12px; padding: 12px 14px; border-left: 3px solid var(--ui-gold-500); background: var(--ui-gold-50); }.warranty-detail__actions > span { margin-right: auto; color: var(--ui-gold-800); font-size: 12px; font-weight: 700; }.warranty-detail__actions small { color: var(--ui-text-secondary); }.warranty-detail__section { margin-top: 20px; padding-top: 18px; border-top: 1px solid var(--ui-border); }.warranty-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; color: var(--ui-blue-600); }.warranty-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }.warranty-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); border-top: 1px solid var(--ui-border); border-left: 1px solid var(--ui-border); }.warranty-detail-grid > div { display: grid; grid-template-columns: 120px minmax(0, 1fr); border-right: 1px solid var(--ui-border); border-bottom: 1px solid var(--ui-border); }.warranty-detail-grid dt { padding: 10px 12px; color: var(--ui-text-secondary); background: var(--ui-canvas); }.warranty-detail-grid dd { min-width: 0; margin: 0; padding: 10px 12px; overflow-wrap: anywhere; color: var(--ui-navy-900); }.warranty-detail__copy { margin: 0; padding: 14px; border-radius: var(--ui-radius-sm); line-height: 1.75; background: var(--ui-canvas); }.warranty-attachments { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 10px; }.warranty-attachments span { padding: 5px 9px; border: 1px solid var(--ui-border); border-radius: 999px; color: var(--ui-blue-700); background: var(--ui-surface); font-size: 11px; }.warranty-record-list { display: grid; gap: 10px; margin: 0; padding: 0; list-style: none; }.warranty-record-list > li { display: grid; grid-template-columns: 42px minmax(0, 1fr); gap: 12px; padding: 13px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }.warranty-record-list > li > span { display: inline-flex; width: 34px; height: 34px; align-items: center; justify-content: center; border-radius: 50%; color: #fff; background: var(--ui-navy-900); font-size: 11px; }.warranty-record-list dl { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 18px; margin: 0; }.warranty-record-list dl > div { min-width: 0; }.warranty-record-list dt { color: var(--ui-text-secondary); font-size: 10px; }.warranty-record-list dd { margin: 3px 0 0; overflow-wrap: anywhere; color: var(--ui-navy-900); }
@media (max-width: 960px) { .warranty-hero, .warranty-section-heading, .warranty-data-card__header, .warranty-pagination { align-items: flex-start; flex-direction: column; }.warranty-hero__actions { width: 100%; justify-content: space-between; }.warranty-hero__context { padding-right: 0; border-right: 0; text-align: left; }.warranty-result-count { padding-left: 0; border-left: 0; } }@media (max-width: 767px) { .warranty-hero__actions, .warranty-state, .warranty-detail__actions { align-items: stretch; flex-direction: column; }.warranty-state { display: flex; }.warranty-detail__summary, .warranty-detail-grid, .warranty-record-list dl { grid-template-columns: 1fr; }.warranty-detail-grid > div { grid-template-columns: 1fr; }.warranty-detail__actions > span { margin-right: 0; }.warranty-record-list > li { grid-template-columns: 1fr; } }@media (prefers-reduced-motion: reduce) { .warranty-page *, .warranty-page *::before, .warranty-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance } from 'element-plus'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { ProjectWarrantyApi, type ProjectWarrantyActionReqVO, type ProjectWarrantyAfterSaleStatus, type ProjectWarrantyCreateReqVO, type ProjectWarrantyPageReqVO, type ProjectWarrantyStatus, type ProjectWarrantyVO } from '@/api/project/warranty'
import { checkPermi } from '@/utils/permission'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import SignoffFilterSelect from './SignoffFilterSelect.vue'

defineOptions({ name: 'ProjectWarranty' })

const LONG_MAX = '9223372036854775807'
const normalizePositiveLong = (value: unknown) => { const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''; if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined; if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined; return normalized }
const warrantyStatusOptions: Array<{ label: string; value: ProjectWarrantyStatus; type: 'info' | 'success' | 'danger' }> = [{ label: '未开始', value: 'NOT_STARTED', type: 'info' }, { label: '质保中', value: 'ACTIVE', type: 'success' }, { label: '已过期', value: 'EXPIRED', type: 'danger' }]
const afterSaleStatusOptions: Array<{ label: string; value: ProjectWarrantyAfterSaleStatus; type: 'info' | 'warning' | 'success' }> = [{ label: '无售后', value: 'NONE', type: 'info' }, { label: '待处理', value: 'OPEN', type: 'warning' }, { label: '处理中', value: 'PROCESSING', type: 'warning' }, { label: '已解决', value: 'RESOLVED', type: 'success' }, { label: '已关闭', value: 'CLOSED', type: 'info' }]
const getWarrantyStatusMeta = (status: unknown) => warrantyStatusOptions.find((option) => option.value === status) || { label: status == null || status === '' ? '—' : '未知状态', type: 'info' as const }
const getAfterSaleStatusMeta = (status: unknown) => afterSaleStatusOptions.find((option) => option.value === status) || { label: status == null || status === '' ? '—' : '未知状态', type: 'info' as const }
const formatDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')
const formatDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const recordFieldLabels: Record<string, string> = { content: '内容', action: '动作', operatorUserName: '操作人', responsibleUserName: '责任人', attachmentRefs: '附件', createTime: '时间', createdAt: '时间', at: '时间', warrantyStatus: '质保状态', afterSaleStatus: '售后状态', remark: '备注', unavailableFields: '历史扩展信息' }
const recordActionLabels: Record<string, string> = { OPEN_CASE: '登记售后问题', START_HANDLING: '开始处理', RESOLVE_CASE: '标记解决', CLOSE_CASE: '关闭售后' }
const getRecordEntries = (record: Record<string, unknown>): Array<[string, unknown]> => {
  const values = { ...record, operatorUserName: record.operatorUserName ?? record.operatorName }
  const entries = Object.entries(values).filter(([key]) => Object.prototype.hasOwnProperty.call(recordFieldLabels, key))
  const hiddenKeys = ['id', 'projectId', 'warrantyId', 'signoffId', 'operatorId', 'operatorUserId', 'operatorName', 'responsibleUserId']
  if (Object.keys(record).some((key) => !Object.prototype.hasOwnProperty.call(recordFieldLabels, key) && !hiddenKeys.includes(key))) {
    entries.push(['unavailableFields', '存在未识别的历史字段，暂未展开'])
  }
  return entries
}
const getRecordFieldLabel = (field: string) => recordFieldLabels[field] || '历史信息'
const formatRecordValue = (value: unknown, field: string, record: Record<string, unknown>): string => {
  if (field === 'operatorUserName') return formatBusinessName(value, record.operatorUserId ?? record.operatorId)
  if (field === 'responsibleUserName') return formatBusinessName(value, record.responsibleUserId)
  if (['createTime', 'createdAt', 'at'].includes(field)) return formatDateTime(value)
  if (value == null || value === '') return '—'
  if (field === 'action') return recordActionLabels[String(value)] || '未知动作'
  if (field === 'warrantyStatus') return getWarrantyStatusMeta(value).label
  if (field === 'afterSaleStatus') return getAfterSaleStatusMeta(value).label
  if (field === 'attachmentRefs') return Array.isArray(value) ? `${value.length} 个附件（见问题附件）` : '附件信息异常'
  // 内容与备注是用户自由文本，不能套用状态/动作映射，也不展开未知对象的内部字段。
  return typeof value === 'object' ? '历史内容格式异常' : String(value)
}

const canCreate = computed(() => checkPermi(['project:warranty:create']))
const canUpdate = computed(() => checkPermi(['project:warranty:update']))
const message = useMessage()
const loading = ref(false)
const listError = ref('')
const list = ref<ProjectWarrantyVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive({ projectId: '', signoffId: '' })
const queryParams = reactive<ProjectWarrantyPageReqVO>({ pageNo: 1, pageSize: 10, projectId: undefined, signoffId: undefined, warrantyStatus: undefined, afterSaleStatus: undefined })
watch(() => queryParams.projectId, () => { queryParams.signoffId = undefined; queryErrors.signoffId = '' }, { flush: 'sync' })
const runLatestListRequest = createLatestRequest()
const getList = async () => { await runLatestListRequest({ request: ProjectWarrantyApi.getWarrantyPage, args: [queryParams], onStart: () => { loading.value = true; listError.value = '' }, onSuccess: (data: PageResult<ProjectWarrantyVO[]>) => { list.value = data.list; total.value = data.total }, onError: (error: unknown) => { listError.value = getBusinessErrorMessage(error, '质保列表加载') }, onFinish: () => { loading.value = false } }) }
const normalizeQueryId = (field: 'projectId' | 'signoffId') => { const raw = queryParams[field]; if (!raw?.trim()) { queryParams[field] = undefined; queryErrors[field] = ''; return true }; const normalized = normalizePositiveLong(raw); queryErrors[field] = normalized ? '' : '请输入有效的正整数 ID'; if (normalized) queryParams[field] = normalized; return !!normalized }
const handleQuery = () => { if (!normalizeQueryId('projectId') || !normalizeQueryId('signoffId')) return; queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); queryParams.pageNo = 1; queryErrors.projectId = ''; queryErrors.signoffId = ''; void getList() }

const detailDrawerVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailId = ref<string>()
const detail = ref<ProjectWarrantyVO>()
const runLatestDetailRequest = createLatestRequest()
const detailHandlingRecords = computed(() => detail.value?.handlingRecords || [])
const detailHistory = computed(() => detail.value?.history || [])
const detailAttachmentRefs = computed(() => detail.value?.attachmentRefs || [])
const loadDetail = async (id: string) => runLatestDetailRequest({ request: ProjectWarrantyApi.getWarranty, args: [id], onStart: () => { detailLoading.value = true; detailError.value = '' }, onSuccess: (data: ProjectWarrantyVO) => { detail.value = data }, onError: (error: unknown) => { detailError.value = getBusinessErrorMessage(error, '质保详情加载') }, onFinish: () => { detailLoading.value = false } })
const openDetail = async (id: string) => { const isDifferentWarranty = detailId.value !== id; detailId.value = id; if (isDifferentWarranty) { detail.value = undefined; detailError.value = '' }; detailDrawerVisible.value = true; await loadDetail(id) }
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const clearDetail = () => { detailId.value = undefined; detail.value = undefined; detailError.value = ''; detailLoading.value = false }

const formDialogVisible = ref(false)
const submitLoading = ref(false)
const formError = ref('')
const formRef = ref<FormInstance>()
const formErrors = reactive({ signoffId: '' })
const formData = reactive<{ signoffId: string }>({ signoffId: '' })
const resetForm = () => { formData.signoffId = ''; formErrors.signoffId = ''; formError.value = ''; submitLoading.value = false; formRef.value?.resetFields() }
const openCreate = () => { resetForm(); formDialogVisible.value = true }
const closeForm = () => { if (!submitLoading.value) formDialogVisible.value = false }
const submitCreate = async () => { if (submitLoading.value) return; const signoffId = normalizePositiveLong(formData.signoffId); formErrors.signoffId = signoffId ? '' : '请输入有效的正整数 ID'; if (!signoffId) return; const data: ProjectWarrantyCreateReqVO = { signoffId }; submitLoading.value = true; formError.value = ''; try { const id = await ProjectWarrantyApi.createWarranty(data); if (!normalizePositiveLong(id)) throw new Error('质保记录创建未返回有效 ID'); message.success('质保记录已创建'); formDialogVisible.value = false; await getList() } catch (error) { formError.value = getBusinessErrorMessage(error, '质保记录创建') } finally { submitLoading.value = false } }

type ActionMode = 'open-case' | 'start-handling' | 'resolve' | 'close'
const actionDialogVisible = ref(false)
const actionLoading = ref(false)
const actionError = ref('')
const actionTarget = ref<ProjectWarrantyVO>()
const actionMode = ref<ActionMode>('open-case')
const actionForm = reactive<{ responsibleUserId: string; content: string; attachmentRefs: string[] }>({ responsibleUserId: '', content: '', attachmentRefs: [] })
const actionErrors = reactive({ responsibleUserId: '', content: '' })
const actionConfig: Record<ActionMode, { title: string; hint: string; submit: string }> = { 'open-case': { title: '登记售后问题', hint: '登记后售后状态进入待处理，并指定责任人。', submit: '登记问题' }, 'start-handling': { title: '开始处理售后', hint: '记录本次处理说明，售后状态进入处理中。', submit: '开始处理' }, resolve: { title: '标记售后已解决', hint: '填写解决结果，售后状态进入已解决。', submit: '标记解决' }, close: { title: '关闭售后记录', hint: '仅已解决记录可以关闭，关闭后不再开放后续状态动作。', submit: '确认关闭' } }
const actionTitle = computed(() => actionConfig[actionMode.value].title)
const actionHint = computed(() => actionConfig[actionMode.value].hint)
const actionSubmitLabel = computed(() => actionConfig[actionMode.value].submit)
const openAction = (row: ProjectWarrantyVO, mode: ActionMode) => { actionTarget.value = row; actionMode.value = mode; actionForm.responsibleUserId = ''; actionForm.content = ''; actionForm.attachmentRefs = []; actionErrors.responsibleUserId = ''; actionErrors.content = ''; actionError.value = ''; actionDialogVisible.value = true }
const closeAction = () => { if (actionLoading.value) return; actionDialogVisible.value = false; actionTarget.value = undefined; actionError.value = '' }
const getActionRequest = (mode: ActionMode) => ({ 'open-case': ProjectWarrantyApi.openCase, 'start-handling': ProjectWarrantyApi.startHandling, resolve: ProjectWarrantyApi.resolve, close: ProjectWarrantyApi.close })[mode]
const submitAction = async () => {
  if (actionLoading.value) return
  const target = actionTarget.value
  if (!target) { actionError.value = '未选择质保记录，请关闭窗口后重试。'; return }
  const responsibleUserId = actionMode.value === 'open-case' ? normalizePositiveLong(actionForm.responsibleUserId) : undefined
  const needsContent = actionMode.value !== 'close'
  actionErrors.responsibleUserId = actionMode.value === 'open-case' && !responsibleUserId ? '请输入有效的正整数 ID' : ''
  actionErrors.content = needsContent && !actionForm.content.trim() ? '请输入问题或处理记录' : ''
  if (actionErrors.responsibleUserId || actionErrors.content) return
  const attachmentRefs = actionForm.attachmentRefs
  actionLoading.value = true; actionError.value = ''
  try {
    const current = await ProjectWarrantyApi.getWarranty(target.id)
    const allowed = actionMode.value === 'open-case' ? canOpenCase(current) : actionMode.value === 'start-handling' ? canStartHandling(current) : actionMode.value === 'resolve' ? canResolve(current) : canClose(current)
    if (!allowed) throw new Error('质保或售后状态已变化，当前动作不再允许')
    const data: ProjectWarrantyActionReqVO = { warrantyId: current.id, ...(responsibleUserId ? { responsibleUserId } : {}), ...(needsContent ? { content: actionForm.content.trim() } : {}), ...(attachmentRefs.length ? { attachmentRefs } : {}) }
    const result = await getActionRequest(actionMode.value)(data)
    if (result !== true) throw new Error('质保状态操作未成功')
    message.success(`${actionTitle.value}成功`); actionDialogVisible.value = false; actionTarget.value = undefined; await getList(); if (detailDrawerVisible.value && detailId.value === target.id) await loadDetail(target.id)
  }
  catch (error) { actionError.value = getBusinessErrorMessage(error, '质保状态操作') }
  finally { actionLoading.value = false }
}
const canOpenCase = (row: ProjectWarrantyVO) => row.warrantyStatus === 'ACTIVE' && row.afterSaleStatus === 'NONE'
const canStartHandling = (row: ProjectWarrantyVO) => row.afterSaleStatus === 'OPEN'
const canResolve = (row: ProjectWarrantyVO) => row.afterSaleStatus === 'PROCESSING'
const canClose = (row: ProjectWarrantyVO) => row.afterSaleStatus === 'RESOLVED'
const hasAvailableAction = (row: ProjectWarrantyVO) => canOpenCase(row) || canStartHandling(row) || canResolve(row) || canClose(row)

onMounted(getList)
</script>
