<template>
  <main class="page page-with-nav signoff-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="客户签收" class="signoff-nav" @click-left="goBack(router)" />

    <section class="signoff-workspace" data-testid="signoff-workspace-hero">
      <div class="workspace-title">
        <span class="workspace-icon" aria-hidden="true"><van-icon name="completed" /></span>
        <div>
          <span class="section-kicker">交付业务</span>
          <h1>{{ sourceOutbound?.outboundNo || '客户签收' }}</h1>
          <p>登记成功后进入质保阶段。</p>
        </div>
      </div>
      <ol class="workflow-steps" aria-label="交付签收流程">
        <li><span>1</span><strong>确认出库</strong></li>
        <li><span>2</span><strong>送达核验</strong></li>
        <li class="is-active"><span>3</span><strong>客户签收</strong></li>
      </ol>
    </section>

    <van-loading v-if="outboundLoading" class="page-loading" color="#8a672b" vertical>读取出库信息</van-loading>

    <section v-else-if="outboundError" class="failure-card" role="alert">
      <strong>{{ outboundError }}</strong>
      <van-button
        v-if="routeOutboundId !== undefined"
        data-testid="signoff-outbound-retry"
        class="ghost-button"
        @click="loadSourceOutbound"
      >
        重新加载
      </van-button>
    </section>

    <section v-else-if="formVisible" class="signoff-form">
      <div v-if="sourceOutbound || detail" class="source-summary">
        <div>
          <span>出库单</span>
          <strong>{{ sourceOutbound?.outboundNo || detail?.outboundNo || '名称不可用' }}</strong>
        </div>
        <div>
          <span>客户</span>
          <strong>{{ sourceOutbound?.customerName || detail?.customerName || '-' }}</strong>
        </div>
      </div>

      <van-form @submit="submitSignoff">
        <h2 class="section-title compact-title">{{ editingSignoffId ? '编辑签收' : '登记签收' }}</h2>
        <van-field v-model="form.signoffNo" label="签收单号" maxlength="64" placeholder="请输入签收单号" />
        <van-field v-model="form.signoffUser" label="签收人" maxlength="64" placeholder="客户签收人" />
        <van-field v-model="form.signoffDate" label="签收日期" type="date" />
        <van-field v-model="form.warrantyStartDate" label="质保开始日期" type="date" />
        <van-field v-model="form.warrantyEndDate" label="质保结束日期" type="date" />
        <FileUploadField
          ref="attachmentField"
          v-model="form.attachmentUrls"
          class="upload-block"
          data-testid="signoff-attachment-block"
          label="附件"
          multiple
          :max-count="6"
          :disabled="submitting || actionSubmitting"
          :upload="uploadDeliverySignoffAttachment"
        />
        <CustomFieldsEditor ref="customFieldsEditor" v-model="form.customData" class="custom-data-editor" />
        <van-field v-model="form.remark" label="备注" type="textarea" rows="3" maxlength="500" />

        <p class="helper-note">质保期默认从出库日起计算六个月。</p>
        <p v-if="submitError" class="action-error" role="alert">{{ submitError }}</p>
        <div class="form-actions" :class="{ 'has-retry': submitError }">
          <van-button
            v-if="submitError"
            data-testid="signoff-submit-retry"
            native-type="button"
            class="ghost-button touch-target touch-target-48"
            :loading="submitting"
            :disabled="submitting || actionSubmitting || attachmentField?.busy"
            @click="submitSignoff"
          >重试保存</van-button>
          <van-button
            block
            native-type="submit"
            class="primary-action submit-button touch-target-48"
            :loading="submitting"
            :disabled="submitting || actionSubmitting || attachmentField?.busy"
          >
            {{ editingSignoffId ? '保存签收修改' : '确认客户签收' }}
          </van-button>
        </div>
      </van-form>
    </section>

    <section v-else-if="sourceOutbound && canSign && !canCreateSignoff" class="state-card" role="status">
      当前账号无签收创建权限，可继续查看已有签收记录。
    </section>

    <section v-else-if="sourceOutbound" class="state-card" role="status">
      当前出库单状态为“{{ statusLabel(sourceOutbound.status) }}”，仅已确认或已送达的出库单可登记签收。
    </section>

    <section v-if="!invalidRouteOutboundId" class="signoff-filter-card" aria-label="签收记录筛选">
      <div class="workspace-section-heading" data-testid="signoff-filter-summary">
        <div>
          <span class="section-kicker">签收记录</span>
          <h2>签收记录筛选</h2>
        </div>
      </div>
      <div class="filter-grid">
        <label class="filter-field" for="signoff-filter-no">
          <span>签收单号</span>
          <input
            id="signoff-filter-no"
            v-model="filters.signoffNo"
            aria-label="签收单号筛选"
            autocomplete="off"
            placeholder="按签收单号搜索"
          />
        </label>
        <ProjectSelectField
          id="signoff-filter-projectId"
          v-model="filters.projectId"
          aria-label="项目筛选"
          class="filter-field"
          label="项目"
          placeholder="请选择或检索项目"
        />
        <label class="filter-field" for="signoff-filter-status">
          <span>签收状态</span>
          <select id="signoff-filter-status" v-model="filters.status" aria-label="签收状态筛选">
            <option value="">全部状态</option>
            <option value="pending">待签收</option>
            <option value="signed">已签收</option>
            <option value="voided">已作废</option>
          </select>
        </label>
      </div>
      <p v-if="filterError" class="action-error" role="alert">{{ filterError }}</p>
      <div class="filter-actions">
        <van-button data-testid="signoff-search" class="primary-action touch-target-48" @click="searchSignoffs">搜索</van-button>
        <van-button data-testid="signoff-reset" class="ghost-button" @click="resetSignoffFilters">重置</van-button>
      </div>
    </section>

    <h2 v-if="!invalidRouteOutboundId" class="section-title" data-testid="signoff-list-summary">签收记录</h2>

    <van-loading v-if="!invalidRouteOutboundId && listLoading" class="list-loading" color="#8a672b" vertical>读取签收记录</van-loading>

    <section v-else-if="!invalidRouteOutboundId && listError" class="failure-card" role="alert">
      <strong>{{ listError }}</strong>
      <p>失败不会显示为空列表。</p>
      <van-button data-testid="signoff-list-retry" class="ghost-button" @click="loadSignoffs">重新加载</van-button>
    </section>

    <template v-else-if="!invalidRouteOutboundId">
      <section v-if="signoffs.length" class="signoff-list" aria-label="签收记录列表">
        <article v-for="item in signoffs" :key="item.id" class="signoff-card">
          <div class="card-heading">
            <div>
              <p class="card-title">{{ item.signoffNo }}</p>
              <p class="card-meta">{{ item.customerName || item.projectName || '项目名称不可用' }}</p>
            </div>
            <van-tag :type="item.status === 'signed' ? 'success' : item.status === 'pending' ? 'warning' : 'default'">
              {{ statusLabel(item.status) }}
            </van-tag>
          </div>
          <p class="card-meta">签收日期 {{ displayDate(item.signoffDate) }} · 签收人 {{ item.signoffUser || '-' }}</p>
          <van-button
            class="ghost-button detail-button"
            :aria-label="`查看${item.signoffNo}签收详情`"
            @click="loadSignoffDetail(item.id)"
          >
            查看签收详情
          </van-button>
          <div v-if="item.status === 'pending' && canUpdateSignoff" class="signoff-actions">
            <van-button
              class="ghost-button touch-target"
              :data-testid="`signoff-edit-${item.id}`"
              :disabled="actionSubmitting || submitting || attachmentField?.busy"
              @click="editSignoff(item.id)"
            >编辑</van-button>
            <van-button
              class="primary-action touch-target"
              :data-testid="`signoff-confirm-${item.id}`"
              :loading="actionSubmitting && actionType === 'confirm' && sameId(actionTargetId, item.id)"
              :disabled="actionSubmitting || submitting || attachmentField?.busy"
              @click="confirmPendingSignoff(item.id)"
            >确认签收</van-button>
            <van-button
              class="ghost-button touch-target"
              :data-testid="`signoff-cancel-${item.id}`"
              :disabled="actionSubmitting || submitting || attachmentField?.busy"
              @click="prepareCancel(item.id)"
            >取消签收</van-button>
            <div v-if="sameId(cancelTargetId, item.id)" class="cancel-editor">
              <van-field
                v-model="cancelReason"
                label="取消原因"
                maxlength="500"
                placeholder="请输入取消原因"
                :data-testid="`signoff-cancel-reason-${item.id}`"
              />
              <van-button
                class="ghost-button touch-target"
                :data-testid="`signoff-cancel-confirm-${item.id}`"
                :loading="actionSubmitting && actionType === 'cancel'"
                :disabled="actionSubmitting || submitting || attachmentField?.busy"
                @click="cancelPendingSignoff(item.id)"
              >确认取消</van-button>
            </div>
          </div>
        </article>
      </section>
      <van-empty v-else description="暂无签收记录" />

      <section v-if="actionError" class="failure-card action-failure" data-testid="signoff-action-error" role="alert">
        <strong>{{ actionError }}</strong>
        <van-button
          data-testid="signoff-action-retry"
          class="ghost-button touch-target"
          :loading="actionSubmitting"
          :disabled="actionSubmitting || submitting || attachmentField?.busy"
          @click="retryAction"
        >重试{{ actionType === 'cancel' ? '取消' : '确认' }}</van-button>
      </section>

      <nav class="pagination" aria-label="签收记录分页">
        <van-button class="ghost-button" :disabled="pageNo <= 1 || listLoading" @click="changePage(pageNo - 1)">
          上一页
        </van-button>
        <span>第 {{ pageNo }} 页 · 共 {{ total }} 条</span>
        <van-button class="ghost-button" :disabled="pageNo * pageSize >= total || listLoading" @click="changePage(pageNo + 1)">
          下一页
        </van-button>
      </nav>
    </template>

    <section v-if="!invalidRouteOutboundId && detailLoading" class="detail-loading" aria-live="polite">读取签收详情</section>
    <section v-else-if="!invalidRouteOutboundId && detailError" class="failure-card detail-panel" role="alert">
      <strong>{{ detailError }}</strong>
      <van-button
        v-if="selectedSignoffId"
        data-testid="signoff-detail-retry"
        class="ghost-button detail-button"
        @click="retrySignoffDetail"
      >
        重试签收详情
      </van-button>
    </section>
    <section v-else-if="detail" class="detail-panel" aria-label="签收详情">
      <p class="eyebrow">签收详情</p>
      <h2 class="card-title">{{ detail.signoffNo }}</h2>
      <p class="card-meta">{{ detail.customerName || detail.projectName || '项目名称不可用' }} · {{ displayDate(detail.signoffDate) }}</p>
      <dl class="detail-facts">
        <div><dt>签收人</dt><dd>{{ detail.signoffUser || '-' }}</dd></div>
        <div><dt>状态</dt><dd>{{ statusLabel(detail.status) }}</dd></div>
        <div><dt>出库单</dt><dd>{{ detail.outboundNo || '名称不可用' }}</dd></div>
      </dl>
      <p v-if="detail.warrantyStartDate || detail.warrantyEndDate" class="warranty-line">
        质保期 {{ displayDate(detail.warrantyStartDate) }} 至 {{ displayDate(detail.warrantyEndDate) }}
      </p>
      <section aria-label="签收系统确认记录">
        <h3>系统确认记录</h3>
        <p class="card-meta">来源：签收单操作日志；客户签收信息不等同于系统确认。</p>
        <dl v-for="(record, index) in detail.reviewRecords" :key="index" class="detail-facts" data-testid="signoff-review-record">
          <div><dt>节点</dt><dd>{{ record.actionName || '节点未记录' }}</dd></div>
          <div><dt>当时状态</dt><dd>{{ record.status ? statusLabel(record.status) : '未记录' }}</dd></div>
          <div><dt>操作人</dt><dd>{{ record.operatorUserName || '名称不可用' }}</dd></div>
          <div><dt>操作时间</dt><dd>{{ displayDateTime(record.operateTime) }}</dd></div>
          <div><dt>意见</dt><dd>{{ record.reason || '未记录' }}</dd></div>
        </dl>
        <p v-if="detail.reviewRecordMessage" class="card-meta">{{ detail.reviewRecordMessage }}</p>
        <p v-else-if="!detail.reviewRecords?.length" class="card-meta">暂无系统确认记录</p>
      </section>
      <CustomFieldsEditor :model-value="detail.customData || {}" class="custom-data-editor" readonly />
      <FileUploadField
        v-if="detail.attachmentUrls?.length"
        :model-value="detail.attachmentUrls"
        label="附件"
        multiple
        readonly
      />
      <p v-if="detail.remark" class="card-meta">{{ detail.remark }}</p>
    </section>
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'

