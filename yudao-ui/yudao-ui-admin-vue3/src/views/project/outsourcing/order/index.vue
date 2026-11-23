<template>
  <div class="outsourcing-page">
    <header class="outsourcing-hero">
      <div class="outsourcing-hero__copy">
        <p>OUTSOURCING ORDERS · 外协执行主线</p>
        <div class="outsourcing-hero__title">
          <span aria-hidden="true"><Icon icon="ep:tickets" :size="25" /></span>
          <div>
            <h1>外协订单</h1>
            <small>从供应商与计划建立外协订单，持续跟踪发布、发料、收货、对账和取消状态。</small>
          </div>
        </div>
      </div>
      <div class="outsourcing-hero__actions">
        <div class="outsourcing-hero__context">
          <span>业务上下文</span><strong>订单生命周期</strong>
        </div>
        <el-button
          type="primary"
          v-hasPermi="['project:outsourcing-order:create']"
          @click="openForm('create')"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增外协订单
        </el-button>
      </div>
      <div class="outsourcing-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="outsourcing-flow" aria-label="外协业务流程">
      <span><b>01</b>供应商</span>
      <span class="is-active"><b>02</b>外协订单</span>
      <span><b>03</b>外协发料</span>
      <span><b>04</b>外协收货</span>
      <span><b>05</b>对账结算</span>
    </nav>

    <ContentWrap class="outsourcing-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outsourcing-section-heading">
        <div><span>FILTERS</span><h2>筛选外协订单</h2></div>
      </div>
    <el-form
      ref="queryFormRef"
      class="outsourcing-filter-form -mb-15px"
      :inline="true"
      :model="queryParams"
      label-width="90px"
    >
      <el-form-item label="外协单号" prop="orderNo">
        <el-input
          v-model="queryParams.orderNo"
          class="!w-210px"
          clearable
          placeholder="请输入外协单号"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="项目" prop="projectId">
        <ProjectSelect
          v-model="queryParams.projectId"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="供应商 ID" prop="vendorId">
        <el-input
          v-model="queryParams.vendorId"
          inputmode="numeric"
          maxlength="19"
          placeholder="请输入供应商 ID"
          class="!w-140px"
        />
      </el-form-item>
      <el-form-item label="外协类型" prop="orderType">
        <el-select
          v-model="queryParams.orderType"
          class="!w-140px"
          clearable
          placeholder="全部类型"
        >
          <el-option label="加工" value="PROCESSING" />
          <el-option label="返修" value="REPAIR" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" class="!w-170px" clearable placeholder="全部状态">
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
        <div><span>ORDER REGISTER</span><h2>外协订单列表</h2></div>
        <div class="outsourcing-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>单</small></div>
      </div>
      <section v-if="errorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>外协订单暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <div v-if="!errorMessage || list.length" class="outsourcing-table-shell">
        <el-table v-loading="loading" class="outsourcing-table" :data="list">
        <el-table-column fixed="left" label="外协单号" min-width="170" prop="orderNo" show-overflow-tooltip />
        <el-table-column label="项目" min-width="150">
          <template #default="{ row }">项目 {{ formatBusinessName(row.projectName, row.projectId) }}</template>
        </el-table-column>
        <el-table-column label="计划" min-width="150">
          <template #default="{ row }">{{ planName(row) }}</template>
        </el-table-column>
        <el-table-column label="供应商编码" min-width="150" prop="vendorCodeSnapshot" show-overflow-tooltip />
        <el-table-column
          label="供应商名称"
          min-width="190"
          prop="vendorNameSnapshot"
          show-overflow-tooltip
        />
        <el-table-column align="center" label="类型" width="90">
          <template #default="{ row }">{{ orderTypeLabel(row.orderType) }}</template>
        </el-table-column>
        <el-table-column align="center" label="计划开始" prop="plannedStartDate" width="120" :formatter="(row) => displayDate(row.plannedStartDate)" />
        <el-table-column align="center" label="计划结束" prop="plannedEndDate" width="120" :formatter="(row) => displayDate(row.plannedEndDate)" />
        <el-table-column align="center" label="状态" width="130">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" effect="plain">{{ getStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column align="center" fixed="right" label="操作" width="300">
          <template #default="{ row }">
            <el-button :disabled="actionLoading" link type="primary" @click="openDetail(row.id)">
              详情
            </el-button>
            <el-button
              v-if="getOrderActions(row.status, row.virtualFlow).edit"
              :disabled="actionLoading"
              link
              type="primary"
              v-hasPermi="['project:outsourcing-order:update']"
              @click="openForm('update', row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="getOrderActions(row.status, row.virtualFlow).release"
              :disabled="actionLoading"
              link
              type="success"
              v-hasPermi="['project:outsourcing-order:release']"
              @click="openActionDialog('release', row)"
            >
              发布
            </el-button>
            <el-button
              v-if="getOrderActions(row.status, row.virtualFlow).cancel"
              :disabled="actionLoading"
              link
              type="warning"
              v-hasPermi="['project:outsourcing-order:cancel']"
              @click="openActionDialog('cancel', row)"
            >
              取消
            </el-button>
            <el-button
              v-if="getOrderActions(row.status, row.virtualFlow).delete"
              :disabled="actionLoading"
              link
              type="danger"
              v-hasPermi="['project:outsourcing-order:delete']"
              @click="openActionDialog('delete', row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
          <template #empty>
            <div class="outsourcing-empty">
              <span><Icon icon="ep:tickets" :size="30" /></span>
              <strong>当前没有符合条件的外协订单</strong>
              <p>可调整筛选条件，或在权限允许时建立新的外协订单。</p>
              <el-button v-hasPermi="['project:outsourcing-order:create']" link type="primary" @click="openForm('create')">新增外协订单</el-button>
            </div>
          </template>
        </el-table>
      </div>
      <div class="outsourcing-pagination">
        <span>共 {{ total }} 张外协订单</span>
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </div>
    </ContentWrap>

    <OrderForm ref="orderFormRef" @success="getList" />

    <el-dialog
      v-model="detailVisible"
      class="outsourcing-order-detail-dialog"
      title="外协订单详情"
      width="min(1240px, calc(100vw - 32px))"
      align-center
      append-to-body
      destroy-on-close
    >
      <template #header>
        <div class="outsourcing-drawer-title">
          <span>ORDER PROFILE</span>
          <strong>{{ detail?.orderNo || '外协订单详情' }}</strong>
          <small>{{ detail ? `${detail.vendorNameSnapshot} · ${planName(detail)}` : '正在读取订单档案' }}</small>
        </div>
      </template>
    <div v-loading="detailLoading" class="outsourcing-detail min-h-220px">
      <section v-if="detailErrorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="24" /></span>
        <div><strong>外协订单详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
        <el-button v-if="detailId" plain type="primary" @click="loadDetail(detailId)">重新加载</el-button>
      </section>
      <template v-else-if="detail">
        <div class="outsourcing-detail__summary">
          <article><span>订单状态</span><strong>{{ getStatusLabel(detail.status) }}</strong></article>
          <article><span>外协类型</span><strong>{{ orderTypeLabel(detail.orderType) }}</strong><small>{{ detail.items?.length ?? 0 }} 条订单明细</small></article>
          <article><span>结算币种</span><strong>{{ detail.currency || '-' }}</strong></article>
        </div>
        <section class="outsourcing-detail__section">
          <header><Icon icon="ep:document" /><h3>订单基础信息</h3></header>
          <dl class="outsourcing-detail-grid outsourcing-detail-grid--two">
            <div><dt>外协单号</dt><dd>{{ detail.orderNo }}</dd></div>
            <div><dt>项目名称</dt><dd>{{ formatBusinessName(detail.projectName, detail.projectId) }}</dd></div>
            <div><dt>计划</dt><dd>{{ planName(detail) }}</dd></div>
            <div><dt>供应商编码</dt><dd>{{ detail.vendorCodeSnapshot }}</dd></div>
            <div><dt>供应商名称</dt><dd>{{ detail.vendorNameSnapshot }}</dd></div>
            <div><dt>计划开始</dt><dd>{{ displayDate(detail.plannedStartDate) }}</dd></div>
            <div><dt>计划结束</dt><dd>{{ displayDate(detail.plannedEndDate) }}</dd></div>
            <div><dt>取消原因</dt><dd>{{ detail.cancelReason || '-' }}</dd></div>
          </dl>
          <p class="outsourcing-detail__copy outsourcing-detail__copy--note">{{ detail.remark || '暂无备注' }}</p>
        </section>

        <section class="outsourcing-detail__section outsourcing-detail__section--table">
          <header><Icon icon="ep:list" /><h3>订单明细</h3></header>
          <div class="outsourcing-wide-table">
          <el-table :data="detail.virtualFlow ? (detail.items ?? []).filter(item => item.itemRole === 'INPUT') : (detail.items ?? [])" border max-height="360" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column v-if="!detail.virtualFlow" align="center" label="角色" width="80">
            <template #default="{ row }">{{ itemRoleLabel(row.itemRole) }}</template>
          </el-table-column>
          <el-table-column v-if="!detail.virtualFlow" label="物料编码" min-width="130" prop="materialCodeSnapshot" show-overflow-tooltip />
          <el-table-column label="产品名称" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ detail.virtualFlow ? (detail.productNameSnapshot || '未命名产品') : row.materialNameSnapshot }}</template></el-table-column>
          <el-table-column v-if="!detail.virtualFlow" label="规格" min-width="120" prop="specModelSnapshot" />
          <el-table-column align="center" label="单位" width="80"><template #default="{ row }">{{ (detail.virtualFlow ? detail.productUnitSnapshot : row.unitSnapshot) || '—' }}</template></el-table-column>
          <el-table-column v-if="detail.virtualFlow" label="项目数量" min-width="110" show-overflow-tooltip><template #default>{{ detail.productQtySnapshot ?? '—' }}</template></el-table-column>
          <el-table-column align="right" :label="detail.virtualFlow ? '送修数量' : '计划数量'" width="120" prop="plannedQuantity" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="参考含税单价" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTaxMoney(row.taxIncludedUnitPriceText ?? row.taxIncludedUnitPrice) }}</template>
          </el-table-column>
          <el-table-column align="right" label="参考税率" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">{{ row.taxRate == null || row.taxRate === '' ? '—' : `${taxRateText(row.taxRate)}%` }}</template>
          </el-table-column>
          <el-table-column align="right" label="参考税后单价" prop="netUnitPrice" min-width="150" show-overflow-tooltip :formatter="(_row, _column, value) => formatTaxMoney(value)" />
        </el-table>
          </div>
        </section>

        <ProjectApprovalTracePanel business-type="outsourcing-order" :business-id="detail.id" />
        <ProjectReviewRecordPanel title="本单发布记录" :records="reviewRecords" />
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
            v-if="detail && getOrderActions(detail.status, detail.virtualFlow).edit"
            type="primary"
            v-hasPermi="['project:outsourcing-order:update']"
            @click="editDetail"
          >编辑订单</el-button>
        </div>
      </template>
    </el-dialog>

  <Dialog v-model="actionVisible" :title="actionTitle" width="540px">
    <el-alert :closable="false" class="mb-16px" show-icon :title="actionHint" type="warning" />
    <el-alert
      v-if="actionErrorMessage"
      :closable="false"
      class="mb-16px"
      :title="actionErrorMessage"
      show-icon
      type="error"
    />
    <el-form label-width="90px">
      <el-form-item label="外协单号">
        <el-input :model-value="actionTarget?.orderNo" disabled />
      </el-form-item>
      <el-form-item label="操作原因" required>
        <el-input v-model="actionReason" :rows="4" placeholder="请输入原因" type="textarea" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="actionLoading" @click="actionVisible = false">取消</el-button>
      <el-button :loading="actionLoading" type="danger" @click="submitAction">确认</el-button>
    </template>
  </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.outsourcing-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.outsourcing-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 12px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.outsourcing-hero__copy > p, .outsourcing-section-heading span, .outsourcing-data-card__header > div:first-child > span, .outsourcing-drawer-title span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.outsourcing-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.outsourcing-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.outsourcing-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.outsourcing-hero__title small { display: block; max-width: 700px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.outsourcing-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.outsourcing-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; }
