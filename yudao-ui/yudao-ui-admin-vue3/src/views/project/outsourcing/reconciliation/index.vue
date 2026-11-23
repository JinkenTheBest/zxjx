<template>
  <div class="outsourcing-page reconciliation-page">
    <header class="outsourcing-hero">
      <div class="outsourcing-hero__copy">
        <p>RECONCILIATION · 外协结算闭环</p>
        <div class="outsourcing-hero__title">
          <span aria-hidden="true"><Icon icon="ep:document-checked" :size="25" /></span>
          <div>
            <h1>外协对账</h1>
            <small>按整单最终含税应付金额结算，确认后冻结收货及返回明细。</small>
          </div>
        </div>
      </div>
      <div class="outsourcing-hero__actions">
        <div class="outsourcing-hero__context">
          <span>业务上下文</span><strong>维修服务费结算</strong><small>应付口径可审计、可追溯</small>
        </div>
        <el-button
          type="primary"
          v-hasPermi="['project:outsourcing-reconciliation:create']"
          @click="openCreate"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增对账草稿
        </el-button>
      </div>
      <div class="outsourcing-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="outsourcing-flow" aria-label="外协业务流程">
      <span><b>01</b>供应商</span><span><b>02</b>外协订单</span><span><b>03</b>外协发料</span>
      <span><b>04</b>外协收货</span><span class="is-active"><b>05</b>对账结算</span>
    </nav>

    <ContentWrap class="outsourcing-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outsourcing-section-heading">
        <div><span>FILTERS</span><h2>筛选外协对账单</h2></div>
      </div>
      <el-form
        ref="queryFormRef"
        class="outsourcing-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="80px"
      >
        <el-form-item label="对账单号" prop="reconciliationNo">
          <el-input
            v-model="queryParams.reconciliationNo"
            class="!w-200px"
            clearable
            placeholder="请输入对账单号"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="订单 ID" prop="orderId">
          <el-input
            v-model="queryParams.orderId"
            class="!w-150px"
            inputmode="numeric"
            maxlength="19"
            placeholder="请输入订单 ID"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <ProjectSelect
            v-model="queryParams.projectId"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-140px" clearable placeholder="全部状态">
            <el-option
              v-for="option in statusOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item class="outsourcing-filter-form__actions">
          <el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="outsourcing-data-card" :body-style="{ padding: '0' }">
      <div class="outsourcing-data-card__header">
        <div><span>RECONCILIATION REGISTER</span><h2>对账单列表</h2></div>
        <div class="outsourcing-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>单</small></div>
      </div>
      <section v-if="errorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>外协对账单暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <el-alert
        v-if="actionErrorMessage"
        class="mx-22px mt-18px"
        :closable="false"
        :title="actionErrorMessage"
        show-icon
        type="error"
      />
      <div v-if="!errorMessage || list.length" class="outsourcing-table-shell">
      <el-table v-loading="loading" class="outsourcing-table" :data="list">
        <el-table-column label="对账单号" min-width="180" prop="reconciliationNo" show-overflow-tooltip />
        <el-table-column align="center" label="项目名称" prop="projectName" width="100" :formatter="(row) => formatBusinessName(row.projectName, row.projectId)" />
        <el-table-column label="外协单号" prop="orderNo" min-width="170" :formatter="(row) => row.orderNo || '单号不可用'" show-overflow-tooltip />
        <el-table-column align="right" label="服务含税" prop="serviceGrossAmount" width="120" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
        <el-table-column align="right" label="供应商扣款" prop="vendorLossDeduction" width="120" />
        <el-table-column align="right" label="历史调整金额" width="120" :formatter="(row) => row.finalPayableAmount == null ? formatDecimalDisplay(row.adjustmentAmount) : '—'" />
        <el-table-column align="right" label="有效应付金额" min-width="148" show-overflow-tooltip :formatter="(row) => formatTaxMoney(effectivePayable(row), 2, true)" />
        <el-table-column align="center" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusMeta(row.status).type" effect="plain">
              {{ getStatusMeta(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column align="center" fixed="right" label="操作" width="300">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <template v-if="row.virtualFlow === true && row.status === 'DRAFT'">
              <el-button
                :disabled="actionLoading"
                link
                type="primary"
                v-hasPermi="['project:outsourcing-reconciliation:update']"
                @click="openUpdate(row)"
                >编辑</el-button
              >
              <el-button
                :disabled="actionLoading"
                link
                type="success"
                v-hasPermi="['project:outsourcing-reconciliation:confirm']"
                @click="openAction('confirm', row)"
                >确认</el-button
              >
              <el-button
                :disabled="actionLoading"
                link
                type="danger"
                v-hasPermi="['project:outsourcing-reconciliation:delete']"
                @click="openAction('delete', row)"
                >删除</el-button
              >
            </template>
            <el-button
              v-if="row.virtualFlow === true && row.status === 'CONFIRMED'"
              :disabled="actionLoading"
              link
              type="warning"
              v-hasPermi="['project:outsourcing-reconciliation:reverse']"
              @click="openAction('reverse', row)"
              >冲销</el-button
            >
          </template>
        </el-table-column>
        <template #empty>
          <div class="outsourcing-empty">
            <span><Icon icon="ep:document-checked" :size="30" /></span>
            <strong>当前没有符合条件的对账单</strong>
            <p>可调整筛选条件，或在权限允许时新增对账草稿。</p>
            <el-button
              v-hasPermi="['project:outsourcing-reconciliation:create']"
              link
              type="primary"
              @click="openCreate"
            >新增对账草稿</el-button>
          </div>
        </template>
      </el-table>
      </div>
      <div class="outsourcing-pagination">
        <span>共 {{ total }} 张对账单</span>
      <Pagination
        v-model:limit="queryParams.pageSize"
        v-model:page="queryParams.pageNo"
        :total="total"
        @pagination="getList"
        />
      </div>
    </ContentWrap>

  <Dialog
    v-model="formVisible"
    class="outsourcing-form-dialog"
    :title="formMode === 'create' ? '新增对账草稿' : '编辑对账草稿'"
    width="min(980px, calc(100vw - 32px))"
    @closed="draftRequestIds.clear()"
  >
    <div v-loading="formLoading">
      <div class="outsourcing-form-intro">
        <div>
          <span>{{ formMode === 'create' ? 'NEW RECONCILIATION' : 'RECONCILIATION UPDATE' }}</span>
          <strong>{{ formMode === 'create' ? '建立外协对账草稿' : '更新外协对账草稿' }}</strong>
        </div>
        <p>{{ formData.finalPayableAmount == null ? '此存量草稿沿用原费用与差额调整。' : '核对订单的已确认收货，录入整单最终含税应付金额。' }}</p>
      </div>
      <p v-if="formErrorMessage" class="outsourcing-form-error" role="alert">{{ formErrorMessage }}</p>
      <div v-if="formErrorMessage && formMode === 'update' && formEditId" class="mb-16px flex justify-end">
        <el-button plain type="primary" @click="retryForm">重新加载草稿</el-button>
      </div>
      <el-form ref="formRef" class="outsourcing-form" :model="formData" :rules="formRules" label-position="top">
        <section class="outsourcing-form__section">
          <header><span>01</span><div><h3>对账基础信息</h3><p>关联项目和外协订单。</p></div></header>
        <el-row :gutter="16">
          <el-col :sm="12" :xs="24">
            <el-form-item label="对账单号" prop="reconciliationNo">
              <el-input
                v-model="formData.reconciliationNo"
                :disabled="formMode === 'update'"
                maxlength="64"
              />
            </el-form-item>
          </el-col>
          <el-col :sm="12" :xs="24">
            <el-form-item label="项目" prop="projectId">
              <el-input v-if="formMode === 'update'" :model-value="formData.projectName" disabled />
              <ProjectSelect
                v-else
                :model-value="formData.projectId"
                class="!w-100%"
                @update:model-value="handleProjectChange"
              />
            </el-form-item>
          </el-col>
          <el-col :sm="12" :xs="24">
            <el-form-item label="外协订单" prop="orderId">
              <el-input v-if="formMode === 'update'" :model-value="formData.orderNo" disabled />
              <ReconciliationOrderSelect
                v-else-if="formData.projectId"
                :key="formData.projectId"
                :project-id="formData.projectId"
                :model-value="formData.orderId"
                class="!w-100%"
                @update:model-value="handleOrderChange"
              />
              <el-select v-else class="!w-100%" placeholder="请先选择项目" disabled />
            </el-form-item>
          </el-col>
          <el-col v-if="formData.finalPayableAmount !== null" :span="24">
            <TaxMoneyFields
              v-model:tax-rate="formData.finalTaxRate"
              :amount="formData.finalPayableAmount"
              :locked="formData.finalTaxRateLocked"
              :disabled="formLoading || submitLoading"
              net-label="最终税后应付金额（元）"
            >
              <el-form-item label="最终含税应付金额（元）" prop="finalPayableAmount">
                <el-input v-model="formData.finalPayableAmount" inputmode="decimal" :disabled="formLoading || submitLoading" />
              </el-form-item>
            </TaxMoneyFields>
          </el-col>
          <el-col v-if="formData.finalPayableAmount === null" :sm="12" :xs="24">
            <el-form-item label="调整金额">
              <el-input v-model="formData.adjustmentAmount" placeholder="0.00" />
            </el-form-item>
          </el-col>
          <el-col v-if="formData.finalPayableAmount === null" :sm="12" :xs="24">
            <el-form-item label="调整原因" prop="adjustmentReason">
              <el-input v-model="formData.adjustmentReason" placeholder="存在非零调整时必填" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark" :rules="remarkRules">
          <el-input v-model="formData.remark" :rows="3" type="textarea" />
        </el-form-item>
        </section>

        <section v-if="formVisible && formData.orderId" class="outsourcing-form__section">
          <ReconciliationOrderContext :key="formData.orderId" :order-id="formData.orderId" />
        </section>
        <el-alert title="发出数量须等于修好与未修好返回合计，不登记损耗。" type="info" :closable="false" />
      </el-form>
    </div>
    <template #footer>
      <div class="outsourcing-form-footer">
        <span>保存仅更新草稿，不会自动确认或生成结算台账。</span>
        <div><el-button :disabled="submitLoading" @click="formVisible = false">取消</el-button>
        <el-button :disabled="formLoading || (formMode === 'update' && !formData.id)" :loading="submitLoading" type="primary" @click="submitForm">保存草稿</el-button></div>
      </div>
    </template>
  </Dialog>

  <el-drawer v-model="detailVisible" class="outsourcing-detail-drawer" destroy-on-close size="min(920px, 100vw)">
    <template #header>
      <div class="outsourcing-drawer-title">
        <span>RECONCILIATION DETAIL</span>
        <strong>{{ detail?.reconciliationNo || '外协对账详情' }}</strong>
        <small>维修数量、服务费用与历史账务追溯</small>
      </div>
    </template>
    <div v-loading="detailLoading" class="outsourcing-detail min-h-160px">
      <section v-if="detailErrorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>对账详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
        <el-button plain type="primary" @click="retryDetail">重试</el-button>
      </section>
      <template v-else-if="detail">
        <ReconciliationPreview v-if="detailVisible && detail.virtualFlow && detail.status === 'DRAFT'" :key="detail.id" :reconciliation-id="detail.id" />
        <div class="outsourcing-detail__summary">
          <article><span>当前状态</span><strong>{{ getStatusMeta(detail.status).label }}</strong><small>对账业务状态</small></article>
          <article><span>入账应付金额</span><strong class="outsourcing-amount">{{ detail.status === 'DRAFT' ? '待确认入账' : formatTaxMoney(effectivePayable(detail), 2, true) }}</strong></article>
          <article><span>服务含税</span><strong>{{ formatDecimalDisplay(detail.serviceGrossAmount) }}</strong></article>
        </div>
        <section v-if="detail.finalPayableAmount != null" class="outsourcing-detail__section">
          <header><Icon icon="ep:money" :size="20" /><h3>最终应付价税明细</h3></header>
          <el-descriptions :column="3" border>
            <el-descriptions-item label="最终含税应付金额"><span class="outsourcing-amount">{{ formatTaxMoney(detail.finalPayableAmount) }}</span></el-descriptions-item>
            <el-descriptions-item label="本单税率">{{ detail.finalTaxRate == null || detail.finalTaxRate === '' ? '—' : `${taxRateText(detail.finalTaxRate)}%` }}</el-descriptions-item>
            <el-descriptions-item label="最终税后应付金额"><span class="outsourcing-amount">{{ formatTaxMoney(detail.finalNetPayableAmount) }}</span></el-descriptions-item>
          </el-descriptions>
        </section>
        <section class="outsourcing-detail__section">
          <header><Icon icon="ep:document" :size="20" /><h3>基础与金额信息</h3></header>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="对账单号">{{
            detail.reconciliationNo
          }}</el-descriptions-item>
          <el-descriptions-item label="项目名称">{{ formatBusinessName(detail.projectName, detail.projectId) }}</el-descriptions-item>
          <el-descriptions-item label="外协单号">{{ detail.orderNo || '单号不可用' }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{
            getStatusMeta(detail.status).label
          }}</el-descriptions-item>
          <el-descriptions-item label="参考服务含税金额">{{ formatTaxMoney(detail.serviceGrossAmount) }}</el-descriptions-item>
          <el-descriptions-item label="参考服务税后金额">{{ formatTaxMoney(detail.serviceNetAmount) }}</el-descriptions-item>
          <el-descriptions-item label="参考服务税额">{{ formatTaxMoney(detail.serviceTaxAmount) }}</el-descriptions-item>
          <el-descriptions-item v-if="!detail.virtualFlow" label="公司损耗成本">{{
            detail.companyLossCost
          }}</el-descriptions-item>
          <el-descriptions-item v-if="!detail.virtualFlow" label="供应商损耗扣款">{{
            detail.vendorLossDeduction
          }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.finalPayableAmount == null" label="调整金额">{{ formatDecimalDisplay(detail.adjustmentAmount) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.finalPayableAmount == null || detail.status !== 'DRAFT'" label="有效应付金额"><span class="outsourcing-amount">{{ formatTaxMoney(effectivePayable(detail), 8, detail.finalNetPayableAmount != null) }}</span></el-descriptions-item>
          <el-descriptions-item label="备注">{{ detail.remark || '-' }}</el-descriptions-item>
        </el-descriptions>
        </section>
        <section v-if="detail.status !== 'DRAFT' && detail.finalPayableAmount != null" class="outsourcing-detail__section">
          <ReconciliationReceiptTrace :receipts="detail.receiptSnapshots ?? null" frozen />
        </section>
        <el-alert
          v-if="quantityValidation"
          class="mt-16px"
          :closable="false"
          :title="quantityValidation"
          show-icon
          type="error"
        />

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:data-analysis" :size="20" /><h3>投入数量守恒</h3></header>
        <div class="outsourcing-wide-table">
        <el-table
          :data="detail.inputQuantityFacts || []"
          border
          empty-text="暂无投入数量事实"
          size="small"
        >
          <el-table-column label="订单明细（本单编号）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ orderItemLabel(row.orderItemId) }}</template>
          </el-table-column>
          <el-table-column align="right" label="净发料" prop="netIssuedQuantity" width="110" :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column v-if="!detail.virtualFlow" align="right" label="净消耗" prop="netConsumedQuantity" width="110" :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column
            align="right"
            :label="detail.virtualFlow ? '未修好返回' : '未用退回'"
            prop="netUnusedReturnQuantity"
            width="110"
          :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column
            align="right"
            label="修好返回"
            prop="netRepairedReturnQuantity"
            width="110"
          :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column v-if="!detail.virtualFlow" align="right" label="公司损耗" prop="companyLossQuantity" width="110" :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column
            align="right"
            label="供应商损耗" v-if="!detail.virtualFlow"
            prop="vendorLossQuantity"
            min-width="120"
          :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
        </el-table>
        </div>
        </section>

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:money" :size="20" /><h3>冻结费用</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.charges || []" border empty-text="暂无冻结费用" size="small">
          <el-table-column label="费用类型" min-width="150" prop="chargeType" :formatter="(row) => chargeTypeLabel(row.chargeType)" />
          <el-table-column label="结算口径" min-width="150" prop="settlementBasis" :formatter="(row) => settlementBasisLabel(row.settlementBasis)" />
          <el-table-column align="right" label="数量" prop="quantity" width="110" :formatter="(_row, _column, value) => formatQuantityDisplay(value)" />
          <el-table-column align="right" label="含税单价" prop="taxIncludedUnitPrice" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
          <el-table-column align="right" label="税率" prop="taxRate" min-width="120" show-overflow-tooltip :formatter="(_row, _column, value) => value == null || value === '' ? '—' : `${taxRateText(value)}%`" />
          <el-table-column align="right" label="含税金额" prop="grossAmount" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
          <el-table-column align="right" label="税后金额" prop="netAmount" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
          <el-table-column align="right" label="税额" prop="taxAmount" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
        </el-table>
        </div>
        </section>

        <section v-if="!detail.virtualFlow" class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:connection" :size="20" /><h3>损耗分配</h3></header>
        <div class="outsourcing-wide-table">
        <el-table
          :data="detail.lossAllocations || []"
          border
          empty-text="暂无损耗分配"
          size="small"
        >
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column label="关联损耗" min-width="190">
            <template #default="{ row }">{{ lossLabel(row.lossId) }}</template>
          </el-table-column>
          <el-table-column label="发料来源（本单编号）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ sourceIssueLabel(row.sourceIssueItemId) }}</template>
          </el-table-column>
          <el-table-column align="center" label="来源库存台账" width="130">
            <template #default="{ row }">
              <el-link type="primary" @click="openStockLedger(row.sourceStockLedgerId)">
                查看库存流水
              </el-link>
            </template>
          </el-table-column>
          <el-table-column align="right" label="数量" prop="quantity" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="单位成本" prop="unitCost" width="110" />
          <el-table-column align="right" label="金额" prop="amount" min-width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
        </el-table>
        </div>
        </section>

        <section v-if="!detail.virtualFlow" class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:tickets" :size="20" /><h3>库存台账</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.stockLedgers || []" border empty-text="暂无库存台账" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column align="center" label="库存流水" width="130">
            <template #default="{ row }">
              <el-link type="primary" @click="openStockLedger(row.id)">查看库存流水</el-link>
            </template>
          </el-table-column>
          <el-table-column label="方向" prop="direction" width="90" :formatter="(row) => directionLabel(row.direction)" />
          <el-table-column align="right" label="变动数量" prop="changeQty" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="单价" prop="unitPrice" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="金额" prop="amount" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="center" label="反向来源" min-width="130">
            <template #default="{ row }">
              <el-link v-if="row.reverseSourceId" type="primary" @click="openStockLedger(row.reverseSourceId)">查看原库存流水</el-link>
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>
        </div>
        </section>

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:coin" :size="20" /><h3>成本台账</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.costLedgers || []" border empty-text="暂无成本台账" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column label="成本类型" prop="costType" min-width="160" :formatter="(row) => costTypeLabel(row.costType)" />
          <el-table-column align="right" label="金额" prop="amount" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
          <el-table-column align="center" label="记录类型" width="110">
            <template #default="{ row }">{{ row.reverseFlag === true ? '冲销记录' : row.reverseFlag === false ? '原始记录' : '未知类型' }}</template>
          </el-table-column>
          <el-table-column label="反向来源" min-width="160">
            <template #default="{ row }">{{ costSourceLabel(row.reverseSourceId) }}</template>
          </el-table-column>
        </el-table>
        </div>
        </section>

        <section v-if="!detail.virtualFlow" class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:warning" :size="20" /><h3>冻结损耗与台账</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.losses || []" border empty-text="暂无损耗" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column label="订单明细（本单编号）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ orderItemLabel(row.orderItemId) }}</template>
          </el-table-column>
          <el-table-column align="right" label="数量" prop="quantity" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column label="责任方" prop="responsibility" width="100" :formatter="(row) => responsibilityLabel(row.responsibility)" />
          <el-table-column align="right" label="单位成本" prop="unitCost" width="110" />
          <el-table-column align="right" label="金额" prop="amount" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column label="原因" min-width="180" prop="reason" show-overflow-tooltip />
          <el-table-column align="center" label="来源库存台账" width="130">
            <template #default="{ row }">
              <el-link
                v-if="row.sourceStockLedgerId"
                type="primary"
                @click="openStockLedger(row.sourceStockLedgerId)"
                >查看库存流水</el-link
              >
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column align="center" label="反向来源" width="110">
            <template #default="{ row }">
              <el-link
                v-if="row.reverseSourceId"
                type="primary"
                @click="openStockLedger(row.reverseSourceId)"
                >查看原库存流水</el-link
              >
              <span v-else>-</span>
            </template>
          </el-table-column>
        </el-table>
        </div>
        </section>

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:camera" :size="20" /><h3>取消数量快照</h3></header>
        <div class="outsourcing-wide-table">
        <el-table
          :data="detail.cancelSnapshots || []"
          border
          empty-text="暂无取消快照"
          size="small"
        >
          <el-table-column label="订单明细（本单编号）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ orderItemLabel(row.orderItemId) }}</template>
          </el-table-column>
          <el-table-column
            align="right"
            label="取消前数量"
            prop="cancelledQuantityBefore"
            min-width="140"
          :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column
            align="right"
            label="取消增量"
            prop="cancelledQuantityDelta"
            min-width="140"
          :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
        </el-table>
        </div>
        </section>

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:clock" :size="20" /><h3>操作记录</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.operationLogs || []" border empty-text="暂无操作记录" size="small">
          <el-table-column label="操作" prop="actionName" width="160" :formatter="(row) => row.actionName || '未记录操作'" />
          <el-table-column label="操作人" prop="operatorUserName" width="120" :formatter="(row) => row.operatorUserName || '未记录操作人'" />
          <el-table-column label="原因" min-width="240" prop="reason" show-overflow-tooltip />
          <el-table-column align="center" label="时间" prop="operateTime" width="180" :formatter="(row) => displayTime(row.operateTime)" />
        </el-table>
        </div>
        </section>

        <ProjectReviewRecordPanel title="本单审核记录" :records="reviewRecords" />
        <ProjectAttachmentPanel
          :biz-id="detail.id"
          :object-code="DOCUMENT_OBJECT_CODE"
          class="mt-18px"
        />
      </template>
    </div>
    <template #footer>
      <div class="outsourcing-drawer-footer">
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          v-if="detail?.virtualFlow === true && detail.status === 'DRAFT'"
          type="primary"
          v-hasPermi="['project:outsourcing-reconciliation:update']"
          @click="editDetail"
        >编辑对账草稿</el-button>
      </div>
    </template>
  </el-drawer>

  <Dialog
    v-model="actionVisible"
    :title="actionTitle"
    width="520px"
    @closed="actionRequestIds.clear()"
  >
    <el-alert
      v-if="actionErrorMessage"
      class="mb-16px"
      :closable="false"
      :title="actionErrorMessage"
      show-icon
      type="error"
    />
    <el-alert
      class="mb-16px"
      :closable="false"
      title="操作会写入审计记录；失败时保留原因，可直接重试。"
      show-icon
      type="warning"
    />
    <ReconciliationPreview v-if="actionVisible && actionKind === 'confirm' && actionTarget?.virtualFlow" :key="actionTarget.id" :reconciliation-id="actionTarget.id" />
    <el-form label-width="90px">
      <el-form-item label="对账单号">
        <el-input :model-value="actionTarget?.reconciliationNo" disabled />
      </el-form-item>
      <el-form-item label="操作原因" required>
        <el-input v-model="actionReason" :rows="4" type="textarea" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="actionLoading" @click="actionVisible = false">取消</el-button>
      <el-button
        :loading="actionLoading"
        :type="actionKind === 'confirm' ? 'primary' : 'danger'"
        @click="submitAction"
      >
        {{ actionTitle }}
      </el-button>
    </template>
  </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.outsourcing-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.outsourcing-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 12px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.outsourcing-hero__copy > p, .outsourcing-section-heading span, .outsourcing-data-card__header > div:first-child > span, .outsourcing-form-intro span, .outsourcing-drawer-title span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.outsourcing-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.outsourcing-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.outsourcing-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.outsourcing-hero__title small { display: block; max-width: 700px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.outsourcing-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.outsourcing-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }
.outsourcing-hero__context span, .outsourcing-hero__context small { color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.outsourcing-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.outsourcing-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.outsourcing-hero__trail i:nth-child(1) { left: 0; } .outsourcing-hero__trail i:nth-child(2) { left: 48%; } .outsourcing-hero__trail i:nth-child(3) { right: 0; }
.outsourcing-flow { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin-bottom: 16px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-flow span { position: relative; display: flex; min-height: 48px; align-items: center; justify-content: center; gap: 8px; color: var(--ui-text-secondary); font-size: 12px; font-weight: 600; }
.outsourcing-flow span:not(:last-child)::after { position: absolute; top: 14px; right: 0; width: 1px; height: 20px; background: var(--ui-border); content: ''; }
.outsourcing-flow b { color: var(--ui-text-disabled); font-family: 'DIN Alternate', sans-serif; font-size: 11px; } .outsourcing-flow .is-active { color: var(--ui-gold-700); background: var(--ui-gold-050); box-shadow: inset 0 -2px 0 var(--ui-gold-600); } .outsourcing-flow .is-active b { color: var(--ui-gold-700); }
.outsourcing-filter-card, .outsourcing-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); } .outsourcing-data-card { overflow: hidden; }
.outsourcing-section-heading, .outsourcing-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; } .outsourcing-section-heading { margin-bottom: 18px; }
.outsourcing-section-heading h2, .outsourcing-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.outsourcing-filter-form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; } .outsourcing-filter-form__actions { margin-left: auto; }
.outsourcing-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.outsourcing-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); } .outsourcing-result-count span, .outsourcing-result-count small { color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-result-count strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 26px; font-variant-numeric: tabular-nums; }
.outsourcing-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.outsourcing-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); } .outsourcing-state strong { color: var(--ui-text); font-size: 14px; } .outsourcing-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-table-shell { min-width: 0; overflow: hidden; } .outsourcing-page :deep(.outsourcing-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .outsourcing-page :deep(.outsourcing-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.outsourcing-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; } .outsourcing-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .outsourcing-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-pagination :deep(.pagination-container) { margin: 0; }
.outsourcing-form-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); } .outsourcing-form-intro strong { display: block; margin-top: 5px; color: var(--ui-navy-950); font-size: 18px; } .outsourcing-form-intro p { max-width: 520px; margin: 0; color: var(--ui-text-secondary); font-size: 12px; text-align: right; }
.outsourcing-form-error { margin: 0 0 16px; color: var(--el-color-danger); overflow-wrap: anywhere; }
.outsourcing-amount { overflow-wrap: anywhere; }
.outsourcing-form { display: grid; gap: 16px; } .outsourcing-form__section, .outsourcing-detail__section { min-width: 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-form__section > header, .outsourcing-detail__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; } .outsourcing-form__section > header > span, .outsourcing-form__section-heading > div > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.outsourcing-form__section h3, .outsourcing-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .outsourcing-form__section header p, .outsourcing-form__section-heading p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-form__section--table { padding-right: 0; padding-left: 0; } .outsourcing-form__section--table > .outsourcing-form__section-heading { padding: 0 18px; } .outsourcing-form__section-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 16px; } .outsourcing-form__section-heading > div { display: flex; align-items: flex-start; gap: 12px; }
.outsourcing-wide-table { min-width: 0; overflow-x: auto; } .outsourcing-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .outsourcing-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-form-footer > div { display: flex; gap: 10px; }
.outsourcing-drawer-title { display: grid; gap: 4px; } .outsourcing-drawer-title strong { color: var(--ui-navy-950); font-size: 18px; } .outsourcing-drawer-title small { color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-detail { display: grid; gap: 16px; min-width: 0; } .outsourcing-detail .outsourcing-state { margin: 0; } .outsourcing-detail-toolbar { display: flex; justify-content: flex-end; }
.outsourcing-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .outsourcing-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .outsourcing-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .outsourcing-detail__summary span, .outsourcing-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-detail__summary strong { display: block; margin-top: 7px; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 20px; font-variant-numeric: tabular-nums; }
.outsourcing-detail__section > header { align-items: center; color: var(--ui-blue-600); } .outsourcing-detail__section--table { padding-right: 0; padding-left: 0; } .outsourcing-detail__section--table > header { padding: 0 18px; } .outsourcing-drawer-footer { display: flex; justify-content: flex-end; gap: 10px; }
.outsourcing-page :deep(.el-button:focus-visible), .outsourcing-page :deep(.el-input__wrapper:focus-within), .outsourcing-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .outsourcing-page { padding: 0 0 24px; } .outsourcing-flow { overflow-x: auto; grid-template-columns: repeat(5, minmax(150px, 1fr)); } }
@media (max-width: 960px) { .outsourcing-hero, .outsourcing-section-heading, .outsourcing-data-card__header, .outsourcing-pagination, .outsourcing-form-intro { align-items: flex-start; flex-direction: column; } .outsourcing-hero__actions { width: 100%; justify-content: space-between; } .outsourcing-hero__context { padding-right: 0; border-right: 0; text-align: left; } .outsourcing-result-count { padding-left: 0; border-left: 0; } .outsourcing-form-intro p { text-align: left; } .outsourcing-detail__summary { grid-template-columns: 1fr; } }
@media (max-width: 767px) { .outsourcing-hero__actions, .outsourcing-form-footer { align-items: stretch; flex-direction: column; } .outsourcing-state { display: flex; align-items: stretch; flex-direction: column; } .outsourcing-form-footer > div { justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .outsourcing-page *, .outsourcing-page *::before, .outsourcing-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName, formatCostType } from '@/views/project/shared/businessDisplay'
import {
  ProjectOutsourcingReconciliationApi,
  type ProjectOutsourcingLossResponsibility,
  type ProjectOutsourcingReconciliationPageReqVO,
  type ProjectOutsourcingReconciliationVO
} from '@/api/project/outsourcing/reconciliation'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import ReconciliationOrderSelect from './ReconciliationOrderSelect.vue'
import ReconciliationOrderContext from './ReconciliationOrderContext.vue'
import ReconciliationPreview from './ReconciliationPreview.vue'
import ReconciliationReceiptTrace from './ReconciliationReceiptTrace.vue'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

import { normalizeOutsourcingRemark } from '../shared/remark'
import {
  createRequestIdScope,
  effectivePayable,
  getReconciliationActions,
  normalizeActionReason,
  validateReconciliationQuantity
} from './calculation'

defineOptions({ name: 'ProjectOutsourcingReconciliation' })

type ActionKind = 'delete' | 'confirm' | 'reverse'
type StatusTagType = 'success' | 'warning' | 'danger' | 'info'

interface ReconciliationLossFormData {
  orderItemId: string
  quantity: string
  responsibility: ProjectOutsourcingLossResponsibility
  reason: string
}

interface ReconciliationFormData {
  id?: string
  reconciliationNo: string
  projectId: string
  projectName: string
  orderId: string
  orderNo: string
  requestId: string
  finalPayableAmount: string | null
  finalTaxRate: string
  finalTaxRateLocked: boolean
  adjustmentAmount: string
  adjustmentReason: string
  losses: ReconciliationLossFormData[]
  remark: string
}

type ReconciliationQueryParams = Omit<
  ProjectOutsourcingReconciliationPageReqVO,
  'orderId' | 'projectId'
> & {
  orderId?: string
  projectId?: string
}

const message = useMessage()
const router = useRouter()
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const DOCUMENT_OBJECT_CODE = 'project_outsourcing_reconciliation'
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已确认', value: 'CONFIRMED' },
  { label: '已冲销', value: 'REVERSED' }
] as const
const statusMeta: Record<string, { label: string; type: StatusTagType }> = {
  DRAFT: { label: '草稿', type: 'warning' },
  CONFIRMED: { label: '已确认', type: 'success' },
  REVERSED: { label: '已冲销', type: 'danger' }
}
const getStatusMeta = (status: string) =>
  statusMeta[status] ?? { label: '未知状态', type: 'info' as const }