import {
  cancelDeliverySignoff,
  confirmDeliverySignoff,
  createDeliverySignoff,
  getDeliverySignoff,
  getDeliverySignoffPage,
  getProductOutbound,
  updateDeliverySignoff,
  uploadDeliverySignoffAttachment,
  type DeliverySignoff,
  type DeliverySignoffReq,
  type DeliverySignoffUpdateReq,
  type ProductOutbound
} from '@/api/mobileOutbound'
import { normalizeLongId, type LongId } from '@/api/mobileReport'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import { confirmProjectAction } from '@/utils/confirmProjectAction'
import { assertWarrantyDates, deriveWarrantyPeriod } from '@/utils/warrantyDates'
import { hasStoredPermission } from '@/utils/permissions'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'

interface CustomFieldsEditorHandle {
  readonly isValid: boolean
  validate: () => boolean
}

interface FileUploadFieldHandle {
  readonly busy: boolean
  readonly valid: boolean
}

const route = useRoute()
const router = useRouter()
const canCreateSignoff = hasStoredPermission('project:delivery-signoff:create')
const canUpdateSignoff = hasStoredPermission('project:delivery-signoff:update')
const getRawOutboundId = () => {
  const value = route.query.outboundId
  return Array.isArray(value) ? value[0] : value
}
const hasOutboundIdQuery = () => {
  const value = getRawOutboundId()
  return value !== undefined && value !== null && String(value).trim() !== ''
}
const parseRouteOutboundId = () => {
  if (!hasOutboundIdQuery()) return undefined
  return normalizeLongId(getRawOutboundId()) ?? undefined
}
const pageSize = 10
const pageNo = ref(1)
const total = ref(0)
const signoffs = ref<DeliverySignoff[]>([])
const listLoading = ref(true)
const listError = ref('')
const filterError = ref('')
const filters = reactive({
  signoffNo: '',
  projectId: '',
  status: ''
})
const sourceOutbound = ref<ProductOutbound>()
const outboundLoading = ref(parseRouteOutboundId() !== undefined)
const outboundError = ref('')
const detail = ref<DeliverySignoff>()
const selectedSignoffId = ref<LongId>()
const detailLoading = ref(false)
const detailError = ref('')
const submitting = ref(false)
const editingSignoffId = ref<LongId>()
const editingReady = ref(false)
const submitError = ref('')
const actionSubmitting = ref(false)
const actionType = ref<'confirm' | 'cancel'>()
const actionTargetId = ref<LongId>()
const actionError = ref('')
const cancelTargetId = ref<LongId>()
const cancelReason = ref('')
const customFieldsEditor = ref<CustomFieldsEditorHandle | null>(null)
const attachmentField = ref<FileUploadFieldHandle | null>(null)
let detailRequestId = 0
let listRequestId = 0
const form = reactive({
  signoffNo: '',
  signoffUser: '',
  signoffDate: '',
  warrantyStartDate: '',
  warrantyEndDate: '',
  remark: '',
  attachmentUrls: [] as string[],
  customData: {} as Record<string, unknown>
})

