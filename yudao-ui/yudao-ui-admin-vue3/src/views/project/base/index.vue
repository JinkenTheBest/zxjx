<template>
  <div class="project-base-page">
    <header class="project-base-hero">
      <div class="project-base-hero__copy">
        <p>PROJECT REGISTER · 项目经营底账</p>
        <div class="project-base-hero__title">
          <span aria-hidden="true"><Icon icon="ep:briefcase" :size="25" /></span>
          <div>
            <h1>项目台账</h1>
            <small>集中维护项目档案，持续追踪产品、生产进度、项目金额、成本与利润。</small>
          </div>
        </div>
      </div>
      <div class="project-base-hero__actions">
        <el-button
          data-test="project-create"
          v-hasPermi="['project:base:create']"
          type="primary"
          @click="openCreateDialog"
        >
          <Icon class="mr-5px" icon="ep:plus" />新建项目
        </el-button>
      </div>
      <div class="project-base-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="project-base-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="project-base-section-heading">
        <div><span>FILTERS</span><h2>筛选项目</h2></div>
        <p>按编号、名称、客户或业务状态定位项目档案</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="project-base-filter-form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="80px"
      >
        <el-form-item label="项目编号" prop="projectCode">
          <el-input v-model="queryParams.projectCode" class="!w-220px" clearable placeholder="请输入项目编号" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="项目名称" prop="projectName">
          <el-input v-model="queryParams.projectName" class="!w-220px" clearable placeholder="请输入项目名称" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="客户名称" prop="customerName">
          <el-input v-model="queryParams.customerName" class="!w-220px" clearable placeholder="请输入客户名称" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="项目状态" prop="status">
          <el-select v-model="queryParams.status" class="!w-180px" clearable placeholder="全部状态">
            <el-option v-for="option in projectStatusOptions" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
        </el-form-item>
        <el-form-item class="project-base-filter-form__actions">
          <el-button data-test="project-query" type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button data-test="project-reset" @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="project-base-data-card" :body-style="{ padding: '0' }">
      <div class="project-base-data-card__header">
        <div><span>PROJECT PORTFOLIO</span><h2>项目档案列表</h2></div>
        <div class="project-base-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>
      <section v-if="errorMessage" class="project-base-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>项目列表暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button data-test="project-list-retry" plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <div v-if="!errorMessage || list.length" class="project-base-table-shell">
        <el-table v-loading="loading" class="project-base-table" :data="list">
          <el-table-column label="项目编号" min-width="150" prop="projectCode" show-overflow-tooltip />
          <el-table-column label="项目名称" min-width="180" prop="projectName" show-overflow-tooltip />
          <el-table-column label="客户名称" min-width="160" prop="customerName" show-overflow-tooltip><template #default="{ row }"><el-button v-if="row.customerId && canViewCustomer" link type="primary" @click="openCustomer(row.customerId)">{{ row.customerName }}</el-button><span v-else>{{ row.customerName }}</span></template></el-table-column>
          <el-table-column label="产品" min-width="150" prop="productName" show-overflow-tooltip />
          <el-table-column align="right" label="数量" prop="productQty" width="118">
            <template #default="{ row }"><strong class="project-base-number">{{ formatDecimalDisplay(row.productQty) }}</strong> {{ row.productUnit || '' }}</template>
          </el-table-column>
          <el-table-column align="right" label="验收合格数量" prop="acceptedQualifiedQty" width="140">
            <template #default="{ row }"><strong class="project-base-number">{{ formatDecimalDisplay(row.acceptedQualifiedQty, '—') }}</strong> {{ row.productUnit || '' }}</template>
          </el-table-column>
          <el-table-column align="center" label="验收进度" prop="acceptanceProgressPercent" width="110">
            <template #default="{ row }"><strong class="project-base-number">{{ row.acceptanceProgressPercent == null ? '—' : formatDecimalDisplay(row.acceptanceProgressPercent) + '%' }}</strong></template>
          </el-table-column>
          <el-table-column align="center" label="状态" prop="status" width="120">
            <template #default="{ row }"><el-tag effect="light">{{ getProjectStatusLabel(row.status) }}</el-tag></template>
          </el-table-column>
          <el-table-column align="center" label="合同归集状态" prop="contractId" width="140">
            <template #default="{ row }"><el-tag :type="row.contractId ? 'success' : 'info'" effect="light">{{ row.contractId ? '已归集' : '未归集' }}</el-tag></template>
          </el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="150">
            <template #default="{ row }">
              <el-button :data-test="`project-detail-${row.id}`" link type="primary" @click="openDetail(row.id)">详情</el-button>
              <el-button
                v-if="canUpdate"
                :data-test="`project-edit-${row.id}`"
                link
                type="primary"
                v-hasPermi="['project:base:update']"
                @click="openEditDialog(row.id)"
              >编辑</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div class="project-base-empty">
              <span><Icon icon="ep:folder-add" :size="30" /></span>
              <strong>当前还没有项目档案</strong>
              <p>新建首个项目后，可在这里跟踪生产进度、合同、费用和交付情况。</p>
              <el-button v-hasPermi="['project:base:create']" link type="primary" @click="openCreateDialog">新建项目</el-button>
            </div>
          </template>
        </el-table>
      </div>
      <div class="project-base-pagination">
        <span>共 {{ total }} 条项目档案</span>
        <Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" />
      </div>
    </ContentWrap>

    <Dialog v-model="detailDialogVisible" title="项目档案详情" width="min(960px, calc(100vw - 32px))" @closed="clearDetail">
      <div v-loading="detailLoading" class="project-base-detail">
        <section v-if="detailErrorMessage" class="project-base-state" role="alert">
          <span><Icon icon="ep:warning" :size="26" /></span>
          <div><strong>项目详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
          <el-button plain type="primary" @click="retryDetail">重试</el-button>
        </section>
        <template v-if="detail">
          <div class="project-base-detail__summary">
            <article><span>有效项目金额</span><strong>{{ formatTaxMoney(detail.effectiveContractAmount ?? detail.netAmount ?? detail.contractAmountText ?? detail.contractAmount) }}</strong><small>元</small></article>
            <article><span>验收进度</span><strong>{{ formatDecimalDisplay(detail.acceptanceProgressPercent, '—') }}%</strong><small>{{ getProjectStatusLabel(detail.status) }}</small></article>
            <article><span>项目利润</span><strong>{{ formatTaxMoney(detail.profitAmount, 2, true) }}</strong><small>毛利率 {{ formatTaxMoneyPercent(detail.profitRate) }} · 项目金额减总成本</small></article>
          </div>
          <section class="project-base-detail__section">
            <header><Icon icon="ep:document" /><h3>项目基础信息</h3></header>
            <dl class="project-base-detail-grid">
              <div><dt>项目编号</dt><dd>{{ detail.projectCode }}</dd></div>
              <div><dt>项目名称</dt><dd>{{ detail.projectName }}</dd></div>
              <div><dt>项目类型</dt><dd>{{ getProjectTypeLabel(detail.projectType) }}</dd></div>
              <div><dt>客户名称</dt><dd><el-button v-if="detail.customerId && canViewCustomer" link type="primary" @click="openCustomer(detail.customerId)">{{ detail.customerName }}</el-button><span v-else>{{ detail.customerName || '-' }}</span></dd></div>
              <div><dt>负责人</dt><dd>{{ formatBusinessName(detail.ownerUserName, detail.ownerUserId) }}</dd></div>
              <div><dt>所属部门</dt><dd>{{ formatBusinessName(detail.ownerDeptName, detail.ownerDeptId) }}</dd></div>
              <div><dt>产品名称</dt><dd>{{ detail.productName || '-' }}</dd></div>
              <div><dt>规格型号</dt><dd>{{ detail.specModel || '-' }}</dd></div>
              <div><dt>产品数量</dt><dd>{{ formatDecimalDisplay(detail.productQty) }} {{ detail.productUnit || '' }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDateTime(detail.createTime) }}</dd></div>
            </dl>
          </section>
          <section class="project-base-detail__section">
            <header><Icon icon="ep:trend-charts" /><h3>经营与计划</h3></header>
            <dl class="project-base-detail-grid">
              <div><dt>总成本</dt><dd>{{ formatTaxMoney(detail.totalCostAmount, 2, true) }}</dd></div>
              <div><dt>含税项目金额</dt><dd>{{ formatTaxMoney(detail.contractAmountText ?? detail.contractAmount) }}</dd></div>
              <div><dt>税率</dt><dd>{{ taxRateText(detail.taxRate) }}%</dd></div>
              <div><dt>税后项目金额</dt><dd>{{ formatTaxMoney(detail.netAmount) }}</dd></div>
              <div><dt>开工日期</dt><dd>{{ formatDate(detail.startDate) }}</dd></div>
              <div><dt>回厂日期</dt><dd>{{ formatDate(detail.returnToFactoryDate) }}</dd></div>
              <div><dt>计划完工</dt><dd>{{ formatDate(detail.planFinishDate) }}</dd></div>
              <div><dt>实际完工</dt><dd>{{ formatDate(detail.finishDate) }}</dd></div>
              <div><dt>项目状态</dt><dd>{{ getProjectStatusLabel(detail.status) }}</dd></div>
            </dl>
          </section>
          <section class="project-base-detail__section">
            <header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header>
            <div class="project-base-custom-fields--readonly" inert>
              <CustomFieldsEditor :model-value="detail.customData || {}" readonly />
            </div>
          </section>
          <section class="project-base-detail__section">
            <header><Icon icon="ep:chat-line-square" /><h3>备注</h3></header>
            <p class="project-base-detail__copy">{{ detail.remark || '暂无备注' }}</p>
          </section>
          <ProjectRepairLabor
            :allow-create="false"
            v-if="detailDialogVisible && detail.projectType === 'REPAIR'"
            :key="detail.id"
            :project-id="detail.id"
            :project-code="detail.projectCode"
            :project-name="detail.projectName"
            @saved="refreshAfterLabor"
          />
          <ProjectExpenseDetails
            v-if="detailDialogVisible"
            :key="`${detail.id}-${laborRefresh}`"
            :project-id="detail.id"
            :total-cost-amount="detail.totalCostAmount"
          />
          <ProjectOperationLogPanel :key="laborRefresh" :scope="{ type: 'project', projectId: detail.id }" />
        </template>
      </div>
    </Dialog>

    <Dialog v-model="createDialogVisible" class="project-base-form-dialog" :title="formTitle" width="min(960px, calc(100vw - 32px))">
      <div class="project-base-form-intro">
        <div><span>{{ formMode === 'create' ? 'NEW PROJECT' : 'PROJECT UPDATE' }}</span><strong>{{ formTitle }}</strong></div>
        <p>系统联动金额和验收进度仅展示，不允许在此手工覆盖。</p>
      </div>
      <section v-if="createErrorMessage" class="project-base-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>项目保存未完成</strong><p>{{ createErrorMessage }}</p></div>
      </section>
      <el-form ref="createFormRef" class="project-base-form" :model="createForm" :rules="createFormRules" label-position="top">
        <section class="project-base-form__section">
          <header><span>01</span><div><h3>基础信息</h3><p>建立项目、客户与产品的基本识别信息。</p></div></header>
          <div class="project-base-form-grid">
            <el-form-item :error="fieldErrors.projectName" label="项目名称" prop="projectName" required>
              <el-input v-model="createForm.projectName" data-field="projectName" maxlength="100" placeholder="请输入项目名称" show-word-limit />
            </el-form-item>
            <el-form-item :error="fieldErrors.projectType" label="项目类型" :prop="isCreating ? 'projectType' : undefined" :required="isCreating">
              <el-select v-if="isCreating" v-model="createForm.projectType" data-field="projectType" placeholder="请选择维修或制作">
                <el-option label="维修" value="REPAIR" /><el-option label="制作" value="PROCESS" />
              </el-select>
              <el-input v-else :model-value="getProjectTypeLabel(createForm.projectType)" readonly title="项目创建后不可修改类型" data-field="projectType" />
            </el-form-item>
            <el-form-item label="客户" prop="customerId" required :error="fieldErrors.customerId">
              <el-select v-model="createForm.customerId" data-field="customerId" filterable clearable :loading="customersLoading" placeholder="请选择客户" class="!w-full">
                <el-option v-for="customer in customerOptions" :key="customer.id" :label="customer.customerName" :value="String(customer.id)" />
              </el-select>
            </el-form-item>
            <el-form-item label="产品名称" prop="productName">
              <el-input v-model="createForm.productName" data-field="productName" maxlength="100" placeholder="请输入产品名称" />
            </el-form-item>
            <el-form-item label="规格型号" prop="specModel">
              <el-input v-model="createForm.specModel" data-field="specModel" maxlength="100" placeholder="请输入规格型号" />
            </el-form-item>
            <div class="project-base-form-grid project-base-form-grid--quantity">
              <el-form-item :error="fieldErrors.productQty" label="产品数量" :prop="isCreating ? 'productQty' : undefined" :required="isCreating">
                <el-input v-if="isCreating" v-model="createForm.productQty" :max="MAX_PRODUCT_QUANTITY" data-field="productQty" inputmode="decimal" placeholder="请输入产品数量" />
                <el-input v-else :model-value="createForm.productQty || '—'" readonly title="项目创建后不可修改产品数量" data-field="productQty" />
              </el-form-item>
              <el-form-item label="单位" prop="productUnit">
                <el-input v-model="createForm.productUnit" data-field="productUnit" maxlength="20" placeholder="台" />
              </el-form-item>
            </div>
          </div>
        </section>

        <section class="project-base-form__section">
          <header><span>02</span><div><h3>计划与合同</h3><p>日期用于跟踪生产进度，项目金额用于计算利润。</p></div></header>
          <div class="project-base-form-grid">
            <el-form-item label="开工日期" prop="startDate">
              <el-date-picker v-model="createForm.startDate" class="!w-100%" type="date" value-format="YYYY-MM-DD" placeholder="请选择开工日期" />
            </el-form-item>
            <el-form-item label="回厂日期" prop="returnToFactoryDate">
              <el-date-picker v-model="createForm.returnToFactoryDate" class="!w-100%" type="date" value-format="YYYY-MM-DD" placeholder="请选择回厂日期（选填）" clearable />
            </el-form-item>
            <el-form-item label="计划完工日期" prop="planFinishDate" :error="projectDateOrderError">
              <el-date-picker v-model="createForm.planFinishDate" class="!w-100%" data-field="planFinishDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择计划完工日期" />
            </el-form-item>
            <TaxMoneyFields v-model:tax-rate="createForm.taxRate" :amount="createForm.contractAmount" :locked="taxRateLocked" :disabled="createSaving" net-label="税后项目金额">
              <el-form-item :error="fieldErrors.contractAmount" label="含税项目金额" prop="contractAmount">
                <el-input v-model="createForm.contractAmount" data-field="contractAmount" inputmode="decimal" placeholder="可留空，最多两位小数" />
              </el-form-item>
            </TaxMoneyFields>
          </div>
          <div v-if="createForm.id" class="project-base-derived-grid" aria-label="系统计算字段">
            <article><span>总成本</span><strong>{{ formatTaxMoney(derivedFields.totalCostAmount, 2, true) }}</strong></article>
            <article><span>项目利润</span><strong>{{ formatTaxMoney(derivedFields.profitAmount, 2, true) }}</strong></article>
            <article><span>毛利率</span><strong>{{ formatTaxMoneyPercent(derivedFields.profitRate) }}</strong></article>
            <article><span>验收进度</span><strong>{{ formatDecimalDisplay(derivedFields.acceptanceProgressPercent, '0') }}%</strong></article>
          </div>
        </section>

        <section class="project-base-form__section">
          <header><span>03</span><div><h3>扩展信息</h3><p>以字段名称和字段内容维护扩展信息。</p></div></header>
          <el-form-item :error="fieldErrors.customData" label="自定义字段" prop="customData">
            <CustomFieldsEditor v-model="createForm.customData" v-model:valid="customFieldsValid" />
          </el-form-item>
          <el-form-item label="备注" prop="remark">
            <el-input v-model="createForm.remark" :rows="3" data-field="remark" maxlength="500" placeholder="填写需要团队关注的补充说明" show-word-limit type="textarea" />
          </el-form-item>
        </section>
      </el-form>
      <template #footer>
        <div class="project-base-form-footer">
          <span>必填项完成后保存；失败时保留当前填写内容。</span>
          <div>
            <el-button :disabled="createSaving" @click="createDialogVisible = false">取消</el-button>
            <el-button data-test="project-submit" :disabled="createSaving" :loading="createSaving" type="primary" @click="submitForm">
              {{ createSaving ? '正在保存' : formMode === 'create' ? '保存项目' : '保存修改' }}
            </el-button>
          </div>
        </div>
      </template>
    </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.project-base-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.project-base-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.project-base-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.project-base-hero__copy > p, .project-base-section-heading span, .project-base-data-card__header > div:first-child > span, .project-base-form-intro span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.project-base-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.project-base-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.project-base-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.project-base-hero__title small { display: block; max-width: 680px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.project-base-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; }
