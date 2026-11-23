<template>
  <div class="inbound-page" :aria-labelledby="embedded ? undefined : 'inbound-page-title'">
    <header v-if="!embedded" class="inbound-hero">
      <div class="inbound-hero__copy">
        <p>MATERIAL INBOUND · 物料入库</p>
        <div class="inbound-hero__title">
          <span aria-hidden="true"><Icon icon="ep:box" :size="25" /></span>
          <div><h1 id="inbound-page-title">物料入库</h1><small>统一查看验收与采购入库；数量冲销审批通过后执行，原单及记录保留。</small></div>
        </div>
      </div>
      <div class="inbound-hero__actions">
        <div class="inbound-hero__context"><span>库存规则</span><strong>确认增加 / 冲销审批后回退</strong></div>
        <el-button v-if="canCreate" v-hasPermi="['project:product-inbound:create']" type="primary" @click="openCreate"><Icon class="mr-5px" icon="ep:plus" />新增验收入库</el-button>
        <el-button v-if="canCreate" v-hasPermi="['project:product-inbound:create']" type="primary" plain @click="openPurchaseForm()"><Icon class="mr-5px" icon="ep:plus" />新增采购入库</el-button>
      </div>
      <div class="inbound-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <el-alert v-if="!currentWarehouseId" title="请从仓库详情进入，确认当前仓库后新增或编辑入库单。" type="info" show-icon :closable="false" />
    <ContentWrap class="inbound-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="inbound-section-heading"><div><span>FILTERS</span><h2>筛选入库单</h2></div><p>选择项目后同步读取该项目可入库验收批次</p></div>
      <el-form ref="queryFormRef" class="inbound-filter-form -mb-15px" :inline="true" :model="queryParams" label-width="96px" @submit.prevent>
        <el-form-item :error="queryProjectIdError" label="项目/订单" prop="projectId"><ProjectSelect v-model="queryParams.projectId" class="!w-240px" placeholder="请选择或检索项目/订单" /></el-form-item>
        <el-form-item label="入库单号" prop="inboundNo"><el-input v-model="queryParams.inboundNo" class="!w-220px" clearable placeholder="请输入入库单号" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="送货单位" prop="deliveryUnit"><el-input v-model="queryParams.deliveryUnit" class="!w-190px" clearable placeholder="请输入送货单位" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="queryParams.status" class="!w-150px" clearable placeholder="全部状态"><el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" /></el-select></el-form-item>
        <el-form-item class="inbound-filter-form__actions"><el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap v-if="queryParams.projectId" class="inbound-capacity-card" :body-style="{ padding: '0' }">
      <div class="inbound-capacity-card__header"><div><span>ACCEPTANCE CAPACITY</span><h2>可入库验收批次</h2><p>各批次累计入库量不得超过剩余合格数量。</p></div><el-tag effect="plain" type="info">{{ capacities.length }} 个批次</el-tag></div>
      <section v-if="capacityErrorMessage" class="inbound-state" role="alert"><span><Icon icon="ep:warning" :size="24" /></span><div><strong>验收批次暂时无法加载</strong><p>{{ capacityErrorMessage }}</p></div><el-button plain size="small" type="primary" @click="retryCapacities">重新加载</el-button></section>
      <el-table v-if="!capacityErrorMessage || capacities.length" v-loading="capacityLoading" :data="capacities" empty-text="暂无可入库验收批次" size="small">
        <el-table-column label="验收单号" min-width="170" prop="acceptanceNo" show-overflow-tooltip /><el-table-column align="center" label="验收类型" width="110"><template #default="{ row }">{{ getAcceptanceTypeLabel(row.acceptanceType) }}</template></el-table-column>
        <el-table-column align="right" label="合格数量" prop="qualifiedQty" width="130" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" /><el-table-column align="right" label="已入库" prop="inboundQty" width="130" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" /><el-table-column align="right" label="剩余可入库" prop="availableQty" width="140" :formatter="(_row, _column, value) => formatDecimalDisplay(value)" />
      </el-table>
    </ContentWrap>

    <ContentWrap class="inbound-data-card" :body-style="{ padding: '0' }">
      <div class="inbound-data-card__header">
        <div><span>INBOUND REGISTER</span><h2>物料入库列表</h2><p>草稿可编辑或删除；确认后可申请数量冲销，审批通过后执行。</p></div>
        <div class="inbound-data-card__tools">
          <div class="inbound-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
          <div v-if="embedded || canConfigureReversalProcess" class="inbound-list-actions">
            <template v-if="embedded && canCreate">
              <el-button v-hasPermi="['project:product-inbound:create']" type="primary" @click="openCreate"><Icon class="mr-5px" icon="ep:plus" />新增验收入库</el-button>
              <el-button v-hasPermi="['project:product-inbound:create']" plain @click="openPurchaseForm()"><Icon class="mr-5px" icon="ep:plus" />新增采购入库</el-button>
            </template>
            <el-dropdown v-if="canConfigureReversalProcess" trigger="click" @command="reversalProcessRef?.open()">
              <el-button plain>更多<Icon class="ml-5px" icon="ep:arrow-down" /></el-button>
              <template #dropdown><el-dropdown-menu><el-dropdown-item command="reversal-process"><Icon class="mr-5px" icon="ep:setting" />数量冲销审批流程设置</el-dropdown-item></el-dropdown-menu></template>
            </el-dropdown>
          </div>
        </div>
      </div>
      <div class="inbound-rule"><Icon icon="ep:info-filled" /><span>验收入库按验收批次校验；采购入库按已通过采购审批的剩余数量校验。</span></div>
      <section v-if="errorMessage" class="inbound-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>入库列表暂时无法加载</strong><p>{{ errorMessage }}</p></div><el-button plain type="primary" @click="getList">重新加载</el-button></section>
      <section v-if="actionErrorMessage" class="inbound-state inbound-state--warning" role="alert"><span><Icon icon="ep:circle-close" :size="26" /></span><div><strong>入库操作未完成</strong><p>{{ actionErrorMessage }}</p></div><el-button v-if="lastAction" plain type="primary" @click="retryAction">重试操作</el-button></section>
      <div v-if="!errorMessage || list.length" class="inbound-table-shell">
        <el-table v-loading="loading" class="inbound-table" :data="list" :row-key="rowKey">
          <el-table-column label="入库单号" min-width="170" prop="inboundNo" show-overflow-tooltip />
          <el-table-column label="入库类型" width="110"><template #default="{ row }"><el-tag :type="row.inboundType === 'purchase' ? 'warning' : 'success'">{{ row.inboundType === 'purchase' ? '采购入库' : '验收入库' }}</el-tag></template></el-table-column>
          <el-table-column label="采购计划" min-width="160" prop="planNo" show-overflow-tooltip><template #default="{ row }">{{ row.planNo || '—' }}</template></el-table-column>
          <el-table-column align="center" label="项目名称" prop="projectName" min-width="155"><template #default="{ row }">{{ row.inboundType === 'purchase' ? (row.ownerType === 'COMPANY' ? '公司采购' : `项目采购 · ${row.projectName || '名称不可用'}`) : row.projectName || (row.projectId ? '名称不可用' : '—') }}</template></el-table-column>
          <el-table-column label="送货单位" min-width="145" prop="deliveryUnit" show-overflow-tooltip />
          <el-table-column align="center" label="入库日期" prop="inboundDate" width="120" :formatter="(row) => displayDate(row.inboundDate)" />
          <el-table-column label="备注" min-width="180" prop="remark" show-overflow-tooltip />
          <el-table-column align="center" label="状态" prop="status" width="100"><template #default="{ row }"><el-tag :type="getStatusMeta(row.status).type" effect="light">{{ getStatusMeta(row.status).label }}</el-tag></template></el-table-column>
          <el-table-column align="center" label="创建时间" prop="createTime" min-width="168" :formatter="(row) => displayDateTime(row.createTime)" />
          <el-table-column align="center" fixed="right" label="操作" width="270">
            <template #default="{ row }">
              <el-button link type="primary" @click="openRowDetail(row)">详情</el-button>
              <template v-if="row.status === 'draft'">
                <el-button v-if="canUpdate" v-hasPermi="['project:product-inbound:update']" :disabled="actionLoading" link type="primary" @click="openRowEdit(row)">编辑</el-button>
                <el-button v-if="canUpdate" v-hasPermi="['project:product-inbound:update']" :disabled="actionLoading" :loading="actionLoadingId === rowKey(row)" link type="success" @click="executeRowAction(row, 'confirm')">确认入库</el-button>
                <el-button v-if="canDelete" v-hasPermi="['project:product-inbound:delete']" :disabled="actionLoading" :loading="actionLoadingId === rowKey(row)" link type="danger" @click="executeRowAction(row, 'delete')">删除</el-button>
              </template>
              <el-button v-if="canQuery && ['confirmed', 'reversed'].includes(row.status)" v-hasPermi="['project:product-inbound:query']" link type="primary" @click="openReversal(row)">{{ row.status === 'reversed' || !canUpdate ? '冲销记录' : '冲销审批' }}</el-button>
            </template>
          </el-table-column>
          <template #empty><div class="inbound-empty"><span><Icon icon="ep:box" :size="30" /></span><strong>当前没有匹配的入库单</strong><p>调整筛选条件，或新增入库草稿。</p></div></template>
        </el-table>
      </div>
      <div class="inbound-pagination"><span>共 {{ total }} 条入库单</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <PurchaseInboundForm ref="purchaseFormRef" @success="getList" />
    <PurchaseInboundDetail ref="purchaseDetailRef" @edit="openPurchaseForm" />

    <el-drawer v-model="detailDrawerVisible" class="inbound-drawer" destroy-on-close size="min(820px, 100%)" @close="clearDetail">
      <template #header><div class="inbound-drawer__header"><span>验收入库详情</span><strong :title="detail?.inboundNo">{{ detail?.inboundNo || '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading" class="inbound-detail">
        <section v-if="detailErrorMessage" class="inbound-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>入库详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试加载</el-button></section>
        <template v-if="detail">
          <div class="inbound-detail__summary"><article><span>入库状态</span><strong>{{ getStatusMeta(detail.status).label }}</strong></article><article><span>入库日期</span><strong>{{ displayDate(detail.inboundDate) }}</strong><small>{{ detail.deliveryUnit || '未填写送货单位' }}</small></article><article><span>明细数量</span><strong>{{ detail.items?.length || 0 }}</strong><small>条</small></article></div>
          <section class="inbound-detail__section"><header><Icon icon="ep:document" /><h3>入库基础信息</h3></header><dl class="inbound-detail-grid"><div><dt>入库单号</dt><dd>{{ detail.inboundNo }}</dd></div><div><dt>项目名称</dt><dd>{{ detail.projectName || (detail.projectId ? '名称不可用' : '—') }}</dd></div><div><dt>送货单位</dt><dd>{{ detail.deliveryUnit || '-' }}</dd></div><div><dt>入库日期</dt><dd>{{ displayDate(detail.inboundDate) }}</dd></div><div><dt>创建时间</dt><dd>{{ displayDateTime(detail.createTime) }}</dd></div><div><dt>备注</dt><dd>{{ detail.remark || '-' }}</dd></div></dl></section>
          <ProjectReviewRecordPanel title="入库确认记录" :records="[{ key: 'confirm', title: '入库确认', status: detail.confirmTime || detail.confirmUserId ? '已确认' : detail.status === 'draft' ? '待确认' : '确认记录不完整', actorName: detail.confirmUserName?.trim() || (detail.confirmUserId ? '名称不可用' : undefined), occurredAt: detail.confirmTime, pending: detail.status === 'draft' }]" />
          <section class="inbound-detail__section"><header><Icon icon="ep:list" /><h3>入库明细</h3><el-tag type="info" effect="plain">{{ batchStatuses[detail.batchStatus || ''] }}</el-tag></header>
            <el-table :data="detail.items" border empty-text="暂无入库明细" size="small">
              <el-table-column label="序号" type="index" width="70" />
              <el-table-column label="来源验收单号" min-width="140" prop="acceptanceNo" show-overflow-tooltip><template #default="{ row }">{{ row.acceptanceNo || (row.acceptanceRecordId ? '单号不可用' : '—') }}</template></el-table-column>
              <el-table-column label="物料名称" min-width="130" prop="materialName" show-overflow-tooltip><template #default="{ row }">{{ row.materialName || (row.materialId ? '名称不可用' : '—') }}</template></el-table-column>
              <el-table-column label="入库仓库" min-width="150" show-overflow-tooltip><template #default="{ row }">{{ row.warehouseName || '名称不可用' }}</template></el-table-column>
              <el-table-column label="成品名称" min-width="150" prop="productName" show-overflow-tooltip />
              <el-table-column label="原单规格" min-width="130" prop="specModel" show-overflow-tooltip /><el-table-column label="单位" width="75" prop="unit" />
              <el-table-column align="right" label="数量" width="110"><template #default="{ row }">{{ formatBatchQuantity(row.qty) }}</template></el-table-column>
              <el-table-column align="right" label="入库单价（元）" min-width="180">
                <template #default="{ row }"><TaxDetailAmounts :gross="row.unitPrice" :net="row.netUnitPrice" :tax-rate="row.taxRate" show-tax-rate /></template>
              </el-table-column>
              <el-table-column align="right" label="入库金额（元）" min-width="180">
                <template #default="{ row }"><TaxDetailAmounts :gross="row.amount" :net="row.netAmount" /></template>
              </el-table-column>
              <template v-if="detail.batchStatus === 'RECORDED'">
                <el-table-column label="批次确认规格" min-width="140" show-overflow-tooltip><template #default="{ row }">{{ row.batchSpecModel || '—' }}</template></el-table-column>
                <el-table-column align="right" label="批次原价（元）" min-width="190" show-overflow-tooltip><template #default="{ row }">{{ formatBatchPrice(row.originalUnitPrice) }}</template></el-table-column>
                <el-table-column align="right" label="批次有效价（元）" min-width="190" show-overflow-tooltip><template #default="{ row }">{{ formatBatchPrice(row.effectiveUnitPrice) }}</template></el-table-column>
                <el-table-column label="价格版本" width="90" prop="priceVersion" />
              </template>
              <el-table-column label="备注" min-width="140" prop="remark" show-overflow-tooltip />
            </el-table>
          </section>
          <section class="inbound-detail__section"><header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header><CustomFieldsEditor :model-value="detail.customData || {}" readonly /></section>
        </template>
      </div>
      <template #footer>
        <el-button v-if="detail && printCustomerState === 'failed'" text @click="loadDetailPrintCustomer">客户名称加载失败，点击重试</el-button>
        <StockDocumentPrintButton v-if="detail" title="验收入库单" :document-no="detail.inboundNo" :status="getStatusMeta(detail.status).label" :disabled="detailLoading || Boolean(detailErrorMessage) || printCustomerState === 'loading'" :items="detail.items || []" :remark="detail.remark" :confirmed-by="detail.confirmUserName" :confirmed-at="displayDateTime(detail.confirmTime)" :fields="[
          { label: '项目', value: detail.projectName },
          { label: '客户', value: printCustomerName },
          { label: '送货单位', value: detail.deliveryUnit },
          { label: '入库日期', value: displayDate(detail.inboundDate) },
          { label: '创建时间', value: displayDateTime(detail.createTime) }
        ]" />
        <el-button v-if="detail?.status === 'draft' && canUpdate" type="primary" @click="openEdit(detail.id); detailDrawerVisible = false">编辑草稿</el-button>
      </template>
    </el-drawer>

    <Dialog v-model="formDialogVisible" class="inbound-form-dialog" :title="formMode === 'create' ? '新增验收入库单' : '编辑验收入库草稿'" width="min(1180px, calc(100vw - 32px))" :close-on-click-modal="!formSubmitting" :close-on-press-escape="!formSubmitting" :before-close="beforeFormClose" @closed="resetFormState">
      <div v-loading="formLoading" class="inbound-form-shell">
        <section v-if="formLoadErrorMessage || formSubmitErrorMessage" class="inbound-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>{{ formLoadErrorMessage ? '入库草稿未加载' : '入库单未完成保存' }}</strong><p>{{ formLoadErrorMessage || formSubmitErrorMessage }}</p></div><el-button v-if="formLoadErrorMessage" plain type="primary" @click="retryFormLoad">重新加载</el-button></section>
        <el-form ref="formRef" class="inbound-form" :model="formData" :disabled="formLoading || formSubmitting || !!formLoadErrorMessage" label-position="top" @submit.prevent>
          <section class="inbound-form__section"><header><span>01</span><div><h3>入库主体</h3><p>填写项目、日期和送货单位。</p></div></header><div class="inbound-form-grid"><el-form-item :error="formErrors.inboundNo" label="入库单号" required><el-input v-model="formData.inboundNo" maxlength="64" placeholder="请输入入库单号" /></el-form-item><el-form-item :error="formErrors.projectId" label="项目/订单" required><ProjectSelect v-model="formData.projectId" class="!w-100%" placeholder="请选择或检索项目/订单" @change="handleFormProjectChange" /></el-form-item><el-form-item :error="formErrors.inboundDate" label="入库日期" required><el-date-picker v-model="formData.inboundDate" class="!w-100%" type="date" value-format="YYYY-MM-DD" placeholder="请选择入库日期" /></el-form-item><el-form-item label="送货单位"><el-input v-model="formData.deliveryUnit" maxlength="100" /></el-form-item></div></section>
          <section class="inbound-form__section">
            <header class="inbound-form__section-header">
              <span>02</span>
              <div>
                <h3>入库明细</h3>
                <p>数量最多 4 位小数。引用物料参考价时带入档案价税，手填单价最多 8 位小数。</p>
              </div>
              <el-button plain type="primary" @click="addInboundItem"><Icon class="mr-5px" icon="ep:plus" />添加明细</el-button>
            </header>
            <p v-if="formCapacityErrorMessage" class="inbound-form-error" role="alert">{{ formCapacityErrorMessage }}</p>
            <div v-if="warehouseError" class="inbound-form-error" role="alert">
              <span>{{ warehouseError }}</span>
              <el-button link type="primary" @click="loadWarehouses">重新加载仓库</el-button>
            </div>
            <div v-for="(row, index) in formData.items" :key="row.id || index" class="inbound-item">
              <header class="inbound-item-heading">
                <h4>明细 {{ index + 1 }}</h4>
                <el-button v-if="getInboundReference(row)" link type="primary" @click="setInboundPriceSource(row, !row.referencePriceSelected)">
                  {{ row.referencePriceSelected ? '改为手填单价' : '引用物料参考价' }}
                </el-button>
              </header>
              <div class="inbound-item-fields">
                <el-form-item label="验收来源" required>
                  <el-select v-model="row.acceptanceRecordId" placeholder="选择验收批次">
                    <el-option v-for="capacityItem in capacities" :key="String(capacityItem.acceptanceRecordId)" :disabled="!quantityGreaterThanZero(capacityItem.availableQty)" :label="`${capacityItem.acceptanceNo}（可入库 ${formatDecimalDisplay(capacityItem.availableQty)}）`" :value="String(capacityItem.acceptanceRecordId)" />
                  </el-select>
                </el-form-item>
                <el-form-item label="剩余容量">{{ formatDecimalDisplay(getCapacity(row.acceptanceRecordId)?.availableQty) }}</el-form-item>
                <el-form-item label="入库仓库">{{ currentWarehouseName || '正在核对当前仓库' }}</el-form-item>
                <el-form-item label="物料" required>
                  <MaterialSelect :model-value="row.materialId" placeholder="请选择或检索物料" @update:model-value="selectInboundMaterial(row, $event)" @change="handleInboundMaterialChange(row, $event)" />
                </el-form-item>
                <el-form-item label="成品名称" required><el-input v-model="row.productName" :disabled="isMaterialFieldLocked(row, 'materialName')" maxlength="100" /></el-form-item>
                <el-form-item label="规格型号"><el-input v-model="row.specModel" :disabled="isMaterialFieldLocked(row, 'specModel')" maxlength="100" /></el-form-item>
                <el-form-item label="单位"><el-input v-model="row.unit" :disabled="isMaterialFieldLocked(row, 'unit')" maxlength="32" /></el-form-item>
                <el-form-item label="入库数量" required><el-input v-model="row.qty" inputmode="decimal" placeholder="最多 4 位小数" /></el-form-item>
              </div>
              <TaxMoneyFields
                v-model:tax-rate="row.taxRate"
                :amount="row.unitPrice"
                :locked="isTaxRateLocked(row.savedTaxRate)"
                :disabled="row.referencePriceSelected || formLoading || formSubmitting || !!formLoadErrorMessage"
                net-label="税后单价"
              >
                <el-form-item label="含税单价" label-position="top">
                  <el-input v-model="row.unitPrice" :disabled="row.referencePriceSelected" inputmode="decimal" :placeholder="!row.id && getInboundReference(row) ? '请输入含税单价' : '选填'" />
                  <small v-if="row.referencePriceSelected" class="inbound-form__price-source">物料参考价 · 只读</small>
                </el-form-item>
              </TaxMoneyFields>
              <div class="inbound-item-footer">
                <el-form-item label="备注"><el-input v-model="row.remark" maxlength="500" /></el-form-item>
                <el-button :disabled="formData.items.length === 1" link type="danger" @click="removeInboundItem(index)">删除</el-button>
              </div>
            </div>
          </section>
          <section class="inbound-form__section"><header><span>03</span><div><h3>补充信息</h3><p>按字段名称和内容补充扩展信息即可。</p></div></header><el-form-item :error="formErrors.customData" label="自定义字段"><CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" /></el-form-item><el-form-item label="备注"><el-input v-model="formData.remark" :rows="3" maxlength="500" show-word-limit type="textarea" /></el-form-item></section>
        </el-form>
      </div>
      <template #footer><div class="inbound-form-footer"><span>保存草稿不会改变库存；确认入库前会再次要求核对。</span><div><el-button :disabled="formSubmitting" @click="formDialogVisible = false">取消</el-button><el-button :disabled="formSubmitDisabled" :loading="formSubmitting && submitIntent === 'save'" @click="submitInbound('save')">保存草稿</el-button><el-button v-if="canCreateAndConfirm" :disabled="formSubmitDisabled" :loading="formSubmitting && submitIntent === 'confirm'" type="primary" @click="submitInbound('confirm')">保存并确认入库</el-button></div></div></template>
    </Dialog>

    <InboundReversalDialog ref="reversalRef" :warehouse-id="currentWarehouseId" :refresh-list="refreshReversalList" />
    <ApprovalProcessSettings ref="reversalProcessRef" object-code="project_inbound_reversal" object-name="入库数量冲销" />
  </div>
