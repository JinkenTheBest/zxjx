<template>
  <div class="ledger-page" aria-labelledby="ledger-page-title">
    <header v-if="!embedded" class="ledger-hero">
      <div class="ledger-hero__copy"><p>STOCK AUDIT · 不可变流水</p><div class="ledger-hero__title"><span aria-hidden="true"><Icon icon="ep:data-analysis" :size="25" /></span><div><h1 id="ledger-page-title">库存流水</h1><small>追溯每一次入库、出库与冲销后的数量变化；账簿只读，便于核对库存变化。</small></div></div></div>
      <div class="ledger-hero__context"><span>审计原则</span><strong>原流水永久保留</strong><small>纠错通过反向流水完成</small></div>
      <div class="ledger-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="ledger-filter-card" :body-style="{ padding: '20px 22px', height: 'auto', maxHeight: 'none', overflow: 'visible' }">
      <div class="ledger-section-heading"><div><span>FILTERS</span><h2>筛选库存流水</h2></div></div>
      <el-form ref="queryFormRef" class="ledger-filter-form app-filter-form" :model="queryParams" label-position="top" @submit.prevent>
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId"><ProjectSelect v-model="queryParams.projectId" @change="clearRecordFilters" /></el-form-item>
        <el-form-item :error="queryErrors.materialId" label="物料" prop="materialId"><MaterialSelect v-model="queryParams.materialId" @update:model-value="clearRecordFilters" /></el-form-item>
        <el-form-item label="业务类型" prop="bizType"><el-select v-model="queryParams.bizType" clearable filterable placeholder="请选择业务类型" @change="clearRecordFilters"><el-option v-for="(item, value) in businessTypeMap" :key="value" :label="item.label" :value="value" /></el-select></el-form-item>
        <el-form-item :error="queryErrors.bizId" label="业务单据" prop="bizId"><LedgerRecordSelect v-model="queryParams.bizId" field="bizId" :project-id="queryParams.projectId" :material-id="queryParams.materialId" :biz-type="queryParams.bizType" @business-change="selectBusinessType" /></el-form-item>
        <el-form-item :error="queryErrors.ledgerId" label="库存流水" prop="ledgerId"><LedgerRecordSelect v-model="queryParams.ledgerId" field="ledgerId" :biz-id="queryParams.bizId" :project-id="queryParams.projectId" :material-id="queryParams.materialId" :biz-type="queryParams.bizType" /></el-form-item>
        <el-form-item label="创建时间" prop="createTime"><el-date-picker v-model="queryParams.createTime" end-placeholder="结束时间" range-separator="至" start-placeholder="开始时间" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item>
        <el-form-item class="ledger-filter-form__actions"><el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="ledger-data-card" :body-style="{ padding: '0' }">
      <div class="ledger-data-card__header"><div><span>IMMUTABLE REGISTER</span><h2>库存变动明细</h2></div><div class="ledger-result-count" aria-live="polite"><span>流水总数</span><strong>{{ total }}</strong><small>条</small></div></div>
      <section class="ledger-readonly-note"><Icon icon="ep:lock" :size="19" /><div><strong>只读审计账簿</strong><span>按实际仓库追溯入库、出库与冲销记录。供应商处材料不计仓库现存；历史记录保留原始数量与仓库信息。</span></div></section>
      <section v-if="errorMessage" class="ledger-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>库存流水暂时无法加载</strong><p>{{ errorMessage }}</p></div><el-button plain type="primary" @click="getList">重新加载</el-button></section>
      <div v-if="!errorMessage || list.length" class="ledger-table-shell">
        <el-table v-loading="loading" :data="list" @row-click="openDetail">
          <el-table-column align="center" label="序号" type="index" width="70" />
          <el-table-column align="center" label="物料名称" min-width="145"><template #default="{ row }">{{ formatBusinessName(row.materialName, row.materialId) }}</template></el-table-column>
          <el-table-column align="center" label="项目名称" min-width="145"><template #default="{ row }">{{ formatBusinessName(row.projectName, row.projectId) }}</template></el-table-column>
          <el-table-column label="业务来源" min-width="175"><template #default="{ row }"><div class="ledger-biz"><el-tag effect="plain" :type="getBusinessType(row.bizType).type">{{ getBusinessType(row.bizType).label }}</el-tag></div></template></el-table-column>
          <el-table-column align="center" label="库存动作" width="140"><template #default="{ row }"><el-tag effect="light" :type="getDirection(row.changeQty).type">{{ movementLabel(row) }}</el-tag></template></el-table-column>
          <el-table-column label="库存位置" min-width="190"><template #default="{ row }">{{ warehouseLabel(row) }}</template></el-table-column>
          <el-table-column label="该位置数量（前 → 后）" min-width="180"><template #default="{ row }">{{ formatDecimal(row.beforeQty) }} → {{ formatDecimal(row.afterQty) }}<small v-if="row.quantityScope === 'material'">（物料总量）</small></template></el-table-column>
          <el-table-column label="业务单号 / 描述" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ getBusinessLabel(row) }}</template></el-table-column>
          <el-table-column align="center" label="记录关系" min-width="150"><template #default="{ row }"><div class="ledger-relation"><el-tag effect="plain" :type="row.reverseFlag ? 'warning' : 'info'">{{ row.reverseFlag ? '反向流水' : '原始流水' }}</el-tag><el-button v-if="row.reverseSourceId" link type="primary" :loading="sourceLoading && sourceTargetId === row.reverseSourceId" @click.stop="openSourceLedger(row.reverseSourceId)">查看原始流水</el-button></div></template></el-table-column>
          <el-table-column align="right" label="本条变动数量" width="120"><template #default="{ row }"><strong :class="['ledger-number', `ledger-number--${getDirection(row.changeQty).key}`]">{{ formatDecimal(row.changeQty) }}</strong></template></el-table-column>
          <el-table-column align="right" label="原记录物料总量（前）" width="115"><template #default="{ row }">{{ totalQty(row, 'beforeQty') }}</template></el-table-column>
          <el-table-column align="right" label="原记录物料总量（后）" width="115"><template #default="{ row }">{{ totalQty(row, 'afterQty') }}</template></el-table-column>
          <el-table-column label="操作人" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ getOperatorLabel(row) }}</template></el-table-column>
          <el-table-column align="right" label="原记录可用库存（前）" width="130"><template #default="{ row }">{{ totalQty(row, 'beforeAvailableQty') }}</template></el-table-column>
          <el-table-column align="right" label="原记录可用库存（后）" width="130"><template #default="{ row }">{{ totalQty(row, 'afterAvailableQty') }}</template></el-table-column>
          <el-table-column align="right" label="金额" min-width="145" show-overflow-tooltip><template #default="{ row }">{{ formatLedgerAmount(row) }}</template></el-table-column>
          <el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => formatDateTime(row.createTime)" />
          <el-table-column align="center" fixed="right" label="操作" width="84"><template #default="{ row }"><el-button link type="primary" @click.stop="openDetail(row)">详情</el-button></template></el-table-column>
          <template #empty><div class="ledger-empty"><span><Icon icon="ep:data-line" :size="30" /></span><strong>当前没有匹配的库存流水</strong><p>调整筛选条件后可重新查询。</p></div></template>
        </el-table>
      </div>
      <div class="ledger-pagination"><span>共 {{ total }} 条</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="ledger-drawer" destroy-on-close size="min(680px, 100%)" @close="clearDetail">
      <template #header><div class="ledger-drawer__header"><span>库存流水详情</span><strong>{{ detail ? getBusinessLabel(detail) : sourceLoading ? '正在加载原始流水' : '原始流水详情' }}</strong></div></template>
      <el-skeleton v-if="sourceLoading" :rows="5" animated />
      <section v-if="sourceError" class="ledger-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>原始流水暂时无法查看</strong><p>{{ sourceError }}</p></div><el-button v-if="sourceTargetId" plain type="primary" @click="retrySourceLedger">重试查看</el-button></section>
      <template v-if="detail">
        <el-alert v-if="isOutsourcingIssue(detail)" :closable="false" type="info" show-icon title="外协记录保留原始仓库与数量。历史供应商接收流水仅供追溯，不代表本仓入库。" />
        <div class="ledger-detail__summary"><article><span>库存动作</span><strong>{{ movementLabel(detail) }}</strong><small>{{ getBusinessType(detail.bizType).label }}</small></article><article><span>本条变动数量</span><strong>{{ formatDecimal(detail.changeQty) }}</strong></article><article><span>原记录物料总量（后）</span><strong>{{ totalQty(detail, 'afterQty') }}</strong><small>变动前 {{ totalQty(detail, 'beforeQty') }}</small></article></div>
        <section class="ledger-detail__section"><header><Icon icon="ep:link" /><h3>业务来源</h3></header><dl class="ledger-detail-grid"><div><dt>操作人</dt><dd>{{ getOperatorLabel(detail) }}</dd></div><div><dt>原记录可用库存（前）</dt><dd>{{ totalQty(detail, 'beforeAvailableQty') }}</dd></div><div><dt>原记录可用库存（后）</dt><dd>{{ totalQty(detail, 'afterAvailableQty') }}</dd></div><div><dt>业务类型</dt><dd>{{ getBusinessType(detail.bizType).label }}</dd></div><div><dt>业务单号 / 描述</dt><dd>{{ getBusinessLabel(detail) }}</dd></div><div><dt>创建时间</dt><dd>{{ formatDateTime(detail.createTime) }}</dd></div><div><dt>项目名称</dt><dd>{{ formatBusinessName(detail.projectName, detail.projectId) }}</dd></div><div><dt>物料名称</dt><dd>{{ formatBusinessName(detail.materialName, detail.materialId) }}</dd></div><div><dt>记录关系</dt><dd>{{ detail.reverseFlag ? '反向流水' : '原始流水' }}</dd></div><div><dt>冲销来源</dt><dd><el-button v-if="detail.reverseSourceId" link type="primary" @click="openSourceLedger(detail.reverseSourceId)">查看原始流水</el-button><span v-else>—</span></dd></div></dl></section>
        <section class="ledger-detail__section"><header><Icon icon="ep:coin" /><h3>数量与计价</h3></header><dl class="ledger-detail-grid"><div><dt>库存位置</dt><dd>{{ warehouseLabel(detail) }}</dd></div><div><dt>原始数量口径</dt><dd>{{ scopeLabel(detail) }}</dd></div><div><dt>原口径可用（前）</dt><dd>{{ formatDecimal(detail.beforeAvailableQty) }}</dd></div><div><dt>原口径可用（后）</dt><dd>{{ formatDecimal(detail.afterAvailableQty) }}</dd></div><div><dt>变动数量</dt><dd>{{ formatDecimal(detail.changeQty) }}</dd></div><div><dt>原口径现存（前）</dt><dd>{{ formatDecimal(detail.beforeQty) }}</dd></div><div><dt>原口径现存（后）</dt><dd>{{ formatDecimal(detail.afterQty) }}</dd></div><div><dt>单价</dt><dd>{{ formatLedgerUnitPrice(detail) }}</dd></div><div><dt>金额</dt><dd>{{ formatLedgerAmount(detail) }}</dd></div><template v-if="detail.netUnitPrice != null || detail.netAmount != null"><div><dt>原含税单价</dt><dd>{{ formatLedgerDecimal(detail.unitPrice, formatBatchPrice, '单价') }}</dd></div><div><dt>税率</dt><dd>{{ formatTaxMoney(detail.taxRate) }}%</dd></div><div><dt>原含税金额</dt><dd>{{ formatLedgerDecimal(detail.amount, formatStockDetailAmount, '金额') }}</dd></div></template></dl></section>
        <details v-if="scopeSnapshot.rows.length || scopeSnapshot.error" class="ledger-detail__section">
          <summary>历史库存分布快照（{{ scopeSnapshot.rows.length }} 项）</summary>
          <template v-if="scopeSnapshot.error"><p role="alert">{{ scopeSnapshot.error }}</p><pre style="white-space: pre-wrap; overflow-wrap: anywhere">{{ detail.scopeChanges }}</pre></template>
          <dl v-for="(scope, index) in scopeSnapshot.rows" :key="index" class="ledger-detail-grid">
            <div><dt>项目编号</dt><dd>{{ scope.projectId ?? '未关联项目' }}</dd></div>
            <div><dt>仓库</dt><dd>{{ scope.warehouseCode === 'default' ? '默认仓库' : scope.warehouseCode || '未记录' }}</dd></div>
            <div><dt>原记录现存（前 → 后）</dt><dd>{{ formatDecimal(scope.beforeQty) }} → {{ formatDecimal(scope.afterQty) }}</dd></div>
            <div><dt>原记录可用（前 → 后）</dt><dd>{{ formatDecimal(scope.beforeAvailableQty) }} → {{ formatDecimal(scope.afterAvailableQty) }}</dd></div>
          </dl>
        </details>
        <el-alert class="mt-20px" :closable="false" show-icon title="该记录为不可变审计流水；如需纠错，应从对应业务单据执行合法冲销动作。" type="info" />
      </template>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