.project-base-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.project-base-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.project-base-hero__trail i:nth-child(1) { left: 0; } .project-base-hero__trail i:nth-child(2) { left: 48%; } .project-base-hero__trail i:nth-child(3) { right: 0; }
.project-base-filter-card, .project-base-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.project-base-data-card { overflow: hidden; }
.project-base-section-heading, .project-base-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.project-base-section-heading { margin-bottom: 18px; }
.project-base-section-heading h2, .project-base-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.project-base-section-heading p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.project-base-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; }
.project-base-filter-form__actions { margin-left: auto; }
.project-base-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.project-base-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.project-base-result-count span, .project-base-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.project-base-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; }
.project-base-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.project-base-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.project-base-state strong { color: var(--ui-text); font-size: 14px; } .project-base-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.project-base-table-shell { min-width: 0; overflow: hidden; }
.project-base-page :deep(.project-base-table .el-table__inner-wrapper) { height: auto; }
.project-base-page :deep(.project-base-table .el-table__body-wrapper) { flex: none; }
.project-base-page :deep(.project-base-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.project-base-page :deep(.project-base-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.project-base-number, .project-base-detail-grid dd, .project-base-derived-grid strong { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.project-base-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; }
.project-base-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.project-base-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.project-base-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.project-base-pagination :deep(.pagination-container) { margin: 0; }
.project-base-detail { display: grid; gap: 16px; min-width: 0; }
.project-base-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.project-base-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.project-base-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.project-base-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; }
.project-base-detail__summary strong { min-width: 0; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 22px; overflow-wrap: anywhere; }
.project-base-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.project-base-detail__section, .project-base-form__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.project-base-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.project-base-detail__section h3, .project-base-form__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.project-base-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }
.project-base-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.project-base-detail-grid dt, .project-base-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.project-base-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .project-base-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.project-base-detail__copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.project-base-custom-fields--readonly { pointer-events: none; }
.project-base-custom-fields--readonly :deep(.custom-field-add), .project-base-custom-fields--readonly :deep(.custom-field-remove) { display: none; }
.project-base-form-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.project-base-form-intro strong { display: block; margin-top: 5px; color: var(--ui-navy-950); font-size: 18px; }
.project-base-form-intro p { max-width: 520px; margin: 0; color: var(--ui-text-secondary); font-size: 12px; text-align: right; }
.project-base-form { display: grid; gap: 16px; }
.project-base-form__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.project-base-form__section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.project-base-form__section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.project-base-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 18px; }
.project-base-form-grid--quantity { grid-template-columns: 2fr 1fr; gap: 0 12px; }
.project-base-form :deep(.el-form-item) { margin-bottom: 16px; }
.project-base-derived-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; margin-top: 4px; }
.project-base-derived-grid article { padding: 13px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.project-base-derived-grid span { display: block; color: var(--ui-text-secondary); font-size: 11px; } .project-base-derived-grid strong { display: block; margin-top: 5px; color: var(--ui-navy-900); font-size: 16px; overflow-wrap: anywhere; }
.project-base-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.project-base-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .project-base-form-footer > div { display: flex; gap: 10px; }
:deep(.project-base-form-dialog .el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid var(--ui-border); background: rgb(255 255 255 / 96%); backdrop-filter: blur(8px); }
.project-base-page :deep(.el-button:focus-visible), .project-base-page :deep(.el-input__wrapper:focus-within), .project-base-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .project-base-page { padding: 0 0 24px; } .project-base-derived-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 960px) { .project-base-hero, .project-base-section-heading, .project-base-data-card__header, .project-base-pagination, .project-base-form-intro { align-items: flex-start; flex-direction: column; } .project-base-hero__actions { width: 100%; justify-content: space-between; } .project-base-result-count { padding-left: 0; border-left: 0; } .project-base-form-intro p { text-align: left; } }
@media (max-width: 767px) { .project-base-hero__actions, .project-base-form-footer { align-items: stretch; flex-direction: column; } .project-base-state { display: flex; align-items: stretch; flex-direction: column; } .project-base-detail__summary, .project-base-detail-grid, .project-base-form-grid, .project-base-derived-grid { grid-template-columns: 1fr; } .project-base-detail-grid > div { grid-template-columns: 1fr; gap: 5px; } .project-base-form-footer > div { justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .project-base-page *, .project-base-page *::before, .project-base-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import TaxMoneyFields from '../shared/TaxMoneyFields.vue'
import { formatTaxMoney, formatTaxMoneyPercent, isTaxRateLocked, taxRateError, taxRateText } from '../shared/taxMoney'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName } from '@/views/project/shared/businessDisplay'
import type { FormInstance } from 'element-plus'
import axios from 'axios'
import { ProjectCustomerApi, type ProjectCustomerSimpleVO } from '@/api/project/customer'
import {
  ProjectBaseApi,
  type ProjectBaseCreateReqVO,
  type ProjectBasePageReqVO,
  type ProjectBaseUpdateReqVO,
  type ProjectBaseVO
} from '@/api/project/base'
import { checkPermi } from '@/utils/permission'
import { useRoute, useRouter } from 'vue-router'
import { watch } from 'vue'
import { projectStatusOptions, getProjectStatusLabel, getProjectTypeLabel } from '@/views/project/shared/projectDisplay'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import ProjectOperationLogPanel from '@/views/project/shared/ProjectOperationLogPanel.vue'
import ProjectExpenseDetails from './ProjectExpenseDetails.vue'
import ProjectRepairLabor from './ProjectRepairLabor.vue'

defineOptions({ name: 'ProjectBase' })

const route = useRoute()
const router = useRouter()
const canViewCustomer = computed(() => checkPermi(['project:customer:query']))
const openCustomer = (id: string) => router.push({ path: '/project/customer', query: { customerId: String(id) } })
const message = useMessage()
const canUpdate = computed(() => checkPermi(['project:base:update']))
const MAX_PRODUCT_QUANTITY = 99_999_999_999_999
const toFormString = (value: unknown) => value == null ? '' : String(value)
const formatDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '—' : '日期异常')
const formatDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '—' : '日期异常')

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectBaseVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectBasePageReqVO>({
  pageNo: 1,
  pageSize: 10,
  projectCode: undefined,
  projectName: undefined,
  customerName: undefined,
  status: undefined
})
const runLatestListRequest = createLatestRequest()