</template>

<style lang="scss" scoped>
.inbound-page, .inbound-state, .inbound-detail, .inbound-form-shell { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.inbound-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.inbound-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.inbound-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.inbound-hero__copy > p, .inbound-section-heading span, .inbound-data-card__header > div:first-child > span, .inbound-capacity-card__header > div > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.inbound-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; } .inbound-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.inbound-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; } .inbound-hero__title small { display: block; max-width: 680px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.inbound-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; } .inbound-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; } .inbound-hero__context span { color: var(--ui-text-secondary); font-size: 11px; } .inbound-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.inbound-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); } .inbound-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); } .inbound-hero__trail i:nth-child(1) { left: 0; } .inbound-hero__trail i:nth-child(2) { left: 48%; } .inbound-hero__trail i:nth-child(3) { right: 0; }
.inbound-filter-card, .inbound-capacity-card, .inbound-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); } .inbound-capacity-card, .inbound-data-card { overflow: hidden; }
.inbound-section-heading, .inbound-data-card__header, .inbound-capacity-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; } .inbound-section-heading { margin-bottom: 18px; } .inbound-section-heading h2, .inbound-data-card__header h2, .inbound-capacity-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; } .inbound-section-heading p, .inbound-data-card__header p, .inbound-capacity-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.inbound-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; } .inbound-filter-form__actions { margin-left: auto; }
.inbound-capacity-card { margin-bottom: 16px; } .inbound-capacity-card__header, .inbound-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.inbound-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); } .inbound-result-count span, .inbound-result-count small { color: var(--ui-text-secondary); font-size: 12px; } .inbound-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', sans-serif; font-size: 26px; }
.inbound-data-card__tools { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 18px; }
.inbound-list-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.inbound-list-actions :deep(.el-button) { margin-left: 0; }
.inbound-rule { display: flex; align-items: center; gap: 8px; margin: 14px 22px 0; padding: 11px 13px; border-radius: var(--ui-radius-sm); color: var(--ui-navy-800); background: var(--ui-gold-050); font-size: 12px; }
.inbound-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); } .inbound-state--warning { border-left-color: var(--ui-warning); } .inbound-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); } .inbound-state strong { font-size: 14px; } .inbound-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.inbound-table-shell { min-width: 0; overflow: hidden; } .inbound-page :deep(.inbound-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .inbound-page :deep(.inbound-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.inbound-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; } .inbound-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .inbound-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.inbound-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .inbound-pagination :deep(.pagination-container) { margin: 0; }
.inbound-drawer__header { display: grid; min-width: 0; gap: 4px; } .inbound-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; } .inbound-drawer__header strong { overflow: hidden; color: var(--ui-navy-950); font-size: 18px; text-overflow: ellipsis; white-space: nowrap; }
.inbound-detail { display: grid; gap: 16px; } .inbound-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .inbound-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .inbound-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .inbound-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; } .inbound-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 20px; } .inbound-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.inbound-detail__section, .inbound-form__section { min-width: 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .inbound-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); } .inbound-detail__section h3, .inbound-form__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.inbound-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; } .inbound-detail-grid > div { display: grid; grid-template-columns: 118px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); } .inbound-detail-grid dt, .inbound-detail-grid dd { margin: 0; overflow-wrap: anywhere; } .inbound-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .inbound-detail-grid dd { color: var(--ui-text); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 13px; font-weight: 600; font-variant-numeric: tabular-nums; }
.inbound-form-shell, .inbound-form { display: grid; min-width: 0; max-width: 100%; gap: 16px; } .inbound-form__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; } .inbound-form__section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; } .inbound-form__section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; } .inbound-form__section-header > .el-button { margin-left: auto; }
.inbound-form-grid { display: grid; min-width: 0; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 18px; } .inbound-form :deep(.el-input), .inbound-form :deep(.el-select), .inbound-form :deep(.el-date-editor) { width: 100%; }
.inbound-form-error { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px 12px; margin: 0 0 12px; color: var(--el-color-danger); line-height: 1.5; overflow-wrap: anywhere; }
.inbound-item { min-width: 0; padding: 14px 16px 0; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.inbound-item + .inbound-item { margin-top: 12px; }
.inbound-item-heading { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 4px 12px; margin-bottom: 12px; }
.inbound-item-heading h4 { margin: 0; color: var(--ui-navy-900); font-size: 13px; }
.inbound-item-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 205px), 1fr)); gap: 0 16px; }
.inbound-item-fields > *, .inbound-item-footer > :first-child { min-width: 0; }
.inbound-item-footer { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 12px; align-items: end; }
.inbound-item-footer > .el-button { margin-bottom: 18px; }
:deep(.inbound-form-dialog) { max-width: calc(100vw - 32px); }
:deep(.inbound-form-dialog .el-dialog__body) { min-width: 0; max-width: 100%; overflow-x: hidden; }
.inbound-form__price-source { display: block; margin-top: 4px; color: var(--ui-text-secondary); line-height: 1.4; }
.inbound-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; } .inbound-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .inbound-form-footer > div { display: flex; gap: 10px; }
.inbound-page :deep(.el-button:focus-visible), .inbound-page :deep(.el-input__wrapper:focus-within), .inbound-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .inbound-page { padding: 0 0 24px; } }
@media (max-width: 960px) { .inbound-hero, .inbound-section-heading, .inbound-data-card__header, .inbound-capacity-card__header, .inbound-pagination, .inbound-form-footer { align-items: flex-start; flex-direction: column; } .inbound-hero__actions { width: 100%; justify-content: space-between; } .inbound-hero__context { padding-right: 0; border-right: 0; text-align: left; } .inbound-result-count { padding-left: 0; border-left: 0; } }
@media (max-width: 767px) { .inbound-hero__actions, .inbound-state, .inbound-form-footer { align-items: stretch; flex-direction: column; } .inbound-state { display: flex; } .inbound-detail__summary, .inbound-detail-grid, .inbound-form-grid { grid-template-columns: 1fr; } .inbound-detail-grid > div { grid-template-columns: 1fr; gap: 5px; } .inbound-form-footer > div { flex-wrap: wrap; justify-content: flex-end; } }
@media (max-width: 960px) { .inbound-data-card__tools { width: 100%; justify-content: space-between; gap: 12px; } }
@media (prefers-reduced-motion: reduce) { .inbound-page *, .inbound-page *::before, .inbound-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import StockDocumentPrintButton from '@/views/project/shared/StockDocumentPrintButton.vue'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'
import TaxDetailAmounts from '@/views/project/shared/TaxDetailAmounts.vue'
import { useInboundPrintCustomer } from './inboundPrintCustomer'
import PurchaseInboundForm from './PurchaseInboundForm.vue'
import PurchaseInboundDetail from './PurchaseInboundDetail.vue'
import InboundReversalDialog from './InboundReversalDialog.vue'
import ApprovalProcessSettings from '@/views/project/shared/ApprovalProcessSettings.vue'
import { PurchaseInboundApi } from '@/api/project/purchaseInbound'
import { ProjectWarehouseApi, type ProjectWarehouseVO } from '@/api/project/warehouse'
import { getUnifiedInboundPage, type ProjectUnifiedInboundVO } from '@/api/project/material/inbound'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatBatchQuantity, formatBatchPrice, formatBatchAmount } from '@/views/project/warehouse/warehouseBatchDisplay'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import ProjectReviewRecordPanel from '@/views/project/shared/ProjectReviewRecordPanel.vue'
import dayjs from 'dayjs'
import type { FormInstance } from 'element-plus'
import type { ProjectMaterialVO } from '@/api/project/material'
import { ProjectAcceptanceApi, type ProjectAcceptanceInboundCapacityVO } from '@/api/project/quality/acceptance'
import { ProjectProductInboundApi, type ProjectProductInboundPageReqVO, type ProjectProductInboundSaveReqVO, type ProjectProductInboundVO, type ProjectProductInboundDetailVO } from '@/api/project/material/inbound'
import { checkPermi } from '@/utils/permission'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { confirmProjectAction } from '@/views/project/shared/confirmProjectAction.mjs'
import { quantityExceeds, sumScaledQuantities, toScaledQuantity } from '@/views/project/shared/quantity.mjs'