const routeOutboundId = computed(parseRouteOutboundId)
const invalidRouteOutboundId = computed(() => hasOutboundIdQuery() && routeOutboundId.value === undefined)
const formVisible = computed(() => editingSignoffId.value !== undefined
  ? canUpdateSignoff && editingReady.value
  : Boolean(sourceOutbound.value && canSign.value && canCreateSignoff))
const canSign = computed(() => {
  const status = sourceOutbound.value?.status
  return status === 'confirmed' || status === 'delivered'
})

const sameId = (left: LongId | undefined, right: LongId | undefined) => (
  left !== undefined && right !== undefined && String(left) === String(right)
)

const clearEditForm = () => {
  Object.assign(form, {
    signoffNo: '',
    signoffUser: '',
    signoffDate: '',
    warrantyStartDate: '',
    warrantyEndDate: '',
    remark: '',
    attachmentUrls: [],
    customData: {}
  })
}

const fillEditForm = (value: DeliverySignoff) => {
  Object.assign(form, {
    signoffNo: value.signoffNo,
    signoffUser: value.signoffUser || '',
    signoffDate: value.signoffDate,
    warrantyStartDate: value.warrantyStartDate || '',
    warrantyEndDate: value.warrantyEndDate || '',
    remark: value.remark || '',
    attachmentUrls: [...(value.attachmentUrls || [])],
    customData: { ...(value.customData || {}) }
  })
}

