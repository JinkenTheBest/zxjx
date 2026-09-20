<template>
  <main
    class="warehouse-page"
    :class="{
      'warehouse-page-with-actions': !!reverseTarget,
      'mobile-business-form-page': !!reverseTarget || detailVisible
    }"
  >
    <van-nav-bar
      :title="detailVisible ? '入库详情' : reverseTarget ? '冲销入库' : '物料入库'"
      left-arrow
      @click-left="detailVisible ? closeDetail() : reverseTarget ? closeReverse() : goBack(router)"
    />
    <div v-show="!reverseTarget && !detailVisible" class="warehouse-content">
      <section class="warehouse-overview">
        <p class="warehouse-eyebrow">仓库作业</p>
        <h1>入库单据</h1>
        <p class="warehouse-supporting">核对验收批次与入库明细，跟进入库确认记录。</p>
        <StatusCountCards
          :states="statusStates"
          :request="statusRequest"
          :refresh-key="statusRefreshKey"
        />
      </section>
      <section class="warehouse-card warehouse-filter">
        <div class="warehouse-section-heading">
          <span class="warehouse-eyebrow">业务筛选</span>
          <h2>筛选条件</h2>
        </div>
        <van-field v-model="query.inboundNo" label="入库单号" clearable />
        <ProjectSelectField v-model="query.projectId" />
        <van-field v-model="query.deliveryUnit" label="交货单位" clearable />
        <label>
          状态
          <select v-model="query.status">
            <option value="">全部</option>
            <option v-for="(label, key) in inboundStatus" :key="key" :value="key">
              {{ label }}
            </option>
          </select>
        </label>
        <div class="warehouse-actions">
          <van-button type="primary" :loading="loading" @click="load(1)">查询</van-button>
          <van-button @click="reset">重置</van-button>
          <van-button
            v-if="can('create')"
            plain
            type="primary"
            @click="router.push('/warehouse/inbounds/new')"
          >
            新增入库
          </van-button>
        </div>
      </section>
      <p v-if="error" class="warehouse-error" role="alert">{{ error }}</p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <van-empty v-else-if="!rows.length && !error" description="暂无入库单" />
      <article v-for="row in rows" :key="row.id" class="warehouse-card">
        <div class="warehouse-record-heading">
          <div>
            <span class="warehouse-eyebrow">入库单据</span>
            <h3>{{ row.inboundNo }}</h3>
          </div>
          <span class="warehouse-status">{{ inboundStatus[row.status] || '未知状态' }}</span>
        </div>
        <div class="warehouse-grid">
          <div>
            <span>所属项目</span>
            <strong>{{ row.projectName || '项目名称未返回' }}</strong>
          </div>
          <div>
            <span>入库日期</span>
            <strong>{{ formatDisplayDate(row.inboundDate) }}</strong>
          </div>
        </div>
        <p class="warehouse-meta">交货单位：{{ row.deliveryUnit || '—' }}</p>
        <div class="warehouse-actions">
          <van-button size="small" @click="openDetail(row.id)">详情</van-button>
          <template v-if="row.status === 'draft'">
            <van-button
              v-if="can('update')"
              size="small"
              @click="router.push(`/warehouse/inbounds/${row.id}/edit`)"
            >
              编辑
            </van-button>
            <van-button
              v-if="can('update')"
              size="small"
              type="primary"
              :disabled="acting"
              @click="act(row, 'confirm')"
            >
              确认入库
            </van-button>
            <van-button
              v-if="can('delete')"
              size="small"
              plain
              type="danger"
              :disabled="acting"
              @click="act(row, 'delete')"
            >
              删除
            </van-button>
          </template>
          <van-button
            v-if="row.status === 'confirmed' && can('update')"
            size="small"
            plain
            type="danger"
            @click="openReverse(row)"
          >
            冲销
          </van-button>
        </div>
      </article>
      <van-pagination
        v-if="total"
        v-model="page"
        :total-items="total"
        :items-per-page="10"
        mode="simple"
        @change="load"
      />
    </div>
    <section v-if="detailVisible" class="warehouse-content warehouse-detail">
        <van-loading v-if="detailLoading" />
        <p v-if="detailError" class="warehouse-error">{{ detailError }}</p>
        <template v-if="detail">
          <header class="warehouse-overview">
            <div class="warehouse-record-heading"><div><p class="warehouse-eyebrow">入库单据</p><h1>{{ detail.inboundNo }}</h1></div><span class="warehouse-status">{{ inboundStatus[detail.status] }}</span></div>
            <p class="warehouse-supporting">{{ detail.projectName || '名称未返回' }}</p>
          </header>
          <section class="warehouse-card">
          <h2>入库信息</h2>
          <van-cell title="入库单号" :value="detail.inboundNo" />
          <van-cell title="项目" :value="detail.projectName || '名称未返回'" />
          <van-cell title="状态" :value="inboundStatus[detail.status]" />
          <van-cell title="入库日期" :value="formatDisplayDate(detail.inboundDate)" />
          <van-cell title="交货单位" :value="detail.deliveryUnit || '—'" />
          <van-cell
            title="仓库"
            :value="
              detail.warehouseName ||
              (detail.warehouseCode === 'default' ? '—' : detail.warehouseCode) ||
              '—'
            "
          />
          <van-cell title="确认人" :value="detail.confirmUserName || '—'" />
          <van-cell title="确认时间" :value="formatDisplayDateTime(detail.confirmTime)" />
          <van-cell title="备注" :value="detail.remark || '—'" />
          </section>
          <h2>入库明细</h2>
          <article v-for="(item, index) in detail.items" :key="index" class="warehouse-card">
            <h3>{{ item.productName }}</h3>
            <p class="warehouse-meta">
              {{ item.materialName || '物料名称未返回' }} · {{ item.specModel || '—' }}
            </p>
            <van-cell title="验收批次" :value="item.acceptanceNo || '批次名称未返回'" />
            <van-cell title="数量" :value="`${formatDisplayNumber(item.qty)} ${item.unit || ''}`" />
            <van-cell title="单价" :value="formatDisplayNumber(item.unitPrice || '—')" />
            <van-cell title="备注" :value="item.remark || '—'" />
          </article>
          <section class="warehouse-card"><CustomFieldsEditor :model-value="detail.customData" readonly /></section>
        </template>
    </section>
    <section v-if="reverseTarget" class="warehouse-content">
      <header class="warehouse-overview">
        <p class="warehouse-eyebrow">库存调整</p>
        <h1>冲销入库</h1>
        <p class="warehouse-supporting">核对入库单并填写冲销原因，提交后再次确认。</p>
      </header>
      <section class="warehouse-card">
        <h3>{{ reverseTarget.inboundNo }}</h3>
        <p class="warehouse-meta">确认冲销后将生成反向库存流水。</p>
      </section>
      <section class="warehouse-form-section">
        <h3>冲销原因</h3>
        <van-field
          v-model="reason"
          label="冲销原因"
          type="textarea"
          required
          :disabled="reversing"
        />
      </section>
      <footer class="warehouse-fixed-actions">
        <van-button :disabled="reversing" @click="closeReverse">取消</van-button>
        <van-button type="danger" :loading="reversing" @click="requestReverse">冲销入库</van-button>
      </footer>
    </section>
    <van-dialog
      v-model:show="reverseConfirmVisible"
      title="确认冲销入库"
      show-cancel-button
      :before-close="reverseClose"
      :message="`确认冲销入库单 ${reverseTarget?.inboundNo || ''}？此操作将生成反向库存流水。`"
    />
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showFailToast } from 'vant'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import {
  inboundPage,
  inboundGet,
  inboundConfirm,
  inboundDelete,
  inboundReverse,
  inboundStatus
} from '@/api/mobileWarehouse'
import type { ProductInbound } from '@/api/mobileAcceptance'
import { hasStoredPermission } from '@/utils/permissions'
import StatusCountCards from '@/components/StatusCountCards.vue'
import './warehouse.css'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
const router = useRouter(),
  can = (action: string) => hasStoredPermission(`project:product-inbound:${action}`)