defineOptions({ name: 'ProjectProductInbound' })
const props = withDefaults(defineProps<{ warehouseId?: string; embedded?: boolean }>(), { embedded: false })

type FormMode = 'create' | 'update'
type RowActionKind = 'confirm' | 'delete'
type QueryParams = Omit<ProjectProductInboundPageReqVO, 'projectId'> & { projectId?: string }
type InboundApiItem = ProjectProductInboundDetailVO['items'][number]
type InboundItemRow = Omit<InboundApiItem, 'id' | 'inboundId' | 'acceptanceRecordId' | 'materialId' | 'qty' | 'unitPrice' | 'amount'> & { id?: string; inboundId?: string; acceptanceRecordId: string; materialId: string; qty: string; unitPrice?: string; amount?: string }
type InboundRow = Omit<ProjectProductInboundVO, 'id' | 'projectId' | 'items'> & { id: string; projectId: string; items: InboundItemRow[]; batchStatus?: ProjectProductInboundDetailVO['batchStatus']; inboundType?: 'acceptance' | 'purchase'; ownerType?: 'PROJECT' | 'COMPANY'; planNo?: string }
interface InboundItemFormData {
  id?: string
  acceptanceRecordId: string
  materialId: string
  warehouseId: string
  warehouseName?: string
  productName: string
  specModel: string
  unit: string
  qty: string
  unitPrice: string
  taxRate: string
  savedTaxRate?: string
  referencePriceSelected?: boolean
  materialSelectionPending?: boolean
  remark: string
  selectedMaterial?: ProjectMaterialVO
}
interface InboundFormData { warehouseId: string; inboundNo: string; projectId: string; inboundDate: string; deliveryUnit: string; customData: Record<string, unknown>; remark: string; items: InboundItemFormData[] }

