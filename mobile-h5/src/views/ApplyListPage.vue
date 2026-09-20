<template>
  <main class="page page-with-nav apply-list-page" :class="{ 'mobile-business-form-page': subpageVisible || planSubpageVisible }" data-motion="page-enter">
    <van-nav-bar v-if="!planSubpageVisible" fixed :title="detailPopupVisible ? (detailPopupType === 'cost' ? '费用申请详情' : '领料申请详情') : versionsVisible ? '版本记录' : materialLifecycleTarget ? '撤回申请' : '我的申请'" left-arrow left-text="返回" class="list-nav" @click-left="closeSubpage" />
    <div v-show="!subpageVisible && !planSubpageVisible">

    <section class="application-workspace" data-testid="apply-workspace-hero" aria-labelledby="apply-workspace-title">
      <div class="workspace-title">
        <span class="workspace-icon" aria-hidden="true"><van-icon name="orders-o" /></span>
        <div>
          <h1 id="apply-workspace-title">申请单中心</h1>
          <p>费用、领料与计划申请统一查看，审批状态全程留痕。</p>
        </div>
      </div>
      <div class="quick-grid">
        <van-button v-if="canCreateCost" class="quick-action is-primary" block data-testid="apply-cost-create" @click="router.push('/apply/cost/create')">
          <span class="quick-icon" aria-hidden="true"><van-icon name="gold-coin-o" /></span>
          <span class="quick-copy"><strong>费用申请</strong><small>新建费用草稿</small></span>
          <van-icon name="arrow" aria-hidden="true" />
        </van-button>
        <van-button v-if="canCreateMaterial" class="quick-action" block data-testid="apply-material-create" @click="router.push('/apply/material/create')">
          <span class="quick-icon is-gold" aria-hidden="true"><van-icon name="shopping-cart-o" /></span>
          <span class="quick-copy"><strong>领料申请</strong><small>新建领料草稿</small></span>
          <van-icon name="arrow" aria-hidden="true" />
        </van-button>
      </div>
    </section>

    <van-tabs v-model:active="activeType" class="apply-tabs" color="#2878e8" shrink @change="handleTabChange">
      <van-tab title="费用" name="cost" />
      <van-tab title="领料" name="material" />
      <van-tab title="计划" name="plan" />
    </van-tabs>

    </div>
    <PlanApplicationRecords v-if="activeType === 'plan'" @view-change="planSubpageVisible = $event" />
    <template v-else>
    <div v-show="!subpageVisible">
    <section class="filter-panel" aria-label="申请筛选">
      <div class="workspace-section-heading" data-testid="apply-filter-summary">
        <div>
          <span class="section-kicker">筛选条件</span>
          <h2>申请筛选</h2>
        </div>
      </div>
      <div class="filter-grid">
        <div class="filter-field project-filter">
          <label for="apply-filter-projectId">项目</label>
          <ProjectSelectField
            id="apply-filter-projectId"
            v-model="filters.projectId"
            data-testid="apply-filter-projectId"
            label=""
            placeholder="请选择或检索项目"
          />
        </div>
        <label class="filter-field" for="apply-filter-approvalStatus">
          <span>审批状态</span>
          <select id="apply-filter-approvalStatus" v-model="filters.approvalStatus" data-testid="apply-filter-approvalStatus">
            <option value="">全部状态</option>
            <option value="draft">草稿</option>
            <option value="processing">审批中</option>
            <option value="rejected">已驳回</option>
            <option value="confirmed">已通过</option>
            <option value="superseded">已替代</option>
            <option value="withdrawn">已撤回</option>
          </select>
        </label>
        <label v-if="activeType === 'cost'" class="filter-field" for="apply-filter-applyNo">
          <span>费用单号</span>
          <input
            id="apply-filter-applyNo"
            v-model="filters.applyNo"
            data-testid="apply-filter-applyNo"
            autocomplete="off"
            placeholder="可选"
          />
        </label>
        <label v-if="activeType === 'cost'" class="filter-field" for="apply-filter-costType">
          <span>费用类型</span>
          <input
            id="apply-filter-costType"
            v-model="filters.costType"
            data-testid="apply-filter-costType"
            autocomplete="off"
            placeholder="可选"
          />
        </label>
      </div>
      <div class="filter-actions">
        <button type="button" class="primary-action" data-testid="apply-search" @click="search">查询</button>
        <button type="button" class="secondary-action" data-testid="apply-reset" @click="resetFilters">重置</button>
      </div>
      <p v-if="filterError" class="filter-error" role="alert">{{ filterError }}</p>
    </section>

    <div class="results-heading" data-testid="apply-results-summary">
      <div>
        <span class="section-kicker">申请记录</span>
        <h2>{{ activeType === 'cost' ? '费用申请' : '领料申请' }}</h2>
      </div>
    </div>

    <template v-if="canQueryActive">
      <van-pull-refresh v-model="refreshing" @refresh="reload">
        <van-list v-model:loading="loading" :finished="finished" finished-text="没有更多申请" @load="loadList">
          <article v-for="item in list" :key="`${activeType}-${item.id}`" class="application-card">
            <div class="task-header">
              <div>
                <span class="application-kind">{{ recordType(item) === 'cost' ? '费用申请' : '领料申请' }} · V{{ item.versionNo || 1 }}</span>
                <h2 class="card-title">{{ applicationNo(item) }}</h2>
              </div>
              <span class="status-chip" :style="{ backgroundColor: statusColor(item.approvalStatus) }">
                {{ statusText(item.approvalStatus) }}
              </span>
            </div>
            <dl class="application-facts">
              <div><dt>项目名称</dt><dd>{{ relatedName(item.projectName, item.projectId) }}</dd></div>
              <div><dt>申请内容</dt><dd>{{ summaryText(item) }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(item.createTime, item.createTime ? '时间异常' : '—') }}</dd></div>
              <div><dt>当前版本</dt><dd>V{{ item.versionNo || 1 }}{{ item.latestFlag === false ? ' · 历史' : '' }}</dd></div>
            </dl>
            <div class="card-actions">
            <van-button
              class="secondary-action"
              size="small"
              :loading="versionLoadingItemId !== null && String(versionLoadingItemId) === String(item.id)"
              :disabled="versionLoadingItemId !== null"
              :aria-label="`查看${applicationNo(item)}版本`"
              @click="showVersions(item)"
            >版本</van-button>
            <van-button
              v-if="recordType(item) === 'material' && hasAction(item, 'EDIT') && canUpdateMaterial"
              class="secondary-action"
              size="small"
              :disabled="submittingItemId !== null || lifecycleSubmitting"
              :aria-label="`编辑${applicationNo(item)}`"
              :data-testid="`material-apply-edit-${String(item.id)}`"
              @click="editMaterialApplication(item)"
            >编辑</van-button>
            <van-button
              v-if="hasAction(item, 'SUBMIT') && (recordType(item) === 'cost' ? canUpdateCost : canUpdateMaterial)"
              class="primary-action"
              size="small"
              :loading="submittingItemId !== null && String(submittingItemId) === String(item.id)"
              :disabled="submittingItemId !== null || lifecycleSubmitting"
              :aria-label="`提交${applicationNo(item)}审批`"
              @click="submitApplication(item)"
            >
              提交
            </van-button>
            <van-button
              v-if="activeType === 'cost'"
              class="secondary-action"
              size="small"
              :aria-label="`查看${applicationNo(item)}详情`"
              @click="showCostDetail(item)"
            >详情</van-button>
            <van-button
              v-else
              class="secondary-action"
              size="small"
              :aria-label="`查看${applicationNo(item)}详情`"
              @click="showMaterialDetail(item)"
            >详情</van-button>
            <van-button
              v-if="hasAction(item, 'WITHDRAW') && (recordType(item) === 'cost' ? canUpdateCost : canUpdateMaterial)"
              class="warning-action"
              size="small"
              :disabled="submittingItemId !== null || lifecycleSubmitting"
              :data-testid="`apply-withdraw-${String(item.id)}`"
              @click="openMaterialLifecycle(item)"
            >撤回</van-button>
            <van-button
              v-if="hasAction(item, 'DELETE') && (recordType(item) === 'cost' ? canDeleteCost : canDeleteMaterial)"
              class="danger-action"
              size="small"
              :disabled="submittingItemId !== null || lifecycleSubmitting"
              :data-testid="`apply-delete-${String(item.id)}`"
              @click="deleteApplication(item)"
            >删除</van-button>
            </div>
          </article>
        </van-list>
        <div v-if="loadError" class="filter-error load-error" role="alert">
          <span>{{ loadError }}</span>
          <button type="button" class="secondary-action" data-testid="apply-retry" @click="retryLoad">重试</button>
        </div>
        <div v-if="submitError" class="filter-error load-error" data-testid="apply-submit-error" role="alert">
          <span>{{ submitError }}</span>
          <button
            type="button"
            class="secondary-action"
            data-testid="apply-submit-retry"
            :disabled="submittingItemId !== null"
            @click="retrySubmitApplication"
          >重试提交</button>
        </div>
        <div v-if="versionError" class="filter-error load-error" data-testid="apply-version-error" role="alert">
          <span>{{ versionError }}</span>
          <button
            type="button"
            class="secondary-action"
            data-testid="apply-version-retry"
            :disabled="versionLoadingItemId !== null"
            @click="retryVersionChain"
          >重试版本链</button>
        </div>
        <div v-if="materialLifecycleError" class="filter-error load-error" data-testid="material-lifecycle-error" role="alert">
          <span>{{ materialLifecycleError }}</span>
          <button
            v-if="materialLifecycleRetry"
            type="button"
            class="secondary-action"
            data-testid="material-lifecycle-retry"
            :disabled="lifecycleSubmitting"
            @click="retryMaterialLifecycle"
          >重试撤回</button>
        </div>
        <div v-if="!loading && !loadError && list.length === 0" class="empty-state">暂无申请记录</div>
      </van-pull-refresh>
    </template>
    <section v-else class="permission-empty" role="alert">
      当前账号无权查看{{ activeType === 'cost' ? '费用申请' : '领料申请' }}
    </section>

    </div>
    <section v-if="materialLifecycleTarget" class="lifecycle-panel" aria-label="领料申请状态操作">
      <header>
        <div>
          <span class="section-kicker">状态操作</span>
          <h2>撤回{{ recordType(materialLifecycleTarget) === 'cost' ? '费用' : '领料' }}申请</h2>
        </div>
        <button type="button" aria-label="关闭状态操作" :disabled="lifecycleSubmitting" @click="closeMaterialLifecycle">
          <van-icon name="cross" aria-hidden="true" />
        </button>
      </header>
      <p>{{ applicationNo(materialLifecycleTarget) }} · 当前状态 {{ statusText(materialLifecycleTarget.approvalStatus) }}</p>
      <label for="material-lifecycle-reason">撤回原因</label>
      <textarea
        id="material-lifecycle-reason"
        v-model="materialLifecycleReason"
        maxlength="500"
        rows="4"
        placeholder="说明撤回原因（必填）"
      ></textarea>
      <p v-if="materialLifecycleFormError" class="lifecycle-form-error" role="alert">{{ materialLifecycleFormError }}</p>
      <div class="lifecycle-actions">
        <van-button class="secondary-action" :disabled="lifecycleSubmitting" @click="closeMaterialLifecycle">返回</van-button>
        <van-button
          class="warning-action"
          :loading="lifecycleSubmitting"
          :disabled="lifecycleSubmitting"
          data-testid="material-lifecycle-submit"
          @click="submitMaterialLifecycle"
        >确认撤回</van-button>
      </div>
    </section>

    <section v-if="detailPopupVisible" class="application-detail-page">
      <div class="application-detail-popup__body">
        <section v-if="detailPopupType === 'cost' && detailLoading" class="detail-panel" data-testid="cost-detail-loading">
          <p class="card-meta">正在加载费用申请详情…</p>
        </section>
        <section v-else-if="detailPopupType === 'cost' && detailError" class="detail-panel" data-testid="cost-detail-error" role="alert">
          <span>{{ detailError }}</span>
          <button type="button" class="secondary-action" data-testid="cost-detail-retry" @click="retryCostDetail">重试</button>
        </section>
        <section v-else-if="detailPopupType === 'cost' && selectedCostApply" class="detail-panel" data-testid="cost-detail" aria-label="费用申请详情">
          <div class="detail-heading" data-testid="apply-detail-header">
            <div>
              <span class="section-kicker">申请单据</span>
              <h2 class="card-title">费用申请详情</h2>
            </div>
            <span class="section-caption">当前版本</span>
          </div>
          <dl class="detail-facts">
            <div><dt>申请单号</dt><dd>{{ selectedCostApply.applyNo }}</dd></div>
            <div><dt>项目名称</dt><dd>{{ relatedName(selectedCostApply.projectName, selectedCostApply.projectId) }}</dd></div>
            <div><dt>计划来源</dt><dd>{{ relatedName(selectedCostApply.planApprovalNo, selectedCostApply.planApprovalId) }}</dd></div>
            <div><dt>申请人</dt><dd>{{ relatedName(selectedCostApply.applicantUserName, selectedCostApply.applicantUserId) }}</dd></div>
            <div><dt>部门</dt><dd>{{ relatedName(selectedCostApply.applicantDeptName, selectedCostApply.applicantDeptId) }}</dd></div>
            <div><dt>费用类型</dt><dd>{{ selectedCostApply.costType }}</dd></div>
            <div><dt>金额</dt><dd>{{ formatAmount(selectedCostApply.amount) }} 元</dd></div>
            <div><dt>发生日期</dt><dd>{{ formatDisplayDate(selectedCostApply.occurDate, selectedCostApply.occurDate ? '日期异常' : '—') }}</dd></div>
            <div><dt>审批状态</dt><dd>{{ statusText(selectedCostApply.approvalStatus) }}</dd></div>
          </dl>
          <p class="detail-description"><strong>费用说明</strong>{{ selectedCostApply.description || '—' }}</p>
          <CustomFieldsEditor :model-value="selectedCostApply.customData || {}" readonly />
          <ApprovalTracePanel business-type="cost-apply" :business-id="String(selectedCostApply.id)" />
        </section>
        <section v-if="detailPopupType === 'material' && materialDetailLoading" class="detail-panel" data-testid="material-detail-loading">
          <p class="card-meta">正在加载领料申请详情…</p>
        </section>
        <section v-else-if="detailPopupType === 'material' && materialDetailError" class="detail-panel" data-testid="material-detail-error" role="alert">
          <span>{{ materialDetailError }}</span>
          <button type="button" class="secondary-action" data-testid="material-detail-retry" @click="retryMaterialDetail">重试</button>
        </section>
        <section v-else-if="detailPopupType === 'material' && selectedMaterialRequisition" class="detail-panel" data-testid="material-detail" aria-label="领料申请详情">
          <div class="detail-heading" data-testid="apply-detail-header">
            <div>
              <span class="section-kicker">申请单据</span>
              <h2 class="card-title">领料申请详情</h2>
            </div>
            <span class="section-caption">当前版本</span>
          </div>
          <dl class="detail-facts">
            <div><dt>申请单号</dt><dd>{{ selectedMaterialRequisition.requisitionNo }}</dd></div>
            <div><dt>项目名称</dt><dd>{{ relatedName(selectedMaterialRequisition.projectName, selectedMaterialRequisition.projectId) }}</dd></div>
            <div><dt>计划来源</dt><dd>{{ relatedName(selectedMaterialRequisition.planApprovalNo, selectedMaterialRequisition.planApprovalId) }}</dd></div>
            <div><dt>申请人</dt><dd>{{ relatedName(selectedMaterialRequisition.applicantUserName, selectedMaterialRequisition.applicantUserId) }}</dd></div>
            <div><dt>部门</dt><dd>{{ relatedName(selectedMaterialRequisition.applicantDeptName, selectedMaterialRequisition.applicantDeptId) }}</dd></div>
            <div><dt>审批状态</dt><dd>{{ statusText(selectedMaterialRequisition.approvalStatus) }}</dd></div>
          </dl>
          <p class="detail-description"><strong>领料原因</strong>{{ selectedMaterialRequisition.reason || '—' }}</p>
          <CustomFieldsEditor :model-value="selectedMaterialRequisition.customData || {}" readonly />
          <div class="detail-items">
            <h3 class="section-title compact-title">物料明细</h3>
            <p v-for="(detailItem, index) in selectedMaterialRequisition.items || []" :key="`${String(detailItem.materialId)}-${index}`" class="card-meta">
              {{ index + 1 }}. {{ relatedName(detailItem.materialName, detailItem.materialId) }} · 数量：{{ formatDisplayNumber(detailItem.qty) }} · 单价：{{ formatDisplayNumber(detailItem.unitPrice || '—') }} · 金额：{{ formatDisplayNumber(detailItem.amount || '—') }} · 备注：{{ detailItem.remark || '—' }}
            </p>
            <p v-if="!selectedMaterialRequisition.items?.length" class="card-meta">暂无物料明细</p>
          </div>
          <ApprovalTracePanel business-type="material-requisition" :business-id="String(selectedMaterialRequisition.id)" />
        </section>
      </div>
    </section>
    </template>

    <section v-if="versionsVisible" class="detail-panel">
      <div class="detail-heading"><h2>版本记录</h2></div>
      <article v-for="version in versionRecords" :key="String(version.id)" class="detail-description">
        <strong>{{ applicationNo(version) }}</strong><span>V{{ version.versionNo || 1 }} · {{ statusText(version.approvalStatus) }}</span>
      </article>
      <p v-if="!versionRecords.length">暂无版本记录</p>
    </section>
    <BottomTabs v-if="!subpageVisible && !planSubpageVisible" active="apply" />
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast } from 'vant'

