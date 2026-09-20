<template>
  <main class="page page-with-nav outbound-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="成品出库" class="outbound-nav" @click-left="goBack(router)" />

    <section class="outbound-workspace" data-testid="outbound-workspace-hero">
      <div class="workspace-title">
        <span class="workspace-icon" aria-hidden="true"><van-icon name="logistics" /></span>
        <div>
          <span class="section-kicker">库存业务</span>
          <h1>出库确认</h1>
          <p>核对明细后确认，库存扣减与不可变流水同步留痕。</p>
        </div>
      </div>
      <ol class="workflow-steps" aria-label="出库业务流程">
        <li class="is-active"><span>1</span><strong>创建草稿</strong></li>
        <li><span>2</span><strong>确认出库</strong></li>
        <li><span>3</span><strong>送达签收</strong></li>
      </ol>
      <van-button
        v-if="canCreateOutbound"
        data-testid="outbound-create"
        block
        class="primary-action workspace-action"
        @click="openDraftForm()"
      >
        新增出库草稿
      </van-button>
    </section>

    <section class="outbound-filters" aria-label="出库筛选">
      <div class="workspace-section-heading" data-testid="outbound-filter-summary">
        <div>
          <span class="section-kicker">筛选条件</span>
          <h2>出库筛选</h2>
        </div>
      </div>
      <van-field v-model="filterOutboundNo" class="filter-field" label="出库单号筛选" placeholder="输入出库单号" />
      <ProjectSelectField
        v-model="filterProjectId"
        class="filter-field"
        label="项目筛选"
        placeholder="请选择或检索项目"
        :error-message="projectIdFilterError"
        @update:model-value="projectIdFilterError = ''"
      />
      <p v-if="projectIdFilterError" data-testid="outbound-project-filter-error" class="action-error" role="alert">
        {{ projectIdFilterError }}
      </p>
      <van-field v-model="filterCustomerName" class="filter-field" label="客户名称筛选" placeholder="输入客户名称" />
      <label class="outbound-status-filter">
        <span>状态筛选</span>
        <select v-model="filterStatus" aria-label="状态筛选">
          <option value="">全部状态</option>
          <option v-for="option in statusOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </label>
      <div class="filter-actions">
        <van-button data-testid="outbound-search" class="primary-action touch-target-48" @click="searchOutbound">搜索</van-button>
        <van-button data-testid="outbound-reset" class="ghost-button" @click="resetFilters">重置</van-button>
      </div>
    </section>

    <van-loading v-if="loading" class="page-loading" color="#8a672b" vertical>读取出库单</van-loading>

    <section v-else-if="loadError" class="failure-card" role="alert">
      <strong>{{ loadError }}</strong>
      <p>网络或权限恢复后可重新加载，失败不会按空数据处理。</p>
      <van-button data-testid="outbound-retry" class="ghost-button" @click="loadList">重新加载</van-button>
    </section>

    <template v-else>
      <div class="results-heading" data-testid="outbound-list-summary">
        <div>
          <span class="section-kicker">出库记录</span>
          <h2>出库单</h2>
        </div>
      </div>
      <section v-if="outbounds.length" class="outbound-list" aria-label="出库单列表">
        <article v-for="item in outbounds" :key="item.id" class="outbound-card">
          <div class="card-heading">
            <div>
              <p class="card-title">{{ item.outboundNo }}</p>
              <p class="card-meta">{{ item.customerName || item.projectName || '项目名称不可用' }}</p>
            </div>
            <van-tag :type="statusTone(item.status)">{{ statusLabel(item.status) }}</van-tag>
          </div>
          <dl class="fact-grid">
            <div><dt>出库日期</dt><dd>{{ displayDate(item.outboundDate) }}</dd></div>
            <div><dt>车辆</dt><dd>{{ item.vehicleNo || '-' }}</dd></div>
          </dl>
          <div class="card-actions">
            <van-button
              class="ghost-button"
              :aria-label="`查看${item.outboundNo}详情`"
              @click="loadDetail(normalizedId(item.id))"
            >查看详情</van-button>
            <van-button
              v-if="item.status === 'draft' && canUpdateOutbound"
              :data-testid="`outbound-edit-${item.id}`"
              class="ghost-button"
              @click="openDraftForm(normalizedId(item.id))"
            >编辑</van-button>
            <van-button
              v-if="item.status === 'draft' && canConfirmOutbound"
              :data-testid="`outbound-confirm-${item.id}`"
              :aria-label="`确认${item.outboundNo}出库`"
              class="primary-action"
              @click="confirmOutbound(item)"
            >确认出库</van-button>
            <van-button
              v-if="item.status === 'confirmed' && canUpdateOutbound"
              :data-testid="`outbound-reverse-${item.id}`"
              :aria-label="`冲销${item.outboundNo}`"
              class="ghost-button"
              @click="openReverse(item)"
            >冲销</van-button>
            <van-button
              v-if="isSignable(item.status) && canOpenSignoff"
              class="primary-action"
              @click="openSignoff(normalizedId(item.id))"
            >
              去签收
            </van-button>
          </div>
        </article>
      </section>

      <van-empty v-else description="暂无出库单" />

      <nav class="pagination" aria-label="出库单分页">
        <van-button class="ghost-button" :disabled="pageNo <= 1 || loading" @click="changePage(pageNo - 1)">
          上一页
        </van-button>
        <span>第 {{ pageNo }} 页 · 共 {{ total }} 条</span>
        <van-button class="ghost-button" :disabled="pageNo * pageSize >= total || loading" @click="changePage(pageNo + 1)">
          下一页
        </van-button>
      </nav>
    </template>

    <p v-if="actionError" class="action-error outbound-action-alert" role="alert">
      {{ actionError }}
      <button
        v-if="actionRetry && !confirmingId"
        type="button"
        class="ghost-button"
        data-testid="outbound-confirm-retry"
        data-size="44"
        aria-label="重试确认出库"
        @click="retryAction"
      >重试确认出库</button>
    </p>

    <section v-if="detailLoading" class="detail-loading" aria-live="polite">读取出库详情</section>

    <section v-else-if="detailError" class="failure-card detail-panel" role="alert">
      <strong>{{ detailError }}</strong>
      <van-button
        v-if="selectedOutboundId"
        class="ghost-button"
        @click="loadDetail(selectedOutboundId)"
      >
        重试详情
      </van-button>
    </section>

    <section v-else-if="detail" class="detail-panel" aria-label="出库详情">
      <div class="card-heading">
        <div>
          <p class="eyebrow">出库详情</p>
          <h2 class="card-title">{{ detail.outboundNo }}</h2>
        </div>
        <van-tag :type="statusTone(detail.status)">{{ statusLabel(detail.status) }}</van-tag>
      </div>
      <p class="card-meta">{{ detail.customerName || detail.projectName || '项目名称不可用' }} · {{ displayDate(detail.outboundDate) }}</p>
      <dl class="fact-grid">
        <div><dt>项目名称</dt><dd>{{ detail.projectName || '名称不可用' }}</dd></div>
        <div><dt>仓库</dt><dd>{{ detail.warehouseName || detail.warehouseCode || '-' }}</dd></div>
        <div><dt>车辆</dt><dd>{{ detail.vehicleNo || '-' }}</dd></div>
        <div><dt>备注</dt><dd>{{ detail.remark || '-' }}</dd></div>
        <div><dt>创建时间</dt><dd>{{ displayDateTime(detail.createTime) }}</dd></div>
      </dl>
      <section aria-label="出库确认记录">
        <h3>出库确认记录</h3>
        <dl v-if="hasConfirmationRecord(detail)" class="fact-grid">
          <div><dt>节点</dt><dd>确认出库</dd></div>
          <div><dt>单据状态</dt><dd>{{ statusLabel(detail.status) }}</dd></div>
          <div><dt>确认人</dt><dd>{{ detail.confirmUserName || (detail.confirmUserId ? '名称不可用' : '未记录') }}</dd></div>
          <div><dt>确认时间</dt><dd>{{ displayDateTime(detail.confirmTime) }}</dd></div>
          <div><dt>确认意见</dt><dd>未提供确认意见</dd></div>
        </dl>
        <p v-else class="card-meta">{{ detail.status === 'draft' ? '尚未确认出库' : '确认记录不可用' }}</p>
      </section>
      <CustomFieldsEditor :model-value="detail.customData || {}" class="custom-data-editor" readonly />

      <div v-if="detail.items?.length" class="item-list">
        <article v-for="item in detail.items" :key="item.id || item.materialId" class="item-row">
          <div>
            <strong>{{ item.productName || item.materialName || '名称不可用' }}</strong>
            <span>{{ item.specModel || '-' }}</span>
          </div>
          <div class="item-values">
            <b>{{ formatDecimal(item.qty) }} {{ item.unit || '' }}</b>
            <span v-if="item.unitPrice">单价 {{ formatDecimal(item.unitPrice) }}</span>
            <span v-if="item.amount">金额 {{ formatDecimal(item.amount) }}</span>
          </div>
        </article>
      </div>
      <p v-else class="card-meta">该出库单暂无明细。</p>

      <p v-if="detail.status === 'draft' && canConfirmOutbound" class="consequence-note">
        确认后库存扣减立即生效，库存流水不可变；如需更正，请使用冲销功能。
      </p>
      <van-button
        v-if="detail.status === 'draft' && canConfirmOutbound"
        block
        class="primary-action action-button"
        :aria-label="`确认${detail.outboundNo}出库`"
        :loading="confirmingId === detail.id"
        :disabled="confirmingId !== undefined"
        @click="confirmOutbound(detail)"
      >
        确认出库
      </van-button>
      <van-button
        v-else-if="isSignable(detail.status) && canOpenSignoff"
        block
        class="primary-action action-button"
        @click="openSignoff(normalizedId(detail.id))"
      >
        去签收
      </van-button>
    </section>

    <section v-if="draftFormVisible" class="draft-form-panel" aria-label="出库草稿表单">
      <div class="card-heading">
        <div>
          <p class="eyebrow">出库草稿</p>
          <h2 class="card-title">{{ draftForm.id ? '编辑出库草稿' : '新增出库草稿' }}</h2>
        </div>
      </div>
      <p v-if="draftFormError" class="action-error" role="alert">{{ draftFormError }}</p>
      <van-loading v-if="draftLoading" class="draft-loading" color="#2878e8" vertical>读取出库草稿</van-loading>
      <div v-else-if="draftLoadFailed" class="draft-load-actions">
        <van-button
          v-if="draftEditTargetId"
          data-testid="outbound-draft-load-retry"
          class="primary-action"
          @click="retryDraftLoad"
        >重新加载草稿</van-button>
        <van-button class="ghost-button" @click="closeDraftForm">返回列表</van-button>
      </div>
      <van-form v-else data-testid="outbound-draft-form" @submit="submitDraft">
        <van-field v-model="draftForm.outboundNo" label="出库单号" required />
        <ProjectSelectField v-model="draftForm.projectId" label="项目" required />
        <van-field v-model="draftForm.customerName" label="客户名称" />
        <van-field v-model="draftForm.outboundDate" label="出库日期" type="date" required />
        <van-field v-model="draftForm.vehicleNo" label="车辆号" />
        <van-field v-model="draftForm.remark" label="备注" type="textarea" />

        <CustomFieldsEditor
          ref="customFieldsEditor"
          v-model="draftForm.customData"
          class="custom-data-editor"
        />

        <div class="draft-items-heading">
          <strong>出库明细</strong>
          <van-button native-type="button" class="ghost-button" @click="appendDraftItem">新增明细</van-button>
        </div>
        <article v-for="(item, index) in draftForm.items" :key="index" class="draft-item">
          <van-field v-model="item.materialId" :label="`物料 ID ${index + 1}`" inputmode="numeric" required />
          <van-field v-model="item.productName" :label="`产品名称 ${index + 1}`" required />
          <van-field v-model="item.specModel" :label="`规格 ${index + 1}`" />
          <van-field v-model="item.unit" :label="`单位 ${index + 1}`" />
          <van-field v-model="item.qty" :label="`数量 ${index + 1}`" inputmode="decimal" required />
          <van-field v-model="item.unitPrice" :label="`单价 ${index + 1}`" inputmode="decimal" />
          <van-field v-model="item.remark" :label="`明细备注 ${index + 1}`" type="textarea" />
          <van-button
            v-if="draftForm.items.length > 1"
            native-type="button"
            class="ghost-button"
            @click="removeDraftItem(index)"
          >移除明细</van-button>
        </article>

        <div class="draft-form-actions">
          <van-button native-type="button" class="ghost-button" @click="closeDraftForm">取消</van-button>
          <van-button
            data-testid="outbound-draft-submit"
            native-type="submit"
            class="primary-action"
            :loading="draftSubmitting"
            :disabled="draftSubmitting"
          >保存草稿</van-button>
        </div>
      </van-form>
    </section>

    <section v-if="reverseTarget" class="reverse-panel" aria-label="冲销出库">
      <h2 class="card-title">冲销 {{ reverseTarget.outboundNo }}</h2>
      <van-field v-model="reverseReason" label="冲销原因" aria-label="冲销原因" type="textarea" required />
      <p v-if="reverseError" class="action-error" role="alert">{{ reverseError }}</p>
      <div class="draft-form-actions">
        <van-button native-type="button" class="ghost-button" @click="closeReverse">取消</van-button>
        <van-button
          data-testid="outbound-reverse-submit"
          :aria-label="`确认冲销${reverseTarget.outboundNo}`"
          class="secondary-action"
          :loading="reversing"
          :disabled="reversing"
          @click="submitReverse"
        >确认冲销</van-button>
        <button
          v-if="reverseRetry && !reversing"
          type="button"
          class="ghost-button"
          data-testid="outbound-reverse-retry"
          data-size="44"
          :aria-label="`重试冲销${reverseTarget.outboundNo}`"
          @click="retryReverse"
        >重试冲销</button>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'