const LONG_MAX = '9223372036854775807'
const normalizePositiveLong = (value: unknown) => {
  const text = typeof value === 'string' ? value.trim() : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''
  const normalized = text.replace(/^0+/, '')
  if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
const currentWarehouseId = computed(() => normalizePositiveLong(props.warehouseId))
const asLongString = (value: unknown) => value == null ? '' : String(value)
const asResponseDecimal = (value: unknown) => {
  if (typeof value === 'number') return Number.isFinite(value) ? String(value) : undefined
  return typeof value === 'string' && value.trim() ? value.trim() : undefined
}
const toInboundRow = (data: ProjectProductInboundVO | ProjectUnifiedInboundVO): InboundRow => {
  const id = normalizePositiveLong(data.id)
  const projectId = normalizePositiveLong(data.projectId)
  if (!id || !projectId) throw new Error('验收入库数据包含无效的正整数 ID')
  const items = (data.items || []).map((item, index): InboundItemRow => {
    const itemId = item.id == null ? undefined : normalizePositiveLong(item.id)
    const inboundId = item.inboundId == null ? undefined : normalizePositiveLong(item.inboundId)
    const acceptanceRecordId = normalizePositiveLong(item.acceptanceRecordId)
    const materialId = normalizePositiveLong(item.materialId)
    const qty = asResponseDecimal(item.qty)
    const unitPrice = item.unitPrice == null ? undefined : asResponseDecimal(item.unitPrice)
    const amount = item.amount == null ? undefined : asResponseDecimal(item.amount)
    if ((item.id != null && !itemId) || (item.inboundId != null && !inboundId) || !acceptanceRecordId || !materialId || !qty || (item.unitPrice != null && !unitPrice) || (item.amount != null && !amount)) throw new Error(`第 ${index + 1} 条入库明细返回了无效的 ID、数量或金额信息`)
    return { ...item, id: itemId, inboundId, acceptanceRecordId, materialId, qty, unitPrice, amount }
  })
  return { ...data, id, projectId, items }
}
const toUnifiedInboundRow = (data: ProjectUnifiedInboundVO): InboundRow => {
  if (data.inboundType === 'acceptance') return toInboundRow(data)
  if (data.inboundType !== 'purchase') throw new Error('入库类型无效')
  const id = normalizePositiveLong(data.id)
  if (!id) throw new Error('采购入库单 ID 无效')
  const projectId = data.ownerType === 'PROJECT' ? normalizePositiveLong(data.projectId) : ''
  if ((data.ownerType !== 'PROJECT' && data.ownerType !== 'COMPANY') || (data.ownerType === 'PROJECT' ? !projectId : data.projectId != null)) throw new Error('采购入库归属信息无效')
  return { ...data, id, projectId: projectId!, items: [] }
}
const rowKey = (row: InboundRow) => `${row.inboundType || 'acceptance'}:${row.id}`
const purchaseFormRef = ref<InstanceType<typeof PurchaseInboundForm>>()
const purchaseDetailRef = ref<InstanceType<typeof PurchaseInboundDetail>>()
const openRowDetail = (row: InboundRow) => row.inboundType === 'purchase' ? purchaseDetailRef.value?.open(row.id) : openDetail(row.id)
const requireCurrentWarehouse = () => {
  if (currentWarehouseId.value) return true
  message.warning('请从仓库详情进入，确认当前入库仓库后办理。')
  return false
}
const openPurchaseForm = (id?: string) => {
  if (requireCurrentWarehouse()) void purchaseFormRef.value?.open({ id, warehouseId: currentWarehouseId.value! })
}
const openRowEdit = (row: InboundRow) => row.inboundType === 'purchase' ? openPurchaseForm(row.id) : openEdit(row.id)
const isValidPrice = (value: string) => /^(?:0|[1-9]\d{0,15})(?:\.\d{1,8})?$/.test(value)
const quantityGreaterThanZero = (value: unknown) => { try { return toScaledQuantity(value) > 0n } catch { return false } }
const getQuantityValidationError = (value: string) => {
  try { return toScaledQuantity(value) > 0n ? '' : '必须大于 0' } catch { return '格式不正确，最多 14 位整数和 4 位小数' }
}

const message = useMessage()
const canQuery = computed(() => checkPermi(['project:product-inbound:query']))
const canCreate = computed(() => checkPermi(['project:product-inbound:create']))
const canUpdate = computed(() => checkPermi(['project:product-inbound:update']))
const canDelete = computed(() => checkPermi(['project:product-inbound:delete']))
const canCreateAndConfirm = computed(() => canCreate.value && canUpdate.value)
const statusOptions = [{ label: '草稿', value: 'draft' }, { label: '已确认', value: 'confirmed' }, { label: '已冲销', value: 'reversed' }] as const
const statusMeta = { draft: { label: '草稿', type: 'warning' }, confirmed: { label: '已确认', type: 'success' }, reversed: { label: '已冲销', type: 'info' } } as const
const getStatusMeta = (status: string) => statusMeta[status as keyof typeof statusMeta] ?? { label: status ? '未知状态' : '—', type: 'info' as const }
const getAcceptanceTypeLabel = (value?: string) => ({ initial: '初验', reinspection: '复验' })[value || ''] ?? (value ? '未知类型' : '—')
const displayDate = (value: unknown) => value == null || value === '' ? '—' : formatDisplayDate(value, '日期异常')
const displayDateTime = (value: unknown) => value == null || value === '' ? '—' : formatDisplayDateTime(value, '日期异常')
const batchStatuses: Record<string, string> = { NOT_CONFIRMED: '尚未确认入库', NO_BATCH_RECORD: '暂无批次记录', RECORDED: '已记录批次' }
const displayInboundPrice = (value?: string | null) => value == null ? '—' : formatBatchPrice(value)

const loading = ref(false)
const total = ref(0)
const list = ref<InboundRow[]>([])
const errorMessage = ref('')
const queryProjectIdError = ref('')
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<QueryParams>({ pageNo: 1, pageSize: 10, inboundNo: undefined, projectId: undefined, deliveryUnit: undefined, status: undefined })
const runLatestListRequest = createLatestRequest()
const capacities = ref<ProjectAcceptanceInboundCapacityVO[]>([])
const capacityLoading = ref(false)
const capacityErrorMessage = ref('')
const capacityProjectId = ref<string>()
let capacityRequestId = 0
const loadCapacities = async (projectId?: string) => {
  const requestId = ++capacityRequestId
  const previousProjectId = capacityProjectId.value
  capacities.value = previousProjectId === projectId ? capacities.value : []
  capacityErrorMessage.value = ''
  capacityProjectId.value = projectId
  if (!projectId) { capacities.value = []; capacityLoading.value = false; return }
  capacityLoading.value = true
  try {
    const next = await ProjectAcceptanceApi.getInboundCapacity(projectId) as ProjectAcceptanceInboundCapacityVO[]
    if (requestId === capacityRequestId) capacities.value = next
  } catch {
    if (requestId === capacityRequestId) capacityErrorMessage.value = '可入库验收批次未更新，请确认项目后重试。'
  } finally {
    if (requestId === capacityRequestId) capacityLoading.value = false
  }
}
const retryCapacities = () => { if (capacityProjectId.value) void loadCapacities(capacityProjectId.value) }
const getList = async () => {
  if (!canQuery.value) { list.value = []; total.value = 0; errorMessage.value = '暂无入库单查看权限，可使用当前已授权的入库办理操作。'; return }
  if (props.warehouseId !== undefined && !currentWarehouseId.value) { errorMessage.value = '当前仓库信息无效，请返回仓库详情重新进入。'; return }
  const normalizedProjectId = queryParams.projectId ? normalizePositiveLong(queryParams.projectId) : undefined
  if (queryParams.projectId && !normalizedProjectId) { queryProjectIdError.value = '请输入有效的正整数 ID'; return }
  queryProjectIdError.value = ''
  if (normalizedProjectId) queryParams.projectId = normalizedProjectId
  const params: ProjectProductInboundPageReqVO = { ...queryParams, warehouseId: currentWarehouseId.value, projectId: normalizedProjectId }
  await Promise.all([
    runLatestListRequest({
      request: async (requestParams: ProjectProductInboundPageReqVO) => { const data = await getUnifiedInboundPage(requestParams); return { ...data, list: data.list.map(toUnifiedInboundRow) } }, args: [params],
      onStart: () => { loading.value = true; errorMessage.value = '' },
      onSuccess: (data: PageResult<InboundRow[]>) => { list.value = data.list; total.value = data.total },
      onError: () => { errorMessage.value = '物料入库列表未更新，已保留当前页面数据。请重新加载。' },
      onFinish: () => { loading.value = false }
    }),
    loadCapacities(normalizedProjectId)
  ])
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); queryProjectIdError.value = ''; handleQuery() }

const detailDrawerVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<InboundRow>()
const { printCustomerName, printCustomerState, loadPrintCustomer, clearPrintCustomer } = useInboundPrintCustomer()
const loadDetailPrintCustomer = () => {
  if (detail.value) void loadPrintCustomer(detail.value.projectId)
}
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  const isCurrentDetail = () => detailDrawerVisible.value && detailId.value === id
  await runLatestDetailRequest({
    request: async (inboundId: string) => {
      const data = toInboundRow(await ProjectProductInboundApi.getInbound(inboundId))
      for (const item of data.items) {
        formatBatchQuantity(item.qty)
        displayInboundPrice(item.unitPrice)
        if (item.netUnitPrice != null) displayInboundPrice(item.netUnitPrice)
        if (item.amount != null) formatBatchAmount(item.amount)
        if (item.netAmount != null) formatBatchAmount(item.netAmount)
      }
      return data
    }, args: [id],
    onStart: () => { clearPrintCustomer(); detail.value = undefined; detailLoading.value = true; detailErrorMessage.value = '' },
    onSuccess: (data: InboundRow) => {
      if (!isCurrentDetail()) return
      detail.value = data
      loadDetailPrintCustomer()
    },
    onError: (cause: unknown) => { if (isCurrentDetail()) { console.error('验收入库详情加载失败', cause); detailErrorMessage.value = '验收入库详情加载失败：无法读取完整明细，请重试。' } },
    onFinish: () => { if (isCurrentDetail()) detailLoading.value = false }
  })
}
const openDetail = async (id: string) => { if (detailId.value !== id) detail.value = undefined; detailId.value = id; detailDrawerVisible.value = true; await loadDetail(id) }
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const clearDetail = () => { clearPrintCustomer(); detailId.value = undefined; detail.value = undefined; detailErrorMessage.value = ''; detailLoading.value = false }

