<template>
  <div class="cost-apply-page" aria-labelledby="cost-apply-page-title">
    <header class="cost-apply-hero">
      <div class="cost-apply-hero__copy">
        <p>COST CONTROL · 费用流转</p>
        <div class="cost-apply-hero__title">
          <span aria-hidden="true"><Icon icon="ep:money" :size="25" /></span>
          <div>
            <h1 id="cost-apply-page-title">费用申请</h1>
            <small>管理费用草稿、审批版本与成本入账来源。</small>
          </div>
        </div>
      </div>
      <div class="cost-apply-hero__actions">
        <el-button v-if="canConfigureProcess" @click="processSettingsRef?.open()">
          <Icon class="mr-5px" icon="ep:setting" />审批流程设置
        </el-button>
        <el-button
          v-hasPermi="['project:cost-apply:create']"
          type="primary"
          @click="openForm('create')"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增费用申请
        </el-button>
      </div>
      <div class="cost-apply-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="cost-apply-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="cost-apply-section-heading">
        <div><span>FILTERS</span><h2>筛选费用申请</h2></div>
        <p>按申请单、项目、申请主体、费用类型、审批状态或风险等级定位记录</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="cost-apply-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="82px"
        @submit.prevent
      >
        <el-form-item label="申请单号" prop="applyNo">
          <el-input v-model="queryParams.applyNo" class="!w-220px" clearable placeholder="请输入申请单号" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item :error="queryErrors.projectId" label="项目" prop="projectId">
          <ProjectSelect v-model="queryParams.projectId" class="!w-240px" />
        </el-form-item>
        <el-form-item :error="queryErrors.applicantUserId" label="申请人" prop="applicantUserId">
          <FilterUserSelect v-model="queryParams.applicantUserId" class="!w-190px" />
        </el-form-item>
        <el-form-item :error="queryErrors.applicantDeptId" label="申请部门" prop="applicantDeptId">
          <FilterDeptSelect v-model="queryParams.applicantDeptId" class="!w-190px" />
        </el-form-item>
        <el-form-item label="费用类型" prop="costType">
          <el-input v-model="queryParams.costType" class="!w-180px" clearable placeholder="请输入费用类型" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="审批状态" prop="approvalStatus">
          <el-select v-model="queryParams.approvalStatus" class="!w-160px" clearable placeholder="全部状态">
            <el-option v-for="option in approvalStatusOptions" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="AI 风险" prop="aiRiskLevel">
          <el-select v-model="queryParams.aiRiskLevel" class="!w-140px" clearable placeholder="全部风险">
            <el-option label="正常" value="normal" /><el-option label="低" value="low" /><el-option label="中" value="medium" /><el-option label="高" value="high" />
          </el-select>
        </el-form-item>
        <el-form-item class="cost-apply-filter-form__actions">
          <el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="cost-apply-data-card" :body-style="{ padding: '0' }">
      <div class="cost-apply-data-card__header">
        <div><span>APPLICATION REGISTER</span><h2>费用申请列表</h2></div>
        <div class="cost-apply-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>

      <section v-if="errorMessage" class="cost-apply-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>费用申请暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <section v-if="actionErrorMessage" class="cost-apply-state cost-apply-state--action" role="alert">
        <span><Icon icon="ep:circle-close" :size="26" /></span>
        <div><strong>费用操作未完成</strong><p>{{ actionErrorMessage }}</p></div>
        <el-button v-if="lastAction" plain type="primary" @click="retryAction">重试操作</el-button>
      </section>

      <div v-if="!errorMessage || list.length" class="cost-apply-table-shell">
        <el-table v-loading="loading" class="cost-apply-table" :data="list">
          <el-table-column label="申请单号" min-width="170" prop="applyNo" show-overflow-tooltip />
          <el-table-column align="center" label="版本" width="92">
            <template #default="{ row }"><span class="cost-apply-version">V{{ row.versionNo || 1 }}</span><el-tag v-if="row.latestFlag" class="ml-4px" size="small">最新</el-tag></template>
          </el-table-column>
          <el-table-column align="center" label="项目名称" prop="projectName" min-width="150"><template #default="{ row }">{{ formatBusinessName(row.projectName, row.projectId) }}</template></el-table-column>
          <el-table-column label="费用类型" min-width="130" prop="costType" show-overflow-tooltip><template #default="{ row }">{{ formatCostType(row.costType) }}</template></el-table-column>
          <el-table-column align="right" label="金额（元）" prop="amount" width="145" show-overflow-tooltip><template #default="{ row }"><strong class="cost-apply-number">{{ formatAmount(row) }}</strong></template></el-table-column>
          <el-table-column align="center" label="发生日期" prop="occurDate" width="120"><template #default="{ row }">{{ formatDisplayDate(row.occurDate, row.occurDate ? '日期异常' : '—') }}</template></el-table-column>
          <el-table-column align="center" label="审批状态" prop="approvalStatus" width="112"><template #default="{ row }"><el-tag effect="light" :type="getStatusType(row.approvalStatus)">{{ getStatusLabel(row.approvalStatus) }}</el-tag></template></el-table-column>
          <el-table-column align="center" label="AI 风险" prop="aiRiskLevel" width="96"><template #default="{ row }"><el-tag effect="plain" :type="getRiskType(row.aiRiskLevel)">{{ getRiskLabel(row.aiRiskLevel) }}</el-tag></template></el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="350">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.id)">详情/版本</el-button>
              <el-button v-if="canAnalyze(row)" v-hasPermi="['project:ai:analyze']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="primary" @click="executeAiAnalysis(row)">AI 评估</el-button>
              <el-button v-if="hasAction(row, 'EDIT')" v-hasPermi="['project:cost-apply:update']" :disabled="actionLoadingId !== undefined" link type="primary" @click="openForm('update', row.id)">编辑</el-button>
              <el-button v-if="hasAction(row, 'SUBMIT')" v-hasPermi="['project:cost-apply:update']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="success" @click="executeCostAction(row, 'submit')">提交</el-button>
              <el-button v-if="hasAction(row, 'WITHDRAW')" v-hasPermi="['project:cost-apply:update']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="warning" @click="executeCostWithdraw(row)">撤回</el-button>
              <el-button v-if="hasAction(row, 'DELETE')" v-hasPermi="['project:cost-apply:delete']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(row.id)" link type="danger" @click="executeCostAction(row, 'delete')">删除</el-button>
              <el-button v-if="hasAction(row, 'CHANGE')" v-hasPermi="['project:cost-apply:update']" :disabled="actionLoadingId !== undefined" link type="warning" @click="openForm('change', row.id)">变更</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div class="cost-apply-empty"><span><Icon icon="ep:document" :size="30" /></span><strong>当前没有匹配的费用申请</strong><p>可调整筛选条件，或在具备权限时新建费用申请。</p></div>
          </template>
        </el-table>
      </div>
      <div class="cost-apply-pagination"><span>共 {{ total }} 条费用申请</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="cost-apply-drawer" destroy-on-close size="min(780px, 100%)" @closed="clearDetail">
      <template #header><div class="cost-apply-drawer__header"><span>费用申请详情</span><strong>{{ detail?.applyNo || '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading || versionLoading" class="cost-apply-detail">
        <section v-if="detailErrorMessage" class="cost-apply-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>费用详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button v-if="detailId" plain type="primary" @click="retryDetail">重试详情</el-button></section>
        <template v-if="detail">
          <div class="cost-apply-detail__summary">
            <article><span>有效费用金额</span><strong>{{ formatAmount(detail) }}</strong><small>元</small></article>
            <article><span>审批状态</span><strong>{{ getStatusLabel(detail.approvalStatus) }}</strong><small>{{ detail.processInstanceId ? '流程已发起' : '流程未发起' }}</small></article>
            <article><span>当前版本</span><strong>V{{ detail.versionNo || 1 }}</strong><small>{{ detail.latestFlag ? '最新版本' : '历史版本' }}</small></article>
          </div>
          <section class="cost-apply-detail__section">
            <header><Icon icon="ep:document" /><h3>申请信息</h3></header>
            <dl class="cost-apply-detail-grid">
              <div><dt>申请单号</dt><dd>{{ detail.applyNo }}</dd></div>
              <div><dt>项目名称</dt><dd>{{ formatBusinessName(detail.projectName, detail.projectId) }}</dd></div>
              <div><dt>计划审批单号</dt><dd>{{ formatBusinessName(detail.planApprovalNo, detail.planApprovalId) }}</dd></div><div><dt>费用类型</dt><dd>{{ formatCostType(detail.costType) }}</dd></div>
              <div><dt>含税费用金额</dt><dd>{{ formatTaxMoney(detail.amount) }}</dd></div>
              <div><dt>税率</dt><dd>{{ taxRateText(detail.taxRate) }}%</dd></div>
              <div><dt>税后费用金额</dt><dd>{{ formatTaxMoney(detail.netAmount) }}</dd></div>
              <div><dt>申请人</dt><dd>{{ formatBusinessName(detail.applicantUserName, detail.applicantUserId) }}</dd></div><div><dt>申请部门</dt><dd>{{ formatBusinessName(detail.applicantDeptName, detail.applicantDeptId) }}</dd></div>
              <div><dt>发生日期</dt><dd>{{ formatDisplayDate(detail.occurDate, detail.occurDate ? '日期异常' : '—') }}</dd></div><div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(detail.createTime, detail.createTime ? '时间异常' : '—') }}</dd></div>
              <div><dt>AI 风险</dt><dd>{{ getRiskLabel(detail.aiRiskLevel) }} <el-button v-if="!detailSourceReadonly && canAnalyze(detail)" v-hasPermi="['project:ai:analyze']" :disabled="actionLoadingId !== undefined" :loading="actionLoadingId === asLongString(detail.id)" link type="primary" @click="executeAiAnalysis(detail)">AI 评估</el-button></dd></div>
            </dl>
          </section>
          <section class="cost-apply-detail__section">
            <ProjectApprovalTracePanel business-type="cost-apply" :business-id="detail.id" />
          </section>
          <ProjectApplicationApprovalActions
            v-if="!detailSourceReadonly && detail.processInstanceId"
            :application-no="detail.applyNo"
            :process-instance-id="detail.processInstanceId"
            @completed="handleDetailApprovalCompleted"
          />
          <section class="cost-apply-detail__section"><header><Icon icon="ep:chat-line-square" /><h3>费用说明</h3></header><p class="cost-apply-detail__copy">{{ detail.description || '暂无费用说明' }}</p></section>
          <section class="cost-apply-detail__section">
            <header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header>
            <div v-if="detail.customData && Object.keys(detail.customData).length" aria-label="自定义字段（只读）" class="cost-apply-custom-fields-readonly" inert>
              <CustomFieldsEditor :model-value="detail.customData || {}" readonly />
            </div>
            <el-empty v-else :image-size="54" description="暂无自定义字段" />
          </section>
          <section class="cost-apply-detail__section">
            <ProjectAttachmentPanel :biz-id="detail.id" object-code="project_cost_apply" :readonly="detailSourceReadonly" />
          </section>
          <section v-if="!detailSourceReadonly && detail.availableActions?.length" class="cost-apply-detail-actions" aria-label="费用申请操作">
            <span>当前可用操作</span>
            <el-button
              v-if="hasAction(detail, 'SUBMIT')"
              v-hasPermi="['project:cost-apply:update']"
              :disabled="actionLoadingId !== undefined"
              :loading="actionLoadingId === asLongString(detail.id)"
              type="success"
              @click="executeCostAction(detail, 'submit')"
            >
              提交
            </el-button>
            <el-button
              v-if="hasAction(detail, 'EDIT')"
              v-hasPermi="['project:cost-apply:update']"
              :disabled="actionLoadingId !== undefined"
              type="primary"
              @click="openForm('update', detail.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="hasAction(detail, 'DELETE')"
              v-hasPermi="['project:cost-apply:delete']"
              :disabled="actionLoadingId !== undefined"
              :loading="actionLoadingId === asLongString(detail.id)"
              type="danger"
              @click="executeCostAction(detail, 'delete')"
            >
              删除
            </el-button>
            <el-button
              v-if="hasAction(detail, 'WITHDRAW')"
              v-hasPermi="['project:cost-apply:update']"
              :disabled="actionLoadingId !== undefined"
              :loading="actionLoadingId === asLongString(detail.id)"
              type="warning"
              @click="executeCostWithdraw(detail)"
            >
              撤回
            </el-button>
            <el-button
              v-if="hasAction(detail, 'CHANGE')"
              v-hasPermi="['project:cost-apply:update']"
              :disabled="actionLoadingId !== undefined"
              type="warning"
              @click="openForm('change', detail.id)"
            >
              变更版本
            </el-button>
          </section>
          <section v-if="!detailSourceReadonly && actionErrorMessage" class="cost-apply-state cost-apply-state--action" role="alert">
            <span><Icon icon="ep:circle-close" :size="26" /></span>
            <div><strong>费用操作未完成</strong><p>{{ actionErrorMessage }}</p></div>
            <el-button v-if="lastAction" plain type="primary" @click="retryAction">重试操作</el-button>
          </section>
          <ProjectOperationLogPanel :scope="{ type: 'object', projectId: detail.projectId, objectCode: 'project_cost_apply', bizId: detail.id }" />
        </template>
        <section class="cost-apply-detail__section">
          <header><Icon icon="ep:share" /><h3>版本链</h3></header>
          <section v-if="versionErrorMessage" class="cost-apply-state" role="alert"><span><Icon icon="ep:warning" :size="24" /></span><div><strong>版本链暂时无法加载</strong><p>{{ versionErrorMessage }}</p></div><el-button plain size="small" type="primary" @click="retryVersions">重试</el-button></section>
          <el-table v-else :data="versionChain" empty-text="暂无版本记录" size="small">
            <el-table-column label="申请单号" min-width="160" prop="applyNo" show-overflow-tooltip /><el-table-column align="center" label="版本" prop="versionNo" width="72" />
            <el-table-column align="center" label="最新" width="72"><template #default="{ row }">{{ row.latestFlag ? '是' : '否' }}</template></el-table-column>
            <el-table-column align="center" label="审批状态" width="100"><template #default="{ row }">{{ getStatusLabel(row.approvalStatus) }}</template></el-table-column>
            <el-table-column align="right" label="含税金额" width="120" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.amount) }}</template></el-table-column>
            <el-table-column align="right" label="税率" width="110" show-overflow-tooltip><template #default="{ row }">{{ taxRateText(row.taxRate) }}%</template></el-table-column>
            <el-table-column align="right" label="税后金额" width="130" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.netAmount) }}</template></el-table-column>
            <el-table-column align="right" label="版本有效额" width="130" show-overflow-tooltip><template #default="{ row }">{{ formatAmount(row) }}</template></el-table-column>
            <el-table-column align="center" label="创建时间" min-width="168" prop="createTime" :formatter="(row) => formatDisplayDateTime(row.createTime, row.createTime ? '时间异常' : '—')" />
          </el-table>
        </section>
      </div>
    </el-drawer>

    <ApprovalProcessSettings
      ref="processSettingsRef"
      object-code="project_cost_apply"
      object-name="费用申请"
    />
    <CostApplyForm ref="costApplyFormRef" @success="handleFormSuccess" />
  </div>
