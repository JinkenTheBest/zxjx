<template>
  <section class="plan-records">
    <div v-show="!subpageVisible">
    <section class="filter-panel" aria-label="计划申请筛选">
      <header class="section-heading">
        <div><span>筛选条件</span><h2>计划申请筛选</h2></div>
      </header>
      <div class="filter-grid">
        <div class="filter-field project-filter">
          <label for="plan-filter-projectId">项目</label>
          <ProjectSelectField
            id="plan-filter-projectId"
            v-model="filters.projectId"
            label=""
            placeholder="请选择或检索项目"
          />
        </div>
        <label class="filter-field" for="plan-filter-status">
          <span>审批状态</span>
          <select id="plan-filter-status" v-model="filters.status">
            <option value="">全部状态</option>
            <option value="draft">草稿</option>
            <option value="processing">审批中</option>
            <option value="approved">已通过</option>
            <option value="rejected">已驳回</option>
            <option value="withdrawn">已撤回</option>
          </select>
        </label>
        <label class="filter-field" for="plan-filter-planNo">
          <span>计划名称</span>
          <input id="plan-filter-planNo" v-model.trim="filters.planNo" autocomplete="off" placeholder="可选" />
        </label>
        <label class="filter-field" for="plan-filter-planType">
          <span>计划类型</span>
          <input id="plan-filter-planType" v-model.trim="filters.planType" autocomplete="off" placeholder="可选" />
        </label>
      </div>
      <div class="filter-actions">
        <button type="button" class="primary-action" @click="search">查询</button>
        <button type="button" class="secondary-action" @click="resetFilters">重置</button>
      </div>
      <p v-if="filterError" class="inline-error" role="alert">{{ filterError }}</p>
    </section>

    <header class="results-heading">
      <div><span>申请记录</span><h2>计划申请</h2></div>
    </header>

    <template v-if="canQuery">
      <van-pull-refresh v-model="refreshing" @refresh="reload">
        <van-list v-model:loading="loading" :finished="finished" finished-text="没有更多申请" @load="loadList">
          <article v-for="item in list" :key="item.id" class="application-card">
            <header class="card-header">
              <div><span>计划申请</span><h2>{{ item.planNo || '计划名称不可用' }}</h2></div>
              <strong class="status-chip" :style="{ backgroundColor: statusColor(item.status) }">
                {{ statusText(item.status) }}
              </strong>
            </header>
            <dl class="application-facts">
              <div><dt>项目名称</dt><dd>{{ relatedName(item.projectName, item.projectId) }}</dd></div>
              <div><dt>计划类型</dt><dd>{{ item.planType || '—' }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(item.createTime, item.createTime ? '时间异常' : '—') }}</dd></div>
              <div><dt>申请金额</dt><dd>{{ formatAmount(item.amount) }}</dd></div>
            </dl>
            <p class="summary">{{ item.content || item.reason || item.supplier || '暂无申请说明' }}</p>
            <div class="card-actions">
              <van-button
                v-if="hasAction(item, 'EDIT') && canCreate && canUpdate"
                class="secondary-action"
                size="small"
                :disabled="operatingId !== null"
                @click="editPlan(item)"
              >编辑</van-button>
              <van-button
                v-if="hasAction(item, 'SUBMIT') && canUpdate"
                class="primary-action"
                size="small"
                :loading="operatingId === item.id && operatingAction === 'submit'"
                :disabled="operatingId !== null"
                @click="submitPlan(item)"
              >提交</van-button>
              <van-button class="secondary-action" size="small" :disabled="operatingId !== null" @click="showDetail(item)">详情</van-button>
              <van-button
                v-if="hasAction(item, 'WITHDRAW') && canUpdate"
                class="warning-action"
                size="small"
                :disabled="operatingId !== null"
                @click="openWithdraw(item)"
              >撤回</van-button>
              <van-button
                v-if="hasAction(item, 'DELETE') && canDelete"
                class="danger-action"
                size="small"
                :loading="operatingId === item.id && operatingAction === 'delete'"
                :disabled="operatingId !== null"
                @click="deletePlan(item)"
              >删除</van-button>
            </div>
          </article>
        </van-list>
        <div v-if="loadError" class="load-error" role="alert">
          <span>{{ loadError }}</span>
          <button type="button" class="secondary-action" @click="retryLoad">重试</button>
        </div>
        <div v-if="!loading && !loadError && list.length === 0" class="empty-state">暂无计划申请记录</div>
      </van-pull-refresh>
    </template>
    <section v-else class="permission-empty" role="alert">当前账号无权查看计划申请</section>

    </div>
    <van-nav-bar v-if="subpageVisible" fixed :title="detailVisible ? '计划申请详情' : '撤回计划申请'" left-arrow @click-left="detailVisible ? closeDetail() : closeWithdraw()" />
    <section v-if="withdrawTarget" class="lifecycle-panel" aria-label="计划申请撤回">
      <header>
        <div><span>状态操作</span><h2>撤回计划申请</h2></div>
        <button type="button" aria-label="关闭撤回操作" :disabled="operatingId !== null" @click="closeWithdraw">
          <van-icon name="cross" aria-hidden="true" />
        </button>
      </header>
      <p>{{ withdrawTarget.planNo }} · 当前状态 {{ statusText(withdrawTarget.status) }}</p>
      <label for="plan-withdraw-reason">撤回原因</label>
      <textarea id="plan-withdraw-reason" v-model="withdrawReason" maxlength="500" rows="4" placeholder="说明撤回原因（必填）"></textarea>
      <p v-if="withdrawError" class="inline-error" role="alert">{{ withdrawError }}</p>
      <div class="lifecycle-actions">
        <van-button class="secondary-action" :disabled="operatingId !== null" @click="closeWithdraw">返回</van-button>
        <van-button
          class="warning-action"
          :loading="operatingId === withdrawTarget.id && operatingAction === 'withdraw'"
          :disabled="operatingId !== null"
          @click="confirmWithdraw"
        >确认撤回</van-button>
      </div>
    </section>

    <section v-if="detailVisible" class="detail-page">
      <div class="detail-body">
        <section v-if="detailLoading" class="detail-card"><p>正在加载计划申请详情…</p></section>
        <section v-else-if="detailError" class="detail-card load-error" role="alert">
          <span>{{ detailError }}</span><button type="button" class="secondary-action" @click="retryDetail">重试</button>
        </section>
        <section v-else-if="selectedPlan" class="detail-card" aria-label="计划申请详情">
          <header class="detail-heading">
            <div><span>申请单据</span><h2>计划申请详情</h2></div>
            <strong class="status-chip" :style="{ backgroundColor: statusColor(selectedPlan.status) }">{{ statusText(selectedPlan.status) }}</strong>
          </header>
          <dl class="detail-facts">
            <div><dt>计划名称</dt><dd>{{ selectedPlan.planNo }}</dd></div>
            <div><dt>项目名称</dt><dd>{{ relatedName(selectedPlan.projectName, selectedPlan.projectId) }}</dd></div>
            <div><dt>计划类型</dt><dd>{{ selectedPlan.planType || '—' }}</dd></div>
            <div><dt>供应商</dt><dd>{{ selectedPlan.supplier || '—' }}</dd></div>
            <div><dt>申请金额</dt><dd>{{ formatAmount(selectedPlan.amount) }}</dd></div>
            <div><dt>预算金额</dt><dd>{{ formatAmount(selectedPlan.budget) }}</dd></div>
            <div><dt>申请人</dt><dd>{{ relatedName(selectedPlan.applicantUserName, selectedPlan.applicantUserId) }}</dd></div>
            <div><dt>申请部门</dt><dd>{{ relatedName(selectedPlan.applicantDeptName, selectedPlan.applicantDeptId) }}</dd></div>
            <div><dt>提交时间</dt><dd>{{ formatDisplayDateTime(selectedPlan.submitTime, selectedPlan.submitTime ? '时间异常' : '—') }}</dd></div>
            <div><dt>通过时间</dt><dd>{{ formatDisplayDateTime(selectedPlan.approveTime, selectedPlan.approveTime ? '时间异常' : '—') }}</dd></div>
          </dl>
          <PlanPurchaseItems v-if="selectedPlan.purchaseItems?.length" :model-value="selectedPlan.purchaseItems" :project-id="String(selectedPlan.projectId || '')" :project-name="selectedPlan.projectName" readonly />
          <div class="description"><strong>计划内容</strong><p>{{ selectedPlan.content || '—' }}</p></div>
          <div class="description"><strong>申请原因</strong><p>{{ selectedPlan.reason || '—' }}</p></div>
          <FileUploadField v-if="selectedPlan.attachmentUrls?.length" :model-value="selectedPlan.attachmentUrls" label="附件" readonly />
          <CustomFieldsEditor :model-value="selectedPlan.customData || {}" readonly />
          <div class="description"><strong>备注</strong><p>{{ selectedPlan.remark || '—' }}</p></div>
          <p v-if="traceLoading" class="trace-state">正在加载审批轨迹…</p>
          <div v-else-if="traceError" class="load-error" role="alert">
            <span>{{ traceError }}</span><button type="button" class="secondary-action" @click="loadTrace">重试轨迹</button>
          </div>
          <ApprovalTracePanel v-else :trace="selectedTrace" />
        </section>
      </div>
    </section>
  </section>
