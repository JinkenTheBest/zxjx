<template>
  <main v-if="!withdrawTarget" class="application-business" :class="{ 'mobile-business-form-page': detailVisible }">
    <div v-show="!detailVisible">
    <van-nav-bar
      fixed
      :title="definition.title"
      left-arrow
      @click-left="goBack(router)"
    />
    <header class="business-heading">
      <div>
        <span class="business-eyebrow">申请办理</span>
        <h1>{{ definition.title }}</h1>
        <p>申请记录、版本与审批进展</p>
      </div>
      <van-button
        v-if="can('create')"
        type="primary"
        size="small"
        @click="openForm()"
        >新建</van-button
      >
    </header>
    <section class="business-card">
      <h2 class="business-filter-heading">筛选申请</h2>
      <ProjectSelectField v-model="projectId" label="项目" @change="load(1)" />
      <van-field
        v-model="keyword"
        label="单据号"
        placeholder="输入单据号查询"
      />
      <label class="business-select"
        >状态<select v-model="status" @change="load(1)">
          <option value="">全部状态</option>
          <option v-for="(label, key) in statusOptions" :key="key" :value="key">
            {{ label }}
          </option>
        </select></label
      >
      <div class="business-actions">
        <van-button
          type="primary"
          size="small"
          :loading="loading"
          @click="load(1)"
          >查询</van-button
        ><van-button size="small" @click="reset">重置</van-button>
      </div>
    </section>
    <p v-if="error" class="business-error" role="alert">
      {{ error }} <van-button size="mini" @click="load(page)">重试</van-button>
    </p>
    <van-loading v-if="loading" vertical>读取申请</van-loading>
    <template v-else>
      <article v-for="item in rows" :key="item.id" class="business-card">
        <header>
          <strong>{{ numberOf(item) }}</strong
          ><span class="business-status">{{ statusText(item) }}</span>
        </header>
        <p>{{ item.projectName || '项目名称未返回' }}</p>
        <p class="business-muted">
          {{ item.applicantUserName || '—' }} ·
          {{ item.applicantDeptName || '—' }} ·
          {{ formatDisplayDateTime(item.createTime) }}
        </p>
        <p v-if="kind !== 'material'">金额：{{ formatDisplayNumber(item.amount ?? '—') }} 元</p>
        <p v-if="kind !== 'plan'">
          V{{ item.versionNo || 1
          }}{{ item.latestFlag === false ? ' · 历史版本' : '' }}
        </p>
        <div class="business-actions">
          <van-button size="small" @click="openDetail(item.id)"
            >详情{{ kind === 'plan' ? '' : ' / 版本' }}</van-button
          >
          <van-button
            v-if="allowed(item, 'EDIT')"
            size="small"
            @click="openForm(item.id)"
            >编辑</van-button
          >
          <van-button
            v-if="allowed(item, 'SUBMIT')"
            size="small"
            type="primary"
            :disabled="busy"
            @click="act(item, 'SUBMIT')"
            >提交</van-button
          >
          <van-button
            v-if="allowed(item, 'WITHDRAW')"
            size="small"
            :disabled="busy"
            @click="openWithdraw(item)"
            >撤回</van-button
          >
          <van-button
            v-if="kind !== 'plan' && allowed(item, 'CHANGE')"
            size="small"
            @click="openForm(item.id, true)"
            >变更</van-button
          >
          <van-button
            v-if="allowed(item, 'DELETE')"
            size="small"
            type="danger"
            plain
            :disabled="busy"
            @click="act(item, 'DELETE')"
            >删除</van-button
          >
        </div>
      </article>
      <van-empty v-if="!rows.length && !error" description="暂无申请" />
      <div class="business-pagination">
        <van-button size="small" :disabled="page <= 1" @click="load(page - 1)"
          >上一页</van-button
        ><span>{{ page }} / {{ Math.max(1, Math.ceil(total / 10)) }}</span
        ><van-button
          size="small"
          :disabled="page * 10 >= total"
          @click="load(page + 1)"
          >下一页</van-button
        >
      </div>
    </template>
    </div>
    <section v-if="detailVisible" class="application-detail-page">
      <van-nav-bar fixed :title="`${definition.title}详情`" left-arrow @click-left="closeDetail" />
      <div class="application-business application-detail-body">
        <van-loading v-if="detailLoading" />
        <p v-if="detailError" class="business-error">{{ detailError }}</p>
        <template v-if="detail">
          <article class="application-document-hero">
            <div class="application-document-top">
              <div><span>申请单据</span><h3>{{ numberOf(detail) }}</h3></div>
              <div class="application-document-status"><span>当前状态</span><van-tag plain>{{ statusText(detail) }}</van-tag></div>
            </div>
            <p>{{ definition.title }} · {{ detail.projectName || '项目名称未返回' }}</p>
            <div class="application-document-divider" aria-hidden="true"></div>
            <p class="application-document-note">查看申请摘要、业务信息与审批记录。</p>
          </article>
          <section class="application-section-card">
            <header class="application-section-title"><div><span>APPLICATION</span><h3>申请摘要</h3></div><span v-if="kind !== 'plan'">V{{ detail.versionNo || 1 }}</span></header>
            <div class="application-summary-grid">
              <article><span>申请类型</span><strong>{{ definition.title }}</strong></article>
              <article v-if="kind !== 'material'"><span>申请金额</span><strong>{{ detail.amount == null || detail.amount === '' ? '—' : `${formatDisplayNumber(detail.amount)} 元` }}</strong></article>
              <article v-else><span>领料明细</span><strong>{{ detail.items?.length ?? 0 }} 项</strong></article>
              <article><span>申请人</span><strong>{{ detail.applicantUserName || '—' }}</strong></article>
              <article><span>风险等级</span><strong>{{ detailRiskText }}</strong></article>
            </div>
            <dl class="business-detail application-summary-rows">
              <div><dt>申请部门</dt><dd>{{ detail.applicantDeptName || '—' }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDisplayDateTime(detail.createTime, '—') }}</dd></div>
            </dl>
          </section>
          <section class="application-section-card">
            <header class="application-section-title"><div><span>BUSINESS</span><h3>{{ kind === 'plan' ? '计划信息' : kind === 'cost' ? '费用信息' : '领料信息' }}</h3></div></header>
            <dl class="business-detail">
            <div v-for="field in detailFields" :key="field.key">
              <dt>{{ field.label }}</dt>
              <dd>{{ detailValue(field.key) }}</dd>
            </div>
          </dl>
          <div
            v-for="(item, index) in detail.items || []"
            :key="index"
            class="business-card"
          >
            <strong>{{ item.materialName || '物料名称未返回' }}</strong>
            <p>
              数量 {{ formatDisplayNumber(item.qty) }} · 单价 {{ formatDisplayNumber(item.unitPrice ?? '—') }} · 金额
              {{ formatDisplayNumber(item.amount ?? '—') }}
            </p>
            <p>{{ item.remark || '—' }}</p>
          </div>
          <PlanPurchaseItems v-if="detail.purchaseItems?.length" :model-value="detail.purchaseItems" :project-id="String(detail.projectId || '')" :project-name="detail.projectName" readonly />
          <FileUploadField
            v-if="detail.attachmentUrls?.length"
            :model-value="detail.attachmentUrls"
            readonly
            label="附件"
          />
          <CustomFieldsEditor v-if="detail.customData && Object.keys(detail.customData).length" :model-value="detail.customData" readonly />
          </section>
          <section v-if="trace" class="application-section-card"><ApprovalTracePanel :trace="trace" /></section>
          <section v-if="versions.length" class="business-card">
            <h2>版本记录</h2>
            <van-cell
              v-for="version in versions"
              :key="version.id"
              :title="`V${version.versionNo || 1} · ${statusText(version)}`"
              :value="numberOf(version)"
              is-link
              @click="openDetail(version.id)"
            />
          </section>
        </template>
      </div>
    </section>
  </main>
  <main v-else class="application-business application-business-form mobile-business-form-page">
    <van-nav-bar fixed title="撤回申请" left-arrow @click-left="closeWithdraw" />
    <header class="business-heading"><div><span class="business-eyebrow">申请办理</span><h1>撤回申请</h1><p>核对申请信息并说明撤回原因。</p></div></header>
    <section class="business-card">
      <h2>申请信息</h2>
      <p>{{ numberOf(withdrawTarget) }}</p>
      <p class="business-muted">{{ withdrawTarget.projectName || '项目名称未返回' }}</p>
    </section>
    <van-form @submit="withdraw">
      <section class="business-card">
        <h2>撤回原因</h2>
        <van-field
          v-model="reason"
          label="原因"
          type="textarea"
          rows="4"
          placeholder="请说明撤回当前申请的原因"
          maxlength="500"
          show-word-limit
          required
          :rules="[{ validator: (value: string) => Boolean(value.trim()), message: '请填写撤回原因' }]"
        />
      </section>
      <p v-if="error" class="business-error" role="alert">{{ error }}</p>
      <footer class="business-fixed-actions">
        <van-button native-type="button" :disabled="busy" @click="closeWithdraw">取消</van-button>
        <van-button block native-type="submit" type="primary" :loading="busy" :disabled="busy">确认撤回</van-button>
      </footer>
    </van-form>
  </main>