const warehouses = ref<ProjectWarehouseVO[]>([])
const warehousesLoading = ref(false)
const warehouseError = ref('')
const currentWarehouseName = computed(() => warehouses.value.find(item => item.id === currentWarehouseId.value)?.name)
let warehouseRequestId = 0
const loadWarehouses = async () => {
  const requestId = ++warehouseRequestId
  warehousesLoading.value = true; warehouseError.value = ''
  try {
    const data = await ProjectWarehouseApi.getWarehouseSimpleList()
    if (requestId !== warehouseRequestId) return
    if (!Array.isArray(data) || data.some(item => !normalizePositiveLong(item.id) || !item.name?.trim())) throw new Error('仓库选项无效')
    warehouses.value = data.map(item => ({ ...item, id: normalizePositiveLong(item.id)! }))
    if (!warehouses.value.some(item => item.id === currentWarehouseId.value && item.status === 0)) warehouseError.value = '当前仓库不可用，请返回仓库详情核对后重试。'
  } catch { if (requestId === warehouseRequestId) warehouseError.value = '入库仓库加载失败，已保留填写内容，请重试。' }
  finally { if (requestId === warehouseRequestId) warehousesLoading.value = false }
}
const createInboundItem = (): InboundItemFormData => ({ acceptanceRecordId: '', materialId: '', warehouseId: currentWarehouseId.value || '', productName: '', specModel: '', unit: '', qty: '', unitPrice: '', taxRate: '0', remark: '' })
const createEmptyForm = (): InboundFormData => ({ warehouseId: currentWarehouseId.value || '', inboundNo: '', projectId: queryParams.projectId || '', inboundDate: dayjs().format('YYYY-MM-DD'), deliveryUnit: '', customData: {}, remark: '', items: [createInboundItem()] })
const formDialogVisible = ref(false)
const formMode = ref<FormMode>('create')
const formSourceId = ref<string>()
const formLoading = ref(false)
const formSubmitting = ref(false)
const submitIntent = ref<'save' | 'confirm'>('save')
const formLoadErrorMessage = ref('')
const formSubmitErrorMessage = ref('')
let formDetailRequestId = 0
const formCapacityErrorMessage = computed(() => formData.projectId && capacityProjectId.value === normalizePositiveLong(formData.projectId) ? capacityErrorMessage.value : '')
const formRef = ref<FormInstance>()
const formData = reactive<InboundFormData>(createEmptyForm())
const customFieldsValid = ref(true)
const formErrors = reactive({ inboundNo: '', projectId: '', inboundDate: '', customData: '' })
const formSubmitDisabled = computed(() => formLoading.value || formSubmitting.value || !!formLoadErrorMessage.value || warehousesLoading.value || !!warehouseError.value || capacityLoading.value || !!formCapacityErrorMessage.value)
const beforeFormClose = (done: () => void) => { if (!formSubmitting.value) done() }
const clearFormErrors = () => Object.assign(formErrors, { inboundNo: '', projectId: '', inboundDate: '', customData: '' })
const resetFormState = () => { formDetailRequestId += 1; warehouseRequestId += 1; warehouses.value = []; warehousesLoading.value = false; warehouseError.value = ''; Object.assign(formData, createEmptyForm()); formSourceId.value = undefined; formLoading.value = false; formSubmitting.value = false; formLoadErrorMessage.value = ''; formSubmitErrorMessage.value = ''; customFieldsValid.value = true; clearFormErrors(); formRef.value?.resetFields() }
const assignInboundDetail = (data: InboundRow) => Object.assign(formData, {
  inboundNo: data.inboundNo || '', projectId: asLongString(data.projectId), inboundDate: data.inboundDate || '', deliveryUnit: data.deliveryUnit || '',
  customData: data.customData ? { ...data.customData } : {},
  remark: data.remark || '',
  items: (data.items || []).map((item) => ({
    id: asLongString(item.id),
    acceptanceRecordId: asLongString(item.acceptanceRecordId),
    materialId: asLongString(item.materialId),
    warehouseId: asLongString(item.warehouseId),
    warehouseName: item.warehouseName,
    productName: item.productName || '',
    specModel: item.specModel || '',
    unit: item.unit || '',
    qty: String(item.qty ?? ''),
    unitPrice: item.unitPrice == null ? '' : String(item.unitPrice),
    taxRate: taxRateText(item.taxRate),
    savedTaxRate: taxRateText(item.taxRate),
    remark: item.remark || ''
  }))
})
const loadFormDetail = async (sourceId: string) => {
  const requestId = ++formDetailRequestId
  formLoading.value = true; formLoadErrorMessage.value = ''
  const isCurrentRequest = () => requestId === formDetailRequestId && formSourceId.value === sourceId
  try {
    const data = toInboundRow(await ProjectProductInboundApi.getInbound(sourceId))
    if (!isCurrentRequest()) return
    if (data.status !== 'draft') { formLoadErrorMessage.value = '入库状态已变化，仅草稿可以编辑'; return }
    if (!data.items.length || data.items.some(item => asLongString(item.warehouseId) !== currentWarehouseId.value)) {
      formLoadErrorMessage.value = '验收入库草稿明细与当前仓库不一致，不能在此编辑。'; return
    }
    assignInboundDetail(data); await loadCapacities(normalizePositiveLong(formData.projectId))
  } catch { if (isCurrentRequest()) formLoadErrorMessage.value = '验收入库草稿未加载，请重新加载。' }
  finally { if (isCurrentRequest()) formLoading.value = false }
}
const openCreate = async () => { if (!requireCurrentWarehouse()) return; resetFormState(); formMode.value = 'create'; formDialogVisible.value = true; await nextTick(); formRef.value?.clearValidate(); await Promise.all([loadCapacities(normalizePositiveLong(formData.projectId)), loadWarehouses()]) }
const openEdit = async (id: string) => { if (!requireCurrentWarehouse()) return; resetFormState(); formMode.value = 'update'; formSourceId.value = id; formDialogVisible.value = true; await nextTick(); formRef.value?.clearValidate(); await Promise.all([loadFormDetail(id), loadWarehouses()]) }
const retryFormLoad = () => { if (formSourceId.value) void loadFormDetail(formSourceId.value) }
const handleFormProjectChange = () => { formData.items = [createInboundItem()]; void loadCapacities(normalizePositiveLong(formData.projectId)) }
const getCapacity = (acceptanceRecordId?: string) => capacities.value.find((item) => asLongString(item.acceptanceRecordId) === acceptanceRecordId)
const addInboundItem = () => formData.items.push(createInboundItem())
const removeInboundItem = (index: number) => { if (formData.items.length > 1) formData.items.splice(index, 1) }
type MaterialAutofillField = 'materialName' | 'specModel' | 'unit' | 'referencePrice'
const materialFieldValue = (material: ProjectMaterialVO | undefined, field: MaterialAutofillField) => {
  const value = material?.[field]
  return value == null ? '' : String(value).trim()
}
const isMaterialFieldLocked = (row: InboundItemFormData, field: MaterialAutofillField) => Boolean(materialFieldValue(row.selectedMaterial, field))
const getInboundReference = (row: InboundItemFormData) => {
  const price = materialFieldValue(row.selectedMaterial, 'referencePrice')
  if (!isValidPrice(price) || !/[1-9]/.test(price)) return undefined
  const rate = taxRateText(row.selectedMaterial?.taxRate)
  if (taxRateError(rate) || (isTaxRateLocked(row.savedTaxRate) && rate !== row.savedTaxRate)) return undefined
  return { price, rate }
}
const setInboundPriceSource = (row: InboundItemFormData, useReference: boolean) => {
  if (!useReference) {
    row.referencePriceSelected = false
    row.taxRate = taxRateText(row.savedTaxRate)
    return
  }
  const reference = getInboundReference(row)
  if (!reference) return
  row.referencePriceSelected = true
  row.unitPrice = reference.price
  row.taxRate = reference.rate
}
const selectInboundMaterial = (row: InboundItemFormData, materialId: string) => {
  if (materialId === row.materialId) return
  row.materialId = materialId
  row.selectedMaterial = undefined
  row.materialSelectionPending = !!materialId
  row.referencePriceSelected = false
  if (!isTaxRateLocked(row.savedTaxRate)) {
    row.unitPrice = ''
    row.taxRate = '0'
  }
}
const handleInboundMaterialChange = (row: InboundItemFormData, material?: ProjectMaterialVO) => {
  if (!material || String(material.id) !== row.materialId) return
  row.selectedMaterial = material
  if (!row.materialSelectionPending) return
  row.materialSelectionPending = false
  const fields = [
    ['materialName', 'productName'],
    ['specModel', 'specModel'],
    ['unit', 'unit']
  ] as const
  for (const [source, target] of fields) {
    const value = materialFieldValue(material, source)
    if (value) row[target] = value
  }
  setInboundPriceSource(row, true)
}
const validateInboundItems = () => {
  if (!formData.items.length) return '至少需要一条入库明细'
  const requestedByAcceptanceId = new Map<string, string[]>()
  for (const [index, item] of formData.items.entries()) {
    const row = index + 1
    const capacity = getCapacity(item.acceptanceRecordId)
    if (!normalizePositiveLong(item.acceptanceRecordId) || !capacity) return `第 ${row} 条明细请选择有效的验收来源`
    if (!normalizePositiveLong(item.materialId)) return `第 ${row} 条明细请选择物料`
    if (item.materialSelectionPending) return `第 ${row} 条明细的物料资料尚未加载，请核对所选物料`
    if (!currentWarehouseId.value || formData.warehouseId !== currentWarehouseId.value || item.warehouseId !== currentWarehouseId.value || !warehouses.value.some(warehouse => warehouse.id === item.warehouseId && warehouse.status === 0)) return `第 ${row} 条明细入库仓库必须为当前可用仓库`
    item.productName = item.productName.trim(); item.qty = item.qty.trim(); item.unitPrice = item.unitPrice.trim()
    if (!item.productName) return `第 ${row} 条明细请输入成品名称`
    if (!item.qty) return `第 ${row} 条明细请输入入库数量`
    const quantityError = getQuantityValidationError(item.qty)
    if (quantityError) return `第 ${row} 条明细的入库数量${quantityError}`
    if (quantityExceeds(item.qty, capacity.availableQty)) return `第 ${row} 条明细不能超过验收批次剩余可入库数量`
    if (!item.id && !item.unitPrice && getInboundReference(item)) return `第 ${row} 条明细请输入含税单价或引用物料参考价`
    if (item.unitPrice && !isValidPrice(item.unitPrice)) return `第 ${row} 条明细的单价格式不正确，最多 16 位整数和 8 位小数`
    const rateError = taxRateError(item.taxRate)
    if (rateError) return `第 ${row} 条明细${rateError}`
    const requested = requestedByAcceptanceId.get(item.acceptanceRecordId) || []; requested.push(item.qty); requestedByAcceptanceId.set(item.acceptanceRecordId, requested)
  }
  for (const [acceptanceRecordId, quantities] of requestedByAcceptanceId) {
    const capacity = getCapacity(acceptanceRecordId)!
    if (sumScaledQuantities(quantities) > toScaledQuantity(capacity.availableQty)) return `验收批次 ${capacity.acceptanceNo} 的明细合计超过剩余可入库数量`
  }
  return ''
}
const validateForm = () => {
  clearFormErrors(); formData.inboundNo = formData.inboundNo.trim(); formData.projectId = formData.projectId.trim()
  if (!formData.inboundNo) formErrors.inboundNo = '请输入入库单号'
  if (!normalizePositiveLong(formData.projectId)) formErrors.projectId = '请输入有效的正整数 ID'
  if (!formData.inboundDate) formErrors.inboundDate = '请选择入库日期'
  if (!customFieldsValid.value) formErrors.customData = '请修正空字段名称或重复字段名称'
  if (Object.values(formErrors).some(Boolean)) return false
  const itemError = validateInboundItems(); if (itemError) message.warning(itemError)
  return !itemError
}
const buildPayload = (): ProjectProductInboundSaveReqVO => ({
  ...(formSourceId.value ? { id: formSourceId.value } : {}), warehouseId: formData.warehouseId, inboundNo: formData.inboundNo, projectId: normalizePositiveLong(formData.projectId)!, inboundDate: formData.inboundDate,
  deliveryUnit: formData.deliveryUnit.trim() || undefined,
  customData: Object.keys(formData.customData).length ? { ...formData.customData } : undefined, remark: formData.remark.trim() || undefined,
  items: formData.items.map((item) => ({
    ...(item.id ? { id: item.id } : {}),
    acceptanceRecordId: normalizePositiveLong(item.acceptanceRecordId)!,
    materialId: normalizePositiveLong(item.materialId)!,
    warehouseId: normalizePositiveLong(item.warehouseId)!,
    productName: item.productName,
    specModel: item.specModel.trim() || undefined,
    unit: item.unit.trim() || undefined,
    qty: item.qty,
    unitPrice: item.unitPrice || undefined,
    taxRate: item.taxRate.trim() || '0',
    ...(item.referencePriceSelected ? { referencePriceSelected: true } : {}),
    remark: item.remark.trim() || undefined
  }))
})
const saveInboundDraft = async (current: number) => {
  const payload = buildPayload()
  if (formMode.value === 'create') {
    const id = await ProjectProductInboundApi.createInbound(payload)
    const normalizedId = normalizePositiveLong(id)
    if (!normalizedId) throw new Error('入库草稿创建未返回有效 ID')
    if (current === formDetailRequestId) { formSourceId.value = normalizedId; formMode.value = 'update' }
    return normalizedId
  }
  const result = await ProjectProductInboundApi.updateInbound(payload)
  if (result !== true) throw new Error('入库草稿更新未成功')
  return payload.id!
}
const submitInbound = async (intent: 'save' | 'confirm') => {
  if (formSubmitDisabled.value || !validateForm()) return
  if (intent === 'confirm' && !canCreateAndConfirm.value) { message.warning('确认入库需要新增和确认权限'); return }
  const current = formDetailRequestId
  formSubmitting.value = true; submitIntent.value = intent; formSubmitErrorMessage.value = ''
  try {
    const id = await saveInboundDraft(current)
    if (current !== formDetailRequestId) return
    if (intent === 'confirm') {
      const confirmed = await confirmProjectAction((content) => message.confirm(content), `确认入库单 ${formData.inboundNo} 吗？确认后将增加库存。`)
      if (current !== formDetailRequestId) return
      if (!confirmed) { message.success('入库草稿已保存'); await getList(); return }
      try { const result = await ProjectProductInboundApi.confirmInbound(id); if (result !== true) throw new Error('入库确认未成功') }
      catch { if (current === formDetailRequestId) { formSubmitErrorMessage.value = '入库草稿已保存，但确认失败，请重试确认。'; await getList() }; return }
      if (current !== formDetailRequestId) return
      message.success('验收批次已确认入库')
    } else message.success('验收入库草稿已保存')
    formDialogVisible.value = false; await getList()
  } catch { if (current === formDetailRequestId) formSubmitErrorMessage.value = '验收入库保存失败，已填写内容仍保留，请重试。' }
  finally { if (current === formDetailRequestId) formSubmitting.value = false }
}