</template>

<script setup lang="ts">
import PlanPurchaseItems from '@/components/PlanPurchaseItems.vue'
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast } from 'vant'

import {
  deletePlanApproval,
  getPlanApproval,
  getMyPlanApprovalPage,
  getPlanApprovalTrace,
  submitPlanApproval,
  withdrawPlanApproval,
  type PlanApproval,
  type PlanApprovalAction,
  type PlanApprovalQuery
} from '@/api/mobilePlanApproval'
import type { ApprovalTrace } from '@/api/approvalTrace'
import { normalizeLongId } from '@/api/mobileReport'
import ApprovalTracePanel from '@/components/ApprovalTracePanel.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { hasStoredPermission } from '@/utils/permissions'

type OperatingAction = 'submit' | 'delete' | 'withdraw'

const router = useRouter()
const canQuery = computed(() => hasStoredPermission('project:plan-approval:query'))
const canCreate = computed(() => hasStoredPermission('project:plan-approval:create'))
const canUpdate = computed(() => hasStoredPermission('project:plan-approval:update'))
const canDelete = computed(() => hasStoredPermission('project:plan-approval:delete'))
const filters = reactive({ projectId: '', status: '', planNo: '', planType: '' })
const list = ref<PlanApproval[]>([])
const pageNo = ref(1)
const loading = ref(false)
const refreshing = ref(false)
const finished = ref(false)
const loadError = ref('')
const filterError = ref('')
const operatingId = ref<string | null>(null)
const operatingAction = ref<OperatingAction | null>(null)
const withdrawTarget = ref<PlanApproval | null>(null)
const withdrawReason = ref('')
const withdrawError = ref('')
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailId = ref('')
const selectedPlan = ref<PlanApproval | null>(null)
const selectedTrace = ref<ApprovalTrace>()
const traceLoading = ref(false)
const traceError = ref('')
let listGeneration = 0
let detailGeneration = 0