import {
  confirmProductOutbound,
  createProductOutbound,
  getProductOutbound,
  getProductOutboundPage,
  reverseProductOutbound,
  updateProductOutbound,
  type ProductOutbound,
  type ProductOutboundItem,
  type ProductOutboundSaveReq
} from '@/api/mobileOutbound'
import { normalizeLongId, type LongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { hasStoredPermission } from '@/utils/permissions'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

const router = useRouter()
const hasConfirmationRecord = (record: ProductOutbound) => Boolean(
  record.confirmUserId || record.confirmUserName || record.confirmTime
  || ['confirmed', 'delivered', 'signed', 'reversed'].includes(record.status)
)
const canCreateOutbound = hasStoredPermission('project:product-outbound:create')
const canConfirmOutbound = hasStoredPermission('project:product-outbound:update')
const canUpdateOutbound = hasStoredPermission('project:product-outbound:update')
const canOpenSignoff = hasStoredPermission('project:delivery-signoff:query')
  && hasStoredPermission('project:delivery-signoff:create')
const pageSize = 10
const pageNo = ref(1)
const total = ref(0)
const outbounds = ref<NormalizedProductOutbound[]>([])
const loading = ref(true)
const loadError = ref('')
const filterOutboundNo = ref('')
const filterProjectId = ref('')
const filterCustomerName = ref('')
const filterStatus = ref('')
const projectIdFilterError = ref('')
const statusOptions = [
  { value: 'draft', label: '草稿' },
  { value: 'confirmed', label: '已确认' },
  { value: 'delivered', label: '已送达' },
  { value: 'signed', label: '已签收' },
  { value: 'reversed', label: '已冲销' }
]
const selectedOutboundId = ref<LongId>()
const detail = ref<NormalizedProductOutbound>()
const detailLoading = ref(false)
const detailError = ref('')
const actionError = ref('')
const confirmingId = ref<LongId>()
const draftFormVisible = ref(false)
const draftSubmitting = ref(false)
const draftFormError = ref('')
const draftOpenRequestId = ref(0)
const draftLoading = ref(false)
const draftLoadFailed = ref(false)
const draftEditTargetId = ref<LongId>()
const reverseTarget = ref<NormalizedProductOutbound>()
const reverseReason = ref('')
const reverseError = ref('')
const reversing = ref(false)
const actionRetry = ref<(() => Promise<void>)>()
const reverseRetry = ref<(() => Promise<void>)>()
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
let detailRequestId = 0

interface DraftItem {
  id?: LongId
  materialId: string
  productName: string
  specModel: string
  unit: string
  qty: string
  unitPrice: string
  remark: string
}

interface DraftForm {
  id?: LongId
  outboundNo: string
  projectId: string
  customerName: string
  outboundDate: string
  vehicleNo: string
  warehouseCode: string
  warehouseName: string
  remark: string
  customData: Record<string, unknown>
  items: DraftItem[]
}

const createDraftItem = (): DraftItem => ({
  materialId: '',
  productName: '',
  specModel: '',
  unit: '',
  qty: '',
  unitPrice: '',
  remark: ''
})

const createDraftForm = (): DraftForm => ({
  outboundNo: '',
  projectId: '',
  customerName: '',
  outboundDate: '',
  vehicleNo: '',
  warehouseCode: 'default',
  warehouseName: '默认仓库',
  remark: '',
  customData: {},
  items: [createDraftItem()]
})

const draftForm = ref<DraftForm>(createDraftForm())

const normalizedId = (value: LongId) => normalizeLongId(value) ?? String(value)

const normalizeLocalDate = (value: unknown): string => {
  const parts: number[] | undefined = Array.isArray(value) && value.every((part) => typeof part === 'number')
    ? value
    : typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)
    ? value.split('-').map(Number)
    : undefined
  if (!parts || parts.length !== 3 || parts.some((part) => !Number.isInteger(part))) {
    throw new Error('出库日期格式无效')
  }
  const [year, month, day] = parts
  const leapYear = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0)
  const daysInMonth = [31, leapYear ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][month - 1]
  if (!year || month < 1 || month > 12 || !daysInMonth || day < 1 || day > daysInMonth) {
    throw new Error('出库日期格式无效')
  }
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