import BottomTabs from '@/views/components/BottomTabs.vue'
import PlanApplicationRecords from '@/views/components/PlanApplicationRecords.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import {
  getCostApplyPage,
  getCostApply,
  getCostApplyVersionChain,
  getMaterialRequisitionPage,
  getMaterialRequisition,
  getMaterialRequisitionVersionChain,
  submitCostApply,
  submitMaterialRequisition,
  deleteCostApply,
  deleteMaterialRequisition,
  withdrawCostApply,
  withdrawMaterialRequisition,
  type CostApply,
  type CostApplyQuery,
  type MaterialRequisitionQuery,
  type MaterialRequisition
} from '@/api/mobileApply'
import { normalizeLongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import ApprovalTracePanel from '@/components/ApprovalTracePanel.vue'
import { hasStoredPermission } from '@/utils/permissions'

type ApplyTab = 'cost' | 'material' | 'plan'
type LegacyApplyTab = Exclude<ApplyTab, 'plan'>
type ApplyRecord = CostApply | MaterialRequisition
type ApplyQuery =
  | { type: 'cost'; query: CostApplyQuery }
  | { type: 'material'; query: MaterialRequisitionQuery }

interface MaterialLifecycleRetry {
  item: ApplyRecord
  reason: string
}

interface ListStateSnapshot {
  contextVersion: number
  list: ApplyRecord[]
  pageNo: number
  finished: boolean
}

const router = useRouter()
const route = useRoute()
const requestedType = String(route.query.type || '')
const defaultType: ApplyTab = hasStoredPermission('project:cost-apply:query')
  ? 'cost'
  : hasStoredPermission('project:material-requisition:query') ? 'material' : 'plan'
const activeType = ref<ApplyTab>(requestedType === 'plan' || requestedType === 'material' || requestedType === 'cost'
  ? requestedType
  : defaultType)
const canQueryCost = computed(() => hasStoredPermission('project:cost-apply:query'))
const canQueryMaterial = computed(() => hasStoredPermission('project:material-requisition:query'))
const canCreateCost = computed(() => hasStoredPermission('project:cost-apply:create'))
const canCreateMaterial = computed(() => hasStoredPermission('project:material-requisition:create'))
const canUpdateCost = computed(() => hasStoredPermission('project:cost-apply:update'))
const canUpdateMaterial = computed(() => hasStoredPermission('project:material-requisition:update'))
const canDeleteCost = computed(() => hasStoredPermission('project:cost-apply:delete'))
const canDeleteMaterial = computed(() => hasStoredPermission('project:material-requisition:delete'))
const canQueryActive = computed(() => activeType.value === 'cost'
  ? canQueryCost.value
  : activeType.value === 'material' && canQueryMaterial.value)
const list = ref<ApplyRecord[]>([])
const pageNo = ref(1)
const loading = ref(false)
const refreshing = ref(false)
const finished = ref(false)
const loadError = ref('')
const filterError = ref('')
const submitError = ref('')
const submittingItemId = ref<string | null>(null)
const submitRetryItem = ref<ApplyRecord | null>(null)
const versionLoadingItemId = ref<string | null>(null)
const versionError = ref('')
const versionRetryItem = ref<ApplyRecord | null>(null)
const filters = reactive({ projectId: '', approvalStatus: '', applyNo: '', costType: '' })
const detailPopupVisible = ref(false)
const detailPopupType = ref<LegacyApplyTab>('cost')
const selectedCostApply = ref<CostApply | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const detailItemId = ref('')
const selectedMaterialRequisition = ref<MaterialRequisition | null>(null)
const materialDetailLoading = ref(false)
const materialDetailError = ref('')
const materialDetailItemId = ref('')
const materialLifecycleTarget = ref<ApplyRecord | null>(null)
const materialLifecycleReason = ref('')
const materialLifecycleFormError = ref('')
const materialLifecycleError = ref('')
const materialLifecycleRetry = ref<MaterialLifecycleRetry | null>(null)
const lifecycleSubmitting = ref(false)
let listContextVersion = 0
let detailRequestVersion = 0
let materialDetailRequestVersion = 0
let versionRequestVersion = 0
let reloadSnapshot: ListStateSnapshot | null = null
let failedReloadContextVersion: number | null = null

const normalizeRecords = (data: { list?: ApplyRecord[]; records?: ApplyRecord[] }): ApplyRecord[] => data.list || data.records || []
const isCostApply = (item: ApplyRecord): item is CostApply => 'applyNo' in item
const isMaterialRequisition = (item: ApplyRecord): item is MaterialRequisition => !isCostApply(item)
const recordType = (item: ApplyRecord): LegacyApplyTab => ('applyNo' in item ? 'cost' : 'material')
const hasAction = (item: ApplyRecord, action: NonNullable<ApplyRecord['availableActions']>[number]) =>
  item.availableActions?.includes(action) === true
const isCurrentListContext = (contextVersion: number, type: LegacyApplyTab) =>
  contextVersion === listContextVersion && type === activeType.value

const errorMessage = (error: unknown, fallback = '申请列表加载失败，请重试') =>
  error instanceof Error && error.message ? error.message : fallback

const buildQuery = (): ApplyQuery | null => {
  filterError.value = ''
  const commonQuery: Pick<CostApplyQuery, 'pageNo' | 'pageSize' | 'projectId' | 'approvalStatus'> = {
    pageNo: pageNo.value,
    pageSize: 10
  }
  if (filters.projectId.trim()) {
    const projectId = normalizeLongId(filters.projectId)
    if (projectId === null) {
      filterError.value = '所选项目无效，请重新选择'
      showFailToast('所选项目无效，请重新选择')
      return null
    }
    commonQuery.projectId = projectId
  }
  if (filters.approvalStatus.trim()) commonQuery.approvalStatus = filters.approvalStatus.trim()
  if (activeType.value === 'cost') {
    return {
      type: 'cost',
      query: {
        ...commonQuery,
        ...(filters.applyNo.trim() ? { applyNo: filters.applyNo.trim() } : {}),
        ...(filters.costType.trim() ? { costType: filters.costType.trim() } : {})
      }
    }
  }
  return { type: 'material', query: commonQuery }
}

const loadList = async () => {
  const contextVersion = listContextVersion
  if (activeType.value === 'plan') {
    loading.value = false
    refreshing.value = false
    finished.value = true
    return
  }
  const type: LegacyApplyTab = activeType.value
  if (failedReloadContextVersion === contextVersion) {
    loading.value = false
    refreshing.value = false
    return
  }
  if (!hasStoredPermission(type === 'cost' ? 'project:cost-apply:query' : 'project:material-requisition:query')) {
    finished.value = true
    loading.value = false
    refreshing.value = false
    return
  }
      const query = buildQuery()
      if (!query) {
        const snapshot = reloadSnapshot
        if (snapshot?.contextVersion === contextVersion) {
          list.value = snapshot.list
          pageNo.value = snapshot.pageNo
          finished.value = snapshot.finished
          reloadSnapshot = null
          failedReloadContextVersion = contextVersion
        } else {
          finished.value = true
        }
        loading.value = false
        refreshing.value = false
        return
  }
  loadError.value = ''
  try {
    const data = query.type === 'cost'
      ? await getCostApplyPage(query.query)
      : await getMaterialRequisitionPage(query.query)
    if (!isCurrentListContext(contextVersion, type)) return
    const records: ApplyRecord[] = normalizeRecords(data)
    list.value.push(...records)
    finished.value = list.value.length >= data.total || records.length === 0
    pageNo.value += 1
    if (reloadSnapshot?.contextVersion === contextVersion) reloadSnapshot = null
  } catch (error) {
    if (isCurrentListContext(contextVersion, type)) {
      loadError.value = errorMessage(error)
      const snapshot = reloadSnapshot
      if (snapshot?.contextVersion === contextVersion) {
        list.value = snapshot.list
        pageNo.value = snapshot.pageNo
        finished.value = snapshot.finished
        reloadSnapshot = null
        failedReloadContextVersion = contextVersion
      } else {
        finished.value = true
      }
    }
  } finally {
    if (isCurrentListContext(contextVersion, type)) {
      loading.value = false
      refreshing.value = false
    }
  }
}

const reload = () => {
  const nextContextVersion = listContextVersion + 1
  reloadSnapshot = {
    contextVersion: nextContextVersion,
    list: list.value,
    pageNo: pageNo.value,
    finished: finished.value
  }
  failedReloadContextVersion = null
  listContextVersion = nextContextVersion
  detailRequestVersion += 1
  materialDetailRequestVersion += 1
  detailPopupVisible.value = false
  selectedCostApply.value = null
  detailError.value = ''
  detailItemId.value = ''
  detailLoading.value = false
  selectedMaterialRequisition.value = null
  materialDetailError.value = ''
  materialDetailItemId.value = ''
  materialDetailLoading.value = false
  list.value = []
  pageNo.value = 1
  loading.value = true
  finished.value = false
  loadError.value = ''
  submitError.value = ''
  submitRetryItem.value = null
  versionRequestVersion += 1
  versionLoadingItemId.value = null
  versionError.value = ''
  versionRetryItem.value = null
  return loadList()
}

const handleTabChange = () => {
  void router.replace({ query: { type: activeType.value } })
  if (activeType.value === 'plan') {
    listContextVersion += 1
    loading.value = false
    refreshing.value = false
    closeDetailPopup()
    closeMaterialLifecycle()
    return
  }
  void reload()
}

const search = () => reload()

const resetFilters = () => {
  filters.projectId = ''
  filters.approvalStatus = ''
  filters.applyNo = ''
  filters.costType = ''
  filterError.value = ''
  reload()
}

const retryLoad = () => {
  if (failedReloadContextVersion === listContextVersion) {
    void reload()
    return
  }
  loadError.value = ''
  finished.value = false
  loading.value = true
  void loadList()
}

const showCostDetail = async (item: ApplyRecord) => {
  if (recordType(item) !== 'cost' || !canQueryCost.value) return
  const requestVersion = ++detailRequestVersion
  const contextVersion = listContextVersion
  const id = String(item.id)
  detailPopupType.value = 'cost'
  detailPopupVisible.value = true
  selectedCostApply.value = null
  detailItemId.value = id
  detailError.value = ''
  detailLoading.value = true
  try {
    const detail = await getCostApply(id)
    if (requestVersion !== detailRequestVersion || contextVersion !== listContextVersion || activeType.value !== 'cost') return
    selectedCostApply.value = detail
  } catch (error) {
    if (requestVersion === detailRequestVersion && contextVersion === listContextVersion && activeType.value === 'cost') {
      detailError.value = errorMessage(error)
    }
  } finally {
    if (requestVersion === detailRequestVersion && contextVersion === listContextVersion && activeType.value === 'cost') {
      detailLoading.value = false
    }
  }
}

const retryCostDetail = () => {
  const item = list.value.find((record) => recordType(record) === 'cost' && String(record.id) === detailItemId.value)
  if (item) void showCostDetail(item)
}

const showMaterialDetail = async (item: ApplyRecord) => {
  if (recordType(item) !== 'material' || !canQueryMaterial.value || materialDetailLoading.value) return
  const requestVersion = ++materialDetailRequestVersion
  const contextVersion = listContextVersion
  const id = String(item.id)
  detailPopupType.value = 'material'
  detailPopupVisible.value = true
  selectedMaterialRequisition.value = null
  materialDetailItemId.value = id
  materialDetailError.value = ''
  materialDetailLoading.value = true
  try {
    const detail = await getMaterialRequisition(id)
    if (requestVersion !== materialDetailRequestVersion || contextVersion !== listContextVersion || activeType.value !== 'material') return
    selectedMaterialRequisition.value = detail
  } catch (error) {
    if (requestVersion === materialDetailRequestVersion && contextVersion === listContextVersion && activeType.value === 'material') {
      materialDetailError.value = errorMessage(error)
    }
  } finally {
    if (requestVersion === materialDetailRequestVersion && contextVersion === listContextVersion && activeType.value === 'material') {
      materialDetailLoading.value = false
    }
  }
}

const retryMaterialDetail = () => {
  const item = list.value.find((record) => recordType(record) === 'material' && String(record.id) === materialDetailItemId.value)
  if (item) void showMaterialDetail(item)
}

const closeDetailPopup = () => {
  detailRequestVersion += 1
  materialDetailRequestVersion += 1
  detailPopupVisible.value = false
  selectedCostApply.value = null
  detailLoading.value = false
  detailError.value = ''
  detailItemId.value = ''
  selectedMaterialRequisition.value = null
  materialDetailLoading.value = false
  materialDetailError.value = ''
  materialDetailItemId.value = ''
}

const applicationNo = (item: ApplyRecord) => ('applyNo' in item ? item.applyNo : item.requisitionNo)
const relatedName = (name: string | undefined, id: unknown) => name?.trim() || (id != null && id !== '' ? '名称不可用' : '—')

const summaryText = (item: ApplyRecord) => {
  if (isCostApply(item)) {
    return `${item.costType} · ${formatAmount(item.amount)} 元`
  }
  const count = item.itemCount ?? item.items?.length
  return `${item.reason || '领料申请'} · ${count == null ? '明细数量待加载' : `${count} 项物料`}`
}

const formatAmount = (value: string) => formatDisplayNumber(value)

const statusText = (status?: string) => {
  const map: Record<string, string> = {
    draft: '草稿',
    processing: '审批中',
    approved: '已通过',
    rejected: '已驳回',
    confirmed: '已通过',
    superseded: '已替代',
    withdrawn: '已撤回',
    canceled: '已取消',
    cancelled: '已取消'
  }
  return status ? map[status] || '状态未知' : '未设置'
}

const statusColor = (status?: string) => {
  if (status === 'approved' || status === 'confirmed') return '#eef8f1'
  if (status === 'rejected' || status === 'canceled' || status === 'cancelled') return '#fff0ed'
  if (status === 'processing') return '#fff5df'
  if (status === 'withdrawn' || status === 'superseded') return '#eef1f5'
  return '#f6efe2'
}

const editMaterialApplication = (item: ApplyRecord) => {
  if (recordType(item) !== 'material' || !hasAction(item, 'EDIT') || !canUpdateMaterial.value) return
  const id = normalizeLongId(String(item.id))
  if (id === null) {
    showFailToast('申请记录 ID 无效')
    return
  }
  void router.push({ path: '/apply/material/create', query: { id } })
}

const openMaterialLifecycle = (item: ApplyRecord) => {
  const canUpdate = recordType(item) === 'cost' ? canUpdateCost.value : canUpdateMaterial.value
  if (!canUpdate || lifecycleSubmitting.value || !hasAction(item, 'WITHDRAW')) return
  materialLifecycleTarget.value = item
  materialLifecycleReason.value = ''
  materialLifecycleFormError.value = ''
  materialLifecycleError.value = ''
  materialLifecycleRetry.value = null
}

const closeMaterialLifecycle = () => {
  if (lifecycleSubmitting.value) return
  materialLifecycleTarget.value = null
  materialLifecycleReason.value = ''
  materialLifecycleFormError.value = ''
  materialLifecycleError.value = ''
  materialLifecycleRetry.value = null
}

const executeMaterialLifecycle = async (
  item: ApplyRecord,
  reason: string,
  confirmAction: boolean
) => {
  if (lifecycleSubmitting.value || !canUpdateMaterial.value) return
  const id = normalizeLongId(String(item.id))
  const normalizedReason = reason.trim()
  materialLifecycleFormError.value = ''
  if (id === null) {
    materialLifecycleFormError.value = '申请记录 ID 无效'
    return
  }
  if (!normalizedReason) {
    materialLifecycleFormError.value = '请填写撤回原因'
    return
  }
  if (normalizedReason.length > 500) {
    materialLifecycleFormError.value = '原因不能超过 500 个字符'
    return
  }

  lifecycleSubmitting.value = true
  materialLifecycleError.value = ''
  const actionText = '撤回'
  try {
    if (confirmAction) {
      await showConfirmDialog({
        title: `确认${actionText}申请`,
        message: `确认撤回 ${applicationNo(item)}？审批任务将终止，申请状态会保留为已撤回。`
      })
    }
    if (recordType(item) === 'cost') {
      await withdrawCostApply(id, normalizedReason)
    } else {
      await withdrawMaterialRequisition(id, normalizedReason)
    }
    materialLifecycleRetry.value = null
    materialLifecycleTarget.value = null
    materialLifecycleReason.value = ''
    showSuccessToast(`申请已${actionText}`)
    await reload()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    materialLifecycleError.value = errorMessage(error, `${actionText}申请失败，请重试`)
    materialLifecycleRetry.value = { item, reason: normalizedReason }
  } finally {
    lifecycleSubmitting.value = false
  }
}

const submitMaterialLifecycle = () => {
  const item = materialLifecycleTarget.value
  if (!item) return
  void executeMaterialLifecycle(item, materialLifecycleReason.value, true)
}

const retryMaterialLifecycle = () => {
  const retry = materialLifecycleRetry.value
  if (!retry) return
  materialLifecycleTarget.value = retry.item
  materialLifecycleReason.value = retry.reason
  void executeMaterialLifecycle(retry.item, retry.reason, false)
}

const deleteApplication = async (item: ApplyRecord) => {
  const canDelete = recordType(item) === 'cost' ? canDeleteCost.value : canDeleteMaterial.value
  if (!canDelete || lifecycleSubmitting.value || !hasAction(item, 'DELETE')) return
  const id = normalizeLongId(String(item.id))
  if (id === null) return showFailToast('申请记录 ID 无效')
  lifecycleSubmitting.value = true
  try {
    await showConfirmDialog({
      title: '确认删除草稿',
      message: `确认删除 ${applicationNo(item)}？删除后不可恢复。`
    })
    if (recordType(item) === 'cost') await deleteCostApply(id)
    else await deleteMaterialRequisition(id)
    showSuccessToast('申请草稿已删除')
    await reload()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') showFailToast(errorMessage(error, '删除申请失败，请重试'))
  } finally {
    lifecycleSubmitting.value = false
  }
}

const submitApplication = async (item: ApplyRecord) => {
  if (submittingItemId.value !== null) return
  if (!hasAction(item, 'SUBMIT')) return
  const type = recordType(item)
  if (!hasStoredPermission(type === 'cost' ? 'project:cost-apply:update' : 'project:material-requisition:update')) return
  const applicationType = type === 'cost' ? '费用申请' : '领料申请'
  submittingItemId.value = item.id
  submitError.value = ''
  submitRetryItem.value = null
  try {
    await showConfirmDialog({
      title: '确认提交审批',
      message: `确认提交${applicationType} ${applicationNo(item)}？提交后将进入审批流程，并冻结当前版本，审批完成前不能再编辑。`
    })
  } catch (error) {
    if (error === 'cancel' || error === 'close') {
      submittingItemId.value = null
      return
    }
    submitError.value = errorMessage(error, '提交申请失败，请重试')
    submitRetryItem.value = item
    return
  } finally {
    if (submittingItemId.value === item.id && submitError.value && submitRetryItem.value === item) {
      submittingItemId.value = null
    }
  }
  try {
    if (type === 'cost') {
      await submitCostApply(item.id)
    } else {
      await submitMaterialRequisition(item.id)
    }
    submitRetryItem.value = null
    showSuccessToast('已提交审批')
    await reload()
  } catch (error) {
    submitError.value = errorMessage(error, '提交申请失败，请重试')
    submitRetryItem.value = item
  } finally {
    submittingItemId.value = null
  }
}

const retrySubmitApplication = () => {
  const item = submitRetryItem.value
  if (item) void submitApplication(item)
}

const showVersions = async (item: ApplyRecord) => {
  if (versionLoadingItemId.value !== null) return
  const contextVersion = listContextVersion
  const type = recordType(item)
  if (!hasStoredPermission(type === 'cost' ? 'project:cost-apply:query' : 'project:material-requisition:query')) return
  const requestVersion = ++versionRequestVersion
  versionLoadingItemId.value = item.id
  versionError.value = ''
  versionRetryItem.value = null
  try {
    const versions =
      type === 'cost'
        ? await getCostApplyVersionChain(item.id)
        : await getMaterialRequisitionVersionChain(item.id)
    if (requestVersion !== versionRequestVersion || !isCurrentListContext(contextVersion, type)) return
    versionRecords.value = versions
    versionsVisible.value = true
  } catch (error) {
    if (requestVersion === versionRequestVersion && isCurrentListContext(contextVersion, type)) {
      versionError.value = errorMessage(error, '版本链加载失败，请重试')
      versionRetryItem.value = item
    }
  } finally {
    if (requestVersion === versionRequestVersion) versionLoadingItemId.value = null
  }
}

const retryVersionChain = () => {
  const item = versionRetryItem.value
  if (item) void showVersions(item)
}
const planSubpageVisible = ref(false)
const versionsVisible = ref(false)
const versionRecords = ref<ApplyRecord[]>([])
const subpageVisible = computed(() => detailPopupVisible.value || versionsVisible.value || Boolean(materialLifecycleTarget.value))
let subpageScroll = 0
watch(subpageVisible, (visible, previous) => {
  if (visible && !previous) subpageScroll = window.scrollY
  void nextTick(() => window.scrollTo({ top: visible ? 0 : subpageScroll }))
})
function closeSubpage() {
  if (materialLifecycleTarget.value) closeMaterialLifecycle()
  else if (versionsVisible.value) versionsVisible.value = false
  else if (detailPopupVisible.value) closeDetailPopup()
  else goBack(router)
}
</script>

<style scoped>
.apply-list-page {
  padding-right: 12px;
  padding-left: 12px;
  color: var(--ui-text);
  background: #f4f6fa;
}

.list-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid #edf0f5;
  background: rgb(255 255 255 / 96%);
  backdrop-filter: blur(12px);
}