</template>
<script setup lang="ts">
import PlanPurchaseItems from '@/components/PlanPurchaseItems.vue'
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import ApprovalTracePanel from '@/components/ApprovalTracePanel.vue'
import { hasStoredPermission } from '@/utils/permissions'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import {
  applicationDefinitions,
  getBusinessApplications,
  getBusinessApplication,
  getBusinessApplicationTrace,
  getBusinessApplicationVersions,
  submitBusinessApplication,
  deleteBusinessApplication,
  withdrawBusinessApplication,
  type ApplicationKind,
  type BusinessApplication,
} from '@/api/mobileApplicationBusiness'
import type { ApprovalTrace } from '@/api/approvalTrace'
import type { ProjectApplicationAction } from '@/api/mobileApply'
import { getMyPlanApprovalPage } from '@/api/mobilePlanApproval'
import './applicationBusiness.css'
const props = defineProps<{ kind: ApplicationKind }>()
const router = useRouter()
const definition = computed(() => applicationDefinitions[props.kind])
const can = (action: string) =>
  hasStoredPermission(`project:${definition.value.endpoint}:${action}`)
const allowed = (item: BusinessApplication, action: ProjectApplicationAction) =>
  item.availableActions?.includes(action) &&
  can(action === 'DELETE' ? 'delete' : 'update')
