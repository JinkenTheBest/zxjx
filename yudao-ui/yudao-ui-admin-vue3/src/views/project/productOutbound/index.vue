<template>
  <div class="outbound-page" :aria-labelledby="props.embedded ? undefined : 'outbound-page-title'" :aria-label="props.embedded ? '成品出库' : undefined">
    <header v-if="!props.embedded" class="outbound-hero">
      <div class="outbound-hero__copy"><p>FULFILLMENT · 成品交付</p><div class="outbound-hero__title"><span aria-hidden="true"><Icon icon="ep:van" :size="25" /></span><div><h1 id="outbound-page-title">成品出库</h1><small>管理出库草稿、库存确认、冲销留痕与交付单据。</small></div></div></div>
      <div class="outbound-hero__actions"><div class="outbound-hero__context"><span>库存规则</span><strong>确认后扣减库存</strong><small>冲销生成反向流水</small></div><el-button v-hasPermi="['project:product-outbound:create']" :disabled="!currentWarehouseId" type="primary" @click="openForm('create')"><Icon class="mr-5px" icon="ep:plus" />新增出库草稿</el-button></div>
      <div class="outbound-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="outbound-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outbound-section-heading"><div><span>FILTERS</span><h2>筛选出库记录</h2></div><p>按出库单、项目、客户或业务状态快速定位</p></div>
      <el-form ref="queryFormRef" class="outbound-filter-form -mb-15px" :inline="true" :model="queryParams" label-width="80px" @submit.prevent>
        <el-form-item label="出库单号" prop="outboundNo"><el-input v-model="queryParams.outboundNo" class="!w-220px" clearable placeholder="请输入出库单号" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item :error="projectIdError" label="项目" prop="projectId"><ProjectSelect v-model="queryParams.projectId" class="!w-240px" /></el-form-item>
        <el-form-item label="客户名称" prop="customerName"><el-input v-model="queryParams.customerName" class="!w-200px" clearable placeholder="请输入客户名称" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="queryParams.status" class="!w-150px" clearable placeholder="全部状态"><el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select></el-form-item>
        <el-form-item class="outbound-filter-form__actions"><el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="outbound-data-card" :body-style="{ padding: '0' }">
      <div class="outbound-data-card__header">
        <div><span>OUTBOUND REGISTER</span><h2>成品出库列表</h2><p>草稿可编辑、删除与确认；已确认记录仅允许业务冲销。</p><p v-if="props.embedded">领料审批产生的自动出库记录，请在本仓「领料出库」页签查看。</p></div>
        <div class="outbound-data-card__tools">
          <div class="outbound-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
          <el-button v-if="props.embedded" v-hasPermi="['project:product-outbound:create']" :disabled="!currentWarehouseId" type="primary" @click="openForm('create')"><Icon class="mr-5px" icon="ep:plus" />新增出库草稿</el-button>
        </div>
      </div>
      <section v-if="errorMessage" class="outbound-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>出库记录暂时无法加载</strong><p>{{ errorMessage }}</p></div><el-button plain type="primary" @click="getList">重新加载</el-button></section>
      <section v-if="actionErrorMessage" class="outbound-state outbound-state--action" role="alert"><span><Icon icon="ep:circle-close" :size="26" /></span><div><strong>出库操作未完成</strong><p>{{ actionErrorMessage }}</p></div><el-button v-if="lastAction" plain type="primary" @click="retryAction">重试操作</el-button></section>
      <div v-if="!errorMessage || list.length" class="outbound-table-shell">
        <el-table v-loading="loading" :data="list">
          <el-table-column label="出库单号" min-width="175" prop="outboundNo" show-overflow-tooltip />
          <el-table-column align="center" label="项目名称" min-width="145" prop="projectName"><template #default="{ row }">{{ row.projectName || (row.projectId ? '名称不可用' : '—') }}</template></el-table-column>
          <el-table-column label="客户名称" min-width="150" prop="customerName" show-overflow-tooltip><template #default="{ row }">{{ row.customerName || '-' }}</template></el-table-column>
          <el-table-column align="center" label="出库日期" prop="outboundDate" width="120" :formatter="(row) => displayDate(row.outboundDate)" />
          <el-table-column label="仓库" min-width="145" show-overflow-tooltip><template #default="{ row }">{{ row.warehouseName || '仓库名称不可用' }}</template></el-table-column>
          <el-table-column align="right" label="出库数量" width="110"><template #default="{ row }">{{ formatOutboundQuantity(row.totalQty) }}</template></el-table-column>
          <el-table-column align="center" label="状态" width="108"><template #default="{ row }"><el-tag effect="light" :type="getStatusMeta(row.status).type">{{ getStatusMeta(row.status).label }}</el-tag></template></el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="286"><template #default="{ row }"><el-button link type="primary" @click="openDetail(row.id)">详情</el-button><template v-if="row.status === 'draft'"><el-button v-hasPermi="['project:product-outbound:update']" :disabled="actionLoadingId !== undefined" link type="primary" @click="openForm('update', row.id)">编辑</el-button><el-button v-hasPermi="['project:product-outbound:update']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === row.id" link type="success" @click="executeAction(row, 'confirm')">确认出库</el-button><el-button v-hasPermi="['project:product-outbound:delete']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === row.id" link type="danger" @click="executeAction(row, 'delete')">删除</el-button></template><el-button v-if="row.status === 'confirmed'" v-hasPermi="['project:product-outbound:update']" :disabled="actionLoadingId !== undefined" link type="warning" @click="openReverse(row)">冲销</el-button></template></el-table-column>
          <template #empty><div class="outbound-empty"><span><Icon icon="ep:van" :size="30" /></span><strong>当前没有匹配的成品出库记录</strong><p>{{ props.embedded ? '领料审批出库请在本仓「领料出库」页签查看。' : '可调整筛选条件，或在具备权限时新建草稿。' }}</p></div></template>
        </el-table>
      </div>
      <div class="outbound-pagination"><span>共 {{ total }} 条出库记录</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-dialog v-model="detailVisible" class="outbound-detail-dialog" title="成品出库详情" destroy-on-close width="min(1320px, calc(100vw - 32px))" align-center append-to-body @closed="clearDetail">
      <template #header><div class="outbound-detail-dialog__header"><span>成品出库详情</span><strong>{{ detail?.outboundNo || '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading" class="outbound-detail">
        <section v-if="detailErrorMessage" class="outbound-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>出库详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试详情</el-button></section>
        <template v-if="detail">
          <header class="outbound-document-heading">
            <div><span class="outbound-document-label">仓库 · 成品发货</span><h2>成品出库单</h2><p>{{ detail.outboundNo }}</p></div>
            <div class="outbound-document-stamp" :data-status="detail.status"><span>{{ getStatusMeta(detail.status).label }}</span><small>{{ displayDate(detail.outboundDate) }}</small></div>
          </header>
          <dl class="outbound-document-meta">
            <div><dt>项目名称</dt><dd>{{ detail.projectName || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
            <div><dt>客户名称</dt><dd>{{ detail.customerName || '—' }}</dd></div>
            <div><dt>车辆号</dt><dd>{{ detail.vehicleNo || '—' }}</dd></div>
            <div><dt>出库日期</dt><dd>{{ displayDate(detail.outboundDate) }}</dd></div>
            <div><dt>创建时间</dt><dd>{{ displayDateTime(detail.createTime) }}</dd></div>
            <div><dt>出库仓库</dt><dd>{{ detail.items[0]?.warehouseName || '仓库名称不可用' }}</dd></div>
          </dl>
          <section class="outbound-detail__section">
            <header class="outbound-items-heading"><div><span class="outbound-document-label">产品与数量</span><h3>出库明细</h3></div><span class="outbound-document-count">{{ detail.items.length }} 项</span></header>
            <el-table :data="detail.items" stripe size="default">
              <el-table-column label="序号" type="index" width="70" />
              <el-table-column label="产品" min-width="160" prop="productName" />
              <el-table-column label="出库仓库" min-width="140"><template #default="{ row }">{{ row.warehouseName || '仓库名称不可用' }}</template></el-table-column>
              <el-table-column label="规格" min-width="130" prop="specModel" />
              <el-table-column align="center" label="物料名称" min-width="130" prop="materialName"><template #default="{ row }">{{ row.materialName || (row.materialId ? '名称不可用' : '—') }}</template></el-table-column>
              <el-table-column align="right" label="数量" width="110" prop="qty" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
              <el-table-column align="center" label="单位" width="80" prop="unit" />
              <el-table-column align="right" label="出库单价（元）" min-width="180">
                <template #default="{ row }"><TaxDetailAmounts :gross="row.unitPrice" :net="row.netUnitPrice" :tax-rate="row.taxRate" show-tax-rate /></template>
              </el-table-column>
              <el-table-column align="right" label="出库金额（元）" min-width="180">
                <template #default="{ row }"><TaxDetailAmounts :gross="row.amount" :net="row.netAmount" /></template>
              </el-table-column>
              <el-table-column label="备注" min-width="150" prop="remark" />
            </el-table>
          </section>
          <section class="outbound-document-confirm"><span class="outbound-confirm-dot" :class="{ 'is-confirmed': detail.confirmTime || detail.confirmUserId }"></span><div><strong>{{ detail.confirmTime || detail.confirmUserId ? '已确认出库' : detail.status === 'draft' ? '等待出库确认' : '确认记录不完整' }}</strong><p>{{ detail.confirmUserName?.trim() || (detail.confirmUserId ? '名称不可用' : '确认后记录操作人和时间') }}<template v-if="detail.confirmTime"> · {{ displayDateTime(detail.confirmTime) }}</template></p></div></section>
          <section v-if="getCustomFieldEntries(detail.customData).length" class="outbound-detail__section"><header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header><dl class="outbound-custom-grid"><div v-for="([name, value], index) in getCustomFieldEntries(detail.customData)" :key="`${name}-${index}`"><dt>{{ name }}</dt><dd>{{ formatCustomFieldValue(value) }}</dd></div></dl></section>
          <section class="outbound-detail__section"><header><Icon icon="ep:chat-line-square" /><h3>备注</h3></header><p class="outbound-detail__copy">{{ detail.remark || '暂无备注' }}</p></section>
          <div class="outbound-document-support">
            <ProjectTechnicalFiles :project-id="detail.projectId" :refresh-key="detail" />
            <ProjectAttachmentPanel :biz-id="detail.id" :object-code="DOCUMENT_OBJECT_CODE" />
            <ProjectOperationLogPanel :biz-id="detail.id" :object-code="DOCUMENT_OBJECT_CODE" :project-id="detail.projectId" />
          </div>
        </template>
      </div>
    <template #footer><div class="outbound-document-actions"><span>打印当前单据，保留实际业务状态</span><div><StockDocumentPrintButton v-if="detail" title="成品出库单" :document-no="detail.outboundNo" :status="getStatusMeta(detail.status).label" :disabled="detailLoading || Boolean(detailErrorMessage)" :items="printItems" :remark="detail.remark" :confirmed-by="detail.confirmUserName" :confirmed-at="displayDateTime(detail.confirmTime)" :fields="[{ label: '项目', value: detail.projectName }, { label: '客户', value: detail.customerName }, { label: '出库日期', value: displayDate(detail.outboundDate) }, { label: '车辆号', value: detail.vehicleNo }, { label: '创建时间', value: displayDateTime(detail.createTime) }]" /><el-button @click="detailVisible = false">关闭</el-button></div></div></template>
    </el-dialog>

    <ProductOutboundForm :key="currentWarehouseId || 'unselected'" ref="formRef" @success="getList" />

    <Dialog v-model="reverseDialogVisible" title="冲销出库" width="min(560px, calc(100vw - 32px))">
      <el-alert :closable="false" show-icon title="冲销会生成反向库存流水，不会删除原出库及原库存流水。" type="warning" />
      <el-alert v-if="actionErrorMessage" class="mt-12px" :closable="false" show-icon :title="actionErrorMessage" type="error" />
      <el-form class="mt-18px" label-position="top"><el-form-item label="出库单号"><el-input :model-value="reverseTarget?.outboundNo" disabled /></el-form-item><el-form-item :error="reverseReasonError" label="冲销原因" required><el-input v-model="reverseReason" :maxlength="500" :rows="4" show-word-limit type="textarea" /></el-form-item></el-form>
      <template #footer><el-button :disabled="actionLoadingId !== undefined" @click="reverseDialogVisible = false">取消</el-button><el-button :loading="actionLoadingId === reverseTarget?.id" type="danger" @click="submitReverse">确认冲销</el-button></template>
    </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.outbound-table-shell { overflow-x: auto; }
.outbound-table-shell :deep(.el-table) { min-width: 1080px; }
.outbound-page :deep(.el-button:focus-visible), .outbound-page :deep(.el-input__wrapper:focus-within), .outbound-page :deep(.el-select__wrapper:focus-within) { outline: 2px solid var(--ui-blue-500); outline-offset: 2px; }
.outbound-page, .outbound-state, .outbound-detail { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.outbound-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }.outbound-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.outbound-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }.outbound-hero__copy > p, .outbound-section-heading span, .outbound-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }.outbound-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }.outbound-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }.outbound-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }.outbound-hero small { display: block; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }.outbound-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }.outbound-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }.outbound-hero__context span, .outbound-hero__context small { color: var(--ui-text-secondary); font-size: 11px; }.outbound-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }.outbound-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }.outbound-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }.outbound-hero__trail i:nth-child(1) { left: 0; }.outbound-hero__trail i:nth-child(2) { left: 48%; }.outbound-hero__trail i:nth-child(3) { right: 0; }
.outbound-filter-card, .outbound-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.outbound-data-card { margin-top: 16px; overflow: hidden; }.outbound-section-heading, .outbound-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }.outbound-section-heading { margin-bottom: 18px; }.outbound-section-heading h2, .outbound-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 18px; }.outbound-section-heading p, .outbound-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }.outbound-filter-form__actions { margin-left: auto; }.outbound-data-card__header { padding: 20px 22px 17px; border-bottom: 1px solid var(--ui-border); }.outbound-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 20px; border-left: 1px solid var(--ui-border); color: var(--ui-text-secondary); }.outbound-result-count strong { color: var(--ui-blue-700); font-size: 28px; }.outbound-result-count span, .outbound-result-count small { font-size: 11px; }.outbound-table-shell { overflow-x: auto; }.outbound-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 13px; margin: 16px 22px; padding: 14px 16px; border: 1px solid var(--ui-danger-border); border-radius: var(--ui-radius-md); color: var(--ui-danger); background: var(--ui-danger-bg); }.outbound-state--action { border-color: var(--ui-warning-border); color: var(--ui-warning); background: var(--ui-warning-bg); }.outbound-state > span { display: inline-flex; }.outbound-state strong, .outbound-state p { margin: 0; }.outbound-state p { margin-top: 3px; color: var(--ui-text-secondary); font-size: 12px; }.outbound-empty { display: grid; justify-items: center; gap: 7px; padding: 36px; color: var(--ui-text-secondary); }.outbound-empty span { display: inline-flex; color: var(--ui-blue-500); }.outbound-empty strong { color: var(--ui-navy-800); }.outbound-empty p { margin: 0; font-size: 12px; }.outbound-pagination { display: flex; min-height: 66px; align-items: center; justify-content: space-between; gap: 16px; padding: 8px 22px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.outbound-detail-dialog__header { display: flex; align-items: baseline; gap: 10px; }.outbound-detail-dialog__header span { color: var(--ui-text-secondary); font-size: 12px; }.outbound-detail-dialog__header strong { color: var(--ui-navy-900); font-size: 15px; font-weight: 500; }
.outbound-detail { min-width: 0; max-height: 66vh; overflow-y: auto; padding: 0 16px 28px; overflow-x: hidden; }
.outbound-document-heading { display: flex; justify-content: space-between; align-items: center; gap: 24px; padding: 24px 0 22px; border-top: 3px solid #286b58; border-bottom: 1px solid var(--ui-border); }
.outbound-document-label { display: block; color: #8d6c32; font-size: 11px; letter-spacing: .08em; }.outbound-document-heading h2 { margin: 7px 0 8px; color: var(--ui-navy-950); font-size: 27px; font-weight: 650; letter-spacing: .04em; }.outbound-document-heading p { margin: 0; color: var(--ui-text-secondary); font-size: 13px; overflow-wrap: anywhere; }
.outbound-document-stamp { display: grid; flex: none; gap: 8px; text-align: right; }.outbound-document-stamp span { align-self: end; padding: 6px 14px; border: 1px solid #b6d3c4; border-radius: 5px; color: #256452; background: #edf5f0; font-size: 14px; }.outbound-document-stamp[data-status="draft"] span { color: #9a6a19; border-color: #ead8b4; background: #fbf5e8; }.outbound-document-stamp[data-status="reversed"] span { color: #a24c4c; border-color: #e5c7c7; background: #fbefef; }.outbound-document-stamp small { color: var(--ui-text-secondary); font-size: 12px; }
.outbound-document-meta { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 22px 32px; margin: 24px 0 28px; }.outbound-document-meta div { min-width: 0; }.outbound-document-meta dt { margin-bottom: 7px; color: var(--ui-text-secondary); font-size: 12px; }.outbound-document-meta dd { margin: 0; color: var(--ui-navy-900); font-size: 14px; overflow-wrap: anywhere; }
.outbound-detail__section { margin-top: 24px; padding-top: 20px; border-top: 1px solid var(--ui-border); }.outbound-detail__section > header { display: flex; align-items: center; justify-content: flex-start; gap: 8px; margin-bottom: 16px; color: var(--ui-text-secondary); }.outbound-detail__section > .outbound-items-heading { justify-content: space-between; }.outbound-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 16px; }.outbound-detail__section .outbound-items-heading h3 { margin-top: 5px; }.outbound-document-count { color: var(--ui-text-secondary); font-size: 12px; }
.outbound-document-confirm { display: flex; align-items: flex-start; gap: 12px; padding: 18px 0; margin-top: 18px; border-bottom: 1px solid var(--ui-border); }.outbound-confirm-dot { width: 9px; height: 9px; margin-top: 5px; flex: none; border-radius: 50%; background: #c09c53; }.outbound-confirm-dot.is-confirmed { background: #34856c; }.outbound-document-confirm strong { color: var(--ui-navy-900); font-size: 13px; font-weight: 600; }.outbound-document-confirm p { margin: 6px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outbound-custom-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px 32px; }.outbound-custom-grid dt { color: var(--ui-text-secondary); font-size: 12px; }.outbound-custom-grid dd { margin: 6px 0 0; overflow-wrap: anywhere; color: var(--ui-navy-900); }.outbound-detail__copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.8; white-space: pre-wrap; }.outbound-document-support { display: flex; flex-direction: column; gap: 24px; margin-top: 28px; }
.outbound-document-support :deep(.project-technical-files) { margin-top: 0; }
.outbound-document-support :deep(.project-attachment-panel .el-empty) { padding: 18px 0; }
.outbound-document-support :deep(.project-attachment-panel .el-empty__image) { width: 44px !important; }
.outbound-document-support :deep(.project-attachment-panel .el-empty__description) { margin-top: 8px; }
.outbound-document-actions { display: flex; align-items: center; justify-content: space-between; gap: 12px; }.outbound-document-actions > span { color: var(--ui-text-secondary); font-size: 12px; }.outbound-document-actions > div { display: flex; gap: 10px; }
@media (max-width: 767px) { .outbound-document-meta { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; }.outbound-document-heading h2 { font-size: 23px; }.outbound-document-actions > span { display: none; }.outbound-document-actions { justify-content: flex-end; }.outbound-detail { padding-right: 4px; padding-left: 4px; } }

.outbound-data-card__tools { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 18px; }
@media (max-width: 960px) { .outbound-hero, .outbound-section-heading, .outbound-data-card__header, .outbound-pagination { align-items: flex-start; flex-direction: column; }.outbound-hero__actions { width: 100%; justify-content: space-between; }.outbound-hero__context { padding-right: 0; border-right: 0; text-align: left; }.outbound-result-count { padding-left: 0; border-left: 0; } }
@media (max-width: 767px) { .outbound-hero__actions, .outbound-state { align-items: stretch; flex-direction: column; }.outbound-state { display: flex; }.outbound-detail__summary, .outbound-detail-grid, .outbound-custom-grid { grid-template-columns: 1fr; }.outbound-detail-grid > div, .outbound-custom-grid > div { grid-template-columns: 1fr; } }
@media (max-width: 960px) { .outbound-data-card__tools { width: 100%; justify-content: space-between; gap: 12px; } }
@media (prefers-reduced-motion: reduce) { .outbound-page *, .outbound-page *::before, .outbound-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import ProjectTechnicalFiles from '@/views/project/shared/ProjectTechnicalFiles.vue'
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance } from 'element-plus'
import { ProjectProductOutboundApi, normalizePositiveLong, type ProjectProductOutboundPageReqVO, type ProjectProductOutboundVO } from '@/api/project/productOutbound'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProductOutboundForm from './ProductOutboundForm.vue'
import StockDocumentPrintButton from '@/views/project/shared/StockDocumentPrintButton.vue'
import TaxDetailAmounts from '@/views/project/shared/TaxDetailAmounts.vue'

defineOptions({ name: 'ProjectProductOutbound' })
const props = defineProps<{ warehouseId?: string; embedded?: boolean }>()
const currentWarehouseId = computed(() => normalizePositiveLong(props.warehouseId))
let warehouseContextGeneration = 0
const missingWarehouseMessage = '请先进入具体仓库，再查看或办理成品出库'

type RowActionKind = 'confirm' | 'delete' | 'reverse'

const DOCUMENT_OBJECT_CODE = 'project_product_outbound'
const getCustomFieldEntries = (value?: Record<string, unknown>) => Object.entries(value || {})
const formatCustomFieldValue = (value: unknown): string => { if (value == null || value === '') return '-'; if (typeof value === 'boolean') return value ? '是' : '否'; if (Array.isArray(value)) { const items = value.map(formatCustomFieldValue).filter((item) => item !== '-'); return items.length ? items.join('、') : '-' }; if (typeof value === 'object') { const entries = Object.entries(value as Record<string, unknown>); return entries.length ? entries.map(([key, item]) => `${key}：${formatCustomFieldValue(item)}`).join('；') : '-' }; return String(value) }
const statusOptions = [{ label: '草稿', value: 'draft', type: 'warning' }, { label: '已确认', value: 'confirmed', type: 'success' }, { label: '已冲销', value: 'reversed', type: 'info' }, { label: '已送达', value: 'delivered', type: 'primary' }, { label: '已签收', value: 'signed', type: 'success' }] as const
const getStatusMeta = (status: string) => statusOptions.find((item) => item.value === status) || { label: status ? '未知状态' : '—', value: status, type: 'info' as const }
const displayDate = (value: unknown) => value == null || value === '' ? '—' : formatDisplayDate(value, '日期异常')
const displayDateTime = (value: unknown) => value == null || value === '' ? '—' : formatDisplayDateTime(value, '日期异常')
const formatOutboundQuantity = (value: unknown) => formatDecimalDisplay(value)

const message = useMessage()
const loading = ref(false)
const errorMessage = ref('')
const list = ref<ProjectProductOutboundVO[]>([])
const total = ref(0)
const projectIdError = ref('')
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectProductOutboundPageReqVO>({ pageNo: 1, pageSize: 10, outboundNo: undefined, projectId: undefined, customerName: undefined, status: undefined })
const runLatestListRequest = createLatestRequest()
const getList = async () => {
  const warehouseId = currentWarehouseId.value
  const generation = warehouseContextGeneration
  if (!warehouseId) { list.value = []; total.value = 0; loading.value = false; errorMessage.value = missingWarehouseMessage; return }
  const isCurrent = () => generation === warehouseContextGeneration && warehouseId === currentWarehouseId.value
  const rawProjectId = queryParams.projectId
  if (rawProjectId?.trim()) { const normalized = normalizePositiveLong(rawProjectId); if (!normalized) { projectIdError.value = '请输入有效的正整数 ID'; return }; queryParams.projectId = normalized } else queryParams.projectId = undefined
  projectIdError.value = ''
  await runLatestListRequest({ request: ProjectProductOutboundApi.getOutboundPage, args: [{ ...queryParams, warehouseId }], onStart: () => { loading.value = true; errorMessage.value = '' }, onSuccess: (data: PageResult<ProjectProductOutboundVO[]>) => { if (!isCurrent()) return; list.value = data.list; total.value = data.total }, onError: () => { if (isCurrent()) errorMessage.value = '出库列表未更新，已保留当前页面数据。请重新加载。' }, onFinish: () => { if (isCurrent()) loading.value = false } })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); projectIdError.value = ''; handleQuery() }

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectProductOutboundVO>()
const printItems = computed(() => detail.value?.items.map(item => ({
  ...item,
  qty: formatQuantityDisplay(item.qty, '—')
})) ?? [])
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string, clearExisting = false) => {
  const warehouseId = currentWarehouseId.value, generation = warehouseContextGeneration
  if (!warehouseId) { detailErrorMessage.value = missingWarehouseMessage; return }
  const isCurrent = () => generation === warehouseContextGeneration && warehouseId === currentWarehouseId.value
  return runLatestDetailRequest({ request: ProjectProductOutboundApi.getOutbound, args: [id], onStart: () => { detailLoading.value = true; detailErrorMessage.value = ''; if (clearExisting) detail.value = undefined }, onSuccess: (data: ProjectProductOutboundVO) => { if (isCurrent()) detail.value = data }, onError: () => { if (isCurrent()) detailErrorMessage.value = '出库详情未加载，业务数据没有变化。' }, onFinish: () => { if (isCurrent()) detailLoading.value = false } })
}
const openDetail = async (id: string) => { const isNewDetail = detailId.value !== id || !detailVisible.value; detailId.value = id; detailVisible.value = true; await loadDetail(id, isNewDetail) }
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const clearDetail = () => { detailId.value = undefined; detail.value = undefined; detailErrorMessage.value = ''; detailLoading.value = false }

const formRef = ref<InstanceType<typeof ProductOutboundForm>>()
const openForm = (mode: 'create' | 'update', id?: string) => {
  const warehouseId = currentWarehouseId.value
  if (!warehouseId) { errorMessage.value = missingWarehouseMessage; return }
  if (!formRef.value) { actionErrorMessage.value = '出库表单未就绪，请稍后重试'; return }
  void formRef.value.open({ mode, id, warehouseId })
}

const actionLoadingId = ref<string>()
const actionErrorMessage = ref('')
const lastAction = ref<{ row: ProjectProductOutboundVO; kind: RowActionKind; reason?: string }>()
const executeAction = async (row: ProjectProductOutboundVO, kind: RowActionKind, reason?: string) => {
  const warehouseId = currentWarehouseId.value, generation = warehouseContextGeneration
  if (!warehouseId) { actionErrorMessage.value = missingWarehouseMessage; return }
  const isCurrent = () => generation === warehouseContextGeneration && warehouseId === currentWarehouseId.value
  if (actionLoadingId.value) return
  actionLoadingId.value = row.id; actionErrorMessage.value = ''; lastAction.value = { row, kind, reason }
  try {
    const id = normalizePositiveLong(row.id)
    if (!id) throw new Error('出库单 ID 无效')
    const current = await ProjectProductOutboundApi.getOutbound(id)
    if (!isCurrent()) return
    const expectedStatus = kind === 'reverse' ? 'confirmed' : 'draft'
    if (current.status !== expectedStatus) throw new Error(kind === 'reverse' ? '出库状态已变化，仅已确认记录可以冲销' : '出库状态已变化，仅草稿可以确认或删除')
    if (kind === 'reverse' && !reason?.trim()) throw new Error('冲销原因不能为空')
    const content = kind === 'confirm' ? `确认出库 ${current.outboundNo} 吗？确认后将扣减库存并生成不可变库存流水。` : kind === 'delete' ? `确认删除出库草稿 ${current.outboundNo} 吗？删除后不可恢复。` : `确认冲销出库 ${current.outboundNo} 吗？冲销将生成反向库存流水。`
    const confirmed = await confirmProjectAction((messageContent) => message.confirm(messageContent), content)
    if (!isCurrent()) return
    if (!confirmed) { lastAction.value = undefined; return }
    const result = kind === 'confirm' ? await ProjectProductOutboundApi.confirmOutbound(id) : kind === 'delete' ? await ProjectProductOutboundApi.deleteOutbound(id) : await ProjectProductOutboundApi.reverseOutbound(id, reason!.trim())
    if (!isCurrent()) return
    if (result !== true) throw new Error(`${kind === 'confirm' ? '确认出库' : kind === 'delete' ? '删除草稿' : '冲销出库'}未成功`)
    message.success(kind === 'confirm' ? '出库已确认' : kind === 'delete' ? '出库草稿已删除' : '出库已冲销')
    lastAction.value = undefined; await getList(); if (detailVisible.value && detailId.value === id) await loadDetail(id)
  }
  catch (error) { if (isCurrent()) actionErrorMessage.value = error instanceof Error ? error.message : '出库操作失败，页面数据已保留。' }
  finally { if (isCurrent()) actionLoadingId.value = undefined }
}
const retryAction = () => { if (lastAction.value) void executeAction(lastAction.value.row, lastAction.value.kind, lastAction.value.reason) }
const reverseDialogVisible = ref(false)
const reverseTarget = ref<ProjectProductOutboundVO>()
const reverseReason = ref('')
const reverseReasonError = ref('')
const openReverse = (row: ProjectProductOutboundVO) => { reverseTarget.value = row; reverseReason.value = ''; reverseReasonError.value = ''; actionErrorMessage.value = ''; reverseDialogVisible.value = true }
const submitReverse = async () => { const generation = warehouseContextGeneration; const reason = reverseReason.value.trim(); reverseReasonError.value = reason ? '' : '请输入冲销原因'; if (!reason || !reverseTarget.value) return; await executeAction(reverseTarget.value, 'reverse', reason); if (generation === warehouseContextGeneration && !actionErrorMessage.value) reverseDialogVisible.value = false }

watch(() => props.warehouseId, () => {
  warehouseContextGeneration++
  list.value = []; total.value = 0; loading.value = false; errorMessage.value = ''; projectIdError.value = ''
  queryParams.pageNo = 1
  detailVisible.value = false; clearDetail()
  actionErrorMessage.value = ''; actionLoadingId.value = undefined; lastAction.value = undefined
  reverseDialogVisible.value = false; reverseTarget.value = undefined; reverseReason.value = ''; reverseReasonError.value = ''
  void getList()
}, { flush: 'sync' })

onMounted(getList)
</script>