const query = reactive({ inboundNo: '', projectId: '', deliveryUnit: '', status: '' }),
  page = ref(1),
  total = ref(0),
  rows = ref<ProductInbound[]>([]),
  loading = ref(false),
  error = ref('')
let sequence = 0
const statusStates = [
  { value: 'draft', label: '草稿' },
  { value: 'confirmed', label: '已确认' },
  { value: 'reversed', label: '已冲销' }
]
const statusParams = ref<Record<string, unknown>>({})
const statusRefreshKey = ref(0)
const statusRequest = computed(() => ({
  url: '/project/product-inbound/page',
  params: statusParams.value
}))
const load = async (target = page.value) => {
  const { status: _status, ...nonStatusFilters } = query
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    const result = await inboundPage({
      ...query,
      projectId: query.projectId || undefined,
      pageNo: target,
      pageSize: 10
    })
    if (current !== sequence) return
    rows.value = result.list || []
    total.value = result.total
    page.value = target
    statusParams.value = { ...nonStatusFilters, projectId: nonStatusFilters.projectId || undefined }
  } catch (e) {
    if (current === sequence)
      error.value = e instanceof Error ? e.message : '入库列表加载失败，请重试'
  } finally {
    if (current === sequence) loading.value = false
  }
}
const reset = () => {
  Object.assign(query, { inboundNo: '', projectId: '', deliveryUnit: '', status: '' })
  void load(1)
}
const detailVisible = ref(false),
  detailLoading = ref(false),
  detailError = ref(''),
  detail = ref<ProductInbound>()