</template>

<style lang="scss" scoped>
.cost-apply-page, .cost-apply-state, .cost-apply-detail { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.cost-apply-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.cost-apply-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.cost-apply-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.cost-apply-hero__copy > p, .cost-apply-section-heading span, .cost-apply-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.cost-apply-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.cost-apply-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.cost-apply-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.cost-apply-hero__title small { display: block; max-width: 680px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.cost-apply-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.cost-apply-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.cost-apply-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.cost-apply-hero__trail i:nth-child(1) { left: 0; } .cost-apply-hero__trail i:nth-child(2) { left: 48%; } .cost-apply-hero__trail i:nth-child(3) { right: 0; }
.cost-apply-filter-card, .cost-apply-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.cost-apply-data-card { overflow: hidden; }
.cost-apply-section-heading, .cost-apply-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.cost-apply-section-heading { margin-bottom: 18px; }
.cost-apply-section-heading h2, .cost-apply-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.cost-apply-section-heading p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.cost-apply-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; }
.cost-apply-filter-form__actions { margin-left: auto; }
.cost-apply-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.cost-apply-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.cost-apply-result-count span, .cost-apply-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.cost-apply-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; }
.cost-apply-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.cost-apply-state--action { border-left-color: var(--ui-warning); }
.cost-apply-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.cost-apply-state strong { color: var(--ui-text); font-size: 14px; } .cost-apply-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.cost-apply-table-shell { min-width: 0; overflow: hidden; }
.cost-apply-page :deep(.cost-apply-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.cost-apply-page :deep(.cost-apply-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.cost-apply-number, .cost-apply-version, .cost-apply-detail-grid dd { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.cost-apply-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.cost-apply-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.cost-apply-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.cost-apply-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.cost-apply-pagination :deep(.pagination-container) { margin: 0; }
.cost-apply-drawer__header { display: grid; gap: 4px; } .cost-apply-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; } .cost-apply-drawer__header strong { color: var(--ui-navy-950); font-size: 18px; }
.cost-apply-detail { display: grid; gap: 16px; min-width: 0; }
.cost-apply-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.cost-apply-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.cost-apply-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.cost-apply-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; } .cost-apply-detail__summary strong { min-width: 0; color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 20px; overflow-wrap: anywhere; } .cost-apply-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; overflow-wrap: anywhere; }
.cost-apply-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.cost-apply-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.cost-apply-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.cost-apply-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }
.cost-apply-detail-grid > div { display: grid; grid-template-columns: 120px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.cost-apply-detail-grid dt, .cost-apply-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.cost-apply-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .cost-apply-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.cost-apply-custom-fields-readonly { min-width: 0; }
.cost-apply-custom-fields-readonly :deep(.custom-field-add), .cost-apply-custom-fields-readonly :deep(.custom-field-remove) { display: none; }
.cost-apply-custom-fields-readonly :deep(.custom-field-row) { grid-template-columns: minmax(160px, .9fr) minmax(220px, 1.4fr); }
.cost-apply-detail-actions { display: flex; align-items: center; justify-content: flex-end; gap: 10px; padding: 14px 16px; border: 1px solid var(--ui-border); border-left: 3px solid var(--ui-gold-600); border-radius: var(--ui-radius-md); background: var(--ui-gold-050); }
.cost-apply-detail-actions > span { margin-right: auto; color: var(--ui-gold-700); font-size: 12px; font-weight: 700; }
.cost-apply-detail__copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.cost-apply-page :deep(.el-button:focus-visible), .cost-apply-page :deep(.el-input__wrapper:focus-within), .cost-apply-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .cost-apply-page { padding: 0 0 24px; } }
@media (max-width: 960px) { .cost-apply-hero, .cost-apply-section-heading, .cost-apply-data-card__header, .cost-apply-pagination { align-items: flex-start; flex-direction: column; } .cost-apply-hero__actions { width: 100%; justify-content: space-between; } .cost-apply-result-count { padding-left: 0; border-left: 0; } }
@media (max-width: 767px) { .cost-apply-hero__actions, .cost-apply-detail-actions { align-items: stretch; flex-direction: column; } .cost-apply-state { display: flex; align-items: stretch; flex-direction: column; } .cost-apply-detail__summary, .cost-apply-detail-grid { grid-template-columns: 1fr; } .cost-apply-detail-grid > div { grid-template-columns: 1fr; gap: 5px; } .cost-apply-detail-actions > span { margin-right: 0; } }
@media (prefers-reduced-motion: reduce) { .cost-apply-page *, .cost-apply-page *::before, .cost-apply-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { analyzeCostApply } from '@/api/project/ai'
import type { FormInstance } from 'element-plus'
import {
  ProjectCostApplyApi,
  type ProjectCostApplyPageReqVO,
  type ProjectCostApplyVO
} from '@/api/project/costApply'
import { checkPermi } from '@/utils/permission'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ApprovalProcessSettings from '@/views/project/shared/ApprovalProcessSettings.vue'
import ProjectApplicationApprovalActions from '@/views/project/shared/ProjectApplicationApprovalActions.vue'
import ProjectAttachmentPanel from '@/views/project/shared/ProjectAttachmentPanel.vue'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProjectApprovalTracePanel from '@/views/project/shared/ProjectApprovalTracePanel.vue'
import { formatBusinessName, formatCostType } from '@/views/project/shared/businessDisplay'
import { canUseDraftActions, runCostApplyAction } from './costApplyActions.mjs'
import { formatTaxMoney, taxRateText } from '../shared/taxMoney'
import CostApplyForm from './CostApplyForm.vue'
import FilterUserSelect from '@/views/project/shared/FilterUserSelect.vue'
import FilterDeptSelect from '@/views/project/shared/FilterDeptSelect.vue'

defineOptions({ name: 'ProjectCostApply' })

type FormMode = 'create' | 'update' | 'change'
type ActionKind = 'submit' | 'delete'
type QueryParams = Omit<ProjectCostApplyPageReqVO, 'projectId'> & { projectId?: string }
const LONG_MAX = '9223372036854775807'
const COST_APPLY_STATUS_INVALID = 1050200002
const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
const asLongString = (value: unknown) => value == null ? '' : String(value)
const hasAction = (row: ProjectCostApplyVO, action: NonNullable<ProjectCostApplyVO['availableActions']>[number]) =>
  row.availableActions?.includes(action) === true

const message = useMessage()
const processSettingsRef = ref<InstanceType<typeof ApprovalProcessSettings>>()
const canConfigureProcess = computed(() =>
  checkPermi(['project:object-def:create', 'project:object-def:update']))
const approvalStatusOptions = [
  { label: '草稿', value: 'draft' }, { label: '已提交', value: 'submitted' }, { label: '审批中', value: 'processing' },
  { label: '已通过', value: 'approved' }, { label: '已确认', value: 'confirmed' }, { label: '已驳回', value: 'rejected' },
  { label: '已撤回', value: 'withdrawn' }, { label: '已取消', value: 'canceled' }, { label: '已废弃', value: 'superseded' }, { label: '已作废', value: 'voided' }
]
const getStatusLabel = (status: string) => approvalStatusOptions.find((option) => option.value === status)?.label ?? '未知状态'
const getStatusType = (status: string) => status === 'confirmed' || status === 'approved' ? 'success' : status === 'rejected' || status === 'voided' ? 'danger' : status === 'processing' || status === 'submitted' ? 'warning' : 'info'
const riskLabels: Record<string, string> = { normal: '正常', low: '低', medium: '中', high: '高' }
const getRiskLabel = (risk?: string) => riskLabels[risk || ''] || (risk ? '未知风险' : '未评估')
const getRiskType = (risk?: string) => risk === 'high' ? 'danger' : risk === 'medium' ? 'warning' : risk === 'low' || risk === 'normal' ? 'success' : 'info'
const canAnalyze = (row: ProjectCostApplyVO) => !row.aiRiskLevel && !!row.processInstanceId
const formatAmount = (row: ProjectCostApplyVO) =>
  formatTaxMoney(row.effectiveAmount ?? row.netAmount ?? row.amount)

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectCostApplyVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive({ projectId: '', applicantUserId: '', applicantDeptId: '' })
const queryParams = reactive<QueryParams>({ pageNo: 1, pageSize: 10, applyNo: undefined, projectId: undefined, applicantUserId: undefined, applicantDeptId: undefined, costType: undefined, approvalStatus: undefined, aiRiskLevel: undefined })
const runLatestListRequest = createLatestRequest()
const normalizeQueryLong = (field: 'projectId' | 'applicantUserId' | 'applicantDeptId') => { const raw = queryParams[field]; if (!raw?.trim()) { queryParams[field] = undefined; queryErrors[field] = ''; return true }; const normalized = normalizePositiveLong(raw); queryErrors[field] = normalized ? '' : '请输入有效的正整数 ID'; if (normalized) queryParams[field] = normalized; return !!normalized }
const getList = async () => {
  if (!normalizeQueryLong('projectId') || !normalizeQueryLong('applicantUserId') || !normalizeQueryLong('applicantDeptId')) return
  const params: ProjectCostApplyPageReqVO = { ...queryParams }
  await runLatestListRequest({
    request: ProjectCostApplyApi.getCostApplyPage, args: [params],
    onStart: () => { loading.value = true; errorMessage.value = '' },
    onSuccess: (data: PageResult<ProjectCostApplyVO[]>) => { list.value = data.list; total.value = data.total },
    onError: () => { errorMessage.value = '费用申请列表未更新，已保留当前页面数据。请重新加载。' },
    onFinish: () => { loading.value = false }
  })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); Object.assign(queryErrors, { projectId: '', applicantUserId: '', applicantDeptId: '' }); handleQuery() }