const errorMessage = (error: unknown, fallback: string) =>
  error instanceof Error && error.message ? error.message : fallback
const hasAction = (item: PlanApproval, action: PlanApprovalAction) => item.availableActions?.includes(action) === true
const relatedName = (name: string | undefined, id: unknown) => name?.trim() || (id != null && id !== '' ? '名称不可用' : '—')
const formatAmount = (value?: string) => value == null || value === '' ? '—' : `${formatDisplayNumber(value)} 元`
const statusText = (status?: string) => {
  const labels: Record<string, string> = {
    draft: '草稿', processing: '审批中', approved: '已通过', rejected: '已驳回',
    withdrawn: '已撤回', canceled: '已取消', cancelled: '已取消'
  }
  return status ? labels[status] || '状态未知' : '未设置'
}
const statusColor = (status?: string) => {
  if (status === 'approved') return '#eef8f1'
  if (status === 'rejected' || status === 'canceled' || status === 'cancelled') return '#fff0ed'
  if (status === 'processing') return '#fff5df'
  if (status === 'withdrawn') return '#eef1f5'
  return '#f6efe2'
}

const buildQuery = (): PlanApprovalQuery | null => {
  filterError.value = ''
  const query: PlanApprovalQuery = { pageNo: pageNo.value, pageSize: 10 }
  if (filters.projectId.trim()) {
    const projectId = normalizeLongId(filters.projectId)
    if (!projectId) {
      filterError.value = '所选项目无效，请重新选择'
      showFailToast(filterError.value)
      return null
    }
    query.projectId = projectId
  }
  if (filters.status) query.status = filters.status
  if (filters.planNo.trim()) query.planNo = filters.planNo.trim()
  if (filters.planType.trim()) query.planType = filters.planType.trim()
  return query
}