const chargeTypeLabels: Record<string, string> = { SERVICE_FEE: '服务费', LOSS_DEDUCTION: '损耗扣款', OTHER_ADJUSTMENT: '其他调整' }
const settlementBasisLabels: Record<string, string> = { FIXED: '固定结算', PROCESSED_OUTPUT: '按加工产出', REPAIRED_RETURN: '按返修回厂' }
const responsibilityLabels: Record<string, string> = { COMPANY: '公司', VENDOR: '供应商' }
const directionLabels: Record<string, string> = { in: '入库', out: '出库', IN: '入库', OUT: '出库' }
const chargeTypeLabel = (value: string) => chargeTypeLabels[value] || '未知费用类型'
const settlementBasisLabel = (value?: string) => value ? settlementBasisLabels[value] || '未知结算口径' : '—'
const responsibilityLabel = (value: string) => responsibilityLabels[value] || '未知责任方'
const directionLabel = (value: string) => directionLabels[value] || '未知方向'
const costTypeLabel = (value: string) => ['outsourcing_service', 'outsourcing_loss', 'outsourcing_adjustment'].includes(value) ? formatCostType(value) : '未知成本类型'

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectOutsourcingReconciliationVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ReconciliationQueryParams>({
  pageNo: 1,
  pageSize: 10,
  reconciliationNo: undefined,
  orderId: undefined,
  projectId: undefined,
  status: undefined
})
const runLatestListRequest = createLatestRequest()