const detailDrawerVisible = ref(false)
const detailSourceReadonly = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detail = ref<ProjectCostApplyVO>()
const detailId = ref<string>()
const versionLoading = ref(false)
const versionErrorMessage = ref('')
const versionChain = ref<ProjectCostApplyVO[]>([])
let detailRequestId = 0
let versionRequestId = 0
const runLatestDetailRequest = createLatestRequest()
const runLatestVersionRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  const requestId = ++detailRequestId
  await runLatestDetailRequest({
    request: ProjectCostApplyApi.getCostApply, args: [id],
    onStart: () => { detailLoading.value = true; detailErrorMessage.value = ''; detail.value = undefined },
    onSuccess: (data: ProjectCostApplyVO) => { if (requestId === detailRequestId) detail.value = data },
    onError: () => { if (requestId === detailRequestId) detailErrorMessage.value = '费用申请详情加载失败，请重试详情。' },
    onFinish: () => { if (requestId === detailRequestId) detailLoading.value = false }
  })
}
const loadVersions = async (id: string) => {
  const requestId = ++versionRequestId
  await runLatestVersionRequest({
    request: ProjectCostApplyApi.getCostApplyVersionChain, args: [id],
    onStart: () => { versionLoading.value = true; versionErrorMessage.value = '' },
    onSuccess: (data: ProjectCostApplyVO[]) => { if (requestId === versionRequestId) versionChain.value = data },
    onError: () => { if (requestId === versionRequestId) versionErrorMessage.value = '版本链未加载，请重试。' },
    onFinish: () => { if (requestId === versionRequestId) versionLoading.value = false }
  })
}
const openDetail = async (id: string, sourceReadonly = false) => {
  detailSourceReadonly.value = sourceReadonly
  detailId.value = asLongString(id)
  detail.value = undefined
  versionChain.value = []
  detailDrawerVisible.value = true
  await Promise.all([loadDetail(detailId.value), loadVersions(detailId.value)])
}
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const retryVersions = () => { if (detailId.value) void loadVersions(detailId.value) }
const clearDetail = () => { detailRequestId += 1; versionRequestId += 1; detailLoading.value = false; versionLoading.value = false; detailId.value = undefined; detail.value = undefined; detailErrorMessage.value = ''; versionChain.value = []; versionErrorMessage.value = '' }
const reloadDetailIfOpen = async (id: string) => {
  if (!detailDrawerVisible.value || detailId.value !== id) return
  versionChain.value = []
  await Promise.all([loadDetail(id), loadVersions(id)])
}
const handleFormSuccess = async () => {
  const id = detailId.value
  await Promise.all([getList(), id ? reloadDetailIfOpen(id) : undefined])
}
const handleDetailApprovalCompleted = async () => {
  const id = detailId.value
  await Promise.all([getList(), id ? reloadDetailIfOpen(id) : undefined])
}

