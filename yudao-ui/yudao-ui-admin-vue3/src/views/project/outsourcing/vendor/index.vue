<template>
  <div class="outsourcing-page">
    <header class="outsourcing-hero">
      <div class="outsourcing-hero__copy">
        <p>OUTSOURCING NETWORK · 外协资源档案</p>
        <div class="outsourcing-hero__title">
          <span aria-hidden="true"><Icon icon="ep:office-building" :size="25" /></span>
          <div>
            <h1>外协供应商</h1>
            <small>维护供应商身份、税务和联系人信息，为外协订单保留稳定、可追溯的合作方快照。</small>
          </div>
        </div>
      </div>
      <div class="outsourcing-hero__actions">
        <div class="outsourcing-hero__context">
          <span>默认视图</span>
          <strong>供应商档案</strong>
        </div>
        <el-button
          type="primary"
          v-hasPermi="['project:outsourcing-vendor:create']"
          @click="openForm('create')"
        >
          <Icon class="mr-5px" icon="ep:plus" />新增供应商
        </el-button>
      </div>
      <div class="outsourcing-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <nav class="outsourcing-flow" aria-label="外协业务流程">
      <span class="is-active"><b>01</b>供应商</span>
      <span><b>02</b>外协订单</span>
      <span><b>03</b>外协发料</span>
      <span><b>04</b>外协收货</span>
      <span><b>05</b>对账结算</span>
    </nav>

    <ContentWrap class="outsourcing-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="outsourcing-section-heading">
        <div><span>FILTERS</span><h2>筛选供应商</h2></div>
        <p>按编码、名称或合作状态定位供应商档案</p>
      </div>
    <el-form
      ref="queryFormRef"
      class="outsourcing-filter-form -mb-15px"
      :inline="true"
      :model="queryParams"
      label-width="90px"
    >
      <el-form-item label="供应商编码" prop="vendorCode">
        <el-input
          v-model="queryParams.vendorCode"
          class="!w-220px"
          clearable
          placeholder="请输入供应商编码"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="供应商名称" prop="name">
        <el-input
          v-model="queryParams.name"
          class="!w-220px"
          clearable
          placeholder="请输入供应商名称"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" class="!w-150px" clearable placeholder="全部状态">
          <el-option label="启用" value="ACTIVE" />
          <el-option label="已停用" value="DISABLED" />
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
        <div>
          <span>VENDOR REGISTER</span>
          <h2>供应商档案列表</h2>
        </div>
        <div class="outsourcing-result-count" aria-live="polite">
          <span>筛选结果</span><strong>{{ total }}</strong><small>家</small>
        </div>
      </div>
      <section v-if="errorMessage" class="outsourcing-state" role="alert">
        <span><Icon icon="ep:warning" :size="26" /></span>
        <div><strong>供应商列表暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button plain type="primary" @click="getList">重新加载</el-button>
      </section>
      <div v-if="!errorMessage || list.length" class="outsourcing-table-shell">
        <el-table v-loading="loading" class="outsourcing-table" :data="list">
        <el-table-column fixed="left" label="供应商编码" min-width="150" prop="vendorCode" show-overflow-tooltip />
        <el-table-column
          label="供应商名称"
          min-width="200"
          prop="vendorName"
          show-overflow-tooltip
        />
        <el-table-column align="center" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" effect="plain">
              {{ vendorStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="联系人" min-width="120" prop="contactName" />
        <el-table-column label="联系电话" min-width="150" prop="contactPhone" />
        <el-table-column align="right" label="默认税率" width="120">
          <template #default="{ row }">
            {{ formatDecimalDisplay(row.defaultTaxRate, '-') }}<span v-if="row.defaultTaxRate">%</span>
          </template>
        </el-table-column>
        <el-table-column align="center" fixed="right" label="操作" width="260">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button
              :disabled="actionLoading"
              link
              type="primary"
              v-hasPermi="['project:outsourcing-vendor:update']"
              @click="openForm('update', row.id)"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 'ACTIVE'"
              :disabled="actionLoading"
              link
              type="warning"
              v-hasPermi="['project:outsourcing-vendor:update']"
              @click="openReasonDialog('disable', row)"
            >
              停用
            </el-button>
            <el-button
              :disabled="actionLoading"
              link
              type="danger"
              v-hasPermi="['project:outsourcing-vendor:delete']"
              @click="openReasonDialog('delete', row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
          <template #empty>
            <div class="outsourcing-empty">
              <span><Icon icon="ep:office-building" :size="30" /></span>
              <strong>当前没有符合条件的供应商</strong>
              <p>可调整筛选条件，或在权限允许时新增供应商档案。</p>
              <el-button
                v-hasPermi="['project:outsourcing-vendor:create']"
                link
                type="primary"
                @click="openForm('create')"
              >新增供应商</el-button>
            </div>
          </template>
        </el-table>
      </div>
      <div class="outsourcing-pagination">
        <span>共 {{ total }} 家供应商</span>
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </div>
    </ContentWrap>

    <el-drawer v-model="detailVisible" class="outsourcing-detail-drawer" destroy-on-close size="520px">
      <template #header>
        <div class="outsourcing-drawer-title">
          <span>VENDOR PROFILE</span>
          <strong>{{ detail?.vendorName || '供应商详情' }}</strong>
          <small>{{ detail?.vendorCode || '正在读取供应商档案' }}</small>
        </div>
      </template>
      <div v-loading="detailLoading" class="outsourcing-detail">
        <section v-if="detailErrorMessage" class="outsourcing-state" role="alert">
          <span><Icon icon="ep:warning" :size="24" /></span>
          <div><strong>供应商详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
          <el-button plain type="primary" @click="retryDetail">重试</el-button>
        </section>
        <template v-else-if="detail">
          <div class="outsourcing-detail__summary">
            <article>
              <span>合作状态</span>
              <strong>{{ vendorStatusLabel(detail.status) }}</strong>
              <small>当前供应商可用状态</small>
            </article>
            <article>
              <span>默认税率</span>
              <strong>{{ formatDecimalDisplay(detail.defaultTaxRate, '-') }}</strong>
              <small v-if="detail.defaultTaxRate !== undefined">%</small>
            </article>
          </div>
          <section class="outsourcing-detail__section">
            <header><Icon icon="ep:document" /><h3>供应商基础信息</h3></header>
            <dl class="outsourcing-detail-grid">
              <div><dt>供应商编码</dt><dd>{{ detail.vendorCode }}</dd></div>
              <div><dt>供应商名称</dt><dd>{{ detail.vendorName }}</dd></div>
              <div><dt>联系人</dt><dd>{{ detail.contactName || '-' }}</dd></div>
              <div><dt>联系电话</dt><dd>{{ detail.contactPhone || '-' }}</dd></div>
              <div><dt>纳税人识别号</dt><dd>{{ detail.taxNumber || '-' }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(detail.createTime, detail.createTime == null || detail.createTime === '' ? '-' : '日期异常') }}</dd></div>
              <div><dt>更新时间</dt><dd>{{ formatDisplayDateTime(detail.updateTime, detail.updateTime == null || detail.updateTime === '' ? '-' : '日期异常') }}</dd></div>
            </dl>
          </section>
          <section class="outsourcing-detail__section">
            <header><Icon icon="ep:chat-line-square" /><h3>备注</h3></header>
            <p class="outsourcing-detail__copy">{{ detail.remark || '暂无备注' }}</p>
          </section>
        </template>
      </div>
      <template #footer>
        <div class="outsourcing-drawer-footer">
          <el-button @click="detailVisible = false">关闭</el-button>
          <el-button
            v-if="detail"
            type="primary"
            v-hasPermi="['project:outsourcing-vendor:update']"
            @click="editDetail"
          >编辑供应商</el-button>
        </div>
      </template>
    </el-drawer>

  <Dialog
    v-model="formVisible"
    :title="formMode === 'create' ? '新增外协供应商' : '编辑外协供应商'"
    width="720px"
  >
    <div v-loading="formLoading">
      <div class="outsourcing-form-intro">
        <div>
          <span>{{ formMode === 'create' ? 'NEW VENDOR' : 'VENDOR UPDATE' }}</span>
          <strong>{{ formMode === 'create' ? '建立供应商档案' : '更新供应商档案' }}</strong>
        </div>
        <p>保存失败时保留当前填写内容，可直接重试。</p>
      </div>
      <div v-if="formErrorMessage" class="mb-16px flex items-center gap-12px">
        <el-alert :closable="false" :title="formErrorMessage" show-icon type="error" />
        <el-button v-if="editingId && formLoadFailed" plain type="primary" @click="loadVendor(editingId)">
          重新加载
        </el-button>
      </div>
      <el-form
        ref="vendorFormRef"
        class="outsourcing-form"
        :model="formData"
        :rules="formRules"
        label-position="top"
      >
        <section class="outsourcing-form__section">
          <header><span>01</span><div><h3>身份与联络</h3><p>供应商编码和名称用于后续订单快照，联系人信息便于业务协同。</p></div></header>
          <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="供应商编码" prop="vendorCode">
              <el-input v-model="formData.vendorCode" :maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="供应商名称" prop="name">
              <el-input v-model="formData.name" :maxlength="200" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="联系人" prop="contactName">
              <el-input v-model="formData.contactName" :maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="联系电话" prop="contactPhone">
              <el-input v-model="formData.contactPhone" :maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="纳税人识别号" prop="taxNumber">
              <el-input v-model="formData.taxNumber" :maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="默认税率" prop="defaultTaxRate">
              <el-input
                v-model="formData.defaultTaxRate"
                inputmode="decimal"
                placeholder="0 至 100，最多 4 位小数"
                class="!w-100%"
              ><template #append>%</template></el-input>
            </el-form-item>
          </el-col>
          </el-row>
        </section>
        <section class="outsourcing-form__section">
          <header><span>02</span><div><h3>补充说明</h3><p>记录合作约定或需要后续订单人员注意的事项。</p></div></header>
          <el-form-item label="备注" prop="remark">
            <el-input v-model="formData.remark" :maxlength="500" :rows="3" show-word-limit type="textarea" />
          </el-form-item>
        </section>
      </el-form>
    </div>
    <template #footer>
      <div class="outsourcing-form-footer">
        <span>必填信息完成后保存供应商档案。</span>
        <div>
          <el-button :disabled="formLoading || submitLoading" @click="formVisible = false">取消</el-button>
          <el-button :disabled="formLoading || formLoadFailed" :loading="submitLoading" type="primary" @click="submitForm">保存供应商</el-button>
        </div>
      </div>
    </template>
  </Dialog>

  <Dialog
    v-model="reasonVisible"
    :title="reasonAction === 'disable' ? '停用供应商' : '删除供应商'"
    width="520px"
  >
    <el-alert
      :closable="false"
      class="mb-16px"
      show-icon
      :title="
        reasonAction === 'disable'
          ? '停用后不能用于新建外协订单。'
          : '删除后不可恢复，已被订单引用的供应商不能删除。'
      "
      type="warning"
    />
    <el-alert
      v-if="reasonErrorMessage"
      :closable="false"
      class="mb-16px"
      :title="reasonErrorMessage"
      show-icon
      type="error"
    />
    <el-form label-width="90px">
      <el-form-item label="供应商">
        <el-input :model-value="reasonTarget?.vendorName" disabled />
      </el-form-item>
      <el-form-item label="操作原因" required>
        <el-input v-model="reason" :rows="4" placeholder="请输入原因" type="textarea" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="actionLoading" @click="reasonVisible = false">取消</el-button>
      <el-button :loading="actionLoading" type="danger" @click="submitReasonAction">确认</el-button>
    </template>
  </Dialog>
  </div>
</template>

<style lang="scss" scoped>
.outsourcing-page {
  min-width: 0;
  min-height: 100%;
  padding: 4px 4px 28px;
  color: var(--ui-text);
  background: var(--ui-canvas);
}
.outsourcing-hero {
  position: relative;
  display: flex;
  min-height: 132px;
  align-items: center;
  justify-content: space-between;
  gap: 32px;
  margin-bottom: 12px;
  padding: 22px 24px 26px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}
.outsourcing-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.outsourcing-hero__copy > p,
.outsourcing-section-heading span,
.outsourcing-data-card__header > div:first-child > span,
.outsourcing-form-intro span,
.outsourcing-drawer-title span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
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
.outsourcing-section-heading p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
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
.outsourcing-drawer-title strong { color: var(--ui-navy-950); font-size: 18px; }
.outsourcing-drawer-title small { color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-detail { display: grid; gap: 16px; min-width: 0; }
.outsourcing-detail .outsourcing-state { margin: 0; }
.outsourcing-detail__summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.outsourcing-detail__summary article { min-height: 92px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.outsourcing-detail__summary span, .outsourcing-detail__summary small { display: block; color: var(--ui-text-secondary); font-size: 11px; }
.outsourcing-detail__summary strong { display: inline-block; margin-top: 7px; color: var(--ui-navy-900); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 22px; font-variant-numeric: tabular-nums; }
.outsourcing-detail__section, .outsourcing-form__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.outsourcing-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.outsourcing-detail__section h3, .outsourcing-form__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.outsourcing-detail-grid { display: grid; gap: 0; margin: 0; }
.outsourcing-detail-grid > div { display: grid; grid-template-columns: 128px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.outsourcing-detail-grid dt, .outsourcing-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.outsourcing-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.outsourcing-detail__copy { margin: 0; color: var(--ui-text); font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.outsourcing-drawer-footer { display: flex; justify-content: flex-end; gap: 10px; }
.outsourcing-form-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.outsourcing-form-intro strong { display: block; margin-top: 5px; color: var(--ui-navy-950); font-size: 18px; }
.outsourcing-form-intro p { max-width: 390px; margin: 0; color: var(--ui-text-secondary); font-size: 12px; text-align: right; }
.outsourcing-form { display: grid; gap: 16px; }
.outsourcing-form__section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.outsourcing-form__section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.outsourcing-form__section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.outsourcing-form-footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.outsourcing-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .outsourcing-form-footer > div { display: flex; gap: 10px; }
.outsourcing-page :deep(.el-button:focus-visible), .outsourcing-page :deep(.el-input__wrapper:focus-within), .outsourcing-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .outsourcing-page { padding: 0 0 24px; } .outsourcing-flow { overflow-x: auto; grid-template-columns: repeat(5, minmax(150px, 1fr)); } }
@media (max-width: 960px) { .outsourcing-hero, .outsourcing-section-heading, .outsourcing-data-card__header, .outsourcing-pagination, .outsourcing-form-intro { align-items: flex-start; flex-direction: column; } .outsourcing-hero__actions { width: 100%; justify-content: space-between; } .outsourcing-hero__context { padding-right: 0; border-right: 0; text-align: left; } .outsourcing-result-count { padding-left: 0; border-left: 0; } .outsourcing-form-intro p { text-align: left; } }
@media (max-width: 767px) { .outsourcing-hero__actions, .outsourcing-form-footer { align-items: stretch; flex-direction: column; } .outsourcing-state { display: flex; align-items: stretch; flex-direction: column; } .outsourcing-detail__summary { grid-template-columns: 1fr; } .outsourcing-form-footer > div { justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .outsourcing-page *, .outsourcing-page *::before, .outsourcing-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import {
  ProjectOutsourcingVendorApi,
  type ProjectOutsourcingVendorPageReqVO,
  type ProjectOutsourcingVendorSaveReqVO,
  type ProjectOutsourcingVendorVO
} from '@/api/project/outsourcing/vendor'
import {
  createVendorActionRequestLifecycle,
  normalizeVendorReason
} from './actions'

defineOptions({ name: 'ProjectOutsourcingVendor' })

const vendorStatusLabel = (status?: string) => status === 'ACTIVE' ? '启用' : status === 'DISABLED' ? '已停用' : '未知状态'

const message = useMessage()
const loading = ref(false)
const errorMessage = ref('')
const list = ref<ProjectOutsourcingVendorVO[]>([])
const total = ref(0)
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectOutsourcingVendorPageReqVO>({ pageNo: 1, pageSize: 10 })
let latestListRequest = 0

const getList = async () => {
  const requestId = ++latestListRequest
  loading.value = true
  errorMessage.value = ''
  try {
    const data = await ProjectOutsourcingVendorApi.getVendorPage(queryParams)
    if (requestId !== latestListRequest) return
    list.value = data.list
    total.value = data.total
  } catch (error) {
    if (requestId !== latestListRequest) return
    errorMessage.value = '外协供应商加载失败，请重试'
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

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectOutsourcingVendorVO>()
let latestDetailRequest = 0
const loadDetail = async (id: string) => {
  const requestId = ++latestDetailRequest
  detailLoading.value = true
  detailErrorMessage.value = ''
  detail.value = undefined
  try {
    const data = await ProjectOutsourcingVendorApi.getVendor(id)
    if (requestId !== latestDetailRequest) return
    detail.value = data
  } catch (error) {
    if (requestId !== latestDetailRequest) return
    detailErrorMessage.value =
      error instanceof Error ? error.message : '供应商详情加载失败，请重试'
  } finally {
    if (requestId === latestDetailRequest) detailLoading.value = false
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
const editDetail = () => {
  if (!detail.value) throw new Error('供应商详情未加载')
  const id = detail.value.id
  detailVisible.value = false
  openForm('update', id)
}

type FormMode = 'create' | 'update'
const formMode = ref<FormMode>('create')
const formVisible = ref(false)
const formLoading = ref(false)
const formLoadFailed = ref(false)
const formErrorMessage = ref('')
const submitLoading = ref(false)
const editingId = ref<string>()
const vendorFormRef = ref<FormInstance>()
interface VendorFormData {
  id?: string
  vendorCode: string
  name: string
  contactName: string
  contactPhone: string
  taxNumber: string
  defaultTaxRate: string
  remark: string
}
const emptyForm = (): VendorFormData => ({
  id: undefined,
  vendorCode: '',
  name: '',
  contactName: '',
  contactPhone: '',
  taxNumber: '',
  defaultTaxRate: '0',
  remark: ''
})
const formData = reactive(emptyForm())
const normalizeTaxRate = (value: string) => {
  const normalized = value.trim()
  const match = /^(\d{1,3})(?:\.(\d{1,4}))?$/.exec(normalized)
  if (!match) throw new Error('默认税率必须是 0 至 100，且最多 4 位小数')
  const scaled = BigInt(match[1]) * 10000n + BigInt((match[2] || '').padEnd(4, '0'))
  if (scaled > 1000000n) throw new Error('默认税率不能超过 100')
  return normalized
}
const validateTaxRate: FormItemRule['validator'] = (_rule, value, callback) => {
  try {
    normalizeTaxRate(typeof value === 'string' ? value : '')
    callback()
  } catch (error) {
    callback(error instanceof Error ? error : new Error('默认税率不正确'))
  }
}
const formRules: FormRules = {
  vendorCode: [{ required: true, message: '请输入供应商编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入供应商名称', trigger: 'blur' }],
  defaultTaxRate: [
    { required: true, message: '请输入默认税率', trigger: 'blur' },
    { validator: validateTaxRate, trigger: 'blur' }
  ]
}

const resetForm = () => Object.assign(formData, emptyForm())
const loadVendor = async (id: string) => {
  formLoading.value = true
  formLoadFailed.value = false
  formErrorMessage.value = ''
  try {
    const data = await ProjectOutsourcingVendorApi.getVendor(id)
    Object.assign(formData, {
      id: data.id,
      vendorCode: data.vendorCode,
      name: data.vendorName,
      contactName: data.contactName ?? '',
      contactPhone: data.contactPhone ?? '',
      taxNumber: data.taxNumber ?? '',
      defaultTaxRate: data.defaultTaxRate ?? '0',
      remark: data.remark ?? ''
    })
  } catch (error) {
    formLoadFailed.value = true
    formErrorMessage.value = '供应商详情加载失败，请重试'
  } finally {
    formLoading.value = false
  }
}

const openForm = (mode: FormMode, id?: string) => {
  formMode.value = mode
  editingId.value = id
  resetForm()
  formLoadFailed.value = false
  formErrorMessage.value = ''
  formVisible.value = true
  if (mode === 'update') {
    if (!id) throw new Error('编辑供应商时缺少 ID')
    void loadVendor(id)
  }
}

const optionalText = (value: string) => value.trim() || undefined
const submitForm = async () => {
  if (!(await vendorFormRef.value?.validate())) return
  let defaultTaxRate: string
  try {
    defaultTaxRate = normalizeTaxRate(formData.defaultTaxRate)
  } catch (error) {
    formErrorMessage.value = error instanceof Error ? error.message : '默认税率不正确'
    return
  }
  const data: ProjectOutsourcingVendorSaveReqVO = {
    id: formData.id,
    vendorCode: formData.vendorCode.trim(),
    name: formData.name.trim(),
    contactName: optionalText(formData.contactName),
    contactPhone: optionalText(formData.contactPhone),
    taxNumber: optionalText(formData.taxNumber),
    defaultTaxRate,
    remark: optionalText(formData.remark)
  }
  submitLoading.value = true
  formLoadFailed.value = false
  formErrorMessage.value = ''
  try {
    if (formMode.value === 'create') await ProjectOutsourcingVendorApi.createVendor(data)
    else await ProjectOutsourcingVendorApi.updateVendor(data)
    formVisible.value = false
    message.success(formMode.value === 'create' ? '供应商已创建' : '供应商已更新')
    await getList()
  } catch (error) {
    formErrorMessage.value =
      error instanceof Error ? error.message : '供应商保存失败，已填写内容仍保留，请重试'
  } finally {
    submitLoading.value = false
  }
}

type ReasonAction = 'disable' | 'delete'
const actionLoading = ref(false)
const reasonVisible = ref(false)
const reasonAction = ref<ReasonAction>('disable')
const reasonTarget = ref<ProjectOutsourcingVendorVO>()
const reason = ref('')
const reasonErrorMessage = ref('')
const vendorActionRequest = createVendorActionRequestLifecycle()
const openReasonDialog = (action: ReasonAction, row: ProjectOutsourcingVendorVO) => {
  vendorActionRequest.begin()
  reasonAction.value = action
  reasonTarget.value = row
  reason.value = ''
  reasonErrorMessage.value = ''
  reasonVisible.value = true
}
watch(reasonVisible, (visible) => {
  if (!visible) {
    vendorActionRequest.finish()
    reasonErrorMessage.value = ''
  }
})

const submitReasonAction = async () => {
  const target = reasonTarget.value
  if (!target) throw new Error('未选择供应商')
  let normalizedReason: string
  try {
    normalizedReason = normalizeVendorReason(reason.value)
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '原因不合法')
    return
  }

  actionLoading.value = true
  reasonErrorMessage.value = ''
  try {
    await vendorActionRequest.run((requestId) =>
      reasonAction.value === 'disable'
        ? ProjectOutsourcingVendorApi.disableVendor(target.id, normalizedReason, requestId)
        : ProjectOutsourcingVendorApi.deleteVendor(target.id, normalizedReason, requestId)
    )
    reasonVisible.value = false
    message.success(reasonAction.value === 'disable' ? '供应商已停用' : '供应商已删除')
    await getList()
  } catch (error) {
    reasonErrorMessage.value =
      error instanceof Error ? error.message : '供应商操作失败，原因已保留，请重试'
  } finally {
    actionLoading.value = false
  }
}

onMounted(getList)
</script>