const statuses: Record<string, string> = {
  draft: '草稿',
  processing: '审批中',
  approved: '已通过',
  confirmed: '已通过',
  rejected: '已驳回',
  withdrawn: '已撤回',
  canceled: '已取消',
  superseded: '已替代',
}
// 展示兼容历史状态；筛选只保留各业务实际写入的状态。
const statusOptions = computed<Record<string, string>>(() => ({
  draft: statuses.draft,
  processing: statuses.processing,
  [props.kind === 'plan' ? 'approved' : 'confirmed']: '已通过',
  rejected: statuses.rejected,
  withdrawn: statuses.withdrawn,
  ...(props.kind === 'plan' ? {} : { superseded: statuses.superseded }),
}))
const statusText = (item: BusinessApplication) =>
  statuses[item.approvalStatus || item.status || ''] ||
  item.approvalStatus ||
  item.status ||
  '—'
const numberOf = (item: BusinessApplication) =>
  item[definition.value.numberKey] || '单号未返回'
const rows = ref<BusinessApplication[]>([]),
  page = ref(1),
  total = ref(0),
  loading = ref(false),
  busy = ref(false),
  error = ref('')
const projectId = ref(''),
  keyword = ref(''),
  status = ref('')
let generation = 0
async function load(target = 1) {
  const current = ++generation
  loading.value = true
  error.value = ''
  try {
    const params = {
      pageNo: target,
      pageSize: 10,
      projectId: projectId.value || undefined,
      [definition.value.numberKey]: keyword.value || undefined,
      [props.kind === 'plan' ? 'status' : 'approvalStatus']:
        status.value || undefined,
    }
    const result = props.kind === 'plan'
      ? await getMyPlanApprovalPage(params)
      : await getBusinessApplications(props.kind, params)
    if (current !== generation) return
    rows.value = result.list || []
    total.value = result.total
    page.value = target
  } catch (cause) {
    if (current === generation) {
      rows.value = []
      error.value = cause instanceof Error ? cause.message : '申请加载失败'
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
function reset() {
  projectId.value = ''
  keyword.value = ''
  status.value = ''
  void load(1)
}
function openForm(id?: string, change = false) {
  void router.push({
    path: `${definition.value.path}/form`,
    query: id ? { id: String(id), mode: change ? 'change' : 'update' } : {},
  })
}
async function act(item: BusinessApplication, action: 'SUBMIT' | 'DELETE') {
  if (busy.value || !allowed(item, action)) return
  try {
    await showConfirmDialog({
      title: action === 'DELETE' ? '删除草稿' : '提交审批',
      message: `确认${action === 'DELETE' ? '删除' : '提交'} ${numberOf(item)}？`,
    })
  } catch {
    return
  }
  busy.value = true
  error.value = ''
  try {
    const success = await (action === 'DELETE'
      ? deleteBusinessApplication(props.kind, item.id)
      : submitBusinessApplication(props.kind, item.id))
    if (success !== true) throw new Error('操作未成功')
    showSuccessToast('操作成功')
    await load(page.value)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '操作失败'
  } finally {
    busy.value = false
  }
}
const withdrawTarget = ref<BusinessApplication>(),
  reason = ref('')
function openWithdraw(item: BusinessApplication) {
  withdrawTarget.value = item
  reason.value = ''
  error.value = ''
  window.scrollTo({ top: 0 })
}
function closeWithdraw() {
  if (busy.value) return
  withdrawTarget.value = undefined
  error.value = ''
}
async function withdraw() {
  const item = withdrawTarget.value
  if (!item || busy.value || !allowed(item, 'WITHDRAW')) return
  if (!reason.value.trim()) {
    error.value = '请填写撤回原因'
    return
  }
  busy.value = true
  try {
    if (
      (await withdrawBusinessApplication(
        props.kind,
        item.id,
        reason.value.trim(),
      )) !== true
    )
      throw new Error('撤回未成功')
    withdrawTarget.value = undefined
    showSuccessToast('已撤回')
    await load(page.value)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '撤回失败'
  } finally {
    busy.value = false
  }
}
const detailVisible = ref(false),
  detailLoading = ref(false),
  detailError = ref(''),
  detail = ref<BusinessApplication>(),
  versions = ref<BusinessApplication[]>([])
const trace = ref<ApprovalTrace>()
type DetailField = { key: keyof BusinessApplication; label: string }
const fieldsByKind: Record<ApplicationKind, DetailField[]> = {
  cost: [
    { key: 'planApprovalNo', label: '计划来源' },
    { key: 'costType', label: '费用类型' },
    { key: 'amount', label: '申请金额' },
    { key: 'occurDate', label: '发生日期' },
    { key: 'description', label: '费用说明' },
  ],
  material: [
    { key: 'planApprovalNo', label: '计划来源' },
    { key: 'reason', label: '领料原因' },
  ],
  plan: [
    { key: 'planType', label: '计划类型' },
    { key: 'supplier', label: '供应商' },
    { key: 'amount', label: '申请金额' },
    { key: 'budget', label: '预算金额' },
    { key: 'content', label: '计划内容' },
  ],
}
const detailFields = computed<DetailField[]>(() => [
  ...fieldsByKind[props.kind].filter(field => field.key !== 'amount'),
  { key: 'remark', label: '备注' },
])
const detailRiskText = computed(() => {
  const risk = detail.value?.aiRiskLevel
  const labels: Record<string, string> = { high: '高风险', medium: '中风险', low: '低风险', normal: '正常' }
  return risk ? labels[risk] || '风险等级未知' : '未评估'
})
function detailValue(key: keyof BusinessApplication) {
  const value = detail.value?.[key]
  if (key === 'occurDate') return formatDisplayDate(value, '—')
  if (key === 'createTime') return formatDisplayDateTime(value, '—')
  return value == null || (typeof value === 'string' && !value.trim()) ? '—' : value
}
let detailScroll = 0
function closeDetail() {
  detailVisible.value = false
  void nextTick(() => window.scrollTo({ top: detailScroll }))
}
async function openDetail(id: string) {
  if (!detailVisible.value) detailScroll = window.scrollY
  void nextTick(() => window.scrollTo({ top: 0 }))
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = undefined
  versions.value = []
  trace.value = undefined
  try {
    detail.value = await getBusinessApplication(props.kind, id)
    trace.value = await getBusinessApplicationTrace(props.kind, id)
    if (props.kind !== 'plan')
      versions.value = await getBusinessApplicationVersions(props.kind, id)
  } catch (cause) {
    detailError.value = cause instanceof Error ? cause.message : '详情加载失败'
  } finally {
    detailLoading.value = false
  }
}
watch(
  () => props.kind,
  () => {
    rows.value = []
    reset()
  },
  { immediate: true },
)
</script>