const normalizePositiveLong = (value: unknown, fieldName: string) => {
  const normalized = String(value ?? '').trim()
  if (!/^[1-9]\d{0,18}$/.test(normalized)) {
    throw new Error(`${fieldName}必须是正整数，且不超过 19 位`)
  }
  if (BigInt(normalized) > 9223372036854775807n) {
    throw new Error(`${fieldName}不能超过允许范围`)
  }
  return normalized
}
const normalizeOptionalLong = (value: unknown, fieldName: string) => {
  const normalized = String(value ?? '').trim()
  return normalized ? normalizePositiveLong(normalized, fieldName) : undefined
}
const buildPageQuery = (): ProjectOutsourcingReconciliationPageReqVO => ({
  ...queryParams,
  orderId: normalizeOptionalLong(queryParams.orderId, '订单 ID'),
  projectId: normalizeOptionalLong(queryParams.projectId, '项目 ID')
})

const getList = async () => {
  let requestParams: ProjectOutsourcingReconciliationPageReqVO
  try {
    requestParams = buildPageQuery()
  } catch (error) {
    loading.value = false
    errorMessage.value = error instanceof Error ? error.message : '筛选条件不正确'
    return
  }
  await runLatestListRequest({
    request: ProjectOutsourcingReconciliationApi.getReconciliationPage,
    args: [requestParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectOutsourcingReconciliationVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '外协对账列表加载失败，请重试'
    },
    onFinish: () => {
      loading.value = false
    }
  })
}