const loadList = async () => {
  if (!canQuery.value) {
    loading.value = false
    refreshing.value = false
    finished.value = true
    return
  }
  const generation = listGeneration
  loadError.value = ''
  try {
    const query = buildQuery()
    if (!query) {
      finished.value = true
      return
    }
    const data = await getMyPlanApprovalPage(query)
    if (generation !== listGeneration) return
    const records = data.list || data.records || []
    list.value.push(...records)
    finished.value = list.value.length >= data.total || records.length === 0
    pageNo.value += 1
  } catch (error) {
    if (generation === listGeneration) {
      loadError.value = errorMessage(error, '计划申请列表加载失败，请重试')
      finished.value = true
    }
  } finally {
    if (generation === listGeneration) {
      loading.value = false
      refreshing.value = false
    }
  }
}

const reload = () => {
  listGeneration += 1
  list.value = []
  pageNo.value = 1
  finished.value = false
  loadError.value = ''
  loading.value = true
  return loadList()
}
const search = () => void reload()
const resetFilters = () => {
  Object.assign(filters, { projectId: '', status: '', planNo: '', planType: '' })
  filterError.value = ''
  void reload()
}
const retryLoad = () => {
  finished.value = false
  loadError.value = ''
  loading.value = true
  void loadList()
}

const editPlan = (item: PlanApproval) => {
  if (!hasAction(item, 'EDIT') || !canCreate.value || !canUpdate.value) return
  const id = normalizeLongId(item.id)
  if (!id) return showFailToast('计划申请 ID 无效')
  void router.push({ path: '/apply/outsourcing/create', query: { id } })
}

const submitPlan = async (item: PlanApproval) => {
  if (!hasAction(item, 'SUBMIT') || !canUpdate.value || operatingId.value !== null) return
  const id = normalizeLongId(item.id)
  if (!id) return showFailToast('计划申请 ID 无效')
  try {
    await showConfirmDialog({ title: '确认提交审批', message: `确认提交计划申请 ${item.planNo}？提交后审批完成前不能再编辑。` })
    operatingId.value = item.id
    operatingAction.value = 'submit'
    await submitPlanApproval(id)
    showSuccessToast('计划申请已提交')
    await reload()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') showFailToast(errorMessage(error, '提交计划申请失败，请重试'))
  } finally {
    operatingId.value = null
    operatingAction.value = null
  }
}

const deletePlan = async (item: PlanApproval) => {
  if (!hasAction(item, 'DELETE') || !canDelete.value || operatingId.value !== null) return
  const id = normalizeLongId(item.id)
  if (!id) return showFailToast('计划申请 ID 无效')
  try {
    await showConfirmDialog({ title: '确认删除草稿', message: `确认删除计划申请 ${item.planNo}？` })
    operatingId.value = item.id
    operatingAction.value = 'delete'
    await deletePlanApproval(id)
    showSuccessToast('计划申请草稿已删除')
    await reload()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') showFailToast(errorMessage(error, '删除计划申请失败，请重试'))
  } finally {
    operatingId.value = null
    operatingAction.value = null
  }
}

const openWithdraw = (item: PlanApproval) => {
  if (!hasAction(item, 'WITHDRAW') || !canUpdate.value || operatingId.value !== null) return
  withdrawTarget.value = item
  withdrawReason.value = ''
  withdrawError.value = ''
}
const closeWithdraw = () => {
  if (operatingId.value !== null) return
  withdrawTarget.value = null
  withdrawReason.value = ''
  withdrawError.value = ''
}
const confirmWithdraw = async () => {
  const item = withdrawTarget.value
  if (!item || operatingId.value !== null) return
  const reason = withdrawReason.value.trim()
  if (!reason) {
    withdrawError.value = '请填写撤回原因'
    return
  }
  const id = normalizeLongId(item.id)
  if (!id) {
    withdrawError.value = '计划申请 ID 无效'
    return
  }
  try {
    await showConfirmDialog({ title: '确认撤回申请', message: `确认撤回计划申请 ${item.planNo}？审批任务将终止。` })
    operatingId.value = item.id
    operatingAction.value = 'withdraw'
    withdrawError.value = ''
    await withdrawPlanApproval(id, reason)
    withdrawTarget.value = null
    showSuccessToast('计划申请已撤回')
    await reload()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') withdrawError.value = errorMessage(error, '撤回计划申请失败，请重试')
  } finally {
    operatingId.value = null
    operatingAction.value = null
  }
}