const actionLoadingId = ref<string>()
const actionErrorMessage = ref('')
const lastAction = ref<{ row: ProjectCostApplyVO; kind: ActionKind }>()
const syncUpdatedCostApply = async (current: ProjectCostApplyVO) => {
  const rowId = asLongString(current.id)
  lastAction.value = undefined
  list.value = list.value.map((row) => asLongString(row.id) === rowId ? current : row)
  message.info('费用申请状态已更新，请查看最新状态。')
  await Promise.all([getList(), reloadDetailIfOpen(rowId)])
}
const executeAiAnalysis = async (row: ProjectCostApplyVO) => {
  if (actionLoadingId.value !== undefined || !canAnalyze(row) || !checkPermi(['project:ai:analyze'])) return
  const rowId = asLongString(row.id)
  actionLoadingId.value = rowId
  actionErrorMessage.value = ''
  lastAction.value = undefined
  try {
    const result = await analyzeCostApply(rowId)
    if (!result?.riskLevel) throw new Error('AI 评估未返回风险结果，请重试。')
    await Promise.all([getList(), reloadDetailIfOpen(rowId)])
    message.success(`AI 评估完成：${getRiskLabel(result.riskLevel)}`)
  } catch (error) {
    actionErrorMessage.value = `费用申请【${row.applyNo}】AI 评估失败：${error instanceof Error ? error.message : '请求未完成'}。可再次点击“AI 评估”重试。`
  } finally {
    actionLoadingId.value = undefined
  }
}
const executeCostAction = async (row: ProjectCostApplyVO, kind: ActionKind) => {
  if (actionLoadingId.value !== undefined) return
  const rowId = asLongString(row.id)
  actionLoadingId.value = rowId; actionErrorMessage.value = ''; lastAction.value = { row, kind }
  try {
    const current = await ProjectCostApplyApi.getCostApply(rowId)
    if (!canUseDraftActions(current)) {
      if (!Array.isArray(current.availableActions)) throw new Error('费用申请详情未返回可用操作，请刷新后核对。')
      await syncUpdatedCostApply(current)
      return
    }
    const performed = await runCostApplyAction({
      confirm: () => message.confirm(kind === 'submit' ? `确认提交费用申请【${current.applyNo}】吗？提交后将进入审批流程。` : `确认删除费用申请草稿【${current.applyNo}】吗？删除后不可恢复。`),
      request: async () => { const result = kind === 'submit' ? await ProjectCostApplyApi.submitCostApply({ id: rowId }) : await ProjectCostApplyApi.deleteCostApply(rowId); if (result !== true) throw new Error(kind === 'submit' ? '费用申请提交未成功' : '费用申请草稿删除未成功'); return result },
      onSuccess: async () => {
        lastAction.value = undefined
        message.success(kind === 'submit' ? '费用申请提交成功' : '费用申请草稿删除成功')
        if (kind === 'delete' && detailDrawerVisible.value && detailId.value === rowId) {
          detailDrawerVisible.value = false
          clearDetail()
        }
        await Promise.all([getList(), kind === 'submit' ? reloadDetailIfOpen(rowId) : undefined])
      }
    })
    if (performed) lastAction.value = undefined
  } catch (error) {
    actionErrorMessage.value = error instanceof Error ? error.message : `${kind === 'submit' ? '提交' : '删除'}失败，页面数据已保留。`
    if (kind !== 'submit' || !(error instanceof Error) || !('code' in error)
      || error.code !== COST_APPLY_STATUS_INVALID) return

    let latest: ProjectCostApplyVO
    try {
      latest = await ProjectCostApplyApi.getCostApply(rowId, true)
    } catch (readError) {
      const reason = readError instanceof Error ? readError.message : '请求未完成'
      actionErrorMessage.value += `。读取最新状态失败：${reason}`
      return
    }
    if (Array.isArray(latest.availableActions) && !hasAction(latest, 'SUBMIT')) {
      actionErrorMessage.value = ''
      await syncUpdatedCostApply(latest)
    }
  }
  finally { actionLoadingId.value = undefined }
}
const retryAction = () => { if (lastAction.value) void executeCostAction(lastAction.value.row, lastAction.value.kind) }