const normalizeOutbound = (value: ProductOutbound): ProductOutbound => {
  const id = normalizeLongId(value.id)
  const projectId = normalizeLongId(value.projectId)
  if (!id || !projectId) throw new Error('出库单包含无效 ID')
  return { ...value, id, projectId }
}

const normalizeSignoff = (value: DeliverySignoff): DeliverySignoff => {
  const id = normalizeLongId(value.id)
  const projectId = normalizeLongId(value.projectId)
  const outboundId = normalizeLongId(value.outboundId)
  if (!id || !projectId || !outboundId) throw new Error('签收记录包含无效 ID')
  return { ...value, id, projectId, outboundId }
}

const loadSourceOutbound = async () => {
  const outboundId = routeOutboundId.value
  if (outboundId === undefined) return
  outboundLoading.value = true
  outboundError.value = ''
  try {
    const outbound = normalizeOutbound(await getProductOutbound(outboundId))
    sourceOutbound.value = outbound
    if (!form.warrantyStartDate && !form.warrantyEndDate) {
      Object.assign(form, deriveWarrantyPeriod(outbound.outboundDate))
    }
  } catch {
    sourceOutbound.value = undefined
    outboundError.value = '出库单加载失败，请重试'
  } finally {
    outboundLoading.value = false
  }
}