type NormalizedProductOutbound = Omit<ProductOutbound, 'id' | 'projectId' | 'outboundDate'> & {
  id: string
  projectId: string
  outboundDate: string
}

const normalizeProductOutbound = (value: ProductOutbound): NormalizedProductOutbound => {
  const id = normalizeLongId(value.id)
  const projectId = normalizeLongId(value.projectId)
  if (!id || !projectId) throw new Error('出库单包含无效 ID')
  return {
    ...value,
    id,
    projectId,
    outboundDate: value.outboundDate,
    items: value.items?.map((item) => {
      const materialId = normalizeLongId(item.materialId)
      const normalizedItemId = item.id === undefined ? undefined : normalizeLongId(item.id)
      const normalizedOutboundId = item.outboundId === undefined ? undefined : normalizeLongId(item.outboundId)
      if (!materialId) throw new Error('出库明细包含无效物料 ID')
      if (item.id !== undefined && !normalizedItemId) throw new Error('出库明细包含无效明细 ID')
      if (item.outboundId !== undefined && !normalizedOutboundId) throw new Error('出库明细包含无效出库单 ID')
      return {
        ...item,
        id: normalizedItemId ?? undefined,
        outboundId: normalizedOutboundId ?? undefined,
        materialId,
        qty: String(item.qty ?? ''),
        unitPrice: item.unitPrice === undefined ? undefined : String(item.unitPrice),
        amount: item.amount === undefined ? undefined : String(item.amount)
      }
    })
  }
}