const createDialogVisible = ref(false)
const createSaving = ref(false)
const createErrorMessage = ref('')
const createFormRef = ref<FormInstance>()
const customerOptions = ref<ProjectCustomerSimpleVO[]>([])
const customersLoading = ref(false)
const loadCustomers = async () => {
  customersLoading.value = true
  try {
    customerOptions.value = await ProjectCustomerApi.getCustomerSimpleList()
  } catch (error) {
    customerOptions.value = []
    createErrorMessage.value = axios.isAxiosError(error)
      ? error.response
        ? '项目客户选择加载失败：服务请求异常，请稍后重试'
        : '项目客户选择加载失败：网络异常，请检查连接后重试'
      : error instanceof Error ? error.message : '项目客户选择加载失败，请重试'
  } finally {
    customersLoading.value = false
  }
}

type ProjectBaseFormMode = 'create' | 'update'
interface ProjectBaseFormData {
  id?: string
  projectName: string
  projectType?: 'REPAIR' | 'PROCESS'
  customerId: string
  productName: string
  specModel: string
  productQty: string
  productUnit: string
  startDate?: string
  returnToFactoryDate?: string | null
  planFinishDate?: string
  contractAmount: string
  taxRate: string
  customData: Record<string, unknown>
  remark: string
}
const formMode = ref<ProjectBaseFormMode>('create')
const isCreating = computed(() => formMode.value === 'create')
const formTitle = computed(() => isCreating.value ? '新建项目' : '编辑项目')
const customFieldsValid = ref(true)
const taxRateLocked = ref(false)
const fieldErrors = reactive({ projectName: '', projectType: '', customerId: '', productQty: '', contractAmount: '', customData: '' })
const createForm = reactive<ProjectBaseFormData>({
  projectName: '', projectType: undefined, customerId: '', productName: '', specModel: '',
  productQty: '1', productUnit: '台', startDate: undefined, returnToFactoryDate: null, planFinishDate: undefined,
  contractAmount: '', taxRate: '0', customData: {}, remark: ''
})
const originalProjectDates = ref<Pick<ProjectBaseFormData, 'startDate' | 'planFinishDate'>>({})
const projectDateOrderError = computed(() => {
  const original = originalProjectDates.value
  const startDate = createForm.startDate || original.startDate
  const planFinishDate = createForm.planFinishDate || original.planFinishDate
  if (!startDate || !planFinishDate) return ''
  if (startDate === original.startDate && planFinishDate === original.planFinishDate) return ''
  return planFinishDate < startDate ? '计划完工日期不能早于开工日期' : ''
})
const createFormRules = {
  projectName: [{ required: true, message: '请输入项目名称', trigger: 'blur' }],
  projectType: [{ required: true, message: '请选择项目类型', trigger: 'change' }],
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  productQty: [{ required: true, message: '请输入产品数量', trigger: 'blur' }]
}
const derivedFields = reactive({ totalCostAmount: '', profitAmount: '', profitRate: '', acceptanceProgressPercent: '' })

