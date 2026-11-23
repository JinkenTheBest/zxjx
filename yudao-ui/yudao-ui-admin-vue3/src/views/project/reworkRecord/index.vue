<template>
  <div class="rework-page">
    <header class="rework-hero">
      <div class="rework-hero__copy">
        <p>QUALITY LOOP · 返工整改闭环</p>
        <div class="rework-hero__title">
          <span aria-hidden="true"><Icon icon="ep:refresh-right" :size="26" /></span>
          <div><h1>返工记录</h1><small>追踪验收异常后的整改轮次、完成事实与复验状态，附件和成本随业务记录完整留痕。</small></div>
        </div>
      </div>
      <div class="rework-hero__context"><span>当前业务域</span><strong>质量异常整改</strong><small>完成返工后进入待复验</small></div>
      <div class="rework-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="rework-flow" aria-label="返工整改流程">
      <span><b>01</b>异常登记</span><span class="is-active"><b>02</b>返工整改</span><span><b>03</b>提交完成</span><span><b>04</b>质量复验</span>
    </nav>

  <ContentWrap class="rework-filter-card" :body-style="{ padding: '20px 22px 5px' }">
    <div class="rework-section-heading">
      <div><span>FILTERS</span><h2>筛选返工记录</h2></div>
    </div>
    <el-form
      ref="queryFormRef"
      class="rework-filter-form -mb-15px"
      :inline="true"
      :model="queryParams"
      label-width="88px"
    >
      <el-form-item label="项目/订单" prop="projectId">
        <ProjectSelect
          v-model="queryParams.projectId"
          class="!w-240px"
          placeholder="请选择或检索项目/订单"
        />
      </el-form-item>
      <el-form-item label="返工单号" prop="reworkNo">
        <el-input
          v-model="queryParams.reworkNo"
          class="!w-220px"
          clearable
          placeholder="请输入返工单号"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="返工状态" prop="status">
        <el-select v-model="queryParams.status" class="!w-180px" clearable placeholder="全部状态">
          <el-option label="待整改" value="pending_rectification" />
          <el-option label="整改中" value="rectifying" />
          <el-option label="待复验" value="pending_recheck" />
          <el-option label="复验合格" value="recheck_qualified" />
          <el-option label="复验不合格" value="recheck_unqualified" />
          <el-option label="已作废" value="voided" />
        </el-select>
      </el-form-item>
      <el-form-item class="rework-filter-form__actions">
        <el-button type="primary" @click="handleQuery">
          <Icon class="mr-5px" icon="ep:search" /> 搜索
        </el-button>
        <el-button @click="resetQuery">
          <Icon class="mr-5px" icon="ep:refresh" /> 重置
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap class="rework-data-card" :body-style="{ padding: '0' }">
    <div class="rework-data-card__header">
      <div><span>REWORK REGISTER</span><h2>返工记录列表</h2></div>
      <div class="rework-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
    </div>
    <section v-if="errorMessage" class="rework-state" role="alert">
      <span><Icon icon="ep:warning" :size="26" /></span>
      <div><strong>返工记录暂时无法加载</strong><p>{{ errorMessage }}</p></div>
      <el-button plain type="primary" @click="getList">重新加载</el-button>
    </section>
    <div v-if="!errorMessage || list.length" class="rework-table-shell">
    <el-table v-loading="loading" class="rework-table" :data="list">
      <el-table-column label="返工单" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">{{ row.displayName || row.reworkNo }}</template>
      </el-table-column>
      <el-table-column align="center" label="项目名称" prop="projectName" width="125"><template #default="{ row }">{{ row.projectName || (row.projectId ? '名称不可用' : '—') }}</template></el-table-column>
      <el-table-column align="center" label="来源验收单号" prop="acceptanceNo" width="145" show-overflow-tooltip><template #default="{ row }">{{ row.acceptanceNo || (row.acceptanceId ? '单号不可用' : '—') }}</template></el-table-column>
      <el-table-column align="center" label="轮次" prop="roundNo" width="80" />
      <el-table-column align="center" label="返工数量" width="110">
        <template #default="{ row }">{{ formatDecimalDisplay(row.reworkQty) }}</template>
      </el-table-column>
      <el-table-column align="center" label="状态" prop="status" width="110">
        <template #default="{ row }">
          <el-tag :type="reworkStatusMeta(row).type" effect="plain">{{ reworkStatusMeta(row).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="返工原因" min-width="180" prop="reason" show-overflow-tooltip />
      <el-table-column label="实际工费合计" width="120" align="right" show-overflow-tooltip>
        <template #default="{ row }">{{ formatTaxMoney(row.costAmount, 2, true) }}</template>
      </el-table-column>
      <el-table-column label="工费日期" prop="feeDate" width="120" show-overflow-tooltip />
      <el-table-column label="返工要求" min-width="180" prop="requirement" show-overflow-tooltip />
      <el-table-column align="center" fixed="right" label="操作" width="180">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
          <el-button v-if="canCorrectCost(row)" v-hasPermi="['project:rework-record:update']" link type="primary" @click="costFormRef?.open(row)">更正工费</el-button>
          <el-button
            v-if="['pending_rectification', 'rectifying'].includes(row.status)"
            v-hasPermi="['project:rework-record:update']"
            :disabled="finishLoading"
            link
            type="primary"
            @click="openFinish(row)"
          >
            完成返工
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div class="rework-empty"><span><Icon icon="ep:refresh-right" :size="30" /></span><strong>当前没有符合条件的返工记录</strong><p>可调整项目、单号或状态筛选条件后重新查询。</p></div>
      </template>
    </el-table>
    </div>
    <div class="rework-pagination"><span>共 {{ total }} 条返工记录</span>
    <Pagination
      v-model:limit="queryParams.pageSize"
      v-model:page="queryParams.pageNo"
      :total="total"
      @pagination="getList"
    />
    </div>
  </ContentWrap>

  <Dialog v-if="!finishTarget || !isCurrentVoided(finishTarget.id)" v-model="finishDialogVisible" class="rework-form-dialog" title="完成返工" width="min(820px, calc(100vw - 24px))" :before-close="closeFinishDialog">
    <div class="rework-form-intro"><span><Icon icon="ep:circle-check" :size="22" /></span><div><strong>先核对工费，再完成返工</strong><p>返工完成后不能新增工费，请确认已登记完整；已有工费仍可按权限更正。</p></div></div>
    <el-alert
      v-if="finishErrorMessage"
      class="mb-16px"
      :closable="false"
      :title="finishErrorMessage"
      show-icon
      type="error"
    />
    <section v-if="finishDialogVisible && finishTarget" class="rework-form-section mb-16px" :inert="finishLoading || undefined">
      <ReworkLaborRecords ref="finishLaborRef" :key="finishTarget.id" :record="finishTarget" @saved="onCostSaved" />
    </section>
    <el-form class="rework-finish-form" label-position="top" :model="finishForm" :disabled="finishLoading">
      <section class="rework-form-section">
        <header><span>01</span><div><h3>完成信息</h3></div></header>
      <el-form-item label="返工单号">
        <el-input :model-value="finishTarget?.displayName || finishTarget?.reworkNo" disabled />
      </el-form-item>
      </section>
      <section class="rework-form-section">
        <header><span>02</span><div><h3>凭证与说明</h3><p>最多上传 5 个返工附件，并记录完成备注。</p></div></header>
      <el-form-item label="返工附件">
        <UploadFile v-model="finishForm.attachmentUrls" :limit="5" />
      </el-form-item>
      <el-form-item label="完成备注">
        <el-input
          v-model="finishForm.remark"
          :maxlength="500"
          :rows="3"
          show-word-limit
          type="textarea"
        />
      </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <div class="rework-form-footer"><span>完成后记录将进入待复验状态</span><div><el-button :disabled="finishLoading || finishLaborRef?.saving" @click="closeFinishDialog(() => { finishDialogVisible = false })">取消</el-button>
      <el-button :loading="finishLoading" type="primary" @click="submitFinish">确认完成</el-button></div></div>
    </template>
  </Dialog>

  <Dialog v-model="detailVisible" class="rework-detail-dialog" title="返工详情" width="min(900px, calc(100vw - 24px))" align-center>
    <div v-loading="detailLoading" class="rework-detail min-h-160px">
      <section v-if="detailErrorMessage" class="rework-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span><div><strong>返工详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试</el-button>
      </section>
      <template v-else-if="detail">
        <div class="rework-detail-title"><span>REWORK DETAIL</span><strong>{{ detail.displayName || detail.reworkNo }}</strong><small>整改、复验与完成凭证</small></div>
        <div class="rework-detail__summary">
          <article><span>当前状态</span><strong>{{ reworkStatusMeta(detail).label }}</strong><small>返工流程状态</small></article>
          <article><span>返工轮次</span><strong>{{ detail.roundNo }}</strong><small>第 {{ detail.roundNo }} 轮整改</small></article>
          <article><span>实际工费合计</span><strong class="rework-detail__amount">{{ formatTaxMoney(detail.costAmount, 2, true) }}</strong></article>
        </div>
        <section class="rework-detail__section">
          <header><Icon icon="ep:document" :size="20" /><h3>基础信息</h3></header>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="返工单号">{{ detail.reworkNo }}</el-descriptions-item>
            <el-descriptions-item label="返工数量">{{ formatDecimalDisplay(detail.reworkQty) }}</el-descriptions-item>
            <el-descriptions-item label="项目名称">{{ detail.projectName || (detail.projectId ? '名称不可用' : '—') }}</el-descriptions-item>
            <el-descriptions-item label="来源验收单号">{{ detail.acceptanceNo || (detail.acceptanceId ? '单号不可用' : '—') }}</el-descriptions-item>
            <el-descriptions-item label="复验验收单号">{{ detail.pendingReinspectionApplicationNo || detail.verifyAcceptanceNo || (detail.verifyAcceptanceId ? '单号不可用' : '—') }}</el-descriptions-item>
            <el-descriptions-item label="状态"><el-tag :type="reworkStatusMeta(detail).type" effect="plain">{{ reworkStatusMeta(detail).label }}</el-tag></el-descriptions-item>
            <el-descriptions-item v-if="detail.pendingReinspection" label="后续办理">{{ detail.pendingReinspectionApplicationId ? '请到「验收申请」按单号查看或检验。' : '复验申请已提交，等待检验人员办理。' }}</el-descriptions-item>
            <el-descriptions-item label="开始时间">{{ displayDateTime(detail.startTime, detail.status === 'pending_rectification' ? '尚未开始' : '未记录开始时间') }}</el-descriptions-item>
            <el-descriptions-item label="完成时间">{{ displayDateTime(detail.finishTime, isReworkPending(detail.status) ? '尚未完成' : '未记录完成时间') }}</el-descriptions-item>
            <template v-if="detail.feeDate">
              <el-descriptions-item label="原单笔工费日期">{{ detail.feeDate }}</el-descriptions-item>
              <el-descriptions-item label="含税原工费（元）"><span class="rework-detail__amount">{{ formatTaxMoney(detail.originalCostAmount ?? detail.costAmount) }}</span></el-descriptions-item>
              <el-descriptions-item label="税率">{{ formatTaxMoney(detail.taxRate ?? 0) }}%</el-descriptions-item>
              <el-descriptions-item label="税后工费（元）"><span class="rework-detail__amount">{{ formatTaxMoney(detail.netCostAmount) }}</span></el-descriptions-item>
            </template>
          </el-descriptions>
        </section>
        <ReworkLaborRecords :record="detail" @saved="onCostSaved" />
        <section class="rework-detail__section">
          <header><Icon icon="ep:warning" :size="20" /><h3>整改要求</h3></header>
          <dl class="rework-detail__prose"><div><dt>返工原因</dt><dd>{{ detail.reason || '-' }}</dd></div><div><dt>返工要求</dt><dd>{{ detail.requirement || '-' }}</dd></div><div><dt>完成备注</dt><dd>{{ detail.remark?.trim() || (isReworkPending(detail.status) ? '尚无完成备注' : '未记录意见') }}</dd></div></dl>
        </section>
        <section class="rework-detail__section">
          <header><Icon icon="ep:paperclip" :size="20" /><h3>返工附件</h3></header>
          <div v-if="detail.attachmentUrls?.length" class="rework-attachments">
            <el-link v-for="(url, index) in detail.attachmentUrls" :key="`${url}-${index}`" :href="url" target="_blank" type="primary"><Icon class="mr-5px" icon="ep:link" />附件 {{ index + 1 }}</el-link>
          </div>
          <p v-else class="rework-detail__empty-copy">暂无返工附件</p>
        </section>
        <section
          v-if="detail.customData && Object.keys(detail.customData).length"
          class="rework-detail__section rework-detail__section--custom-fields"
        >
          <header><Icon icon="ep:set-up" :size="20" /><h3>扩展业务字段</h3></header>
          <div inert aria-label="只读自定义字段">
            <CustomFieldsEditor :model-value="detail.customData" readonly />
          </div>
        </section>
      </template>
    </div>
    <template #footer>
      <div class="rework-detail-footer"><el-button @click="detailVisible = false">关闭</el-button><el-button v-if="detail && ['pending_rectification', 'rectifying'].includes(detail.status)" v-hasPermi="['project:rework-record:update']" type="primary" @click="finishDetail">完成返工</el-button></div>
    </template>
  </Dialog>
  <ReworkCostForm ref="costFormRef" :can-write="canWriteRework" @saved="onCostSaved" />
  </div>
</template>

<style lang="scss" scoped>
.rework-detail__amount { overflow-wrap: anywhere; }
.rework-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.rework-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 28px; margin-bottom: 12px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.rework-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.rework-hero__copy > p, .rework-section-heading span, .rework-data-card__header > div:first-child > span, .rework-detail-title span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.rework-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.rework-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.rework-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.rework-hero__title small { display: block; max-width: 720px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.rework-hero__context { display: grid; flex: 0 0 auto; gap: 2px; padding-left: 18px; border-left: 1px solid var(--ui-border); text-align: right; } .rework-hero__context span, .rework-hero__context small { color: var(--ui-text-secondary); font-size: 11px; } .rework-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.rework-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); } .rework-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); } .rework-hero__trail i:nth-child(1) { left: 0; } .rework-hero__trail i:nth-child(2) { left: 48%; } .rework-hero__trail i:nth-child(3) { right: 0; }
.rework-flow { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin-bottom: 16px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); } .rework-flow span { position: relative; display: flex; min-height: 48px; align-items: center; justify-content: center; gap: 8px; color: var(--ui-text-secondary); font-size: 12px; font-weight: 600; } .rework-flow span:not(:last-child)::after { position: absolute; top: 14px; right: 0; width: 1px; height: 20px; background: var(--ui-border); content: ''; } .rework-flow b { color: var(--ui-text-disabled); font: 700 11px/1 'DIN Alternate', sans-serif; } .rework-flow .is-active { color: var(--ui-gold-700); background: var(--ui-gold-050); box-shadow: inset 0 -2px 0 var(--ui-gold-600); } .rework-flow .is-active b { color: var(--ui-gold-700); }
.rework-filter-card, .rework-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); } .rework-data-card { overflow: hidden; }
.rework-section-heading, .rework-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; } .rework-section-heading { margin-bottom: 18px; } .rework-section-heading h2, .rework-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.rework-filter-form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; } .rework-filter-form__actions { margin-left: auto; }
.rework-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.rework-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); } .rework-result-count span, .rework-result-count small { color: var(--ui-text-secondary); font-size: 11px; } .rework-result-count strong { color: var(--ui-navy-900); font: 700 26px/1 'DIN Alternate', sans-serif; font-variant-numeric: tabular-nums; }
.rework-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); } .rework-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); } .rework-state strong { font-size: 14px; } .rework-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.rework-table-shell { min-width: 0; overflow: hidden; } .rework-page :deep(.rework-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .rework-page :deep(.rework-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.rework-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; } .rework-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .rework-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.rework-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .rework-pagination :deep(.pagination-container) { margin: 0; }
.rework-form-intro { display: flex; align-items: center; gap: 13px; margin-bottom: 16px; padding: 15px; border: 1px solid var(--ui-border); border-left: 3px solid var(--ui-gold-600); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); } .rework-form-intro > span { display: inline-flex; width: 38px; height: 38px; flex: 0 0 38px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-surface); } .rework-form-intro strong { color: var(--ui-navy-900); font-size: 15px; } .rework-form-intro p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.rework-finish-form { display: grid; gap: 14px; } .rework-form-section, .rework-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .rework-form-section > header, .rework-detail__section > header { display: flex; align-items: flex-start; gap: 11px; margin-bottom: 16px; } .rework-form-section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font: 700 12px/1 'DIN Alternate', sans-serif; } .rework-form-section h3, .rework-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .rework-form-section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.rework-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .rework-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .rework-form-footer > div { display: flex; gap: 10px; }
.rework-detail-title { display: grid; gap: 4px; } .rework-detail-title strong { color: var(--ui-navy-950); font-size: 18px; } .rework-detail-title small { color: var(--ui-text-secondary); font-size: 12px; }
.rework-detail { display: grid; gap: 16px; min-width: 0; } .rework-detail .rework-state { margin: 0; } .rework-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .rework-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .rework-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .rework-detail__summary span, .rework-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; } .rework-detail__summary strong { display: block; margin-top: 7px; color: var(--ui-navy-900); font: 700 20px/1.2 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.rework-detail__section > header { align-items: center; color: var(--ui-blue-600); } .rework-detail__section--custom-fields > div { margin-top: 10px; } .rework-detail__section--custom-fields :deep(.custom-field-row) { grid-template-columns: minmax(140px, 0.9fr) minmax(180px, 1.4fr); background: var(--ui-canvas); } .rework-detail__section--custom-fields :deep(.custom-field-add), .rework-detail__section--custom-fields :deep(.custom-field-remove) { display: none; }
.rework-detail__prose { display: grid; gap: 12px; margin: 0; } .rework-detail__prose > div { display: grid; grid-template-columns: 92px minmax(0, 1fr); gap: 12px; } .rework-detail__prose dt { color: var(--ui-text-secondary); font-size: 12px; } .rework-detail__prose dd { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.7; white-space: pre-wrap; }
.rework-attachments { display: flex; flex-wrap: wrap; gap: 12px; } .rework-detail__empty-copy { margin: 0; color: var(--ui-text-secondary); font-size: 12px; } .rework-detail-footer { display: flex; justify-content: flex-end; gap: 10px; }
.rework-page :deep(.el-button:focus-visible), .rework-page :deep(.el-input__wrapper:focus-within), .rework-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 960px) { .rework-page { padding: 0 0 24px; } .rework-hero, .rework-section-heading, .rework-data-card__header, .rework-pagination { align-items: flex-start; flex-direction: column; } .rework-hero__context { padding-left: 0; border-left: 0; text-align: left; } .rework-result-count { padding-left: 0; border-left: 0; } .rework-detail__summary { grid-template-columns: 1fr; } .rework-flow { overflow-x: auto; grid-template-columns: repeat(4, minmax(150px, 1fr)); } }
@media (max-width: 640px) { .rework-state, .rework-form-footer { display: flex; align-items: stretch; flex-direction: column; } .rework-form-footer > div { justify-content: flex-end; } .rework-detail__prose > div { grid-template-columns: 1fr; gap: 4px; } }
@media (prefers-reduced-motion: reduce) { .rework-page *, .rework-page *::before, .rework-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import type { FormInstance } from 'element-plus'
import {
  ProjectReworkRecordApi,
  type ProjectReworkPageReqVO,
  type ProjectReworkRecordVO,
  type ProjectReworkStatus
} from '@/api/project/quality/reworkRecord'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import ReworkCostForm from './ReworkCostForm.vue'
import ReworkLaborRecords from './ReworkLaborRecords.vue'
import { canCorrectCost } from './useReworkCostForm'
import { checkPermi } from '@/utils/permission'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'

defineOptions({ name: 'ProjectReworkRecord' })

type StatusTagType = 'success' | 'warning' | 'danger' | 'info'

type ReworkQueryParams = Omit<ProjectReworkPageReqVO, 'projectId'> & {
  projectId?: string
}

interface ProjectReworkFinishForm {
  attachmentUrls: string[]
  remark: string
}

const message = useMessage()
const costFormRef = ref<InstanceType<typeof ReworkCostForm>>()
const finishLaborRef = ref<InstanceType<typeof ReworkLaborRecords>>()
const onCostSaved = async () => {
  await getList()
  if (detailVisible.value && detailId.value) await loadDetail(detailId.value)
}
const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectReworkRecordVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ReworkQueryParams>({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  reworkNo: undefined,
  status: undefined
})

const statusMap: Record<ProjectReworkStatus, { label: string; type: StatusTagType }> = {
  pending_rectification: { label: '待整改', type: 'warning' },
  rectifying: { label: '整改中', type: 'warning' },
  pending_recheck: { label: '待复验', type: 'info' },
  recheck_qualified: { label: '复验合格', type: 'success' },
  recheck_unqualified: { label: '复验不合格', type: 'danger' },
  voided: { label: '已作废', type: 'info' }
}

const statusMeta = (status: ProjectReworkStatus) => statusMap[status] ?? { label: status ? '未知状态' : '—', type: 'info' as const }
const reworkStatusMeta = (row: ProjectReworkRecordVO): { label: string; type: StatusTagType } => {
  if (!row.pendingReinspection) return statusMeta(row.status)
  const labels = { submitted: '复验待检验', processing: '复验处理中' }
  return { label: row.pendingReinspectionApplicationStatus ? labels[row.pendingReinspectionApplicationStatus] : '复验已提交', type: 'warning' }
}
const displayDateTime = (value: unknown, emptyText = '—') => value == null || value === '' ? emptyText : formatDisplayDateTime(value, '日期异常')
const isReworkPending = (status: string) => ['pending_rectification', 'rectifying'].includes(status)

const normalizePositiveLong = (value: unknown, fieldName: string) => {
  const normalized = String(value ?? '').trim()
  if (!/^[1-9]\d{0,18}$/.test(normalized)) {
    throw new Error(`${fieldName}必须是有效的正整数`)
  }
  if (
    normalized.length > 19 ||
    (normalized.length === 19 && normalized > '9223372036854775807')
  ) {
    throw new Error(`${fieldName}超出允许范围，请输入有效的正整数`)
  }
  return normalized
}
const normalizeOptionalLong = (value: unknown, fieldName: string) => {
  const normalized = String(value ?? '').trim()
  return normalized ? normalizePositiveLong(normalized, fieldName) : undefined
}
const buildPageQuery = (): ProjectReworkPageReqVO => ({
  ...queryParams,
  reworkNo: queryParams.reworkNo?.trim() || undefined,
  projectId: normalizeOptionalLong(queryParams.projectId, '项目/订单')
})

const getList = async () => {
  let requestParams: ProjectReworkPageReqVO
  try {
    requestParams = buildPageQuery()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '筛选条件不正确'
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectReworkRecordApi.getReworkPage(requestParams)
    list.value = data.list
    total.value = data.total
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '返工记录加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const finishDialogVisible = ref(false)
const finishLoading = ref(false)
const finishErrorMessage = ref('')
const finishTarget = ref<ProjectReworkRecordVO>()
const finishForm = reactive<ProjectReworkFinishForm>({
  attachmentUrls: [],
  remark: ''
})

const isCurrentVoided = (id: string) => [
  list.value.find(row => String(row.id) === String(id))?.status,
  detail.value && String(detail.value.id) === String(id) ? detail.value.status : undefined,
  finishTarget.value && String(finishTarget.value.id) === String(id) ? finishTarget.value.status : undefined
].includes('voided')
const canWriteRework = (id: string) => !isCurrentVoided(id)
const canFinishCurrent = (row: ProjectReworkRecordVO) => {
  const current = list.value.find(item => String(item.id) === String(row.id)) || (detail.value && String(detail.value.id) === String(row.id) ? detail.value : row)
  return isReworkPending(current.status) && !isCurrentVoided(row.id)
}

const openFinish = (row: ProjectReworkRecordVO) => {
  if (finishLoading.value || !canFinishCurrent(row)) return
  finishTarget.value = row
  finishErrorMessage.value = ''
  Object.assign(finishForm, { attachmentUrls: [], remark: '' })
  finishDialogVisible.value = true
}
const closeFinishDialog = (done: () => void) => {
  if (!finishLoading.value && !finishLaborRef.value?.saving) done()
}

const submitFinish = async () => {
  if (!finishTarget.value || finishLoading.value) return
  if (!canFinishCurrent(finishTarget.value)) { finishErrorMessage.value = '返工完成失败：当前返工已不允许完成，已作废返工仅可查看'; return }
  const blocker = finishLaborRef.value?.completionBlocker() ?? '工费明细尚未就绪，请稍后重试'
  if (blocker) { finishErrorMessage.value = `返工完成：${blocker}`; return }
  finishLoading.value = true
  finishErrorMessage.value = ''
  try {
    const confirmedByUser = await confirmProjectAction(
      (content) => message.confirm(content),
      `返工完成后不能新增工费，请确认已登记完整。已有工费仍可按权限更正。是否确认完成返工单 ${finishTarget.value.displayName || finishTarget.value.reworkNo} 并进入待复验？`
    )
    if (!confirmedByUser) return
    if (!finishTarget.value || !canFinishCurrent(finishTarget.value)) throw new Error('返工完成失败：当前状态不允许完成，请刷新后重试')
    const latestBlocker = finishLaborRef.value?.completionBlocker() ?? '工费明细尚未就绪，请稍后重试'
    if (latestBlocker) throw new Error(`返工完成：${latestBlocker}`)
    const confirmed = await ProjectReworkRecordApi.finishRework(finishTarget.value.id, {
      attachmentUrls: [...(finishForm.attachmentUrls ?? [])],
      customData: finishTarget.value.customData,
      remark: finishForm.remark?.trim()
    })
    if (confirmed !== true) throw new Error('返工完成失败：服务未确认完成成功，请核对后重试')
    message.success('返工已完成，等待复验')
    finishDialogVisible.value = false
    await getList()
  } catch (error) {
    finishErrorMessage.value = error instanceof Error ? error.message : '完成返工失败，请重试'
  } finally {
    finishLoading.value = false
  }
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectReworkRecordVO>()
let detailRequestId = 0
const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  detailLoading.value = true; detailErrorMessage.value = ''; detail.value = undefined
  try {
    const result = await ProjectReworkRecordApi.getRework(id)
    if (requestId === detailRequestId) detail.value = result
  } catch (error) {
    if (requestId === detailRequestId) detailErrorMessage.value = getBusinessErrorMessage(error, '返工详情加载')
  } finally {
    if (requestId === detailRequestId) detailLoading.value = false
  }
}
const openDetail = (id: string) => {
  detailId.value = id
  detailVisible.value = true
  void loadDetail(id)
}
const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}
const finishDetail = () => {
  if (!detail.value) throw new Error('返工详情未加载')
  const row = detail.value
  detailVisible.value = false
  openFinish(row)
}

onMounted(() => {
  const route = useRoute(), sourcePath = route.fullPath
  let stop: (() => void) | undefined
  const activate = () => {
    if (stop || route.fullPath !== sourcePath) return
    stop = watch(() => route.query.sourceReworkId, value => {
      if (route.fullPath !== sourcePath || value == null) return
      detailRequestId++; detail.value = undefined; detailId.value = undefined; detailVisible.value = true; detailErrorMessage.value = ''
      if (!checkPermi(['project:rework-record:query'])) { detailErrorMessage.value = '返工来源查询失败：没有查看权限'; return }
      try {
        if (typeof value !== 'string') throw new Error('来源标识无效')
        openDetail(normalizePositiveLong(value, '来源标识'))
      } catch { detailErrorMessage.value = '返工来源查询失败：来源标识无效' }
    }, { immediate: true })
  }
  const deactivate = () => { stop?.(); stop = undefined; detailRequestId++; detailVisible.value = false; detail.value = undefined; detailLoading.value = false }
  onActivated(activate); onDeactivated(deactivate); onBeforeUnmount(deactivate); activate()
  void getList()
})
watch(detailVisible, visible => { if (!visible) { detailRequestId++; detailLoading.value = false; detail.value = undefined } })
</script>