const handleQuery = () => {
  queryParams.pageNo = 1
  void getList()
}
const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const createRequestId = () => {
  if (!globalThis.crypto?.randomUUID) throw new Error('当前浏览器无法发起操作，请更换浏览器后重试')
  return globalThis.crypto.randomUUID()
}
const draftRequestIds = createRequestIdScope(createRequestId)
const actionRequestIds = createRequestIdScope(createRequestId)
const createFormData = (): ReconciliationFormData => ({
  id: undefined,
  reconciliationNo: '',
  projectId: '',
  projectName: '',
  orderId: '',
  orderNo: '',
  requestId: '',
  finalPayableAmount: '',
  finalTaxRate: '0',
  finalTaxRateLocked: false,
  adjustmentAmount: '0.00',
  adjustmentReason: '',
  losses: [],
  remark: ''
})

const formVisible = ref(false)
const formMode = ref<'create' | 'update'>('create')
const formEditId = ref<string>()
const formLoading = ref(false)
const formErrorMessage = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const formData = reactive<ReconciliationFormData>(createFormData())
const validateRemark: FormItemRule['validator'] = (_rule, value, callback) => {
  try {
    normalizeOutsourcingRemark(String(value ?? ''), {
      required: formMode.value === 'create'
    })
    callback()
  } catch (error) {
    callback(error instanceof Error ? error : new Error('备注不正确'))
  }
}
const remarkRules = computed<FormItemRule[]>(() => [
  { required: formMode.value === 'create', validator: validateRemark, trigger: 'blur' }
])
const formRules: FormRules = {
  reconciliationNo: [{ required: true, message: '请输入对账单号', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  orderId: [{ required: true, message: '请选择外协订单', trigger: 'change' }],
  finalPayableAmount: [{ required: true, message: '请输入最终含税应付金额', trigger: 'blur' }],
  adjustmentReason: [{
    validator: (_rule, value, callback) => {
      if (!isZeroDecimal(formData.adjustmentAmount.trim() || '0.00') && !String(value ?? '').trim()) {
        callback(new Error('非零调整金额必须填写调整原因'))
      } else {
        callback()
      }
    },
    trigger: 'blur'
  }]
}

const resetForm = () => Object.assign(formData, createFormData())
const handleOrderChange = (value?: string) => {
  const orderId = value || ''
  if (formData.orderId === orderId) return
  formData.orderId = orderId
  formData.losses.forEach((loss) => { loss.orderItemId = '' })
}
const handleProjectChange = (value?: string) => {
  const projectId = value || ''
  if (formData.projectId === projectId) return
  formData.projectId = projectId
  handleOrderChange()
  formRef.value?.clearValidate('orderId')
}
const openCreate = async () => {
  formMode.value = 'create'
  formEditId.value = undefined
  formLoading.value = false
  formErrorMessage.value = ''
  resetForm()
  formVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}
const openUpdate = async (row: ProjectOutsourcingReconciliationVO) => {
  if (row.status !== 'DRAFT') {
    message.warning('仅草稿对账单允许编辑')
    return
  }
  formMode.value = 'update'
  formEditId.value = row.id
  formVisible.value = true
  formLoading.value = true
  formErrorMessage.value = ''
  resetForm()
  const isActive = () => formVisible.value && formMode.value === 'update' && formEditId.value === row.id
  try {
    const data = await ProjectOutsourcingReconciliationApi.getReconciliation(row.id)
    if (!isActive()) return
    if (data.virtualFlow !== true) throw new Error('历史外协单据只读，不能编辑')
    if (data.status !== 'DRAFT') throw new Error('对账单状态已变化，仅草稿允许编辑')
    Object.assign(formData, {
      id: data.id,
      reconciliationNo: data.reconciliationNo,
      projectId: normalizePositiveLong(data.projectId, '项目'),
      projectName: formatBusinessName(data.projectName, data.projectId),
      orderId: normalizePositiveLong(data.orderId, '外协订单'),
      orderNo: data.orderNo || '单号不可用',
      finalPayableAmount: data.finalPayableAmount == null ? null : String(data.finalPayableAmount),
      finalTaxRate: taxRateText(data.finalTaxRate),
      finalTaxRateLocked: isTaxRateLocked(data.finalTaxRate),
      adjustmentAmount: data.adjustmentAmount || '0.00',
      adjustmentReason:
        data.charges?.find((item) => item.chargeType === 'OTHER_ADJUSTMENT')?.remark || '',
      losses: (data.losses || []).map((item) => ({
        orderItemId: item.orderItemId,
        quantity: item.quantity,
        responsibility: item.responsibility,
        reason: item.reason
      })),
      remark: data.remark || ''
    })
  } catch (error) {
    if (isActive()) formErrorMessage.value = error instanceof Error ? error.message : '对账草稿加载失败，请重试'
  } finally {
    if (isActive()) formLoading.value = false
  }
}
const retryForm = () => {
  if (!formEditId.value) return
  const row =
    list.value.find((item) => item.id === formEditId.value) ??
    (detail.value?.id === formEditId.value ? detail.value : undefined)
  if (!row) {
    formErrorMessage.value = '无法定位原对账草稿，请关闭后从列表重新打开'
    return
  }
  void openUpdate(row)
}
const isZeroDecimal = (value: string) => /^[+-]?0+(?:\.0+)?$/.test(value.trim())

const validateFormData = async () => {
  await formRef.value?.validate()
  formData.reconciliationNo = formData.reconciliationNo.trim()
  if (!formData.reconciliationNo) throw new Error('对账单号不能为空')
  formData.orderId = normalizePositiveLong(formData.orderId, '订单 ID')
  formData.remark = normalizeOutsourcingRemark(formData.remark, {
    required: formMode.value === 'create'
  })
  if (formData.finalPayableAmount != null) {
    formData.finalPayableAmount = formData.finalPayableAmount.trim()
    if (!/^\d{1,16}(?:\.\d{1,2})?$/.test(formData.finalPayableAmount)) {
      throw new Error('最终含税应付金额须为非负数，最多 16 位整数和 2 位小数')
    }
    const rateError = taxRateError(formData.finalTaxRate)
    if (rateError) throw new Error(rateError)
  } else {
    formData.adjustmentAmount = formData.adjustmentAmount.trim() || '0.00'
    if (!/^[+-]?\d+(?:\.\d{1,2})?$/.test(formData.adjustmentAmount)) {
      throw new Error('调整金额最多保留 2 位小数')
    }
    if (!isZeroDecimal(formData.adjustmentAmount) || formData.adjustmentReason.trim()) {
      formData.adjustmentReason = normalizeActionReason(formData.adjustmentReason)
    }
  }
  if (formData.losses.length) throw new Error('外协维修不允许登记损耗')
}

const submitForm = async () => {
  if (formLoading.value || submitLoading.value || (formMode.value === 'update' && !formData.id)) return
  formErrorMessage.value = ''
  try {
    await validateFormData()
  } catch (error) {
    if (error instanceof Error) message.warning(error.message)
    return
  }
  submitLoading.value = true
  try {
    formData.requestId = draftRequestIds.get()
    const common = {
      requestId: formData.requestId,
      losses: formData.losses.length ? formData.losses : undefined
    }
    const finalPayableAmount = formData.finalPayableAmount
    const finalTaxRate = formData.finalTaxRate.trim() || '0'
    if (formMode.value === 'create') {
      if (finalPayableAmount == null) throw new Error('请输入最终含税应付金额')
      await ProjectOutsourcingReconciliationApi.createReconciliation({
        reconciliationNo: formData.reconciliationNo,
        orderId: formData.orderId,
        remark: formData.remark,
        finalPayableAmount,
        finalTaxRate,
        ...common
      })
    } else {
      if (!formData.id) throw new Error('未选择需要编辑的对账草稿')
      await ProjectOutsourcingReconciliationApi.updateReconciliation({
        id: formData.id,
        remark: formData.remark || undefined,
        ...common,
        ...(finalPayableAmount == null ? {
          adjustmentAmount: formData.adjustmentAmount,
          adjustmentReason: formData.adjustmentReason || undefined
        } : { finalPayableAmount, finalTaxRate })
      })
    }
    message.success('对账草稿已保存')
    draftRequestIds.clear()
    formVisible.value = false
    await getList()
  } catch (error) {
    formErrorMessage.value =
      error instanceof Error ? error.message : '对账草稿保存失败，请重试'
  } finally {
    submitLoading.value = false
  }
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectOutsourcingReconciliationVO>()
// 同一订单明细在数量、损耗、费用及取消快照中共用本单编号，不冒充订单的实际行号。
const orderItemIds = computed(() => [...new Set([
  ...(detail.value?.inputQuantityFacts || []), ...(detail.value?.losses || []),
  ...(detail.value?.charges || []), ...(detail.value?.cancelSnapshots || [])
].map((item) => item.orderItemId).filter(Boolean))])
const orderItemLabel = (id?: string) => {
  const index = orderItemIds.value.indexOf(id)
  return index < 0 ? '关联订单明细不可用' : `订单明细 ${index + 1}`
}
const lossLabel = (id: string) => {
  const index = detail.value?.losses?.findIndex((item) => item.id === id) ?? -1
  return index < 0 ? '关联损耗不可用' : `损耗第 ${index + 1} 行 · ${orderItemLabel(detail.value!.losses![index].orderItemId)}`
}
const sourceIssueLabel = (id: string) => {
  const ids = [...new Set((detail.value?.lossAllocations || []).map((item) => item.sourceIssueItemId))]
  const index = ids.indexOf(id)
  return index < 0 ? '发料来源不可用' : `发料来源 ${index + 1}`
}
const costSourceLabel = (id?: string) => {
  if (!id) return '—'
  const index = detail.value?.costLedgers?.findIndex((item) => item.id === id) ?? -1
  return index < 0 ? '关联成本流水不在本单记录中' : `成本台账第 ${index + 1} 行`
}
const reviewRecords = computed(() => {
  const value = detail.value
  if (!value) return []
  const confirmed = value.status === 'CONFIRMED' || value.status === 'REVERSED' || Boolean(value.confirmedBy || value.confirmedAt || value.confirmedByName)
  const confirmLog = value.operationLogs?.find((log) => log.actionType === 'outsourcing_reconciliation_confirm')
  const reverseLog = value.operationLogs?.find((log) => log.actionType === 'outsourcing_reconciliation_reverse')
  const records = [{
    key: 'confirm', title: '外协对账确认',
    status: confirmed ? '已确认' : value.status === 'DRAFT' ? '待确认' : '未知状态',
    actorName: value.confirmedByName?.trim() || (value.confirmedBy ? '名称不可用' : undefined), occurredAt: value.confirmedAt,
    reason: confirmLog?.reason, pending: value.status === 'DRAFT' && !confirmed
  }]
  if (value.status === 'REVERSED' || value.reversedBy || value.reversedAt || value.reversedByName) records.push({
    key: 'reverse', title: '外协对账冲销', status: '已冲销',
    actorName: value.reversedByName?.trim() || (value.reversedBy ? '名称不可用' : undefined), occurredAt: value.reversedAt,
    reason: value.reverseReason || reverseLog?.reason, pending: false
  })
  return records
})
const runLatestDetailRequest = createLatestRequest()

const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: ProjectOutsourcingReconciliationApi.getReconciliation,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
      detail.value = undefined
    },
    onSuccess: (data: ProjectOutsourcingReconciliationVO) => {
      detail.value = data
    },
    onError: () => {
      detailErrorMessage.value = '外协对账详情加载失败，请重试'
    },
    onFinish: () => {
      detailLoading.value = false
    }
  })
}
const openDetail = async (id: string) => {
  detailId.value = id
  detailVisible.value = true
  await loadDetail(id)
}
const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}
const editDetail = () => {
  if (!detail.value) throw new Error('外协对账详情未加载')
  const row = detail.value
  detailVisible.value = false
  void openUpdate(row)
}
const quantityValidation = computed(() => {
  const value = detail.value
  if (!value?.orderType || !value.inputQuantityFacts?.length) return undefined
  return value.inputQuantityFacts.flatMap((item) => {
    const error = validateReconciliationQuantity({ orderType: value.orderType!, virtualFlow: value.virtualFlow, ...item })
    return error ? [`${orderItemLabel(item.orderItemId)} ${error}`] : []
  }).join('；') || undefined
})
const openStockLedger = (ledgerId: string) => {
  if (!detail.value) throw new Error('对账详情未加载')
  void router.push({
    path: '/project/stock-ledger',
    query: {
      bizType: 'OUTSOURCING_RECONCILIATION',
      bizId: String(detail.value.id),
      ledgerId: String(ledgerId)
    }
  })
}

