<template>
  <div class="dispatch-history-page">
    <header class="dispatch-history-header">
      <div class="dispatch-history-header__copy">
        <p class="dispatch-history-header__eyebrow">生产执行 · 责任审计</p>
        <div class="dispatch-history-header__title-row">
          <span class="dispatch-history-header__icon" aria-hidden="true">
            <Icon icon="ep:connection" :size="24" />
          </span>
          <div>
            <h1>派工历史</h1>
            <p class="dispatch-history-header__description">
              只读追踪责任部门、负责人和进度的每次变更。
            </p>
          </div>
        </div>
      </div>
      <div class="dispatch-history-header__meta">
        <span class="dispatch-history-header__meta-dot" aria-hidden="true"></span>
        <div><span>记录属性</span><strong>永久只读审计</strong></div>
      </div>
      <div class="dispatch-history-header__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="dispatch-history-filter" :body-style="{ padding: '20px 22px 5px' }">
      <div class="dispatch-history-card-heading">
        <div><span>FILTERS</span><h2>筛选派工记录</h2></div>
        <p>支持按项目、工序任务和动作类型定位责任变更</p>
      </div>
      <el-form
        ref="queryFormRef"
        class="dispatch-history-filter__form -mb-15px"
        :inline="true"
        :model="queryParams"
        label-width="90px"
      >
        <el-form-item :error="longFilterErrors.projectId" label="项目" prop="projectId">
          <ProjectSelect
            v-model="queryParams.projectId"
            class="!w-240px"
          />
        </el-form-item>
        <el-form-item :error="longFilterErrors.processTaskId" label="工序任务" prop="processTaskId">
          <FilterProcessTaskSelect v-model="queryParams.processTaskId" :project-id="queryParams.projectId" data-field="query-processTaskId" />
        </el-form-item>
        <el-form-item label="派工动作" prop="actionType">
          <el-select
            v-model="queryParams.actionType"
            class="!w-180px"
            clearable
            placeholder="全部动作"
          >
            <el-option
              v-for="option in actionOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button data-test="dispatch-history-query" type="primary" @click="handleQuery">
            <Icon class="mr-5px" icon="ep:search" />搜索
          </el-button>
          <el-button data-test="dispatch-history-reset" @click="resetQuery">
            <Icon class="mr-5px" icon="ep:refresh" />重置
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="dispatch-history-card" :body-style="{ padding: '0' }">
      <div class="dispatch-history-card__header">
        <div>
          <span>AUDIT REGISTER</span>
          <h2>派工变更记录</h2>
          <p>动作、责任人、部门、进度和操作时间均来自不可编辑的历史记录。</p>
        </div>
        <div class="dispatch-history-result-count" aria-live="polite">
          <span>筛选结果</span><strong>{{ total }}</strong><small>条</small>
        </div>
      </div>
      <div v-if="errorMessage" class="dispatch-history-error" role="alert">
        <span class="dispatch-history-state-icon"><Icon icon="ep:warning" :size="28" /></span>
        <div><strong>派工历史暂时无法加载</strong><p>{{ errorMessage }}</p></div>
        <el-button data-test="dispatch-history-list-retry" plain type="primary" @click="getList">
          重新加载
        </el-button>
      </div>
      <div v-if="!errorMessage || list.length" class="dispatch-history-table-wrap">
        <div v-if="!loading && !errorMessage && !list.length" class="dispatch-history-empty" role="status">
          <span class="dispatch-history-empty__icon"><Icon icon="ep:document" :size="28" /></span>
          <strong>当前筛选下没有派工历史</strong>
          <span>调整项目、工序任务或动作类型后重新搜索。</span>
        </div>
        <el-table v-if="loading || list.length > 0" v-loading="loading" class="dispatch-history-table" :data="list" empty-text="暂无派工历史">
          <el-table-column align="center" label="序号" type="index" width="70" />
          <el-table-column align="center" label="项目名称" prop="projectName" width="170">
            <template #default="{ row }"><span class="dispatch-history-mono">{{ row.projectName?.trim() || (row.projectId ? '名称不可用' : '—') }}</span></template>
          </el-table-column>
          <el-table-column align="center" label="工序名称" prop="processName" width="170">
            <template #default="{ row }">{{ row.processName?.trim() || '名称不可用' }}</template>
          </el-table-column>
          <el-table-column align="center" label="动作" prop="actionType" width="100">
            <template #default="{ row }">
              <el-tag class="dispatch-history-action" :type="getActionType(row.actionType)" effect="light">
                {{ getActionLabel(row.actionType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column align="center" label="原负责人" width="120">
            <template #default="{ row }">{{ row.fromOwnerUserName?.trim() || (row.fromOwnerUserId ? '名称不可用' : '未分配') }}</template>
          </el-table-column>
          <el-table-column align="center" label="原部门" width="120">
            <template #default="{ row }">{{ row.fromOwnerDeptName?.trim() || (row.fromOwnerDeptId ? '名称不可用' : '未分配') }}</template>
          </el-table-column>
          <el-table-column align="center" label="新负责人" width="120">
            <template #default="{ row }">{{ row.toOwnerUserName?.trim() || (row.toOwnerUserId ? '名称不可用' : '未分配') }}</template>
          </el-table-column>
          <el-table-column align="center" label="新部门" width="120">
            <template #default="{ row }">{{ row.toOwnerDeptName?.trim() || (row.toOwnerDeptId ? '名称不可用' : '未分配') }}</template>
          </el-table-column>
          <el-table-column align="right" label="转移进度" prop="transferProgress" width="110">
            <template #default="{ row }">
              <strong class="dispatch-history-progress">
                {{ row.transferProgress == null ? '-' : `${formatDecimalDisplay(row.transferProgress)}%` }}
              </strong>
            </template>
          </el-table-column>
          <el-table-column align="right" label="本次追加工费" width="130" show-overflow-tooltip><template #default="{ row }">{{ formatTaxMoney(row.additionalLaborAmount) }}</template></el-table-column>
          <el-table-column label="工费日期" width="120"><template #default="{ row }">{{ formatDisplayDate(row.feeDate) }}</template></el-table-column>
          <el-table-column label="工费统计月" width="120"><template #default="{ row }">{{ row.laborMonth ?? '—' }}</template></el-table-column>
          <el-table-column label="原因" min-width="190" prop="reason" show-overflow-tooltip />
          <el-table-column align="center" label="操作人" width="120">
            <template #default="{ row }">{{ row.operatorUserName?.trim() || '名称不可用' }}</template>
          </el-table-column>
          <el-table-column align="center" label="操作时间" prop="operateTime" width="180" :formatter="(row) => displayTime(row.operateTime)" />
          <el-table-column align="center" fixed="right" label="操作" width="90">
            <template #default="{ row }">
              <el-button :data-test="`dispatch-history-detail-${row.id}`" link type="primary" @click="openDetail(row.id)">
                详情
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-if="!errorMessage || list.length" class="dispatch-history-pagination">
        <span>共 {{ total }} 条</span>
        <Pagination
          v-model:limit="queryParams.pageSize"
          v-model:page="queryParams.pageNo"
          :total="total"
          @pagination="getList"
        />
      </div>
    </ContentWrap>

    <Dialog
      v-model="detailDialogVisible"
      :fullscreen="false"
      max-height="calc(100vh - 190px)"
      scroll
      title="派工历史详情"
      width="900px"
    >
      <template #title>
        <div class="dispatch-history-detail-title">
          <span>派工历史详情</span><small v-if="detail">{{ detail.processName?.trim() || '工序名称不可用' }}</small>
        </div>
      </template>
      <div v-loading="detailLoading" class="dispatch-history-detail">
        <div v-if="detailErrorMessage" class="dispatch-history-detail-error" role="alert">
          <span class="dispatch-history-state-icon"><Icon icon="ep:warning" :size="26" /></span>
          <div><strong>派工历史详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div>
          <el-button data-test="dispatch-history-detail-retry" plain type="primary" @click="retryDetail">重试</el-button>
        </div>
        <div v-if="detail" class="dispatch-history-detail__content">
          <div class="dispatch-history-detail__summary">
            <article><span>审计动作</span><el-tag :type="getActionType(detail.actionType)">{{ getActionLabel(detail.actionType) }}</el-tag></article>
            <article><span>转移进度</span><strong>{{ detail.transferProgress == null ? '-' : `${formatDecimalDisplay(detail.transferProgress)}%` }}</strong></article>
            <article><span>操作时间</span><strong>{{ displayTime(detail.operateTime) }}</strong></article>
          </div>

          <section class="dispatch-history-detail__section">
            <header><Icon icon="ep:switch" /><h3>责任变更轨迹</h3></header>
            <div class="dispatch-history-assignment-flow">
              <article>
                <span>变更前</span>
                <strong>{{ detail.fromOwnerUserName?.trim() || (detail.fromOwnerUserId ? '名称不可用' : '未分配负责人') }}</strong>
                <small>{{ detail.fromOwnerDeptName?.trim() || (detail.fromOwnerDeptId ? '名称不可用' : '未分配部门') }}</small>
              </article>
              <div aria-hidden="true"><i></i><Icon icon="ep:right" /></div>
              <article>
                <span>变更后</span>
                <strong>{{ detail.toOwnerUserName?.trim() || (detail.toOwnerUserId ? '名称不可用' : '未分配负责人') }}</strong>
                <small>{{ detail.toOwnerDeptName?.trim() || (detail.toOwnerDeptId ? '名称不可用' : '未分配部门') }}</small>
              </article>
            </div>
          </section>

          <section class="dispatch-history-detail__section">
            <header><Icon icon="ep:tickets" /><h3>审计基础信息</h3></header>
            <dl class="dispatch-history-detail-grid">
              <template v-if="detail.grossAdditionalLaborAmount != null">
                <div><dt>含税原工费</dt><dd>{{ formatTaxMoney(detail.grossAdditionalLaborAmount) }}</dd></div>
                <div><dt>税率</dt><dd>{{ detail.taxRate == null ? '—' : `${taxRateText(detail.taxRate)}%` }}</dd></div>
                <div><dt>税后工费</dt><dd>{{ formatTaxMoney(detail.netAdditionalLaborAmount) }}</dd></div>
              </template>
              <div><dt>本次有效工费</dt><dd>{{ formatTaxMoney(detail.additionalLaborAmount) }}</dd></div>
              <div><dt>工费日期</dt><dd>{{ formatDisplayDate(detail.feeDate) }}</dd></div>
              <div><dt>实际入账日</dt><dd>{{ formatDisplayDate(detail.occurDate) }}</dd></div>
              <div><dt>工费统计月</dt><dd>{{ detail.laborMonth ?? '—' }}</dd></div>
              <div><dt>追加后总工费</dt><dd>{{ formatTaxMoney(detail.totalLaborAmount, 2, true) }}</dd></div>
              <div><dt>项目名称</dt><dd>{{ detail.projectName?.trim() || (detail.projectId ? '名称不可用' : '—') }}</dd></div>
              <div><dt>工序名称</dt><dd>{{ detail.processName?.trim() || '名称不可用' }}</dd></div>
              <div><dt>操作人</dt><dd>{{ detail.operatorUserName?.trim() || '名称不可用' }}</dd></div>
              <div class="dispatch-history-detail-grid__wide"><dt>变更原因</dt><dd>{{ detail.reason || '-' }}</dd></div>
              <div class="dispatch-history-detail-grid__wide"><dt>备注</dt><dd>{{ detail.remark || '-' }}</dd></div>
            </dl>
          </section>

          <section class="dispatch-history-detail__section">
            <header><Icon icon="ep:copy-document" /><h3>变更快照</h3></header>
            <div class="dispatch-history-snapshots">
              <section class="dispatch-history-snapshot dispatch-history-snapshot--before">
                <header>
                  <span>变更前快照</span>
                  <small>永久记录</small>
                </header>
                <dl v-if="getSnapshotEntries(detail.beforeSnapshot, detail, 'before').length">
                  <div v-for="entry in getSnapshotEntries(detail.beforeSnapshot, detail, 'before')" :key="`before-${entry.key}`">
                    <dt>{{ entry.label }}</dt>
                    <dd>{{ entry.value }}</dd>
                  </div>
                </dl>
                <p v-else>暂无变更前快照</p>
              </section>
              <section class="dispatch-history-snapshot dispatch-history-snapshot--after">
                <header>
                  <span>变更后快照</span>
                  <small>永久记录</small>
                </header>
                <dl v-if="getSnapshotEntries(detail.afterSnapshot, detail, 'after').length">
                  <div v-for="entry in getSnapshotEntries(detail.afterSnapshot, detail, 'after')" :key="`after-${entry.key}`">
                    <dt>{{ entry.label }}</dt>
                    <dd>{{ entry.value }}</dd>
                  </div>
                </dl>
                <p v-else>暂无变更后快照</p>
              </section>
            </div>
          </section>

          <section class="dispatch-history-detail__section">
            <header><Icon icon="ep:grid" /><h3>自定义字段</h3></header>
            <div v-if="getReadonlyCustomFields(detail.customData).length" class="dispatch-history-custom-fields">
              <div v-for="field in getReadonlyCustomFields(detail.customData)" :key="field.name">
                <span>{{ field.name }}</span><strong>{{ field.value }}</strong>
              </div>
            </div>
            <p v-else class="dispatch-history-detail__empty-copy">暂无自定义字段</p>
          </section>
        </div>
      </div>
      <template #footer>
        <div class="dispatch-history-detail__footer">
          <span>派工历史为只读审计记录，不提供修改或删除入口。</span>
          <el-button data-test="dispatch-history-detail-close" @click="detailDialogVisible = false">关闭</el-button>
        </div>
      </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import FilterProcessTaskSelect from '@/views/project/shared/FilterProcessTaskSelect.vue'
import type { FormInstance } from 'element-plus'
import {
  ProjectDispatchHistoryApi,
  type ProjectDispatchHistoryPageReqVO,
  type ProjectDispatchHistoryVO
} from '@/api/project/dispatchHistory'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { getSnapshotEntries, formatFreeValue } from './display'
import { formatTaxMoney, taxRateText } from '@/views/project/shared/taxMoney'

defineOptions({ name: 'ProjectDispatchHistory' })

const actionOptions = [
  { label: '派工', value: 'dispatch', type: 'primary' as const },
  { label: '补派', value: 'supplement', type: 'success' as const },
  { label: '改派', value: 'reassign', type: 'warning' as const },
  { label: '撤回', value: 'withdraw', type: 'danger' as const }
]

const getActionLabel = (actionType: string) =>
  actionOptions.find((option) => option.value === actionType)?.label ?? '未知动作'
const getActionType = (actionType: string) =>
  actionOptions.find((option) => option.value === actionType)?.type ?? ('info' as const)

const displayTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '-' : '时间异常')

const getReadonlyCustomFields = (customData?: Record<string, unknown>) =>
  Object.entries(customData ?? {}).map(([name, value]) => ({
    name,
    value: formatFreeValue(value)
  }))

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectDispatchHistoryVO[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectDispatchHistoryPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  processTaskId: undefined,
  actionType: undefined
})
const longFilterErrors = reactive({ projectId: '', processTaskId: '' })
const runLatestListRequest = createLatestRequest()

const LONG_MAX = '9223372036854775807'
const normalizeLongFilter = (value: string | undefined) => {
  if (value === undefined || value === '') return { value: undefined, error: '' }
  if (!/^\d+$/.test(value) || /^0+$/.test(value)) {
    return { value, error: '请输入有效的正整数 ID' }
  }
  const normalized = value.replace(/^0+(?=\d)/, '')
  if (
    normalized.length > LONG_MAX.length ||
    (normalized.length === LONG_MAX.length && normalized > LONG_MAX)
  ) {
    return { value, error: '请输入有效的正整数 ID' }
  }
  return { value: normalized, error: '' }
}

const validateLongFilters = () => {
  const project = normalizeLongFilter(queryParams.projectId)
  const processTask = normalizeLongFilter(queryParams.processTaskId)
  queryParams.projectId = project.value
  queryParams.processTaskId = processTask.value
  longFilterErrors.projectId = project.error
  longFilterErrors.processTaskId = processTask.error
  return !project.error && !processTask.error
}

const getList = async () => {
  if (!validateLongFilters()) return
  await runLatestListRequest({
    request: ProjectDispatchHistoryApi.getDispatchHistoryPage,
    args: [queryParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectDispatchHistoryVO[]>) => {
      list.value = data.list
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '派工历史加载失败，请重试'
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

watch(() => queryParams.projectId, () => {
  queryParams.processTaskId = undefined
}, { flush: 'sync' })

const resetQuery = () => {
  queryFormRef.value?.resetFields()
  handleQuery()
}

const detailDialogVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<ProjectDispatchHistoryVO>()
const runLatestDetailRequest = createLatestRequest()

const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: ProjectDispatchHistoryApi.getDispatchHistory,
    args: [id],
    onStart: () => {
      detailLoading.value = true
      detailErrorMessage.value = ''
    },
    onSuccess: (data: ProjectDispatchHistoryVO) => {
      detail.value = data
    },
    onError: () => {
      detailErrorMessage.value = '派工历史详情加载失败，请重试'
    },
    onFinish: () => {
      detailLoading.value = false
    }
  })
}

const openDetail = async (id: string) => {
  if (detailId.value !== id) detail.value = undefined
  detailId.value = id
  detailDialogVisible.value = true
  await loadDetail(id)
}

const retryDetail = () => {
  if (detailId.value) void loadDetail(detailId.value)
}

onMounted(getList)
</script>

<style scoped>
.dispatch-history-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.dispatch-history-header { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.dispatch-history-header::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.dispatch-history-header__copy { min-width: 0; }
.dispatch-history-header__eyebrow, .dispatch-history-card-heading span, .dispatch-history-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.dispatch-history-header__title-row { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.dispatch-history-header__icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.dispatch-history-header h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; letter-spacing: -.025em; }
.dispatch-history-header__description { max-width: 720px; margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.dispatch-history-header__meta { display: flex; flex: 0 0 auto; align-items: center; gap: 10px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.dispatch-history-header__meta-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--ui-gold-600); box-shadow: 0 0 0 4px var(--ui-gold-050); }
.dispatch-history-header__meta div { display: grid; gap: 2px; text-align: right; }
.dispatch-history-header__meta span { color: var(--ui-text-secondary); font-size: 11px; }
.dispatch-history-header__meta strong { color: var(--ui-navy-800); font-size: 14px; }
.dispatch-history-header__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.dispatch-history-header__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.dispatch-history-header__trail i:nth-child(1) { left: 0; } .dispatch-history-header__trail i:nth-child(2) { left: 48%; } .dispatch-history-header__trail i:nth-child(3) { right: 0; }

.dispatch-history-filter, .dispatch-history-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.dispatch-history-filter { margin-bottom: 16px; }
.dispatch-history-card { overflow: hidden; }
.dispatch-history-card-heading, .dispatch-history-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.dispatch-history-card-heading { margin-bottom: 18px; }
.dispatch-history-card-heading h2, .dispatch-history-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.dispatch-history-card-heading p, .dispatch-history-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-filter__form :deep(.el-form-item) { margin-right: 20px; margin-bottom: 15px; }
.dispatch-history-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.dispatch-history-result-count { display: flex; min-width: 118px; align-items: baseline; justify-content: flex-end; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.dispatch-history-result-count span, .dispatch-history-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; line-height: 1; }
.dispatch-history-error, .dispatch-history-detail-error { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.dispatch-history-detail-error { margin: 0; }
.dispatch-history-error strong, .dispatch-history-detail-error strong { color: var(--ui-text); font-size: 14px; }
.dispatch-history-error p, .dispatch-history-detail-error p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-state-icon { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.dispatch-history-table-wrap { min-width: 0; overflow-x: auto; }
.dispatch-history-table-wrap :deep(.el-table) { min-width: 1450px; }
.dispatch-history-page :deep(.dispatch-history-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.dispatch-history-page :deep(.dispatch-history-table .el-table__row td.el-table__cell) { height: 48px; color: var(--ui-text); font-size: 13px; }
.dispatch-history-mono, .dispatch-history-progress, .dispatch-history-detail-grid dd, .dispatch-history-snapshot dd { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.dispatch-history-progress { color: var(--ui-navy-800); }
.dispatch-history-action { min-width: 60px; justify-content: center; font-weight: 600; }
.dispatch-history-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 8px; color: var(--ui-text-secondary); text-align: center; }
.dispatch-history-empty__icon { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); }
.dispatch-history-empty strong { color: var(--ui-text); font-size: 15px; } .dispatch-history-empty span { font-size: 12px; }
.dispatch-history-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-pagination :deep(.pagination-container) { margin: 0; }

.dispatch-history-detail-title { display: flex; align-items: baseline; gap: 12px; color: var(--ui-navy-950); font-size: 18px; font-weight: 700; }
.dispatch-history-detail-title small { color: var(--ui-text-secondary); font-size: 12px; font-weight: 500; }
.dispatch-history-detail, .dispatch-history-detail__content { min-width: 0; }
.dispatch-history-detail__content { display: grid; gap: 16px; }
.dispatch-history-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.dispatch-history-detail__summary article { display: grid; min-height: 84px; align-content: center; gap: 8px; padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.dispatch-history-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); }
.dispatch-history-detail__summary span, .dispatch-history-snapshot small, .dispatch-history-detail-grid dt, .dispatch-history-custom-fields span { color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-detail__summary strong { color: var(--ui-navy-800); font-size: 16px; }
.dispatch-history-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.dispatch-history-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); }
.dispatch-history-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.dispatch-history-assignment-flow { display: grid; grid-template-columns: minmax(0, 1fr) 80px minmax(0, 1fr); align-items: center; gap: 12px; }
.dispatch-history-assignment-flow article { display: grid; gap: 6px; padding: 14px; border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.dispatch-history-assignment-flow article > span, .dispatch-history-assignment-flow small { color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-assignment-flow strong { color: var(--ui-navy-800); font-size: 14px; }
.dispatch-history-assignment-flow > div { display: flex; align-items: center; color: var(--ui-gold-700); }
.dispatch-history-assignment-flow > div i { width: 100%; height: 1px; background: var(--ui-gold-400); }
.dispatch-history-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; }
.dispatch-history-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); }
.dispatch-history-detail-grid__wide { grid-column: 1 / -1; }
.dispatch-history-detail-grid dt, .dispatch-history-detail-grid dd { margin: 0; overflow-wrap: anywhere; }
.dispatch-history-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.dispatch-history-snapshots { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.dispatch-history-snapshot { min-width: 0; padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.dispatch-history-snapshot--before { border-top: 3px solid var(--ui-text-secondary); } .dispatch-history-snapshot--after { border-top: 3px solid var(--ui-gold-600); }
.dispatch-history-snapshot header { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 10px; color: var(--ui-text); font-size: 13px; font-weight: 700; }
.dispatch-history-snapshot dl { display: grid; gap: 8px; margin: 0; }
.dispatch-history-snapshot dl > div { display: grid; grid-template-columns: minmax(88px, .7fr) minmax(0, 1.3fr); gap: 10px; padding-bottom: 8px; border-bottom: 1px dashed var(--ui-border); }
.dispatch-history-snapshot dt, .dispatch-history-snapshot dd { margin: 0; overflow-wrap: anywhere; font-size: 12px; }
.dispatch-history-snapshot dt { color: var(--ui-text-secondary); } .dispatch-history-snapshot dd { color: var(--ui-text); }
.dispatch-history-snapshot p, .dispatch-history-detail__empty-copy { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-custom-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 20px; }
.dispatch-history-custom-fields > div { display: grid; grid-template-columns: minmax(100px, .7fr) minmax(0, 1.3fr); gap: 12px; padding: 10px 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-canvas); }
.dispatch-history-custom-fields strong { color: var(--ui-text); font-size: 13px; overflow-wrap: anywhere; }
.dispatch-history-detail__footer { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.dispatch-history-detail__footer span { color: var(--ui-text-secondary); font-size: 12px; }
.dispatch-history-page :deep(.el-button:focus-visible), .dispatch-history-page :deep(.el-input__wrapper:focus-within), .dispatch-history-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }

@media (max-width: 1279px) { .dispatch-history-page { padding: 0 0 24px; } .dispatch-history-header { padding: 20px 20px 24px; } }
@media (max-width: 960px) { .dispatch-history-header, .dispatch-history-card-heading, .dispatch-history-card__header, .dispatch-history-pagination { align-items: flex-start; flex-direction: column; } .dispatch-history-header__meta { padding-left: 0; border-left: 0; } .dispatch-history-header__meta div { text-align: left; } .dispatch-history-result-count { justify-content: flex-start; padding-left: 0; border-left: 0; } }
@media (max-width: 767px) {
  .dispatch-history-header { margin-inline: -4px; border-radius: 0 0 var(--ui-radius-lg) var(--ui-radius-lg); }
  .dispatch-history-header h1 { font-size: 25px; }
  .dispatch-history-error, .dispatch-history-detail-error, .dispatch-history-detail__footer { display: flex; align-items: stretch; flex-direction: column; }
  .dispatch-history-detail__summary, .dispatch-history-snapshots, .dispatch-history-detail-grid, .dispatch-history-custom-fields, .dispatch-history-assignment-flow { grid-template-columns: 1fr; }
  .dispatch-history-assignment-flow > div { transform: rotate(90deg); justify-self: center; width: 48px; }
  .dispatch-history-detail-grid > div { grid-template-columns: 1fr; gap: 5px; }
  .dispatch-history-detail-grid__wide { grid-column: auto; }
}
@media (prefers-reduced-motion: reduce) { .dispatch-history-page *, .dispatch-history-page *::before, .dispatch-history-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>