const loadTrace = async () => {
  const plan = selectedPlan.value
  const generation = detailGeneration
  selectedTrace.value = undefined
  traceError.value = ''
  if (!plan) return
  traceLoading.value = true
  try {
    const trace = await getPlanApprovalTrace(plan.id)
    if (generation === detailGeneration) selectedTrace.value = trace
  } catch (error) {
    if (generation === detailGeneration) traceError.value = errorMessage(error, '审批轨迹加载失败，请重试')
  } finally {
    if (generation === detailGeneration) traceLoading.value = false
  }
}
const showDetail = async (item: PlanApproval) => {
  const id = normalizeLongId(item.id)
  if (!id || detailLoading.value) return
  const generation = ++detailGeneration
  detailId.value = id
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  selectedPlan.value = null
  selectedTrace.value = undefined
  try {
    const detail = await getPlanApproval(id)
    if (generation !== detailGeneration) return
    selectedPlan.value = detail
    void loadTrace()
  } catch (error) {
    if (generation === detailGeneration) detailError.value = errorMessage(error, '计划申请详情加载失败，请重试')
  } finally {
    if (generation === detailGeneration) detailLoading.value = false
  }
}
const retryDetail = () => {
  const item = list.value.find((record) => String(record.id) === detailId.value)
  if (item) void showDetail(item)
}
const closeDetail = () => {
  detailGeneration += 1
  detailVisible.value = false
  detailLoading.value = false
  traceLoading.value = false
  detailError.value = ''
  traceError.value = ''
  selectedPlan.value = null
  selectedTrace.value = undefined
}
const emit = defineEmits<{ 'view-change': [visible: boolean] }>()
const subpageVisible = computed(() => detailVisible.value || Boolean(withdrawTarget.value))
let subpageScroll = 0
watch(subpageVisible, (visible, previous) => {
  if (visible && !previous) subpageScroll = window.scrollY
  emit('view-change', visible)
  void nextTick(() => window.scrollTo({ top: visible ? 0 : subpageScroll }))
})
</script>