const buildPageQuery = () => {
  const projectId = filterProjectId.value.trim()
  const normalizedProjectId = projectId ? normalizeLongId(projectId) : undefined
  if (projectId && !normalizedProjectId) {
    projectIdFilterError.value = '所选项目无效，请重新选择'
    return undefined
  }
  projectIdFilterError.value = ''
  const query = {
    pageNo: pageNo.value,
    pageSize
  } as Parameters<typeof getProductOutboundPage>[0]
  const outboundNo = filterOutboundNo.value.trim()
  const customerName = filterCustomerName.value.trim()
  if (outboundNo) query.outboundNo = outboundNo
  if (normalizedProjectId) query.projectId = normalizedProjectId
  if (customerName) query.customerName = customerName
  if (filterStatus.value) query.status = filterStatus.value
  return query
}

const loadList = async () => {
  const query = buildPageQuery()
  if (!query) return
  loading.value = true
  loadError.value = ''
  try {
    const result = await getProductOutboundPage(query)
    outbounds.value = (result.list ?? result.records ?? []).map(normalizeProductOutbound)
    total.value = Number(result.total || 0)
  } catch (error) {
    outbounds.value = []
    total.value = 0
    loadError.value = error instanceof Error && error.message === '出库日期格式无效'
      ? error.message
      : '出库单加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const changePage = async (targetPage: number) => {
  if (targetPage < 1 || loading.value) return
  pageNo.value = targetPage
  await loadList()
}

const loadDetail = async (id: LongId) => {
  const normalized = normalizeLongId(id)
  if (!normalized) {
    detailError.value = '出库单标识无效，请重试'
    return
  }
  const requestId = ++detailRequestId
  selectedOutboundId.value = normalized
  detailLoading.value = true
  detailError.value = ''
  actionError.value = ''
  try {
    const result = await getProductOutbound(normalized)
    if (requestId !== detailRequestId) return
    detail.value = normalizeProductOutbound(result)
  } catch (error) {
    if (requestId !== detailRequestId) return
    detail.value = undefined
    detailError.value = error instanceof Error && error.message === '出库日期格式无效'
      ? error.message
      : '出库详情加载失败，请重试'
  } finally {
    if (requestId !== detailRequestId) return
    detailLoading.value = false
  }
}

const executeConfirm = async (id: LongId, outboundNo: string) => {
  confirmingId.value = id
  actionError.value = ''
  actionRetry.value = () => executeConfirm(id, outboundNo)
  try {
    await confirmProductOutbound(id)
    showSuccessToast('出库单已确认')
    actionRetry.value = undefined
    await loadList()
    await loadDetail(id)
  } catch {
    actionError.value = '出库确认失败，请重试'
  } finally {
    confirmingId.value = undefined
  }
}

const confirmOutbound = async (current: NormalizedProductOutbound) => {
  if (current.status !== 'draft' || confirmingId.value !== undefined) return
  const id = normalizeLongId(current.id)
  if (!id) {
    actionError.value = '出库单标识无效，请重试'
    return
  }
  confirmingId.value = id
  actionError.value = ''
  actionRetry.value = undefined
  try {
    const confirmed = await confirmProjectAction({
      title: '确认成品出库',
      message: `确认出库单 ${current.outboundNo}？确认后将扣减库存并写入不可变库存流水。`,
      confirmButtonText: '确认出库'
    })
    if (!confirmed) return
    await executeConfirm(id, current.outboundNo)
  } catch {
    actionError.value = '出库确认失败，请重试'
  } finally {
    confirmingId.value = undefined
  }
}

const openSignoff = (outboundId: LongId) => {
  return router.push({
    path: '/delivery-signoff',
    query: { outboundId: String(outboundId) }
  })
}

const searchOutbound = async () => {
  pageNo.value = 1
  await loadList()
}

const resetFilters = async () => {
  filterOutboundNo.value = ''
  filterProjectId.value = ''
  filterCustomerName.value = ''
  filterStatus.value = ''
  projectIdFilterError.value = ''
  pageNo.value = 1
  await loadList()
}

const isDecimal = (value: string) => /^\d+(?:\.\d+)?$/.test(value)
const isPositiveDecimal = (value: string) => {
  if (!isDecimal(value)) return false
  return value.split('.')[0].replace(/^0+/, '') !== '' || value.split('.')[1]?.replace(/0+$/, '') !== ''
}
const optionalText = (value: string) => value.trim() || undefined

const openDraftForm = async (id?: LongId) => {
  if (id === undefined && !canCreateOutbound) return
  if (id !== undefined && !canUpdateOutbound) return
  reverseTarget.value = undefined
  draftFormError.value = ''
  draftForm.value = createDraftForm()
  draftFormVisible.value = true
  draftLoading.value = false
  draftLoadFailed.value = false
  draftEditTargetId.value = undefined
  const requestId = ++draftOpenRequestId.value
  if (id === undefined) return
  const normalized = normalizeLongId(id)
  if (!normalized) {
    draftFormError.value = '出库单标识无效，请重试'
    draftLoadFailed.value = true
    return
  }
  draftEditTargetId.value = normalized
  draftLoading.value = true
  try {
    const result = await getProductOutbound(normalized)
    if (requestId !== draftOpenRequestId.value) return
    const current = normalizeProductOutbound(result)
    draftForm.value = {
      id: current.id,
      outboundNo: current.outboundNo,
      projectId: String(current.projectId),
      customerName: current.customerName ?? '',
      outboundDate: normalizeLocalDate(current.outboundDate),
      vehicleNo: current.vehicleNo ?? '',
      warehouseCode: 'default',
      warehouseName: '默认仓库',
      remark: current.remark ?? '',
      customData: { ...(current.customData || {}) },
      items: (current.items ?? []).map((item) => ({
        id: item.id,
        materialId: String(item.materialId),
        productName: item.productName,
        specModel: item.specModel ?? '',
        unit: item.unit ?? '',
        qty: item.qty,
        unitPrice: item.unitPrice ?? '',
        remark: item.remark ?? ''
      }))
    }
    draftLoadFailed.value = false
  } catch (error) {
    if (requestId === draftOpenRequestId.value) {
      draftFormError.value = error instanceof Error && error.message === '出库日期格式无效'
        ? error.message
        : '出库草稿加载失败，请重试'
      draftLoadFailed.value = true
    }
  } finally {
    if (requestId === draftOpenRequestId.value) draftLoading.value = false
  }
}

const retryDraftLoad = () => {
  const id = draftEditTargetId.value
  if (!id || draftLoading.value) return
  void openDraftForm(id)
}

const closeDraftForm = () => {
  draftOpenRequestId.value += 1
  draftFormVisible.value = false
  draftFormError.value = ''
  draftLoading.value = false
  draftLoadFailed.value = false
  draftEditTargetId.value = undefined
}

const appendDraftItem = () => draftForm.value.items.push(createDraftItem())
const removeDraftItem = (index: number) => {
  if (draftForm.value.items.length <= 1) return
  draftForm.value.items.splice(index, 1)
}

const buildDraftPayload = (): ProductOutboundSaveReq => {
  const form = draftForm.value
  const projectId = normalizeLongId(form.projectId)
  const customData = Object.keys(form.customData).length ? form.customData : undefined
  if (!form.outboundNo.trim()) throw new Error('请输入出库单号')
  if (!projectId) throw new Error('请选择项目')
  if (!form.outboundDate) throw new Error('请选择出库日期')
  if (!form.items.length) throw new Error('请至少新增一条出库明细')
  const items: ProductOutboundItem[] = form.items.map((item) => {
    const materialId = normalizeLongId(item.materialId)
    if (!materialId) throw new Error('请输入有效的物料 ID')
    if (!item.productName.trim()) throw new Error('请输入产品名称')
    if (!isPositiveDecimal(item.qty.trim())) throw new Error('出库数量必须大于 0')
    if (item.unitPrice.trim() && !isDecimal(item.unitPrice.trim())) throw new Error('请输入有效的单价')
    return {
      id: item.id,
      materialId,
      productName: item.productName.trim(),
      specModel: optionalText(item.specModel),
      unit: optionalText(item.unit),
      qty: item.qty.trim(),
      unitPrice: optionalText(item.unitPrice),
      remark: optionalText(item.remark)
    }
  })
  return {
    ...(form.id ? { id: normalizeLongId(form.id) ?? undefined } : {}),
    outboundNo: form.outboundNo.trim(),
    projectId,
    customerName: optionalText(form.customerName),
    outboundDate: form.outboundDate,
    vehicleNo: optionalText(form.vehicleNo),
    warehouseCode: 'default',
    warehouseName: '默认仓库',
    remark: optionalText(form.remark),
    ...(customData ? { customData } : {}),
    items
  }
}

const submitDraft = async () => {
  if (draftSubmitting.value) return
  draftFormError.value = ''
  if (customFieldsEditor.value?.validate() !== true) return
  let payload: ProductOutboundSaveReq
  try {
    payload = buildDraftPayload()
  } catch (error) {
    draftFormError.value = error instanceof Error ? error.message : '请检查出库草稿'
    return
  }
  draftSubmitting.value = true
  try {
    if (draftForm.value.id) {
      await updateProductOutbound({ ...payload, id: draftForm.value.id })
      showSuccessToast('出库草稿已更新')
    } else {
      await createProductOutbound(payload)
      showSuccessToast('出库草稿已创建')
    }
    closeDraftForm()
    await loadList()
  } catch {
    draftFormError.value = '出库草稿保存失败，请重试'
  } finally {
    draftSubmitting.value = false
  }
}

const openReverse = (item: NormalizedProductOutbound) => {
  if (!canUpdateOutbound || item.status !== 'confirmed') return
  reverseTarget.value = item
  reverseReason.value = ''
  reverseError.value = ''
  reverseRetry.value = undefined
  draftFormVisible.value = false
}

const closeReverse = () => {
  reverseTarget.value = undefined
  reverseReason.value = ''
  reverseError.value = ''
  reverseRetry.value = undefined
}

const executeReverse = async (id: LongId, reason: string, outboundNo: string) => {
  reversing.value = true
  reverseError.value = ''
  reverseRetry.value = () => executeReverse(id, reason, outboundNo)
  try {
    await reverseProductOutbound(id, reason)
    showSuccessToast('出库已冲销')
    reverseRetry.value = undefined
    closeReverse()
    await loadList()
  } catch {
    reverseError.value = '出库冲销失败，请重试'
  } finally {
    reversing.value = false
  }
}

const submitReverse = async () => {
  if (reversing.value) return
  const target = reverseTarget.value
  const reason = reverseReason.value.trim()
  if (!target) return
  if (!reason) {
    reverseError.value = '请输入冲销原因'
    return
  }
  const id = normalizeLongId(target.id)
  if (!id) {
    reverseError.value = '出库单标识无效，请重试'
    return
  }
  reversing.value = true
  reverseError.value = ''
  reverseRetry.value = undefined
  try {
    const confirmed = await confirmProjectAction({
      title: '确认冲销出库',
      message: `确认冲销出库 ${target.outboundNo}？冲销将生成反向库存流水。`,
      confirmButtonText: '确认冲销'
    })
    if (!confirmed) return
    await executeReverse(id, reason, target.outboundNo)
  } catch {
    reverseError.value = '出库冲销失败，请重试'
  } finally {
    reversing.value = false
  }
}

const retryAction = () => {
  if (confirmingId.value !== undefined || !actionRetry.value) return
  void actionRetry.value()
}

const retryReverse = () => {
  if (reversing.value || !reverseRetry.value) return
  void reverseRetry.value()
}

const isSignable = (status: string) => status === 'confirmed' || status === 'delivered'

const statusLabel = (status: string) => ({
  draft: '草稿',
  confirmed: '已确认',
  delivered: '已送达',
  signed: '已签收',
  reversed: '已冲销'
}[status] || '未知状态')

const statusTone = (status: string) => {
  if (status === 'draft') return 'warning'
  if (status === 'confirmed' || status === 'delivered' || status === 'signed') return 'success'
  return 'default'
}

const formatDecimal = (value: string | number | undefined) => formatDisplayNumber(value, '-')
const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
const displayDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '未记录' : '日期异常')