const loadSignoffs = async () => {
  if (invalidRouteOutboundId.value) {
    listLoading.value = false
    return
  }
  const requestId = ++listRequestId
  listLoading.value = true
  listError.value = ''
  try {
    const projectId = filters.projectId.trim() ? normalizeLongId(filters.projectId) : undefined
    if (filters.projectId.trim() && !projectId) {
      filterError.value = '所选项目无效，请重新选择'
      return
    }
    filterError.value = ''
    const result = await getDeliverySignoffPage({
      pageNo: pageNo.value,
      pageSize,
      ...(filters.signoffNo.trim() ? { signoffNo: filters.signoffNo.trim() } : {}),
      ...(projectId ? { projectId } : {}),
      ...(routeOutboundId.value ? { outboundId: routeOutboundId.value } : {}),
      ...(filters.status ? { status: filters.status } : {})
    })
    if (requestId !== listRequestId) return
    signoffs.value = (result.list ?? result.records ?? []).map(normalizeSignoff)
    total.value = result.total || 0
  } catch {
    if (requestId !== listRequestId) return
    listError.value = '签收记录加载失败，请重试'
  } finally {
    if (requestId === listRequestId) listLoading.value = false
  }
}

const searchSignoffs = async () => {
  pageNo.value = 1
  await loadSignoffs()
}

const resetSignoffFilters = async () => {
  Object.assign(filters, { signoffNo: '', projectId: '', status: '' })
  filterError.value = ''
  pageNo.value = 1
  await loadSignoffs()
}

const changePage = async (targetPage: number) => {
  if (targetPage < 1 || listLoading.value) return
  pageNo.value = targetPage
  await loadSignoffs()
}

const loadSignoffDetail = async (id: LongId): Promise<DeliverySignoff | undefined> => {
  const normalizedId = normalizeLongId(id)
  if (!normalizedId) {
    detailError.value = '签收记录标识无效，请重试'
    return undefined
  }
  const requestId = ++detailRequestId
  selectedSignoffId.value = normalizedId
  detailLoading.value = true
  detailError.value = ''
  try {
    const result = await getDeliverySignoff(normalizedId)
    if (requestId !== detailRequestId) return
    const normalized = normalizeSignoff(result)
    detail.value = normalized
    return normalized
  } catch {
    if (requestId !== detailRequestId) return
    detail.value = undefined
    detailError.value = '签收详情加载失败，请重试'
    return undefined
  } finally {
    if (requestId !== detailRequestId) return
    detailLoading.value = false
  }
}

const editSignoff = async (id: LongId) => {
  if (!canUpdateSignoff || actionSubmitting.value || submitting.value || attachmentField.value?.busy) return
  const normalizedId = normalizeLongId(id)
  if (!normalizedId) {
    detailError.value = '签收记录标识无效，请重试'
    return
  }
  editingSignoffId.value = normalizedId
  editingReady.value = false
  submitError.value = ''
  clearEditForm()
  const loaded = await loadSignoffDetail(normalizedId)
  if (!loaded || !sameId(editingSignoffId.value, normalizedId) || loaded.status !== 'pending') return
  fillEditForm(loaded)
  editingReady.value = true
}

const retrySignoffDetail = async () => {
  if (selectedSignoffId.value === undefined) return
  const loaded = await loadSignoffDetail(selectedSignoffId.value)
  if (
    loaded &&
    editingSignoffId.value !== undefined &&
    sameId(editingSignoffId.value, loaded.id) &&
    loaded.status === 'pending'
  ) {
    fillEditForm(loaded)
    editingReady.value = true
  }
}

type SignoffAction = 'confirm' | 'cancel'

const clearActionState = () => {
  actionType.value = undefined
  actionTargetId.value = undefined
  cancelTargetId.value = undefined
  cancelReason.value = ''
}

const executeAction = async (type: SignoffAction, id: LongId, reason?: string) => {
  if (type === 'confirm') {
    await confirmDeliverySignoff(id)
    return
  }
  await cancelDeliverySignoff(id, reason || '')
}

const runAction = async (type: SignoffAction, id: LongId, reason: string, askForConfirmation: boolean) => {
  if (actionSubmitting.value || submitting.value || attachmentField.value?.busy) return
  if (type === 'cancel' && !reason.trim()) {
    actionType.value = type
    actionTargetId.value = id
    actionError.value = '取消签收必须填写原因'
    return
  }
  actionSubmitting.value = true
  actionType.value = type
  actionTargetId.value = id
  actionError.value = ''
  try {
    if (askForConfirmation) {
      const confirmed = await confirmProjectAction({
        title: type === 'confirm' ? '确认客户签收' : '取消客户签收',
        message: type === 'confirm' ? '确认将该签收记录标记为已签收？' : `确认取消该签收记录？原因：${reason.trim()}`,
        confirmButtonText: type === 'confirm' ? '确认签收' : '确认取消'
      })
      if (!confirmed) return
    }
    await executeAction(type, id, reason)
    showSuccessToast(type === 'confirm' ? '客户签收已确认' : '客户签收已取消')
    actionError.value = ''
    clearActionState()
    detail.value = undefined
    selectedSignoffId.value = undefined
    await loadSignoffs()
  } catch {
    actionError.value = type === 'confirm' ? '签收确认失败，请重试' : '签收取消失败，请重试'
  } finally {
    actionSubmitting.value = false
  }
}