.outsourcing-hero__context span { color: var(--ui-text-secondary); font-size: 11px; }
.outsourcing-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.outsourcing-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.outsourcing-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.outsourcing-hero__trail i:nth-child(1) { left: 0; } .outsourcing-hero__trail i:nth-child(2) { left: 48%; } .outsourcing-hero__trail i:nth-child(3) { right: 0; }
.outsourcing-flow { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin-bottom: 16px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-flow span { position: relative; display: flex; min-height: 48px; align-items: center; justify-content: center; gap: 8px; color: var(--ui-text-secondary); font-size: 12px; font-weight: 600; }
.outsourcing-flow span:not(:last-child)::after { position: absolute; top: 14px; right: 0; width: 1px; height: 20px; background: var(--ui-border); content: ''; }
.outsourcing-flow b { color: var(--ui-text-disabled); font-family: 'DIN Alternate', sans-serif; font-size: 11px; }
.outsourcing-flow .is-active { color: var(--ui-gold-700); background: var(--ui-gold-050); box-shadow: inset 0 -2px 0 var(--ui-gold-600); }
.outsourcing-flow .is-active b { color: var(--ui-gold-700); }
.outsourcing-filter-card, .outsourcing-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-data-card { overflow: hidden; }
.outsourcing-section-heading, .outsourcing-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.outsourcing-section-heading { margin-bottom: 18px; }
.outsourcing-section-heading h2, .outsourcing-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.outsourcing-filter-form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; }
.outsourcing-filter-form__actions { margin-left: auto; }
.outsourcing-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.outsourcing-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.outsourcing-result-count span, .outsourcing-result-count small { color: var(--ui-text-secondary); font-size: 11px; }
.outsourcing-result-count strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 26px; font-variant-numeric: tabular-nums; }
.outsourcing-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.outsourcing-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.outsourcing-state strong { color: var(--ui-text); font-size: 14px; } .outsourcing-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-table-shell { min-width: 0; overflow: hidden; }
.outsourcing-page :deep(.outsourcing-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.outsourcing-page :deep(.outsourcing-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.outsourcing-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.outsourcing-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.outsourcing-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-pagination :deep(.pagination-container) { margin: 0; }
.outsourcing-drawer-title { display: grid; gap: 4px; }
.outsourcing-drawer-title strong { color: var(--ui-navy-950); font-size: 18px; } .outsourcing-drawer-title small { color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-detail { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; min-width: 0; }
.outsourcing-detail > * { min-width: 0; }
.outsourcing-order-detail-dialog :deep(.el-dialog__body) { max-height: calc(100vh - 220px); overflow-y: auto; }
.outsourcing-drawer-title { min-width: 0; padding-right: 32px; overflow-wrap: anywhere; }
.outsourcing-detail .outsourcing-state { margin: 0; }
.outsourcing-detail-toolbar { display: flex; justify-content: flex-end; }
.outsourcing-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.outsourcing-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.outsourcing-detail__summary span, .outsourcing-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; }
.outsourcing-detail__summary strong { display: block; margin-top: 7px; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 20px; font-variant-numeric: tabular-nums; }
.outsourcing-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.outsourcing-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.outsourcing-detail__section--table { padding-right: 0; padding-left: 0; } .outsourcing-detail__section--table > header { padding: 0 18px; }
.outsourcing-detail-grid { display: grid; gap: 0 24px; margin: 0; }
.outsourcing-detail-grid--two { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.outsourcing-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.outsourcing-detail-grid dt, .outsourcing-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.outsourcing-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.outsourcing-detail__copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.outsourcing-detail__copy--note { margin-top: 14px; padding: 12px; border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.outsourcing-wide-table { min-width: 0; overflow-x: auto; }
.outsourcing-drawer-footer { display: flex; justify-content: flex-end; gap: 10px; }
.outsourcing-page :deep(.el-button:focus-visible), .outsourcing-page :deep(.el-input__wrapper:focus-within), .outsourcing-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .outsourcing-page { padding: 0 0 24px; } .outsourcing-flow { overflow-x: auto; grid-template-columns: repeat(5, minmax(150px, 1fr)); } }
@media (max-width: 960px) { .outsourcing-hero, .outsourcing-section-heading, .outsourcing-data-card__header, .outsourcing-pagination { align-items: flex-start; flex-direction: column; } .outsourcing-hero__actions { width: 100%; justify-content: space-between; } .outsourcing-hero__context { padding-right: 0; border-right: 0; text-align: left; } .outsourcing-result-count { padding-left: 0; border-left: 0; } .outsourcing-detail__summary, .outsourcing-detail-grid--two { grid-template-columns: 1fr; } }
@media (max-width: 767px) { .outsourcing-hero__actions { align-items: stretch; flex-direction: column; } .outsourcing-state { display: flex; align-items: stretch; flex-direction: column; } }
@media (prefers-reduced-motion: reduce) { .outsourcing-page *, .outsourcing-page *::before, .outsourcing-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatTaxMoney, taxRateText } from '@/views/project/shared/taxMoney'
import type { FormInstance } from 'element-plus'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import {
  ProjectOutsourcingOrderApi,
  type ProjectOutsourcingOrderPageReqVO,
  type ProjectOutsourcingOrderVO
} from '@/api/project/outsourcing/order'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import {
  createOrderActionRequestLifecycle,
  getOrderActions,
  normalizeOrderActionReason
} from './actions'
import OrderForm from './OrderForm.vue'

defineOptions({ name: 'ProjectOutsourcingOrder' })

const DOCUMENT_OBJECT_CODE = 'project_outsourcing_order'
const message = useMessage()
const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')

const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已发布', value: 'RELEASED' },
  { label: '进行中', value: 'IN_PROGRESS' },
  { label: '部分收货', value: 'PARTIALLY_RECEIVED' },
  { label: '待对账', value: 'PENDING_RECONCILIATION' },
  { label: '已对账', value: 'RECONCILED' },
  { label: '已取消', value: 'CANCELLED' }
] as const
const getStatusLabel = (status: string) =>
  statusOptions.find((option) => option.value === status)?.label ?? '未知状态'
const orderTypeLabels: Record<string, string> = { PROCESSING: '加工', REPAIR: '返修' }
const itemRoleLabels: Record<string, string> = { INPUT: '投入', OUTPUT: '产出' }
const orderTypeLabel = (type: string) => orderTypeLabels[type] || '未知类型'
const itemRoleLabel = (role: string) => itemRoleLabels[role] || '未知角色'
const statusTagType = (status: string) => {
  if (status === 'RECONCILED') return 'success'
  if (status === 'CANCELLED') return 'info'
  if (status === 'DRAFT' || status === 'PENDING_RECONCILIATION') return 'warning'
  return 'primary'
}
const planName = (order: ProjectOutsourcingOrderVO) =>
  order.planName?.trim() || order.planApprovalNo?.trim() || '计划名称不可用'

const loading = ref(false)
const errorMessage = ref('')
const list = ref<ProjectOutsourcingOrderVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
type OrderQueryParams = Omit<ProjectOutsourcingOrderPageReqVO, 'projectId' | 'vendorId'> & {
  projectId?: string
  vendorId?: string
}
const queryParams = reactive<OrderQueryParams>({ pageNo: 1, pageSize: 10 })
let latestListRequest = 0

const normalizeOptionalLong = (value: string | undefined, field: string) => {
  const normalized = String(value ?? '').trim()
  if (!normalized) return undefined
  if (!/^[1-9]\d{0,18}$/.test(normalized) ||
      (normalized.length === 19 && normalized > '9223372036854775807')) {
    throw new Error(`${field}必须是有效的正整数`)
  }
  return normalized
}
const buildPageQuery = (): ProjectOutsourcingOrderPageReqVO => ({
  ...queryParams,
  projectId: normalizeOptionalLong(queryParams.projectId, '项目 ID'),
  vendorId: normalizeOptionalLong(queryParams.vendorId, '供应商 ID')
})

const getList = async () => {
  let requestParams: ProjectOutsourcingOrderPageReqVO
  try {
    requestParams = buildPageQuery()
  } catch (error) {
    loading.value = false
    errorMessage.value = error instanceof Error ? error.message : '筛选条件不正确'
    return
  }
  const requestId = ++latestListRequest
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectOutsourcingOrderApi.getOrderPage(requestParams)
    if (requestId !== latestListRequest) return
    list.value = data.list
    total.value = data.total
  } catch (error) {
    if (requestId !== latestListRequest) return
    errorMessage.value = '外协订单加载失败，请重试'
  } finally {
    if (requestId === latestListRequest) loading.value = false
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

const orderFormRef = ref<InstanceType<typeof OrderForm>>()
const openForm = (mode: 'create' | 'update', id?: string) => orderFormRef.value?.open(mode, id)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectOutsourcingOrderVO>()
const reviewRecords = computed(() => {
  const value = detail.value
  if (!value) return []
  const released = Boolean(value.releasedBy || value.releasedAt || value.releasedByName)
  if (!released && value.status === 'CANCELLED') return []
  return [{
    key: 'release', title: '外协订单发布',
    status: released ? '已发布' : value.status === 'DRAFT' ? '待发布' : '发布记录缺失',
    actorName: value.releasedByName?.trim() || (value.releasedBy ? '名称不可用' : undefined), occurredAt: value.releasedAt,
    pending: value.status === 'DRAFT' && !released
  }]
})
let latestDetailRequest = 0

const loadDetail = async (id: string) => {
  const requestId = ++latestDetailRequest
  detailLoading.value = true
  detailErrorMessage.value = ''
  detail.value = undefined
  try {
    const data = await ProjectOutsourcingOrderApi.getOrder(id)
    if (requestId !== latestDetailRequest) return
    detail.value = data
  } catch (error) {
    if (requestId !== latestDetailRequest) return
    detailErrorMessage.value = '外协订单详情加载失败，请重试'
  } finally {
    if (requestId === latestDetailRequest) detailLoading.value = false
  }
}
const openDetail = (id: string) => {
  detailId.value = id
  detailVisible.value = true
  void loadDetail(id)
}
const editDetail = () => {
  if (!detail.value) throw new Error('外协订单详情未加载')
  const id = detail.value.id
  detailVisible.value = false
  openForm('update', id)
}

type OrderAction = 'delete' | 'release' | 'cancel'
const actionLoading = ref(false)
const actionVisible = ref(false)
const actionType = ref<OrderAction>('release')
const actionTarget = ref<ProjectOutsourcingOrderVO>()
const actionReason = ref('')
const actionErrorMessage = ref('')
const orderActionRequest = createOrderActionRequestLifecycle()
const actionTitle = computed(() => {
  if (actionType.value === 'delete') return '删除外协订单'
  if (actionType.value === 'cancel') return '取消外协订单'
  return '发布外协订单'
})
const actionHint = computed(() => {
  if (actionType.value === 'delete') return '仅草稿可删除，删除后不可恢复。'
  if (actionType.value === 'cancel') {
    if (actionTarget.value?.status === 'DRAFT') return '确认取消此草稿订单？'
    return '已发布订单如有已确认的子单据，请先冲销对账单，再反冲收货单和发料单，然后取消订单。'
  }
  return '发布会冻结供应商、项目产品、价格与税率快照，发布后不可编辑。'
})
const openActionDialog = (action: OrderAction, row: ProjectOutsourcingOrderVO) => {
  const visibility = getOrderActions(row.status, row.virtualFlow)
  if (!visibility[action]) throw new Error(`订单状态 ${row.status} 不允许执行 ${action}`)
  orderActionRequest.begin()
  actionType.value = action
  actionTarget.value = row
  actionReason.value = ''
  actionErrorMessage.value = ''
  actionVisible.value = true
}
watch(actionVisible, (visible) => {
  if (!visible) {
    orderActionRequest.finish()
    actionErrorMessage.value = ''
  }
})

const submitAction = async () => {
  if (!actionTarget.value) throw new Error('未选择外协订单')
  let reason: string
  try {
    reason = normalizeOrderActionReason(actionReason.value)
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '原因不合法')
    return
  }

  actionLoading.value = true
  actionErrorMessage.value = ''
  try {
    const targetId = actionTarget.value.id
    await orderActionRequest.run((requestId) => {
      if (actionType.value === 'delete') {
        return ProjectOutsourcingOrderApi.deleteOrder(targetId, reason, requestId)
      }
      if (actionType.value === 'release') {
        return ProjectOutsourcingOrderApi.releaseOrder(targetId, reason, requestId)
      }
      return ProjectOutsourcingOrderApi.cancelOrder(targetId, reason, requestId)
    })
    actionVisible.value = false
    message.success(
      actionType.value === 'delete'
        ? '外协订单已删除'
        : actionType.value === 'release'
          ? '外协订单已发布'
          : '外协订单已取消'
    )
    await getList()
  } catch (error) {
    actionErrorMessage.value =
      error instanceof Error ? error.message : '订单操作失败，原因已保留，请重试'
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>