.list-nav :deep(.van-nav-bar__title) {
  color: #18243d;
  font-size: 17px;
  font-weight: 800;
}

.application-workspace,
.filter-panel,
.application-card,
.detail-panel,
.load-error,
.empty-state,
.permission-empty {
  border: 1px solid #e8ecf3;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 7px 22px rgb(35 52 86 / 6%);
}

.application-workspace {
  padding: 16px;
}

.workspace-title {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.workspace-icon,
.quick-icon {
  display: inline-grid;
  flex: 0 0 auto;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 13px;
  color: #fff;
  background: linear-gradient(145deg, #3b8bf3, #216bd2);
  box-shadow: 0 6px 14px rgb(40 120 232 / 20%);
}

.workspace-icon :deep(.van-icon) {
  font-size: 21px;
}

.workspace-title h1 {
  margin: 1px 0 5px;
  color: #17233b;
  font-size: 20px;
  line-height: 1.25;
}

.workspace-title p {
  margin: 0;
  color: #778197;
  font-size: 12px;
  line-height: 1.65;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 15px;
}

.quick-action {
  min-width: 0;
  height: auto;
  min-height: 72px;
  padding: 10px;
  border: 1px solid #e5ebf4;
  border-radius: 14px;
  color: #25334e;
  background: #f9fbfe;
  box-shadow: none;
}

.quick-action.is-primary {
  border-color: #d9e8fb;
  background: #f4f8ff;
}

.quick-action :deep(.van-button__content) {
  width: 100%;
}

.quick-action :deep(.van-button__text) {
  display: grid;
  grid-template-columns: 36px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  width: 100%;
  text-align: left;
}

.quick-copy {
  min-width: 0;
  white-space: normal;
  overflow-wrap: anywhere;
}

.quick-action:only-child {
  grid-column: 1 / -1;
}

.quick-icon {
  width: 36px;
  height: 36px;
  border-radius: 11px;
}

.quick-icon.is-gold {
  background: linear-gradient(145deg, #d9b56e, #b78b3d);
  box-shadow: 0 6px 14px rgb(183 139 61 / 20%);
}

.quick-action strong,
.quick-action small {
  display: block;
}

.quick-action strong {
  font-size: 13px;
  line-height: 1.4;
}

.quick-action small {
  margin-top: 2px;
  color: #8790a2;
  font-size: 10px;
  font-weight: 400;
  line-height: 1.35;
}

.apply-tabs {
  margin: 12px 0;
  overflow: hidden;
  border: 1px solid #e8ecf3;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 5px 16px rgb(35 52 86 / 5%);
}

.apply-tabs :deep(.van-tabs__nav) {
  padding: 0 8px;
  background: transparent;
}

.apply-tabs :deep(.van-tab) {
  min-height: 46px;
  color: #7a8498;
  font-size: 14px;
  font-weight: 700;
}

.apply-tabs :deep(.van-tab--active) {
  color: #246fcf;
}

.filter-panel {
  padding: 14px;
}

.workspace-section-heading,
.results-heading,
.detail-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.workspace-section-heading {
  margin-bottom: 12px;
  padding-bottom: 11px;
  border-bottom: 1px solid #eef1f5;
}

.workspace-section-heading h2,
.results-heading h2 {
  margin: 3px 0 0;
  color: #17233b;
  font-size: 16px;
  line-height: 1.3;
}

.section-kicker {
  display: block;
  color: #2878e8;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: .1em;
}

.section-caption {
  flex: 0 0 auto;
  color: #929aac;
  font-size: 11px;
  line-height: 1.5;
}

.results-heading {
  margin: 17px 2px 10px;
}

.filter-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 10px;
}

.filter-field {
  display: grid;
  min-width: 0;
  align-content: start;
  gap: 6px;
  color: #566176;
  font-size: 12px;
  font-weight: 700;
}

.project-filter :deep(.van-cell) {
  box-sizing: border-box;
  align-items: center;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid #dfe4ed;
  border-radius: 12px;
  background: #fafbfd;
  font: inherit;
  font-weight: 500;
}

.project-filter :deep(.van-cell::after) {
  display: none;
}

.project-filter :deep(.van-field__value) {
  min-width: 0;
}

.project-filter :deep(.van-field__control) {
  color: #202c43;
  font: inherit;
  text-overflow: ellipsis;
}

.project-filter :deep(.van-cell:focus-within) {
  border-color: #5d99e8;
  background: #fff;
  box-shadow: 0 0 0 3px rgb(40 120 232 / 10%);
}

.filter-field input,
.filter-field select {
  box-sizing: border-box;
  width: 100%;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid #dfe4ed;
  border-radius: 12px;
  color: #202c43;
  background: #fafbfd;
  font: inherit;
  font-weight: 500;
  outline: none;
  transition: border-color 160ms ease, box-shadow 160ms ease, background-color 160ms ease;
}

.filter-field input:focus,
.filter-field select:focus,
.lifecycle-panel textarea:focus {
  border-color: #5d99e8;
  background: #fff;
  box-shadow: 0 0 0 3px rgb(40 120 232 / 10%);
}

.filter-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 12px;
}

.filter-actions button,
.card-actions :deep(.van-button),
.lifecycle-actions :deep(.van-button),
.detail-panel button,
.filter-error .secondary-action {
  min-height: 44px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 800;
}

.filter-actions button,
.detail-panel button {
  border: 0;
}

.primary-action {
  color: #fff;
  background: linear-gradient(135deg, #3c8df2, #236fda);
  box-shadow: 0 7px 14px rgb(40 120 232 / 17%);
}

.secondary-action {
  border: 1px solid #dbe6f4 !important;
  color: #286fc9;
  background: #f6f9fd;
  box-shadow: none;
}

.warning-action,
.danger-action {
  min-height: 44px;
  border-radius: 12px;
  font-weight: 800;
  box-shadow: none;
}

.warning-action {
  border: 1px solid #ead7aa;
  color: #9b7024;
  background: #fff9ea;
}

.danger-action {
  border: 1px solid #f0d2ce;
  color: #bd4c43;
  background: #fff6f5;
}

.filter-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 10px 0 0;
  color: #b94d45;
  font-size: 12px;
  line-height: 1.6;
}

.filter-error .secondary-action {
  flex: 0 0 auto;
  padding: 0 12px;
}

.application-card {
  position: relative;
  margin-bottom: 10px;
  padding: 14px;
  overflow: hidden;
}

.application-card::before {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  background: linear-gradient(180deg, #3b8bf1, #caa45d);
  content: '';
}

.task-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.task-header > div {
  min-width: 0;
}

.application-kind {
  display: block;
  margin-bottom: 4px;
  color: #987333;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: .05em;
}

.card-title {
  margin: 0;
  overflow-wrap: anywhere;
  color: #18243d;
  font-size: 16px;
  line-height: 1.45;
}

.status-chip {
  flex: 0 0 auto;
  min-width: 54px;
  padding: 5px 8px;
  border: 1px solid rgb(29 58 101 / 6%);
  border-radius: 999px;
  color: #3e4b61;
  font-size: 11px;
  font-weight: 800;
  line-height: 1.2;
  text-align: center;
}

.application-facts,
.detail-facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0;
  margin: 12px 0 0;
  overflow: hidden;
  border: 1px solid #edf0f5;
  border-radius: 12px;
  background: #fafbfd;
}

.application-facts div,
.detail-facts div {
  min-width: 0;
  padding: 9px 10px;
  border-bottom: 1px solid #edf0f5;
}

.application-facts div:nth-child(odd),
.detail-facts div:nth-child(odd) {
  border-right: 1px solid #edf0f5;
}

.application-facts div:nth-last-child(-n + 2),
.detail-facts div:nth-last-child(-n + 2) {
  border-bottom: 0;
}

.application-facts dt,
.detail-facts dt {
  margin-bottom: 3px;
  color: #9099aa;
  font-size: 10px;
  line-height: 1.4;
}

.application-facts dd,
.detail-facts dd {
  margin: 0;
  overflow-wrap: anywhere;
  color: #364258;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.55;
}

.card-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.card-actions :deep(.van-button) {
  flex: 1 1 72px;
  min-width: 72px;
  margin: 0;
}

.load-error {
  padding: 12px;
}

.empty-state,
.permission-empty {
  margin: 12px 0;
  padding: 26px 16px;
  color: #818a9d;
  font-size: 13px;
  line-height: 1.6;
  text-align: center;
}

.detail-panel {
  margin: 0;
  padding: 14px;
  border-top: 3px solid var(--ui-gold-600);
}

.application-detail-popup__body { padding: 16px 0 calc(18px + env(safe-area-inset-bottom)); }

.detail-heading {
  align-items: center;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid #eef1f5;
}

.detail-heading .card-title {
  margin: 3px 0 0;
}

.detail-facts {
  margin-top: 0;
}

.detail-description {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin: 12px 0;
  padding: 11px 12px;
  border-radius: 11px;
  color: #5d687b;
  background: #f7f9fc;
  font-size: 12px;
  line-height: 1.65;
}

.detail-description strong {
  color: #303d54;
  font-size: 11px;
}

.detail-items {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #edf0f5;
}

.compact-title {
  margin: 0 0 8px;
  color: #233048;
  font-size: 13px;
}

.card-meta {
  margin: 6px 0 0;
  color: #737e92;
  font-size: 12px;
  line-height: 1.65;
}

.lifecycle-panel {
  margin: 16px 0;
  padding: 16px;
  border: 1px solid #e0e6ef;
  border-radius: 18px;
  background: #fff;
  box-shadow: 0 18px 46px rgb(23 35 59 / 24%);
}

.lifecycle-panel header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.lifecycle-panel h2 {
  margin: 3px 0 0;
  color: #17233b;
  font-size: 17px;
}

.lifecycle-panel header button {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  color: #687388;
  background: #f4f6f9;
}

.lifecycle-panel > p {
  margin: 10px 0;
  color: #747f92;
  font-size: 12px;
  line-height: 1.6;
}

.lifecycle-panel label {
  display: block;
  margin-bottom: 6px;
  color: #46536a;
  font-size: 12px;
  font-weight: 800;
}

.lifecycle-panel textarea {
  box-sizing: border-box;
  width: 100%;
  padding: 11px 12px;
  resize: vertical;
  border: 1px solid #dfe4ed;
  border-radius: 12px;
  color: #202c43;
  background: #fafbfd;
  font: inherit;
  font-size: 13px;
  line-height: 1.6;
  outline: none;
}

.lifecycle-form-error {
  margin: 7px 0 0 !important;
  color: #b94d45 !important;
}

.lifecycle-actions {
  display: grid;
  grid-template-columns: 1fr 1.4fr;
  gap: 10px;
  margin-top: 12px;
}

@media (max-width: 479px) {
  .quick-grid {
    grid-template-columns: 1fr;
  }

  .quick-action {
    min-height: 64px;
  }
}

@media (min-width: 410px) {
  .apply-list-page {
    padding-right: 16px;
    padding-left: 16px;
  }

  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .lifecycle-panel {
    right: 16px;
    left: 16px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .filter-field input,
  .filter-field select,
  .lifecycle-panel textarea {
    transition: none;
  }
}
</style>