const confirmPendingSignoff = (id: LongId) => {
  const normalizedId = normalizeLongId(id)
  if (!normalizedId) {
    actionError.value = '签收记录标识无效，请重试'
    return
  }
  void runAction('confirm', normalizedId, '', true)
}

const prepareCancel = (id: LongId) => {
  if (!canUpdateSignoff || actionSubmitting.value || submitting.value || attachmentField.value?.busy) return
  const normalizedId = normalizeLongId(id)
  if (!normalizedId) {
    actionError.value = '签收记录标识无效，请重试'
    return
  }
  actionError.value = ''
  cancelTargetId.value = normalizedId
  actionType.value = 'cancel'
  actionTargetId.value = normalizedId
  cancelReason.value = ''
}

const cancelPendingSignoff = (id: LongId) => {
  const normalizedId = normalizeLongId(id)
  if (!normalizedId || !sameId(cancelTargetId.value, normalizedId)) return
  void runAction('cancel', normalizedId, cancelReason.value, true)
}

const retryAction = () => {
  if (!actionType.value || actionTargetId.value === undefined) return
  void runAction(actionType.value, actionTargetId.value, cancelReason.value, false)
}

const submitSignoff = async () => {
  if (submitting.value || actionSubmitting.value) return
  const editingId = editingSignoffId.value
  const outbound = sourceOutbound.value
  const currentDetail = detail.value
  if (editingId !== undefined) {
    if (!canUpdateSignoff || !editingReady.value || !currentDetail || !sameId(currentDetail.id, editingId) || currentDetail.status !== 'pending') {
      showFailToast('签收详情仍在加载或已不可编辑')
      return
    }
  } else if (!outbound || !canSign.value) {
    showFailToast('当前出库单不可签收')
    return
  }
  if (!form.signoffNo.trim()) {
    showFailToast('请输入签收单号')
    return
  }
  if (!form.signoffDate) {
    showFailToast('请选择签收日期')
    return
  }
  if (attachmentField.value?.busy) {
    showFailToast('附件仍在上传，请稍候')
    return
  }
  if (attachmentField.value && !attachmentField.value.valid) {
    showFailToast('附件上传失败，请重试')
    return
  }
  try {
    if (outbound) {
      assertWarrantyDates(
        outbound.outboundDate,
        form.signoffDate,
        form.warrantyStartDate || undefined,
        form.warrantyEndDate || undefined
      )
    }
  } catch (error) {
    showFailToast(error instanceof Error ? error.message : '质保日期无效')
    return
  }
  if (customFieldsEditor.value?.validate() !== true) return
  const customData = Object.keys(form.customData).length ? form.customData : undefined

  submitting.value = true
  submitError.value = ''
  try {
    const confirmed = await confirmProjectAction({
      title: editingId !== undefined ? '确认保存签收' : '确认客户签收',
      message: editingId !== undefined
        ? `确认保存签收单 ${form.signoffNo.trim()} 的修改？`
        : `为出库单 ${outbound?.outboundNo} 登记客户签收？成功后订单将进入质保阶段。`,
      confirmButtonText: editingId !== undefined ? '确认保存' : '确认签收'
    })
    if (!confirmed) return

    const projectId = outbound?.projectId || currentDetail?.projectId
    const outboundId = outbound?.id || currentDetail?.outboundId
    if (!projectId || !outboundId) {
      showFailToast('签收缺少项目或出库单信息')
      return
    }
    const payload: DeliverySignoffReq = {
      signoffNo: form.signoffNo.trim(),
      projectId,
      outboundId,
      customerName: outbound?.customerName?.trim() || currentDetail?.customerName?.trim() || undefined,
      signoffUser: form.signoffUser.trim() || undefined,
      signoffDate: form.signoffDate,
      ...(form.warrantyStartDate ? { warrantyStartDate: form.warrantyStartDate } : {}),
      ...(form.warrantyEndDate ? { warrantyEndDate: form.warrantyEndDate } : {}),
      ...(form.attachmentUrls.length ? { attachmentUrls: [...form.attachmentUrls] } : {}),
      ...(customData ? { customData } : {}),
      remark: form.remark.trim()
    }
    if (editingId !== undefined) {
      const updatePayload: DeliverySignoffUpdateReq = { id: editingId, ...payload }
      await updateDeliverySignoff(updatePayload)
      showSuccessToast('客户签收已更新')
      editingSignoffId.value = undefined
      editingReady.value = false
      clearEditForm()
      detail.value = undefined
      selectedSignoffId.value = undefined
      await loadSignoffs()
    } else {
      await createDeliverySignoff(payload)
      showSuccessToast('客户签收已登记')
      await router.replace('/outbounds')
    }
  } catch {
    submitError.value = '客户签收提交失败，请核对后重试'
  } finally {
    submitting.value = false
  }
}