const resetCreateForm = () => {
  originalProjectDates.value = {}
  Object.assign(createForm, {
    id: undefined, projectName: '', projectType: undefined, customerId: '', productName: '',
    specModel: '', productQty: isCreating.value ? '1' : '', productUnit: '台', startDate: undefined, returnToFactoryDate: null, planFinishDate: undefined,
    contractAmount: '', taxRate: '0', customData: {}, remark: ''
  })
  taxRateLocked.value = false
  customFieldsValid.value = true
  Object.assign(fieldErrors, { projectName: '', projectType: '', customerId: '', productQty: '', contractAmount: '', customData: '' })
  Object.assign(derivedFields, { totalCostAmount: '', profitAmount: '', profitRate: '', acceptanceProgressPercent: '' })
  createErrorMessage.value = ''
}

const openCreateDialog = async () => {
  formMode.value = 'create'
  resetCreateForm()
  createDialogVisible.value = true
  await nextTick()
  createFormRef.value?.clearValidate()
  await loadCustomers()
}

const openEditDialog = async (id: string) => {
  formMode.value = 'update'
  resetCreateForm()
  createDialogVisible.value = true
  createSaving.value = true
  try {
    const [data] = await Promise.all([ProjectBaseApi.getProject(id), loadCustomers()])
    const contractAmount = toFormString(data.contractAmountText ?? data.contractAmount).trim()
    originalProjectDates.value = {
      startDate: formatDisplayDate(data.startDate, '') || undefined,
      planFinishDate: formatDisplayDate(data.planFinishDate, '') || undefined
    }
    Object.assign(createForm, {
      id: data.id, projectName: data.projectName || '', projectType: data.projectType ?? undefined,
      customerId: data.customerId == null ? '' : String(data.customerId), productName: data.productName || '', specModel: data.specModel || '',
      productQty: toFormString(data.productQty), productUnit: data.productUnit || '',
      ...originalProjectDates.value,
      contractAmount, taxRate: taxRateText(data.taxRate),
      returnToFactoryDate: formatDisplayDate(data.returnToFactoryDate, '') || null,
      customData: data.customData ? { ...data.customData } : {}, remark: data.remark || ''
    })
    taxRateLocked.value = isTaxRateLocked(data.taxRate)
    Object.assign(derivedFields, {
      totalCostAmount: toFormString(data.totalCostAmount), profitAmount: toFormString(data.profitAmount),
      profitRate: toFormString(data.profitRate), acceptanceProgressPercent: data.acceptanceProgressPercent || ''
    })
  } catch (error) {
    createErrorMessage.value = error instanceof Error ? error.message : '项目详情加载失败，请重试'
  } finally {
    createSaving.value = false
  }
}