const actionLoading = ref(false)
const actionVisible = ref(false)
const actionKind = ref<ActionKind>('confirm')
const actionTarget = ref<ProjectOutsourcingReconciliationVO>()
const actionReason = ref('')
const actionErrorMessage = ref('')
const RECONCILIATION_STATUS_INVALID = 1_050_402_018
const actionTitle = computed(
  () => ({ delete: '删除草稿', confirm: '确认对账', reverse: '冲销对账' })[actionKind.value]
)

const openAction = (kind: ActionKind, row: ProjectOutsourcingReconciliationVO) => {
  const actions = getReconciliationActions(row.status)
  if (!actions[kind]) {
    message.warning('当前对账单状态不允许执行该操作')
    return
  }
  actionKind.value = kind
  actionTarget.value = row
  actionReason.value = ''
  actionErrorMessage.value = ''
  actionRequestIds.clear()
  actionVisible.value = true
}
const submitAction = async () => {
  if (actionLoading.value) return
  if (!actionTarget.value) throw new Error('未选择需要操作的对账单')
  let reason: string
  try {
    reason = normalizeActionReason(actionReason.value)
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '操作原因不正确')
    return
  }
  const row = actionTarget.value
  const kind = actionKind.value
  const actions = getReconciliationActions(row.status)
  if (!actions[kind]) throw new Error('对账单状态已变化，请刷新后重试')

  actionLoading.value = true
  actionErrorMessage.value = ''
  try {
    const requestId = actionRequestIds.get()
    if (kind === 'delete') {
      await ProjectOutsourcingReconciliationApi.deleteReconciliation(row.id, reason, requestId)
    } else if (kind === 'confirm') {
      await ProjectOutsourcingReconciliationApi.confirmReconciliation(row.id, reason, requestId)
    } else {
      await ProjectOutsourcingReconciliationApi.reverseReconciliation(row.id, reason, requestId)
    }
    message.success(`${actionTitle.value}成功`)
    actionRequestIds.clear()
    actionVisible.value = false
    await getList()
  } catch (error) {
    const failure = error instanceof Error ? error.message : `${actionTitle.value}失败，请重试`
    if (
      kind === 'confirm' && error instanceof Error && 'code' in error &&
      error.code === RECONCILIATION_STATUS_INVALID
    ) {
      let latest: ProjectOutsourcingReconciliationVO
      try {
        latest = await ProjectOutsourcingReconciliationApi.getReconciliation(row.id, true)
        if (!latest || String(latest.id) !== String(row.id)) throw new Error('服务未返回当前对账单')
      } catch (readError) {
        console.error('外协对账确认后读取最新状态失败：', readError)
        actionErrorMessage.value = `${failure}。最新状态读取失败，请刷新后重试`
        return
      }
      if (latest.status === 'CONFIRMED' || latest.status === 'REVERSED') {
        list.value = list.value.map(item => String(item.id) === String(row.id) ? latest : item)
        actionRequestIds.clear()
        actionVisible.value = false
        message.info(`对账单当前状态：${getStatusMeta(latest.status).label}`)
        await Promise.all([
          getList(),
          detailVisible.value && String(detailId.value) === String(row.id) ? loadDetail(row.id) : undefined
        ])
        return
      }
    }
    actionErrorMessage.value = failure
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>