const statusLabel = (status: string) => ({
  draft: '草稿',
  confirmed: '已确认',
  delivered: '已送达',
  signed: '已签收',
  pending: '待签收',
  voided: '已作废'
}[status] || '未知状态')

const displayDate = (value: unknown) => formatDisplayDate(value, value == null || value === '' ? '-' : '日期异常')
const displayDateTime = (value: unknown) => formatDisplayDateTime(value, value == null || value === '' ? '未记录' : '日期异常')

onMounted(() => {
  if (invalidRouteOutboundId.value) {
    outboundError.value = '出库单参数无效，请返回出库列表重试'
    outboundLoading.value = false
    listLoading.value = false
    return
  }
  void loadSourceOutbound()
  void loadSignoffs()
})
</script>

<style scoped>
.signoff-page {
  padding-right: 18px;
  padding-left: 18px;
  color: var(--ui-text);
  background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%);
}

.signoff-nav {
  padding-top: env(safe-area-inset-top);
  border-bottom: 1px solid #edf0f5;
  background: rgb(255 255 255 / 96%);
  backdrop-filter: blur(12px);
}

.signoff-nav :deep(.van-nav-bar__title) {
  color: #18243d;
  font-size: 17px;
  font-weight: 800;
}

.signoff-nav :deep(.van-icon) {
  color: #35445e;
}

.signoff-workspace,
.failure-card,
.state-card,
.signoff-form,
.signoff-filter-card,
.signoff-card,
.detail-loading,
.detail-panel {
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
}

.signoff-workspace {
  position: relative;
  overflow: hidden;
  padding: 18px 16px 15px;
}

.signoff-workspace::before {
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
  background: var(--ui-blue-600);
  box-shadow: 0 7px 15px rgb(40 120 232 / 20%);
}

.workspace-icon :deep(.van-icon) {
  font-size: 22px;
}

.workspace-title h1 {
  margin: 3px 0 4px;
  overflow-wrap: anywhere;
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

.page-loading {
  margin: 64px 0;
}

.list-loading {
  margin: 26px 0;
}

.failure-card,
.state-card,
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

.state-card {
  margin-top: 12px;
  border-left: 3px solid #caa45d;
  color: #8e6725;
  font-size: 13px;
  line-height: 1.7;
}

.primary-action,
.ghost-button {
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

.signoff-form {
  margin-top: 12px;
  padding: 15px;
  border-top: 3px solid #caa45d;
}

.source-summary,
.detail-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid #edf0f5;
  border-radius: 12px;
  background: #fafbfd;
}

.source-summary div,
.detail-facts div {
  min-width: 0;
  padding: 10px;
}

.source-summary div + div,
.detail-facts div + div {
  border-left: 1px solid #edf0f5;
}

.source-summary span,
.detail-facts dt {
  color: #9099aa;
  font-size: 10px;
  line-height: 1.4;
}

.source-summary strong,
.detail-facts dd {
  display: block;
  margin: 4px 0 0;
  overflow-wrap: anywhere;
  color: #344158;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.55;
}

.compact-title {
  margin: 17px 0 12px;
  color: #17233b;
  font-size: 17px;
}

.signoff-form :deep(.van-form) {
  display: grid;
  gap: 11px;
}

.signoff-form :deep(.van-cell),
.cancel-editor :deep(.van-cell) {
  display: block;
  padding: 0;
  background: transparent;
}

.signoff-form :deep(.van-field__label),
.cancel-editor :deep(.van-field__label) {
  width: auto;
  margin: 0 0 6px;
  color: #566176;
  font-size: 12px;
  font-weight: 700;
}

.signoff-form :deep(.van-field__body),
.cancel-editor :deep(.van-field__body) {
  box-sizing: border-box;
  min-height: 48px;
  padding: 0 12px;
  border: 1px solid #dfe4ed;
  border-radius: 12px;
  background: #fafbfd;
}

.signoff-form :deep(.van-field__body:focus-within),
.cancel-editor :deep(.van-field__body:focus-within) {
  border-color: #5d99e8;
  background: #fff;
  box-shadow: 0 0 0 3px rgb(40 120 232 / 10%);
}

.signoff-form :deep(textarea) {
  min-height: 74px;
  padding: 10px 0;
  line-height: 1.6;
}

.helper-note,
.action-error,
.warranty-line {
  margin: 0;
  font-size: 12px;
  line-height: 1.65;
}

.helper-note {
  padding: 9px 10px;
  border: 1px solid #eee0bd;
  border-radius: 10px;
  color: #8e6725;
  background: #fff9e9;
}

.action-error {
  color: #b84d45;
}

.upload-block,
.custom-data-editor {
  margin-top: 3px;
}

.upload-block {
  padding: 12px;
  border: 1px solid #e7ebf2;
  border-radius: 13px;
  background: #fafbfd;
}

.card-meta {
  margin: 0;
  color: #8790a2;
  font-size: 11px;
  line-height: 1.55;
}

.form-actions {
  position: sticky;
  bottom: calc(-15px - env(safe-area-inset-bottom));
  z-index: 5;
  display: grid;
  grid-template-columns: 1fr;
  gap: 8px;
  margin: 2px -15px -15px;
  padding: 12px 15px calc(12px + env(safe-area-inset-bottom));
  border-top: 1px solid #e2e7ef;
  background: rgb(255 255 255 / 97%);
  box-shadow: 0 -8px 20px rgb(35 52 86 / 7%);
  backdrop-filter: blur(12px);
}

.form-actions.has-retry {
  grid-template-columns: 1fr 1.35fr;
}

.submit-button {
  min-height: 48px;
  margin: 0;
}

.signoff-filter-card {
  margin: 12px 0 14px;
  padding: 14px;
}

.workspace-section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding-bottom: 11px;
  border-bottom: 1px solid #eef1f5;
}