const isDecimalWithinLimit = (value: unknown, maxIntegerDigits: number, maxFractionDigits: number, allowZero = false) => {
  const normalized = toFormString(value).trim()
  const pattern = new RegExp(`^(?:0|[1-9]\\d{0,${maxIntegerDigits - 1}})(?:\\.\\d{1,${maxFractionDigits}})?$`)
  if (!pattern.test(normalized)) return false
  return allowZero || /[1-9]/.test(normalized)
}

const validateForm = () => {
  createErrorMessage.value = ''
  Object.assign(fieldErrors, { projectName: '', projectType: '', customerId: '', productQty: '', contractAmount: '', customData: '' })
  if (!createForm.projectName.trim()) fieldErrors.projectName = '请填写项目名称'
  if (!createForm.customerId) fieldErrors.customerId = '请选择客户'
  if (isCreating.value && !createForm.projectType) fieldErrors.projectType = '请选择项目类型（维修或制作）'
  if (isCreating.value && !isDecimalWithinLimit(createForm.productQty, 14, 4)) fieldErrors.productQty = '产品数量必须是大于 0 且最多 4 位小数的正数；产品数量不能超过 99,999,999,999,999'
  const contractAmount = toFormString(createForm.contractAmount).trim()
  if (contractAmount && !isDecimalWithinLimit(contractAmount, 16, 2, true)) fieldErrors.contractAmount = '项目金额不能小于 0，最多 16 位整数和 2 位小数'
  if (!customFieldsValid.value) fieldErrors.customData = '请先修正自定义字段中的空名称或重复名称'
  const errors = Object.entries({ ...fieldErrors, planFinishDate: projectDateOrderError.value }).filter(([, error]) => error)
  if (errors.length === 0) {
    if (!taxRateError(createForm.taxRate)) return true
    createFormRef.value?.scrollToField('contractAmount')
    return false
  }
  createErrorMessage.value = errors.map(([, error]) => error).join('；')
  createFormRef.value?.scrollToField(errors[0][0])
  return false
}