.ledger-page .ledger-filter-card { height: auto; max-height: none; overflow: visible; }
.ledger-filter-form { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 20px 24px; }
.ledger-filter-form :deep(.el-form-item) { min-width: 0; margin: 0; }
.ledger-filter-form :deep(.el-form-item__content) { min-width: 0; }
.ledger-filter-form :deep(.el-select), .ledger-filter-form :deep(.el-date-editor) { width: 100%; min-width: 0; box-sizing: border-box; }
.ledger-filter-form .ledger-filter-form__actions { grid-column: 1 / -1; margin: 0; }
.ledger-filter-form__actions :deep(.el-form-item__content) { justify-content: flex-end; }
@media (max-width: 1200px) { .ledger-filter-form { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 767px) { .ledger-filter-form { grid-template-columns: minmax(0, 1fr); } }
.ledger-page, .ledger-state, .ledger-detail__summary, .ledger-detail__section { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.ledger-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }.ledger-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.ledger-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }.ledger-hero__copy > p, .ledger-section-heading span, .ledger-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }.ledger-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }.ledger-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }.ledger-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; letter-spacing: -.025em; }.ledger-hero small { display: block; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }.ledger-hero__context { display: grid; gap: 2px; text-align: right; }.ledger-hero__context span, .ledger-hero__context small { color: var(--ui-text-secondary); font-size: 11px; }.ledger-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }.ledger-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }.ledger-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }.ledger-hero__trail i:nth-child(1) { left: 0; }.ledger-hero__trail i:nth-child(2) { left: 48%; }.ledger-hero__trail i:nth-child(3) { right: 0; }
.ledger-filter-card, .ledger-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.ledger-data-card { margin-top: 16px; overflow: hidden; }.ledger-section-heading, .ledger-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }.ledger-section-heading { margin-bottom: 18px; }.ledger-section-heading h2, .ledger-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 18px; }.ledger-filter-form__actions { margin-left: auto; }.ledger-data-card__header { padding: 20px 22px 17px; border-bottom: 1px solid var(--ui-border); }.ledger-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 20px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); }.ledger-result-count strong { color: var(--ui-blue-700); font-size: 28px; }.ledger-result-count span, .ledger-result-count small { font-size: 11px; }.ledger-readonly-note { display: flex; align-items: center; gap: 11px; margin: 14px 22px 0; padding: 12px 14px; border-left: 3px solid var(--ui-gold-500); color: var(--ui-gold-800); background: var(--ui-gold-50); }.ledger-readonly-note div { display: grid; gap: 2px; }.ledger-readonly-note span { color: var(--ui-text-secondary); font-size: 12px; }.ledger-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 13px; margin: 16px 22px; padding: 14px 16px; border: 1px solid var(--ui-danger-border); border-radius: var(--ui-radius-md); color: var(--ui-danger); background: var(--ui-danger-bg); }.ledger-state > span { display: inline-flex; }.ledger-state strong, .ledger-state p { margin: 0; }.ledger-state p { margin-top: 3px; color: var(--ui-text-secondary); font-size: 12px; }.ledger-table-shell { overflow-x: auto; }.ledger-biz { display: grid; justify-items: start; gap: 4px; }.ledger-number { font-variant-numeric: tabular-nums; }.ledger-number--in { color: var(--ui-success); }.ledger-number--out { color: var(--ui-danger); }.ledger-number--flat { color: var(--ui-text-secondary); }.ledger-empty { display: grid; justify-items: center; gap: 7px; padding: 36px; color: var(--ui-text-secondary); }.ledger-empty span { display: inline-flex; color: var(--ui-blue-500); }.ledger-empty strong { color: var(--ui-navy-800); }.ledger-empty p { margin: 0; font-size: 12px; }.ledger-pagination { display: flex; min-height: 66px; align-items: center; justify-content: space-between; gap: 16px; padding: 8px 22px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.ledger-drawer__header { display: grid; gap: 4px; }.ledger-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; }.ledger-drawer__header strong { color: var(--ui-navy-950); font-size: 20px; }.ledger-detail__summary { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }.ledger-detail__summary article { min-width: 0; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }.ledger-detail__summary span, .ledger-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; }.ledger-detail__summary strong { display: block; margin: 7px 0 4px; overflow: hidden; color: var(--ui-navy-900); font-size: 20px; text-overflow: ellipsis; }.ledger-detail__section { margin-top: 20px; padding-top: 18px; border-top: 1px solid var(--ui-border); }.ledger-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; color: var(--ui-blue-600); }.ledger-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }.ledger-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); border-top: 1px solid var(--ui-border); border-left: 1px solid var(--ui-border); }.ledger-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); border-right: 1px solid var(--ui-border); border-bottom: 1px solid var(--ui-border); }.ledger-detail-grid dt { padding: 10px 12px; color: var(--ui-text-secondary); background: var(--ui-canvas); }.ledger-detail-grid dd { min-width: 0; margin: 0; padding: 10px 12px; overflow-wrap: anywhere; color: var(--ui-navy-900); }
@media (max-width: 960px) { .ledger-hero, .ledger-section-heading, .ledger-data-card__header, .ledger-pagination { align-items: flex-start; flex-direction: column; }.ledger-hero__context { text-align: left; }.ledger-result-count { padding-left: 0; border-left: 0; } }@media (max-width: 767px) { .ledger-state { display: flex; align-items: stretch; flex-direction: column; }.ledger-detail__summary, .ledger-detail-grid { grid-template-columns: 1fr; }.ledger-detail-grid > div { grid-template-columns: 1fr; } }@media (prefers-reduced-motion: reduce) { .ledger-page *, .ledger-page *::before, .ledger-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { formatBatchQuantity, formatBatchPrice, formatBatchAmount } from '@/views/project/warehouse/warehouseBatchDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import { computed } from 'vue'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import MaterialSelect from '@/components/MaterialSelect/index.vue'
import LedgerRecordSelect from './LedgerRecordSelect.vue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance } from 'element-plus'
import { ProjectStockLedgerApi, type ProjectStockLedgerPageReqVO, type ProjectStockLedgerVO } from '@/api/project/stockLedger'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'

defineOptions({ name: 'ProjectStockLedger' })
const props = defineProps<{ warehouseId?: string; embedded?: boolean }>()

type QueryParams = ProjectStockLedgerPageReqVO
type StockLedgerRow = Omit<ProjectStockLedgerVO, 'id' | 'materialId' | 'projectId' | 'bizId' | 'reverseSourceId' | 'changeQty' | 'beforeQty' | 'afterQty' | 'unitPrice' | 'amount'> & {
  id: string
  materialId: string
  projectId?: string
  bizId: string
  reverseSourceId?: string
  changeQty: string
  beforeQty: string
  afterQty: string
  unitPrice?: string
  amount?: string
}
const LONG_MAX = '9223372036854775807'
const normalizePositiveLong = (value: unknown) => {
  // Long 响应有数字与字符串两种；不安全的 Number 已丢失精度，不能用作关联 ID。
  const text = typeof value === 'string' ? value.trim() : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  const normalized = text.replace(/^0+/, '')
  if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
const formatLedgerDecimal = (value: unknown, formatter: (value: string) => string, field: string) => {
  const text = (typeof value === 'number' ? asResponseDecimal(value) ?? String(value) : value == null ? '' : String(value)).trim()
  if (!text) return '未记录'
  try {
    const formatted = formatter(text.replace(/^[+-]/, ''))
    return text.startsWith('-') && /[1-9]/.test(formatted) ? `-${formatted}` : formatted
  } catch (cause) {
    console.error(`库存流水${field}展示失败：${field}格式异常`, cause)
    return `${field}异常`
  }
}
const formatDecimal = (value: unknown) => formatLedgerDecimal(value, formatBatchQuantity, '数量')
const formatDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const getOperatorLabel = (row: ProjectStockLedgerVO) => row.operatorName?.trim() || (row.creator?.trim() ? '人员编号 ' + row.creator.trim() : '未记录')
const getBusinessLabel = (row: ProjectStockLedgerVO) => row.bizNo?.trim() || row.bizDescription?.trim() || (row.bizId ? '业务信息不可用' : '—')
const asResponseDecimal = (value: unknown) => {
  // 只格式化真实响应用于只读展示，不重新计算，也不将精确字符串转为浮点数。
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) return undefined
    const text = String(value)
    const match = /^(-?)(\d+)(?:\.(\d+))?e([+-]?\d+)$/.exec(text)
    if (!match) return text
    // 只展开JSON数值响应的指数，不舍入；精确字符串继续原样传递。
    const digits = match[2] + (match[3] || '')
    const point = match[2].length + Number(match[4])
    const plain = point <= 0 ? `0.${'0'.repeat(-point)}${digits}`
      : point >= digits.length ? digits.padEnd(point, '0')
        : `${digits.slice(0, point)}.${digits.slice(point)}`
    return match[1] + plain
  }
  return typeof value === 'string' && value.trim() ? value.trim() : undefined
}
const toStockLedgerRow = (data: ProjectStockLedgerVO): StockLedgerRow => {
  const id = normalizePositiveLong(data.id)
  const materialId = normalizePositiveLong(data.materialId)
  const bizType = data.bizType?.trim().toUpperCase()
  // 首次库存初始化和公司领料出库的流水用 0 表示无关联项目。
  const hasNoProject = (bizType === 'STOCK_INITIALIZATION' || bizType === 'MATERIAL_REQUISITION') && (data.projectId === 0 || data.projectId === '0')
  const hasProject = data.projectId != null && !hasNoProject
  const projectId = hasProject ? normalizePositiveLong(data.projectId) : undefined
  const bizId = normalizePositiveLong(data.bizId)
  const reverseSourceId = data.reverseSourceId == null ? undefined : normalizePositiveLong(data.reverseSourceId)
  if (!id || !materialId || (hasProject && !projectId) || !bizId || (data.reverseSourceId != null && !reverseSourceId)) throw new Error('库存流水包含无效的正整数 ID')
  const changeQty = asResponseDecimal(data.changeQty)
  const beforeQty = asResponseDecimal(data.beforeQty)
  const afterQty = asResponseDecimal(data.afterQty)
  const unitPrice = data.unitPrice == null ? undefined : asResponseDecimal(data.unitPrice)
  const amount = data.amount == null ? undefined : asResponseDecimal(data.amount)
  if (!changeQty || !beforeQty || !afterQty || (data.unitPrice != null && !unitPrice) || (data.amount != null && !amount)) throw new Error('库存流水缺少有效的数量或金额信息')
  return {
    ...data, id, materialId, projectId, bizId, changeQty, beforeQty, afterQty,
    unitPrice, amount, reverseSourceId
  }
}
const getDirection = (value: unknown) => { const text = String(value ?? '').trim(); const nonZero = /[1-9]/.test(text); if (!nonZero) return { key: 'flat', label: '现存未变', type: 'info' as const }; if (text.startsWith('-')) return { key: 'out', label: '减少', type: 'danger' as const }; return { key: 'in', label: '增加', type: 'success' as const } }
const isSupplierStock = (row: ProjectStockLedgerVO) => (row.warehouseCode || '').toLowerCase().startsWith('outsourcing:')
const isOutsourcingIssue = (row: ProjectStockLedgerVO) => row.bizType.toUpperCase() === 'OUTSOURCING_ISSUE'
const warehouseLabel = (row: ProjectStockLedgerVO) => {
  if (isSupplierStock(row)) return '历史外协记录（不计现存）'
  if (row.quantityScope === 'material') return '物料总库存（原记录）'
  return row.warehouseName?.trim() || row.warehouseCode?.trim() || '仓库名称未记录'
}
const movementLabel = (row: ProjectStockLedgerVO) => {
  const direction = getDirection(row.changeQty)
  if (!isOutsourcingIssue(row) || !row.warehouseCode || direction.key === 'flat') return direction.label
  if (isSupplierStock(row)) return direction.key === 'in' ? '供应商接收' : '供应商转出'
  return direction.key === 'out' ? '本仓发出' : '本仓收回'
}
const businessTypeMap: Record<string, { label: string; type: 'success' | 'warning' | 'info' | 'primary' }> = { STOCK_INITIALIZATION: { label: '首次库存初始化', type: 'success' }, MATERIAL_RECONCILIATION: { label: '历史库存补正', type: 'primary' }, MATERIAL_INITIAL: { label: '档案期初库存', type: 'primary' }, MATERIAL_ADJUSTMENT: { label: '档案库存调整', type: 'primary' }, PRODUCT_INBOUND: { label: '成品入库', type: 'success' }, PROJECT_PURCHASE_INBOUND: { label: '采购入库', type: 'success' }, PRODUCT_OUTBOUND: { label: '成品出库', type: 'warning' }, MATERIAL_REQUISITION: { label: '领料出库', type: 'warning' }, OUTSOURCING_ISSUE: { label: '外协发料', type: 'warning' }, OUTSOURCING_RECEIPT: { label: '外协收货', type: 'success' }, OUTSOURCING_RECONCILIATION: { label: '外协对账', type: 'primary' } }
const formatStockDetailAmount = (value: string) => {
  formatBatchAmount(value)
  return formatTaxMoney(value)
}
const formatLedgerAmount = (row: ProjectStockLedgerVO) =>
  formatLedgerDecimal(row.netAmount ?? row.amount, formatStockDetailAmount, '金额')
