<template>
  <div class="outsourcing-page">
    <header class="outsourcing-hero">
      <div class="outsourcing-hero__copy">
        <p>MATERIAL ISSUE · 外协投入追踪</p>
        <div class="outsourcing-hero__title">
          <span aria-hidden="true"><Icon icon="ep:takeaway-box" :size="25" /></span>
          <div><h1>外协发料</h1><small>按外协维修订单登记虚拟发出数量，不改变真实库存。</small></div>
        </div>
      </div>
      <div class="outsourcing-hero__actions">
        <div class="outsourcing-hero__context"><span>业务上下文</span><strong>项目产品送修</strong><small>确认与反冲均保留原始事实</small></div>
        <el-button type="primary" v-hasPermi="['project:outsourcing-issue:create']" @click="openCreate">
          <Icon class="mr-5px" icon="ep:plus" />新增发料草稿
        </el-button>
      </div>
      <div class="outsourcing-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="outsourcing-flow" aria-label="外协业务流程">
      <span><b>01</b>供应商</span><span><b>02</b>外协订单</span>
      <span class="is-active"><b>03</b>外协发料</span>
      <span><b>04</b>外协收货</span><span><b>05</b>对账结算</span>
    </nav>

    <ContentWrap class="outsourcing-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outsourcing-section-heading">
        <div><span>FILTERS</span><h2>筛选外协发料单</h2></div>
      </div>
    <el-form
      ref="queryFormRef"
      class="outsourcing-filter-form -mb-15px"
      :inline="true"
      :model="queryParams"
      label-width="80px"
    >
      <el-form-item label="发料单号" prop="issueNo">
        <el-input
          v-model="queryParams.issueNo"
          class="!w-200px"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="外协订单" prop="orderId">
        <ProjectOutsourcingOrderSelect v-model="queryParams.orderId" class="!w-240px" />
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
      <div><span>ISSUE REGISTER</span><h2>发料单列表</h2></div>
      <div class="outsourcing-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>单</small></div>
    </div>
    <section v-if="errorMessage" class="outsourcing-state" role="alert">
      <span><Icon icon="ep:warning" :size="26" /></span>
      <div><strong>外协发料单暂时无法加载</strong><p>{{ errorMessage }}</p></div>
      <el-button plain type="primary" @click="getList">重新加载</el-button>
    </section>
    <el-alert
      v-if="actionErrorMessage && !actionVisible"
      class="mb-16px"
      :closable="false"
      :title="actionErrorMessage"
      show-icon
      type="error"
    />
    <div v-if="!errorMessage || list.length" class="outsourcing-table-shell">
    <el-table v-loading="loading" class="outsourcing-table" :data="list">
      <el-table-column label="发料单号" min-width="170" prop="issueNo" show-overflow-tooltip />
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
            v-hasPermi="['project:outsourcing-issue:update']"
            @click="openEdit(row.id)"
            >编辑</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getIssueActions(row.status).confirm"
            :disabled="actionLoading"
            link
            type="success"
            v-hasPermi="['project:outsourcing-issue:confirm']"
            @click="openAction('confirm', row)"
            >确认</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getIssueActions(row.status).reverse"
            :disabled="actionLoading"
            link
            type="warning"
            v-hasPermi="['project:outsourcing-issue:reverse']"
            @click="openAction('reverse', row)"
            >反冲</el-button
          >
          <el-button
            v-if="row.virtualFlow === true && getIssueActions(row.status).delete"
            :disabled="actionLoading"
            link
            type="danger"
            v-hasPermi="['project:outsourcing-issue:delete']"
            @click="openAction('delete', row)"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty>
        <div class="outsourcing-empty">
          <span><Icon icon="ep:takeaway-box" :size="30" /></span>
          <strong>当前没有符合条件的发料单</strong>
          <p>可调整筛选条件，或在权限允许时新增发料草稿。</p>
          <el-button v-hasPermi="['project:outsourcing-issue:create']" link type="primary" @click="openCreate">新增发料草稿</el-button>
        </div>
      </template>
    </el-table>
    </div>
    <div class="outsourcing-pagination">
      <span>共 {{ total }} 张发料单</span>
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
    :title="formMode === 'create' ? '新增外协发料草稿' : '编辑外协发料草稿'"
    width="min(980px, calc(100vw - 32px))"
  >
    <div v-loading="formLoading">
      <div class="outsourcing-form-intro">
        <div><span>{{ formMode === 'create' ? 'NEW ISSUE' : 'ISSUE UPDATE' }}</span><strong>{{ formMode === 'create' ? '建立外协发料草稿' : '更新外协发料草稿' }}</strong></div>
        <p>确认前可编辑；确认后冻结虚拟数量，保存失败时保留当前填写内容。</p>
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
          <header><span>01</span><div><h3>发料基础信息</h3><p>关联外协订单并记录本次发料用途。</p></div></header>
        <el-row :gutter="16">
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="发料单号" prop="issueNo">
              <el-input
                v-model="formData.issueNo"
                :disabled="formMode === 'update'"
                maxlength="64"
              />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="外协订单" prop="orderId">
              <ProjectOutsourcingOrderSelect
                v-model="formData.orderId" writable-only
                @update:model-value="formData.items.forEach((item) => { item.orderItemId = ''; item.quantity = '' })"
                :disabled="formMode === 'update'"
                class="!w-100%"
              />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="备注" prop="remark"
              ><el-input v-model="formData.remark"
            /></el-form-item>
          </el-col>
        </el-row>
        </section>
        <section class="outsourcing-form__section outsourcing-form__section--table">
        <div class="outsourcing-form__section-heading">
          <div><span>02</span><div><h3>发料明细</h3><p>发料数量填写正整数。旧订单已有实际小数时，可按原数量发料。</p></div></div>
          <el-button plain size="small" type="primary" @click="addItem"
            ><Icon class="mr-5px" icon="ep:plus" />添加明细</el-button
          >
        </div>
        <div class="outsourcing-wide-table">
        <el-alert v-if="orderItemsError" :title="orderItemsError" type="error" :closable="false" show-icon>
          <el-button link type="primary" @click="reloadOrderItems">重新加载订单明细</el-button>
        </el-alert>
        <el-alert v-else-if="fractionalState === 'failed' && formData.items.some(needsFractionalCheck)"
          title="旧单小数发料核验失败，请重新加载订单明细" type="error" :closable="false" show-icon>
          <el-button link type="primary" @click="reloadOrderItems">重新加载订单明细</el-button>
        </el-alert>
        <el-table :data="formData.items" border empty-text="请添加发料明细" size="small">
          <el-table-column label="订单明细" min-width="250">
            <template #default="{ row }">
              <el-select v-model="row.orderItemId" @change="fillOrderQuantity(row)" filterable clearable class="!w-100%"
                :disabled="!formData.orderId || orderItemsLoading || Boolean(orderItemsError)"
                :loading="orderItemsLoading"
                :placeholder="formData.orderId ? '请选择送修产品' : '请先选择外协订单'"
                no-data-text="该订单暂无送修产品">
                <el-option v-for="item in orderItems" :key="item.id" :value="String(item.id)" :label="orderItemLabel(item)" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column align="center" label="发料数量" min-width="150">
            <template #default="{ row }"
              ><el-input v-model="row.quantity" :inputmode="allowsFractionalInput(row) ? 'decimal' : 'numeric'"
                :placeholder="allowsFractionalInput(row) ? '请输入发料数量' : '请输入正整数'"
                @blur="normalizeEnteredQuantity(row)"
            /></template>
          </el-table-column>
          <el-table-column align="center" label="操作" width="80">
            <template #default="{ $index }"
              ><el-button link type="danger" @click="removeItem($index)">移除</el-button></template
            >
          </el-table-column>
        </el-table>
        </div>
        </section>
      </el-form>
    </div>
    <template #footer>
      <div class="outsourcing-form-footer">
        <span>当前 {{ formData.items.length }} 条明细</span>
        <div>
          <el-button :disabled="formSubmitting" @click="formVisible = false">取消</el-button>
          <el-button
            :disabled="formSubmitting || formLoading || !canSubmitIssueDraft(formMode, formData.id)"
            :loading="formSubmitting"
            type="primary"
            @click="submitForm"
            >保存草稿</el-button
          >
        </div>
      </div>
    </template>
  </Dialog>

    <el-drawer v-model="detailVisible" class="outsourcing-detail-drawer" destroy-on-close size="760px">
      <template #header>
        <div class="outsourcing-drawer-title"><span>ISSUE PROFILE</span><strong>{{ detail?.issueNo || '外协发料详情' }}</strong><small>{{ detail ? `订单 ${detail.orderNo || '单号不可用'} · 项目 ${formatBusinessName(detail.projectName, detail.projectId)}` : '正在读取发料单' }}</small></div>
      </template>
    <div v-loading="detailLoading" class="outsourcing-detail">
      <section v-if="detailErrorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="24" /></span>
        <div><strong>外协发料详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
        <el-button plain type="primary" @click="retryDetail">重新加载</el-button>
      </section>
      <template v-else-if="detail">
        <div class="outsourcing-detail__summary">
          <article><span>单据状态</span><strong>{{ statusLabel(detail.status) }}</strong></article>
          <article><span>发料明细</span><strong>{{ detail.items?.length ?? 0 }}</strong><small>条送修产品记录</small></article>
          <article><span>确认时间</span><strong class="is-date">{{ displayTime(detail.confirmedAt) }}</strong><small>反冲时间 {{ displayTime(detail.reversedAt) }}</small></article>
        </div>
        <section class="outsourcing-detail__section">
          <header><Icon icon="ep:document" /><h3>发料基础信息</h3></header>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="发料单号">{{ detail.issueNo }}</el-descriptions-item>
          <el-descriptions-item label="外协单号">{{ detail.orderNo || '单号不可用' }}</el-descriptions-item>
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
        <header><Icon icon="ep:list" /><h3>发出数量与历史追溯</h3></header>
        <div class="outsourcing-wide-table">
        <el-table :data="detail.items ?? []" border empty-text="暂无发料明细" size="small">
          <el-table-column type="index" label="序号" width="70" />
          <el-table-column :label="detail.virtualFlow ? '项目产品' : '物料'" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">{{
              detail.virtualFlow ? (detail.productNameSnapshot || '未命名产品') : (row.materialNameSnapshot || row.materialCodeSnapshot || '物料名称不可用')
            }}</template>
          </el-table-column>
          <el-table-column align="right" label="计划数量" prop="plannedQuantity" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="取消数量" prop="cancelledQuantity" width="110" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column
            align="right"
            label="净确认发料"
            prop="confirmedNetQuantity"
            width="120"
          :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column
            align="right"
            label="剩余可发"
            prop="remainingIssueQuantity"
            width="110"
          :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
          <el-table-column align="right" label="本单数量" width="110"><template #default="{ row }">{{ formatQuantityDisplay(row.quantityText ?? row.quantity, '—') }}</template></el-table-column>
          <el-table-column v-if="!detail.virtualFlow" align="center" label="来源流水" width="110">
            <template #default="{ row }"
              ><el-button
                v-if="row.sourceStockLedgerId"
                link
                type="primary"
                @click="openLedger(row.sourceStockLedgerId)"
                >查看库存流水</el-button
              ><span v-else>-</span></template
            >
          </el-table-column>
          <el-table-column v-if="!detail.virtualFlow" align="center" label="目标流水" width="110">
            <template #default="{ row }"
              ><el-button
                v-if="row.targetStockLedgerId"
                link
                type="primary"
                @click="openLedger(row.targetStockLedgerId)"
                >查看库存流水</el-button
              ><span v-else>-</span></template
            >
          </el-table-column>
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
            v-hasPermi="['project:outsourcing-issue:update']"
            @click="editDetail"
          >编辑发料草稿</el-button>
        </div>
      </template>
    </el-drawer>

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
      <el-form-item label="发料单号"
        ><el-input :model-value="actionTarget?.issueNo" disabled
      /></el-form-item>
      <el-form-item label="操作原因" required>
        <el-input v-model="actionReason" :rows="4" type="textarea" />
      </el-form-item>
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
.outsourcing-flow b { color: var(--ui-text-disabled); font-family: 'DIN Alternate', sans-serif; font-size: 11px; }
.outsourcing-flow .is-active { color: var(--ui-gold-700); background: var(--ui-gold-050); box-shadow: inset 0 -2px 0 var(--ui-gold-600); } .outsourcing-flow .is-active b { color: var(--ui-gold-700); }
.outsourcing-filter-card, .outsourcing-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.outsourcing-data-card { overflow: hidden; }
.outsourcing-section-heading, .outsourcing-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.outsourcing-section-heading { margin-bottom: 18px; }
.outsourcing-section-heading h2, .outsourcing-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.outsourcing-filter-form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; } .outsourcing-filter-form__actions { margin-left: auto; }
.outsourcing-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.outsourcing-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.outsourcing-result-count span, .outsourcing-result-count small { color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-result-count strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 26px; font-variant-numeric: tabular-nums; }
.outsourcing-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.outsourcing-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.outsourcing-state strong { color: var(--ui-text); font-size: 14px; } .outsourcing-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-table-shell { min-width: 0; overflow: hidden; }
.outsourcing-page :deep(.outsourcing-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .outsourcing-page :deep(.outsourcing-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.outsourcing-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.outsourcing-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .outsourcing-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-pagination :deep(.pagination-container) { margin: 0; }
.outsourcing-form-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.outsourcing-form-intro strong { display: block; margin-top: 5px; color: var(--ui-navy-950); font-size: 18px; } .outsourcing-form-intro p { max-width: 520px; margin: 0; color: var(--ui-text-secondary); font-size: 12px; text-align: right; }
.outsourcing-form { display: grid; gap: 16px; }
.outsourcing-form__section, .outsourcing-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-form__section > header, .outsourcing-detail__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.outsourcing-form__section > header > span, .outsourcing-form__section-heading > div > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.outsourcing-form__section h3, .outsourcing-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .outsourcing-form__section header p, .outsourcing-form__section-heading p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-form__section--table { padding-right: 0; padding-left: 0; } .outsourcing-form__section--table > .outsourcing-form__section-heading { padding: 0 18px; }
.outsourcing-form__section-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 16px; } .outsourcing-form__section-heading > div { display: flex; align-items: flex-start; gap: 12px; }
.outsourcing-wide-table { min-width: 0; overflow-x: auto; }
.outsourcing-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .outsourcing-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-form-footer > div { display: flex; gap: 10px; }
.outsourcing-drawer-title { display: grid; gap: 4px; } .outsourcing-drawer-title strong { color: var(--ui-navy-950); font-size: 18px; } .outsourcing-drawer-title small { color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-detail { display: grid; gap: 16px; min-width: 0; } .outsourcing-detail .outsourcing-state { margin: 0; } .outsourcing-detail-toolbar { display: flex; justify-content: flex-end; }
.outsourcing-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.outsourcing-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .outsourcing-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.outsourcing-detail__summary span, .outsourcing-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; } .outsourcing-detail__summary strong { display: block; margin-top: 7px; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 20px; font-variant-numeric: tabular-nums; } .outsourcing-detail__summary strong.is-date { font-size: 14px; }
.outsourcing-detail__section > header { align-items: center; color: var(--ui-blue-600); } .outsourcing-detail__section--table { padding-right: 0; padding-left: 0; } .outsourcing-detail__section--table > header { padding: 0 18px; }
.outsourcing-drawer-footer { display: flex; justify-content: flex-end; gap: 10px; }
.outsourcing-page :deep(.el-button:focus-visible), .outsourcing-page :deep(.el-input__wrapper:focus-within), .outsourcing-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .outsourcing-page { padding: 0 0 24px; } .outsourcing-flow { overflow-x: auto; grid-template-columns: repeat(5, minmax(150px, 1fr)); } }
@media (max-width: 960px) { .outsourcing-hero, .outsourcing-section-heading, .outsourcing-data-card__header, .outsourcing-pagination, .outsourcing-form-intro { align-items: flex-start; flex-direction: column; } .outsourcing-hero__actions { width: 100%; justify-content: space-between; } .outsourcing-hero__context { padding-right: 0; border-right: 0; text-align: left; } .outsourcing-result-count { padding-left: 0; border-left: 0; } .outsourcing-form-intro p { text-align: left; } .outsourcing-detail__summary { grid-template-columns: 1fr; } }
@media (max-width: 767px) { .outsourcing-hero__actions, .outsourcing-form-footer { align-items: stretch; flex-direction: column; } .outsourcing-state { display: flex; align-items: stretch; flex-direction: column; } .outsourcing-form-footer > div { justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .outsourcing-page *, .outsourcing-page *::before, .outsourcing-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay, formatQuantityDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import {
  ProjectOutsourcingIssueApi,
  type ProjectOutsourcingIssueCreateReqVO,
  type ProjectOutsourcingIssueItemReqVO,
  type ProjectOutsourcingIssuePageReqVO,
  type ProjectOutsourcingIssueVO
} from '@/api/project/outsourcing/issue'
import { generateUUID } from '@/utils'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import ProjectOutsourcingOrderSelect from '../components/ProjectOutsourcingOrderSelect.vue'
import { useIssueOrderItems } from './useIssueOrderItems'
import { normalizeOutsourcingRemark } from '../shared/remark'
import {
  canSubmitIssueDraft,
  getIssueActions,
  hasFractionalQuantity,
  isPositiveQuantity,
  normalizeActionReason
} from './quantity'

defineOptions({ name: 'ProjectOutsourcingIssue' })

type FormMode = 'create' | 'update'
type ActionType = 'delete' | 'confirm' | 'reverse'

const DOCUMENT_OBJECT_CODE = 'project_outsourcing_issue'
const message = useMessage()
const router = useRouter()
const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已确认', value: 'CONFIRMED' },
  { label: '已反冲', value: 'REVERSED' }
] as const
const statusLabel = (status: string) =>
  statusOptions.find((item) => item.value === status)?.label ?? '未知状态'
const statusTagType = (status: string) =>
  status === 'CONFIRMED' ? 'success' : status === 'REVERSED' ? 'info' : 'warning'

const loading = ref(false)
const errorMessage = ref('')
const actionErrorMessage = ref('')
const list = ref<ProjectOutsourcingIssueVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectOutsourcingIssuePageReqVO>({ pageNo: 1, pageSize: 10 })
const runLatestListRequest = createLatestRequest()

const normalizePositiveLong = (value: unknown, field: string) => {
  if (typeof value === 'number' && !Number.isSafeInteger(value)) throw new Error(`${field}精度异常，请重新加载`)
  const normalized = String(value ?? '').trim()
  if (!/^[1-9]\d{0,18}$/.test(normalized) ||
      (normalized.length === 19 && normalized > '9223372036854775807')) {
    throw new Error(`${field}必须是有效的正整数`)
  }
  return normalized
}
const normalizeOptionalLong = (value: unknown, field: string) => {
  const normalized = String(value ?? '').trim()
  return normalized ? normalizePositiveLong(value, field) : undefined
}
const buildPageQuery = (): ProjectOutsourcingIssuePageReqVO => ({
  ...queryParams,
  orderId: normalizeOptionalLong(queryParams.orderId, '订单 ID'),
  projectId: normalizeOptionalLong(queryParams.projectId, '项目 ID')
})

const getList = async () => {
  let requestParams: ProjectOutsourcingIssuePageReqVO
  try {
    requestParams = buildPageQuery()
  } catch (error) {
    loading.value = false
    errorMessage.value = error instanceof Error ? error.message : '筛选条件不正确'
    return
  }
  await runLatestListRequest({
    request: ProjectOutsourcingIssueApi.getIssuePage,
    args: [requestParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectOutsourcingIssueVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '外协发料单加载失败，请重试'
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

type IssueDraftItem = ProjectOutsourcingIssueItemReqVO & {
  originalFraction?: { orderItemId: string; quantity: string }
}
type IssueDraftForm = Omit<ProjectOutsourcingIssueCreateReqVO, 'items'> & { id?: string; items: IssueDraftItem[] }

const emptyItem = (): IssueDraftItem => ({
  orderItemId: '',
  quantity: '',
  sourceWarehouseCode: undefined
})
const emptyForm = (): IssueDraftForm => ({
  issueNo: '',
  orderId: '',
  requestId: generateUUID(),
  remark: '',
  items: [emptyItem()]
})
const formVisible = ref(false)
const formMode = ref<FormMode>('create')
const formEditId = ref<string>()
const formLoading = ref(false)
const formSubmitting = ref(false)
const formErrorMessage = ref('')
const formRef = ref<FormInstance>()
const formData = reactive(emptyForm())
const { items: orderItems, loading: orderItemsLoading, error: orderItemsError,
  reload: reloadOrderItems, label: orderItemLabel, fractionalIds, fractionalState } = useIssueOrderItems(() => formData.orderId)
const allowsFractionalInput = (item: IssueDraftItem) =>
  fractionalIds.value.has(item.orderItemId) || item.originalFraction?.orderItemId === item.orderItemId
const needsFractionalCheck = (item: IssueDraftItem) => {
  if (!hasFractionalQuantity(item.quantity) || fractionalIds.value.has(item.orderItemId)) return false
  const original = item.originalFraction
  return !original || original.orderItemId !== item.orderItemId
    || formatQuantityDisplay(item.quantity, '') !== original.quantity
}
const validateRemark: FormItemRule['validator'] = (_rule, value, callback) => {
  try {
    normalizeOutsourcingRemark(String(value ?? ''))
    callback()
  } catch (error) {
    callback(error instanceof Error ? error : new Error('备注不正确'))
  }
}
const formRules: FormRules = {
  issueNo: [{ required: true, message: '请输入发料单号', trigger: 'blur' }],
  orderId: [{ required: true, message: '请选择外协订单', trigger: 'change' }],
  remark: [{ validator: validateRemark, trigger: 'blur' }]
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
    const data = await ProjectOutsourcingIssueApi.getIssue(id)
    if (data.virtualFlow !== true) throw new Error('历史外协单据只读，不能编辑')
    if (data.status !== 'DRAFT') throw new Error('仅草稿发料单可编辑')
    resetFormData({
      id: data.id,
      issueNo: data.issueNo,
      orderId: normalizePositiveLong(data.orderId, '外协订单'),
      requestId: generateUUID(),
      remark: data.remark || '',
      items: (data.items ?? []).map((item) => {
        const orderItemId = normalizePositiveLong(item.orderItemId, '订单明细')
        const quantity = formatQuantityDisplay(item.quantityText ?? item.quantity, '')
        return {
          orderItemId,
          quantity,
          sourceWarehouseCode: undefined,
          originalFraction: hasFractionalQuantity(quantity) ? { orderItemId, quantity } : undefined
        }
      })
    })
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '发料草稿加载失败，请重试'
  } finally {
    formLoading.value = false
  }
}
const fillOrderQuantity = (row: ProjectOutsourcingIssueItemReqVO) => {
  const item = orderItems.value.find((option) => String(option.id) === row.orderItemId)
  row.quantity = formatQuantityDisplay(item?.plannedQuantity, '')
}
const normalizeEnteredQuantity = (row: IssueDraftItem) => {
  if (isPositiveQuantity(row.quantity)) row.quantity = formatQuantityDisplay(row.quantity, '')
}
const addItem = () => formData.items.push(emptyItem())
const removeItem = (index: number) => {
  formData.items.splice(index, 1)
}
const validateItems = () => {
  if (orderItemsLoading.value) return '订单明细正在加载，请稍后保存'
  if (orderItemsError.value) return '请先重新加载订单明细'
  if (formData.items.some((item) => !orderItems.value.some((option) => String(option.id) === item.orderItemId)))
    return '请选择当前订单的送修产品'
  if (!formData.items.length) return '至少添加一条发料明细'
  if (
    formData.items.some(
      (item) =>
        !String(item.orderItemId ?? '').trim() ||
        !isPositiveQuantity(item.quantity)
    )
  )
    return '请选择订单明细并填写大于 0 的发料数量'
  if (formData.items.some(needsFractionalCheck)) {
    if (fractionalState.value === 'loading') return '正在核验旧订单的小数记录，请稍后保存'
    if (fractionalState.value !== 'ready') return '旧单小数发料核验失败，请重新加载订单明细'
    return '发料数量须为正整数，旧订单的实际小数除外'
  }
  try {
    formData.items.forEach((item, index) =>
      normalizePositiveLong(item.orderItemId, `第 ${index + 1} 条明细的订单明细 ID`)
    )
  } catch (error) {
    return error instanceof Error ? error.message : '订单明细 ID 不正确'
  }
  return undefined
}
const submitForm = async () => {
  formErrorMessage.value = ''
  try {
    if (!(await formRef.value?.validate())) return
    const itemError = validateItems()
    if (itemError) {
      message.warning(itemError)
      return
    }
    formSubmitting.value = true
    const items = formData.items.map((item, index) => ({
      orderItemId: normalizePositiveLong(
        item.orderItemId,
        `第 ${index + 1} 条明细的订单明细 ID`
      ),
      quantity: formatQuantityDisplay(item.quantity, ''),
      sourceWarehouseCode: undefined
    }))
    const orderId = normalizePositiveLong(formData.orderId, '订单 ID')
    const remark = normalizeOutsourcingRemark(formData.remark)
    if (formMode.value === 'create')
      await ProjectOutsourcingIssueApi.createIssue({
        issueNo: formData.issueNo.trim(),
        orderId,
        requestId: formData.requestId,
        remark,
        items
      })
    else {
      if (!formData.id) throw new Error('缺少发料单 ID')
      await ProjectOutsourcingIssueApi.updateIssue({
        id: formData.id,
        requestId: formData.requestId,
        remark: remark || undefined,
        items
      })
    }
    formVisible.value = false
    message.success('发料草稿已保存')
    await getList()
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '发料草稿保存失败，请重试'
  } finally {
    formSubmitting.value = false
  }
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectOutsourcingIssueVO>()
const reviewRecords = computed(() => {
  const value = detail.value
  if (!value) return []
  const confirmed = value.status === 'CONFIRMED' || value.status === 'REVERSED' || Boolean(value.confirmedBy || value.confirmedAt || value.confirmedByName)
  const records = [{
    key: 'confirm', title: '外协发料确认',
    status: confirmed ? '已确认' : value.status === 'DRAFT' ? '待确认' : '未知状态',
    actorName: value.confirmedByName?.trim() || (value.confirmedBy ? '名称不可用' : undefined), occurredAt: value.confirmedAt,
    reason: (value.confirmReason || '未提供确认意见') as string | undefined, pending: value.status === 'DRAFT' && !confirmed
  }]
  if (value.status === 'REVERSED' || value.reversedBy || value.reversedAt || value.reversedByName) records.push({
    key: 'reverse', title: '外协发料反冲', status: '已反冲',
    actorName: value.reversedByName?.trim() || (value.reversedBy ? '名称不可用' : undefined), occurredAt: value.reversedAt,
    reason: value.reverseReason, pending: false
  })
  return records
})
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: ProjectOutsourcingIssueApi.getIssue,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
      detail.value = undefined
    },
    onSuccess: (data: ProjectOutsourcingIssueVO) => {
      detail.value = data
    },
    onError: () => {
      detailErrorMessage.value = '外协发料详情加载失败，请重试'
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
  if (!detail.value) throw new Error('外协发料详情未加载')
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
const actionTarget = ref<ProjectOutsourcingIssueVO>()
const actionReason = ref('')
const actionRequestId = ref('')
const actionTitle = computed(
  () =>
    ({ delete: '删除发料草稿', confirm: '确认外协发料', reverse: '反冲外协发料' })[actionType.value]
)
const actionHint = computed(
  () =>
    ({
      delete: '删除后草稿及明细不可恢复。',
      confirm: '确认后登记虚拟发出数量，单据不可再编辑，不改变真实库存。',
      reverse: '冲销仅撤回虚拟发出数量，保留原记录，不改变真实库存。'
    })[actionType.value]
)
const openAction = (type: ActionType, row: ProjectOutsourcingIssueVO) => {
  actionErrorMessage.value = ''
  actionType.value = type
  actionTarget.value = row
  actionReason.value = ''
  actionRequestId.value = ''
  actionVisible.value = true
}
const submitAction = async () => {
  if (!actionTarget.value) throw new Error('未选择发料单')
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
    const { id, issueNo } = actionTarget.value
    const requestId = actionRequestId.value || generateUUID()
    actionRequestId.value = requestId
    if (actionType.value === 'delete')
      await ProjectOutsourcingIssueApi.deleteIssue(id, reason, requestId)
    if (actionType.value === 'confirm')
      await ProjectOutsourcingIssueApi.confirmIssue(id, reason, requestId)
    if (actionType.value === 'reverse')
      await ProjectOutsourcingIssueApi.reverseIssue(id, reason, requestId)
    actionRequestId.value = ''
    actionVisible.value = false
    message.success(`发料单 ${issueNo} 操作成功`)
    await getList()
  } catch (error) {
    actionErrorMessage.value =
      error instanceof Error
        ? error.message
        : `发料单 ${actionTarget.value.issueNo} 操作失败，请重试`
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>
