<template>
  <div class="outsourcing-page">
    <header class="outsourcing-hero">
      <div class="outsourcing-hero__copy">
        <p>OUTSOURCING RECEIPT · 外协产出入库</p>
        <div class="outsourcing-hero__title">
          <span aria-hidden="true"><Icon icon="ep:box" :size="25" /></span>
          <div><h1>外协收货</h1><small>登记外协维修的修好与未修好返回数量，不改变真实库存。</small></div>
        </div>
      </div>
      <div class="outsourcing-hero__actions">
        <div class="outsourcing-hero__context"><span>业务上下文</span><strong>产出与回厂</strong><small>显式投入映射可追溯</small></div>
        <el-button type="primary" v-hasPermi="['project:outsourcing-receipt:create']" @click="openCreate">
          <Icon class="mr-5px" icon="ep:plus" />新增收货草稿
        </el-button>
      </div>
      <div class="outsourcing-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="outsourcing-flow" aria-label="外协业务流程">
      <span><b>01</b>供应商</span><span><b>02</b>外协订单</span><span><b>03</b>外协发料</span>
      <span class="is-active"><b>04</b>外协收货</span><span><b>05</b>对账结算</span>
    </nav>

    <ContentWrap class="outsourcing-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outsourcing-section-heading">
        <div><span>FILTERS</span><h2>筛选外协收货单</h2></div>
      </div>
    <el-form
      ref="queryFormRef"
      class="outsourcing-filter-form -mb-15px"
      :inline="true"
      :model="queryParams"
      label-width="80px"
    >
      <el-form-item label="收货单号" prop="receiptNo">
        <el-input
          v-model="queryParams.receiptNo"
          class="!w-200px"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="订单 ID" prop="orderId">
        <el-input
          v-model="queryParams.orderId"
          inputmode="numeric"
          maxlength="19"
          placeholder="请输入订单 ID"
          class="!w-150px"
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
      <div><span>RECEIPT REGISTER</span><h2>收货单列表</h2></div>
      <div class="outsourcing-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>单</small></div>
    </div>
    <section v-if="errorMessage" class="outsourcing-state" role="alert">
      <span><Icon icon="ep:warning" :size="26" /></span>
      <div><strong>外协收货单暂时无法加载</strong><p>{{ errorMessage }}</p></div>
      <el-button plain type="primary" @click="getList">重新加载</el-button>
    </section>
    <el-alert
      v-if="actionErrorMessage"
      class="mb-16px"
      :closable="false"
      :title="actionErrorMessage"
      show-icon
      type="error"
    />
    <div v-if="!errorMessage || list.length" class="outsourcing-table-shell">
    <el-table v-loading="loading" class="outsourcing-table" :data="list">
        <el-table-column label="收货单号" min-width="170" prop="receiptNo" show-overflow-tooltip />
        <el-table-column label="外协单号" prop="orderNo" min-width="170" :formatter="(row) => row.orderNo || '单号不可用'" show-overflow-tooltip />
      <el-table-column align="center" label="项目名称" prop="projectName" width="100" :formatter="(row) => formatBusinessName(row.projectName, row.projectId)" />
      <el-table-column align="center" label="状态" width="105">
        <template #default="{ row }"
          ><el-tag :type="statusTagType(row.status)" effect="plain">{{ statusLabel(row.status) }}</el-tag></template
        >
      </el-table-column>
      <el-table-column label="备注" min-width="160" prop="remark" show-overflow-tooltip />
      <el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => displayTime(row.createTime)" />
      <el-table-column align="center" fixed="right" label="操作" width="330">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
          <el-button
            v-if="row.virtualFlow === true && row.status === 'DRAFT'"
            :disabled="actionLoading"
            link
            type="primary"
            v-hasPermi="['project:outsourcing-receipt:update']"
            @click="openEdit(row.id)"
            >编辑</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getReceiptActions(row.status).confirm"
            :disabled="actionLoading"
            link
            type="success"
            v-hasPermi="['project:outsourcing-receipt:confirm']"
            @click="openAction('confirm', row)"
            >确认</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getReceiptActions(row.status).reverse"
            :disabled="actionLoading"
            link
            type="warning"
            v-hasPermi="['project:outsourcing-receipt:reverse']"
            @click="openAction('reverse', row)"
            >反冲</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getReceiptActions(row.status).delete"
            :disabled="actionLoading"
            link
            type="danger"
            v-hasPermi="['project:outsourcing-receipt:delete']"
            @click="openAction('delete', row)"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <div class="outsourcing-empty">
          <span><Icon icon="ep:box" :size="30" /></span><strong>当前没有符合条件的收货单</strong>
          <p>可调整筛选条件，或在权限允许时新增收货草稿。</p>
          <el-button v-hasPermi="['project:outsourcing-receipt:create']" link type="primary" @click="openCreate">新增收货草稿</el-button>
        </div>
      </template>
    </el-table>
    </div>
    <div class="outsourcing-pagination">
      <span>共 {{ total }} 张收货单</span>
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
    :title="formMode === 'create' ? '新增外协收货草稿' : '编辑外协收货草稿'"
    width="1120px"
  >
    <div v-loading="formLoading">
      <div class="outsourcing-form-intro">
        <div><span>{{ formMode === 'create' ? 'NEW RECEIPT' : 'RECEIPT UPDATE' }}</span><strong>{{ formMode === 'create' ? '建立外协收货草稿' : '更新外协收货草稿' }}</strong></div>
        <p>填写本次实际收回和耗用数量，保存草稿后再确认收货。</p>
      </div>
      <el-alert
        v-if="formErrorMessage"
        class="mb-16px"
        :closable="false"
        :title="formErrorMessage"
        show-icon
        type="error"
      />
      <div v-if="formErrorMessage && formMode === 'update' && formEditId" class="mb-16px flex justify-end">
        <el-button plain type="primary" @click="openEdit(formEditId)">重新加载草稿</el-button>
      </div>
      <el-form ref="formRef" class="outsourcing-form" :model="formData" :rules="formRules" label-position="top">
        <section class="outsourcing-form__section">
          <header><span>01</span><div><h3>收货基础信息</h3><p>关联外协订单并记录本次收货说明。</p></div></header>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="收货单号" prop="receiptNo"
              ><el-input
                v-model="formData.receiptNo"
                :disabled="formMode === 'update'"
                maxlength="64"
            /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="外协订单" prop="orderId">
              <ProjectOutsourcingOrderSelect writable-only
                disable-reconciled
                :model-value="formData.orderId"
                :disabled="formMode === 'update'"
                @update:model-value="clearOrderReferences"
                class="!w-100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="备注" prop="remark"
              ><el-input v-model="formData.remark"
            /></el-form-item>
          </el-col>
        </el-row>
        </section>
        <SimpleReceiptItems
          v-if="formVisible && !formLoading"
          :key="formData.requestId"
          ref="simpleItemsRef"
          :order-id="formData.orderId"
          :initial-items="formData.items"
        />
      </el-form>
    </div>
    <template #footer>
      <div class="outsourcing-form-footer">
        <span>保存后可继续修改，核对无误再确认收货。</span>
        <div>
          <el-button :disabled="formSubmitting" @click="formVisible = false">取消</el-button>
          <el-button
            :disabled="formSubmitting || formLoading || (formMode === 'update' && !formData.id)"
            :loading="formSubmitting"
            type="primary"
            @click="submitForm"
            >保存草稿</el-button
          >
        </div>
      </div>
    </template>
  </Dialog>

    <el-dialog v-model="detailVisible" class="outsourcing-receipt-detail-dialog" title="外协收货详情" destroy-on-close width="min(1320px, calc(100vw - 32px))" align-center append-to-body>
      <template #header>
        <div class="outsourcing-drawer-title"><span>外协收货详情</span><strong>{{ detail?.receiptNo || '外协收货详情' }}</strong><small>{{ detail ? `订单 ${detail.orderNo || '单号不可用'} · 项目 ${formatBusinessName(detail.projectName, detail.projectId)}` : '正在读取收货单' }}</small></div>
      </template>
    <div v-loading="detailLoading" class="outsourcing-detail">
      <section v-if="detailErrorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="24" /></span>
        <div><strong>外协收货详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
        <el-button plain type="primary" @click="retryDetail">重新加载</el-button>
      </section>
      <template v-else-if="detail">
        <div class="outsourcing-detail__summary">
          <article><span>单据状态</span><strong>{{ statusLabel(detail.status) }}</strong></article>
          <article><span>收货明细</span><strong>{{ detail.items?.length ?? 0 }}</strong><small>条收货与退回记录</small></article>
          <article><span>投入映射</span><strong>{{ consumptionMappings.length }}</strong><small>条显式来源映射</small></article>
        </div>
        <section class="outsourcing-detail__section">
          <header><Icon icon="ep:document" /><h3>收货基础信息</h3></header>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="收货单号">{{ detail.receiptNo }}</el-descriptions-item>
          <el-descriptions-item label="外协单号">{{ detail.orderNo || '单号不可用' }}</el-descriptions-item>
          <el-descriptions-item label="关联计划单号">{{ detail.planApprovalNo || (detail.planApprovalId ? '单号不可用' : '—') }}</el-descriptions-item>
          <el-descriptions-item label="项目名称">{{ formatBusinessName(detail.projectName, detail.projectId) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusLabel(detail.status) }}</el-descriptions-item>
          <el-descriptions-item label="确认时间">{{
            displayTime(detail.confirmedAt)
          }}</el-descriptions-item>
          <el-descriptions-item label="反冲时间">{{
            displayTime(detail.reversedAt)
          }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="3">{{
            detail.remark || '-'
          }}</el-descriptions-item>
        </el-descriptions>
        </section>
        <section class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:list" /><h3>返回数量与历史追溯</h3></header><div class="outsourcing-wide-table">
        <el-table :data="detail.items ?? []" border empty-text="暂无收货明细" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column :label="detail.virtualFlow ? '项目产品' : '物料'" min-width="160" show-overflow-tooltip
            ><template #default="{ row }">{{
              detail.virtualFlow ? (detail.productNameSnapshot || '未命名产品') : (row.materialNameSnapshot || row.materialCodeSnapshot || '物料名称不可用')
            }}</template></el-table-column
          >
          <el-table-column label="类型" min-width="150"
            ><template #default="{ row }">{{
              detail.virtualFlow && row.itemType === 'UNUSED_INPUT_RETURN' ? '未修好返回' : itemTypeLabel(row.itemType)
            }}</template></el-table-column
          >
          <el-table-column align="right" label="数量" prop="quantity" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column label="来源" min-width="130"><template #default="{ row }">{{ row.itemType === 'PROCESSED_OUTPUT' || row.itemType === 'REPAIRED_RETURN' ? '供应商交货' : '供应商处材料' }}</template></el-table-column>
          <el-table-column v-if="!detail.virtualFlow" label="入库仓库" min-width="130"><template #default="{ row }">{{ row.itemType === 'INPUT_CONSUMPTION' ? '—（实际耗用）' : '默认仓库' }}</template></el-table-column>
          <el-table-column v-if="!detail.virtualFlow" align="center" label="来源流水" width="110"
            ><template #default="{ row }"
              ><el-button
                v-if="row.sourceStockLedgerId"
                link
                type="primary"
                @click="openLedger(row.sourceStockLedgerId)"
                >查看库存流水</el-button
              ><span v-else>-</span></template
            ></el-table-column
          >
          <el-table-column v-if="!detail.virtualFlow" align="center" label="目标流水" width="110"
            ><template #default="{ row }"
              ><el-button
                v-if="row.targetStockLedgerId"
                link
                type="primary"
                @click="openLedger(row.targetStockLedgerId)"
                >查看库存流水</el-button
              ><span v-else>-</span></template
            ></el-table-column
          >
        </el-table>
        </div></section>
        <section v-if="!detail.virtualFlow" class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:connection" /><h3>收回物料与耗用材料</h3></header><div class="outsourcing-wide-table">
        <el-table :data="consumptionMappings" border empty-text="暂无投入映射" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column label="收回物料" min-width="190">
            <template #default="{ row }">{{ receiptItemLabel(row.outputReceiptItemId) }}</template>
          </el-table-column>
          <el-table-column label="耗用材料" min-width="210">
            <template #default="{ row }">{{ sourceMaterialLabel(row.sourceOrderItemId, row.sourceIssueItemId) }}</template>
          </el-table-column>
          <el-table-column label="发料来源" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ row.sourceIssueItemId ? sourceIssueLabel(row.sourceIssueItemId) : '确认收货时自动关联发料' }}</template>
          </el-table-column>
          <el-table-column align="right" label="耗用数量" prop="quantity" width="130" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
        </el-table>
        </div></section>
        <section v-if="!detail.virtualFlow" class="outsourcing-detail__section outsourcing-detail__section--table">
        <header><Icon icon="ep:coin" /><h3>产出成本分配</h3></header><div class="outsourcing-wide-table">
        <el-table :data="outputCostAllocations" border empty-text="暂无产出成本分配" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column label="产出明细" min-width="190">
            <template #default="{ row }">{{ receiptItemLabel(row.outputReceiptItemId) }}</template>
          </el-table-column>
          <el-table-column label="耗用分配（本单编号）" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">{{ consumptionAllocationLabel(row.consumptionAllocationId) }}</template>
          </el-table-column>
          <el-table-column
            align="right"
            label="投入数量"
            prop="allocatedInputQuantity"
            width="120"
          :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="投入成本" prop="allocatedInputCost" width="120" />
          <el-table-column align="right" label="服务费净额" prop="serviceNetAmount" width="130" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="产出单位成本" prop="outputUnitCost" width="140" />
        </el-table>
        </div></section>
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
            v-hasPermi="['project:outsourcing-receipt:update']"
            @click="editDetail"
          >编辑收货草稿</el-button>
        </div>
      </template>
    </el-dialog>

  <Dialog v-model="actionVisible" :title="actionTitle" width="560px">
    <el-alert
      v-if="actionErrorMessage"
      :closable="false"
      class="mb-16px"
      show-icon
      :title="actionErrorMessage"
      type="error"
    />
    <el-alert :closable="false" class="mb-16px" show-icon :title="actionHint" type="warning" />
    <el-form label-width="90px">
      <el-form-item label="收货单号"
        ><el-input :model-value="actionTarget?.receiptNo" disabled
      /></el-form-item>
      <el-form-item label="操作原因" required
        ><el-input v-model="actionReason" :rows="4" type="textarea"
      /></el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="actionLoading" @click="actionVisible = false">取消</el-button>
      <el-button :loading="actionLoading" :type="actionType === 'confirm' ? 'primary' : 'danger'" @click="submitAction">确认执行</el-button>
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
.outsourcing-form { display: grid; gap: 16px; } .outsourcing-form__section, .outsourcing-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-form__section > header, .outsourcing-detail__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; } .outsourcing-form__section > header > span, .outsourcing-form__section-heading > div > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.outsourcing-form__section h3, .outsourcing-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .outsourcing-form__section header p, .outsourcing-form__section-heading p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-form__section--table { padding-right: 0; padding-left: 0; } .outsourcing-form__section--table > .outsourcing-form__section-heading { padding: 0 18px; } .outsourcing-form__section-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 16px; } .outsourcing-form__section-heading > div { display: flex; align-items: flex-start; gap: 12px; }
.outsourcing-wide-table { min-width: 0; overflow-x: auto; } .outsourcing-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .outsourcing-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-form-footer > div { display: flex; gap: 10px; }
.outsourcing-drawer-title { display: grid; gap: 4px; } .outsourcing-drawer-title strong { color: var(--ui-navy-950); font-size: 18px; } .outsourcing-drawer-title small { color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-detail { display: grid; gap: 16px; min-width: 0; } .outsourcing-detail .outsourcing-state { margin: 0; } .outsourcing-detail-toolbar { display: flex; justify-content: flex-end; }
.outsourcing-receipt-detail-dialog .outsourcing-detail { grid-template-columns: minmax(0, 1fr); max-height: 68vh; overflow-y: auto; overflow-x: hidden; }
.outsourcing-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .outsourcing-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .outsourcing-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .outsourcing-detail__summary span, .outsourcing-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-detail__summary strong { display: block; margin-top: 7px; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 20px; font-variant-numeric: tabular-nums; }
.outsourcing-detail__section > header { align-items: center; color: var(--ui-blue-600); } .outsourcing-detail__section--table { padding-right: 0; padding-left: 0; } .outsourcing-detail__section--table > header { padding: 0 18px; } .outsourcing-drawer-footer { display: flex; justify-content: flex-end; gap: 10px; }
.outsourcing-page :deep(.el-button:focus-visible), .outsourcing-page :deep(.el-input__wrapper:focus-within), .outsourcing-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .outsourcing-page { padding: 0 0 24px; } .outsourcing-flow { overflow-x: auto; grid-template-columns: repeat(5, minmax(150px, 1fr)); } }
@media (max-width: 960px) { .outsourcing-hero, .outsourcing-section-heading, .outsourcing-data-card__header, .outsourcing-pagination, .outsourcing-form-intro { align-items: flex-start; flex-direction: column; } .outsourcing-hero__actions { width: 100%; justify-content: space-between; } .outsourcing-hero__context { padding-right: 0; border-right: 0; text-align: left; } .outsourcing-result-count { padding-left: 0; border-left: 0; } .outsourcing-form-intro p { text-align: left; } .outsourcing-detail__summary { grid-template-columns: 1fr; } }
@media (max-width: 767px) { .outsourcing-hero__actions, .outsourcing-form-footer { align-items: stretch; flex-direction: column; } .outsourcing-state { display: flex; align-items: stretch; flex-direction: column; } .outsourcing-form-footer > div { justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .outsourcing-page *, .outsourcing-page *::before, .outsourcing-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { ProjectOutsourcingIssueApi } from '@/api/project/outsourcing/issue'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import {
  ProjectOutsourcingReceiptApi,
  type ProjectOutsourcingReceiptCreateReqVO,
  type ProjectOutsourcingReceiptItemType,
  type ProjectOutsourcingReceiptPageReqVO,
  type ProjectOutsourcingReceiptVO
} from '@/api/project/outsourcing/receipt'
import { generateUUID } from '@/utils'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import ProjectOutsourcingOrderSelect from '../components/ProjectOutsourcingOrderSelect.vue'
import SimpleReceiptItems from './SimpleReceiptItems.vue'
import { normalizeOutsourcingRemark } from '../shared/remark'
import {
  getReceiptActions,
  normalizeActionReason
} from './quantity'

defineOptions({ name: 'ProjectOutsourcingReceipt' })

type FormMode = 'create' | 'update'
type ActionType = 'delete' | 'confirm' | 'reverse'

const DOCUMENT_OBJECT_CODE = 'project_outsourcing_receipt'
const message = useMessage()
const router = useRouter()
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已确认', value: 'CONFIRMED' },
  { label: '已反冲', value: 'REVERSED' }
] as const
const itemTypeOptions: { label: string; value: ProjectOutsourcingReceiptItemType }[] = [
  { label: '加工产出', value: 'PROCESSED_OUTPUT' },
  { label: '投入耗用', value: 'INPUT_CONSUMPTION' },
  { label: '未用料退回', value: 'UNUSED_INPUT_RETURN' },
  { label: '返修回厂', value: 'REPAIRED_RETURN' }
]
const statusLabel = (status: string) =>
  statusOptions.find((item) => item.value === status)?.label ?? '未知状态'
const statusTagType = (status: string) =>
  status === 'CONFIRMED' ? 'success' : status === 'REVERSED' ? 'info' : 'warning'
const itemTypeLabel = (type: string) =>
  itemTypeOptions.find((item) => item.value === type)?.label ?? '未知类型'

const loading = ref(false)
const errorMessage = ref('')
const actionErrorMessage = ref('')
const list = ref<ProjectOutsourcingReceiptVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
type ReceiptQueryParams = Omit<ProjectOutsourcingReceiptPageReqVO, 'orderId' | 'projectId'> & {
  orderId?: string
  projectId?: string
}
const queryParams = reactive<ReceiptQueryParams>({ pageNo: 1, pageSize: 10 })
const runLatestListRequest = createLatestRequest()
const normalizePositiveLong = (value: unknown, field: string) => {
  const normalized = String(value ?? '').trim()
  if (!/^[1-9]\d{0,18}$/.test(normalized) ||
      (normalized.length === 19 && normalized > '9223372036854775807')) {
    throw new Error(`${field}必须是有效的正整数`)
  }
  return normalized
}
const normalizeOptionalLong = (value: unknown, field: string) => {
  const normalized = String(value ?? '').trim()
  return normalized ? normalizePositiveLong(normalized, field) : undefined
}
const buildPageQuery = (): ProjectOutsourcingReceiptPageReqVO => ({
  ...queryParams,
  orderId: normalizeOptionalLong(queryParams.orderId, '订单 ID'),
  projectId: normalizeOptionalLong(queryParams.projectId, '项目 ID')
})
const getList = async () => {
  let requestParams: ProjectOutsourcingReceiptPageReqVO
  try {
    requestParams = buildPageQuery()
  } catch (error) {
    loading.value = false
    errorMessage.value = error instanceof Error ? error.message : '筛选条件不正确'
    return
  }
  await runLatestListRequest({
    request: ProjectOutsourcingReceiptApi.getReceiptPage,
    args: [requestParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectOutsourcingReceiptVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '外协收货单加载失败，请重试'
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

const emptyForm = (): ProjectOutsourcingReceiptCreateReqVO & { id?: string } => ({
  receiptNo: '',
  orderId: '',
  requestId: generateUUID(),
  remark: '',
  items: []
})
const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const formEditId = ref<string>()
const formLoading = ref(false)
const formSubmitting = ref(false)
const formErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formData = reactive(emptyForm())
const simpleItemsRef = ref<InstanceType<typeof SimpleReceiptItems>>()
const validateRemark: FormItemRule['validator'] = (_rule, value, callback) => {
  try {
    normalizeOutsourcingRemark(String(value ?? ''), { required: true })
    callback()
  } catch (error) {
    callback(error instanceof Error ? error : new Error('备注不正确'))
  }
}
const formRules: FormRules = {
  receiptNo: [{ required: true, message: '请输入收货单号', trigger: 'blur' }],
  orderId: [{ required: true, message: '请选择外协订单', trigger: 'change' }],
  remark: [
    { required: true, message: '请输入备注', trigger: 'blur' },
    { validator: validateRemark, trigger: 'blur' }
  ]
}
const resetFormData = (data = emptyForm()) => {
  Object.assign(formData, data)
}
const openCreate = () => {
  formMode.value = 'create'
  formEditId.value = undefined
  formErrorMessage.value = ''
  resetFormData()
  formVisible.value = true
}
const openEdit = async (id: string) => {
  formMode.value = 'update'
  formEditId.value = id
  formVisible.value = true
  formLoading.value = true
  formErrorMessage.value = ''
  resetFormData()
  try {
    const data = await ProjectOutsourcingReceiptApi.getReceipt(id)
    if (data.virtualFlow !== true) throw new Error('历史外协单据只读，不能编辑')
    if (data.status !== 'DRAFT') throw new Error('仅草稿收货单可编辑')
    resetFormData({
      id: data.id,
      receiptNo: data.receiptNo,
      orderId: data.orderId,
      requestId: generateUUID(),
      remark: data.remark || '',
      items: (data.items ?? []).map((item) => ({
        orderItemId: item.orderItemId,
        itemType: item.itemType,
        quantity: item.quantity,
        targetWarehouseCode: item.targetWarehouseCode,
        consumptions: (data.consumptionMappings ?? [])
          .filter((mapping) => mapping.outputReceiptItemId === item.id)
          .map((mapping) => ({
            issueItemId: mapping.sourceIssueItemId,
            orderItemId: mapping.sourceOrderItemId,
            quantity: mapping.quantity
          }))
      }))
    })
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '收货草稿加载失败，请重试'
  } finally {
    formLoading.value = false
  }
}
const clearOrderReferences = (orderId: string | undefined) => {
  formData.items = []
  formData.orderId = orderId ?? ''
}
const submitForm = async () => {
  formErrorMessage.value = ''
  try {
    if (!(await formRef.value?.validate())) return
    if (!simpleItemsRef.value) throw new Error('收货信息正在加载，请稍后保存')
    const items = simpleItemsRef.value.prepare()
    formSubmitting.value = true
    const orderId = normalizePositiveLong(formData.orderId, '订单 ID')
    const remark = normalizeOutsourcingRemark(formData.remark, { required: true })
    if (formMode.value === 'create')
      await ProjectOutsourcingReceiptApi.createReceipt({
        receiptNo: formData.receiptNo.trim(),
        orderId,
        requestId: formData.requestId,
        remark,
        items
      })
    else {
      if (!formData.id) throw new Error('缺少收货单 ID')
      await ProjectOutsourcingReceiptApi.updateReceipt({
        id: formData.id,
        requestId: formData.requestId,
        remark,
        items
      })
    }
    formVisible.value = false
    message.success('收货草稿已保存')
    await getList()
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '收货草稿保存失败，请重试'
  } finally {
    formSubmitting.value = false
  }
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectOutsourcingReceiptVO>()
const sourceMaterials = ref<Record<string, string>>({})
const sourceMaterialLabel = (orderItemId?: string, issueItemId?: string) => {
  const item = orderItemId ? detail.value?.items?.find(x => String(x.orderItemId) === String(orderItemId) && x.itemType === 'INPUT_CONSUMPTION') : undefined
  return item ? [item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot].filter(Boolean).join(' · ') : sourceMaterials.value[String(issueItemId)] || '关联材料信息不可用'
}
const runLatestDetailRequest = createLatestRequest()
const consumptionMappings = computed(() => detail.value?.consumptionMappings ?? [])
const outputCostAllocations = computed(() => detail.value?.outputCostAllocations ?? [])
const receiptItemLabel = (id?: string) => {
  const index = detail.value?.items?.findIndex((item) => String(item.id) === String(id)) ?? -1
  if (index < 0) return id ? '关联明细不可用' : '—'
  const item = detail.value!.items![index]
  return [item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot].filter(Boolean).join(' · ')
}
// 本单编号只表达相同来源的关联关系，不冒充发料单号或物料名称。
const sourceIssueLabel = (id?: string) => {
  if (!id) return '—'
  const ids = [...new Set(consumptionMappings.value.map((item) => item.sourceIssueItemId))]
  const index = ids.indexOf(id)
  return index < 0 ? '发料来源不可用' : `发料来源 ${index + 1}`
}
const consumptionAllocationLabel = (id?: string) => {
  if (!id) return '—'
  const ids = [...new Set(outputCostAllocations.value.map((item) => item.consumptionAllocationId).filter(Boolean))]
  const index = ids.indexOf(id)
  return index < 0 ? '耗用分配不可用' : `耗用分配 ${index + 1}`
}
const reviewRecords = computed(() => {
  const value = detail.value
  if (!value) return []
  const confirmed = value.status === 'CONFIRMED' || value.status === 'REVERSED' || Boolean(value.confirmedBy || value.confirmedAt || value.confirmedByName)
  const records = [{
    key: 'confirm', title: '外协收货确认',
    status: confirmed ? '已确认' : value.status === 'DRAFT' ? '待确认' : '未知状态',
    actorName: value.confirmedByName?.trim() || (value.confirmedBy ? '名称不可用' : undefined), occurredAt: value.confirmedAt,
    reason: (value.confirmReason || '未提供确认意见') as string | undefined, pending: value.status === 'DRAFT' && !confirmed
  }]
  if (value.status === 'REVERSED' || value.reversedBy || value.reversedAt || value.reversedByName) records.push({
    key: 'reverse', title: '外协收货反冲', status: '已反冲',
    actorName: value.reversedByName?.trim() || (value.reversedBy ? '名称不可用' : undefined), occurredAt: value.reversedAt,
    reason: value.reverseReason, pending: false
  })
  return records
})
const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: async (receiptId: string) => {
      const data = await ProjectOutsourcingReceiptApi.getReceipt(receiptId)
      const sources: Record<string, string> = {}
      const missing = new Set((data.consumptionMappings ?? []).filter(x => !x.sourceOrderItemId && x.sourceIssueItemId).map(x => String(x.sourceIssueItemId)))
      for (let pageNo = 1; missing.size && pageNo <= 20; pageNo++) {
        const page = await ProjectOutsourcingIssueApi.getIssuePage({ orderId: String(data.orderId), pageNo, pageSize: 100 })
        const issues = await Promise.all(page.list.map(x => ProjectOutsourcingIssueApi.getIssue(String(x.id))))
        for (const issue of issues) for (const item of issue.items ?? []) {
          if (missing.delete(String(item.id))) sources[String(item.id)] = [item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot].filter(Boolean).join(' · ')
        }
        if (pageNo * 100 >= page.total) break
      }
      if (missing.size) throw new Error('关联发料物料未能完整读取')
      return { data, sources }
    },
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
      detail.value = undefined
      sourceMaterials.value = {}
    },
    onSuccess: ({ data, sources }: { data: ProjectOutsourcingReceiptVO; sources: Record<string, string> }) => {
      detail.value = data
      sourceMaterials.value = sources
    },
    onError: () => {
      detailErrorMessage.value = '外协收货详情加载失败，请重试'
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
const editDetail = () => {
  if (!detail.value) throw new Error('外协收货详情未加载')
  const id = detail.value.id
  detailVisible.value = false
  void openEdit(id)
}
const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}
const openLedger = (ledgerId: string) => {
  void router.push({ path: '/project/stock-ledger', query: { ledgerId } })
}

const actionVisible = ref(false)
const actionLoading = ref(false)
const actionType = ref<ActionType>('confirm')
const actionTarget = ref<ProjectOutsourcingReceiptVO>()
const actionReason = ref('')
const actionRequestId = ref('')
const actionTitle = computed(
  () =>
    ({ delete: '删除收货草稿', confirm: '确认外协收货', reverse: '反冲外协收货' })[actionType.value]
)
const actionHint = computed(
  () =>
    ({
      delete: '删除后草稿、明细和草稿映射不可恢复。',
      confirm: '确认后冻结虚拟返回数量，不改变真实库存。',
      reverse: '反冲将撤销本单已确认的虚拟返回数量，不改变真实库存；已关联对账时须先冲销对账。'
    })[actionType.value]
)
const openAction = (type: ActionType, row: ProjectOutsourcingReceiptVO) => {
  actionType.value = type
  actionTarget.value = row
  actionReason.value = ''
  actionRequestId.value = ''
  actionVisible.value = true
}
const submitAction = async () => {
  if (!actionTarget.value) throw new Error('未选择收货单')
  let reason: string
  try {
    reason = normalizeActionReason(actionReason.value)
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '操作原因不合法')
    return
  }
  actionLoading.value = true
  actionErrorMessage.value = ''
  try {
    const { id, receiptNo } = actionTarget.value
    const requestId = actionRequestId.value || generateUUID()
    actionRequestId.value = requestId
    if (actionType.value === 'delete')
      await ProjectOutsourcingReceiptApi.deleteReceipt(id, reason, requestId)
    if (actionType.value === 'confirm')
      await ProjectOutsourcingReceiptApi.confirmReceipt(id, reason, requestId)
    if (actionType.value === 'reverse')
      await ProjectOutsourcingReceiptApi.reverseReceipt(id, reason, requestId)
    actionRequestId.value = ''
    actionVisible.value = false
    message.success(`收货单 ${receiptNo} 操作成功`)
    await getList()
  } catch (error) {
    actionErrorMessage.value =
      error instanceof Error
        ? error.message
        : `收货单 ${actionTarget.value.receiptNo} 操作失败，请重试`
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>
