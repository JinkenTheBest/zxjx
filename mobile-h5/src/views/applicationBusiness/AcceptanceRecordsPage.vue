<template>
  <main class="application-business" :class="{ 'mobile-business-form-page': showDetail }">
    <div v-show="!showDetail">
    <van-nav-bar
      fixed
      :title="isApplication ? '验收申请' : '质量验收'"
      left-arrow
      @click-left="goBack(router)"
    />
    <header class="business-heading">
      <div>
        <span class="business-eyebrow">质量验收</span>
        <h1>{{ isApplication ? '验收申请' : '质量验收记录' }}</h1>
        <p>
          {{
            isApplication
              ? '提交批次、处理验收与查看结果'
              : '查看实际验收结果与来源批次'
          }}
        </p>
      </div>
      <van-button
        v-if="isApplication && canCreate"
        type="primary"
        size="small"
        @click="router.push('/acceptance/application/create')"
        >新建</van-button
      >
    </header>
    <section class="business-card">
      <h2 class="business-filter-heading">筛选验收记录</h2>
      <ProjectSelectField v-model="projectId" label="项目" />
      <van-field
        v-model="acceptanceNo"
        label="验收单号"
        placeholder="按单号查询"
      />
      <label class="business-select"
        >状态<select v-model="status">
          <option value="">全部</option>
          <option v-for="(label, key) in statusLabels" :key="key" :value="key">
            {{ label }}
          </option>
        </select></label
      >
      <label class="business-select"
        >结果<select v-model="result">
          <option value="">全部</option>
          <option v-for="(label, key) in resultLabels" :key="key" :value="key">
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
    <van-loading v-if="loading" vertical>读取验收记录</van-loading>
    <template v-else
      ><article v-for="item in rows" :key="item.id" class="business-card">
        <header>
          <strong>{{ item.acceptanceNo || '单号未返回' }}</strong
          ><span class="business-status">{{
            statusLabels[item.status] || '未知状态'
          }}</span>
        </header>
        <p>{{ item.projectName || '项目名称未返回' }}</p>
        <p>
          批次数量 {{ formatDisplayNumber(item.batchQty) }} ·
          {{ item.acceptanceType === 'reinspection' ? '复验' : '初验' }}
        </p>
        <p>
          合格 {{ formatDisplayNumber(item.qualifiedQty ?? '—') }} · 不合格
          {{ formatDisplayNumber(item.unqualifiedQty ?? '—') }}
        </p>
        <p>验收结果：{{ resultLabels[item.result || ''] || '待验收' }}</p>
        <div class="business-actions">
          <van-button size="small" @click="openDetail(item.id)">详情</van-button
          ><van-button
            v-if="isApplication && canCreate && item.status === 'draft'"
            type="primary"
            size="small"
            :disabled="busy"
            @click="submit(item)"
            >提交历史草稿</van-button
          ><van-button
            v-if="
              isApplication &&
              canProcess &&
              ['submitted', 'processing'].includes(item.status)
            "
            type="primary"
            size="small"
            @click="
              router.push({
                path: '/business/acceptance-applications/process',
                query: { id: String(item.id) },
              })
            "
            >处理验收</van-button
          >
        </div>
      </article>
      <van-empty v-if="!rows.length && !error" description="暂无验收记录" />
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
      </div></template
    >
    </div>
    <section v-if="showDetail" class="application-detail-page acceptance-detail-page">
      <van-nav-bar fixed title="验收详情" left-arrow @click-left="closeDetail" />
      <header class="business-heading"><div><span class="business-eyebrow">质量验收</span><h1>验收详情</h1><p>{{ detail?.acceptanceNo || '验收记录' }}</p></div></header>
      <section class="business-card">
        <van-loading v-if="detailLoading" />
        <p v-if="detailError" class="business-error">{{ detailError }}</p>
        <template v-if="detail"
          ><dl class="business-detail">
            <div v-for="field in fields" :key="field.key">
              <dt>{{ field.label }}</dt>
              <dd>{{ fieldValue(detail, field.key) }}</dd>
            </div>
          </dl>
          <FileUploadField
            v-if="detail.attachmentUrls?.length"
            :model-value="detail.attachmentUrls"
            readonly
            label="附件" /><CustomFieldsEditor
            :model-value="'customData' in detail ? detail.customData || {} : {}"
            readonly
        /></template>
      </section>
    </section>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import { hasStoredPermission } from '@/utils/permissions'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import {
  getAcceptanceApplicationPage,
  submitAcceptanceApplication,
  type AcceptanceApplication,
  type AcceptanceRecord,
} from '@/api/mobileAcceptance'
import {
  getBusinessAcceptanceApplication,
  getBusinessAcceptanceRecords,
  getBusinessAcceptanceRecord,
} from '@/api/mobileApplicationBusiness'
import './applicationBusiness.css'
const props = defineProps<{ isApplication: boolean }>()
const router = useRouter()
const canCreate = computed(() =>
  hasStoredPermission('project:acceptance-application:create'),
)
const canProcess = computed(() =>
  hasStoredPermission('project:acceptance-application:process'),
)
type Row = AcceptanceApplication | AcceptanceRecord
const projectId = ref(''),
  acceptanceNo = ref(''),
  status = ref(''),
  result = ref(''),
  loading = ref(false),
  busy = ref(false),
  error = ref(''),
  page = ref(1),
  total = ref(0),
  rows = ref<Row[]>([])