let detailListScroll = 0
let detailSequence = 0
const closeDetail = async () => {
  detailSequence += 1
  detailLoading.value = false
  detailVisible.value = false
  await nextTick()
  window.scrollTo({ top: detailListScroll })
}
const openDetail = async (id: string) => {
  const currentDetail = ++detailSequence
  detailListScroll = window.scrollY
  detailVisible.value = true
  detail.value = undefined
  detailError.value = ''
  detailLoading.value = true
  await nextTick()
  window.scrollTo({ top: 0 })
  try {
    const result = await inboundGet(id)
    if (currentDetail === detailSequence) detail.value = result
  } catch (e) {
    if (currentDetail === detailSequence) detailError.value = e instanceof Error ? e.message : '详情加载失败，请关闭后重试'
  } finally {
    if (currentDetail === detailSequence) detailLoading.value = false
  }
}
const acting = ref(false)
const act = async (row: ProductInbound, action: 'confirm' | 'delete') => {
  if (acting.value || !can(action === 'delete' ? 'delete' : 'update')) return
  try {
    await showConfirmDialog({
      title: action === 'confirm' ? '确认入库' : '删除草稿',
      message: `${row.inboundNo}：${action === 'confirm' ? '确认后将增加库存，是否继续？' : '是否删除这张入库草稿？'}`
    })
  } catch {
    return
  }
  acting.value = true
  try {
    const result = action === 'confirm' ? await inboundConfirm(row.id) : await inboundDelete(row.id)
    if (result !== true) throw new Error('操作未成功')
    showSuccessToast('操作成功')
    statusRefreshKey.value += 1
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败，请重试'
  } finally {
    acting.value = false
  }
}
const reverseTarget = ref<ProductInbound>(),
  reason = ref(''),
  reverseConfirmVisible = ref(false),
  reversing = ref(false)
let inboundListScroll = 0
const openReverse = async (row: ProductInbound) => {
  inboundListScroll = window.scrollY
  reverseTarget.value = row
  reason.value = ''
  await nextTick()
  window.scrollTo({ top: 0 })
}
const closeReverse = async () => {
  if (reversing.value) return
  reverseTarget.value = undefined
  await nextTick()
  window.scrollTo({ top: inboundListScroll })
}
const requestReverse = () => {
  if (!reason.value.trim()) {
    showFailToast('请填写冲销原因')
    return
  }
  reverseConfirmVisible.value = true
}
const reverseClose = async (action: string) => {
  if (reversing.value) return false
  if (action !== 'confirm') return true
  if (!reason.value.trim()) {
    showFailToast('请填写冲销原因')
    return false
  }
  if (!reverseTarget.value || !can('update')) return false
  reversing.value = true
  try {
    if ((await inboundReverse(reverseTarget.value.id, reason.value.trim())) !== true)
      throw new Error('冲销未成功')
    reverseTarget.value = undefined
    showSuccessToast('入库已冲销')
    statusRefreshKey.value += 1
    await load()
    return true
  } catch (e) {
    showFailToast(e instanceof Error ? e.message : '冲销失败')
    return false
  } finally {
    reversing.value = false
  }
}
onMounted(() => void load())
</script>