const submitForm = async () => {
  if (createSaving.value || !validateForm()) return
  const contractAmount = toFormString(createForm.contractAmount).trim()
  const payload: Omit<ProjectBaseCreateReqVO, 'projectType' | 'productQty'> = {
    projectName: createForm.projectName.trim(), customerId: createForm.customerId,
    productName: createForm.productName.trim() || undefined, specModel: createForm.specModel.trim() || undefined,
    productUnit: createForm.productUnit.trim() || undefined, status: 'opened',
    startDate: createForm.startDate || undefined, planFinishDate: createForm.planFinishDate || undefined,
    returnToFactoryDate: createForm.returnToFactoryDate || null,
    contractAmount: contractAmount || undefined,
    taxRate: createForm.taxRate.trim() || '0',
    customData: Object.keys(createForm.customData).length ? { ...createForm.customData } : undefined,
    remark: createForm.remark.trim() || undefined
  }
  createSaving.value = true
  createErrorMessage.value = ''
  try {
    if (isCreating.value) {
      const projectType = createForm.projectType
      if (!projectType) return
      await ProjectBaseApi.createProject({ ...payload, projectType, productQty: createForm.productQty.trim() })
      message.success(`项目“${payload.projectName}”已建立`)
    } else {
      const id = createForm.id
      if (!id) throw new Error('项目 ID 缺失，无法保存修改')
      const updatePayload: ProjectBaseUpdateReqVO = { id, ...payload }
      const result = await ProjectBaseApi.updateProject(updatePayload)
      if (result !== true) throw new Error('项目修改未成功')
      message.success(`项目“${payload.projectName}”已更新`)
    }
    createDialogVisible.value = false
    queryParams.pageNo = 1
    void getList()
  } catch (error) {
    createErrorMessage.value = error instanceof Error ? error.message : '项目保存失败，已填写内容仍保留。请重试'
  } finally {
    createSaving.value = false
  }
}