const executeCostWithdraw = async (row: ProjectCostApplyVO) => {
  if (actionLoadingId.value !== undefined) return
  const rowId = asLongString(row.id)
  actionLoadingId.value = rowId
  actionErrorMessage.value = ''
  lastAction.value = undefined
  try {
    const current = await ProjectCostApplyApi.getCostApply(rowId)
    if (!hasAction(current, 'WITHDRAW')) throw new Error('审批节点已处理，当前申请不能撤回')
    const { value } = await message.prompt('请输入撤回原因', `撤回费用申请【${current.applyNo}】`)
    const reason = String(value || '').trim()
    if (!reason) throw new Error('撤回原因不能为空')
    const result = await ProjectCostApplyApi.withdrawCostApply(rowId, reason)
    if (result !== true) throw new Error('费用申请撤回未成功')
    message.success('费用申请已撤回')
    await Promise.all([getList(), reloadDetailIfOpen(rowId)])
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      actionErrorMessage.value = error instanceof Error ? error.message : '费用申请撤回失败，页面数据已保留。'
    }
  } finally {
    actionLoadingId.value = undefined
  }
}

const costApplyFormRef = ref<InstanceType<typeof CostApplyForm>>()
const openForm = (mode: FormMode, id?: string) => {
  void costApplyFormRef.value?.open(mode, id == null ? undefined : asLongString(id))
}

const route = useRoute()
onMounted(() => {
  void getList()
  const source = route.query.sourceCostApplyId
  if (source === undefined) return
  const id = typeof source === 'string' ? normalizePositiveLong(source) : undefined
  if (!checkPermi(['project:cost-apply:query']) || !id) {
    detailSourceReadonly.value = true
    detailDrawerVisible.value = true
    detailErrorMessage.value = id ? '费用来源查询失败：没有查看权限' : '费用来源查询失败：来源标识无效'
    return
  }
  void openDetail(id, true)
})
</script>
