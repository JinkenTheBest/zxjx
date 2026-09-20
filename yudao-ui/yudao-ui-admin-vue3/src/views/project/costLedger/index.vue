<template>
  <div class="cost-ledger-page" data-test="cost-ledger-page">
    <header class="cost-ledger-page__header" data-test="cost-ledger-header">
      <div class="cost-ledger-page__heading-group">
        <p class="cost-ledger-page__eyebrow">成本费用 · 只读台账</p>
        <div class="cost-ledger-page__title-row">
          <span class="cost-ledger-page__title-icon" aria-hidden="true">
            <Icon icon="ep:coin" :size="26" />
          </span>
          <div>
            <h1>成本台账</h1>
            <p>按项目与业务来源追溯成本流水，核对费用金额、发生日期和入账备注。</p>
          </div>
        </div>
      </div>
      <div class="cost-ledger-page__meta" aria-label="页面数据说明">
        <span>
          <Icon icon="ep:lock" :size="15" />
          只读成本流水
        </span>
      </div>
    </header>

    <ContentWrap>
      <section
        class="cost-ledger-filter"
        data-test="cost-ledger-filter-card"
        aria-labelledby="cost-ledger-filter-title"
      >
        <div class="cost-ledger-section-heading">
          <span class="cost-ledger-section-heading__icon" aria-hidden="true">
            <Icon icon="ep:filter" :size="19" />
          </span>
          <div>
            <p>FILTERS</p>
            <h2 id="cost-ledger-filter-title">筛选条件</h2>
            <span>组合项目、来源与日期条件，精确定位需要核对的成本流水。</span>
          </div>
        </div>

        <el-form
          ref="queryFormRef"
          class="cost-ledger-filter__form"
          :inline="true"
          :model="queryParams"
          label-width="76px"
        >
          <el-form-item class="cost-ledger-filter__field" label="项目" prop="projectId">
            <ProjectSelect
              v-model="queryParams.projectId"
              class="!w-240px"
              data-test="cost-ledger-project-id"
            />
            <p
              v-if="queryErrors.projectId"
              class="cost-ledger-filter__error"
              data-test="cost-ledger-project-id-error"
              role="alert"
            >
              {{ queryErrors.projectId }}
            </p>
          </el-form-item>
          <el-form-item class="cost-ledger-filter__field" label="来源类型" prop="sourceType">
            <el-select
              v-model="queryParams.sourceType"
              clearable
              filterable
              data-test="cost-ledger-source-type"
              placeholder="请选择来源类型"
            >
              <el-option v-for="option in costSourceOptions" :key="option.value" :label="option.label" :value="option.value" />
            </el-select>
          </el-form-item>
          <el-form-item class="cost-ledger-filter__field" label="来源单据" prop="sourceId">
            <CostSourceFilterSelect
              v-model="queryParams.sourceId"
              :project-id="queryParams.projectId"
              :source-type="queryParams.sourceType"
              data-test="cost-ledger-source-id"
              @source-change="(value) => queryParams.sourceType = value"
            />
            <p
              v-if="queryErrors.sourceId"
              class="cost-ledger-filter__error"
              data-test="cost-ledger-source-id-error"
              role="alert"
            >
              {{ queryErrors.sourceId }}
            </p>
          </el-form-item>
          <el-form-item class="cost-ledger-filter__field" label="费用类型" prop="costType">
            <el-select
              v-model="queryParams.costType"
              clearable
              filterable
              allow-create
              default-first-option
              data-test="cost-ledger-cost-type"
              placeholder="请选择费用类型"
            >
              <el-option v-for="option in availableCostTypeOptions" :key="option.value" :label="option.label" :value="option.value" />
            </el-select>
          </el-form-item>
          <el-form-item
            class="cost-ledger-filter__field cost-ledger-filter__field--date"
            label="发生日期"
            prop="occurDate"
          >
            <el-date-picker
              v-model="queryParams.occurDate"
              data-test="cost-ledger-occur-date"
              end-placeholder="结束日期"
              range-separator="至"
              start-placeholder="开始日期"
              type="daterange"
              value-format="YYYY-MM-DD"
            />
          </el-form-item>
          <el-form-item class="cost-ledger-filter__actions">
            <el-button data-test="cost-ledger-query" type="primary" @click="handleQuery">
              <Icon class="mr-5px" icon="ep:search" />搜索
            </el-button>
            <el-button data-test="cost-ledger-reset" @click="resetQuery">
              <Icon class="mr-5px" icon="ep:refresh" />重置
            </el-button>
          </el-form-item>
        </el-form>
      </section>
    </ContentWrap>

    <ContentWrap>
      <section
        class="cost-ledger-data-card"
        data-test="cost-ledger-data-card"
        aria-labelledby="cost-ledger-list-title"
      >
        <div class="cost-ledger-data-card__header">
          <div class="cost-ledger-section-heading cost-ledger-section-heading--compact">
            <span class="cost-ledger-section-heading__icon" aria-hidden="true">
              <Icon icon="ep:tickets" :size="19" />
            </span>
            <div>
              <p>COST ENTRIES</p>
              <h2 id="cost-ledger-list-title">成本流水明细</h2>
            </div>
          </div>
          <div class="cost-ledger-data-card__count" data-test="cost-ledger-total">
            <strong>{{ total }}</strong>
            <span>条流水</span>
          </div>
        </div>

        <div
          v-if="errorMessage"
          class="cost-ledger-state cost-ledger-state--error"
          data-test="cost-ledger-list-error"
          role="alert"
          aria-live="assertive"
        >
          <span class="cost-ledger-state__icon" aria-hidden="true">
            <Icon icon="ep:warning" :size="20" />
          </span>
          <div class="cost-ledger-state__copy">
            <strong>{{ errorMessage }}</strong>
            <span>当前列表与分页信息已保留，可直接重新加载。</span>
          </div>
          <el-button
            data-test="cost-ledger-list-retry"
            :loading="loading"
            plain
            type="primary"
            @click="getList"
          >
            重新加载
          </el-button>
        </div>

        <div class="cost-ledger-table" data-test="cost-ledger-table">
          <el-table v-loading="loading" :data="list" empty-text="暂无成本台账">
            <template #empty>
              <div
                v-if="errorMessage"
                class="cost-ledger-empty cost-ledger-empty--error"
                data-test="cost-ledger-error-empty"
              >
                <span class="cost-ledger-empty__icon" aria-hidden="true">
                  <Icon icon="ep:document-delete" :size="28" />
                </span>
                <strong>当前没有可保留的成本流水</strong>
                <span>使用上方“重新加载”再次获取当前条件下的数据。</span>
              </div>
              <div v-else class="cost-ledger-empty" data-test="cost-ledger-empty">
                <span class="cost-ledger-empty__icon" aria-hidden="true">
                  <Icon icon="ep:coin" :size="28" />
                </span>
                <strong>暂无成本台账</strong>
                <span>当前筛选条件下没有成本流水，可调整条件后重新搜索。</span>
                <el-button data-test="cost-ledger-empty-reset" link type="primary" @click="resetQuery">
                  重置筛选
                </el-button>
              </div>
            </template>
            <el-table-column type="index" label="序号" width="70" />
            <el-table-column align="center" label="项目名称" prop="projectName" width="176" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="cost-ledger-table__id">{{ formatBusinessName(row.projectName, row.projectId) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="来源类型" min-width="140" prop="sourceType" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="cost-ledger-table__type">{{ formatCostSource(row.sourceType) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="来源单据" prop="sourceNo" min-width="176" show-overflow-tooltip>
              <template #default="{ row }">
                <span>{{ formatBusinessName(row.sourceNo || row.sourceDescription, row.sourceId) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="费用类型" min-width="136" prop="costType" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="cost-ledger-table__type cost-ledger-table__type--cost">
                  {{ formatCostType(row.costType) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column align="right" label="费用金额" prop="amount" width="160">
              <template #default="{ row }">
                <span class="cost-ledger-table__amount">
                  {{ row.sourceType === 'work_report' && row.costType === 'labor' ? '—' : formatDecimalDisplay(row.amount, '—') }}
                </span>
              </template>
            </el-table-column>
            <el-table-column align="right" label="工时" prop="workHours" width="140">
              <template #default="{ row }">
                <span>
                  {{ row.sourceType === 'work_report' && row.costType === 'labor' && row.workHours != null && row.workHours !== '' ? `${formatDecimalDisplay(row.workHours)} 小时` : '—' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column align="center" label="发生日期" prop="occurDate" width="126" :formatter="(row) => formatDisplayDate(row.occurDate, row.occurDate == null || row.occurDate === '' ? '—' : '日期异常')" />
            <el-table-column label="备注" min-width="220" prop="remark" show-overflow-tooltip>
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column align="center" label="创建时间" prop="createTime" width="180" :formatter="(row) => formatDisplayDateTime(row.createTime, row.createTime == null || row.createTime === '' ? '—' : '日期异常')" />
          </el-table>
        </div>

        <div class="cost-ledger-pagination" data-test="cost-ledger-pagination">
          <Pagination
            v-model:limit="queryParams.pageSize"
            v-model:page="queryParams.pageNo"
            :total="total"
            @pagination="getList"
          />
        </div>
      </section>
    </ContentWrap>
  </div>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { costSourceOptions, costTypeOptions, formatBusinessName, formatCostSource, formatCostType } from '@/views/project/shared/businessDisplay'
import type { FormInstance } from 'element-plus'
import {
  ProjectCostLedgerApi,
  type ProjectCostLedgerPageReqVO,
  type ProjectCostLedgerVO
} from '@/api/project/costLedger'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import CostSourceFilterSelect from './CostSourceFilterSelect.vue'

defineOptions({ name: 'ProjectCostLedger' })

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<ProjectCostLedgerVO[]>([])
const observedCostTypes = ref<string[]>([])
const availableCostTypeOptions = computed(() => {
  const values = new Set([...costTypeOptions.map(option => option.value), ...observedCostTypes.value])
  if (queryParams.costType) values.add(queryParams.costType)
  return [...values].map(value => ({ value, label: formatCostType(value) }))
})
const queryFormRef = ref<FormInstance>()
const queryErrors = reactive<{ projectId: string; sourceId: string }>({ projectId: '', sourceId: '' })
const LONG_MAX = '9223372036854775807'
const queryParams = reactive<ProjectCostLedgerPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  projectId: undefined,
  sourceType: undefined,
  sourceId: undefined,
  costType: undefined,
  occurDate: undefined
})
const runLatestListRequest = createLatestRequest()
watch(() => [queryParams.projectId, queryParams.sourceType], () => {
  queryParams.sourceId = undefined
  queryErrors.sourceId = ''
}, { flush: 'sync' })

const normalizeLongFilter = (value: string | undefined) => {
  const trimmed = value?.trim() ?? ''
  if (!trimmed) return { value: undefined, error: '' }
  if (!/^\d+$/.test(trimmed)) return { value: trimmed, error: '请输入有效的正整数 ID' }
  const normalized = trimmed.replace(/^0+(?=\d)/, '')
  if (normalized === '0' || normalized.length > LONG_MAX.length || (normalized.length === LONG_MAX.length && normalized > LONG_MAX)) {
    return { value: trimmed, error: '请输入有效的正整数 ID' }
  }
  return { value: normalized, error: '' }
}

const validateQuery = () => {
  const project = normalizeLongFilter(queryParams.projectId)
  const source = normalizeLongFilter(queryParams.sourceId)
  queryErrors.projectId = project.error
  queryErrors.sourceId = source.error
  if (project.error || source.error) return false
  queryParams.projectId = project.value
  queryParams.sourceId = source.value
  return true
}

const getList = async () => {
  if (!validateQuery()) return
  await runLatestListRequest({
    request: ProjectCostLedgerApi.getCostLedgerPage,
    args: [queryParams],
    onStart: () => {
      loading.value = true
      errorMessage.value = ''
    },
    onSuccess: (data: PageResult<ProjectCostLedgerVO[]>) => {
      list.value = data.list
      observedCostTypes.value = [...new Set([...observedCostTypes.value, ...data.list.map(row => row.costType).filter(Boolean)])]
      total.value = data.total
    },
    onError: () => {
      errorMessage.value = '成本台账加载失败，请重试'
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

onMounted(getList)
</script>

<style lang="scss" scoped>
.cost-ledger-page {
  min-height: 100%;
  color: var(--ui-text);
  background: var(--ui-canvas);
}

.cost-ledger-page__header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
  padding: 22px 24px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: linear-gradient(120deg, var(--ui-surface), #f5f8fc);
  box-shadow: var(--ui-shadow-card);
}

.cost-ledger-page__eyebrow {
  margin: 0 0 8px;
  color: var(--ui-gold-700);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.1em;
}

.cost-ledger-page__title-row {
  display: flex;
  align-items: center;
  gap: 14px;
}

.cost-ledger-page__title-row h1 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: clamp(26px, 2vw, 30px);
}

.cost-ledger-page__title-row p {
  max-width: 720px;
  margin: 6px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.cost-ledger-page__title-icon,
.cost-ledger-section-heading__icon,
.cost-ledger-state__icon,
.cost-ledger-empty__icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
}

.cost-ledger-page__title-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  color: var(--ui-gold-400);
  background: var(--ui-navy-950);
}

.cost-ledger-page__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-left: auto;
}

.cost-ledger-page__meta span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 10px;
  border: 1px solid var(--ui-border);
  border-radius: 999px;
  color: var(--ui-navy-800);
  background: var(--ui-surface);
  font-size: 12px;
  font-weight: 600;
}

.cost-ledger-page__meta span:first-child {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.cost-ledger-filter,
.cost-ledger-data-card {
  padding: 6px 10px 2px;
}

.cost-ledger-section-heading {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 2px 2px 14px;
  border-bottom: 1px solid var(--ui-border);
}

.cost-ledger-section-heading--compact {
  flex: 1;
  padding-bottom: 0;
  border-bottom: 0;
}

.cost-ledger-section-heading__icon {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  color: var(--ui-blue-600);
  background: #eef5fd;
}

.cost-ledger-section-heading p {
  margin: 0 0 2px;
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.cost-ledger-section-heading h2 {
  margin: 0;
  color: var(--ui-navy-950);
  font-size: 17px;
}

.cost-ledger-section-heading div > span {
  display: block;
  margin-top: 2px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.cost-ledger-filter__form {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 4px 18px;
  padding: 16px 2px 0;
}

.cost-ledger-filter__field,
.cost-ledger-filter__actions {
  width: 100%;
  margin: 0 0 12px;
}

.cost-ledger-filter__field--date,
.cost-ledger-filter__actions {
  grid-column: span 2;
}

.cost-ledger-filter__field :deep(.el-form-item__label) {
  color: var(--ui-navy-800);
  font-weight: 600;
}

.cost-ledger-filter__field :deep(.el-input),
.cost-ledger-filter__field :deep(.el-date-editor) {
  width: 100%;
}

.cost-ledger-filter__actions :deep(.el-form-item__content) {
  justify-content: flex-end;
}

.cost-ledger-filter__error {
  width: 100%;
  margin: 5px 0 0;
  color: var(--ui-danger);
  font-size: 12px;
}

.cost-ledger-data-card__header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 2px 2px 14px;
  border-bottom: 1px solid var(--ui-border);
}

.cost-ledger-data-card__count {
  display: inline-flex;
  align-items: baseline;
  gap: 5px;
  padding: 8px 12px;
  border-radius: 9px;
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.cost-ledger-data-card__count strong {
  font-size: 20px;
  font-variant-numeric: tabular-nums;
}

.cost-ledger-data-card__count span,
.cost-ledger-state__copy span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.cost-ledger-state--error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  padding: 12px 14px;
  border: 1px solid rgb(227 73 73 / 22%);
  border-radius: var(--ui-radius-md);
  background: #fff7f7;
}

.cost-ledger-state__icon {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  color: var(--ui-danger);
  background: rgb(227 73 73 / 9%);
}

.cost-ledger-state__copy {
  display: grid;
  min-width: 220px;
  flex: 1;
  gap: 3px;
}

.cost-ledger-state__copy strong {
  color: var(--ui-danger);
  font-size: 13px;
}

.cost-ledger-table {
  overflow-x: auto;
}

.cost-ledger-table :deep(.el-table) {
  min-width: 1380px;
}

.cost-ledger-table :deep(.el-table th.el-table__cell) {
  color: var(--ui-navy-800);
}

.cost-ledger-table__id {
  color: var(--ui-navy-800);
  font-family: Consolas, monospace;
  font-size: 12px;
}

.cost-ledger-table__amount {
  color: var(--ui-gold-700);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.cost-ledger-empty {
  display: grid;
  min-height: 200px;
  place-items: center;
  align-content: center;
  gap: 6px;
  padding: 24px 16px;
  text-align: center;
}

.cost-ledger-empty__icon {
  width: 50px;
  height: 50px;
  margin-bottom: 4px;
  border-radius: 14px;
  color: var(--ui-blue-600);
  background: #eef5fd;
}

.cost-ledger-empty strong {
  color: var(--ui-navy-950);
  font-size: 16px;
}

.cost-ledger-empty > span:not(.cost-ledger-empty__icon) {
  color: var(--ui-text-secondary);
  font-size: 13px;
}

.cost-ledger-empty--error .cost-ledger-empty__icon {
  color: var(--ui-danger);
  background: #fff1f1;
}

.cost-ledger-pagination {
  display: flex;
  justify-content: flex-end;
  padding-top: 14px;
}

.cost-ledger-page :deep(.el-button:focus-visible),
.cost-ledger-page :deep(.el-input__wrapper:focus-within),
.cost-ledger-page :deep(.el-date-editor:focus-within) {
  outline: 2px solid var(--ui-gold-400);
  outline-offset: 2px;
}

@media (max-width: 700px) {
  .cost-ledger-page__header {
    align-items: flex-start;
    padding: 18px;
  }

  .cost-ledger-page__meta {
    margin-left: 0;
  }

  .cost-ledger-filter__field--date,
  .cost-ledger-filter__actions {
    grid-column: span 1;
  }

  .cost-ledger-filter__actions :deep(.el-form-item__content),
  .cost-ledger-pagination {
    justify-content: flex-start;
  }
}

@media (prefers-reduced-motion: reduce) {
  .cost-ledger-page,
  .cost-ledger-page * {
    scroll-behavior: auto !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