const getList = async () => {
  await runLatestListRequest({
    request: ProjectBaseApi.getProjectPage,
    args: [queryParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectBaseVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '项目列表暂未加载，页面没有显示新数据。请点击“重新加载”重试。'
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

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectBaseVO>()
let detailRequestId = 0
const runLatestDetailRequest = createLatestRequest()

const loadDetail = async (id: string, preserveExisting = detailId.value === id && !!detail.value) => {
  const requestId = ++detailRequestId
  await runLatestDetailRequest({
    request: ProjectBaseApi.getProject,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
      if (!preserveExisting) detail.value = undefined
    },
    onSuccess: (data: ProjectBaseVO) => {
      if (requestId !== detailRequestId) return
      detail.value = data
    },
    onError: () => {
      if (requestId !== detailRequestId) return
      detailErrorMessage.value = '项目详情暂未加载，项目数据没有变化。请点击“重试”再次查看。'
    },
    onFinish: () => {
      if (requestId !== detailRequestId) return
      detailLoading.value = false
    }
  })
}

const openDetail = async (id: string) => {
  const preserveExisting = detailId.value === id && !!detail.value
  detailId.value = id
  detailDialogVisible.value = true
  await loadDetail(id, preserveExisting)
}

const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}

const clearDetail = () => {
  detailRequestId += 1
  detailLoading.value = false
  detailId.value = undefined
  detail.value = undefined
  detailErrorMessage.value = ''
}

const openRouteProject = () => {
  const id = route.query.projectId
  if (typeof id === 'string' && id) void openDetail(id)
}

const laborRefresh = ref(0)
const refreshAfterLabor = async () => {
  const id = detailId.value
  laborRefresh.value++
  if (!id) return
  try {
    const data = await ProjectBaseApi.getProject(id)
    if (detailId.value === id) { detail.value = data; detailErrorMessage.value = '' }
    void getList()
  } catch {
    if (detailId.value === id) detailErrorMessage.value = '工费已保存，项目汇总刷新失败，请点击重试。'
  }
}
watch(() => route.query.projectId, openRouteProject)
onMounted(() => { void getList(); openRouteProject() })
</script>