<style scoped>
.plan-records { color: var(--ui-text); }
.filter-panel, .application-card, .detail-card, .load-error, .empty-state, .permission-empty, .lifecycle-panel {
  border: 1px solid #e8ecf3; border-radius: 16px; background: #fff; box-shadow: 0 7px 22px rgb(35 52 86 / 6%);
}
.filter-panel, .application-card, .detail-card, .lifecycle-panel { padding: 14px; }
.section-heading, .results-heading, .card-header, .detail-heading, .lifecycle-panel > header {
  display: flex; align-items: flex-start; justify-content: space-between; gap: 12px;
}
.section-heading { margin-bottom: 12px; padding-bottom: 11px; border-bottom: 1px solid #eef1f5; }
.section-heading span, .results-heading span, .card-header span, .detail-heading span, .lifecycle-panel header span {
  color: #2878e8; font-size: 10px; font-weight: 800; letter-spacing: .1em;
}
.section-heading h2, .results-heading h2, .card-header h2, .detail-heading h2, .lifecycle-panel h2 {
  margin: 3px 0 0; color: #17233b; font-size: 16px; line-height: 1.35; overflow-wrap: anywhere;
}
.filter-grid { display: grid; gap: 10px; }
.filter-field { display: grid; min-width: 0; gap: 6px; color: #566176; font-size: 12px; font-weight: 700; }
.filter-field input, .filter-field select {
  box-sizing: border-box; width: 100%; min-height: 48px; padding: 0 12px; border: 1px solid #dfe4ed;
  border-radius: 12px; color: #202c43; background: #fafbfd; font: inherit; font-weight: 500; outline: none;
}
.project-filter :deep(.van-cell) { min-height: 48px; padding: 0 12px; border: 1px solid #dfe4ed; border-radius: 12px; background: #fafbfd; }
.project-filter :deep(.van-cell::after) { display: none; }
.filter-actions, .lifecycle-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-top: 12px; }
.filter-actions button, .load-error button { min-height: 44px; border-radius: 12px; font-size: 13px; font-weight: 800; }
.filter-actions button { border: 0; }
.primary-action { color: #fff; background: linear-gradient(135deg, #3c8df2, #236fda); }
.secondary-action { border: 1px solid #dbe6f4 !important; color: #286fc9; background: #f6f9fd; box-shadow: none; }
.warning-action { border: 1px solid #ead7aa; color: #9b7024; background: #fff9ea; }
.danger-action { border: 1px solid #f0d2ce; color: #bd4c43; background: #fff6f5; }
.inline-error { margin: 10px 0 0; color: #b94d45; font-size: 12px; line-height: 1.6; }
.results-heading { margin: 17px 2px 10px; }
.application-card { position: relative; margin-bottom: 10px; overflow: hidden; }
.application-card::before { position: absolute; inset: 0 auto 0 0; width: 3px; background: linear-gradient(180deg, #3b8bf1, #caa45d); content: ''; }
.card-header > div { min-width: 0; }
.status-chip { flex: 0 0 auto; min-width: 54px; padding: 5px 8px; border-radius: 999px; color: #3e4b61; font-size: 11px; text-align: center; }
.application-facts, .detail-facts { display: grid; grid-template-columns: 1fr 1fr; margin: 12px 0 0; overflow: hidden; border: 1px solid #edf0f5; border-radius: 12px; background: #fafbfd; }
.application-facts div, .detail-facts div { min-width: 0; padding: 9px 10px; border-bottom: 1px solid #edf0f5; }
.application-facts div:nth-child(odd), .detail-facts div:nth-child(odd) { border-right: 1px solid #edf0f5; }
.application-facts div:nth-last-child(-n + 2), .detail-facts div:nth-last-child(-n + 2) { border-bottom: 0; }
.application-facts dt, .detail-facts dt { margin-bottom: 3px; color: #9099aa; font-size: 10px; }
.application-facts dd, .detail-facts dd { margin: 0; overflow-wrap: anywhere; color: #364258; font-size: 12px; font-weight: 700; line-height: 1.55; }
.summary, .description { margin: 12px 0 0; padding: 11px 12px; border-radius: 11px; color: #5d687b; background: #f7f9fc; font-size: 12px; line-height: 1.65; white-space: pre-wrap; }
.description strong, .description p { display: block; margin: 0; }
.description p { margin-top: 5px; }
.card-actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.card-actions :deep(.van-button) { flex: 1 1 72px; min-width: 72px; min-height: 44px; margin: 0; border-radius: 12px; font-weight: 800; }
.load-error { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin: 10px 0 0; padding: 12px; color: #b94d45; font-size: 12px; }
.empty-state, .permission-empty { margin: 12px 0; padding: 26px 16px; color: #818a9d; font-size: 13px; text-align: center; }
.lifecycle-panel { margin: 12px 0; }
.lifecycle-panel header button { border: 0; color: #6f7b90; background: transparent; font-size: 18px; }
.lifecycle-panel > p, .lifecycle-panel > label { display: block; color: #687489; font-size: 12px; line-height: 1.6; }
.lifecycle-panel textarea { box-sizing: border-box; width: 100%; padding: 10px 12px; border: 1px solid #dfe4ed; border-radius: 12px; font: inherit; resize: vertical; }
.detail-body { padding: 16px 0 calc(18px + env(safe-area-inset-bottom)); }
.detail-card { border-top: 3px solid var(--ui-gold-600); }
.detail-heading { align-items: center; margin-bottom: 12px; padding-bottom: 10px; border-bottom: 1px solid #eef1f5; }
.detail-card :deep(.file-upload-field), .detail-card :deep(.custom-fields-editor), .trace-state { margin-top: 12px; }
.trace-state { color: #737e92; font-size: 12px; }
</style>