const actionLoading = ref(false)
const actionLoadingId = ref<string>()
const actionErrorMessage = ref('')
const lastAction = ref<{ row: InboundRow; kind: RowActionKind }>()
const executeRowAction = async (row: InboundRow, kind: RowActionKind) => {
  if (actionLoading.value) return
  const id = asLongString(row.id); actionLoading.value = true; actionLoadingId.value = rowKey(row); actionErrorMessage.value = ''; lastAction.value = { row, kind }
  try {
    const actionId = normalizePositiveLong(id)
    if (!actionId) throw new Error('入库单 ID 无效')
    const isPurchase = row.inboundType === 'purchase'
    const current = isPurchase ? await PurchaseInboundApi.get(actionId) : toInboundRow(await ProjectProductInboundApi.getInbound(actionId))
    if (current.status !== 'draft') throw new Error('入库状态已变化，仅草稿可以确认或删除')
    const content = kind === 'confirm' ? `确认入库单 ${current.inboundNo} 吗？确认后将增加库存。` : `确认删除入库草稿 ${current.inboundNo} 吗？删除后不可恢复。`
    const confirmed = await confirmProjectAction((messageContent) => message.confirm(messageContent), content)
    if (!confirmed) return
    const result = isPurchase
      ? kind === 'confirm' ? await PurchaseInboundApi.confirm(actionId) : await PurchaseInboundApi.delete(actionId)
      : kind === 'confirm' ? await ProjectProductInboundApi.confirmInbound(actionId) : await ProjectProductInboundApi.deleteInbound(actionId)
    if (result !== true) throw new Error(`${kind === 'confirm' ? '确认入库' : '删除草稿'}未成功`)
    message.success(kind === 'confirm' ? '入库单已确认' : '入库草稿已删除')
    lastAction.value = undefined; await getList()
    if (!isPurchase && detailDrawerVisible.value && detailId.value === id) await loadDetail(id)
    if (isPurchase) await purchaseDetailRef.value?.refreshIfOpen(id)
  } catch (error) { actionErrorMessage.value = error instanceof Error ? error.message : '入库操作失败，页面数据已保留。' }
  finally { actionLoading.value = false; actionLoadingId.value = undefined }
}
const retryAction = () => { if (lastAction.value) void executeRowAction(lastAction.value.row, lastAction.value.kind) }

const reversalRef = ref<InstanceType<typeof InboundReversalDialog>>()
const reversalProcessRef = ref<InstanceType<typeof ApprovalProcessSettings>>()
const canConfigureReversalProcess = computed(() => checkPermi(['project:object-def:create', 'project:object-def:update']))
const openReversal = (row: InboundRow) => {
  if (!canQuery.value || !requireCurrentWarehouse() || !['confirmed', 'reversed'].includes(row.status)) return
  void reversalRef.value?.open(row)
}
const refreshReversalList = async () => { await getList(); return !errorMessage.value }

onMounted(getList)
</script>