.workspace-section-heading h2 {
  margin: 3px 0 0;
  color: #17233b;
  font-size: 16px;
  line-height: 1.3;
}

.filter-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 10px;
}

.filter-field {
  display: grid;
  gap: 6px;
  color: #566176;
  font-size: 12px;
  font-weight: 700;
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
}

.filter-field input:focus,
.filter-field select:focus {
  border-color: #5d99e8;
  background: #fff;
  box-shadow: 0 0 0 3px rgb(40 120 232 / 10%);
}

.filter-actions {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 10px;
  margin-top: 11px;
}

.section-title[data-testid='signoff-list-summary'] {
  margin: 18px 2px 10px;
  color: #17233b;
  font-size: 16px;
}

.signoff-list {
  display: grid;
  gap: 10px;
}

.signoff-card {
  position: relative;
  margin: 0;
  padding: 14px;
  overflow: hidden;
}

.signoff-card::before {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  background: linear-gradient(180deg, #3b8bf1, #caa45d);
  content: '';
}

.card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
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

.card-heading :deep(.van-tag) {
  flex: 0 0 auto;
  padding: 5px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 800;
}

.signoff-card > .card-meta {
  margin-top: 9px;
  padding: 9px 10px;
  border-radius: 10px;
  color: #687388;
  background: #f7f9fc;
}

.detail-button {
  width: 100%;
  margin-top: 10px;
}

.signoff-actions {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-top: 9px;
}

.signoff-actions :deep(.van-button) {
  min-width: 0;
  min-height: 44px;
  padding-right: 5px;
  padding-left: 5px;
}

.cancel-editor {
  display: grid;
  grid-column: 1 / -1;
  gap: 8px;
  padding: 11px;
  border: 1px solid #eedfbd;
  border-radius: 12px;
  background: #fffaf0;
}

.cancel-editor :deep(.van-button) {
  width: 100%;
}

.action-failure {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 12px;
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

.detail-panel,
.detail-loading {
  margin-top: 14px;
}

.detail-panel {
  padding: 15px;
  border-top: 3px solid #2878e8;
}

.detail-panel > .card-meta {
  margin-top: 5px;
}

.detail-facts {
  margin-top: 12px;
}

.warranty-line {
  margin-top: 12px;
  padding: 10px 11px;
  border: 1px solid #eee0bd;
  border-radius: 11px;
  color: #8e6725;
  background: #fff9e9;
  font-weight: 700;
}

.signoff-page :where(button, a) {
  min-height: 44px;
}

@media (max-width: 374px) {
  .pagination {
    grid-template-columns: 72px minmax(0, 1fr) 72px;
  }
}

@media (min-width: 410px) {
  .signoff-page {
    padding-right: 18px;
    padding-left: 18px;
  }

  .signoff-filter-card,
  .signoff-card,
  .detail-panel {
    padding-right: 16px;
    padding-left: 16px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .filter-field input,
  .filter-field select,
  .signoff-form :deep(.van-field__body),
  .cancel-editor :deep(.van-field__body) {
    transition: none;
  }
}
</style>