const formatLedgerUnitPrice = (row: ProjectStockLedgerVO) =>
  formatLedgerDecimal(row.netUnitPrice ?? row.unitPrice, formatBatchPrice, '单价')
const getBusinessType = (value: string) => {
  const key = typeof value === 'string' ? value.trim().toUpperCase() : ''
  return Object.prototype.hasOwnProperty.call(businessTypeMap, key) ? businessTypeMap[key] : { label: '未知业务', type: 'info' as const }
}

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<StockLedgerRow[]>([])
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive({ ledgerId: '', materialId: '', projectId: '', bizId: '' })
const route = useRoute()
const routeQueryValue = (value: unknown) => typeof value === 'string' ? value : undefined
const queryParams = reactive<QueryParams>({ pageNo: 1, pageSize: 10, ledgerId: routeQueryValue(route.query.ledgerId), materialId: undefined, projectId: undefined, bizType: routeQueryValue(route.query.bizType), bizId: routeQueryValue(route.query.bizId), createTime: undefined })
const runLatestListRequest = createLatestRequest()
const normalizeQueryField = (field: 'ledgerId' | 'materialId' | 'projectId' | 'bizId') => { const raw = queryParams[field]; if (!raw?.trim()) { queryParams[field] = undefined; queryErrors[field] = ''; return true }; const normalized = normalizePositiveLong(raw); queryErrors[field] = normalized ? '' : '请输入有效的正整数 ID'; if (normalized) queryParams[field] = normalized; return !!normalized }
const getList = async () => {
  if (!normalizeQueryField('ledgerId') || !normalizeQueryField('materialId') || !normalizeQueryField('projectId') || !normalizeQueryField('bizId')) return
  const params: ProjectStockLedgerPageReqVO = { ...queryParams, ...(props.warehouseId ? { warehouseId: props.warehouseId } : {}) }
  await runLatestListRequest({ request: async (requestParams: ProjectStockLedgerPageReqVO) => { const data = await ProjectStockLedgerApi.getStockLedgerPage(requestParams); return { ...data, list: data.list.map(toStockLedgerRow) } }, args: [params], onStart: () => { loading.value = true; errorMessage.value = '' }, onSuccess: (data: PageResult<StockLedgerRow[]>) => { list.value = data.list; total.value = data.total }, onError: (cause) => { console.error('库存流水读取失败', cause); errorMessage.value = getBusinessErrorMessage(cause, '库存流水读取') }, onFinish: () => { loading.value = false } })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const clearRecordFilters = () => { queryParams.bizId = undefined; queryParams.ledgerId = undefined }
const selectBusinessType = (value: string) => { queryParams.bizType = value; queryParams.ledgerId = undefined }
const resetQuery = () => { queryFormRef.value?.resetFields(); Object.assign(queryErrors, { ledgerId: '', materialId: '', projectId: '', bizId: '' }); handleQuery() }
const detailDrawerVisible = ref(false)
const detail = ref<StockLedgerRow>()
const totalQty = (row: ProjectStockLedgerVO, field: 'beforeQty' | 'afterQty' | 'beforeAvailableQty' | 'afterAvailableQty') => {
  const totals = { beforeQty: row.totalBeforeQty, afterQty: row.totalAfterQty, beforeAvailableQty: row.totalBeforeAvailableQty, afterAvailableQty: row.totalAfterAvailableQty }
  return formatDecimal(totals[field] ?? (row.quantityScope === 'material' ? row[field] : undefined))
}
const scopeLabel = (row: ProjectStockLedgerVO) => row.quantityScope === 'material' ? '物料总库存' : row.quantityScope === 'warehouse' ? '原记录仓库库存' : '未记录'
const scopeSnapshot = computed(() => {
  const raw = detail.value?.scopeChanges
  if (!raw) return { rows: [] as Record<string, unknown>[], error: '' }
  try {
    const rows: unknown = JSON.parse(raw)
    if (!Array.isArray(rows) || rows.some((row) => !row || typeof row !== 'object' || Array.isArray(row))) throw new Error('分仓快照格式无效')
    return { rows: rows as Record<string, unknown>[], error: '' }
  } catch {
    return { rows: [] as Record<string, unknown>[], error: '分仓快照格式异常，请核对原始记录。' }
  }
})
const sourceLoading = ref(false)
const sourceError = ref('')
const sourceTargetId = ref<string>()
let sourceRequestId = 0
const resetSourceLookup = () => { sourceRequestId += 1; sourceLoading.value = false; sourceError.value = ''; sourceTargetId.value = undefined }
const openDetail = (row: StockLedgerRow) => { resetSourceLookup(); detail.value = row; detailDrawerVisible.value = true }
const clearDetail = () => { resetSourceLookup(); detail.value = undefined; detailDrawerVisible.value = false }
const openSourceLedger = async (sourceId?: string) => {
  const requestId = ++sourceRequestId
  sourceTargetId.value = sourceId
  sourceLoading.value = true
  sourceError.value = ''
  detail.value = undefined
  detailDrawerVisible.value = true
  try {
    const ledgerId = normalizePositiveLong(sourceId)
    if (!ledgerId) { sourceError.value = '原始流水关联无效，无法查看。'; return }
    // 精确查询来源，不带入或改写当前列表筛选，避免原始流水被当前条件排除。
    const data = await ProjectStockLedgerApi.getStockLedgerPage({ pageNo: 1, pageSize: 1, ledgerId, ...(props.warehouseId ? { warehouseId: props.warehouseId } : {}) })
    if (requestId !== sourceRequestId || !detailDrawerVisible.value) return
    const source = data.list.find((row) => normalizePositiveLong(row.id) === ledgerId)
    if (!source) { sourceError.value = '未找到原始流水，记录可能不存在或当前不可见。可重试查看。'; return }
    detail.value = toStockLedgerRow(source)
  } catch {
    if (requestId === sourceRequestId && detailDrawerVisible.value) sourceError.value = '原始流水加载失败，请重试。'
  } finally {
    if (requestId === sourceRequestId) sourceLoading.value = false
  }
}
const retrySourceLedger = () => sourceTargetId.value ? openSourceLedger(sourceTargetId.value) : undefined

onMounted(getList)
onBeforeUnmount(resetSourceLookup)
</script>