onMounted(loadList)
</script>

<style scoped>
.outbound-page {
  padding-right: 18px;
  padding-left: 18px;
  color: var(--ui-text);
  background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%);
}

.outbound-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid #edf0f5;
  background: rgb(255 255 255 / 96%);
  backdrop-filter: blur(12px);
}

.outbound-nav :deep(.van-nav-bar__title) {
  color: #18243d;
  font-size: 17px;
  font-weight: 800;
}

.outbound-nav :deep(.van-icon) {
  color: #35445e;
}

.outbound-workspace,
.outbound-filters,
.outbound-card,
.failure-card,
.detail-loading,
.detail-panel,
.draft-form-panel,
.reverse-panel {
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
}

.outbound-workspace {
  position: relative;
  overflow: hidden;
  padding: 18px 16px 15px;
}

.outbound-workspace::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%));
  content: '';
}

.workspace-title {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.workspace-icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 14px;
  color: #fff;
  background: linear-gradient(145deg, #3d8df1, #226ed6);
  box-shadow: 0 7px 15px rgb(40 120 232 / 20%);
}

.workspace-icon :deep(.van-icon) {
  font-size: 22px;
}

.workspace-title h1 {
  margin: 3px 0 4px;
  color: #17233b;
  font-size: 20px;
  line-height: 1.25;
}

.workspace-title p {
  margin: 0;
  color: #788297;
  font-size: 12px;
  line-height: 1.65;
}

.section-kicker,
.eyebrow {
  display: block;
  margin: 0;
  color: #2878e8;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: .1em;
  text-transform: none;
}

.workflow-steps {
  position: relative;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  margin: 17px 0 0;
  padding: 0;
  list-style: none;
}

.workflow-steps::before {
  position: absolute;
  top: 14px;
  right: 16.66%;
  left: 16.66%;
  height: 2px;
  background: #e6eaf0;
  content: '';
}

.workflow-steps li {
  position: relative;
  z-index: 1;
  display: grid;
  justify-items: center;
  gap: 5px;
  color: #9aa2b2;
  font-size: 10px;
  text-align: center;
}

.workflow-steps li span {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border: 3px solid #fff;
  border-radius: 50%;
  color: #8d96a8;
  background: #e8ecf2;
  box-shadow: 0 0 0 1px #e2e7ee;
}

.workflow-steps li strong {
  font-weight: 700;
}

.workflow-steps li.is-active {
  color: #906b29;
}

.workflow-steps li.is-active span {
  color: #fff;
  background: linear-gradient(145deg, #d6b067, #b78836);
  box-shadow: 0 0 0 1px #d7b66f, 0 5px 12px rgb(183 139 61 / 18%);
}

.workspace-action {
  min-height: 48px;
  margin-top: 15px;
  border-radius: 12px;
}

.outbound-filters {
  display: grid;
  gap: 10px;
  margin-top: 12px;
  padding: 14px;
}

.workspace-section-heading,
.results-heading,
.card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.workspace-section-heading {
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

.results-heading {
  margin: 17px 2px 10px;
}

.card-meta {
  margin: 0;
  color: #8790a2;
  font-size: 11px;
  line-height: 1.55;
}

.outbound-filters :deep(.van-cell),
.draft-form-panel :deep(.van-cell),
.reverse-panel :deep(.van-cell) {
  display: block;
  padding: 0;
  background: transparent;
}

.outbound-filters :deep(.van-field__label),
.draft-form-panel :deep(.van-field__label),
.reverse-panel :deep(.van-field__label) {
  width: auto;
  margin: 0 0 6px;
  color: #566176;
  font-size: 12px;
  font-weight: 700;
}

.outbound-filters :deep(.van-field__body),
.draft-form-panel :deep(.van-field__body),
.reverse-panel :deep(.van-field__body) {
  box-sizing: border-box;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid #dfe4ed;
  border-radius: 12px;
  background: #fafbfd;
}

.outbound-filters :deep(.van-field__body:focus-within),
.draft-form-panel :deep(.van-field__body:focus-within),
.reverse-panel :deep(.van-field__body:focus-within) {
  border-color: #5d99e8;
  background: #fff;
  box-shadow: 0 0 0 3px rgb(40 120 232 / 10%);
}

.outbound-filters :deep(.van-field__error-message) {
  margin-top: 5px;
}

.outbound-status-filter {
  display: grid;
  gap: 6px;
  color: #566176;
  font-size: 12px;
  font-weight: 700;
}

.outbound-status-filter select {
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
}

.filter-actions {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 10px;
  margin-top: 2px;
}

.primary-action,
.ghost-button,
.secondary-action {
  min-height: 44px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 800;
}

.primary-action {
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, #3c8df2, #236fda);
  box-shadow: 0 7px 14px rgb(40 120 232 / 17%);
}

.ghost-button {
  border: 1px solid #dce6f3;
  color: #286fc9;
  background: #f7f9fd;
  box-shadow: none;
}

.secondary-action {
  border: 1px solid #ead7aa;
  color: #93691f;
  background: #fff9ea;
  box-shadow: none;
}

.page-loading {
  margin: 68px auto;
  color: #667287;
}

.outbound-list {
  display: grid;
  gap: 10px;
}

.outbound-card {
  position: relative;
  margin: 0;
  padding: 14px;
  overflow: hidden;
}

.outbound-card::before {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  background: linear-gradient(180deg, #3b8bf1, #caa45d);
  content: '';
}

.card-heading {
  align-items: center;
}

.card-heading > div {
  min-width: 0;
}

.card-title {
  margin: 0;
  overflow-wrap: anywhere;
  color: #18243d;
  font-size: 16px;
  font-weight: 800;
  line-height: 1.45;
}

.outbound-card .card-meta {
  margin-top: 3px;
}

.card-heading :deep(.van-tag) {
  flex: 0 0 auto;
  padding: 5px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 800;
}

.fact-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 12px 0 0;
  overflow: hidden;
  border: 1px solid #edf0f5;
  border-radius: 12px;
  background: #fafbfd;
}

.fact-grid div {
  min-width: 0;
  padding: 9px 10px;
}

.fact-grid div + div {
  border-left: 1px solid #edf0f5;
}

.fact-grid dt,
.fact-grid dd {
  margin: 0;
}

.fact-grid dt {
  color: #9099aa;
  font-size: 10px;
  line-height: 1.4;
}

.fact-grid dd {
  margin-top: 3px;
  overflow-wrap: anywhere;
  color: #354158;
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
  flex: 1 1 82px;
  min-width: 82px;
  min-height: 44px;
  margin: 0;
}

.pagination {
  display: grid;
  grid-template-columns: 82px minmax(0, 1fr) 82px;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  color: #788297;
  font-size: 11px;
  text-align: center;
}

.pagination :deep(.van-button) {
  min-width: 0;
  min-height: 44px;
}

.failure-card,
.detail-loading {
  padding: 15px;
}

.failure-card {
  border-left: 3px solid #c85850;
  color: #364258;
}

.failure-card strong {
  color: #b64d45;
  font-size: 13px;
}

.failure-card p {
  margin: 7px 0 12px;
  color: #7d8799;
  font-size: 12px;
  line-height: 1.65;
}

.failure-card :deep(.van-button) {
  min-width: 110px;
}

.detail-panel,
.detail-loading {
  margin-top: 14px;
}

.detail-panel {
  padding: 15px;
  border-top: 3px solid #2878e8;
}

.detail-panel .eyebrow,
.draft-form-panel .eyebrow {
  margin-bottom: 3px;
}

.detail-panel > .card-meta {
  margin-top: 8px;
}

.detail-panel .fact-grid {
  grid-template-columns: 1fr 1fr;
}

.detail-panel .fact-grid div:nth-child(3) {
  border-top: 1px solid #edf0f5;
  border-left: 0;
}

.detail-panel .fact-grid div:nth-child(4) {
  border-top: 1px solid #edf0f5;
}

.item-list {
  display: grid;
  gap: 8px;
  margin-top: 14px;
}

.item-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 12px;
  border: 1px solid #e9edf3;
  border-radius: 12px;
  background: #fafbfd;
}

.item-row div {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.item-row strong {
  overflow-wrap: anywhere;
  color: #303d54;
  font-size: 13px;
}

.item-row span {
  color: #8992a4;
  font-size: 11px;
  line-height: 1.5;
}

.item-values {
  flex: 0 0 auto;
  text-align: right;
}

.item-values b {
  color: #26344d;
  font-size: 12px;
  white-space: nowrap;
}

.custom-data-editor {
  margin-top: 14px;
}

.consequence-note,
.action-error {
  margin: 12px 0;
  font-size: 12px;
  line-height: 1.65;
}

.consequence-note {
  padding: 10px 11px;
  border: 1px solid #eee0bd;
  border-radius: 11px;
  color: #8e6725;
  background: #fff9e9;
}

.action-error {
  color: #b84d45;
}

.outbound-action-alert {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 12px;
  border: 1px solid #f0d4d0;
  border-radius: 12px;
  background: #fff7f6;
}

.outbound-action-alert button {
  flex: 0 0 auto;
  padding: 0 12px;
}

.action-button {
  min-height: 48px;
  margin-top: 8px;
}

.draft-form-panel {
  position: fixed;
  inset: calc(46px + env(safe-area-inset-top)) 0 0;
  z-index: 70;
  width: auto;
  max-width: 520px;
  margin: 0 auto;
  padding: 16px 18px calc(18px + env(safe-area-inset-bottom));
  overflow-y: auto;
  border-right: 0;
  border-bottom: 0;
  border-left: 0;
  border-radius: 20px 20px 0 0;
  background: var(--ui-canvas);
  box-shadow: 0 -12px 34px rgb(23 35 59 / 18%);
}

.draft-form-panel > .card-heading {
  position: sticky;
  top: -16px;
  z-index: 2;
  margin: -16px -18px 12px;
  padding: 15px 18px 12px;
  border-bottom: 1px solid #e5e9f0;
  background: rgb(255 255 255 / 97%);
  backdrop-filter: blur(12px);
}

.draft-form-panel > .action-error {
  padding: 10px 11px;
  border: 1px solid #f0d4d0;
  border-radius: 11px;
  background: #fff7f6;
}

.draft-loading {
  margin: 48px 0;
}

.draft-load-actions {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 10px;
  padding: 14px;
  border: 1px solid #e7ebf2;
  border-radius: 14px;
  background: #fff;
}

.draft-form-panel :deep(.van-form) {
  display: grid;
  gap: 11px;
  padding: 14px;
  border: 1px solid #e7ebf2;
  border-radius: 16px;
  background: #fff;
}

.draft-form-panel :deep(textarea) {
  min-height: 72px;
  padding: 10px 0;
  line-height: 1.6;
}

.draft-items-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 4px;
  padding-top: 13px;
  border-top: 1px solid #edf0f5;
  color: #2e3b53;
  font-size: 14px;
}

.draft-items-heading :deep(.van-button) {
  min-height: 42px;
}

.draft-item {
  display: grid;
  gap: 10px;
  padding: 12px;
  border: 1px solid #e5eaf1;
  border-left: 3px solid #caa45d;
  border-radius: 13px;
  background: #fafbfd;
}

.draft-item > :deep(.van-button) {
  width: 100%;
}

.draft-form-actions {
  position: sticky;
  bottom: calc(-18px - env(safe-area-inset-bottom));
  z-index: 3;
  display: grid;
  grid-template-columns: 1fr 1.4fr;
  gap: 10px;
  margin: 4px -18px -18px;
  padding: 12px 18px calc(12px + env(safe-area-inset-bottom));
  border-top: 1px solid #e2e7ef;
  background: rgb(255 255 255 / 97%);
  box-shadow: 0 -8px 20px rgb(35 52 86 / 7%);
  backdrop-filter: blur(12px);
}

.draft-form-actions :deep(.van-button) {
  min-height: 48px;
}

.reverse-panel {
  position: fixed;
  right: 18px;
  bottom: calc(12px + env(safe-area-inset-bottom));
  left: 18px;
  z-index: 80;
  width: auto;
  max-width: 484px;
  margin: 0 auto;
  padding: 16px;
  box-shadow: 0 18px 46px rgb(23 35 59 / 24%);
}

.reverse-panel > .card-title {
  margin-bottom: 12px;
}

.reverse-panel .draft-form-actions {
  position: static;
  grid-template-columns: repeat(2, 1fr);
  margin: 12px 0 0;
  padding: 0;
  border: 0;
  background: transparent;
  box-shadow: none;
}

.reverse-panel .draft-form-actions button:nth-child(3) {
  grid-column: 1 / -1;
  min-height: 44px;
  border: 1px solid #f0d2ce;
  border-radius: 12px;
  color: #bd4c43;
  background: #fff6f5;
}

.outbound-page :where(button, a) {
  min-height: 44px;
}

@media (max-width: 374px) {
  .workspace-title p {
    font-size: 11px;
  }

  .pagination {
    grid-template-columns: 72px minmax(0, 1fr) 72px;
  }

  .item-row {
    flex-direction: column;
  }

  .item-values {
    width: 100%;
    text-align: left;
  }
}

@media (min-width: 410px) {
  .outbound-page {
    padding-right: 18px;
    padding-left: 18px;
  }

  .outbound-filters,
  .outbound-card,
  .detail-panel {
    padding-right: 16px;
    padding-left: 16px;
  }

  .reverse-panel {
    right: 16px;
    left: 16px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .outbound-filters :deep(.van-field__body),
  .draft-form-panel :deep(.van-field__body),
  .reverse-panel :deep(.van-field__body) {
    transition: none;
  }
}
</style>