const statusLabels = computed(
  (): Record<string, string> =>
    props.isApplication
      ? {
          draft: '草稿',
          submitted: '待检验',
          processing: '处理中',
          completed: '已完成',
          canceled: '已取消',
          wait_inbound: '待入库',
          rework_pending: '待返修',
        }
      : {
          qualified: '验收合格',
          mixed: '部分合格',
          unqualified: '验收不合格',
          voided: '已作废',
        },
)
const resultLabels: Record<string, string> = {
  qualified: '全部合格',
  unqualified: '全部不合格',
  mixed: '部分合格',
}
let generation = 0
async function load(target = 1) {
  const current = ++generation
  loading.value = true
  error.value = ''
  try {
    const query = {
      pageNo: target,
      pageSize: 10,
      projectId: projectId.value || undefined,
      acceptanceNo: acceptanceNo.value || undefined,
      status: status.value || undefined,
      result: result.value || undefined,
    }
    const data = await (props.isApplication
      ? getAcceptanceApplicationPage(query)
      : getBusinessAcceptanceRecords(query))
    if (current !== generation) return
    rows.value = data.list || []
    total.value = data.total
    page.value = target
  } catch (cause) {
    if (current === generation) {
      rows.value = []
      error.value = cause instanceof Error ? cause.message : '记录加载失败'
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
function reset() {
  projectId.value = ''
  acceptanceNo.value = ''
  status.value = ''
  result.value = ''
  void load(1)
}
async function submit(item: Row) {
  if (busy.value || !canCreate.value || item.status !== 'draft') return
  try {
    await showConfirmDialog({
      title: '提交验收申请',
      message: '确认提交当前批次进行验收？',
    })
  } catch {
    return
  }
  busy.value = true
  try {
    if ((await submitAcceptanceApplication(item.id)) !== true)
      throw new Error('提交未成功')
    showSuccessToast('已提交')
    await load(page.value)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '提交失败'
  } finally {
    busy.value = false
  }
}
const showDetail = ref(false),
  detail = ref<Row>(),
  detailLoading = ref(false),
  detailError = ref('')
const fields = [
  { key: 'acceptanceNo', label: '验收单号' },
  { key: 'projectName', label: '项目' },
  { key: 'processName', label: '工序' },
  { key: 'status', label: '状态' },
  { key: 'result', label: '结果' },
  { key: 'batchQty', label: '批次数量' },
  { key: 'qualifiedQty', label: '合格数量' },
  { key: 'unqualifiedQty', label: '不合格数量' },
  { key: 'sourceAcceptanceNo', label: '来源验收' },
  { key: 'reworkNo', label: '返工单号' },
  { key: 'acceptanceRecordNo', label: '验收记录' },
  { key: 'applicantUserName', label: '申请人' },
  { key: 'inspectorUserName', label: '验收人' },
  { key: 'applyTime', label: '申请时间' },
  { key: 'inspectTime', label: '处理时间' },
  { key: 'acceptanceDate', label: '验收日期' },
  { key: 'problemDesc', label: '问题描述' },
  { key: 'remark', label: '备注' },
]
function fieldValue(row: Row, key: string) {
  const value = (row as unknown as Record<string, unknown>)[key]
  if (key === 'acceptanceDate') return formatDisplayDate(value, '—')
  if (key === 'applyTime' || key === 'inspectTime') return formatDisplayDateTime(value, '—')
  return key === 'status'
    ? statusLabels.value[String(value)] || '未知状态'
    : key === 'result'
      ? resultLabels[String(value)] || '待验收'
      : (value ?? '—')
}
let detailScroll = 0
function closeDetail() {
  showDetail.value = false
  void nextTick(() => window.scrollTo({ top: detailScroll }))
}
async function openDetail(id: string) {
  if (!showDetail.value) detailScroll = window.scrollY
  void nextTick(() => window.scrollTo({ top: 0 }))
  showDetail.value = true
  detail.value = undefined
  detailError.value = ''
  detailLoading.value = true
  try {
    detail.value = await (props.isApplication
      ? getBusinessAcceptanceApplication(id)
      : getBusinessAcceptanceRecord(id))
  } catch (cause) {
    detailError.value = cause instanceof Error ? cause.message : '详情加载失败'
  } finally {
    detailLoading.value = false
  }
}
watch(() => props.isApplication, reset, { immediate: true })
</script>
