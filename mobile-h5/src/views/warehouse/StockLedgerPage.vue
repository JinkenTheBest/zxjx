<template>
  <main class="warehouse-page" :class="{ 'mobile-business-form-page': detailVisible }">
    <van-nav-bar :title="detailVisible ? '库存流水详情' : '库存台账'" left-arrow @click-left="detailVisible ? closeDetail() : goBack(router)" />
    <div v-show="!detailVisible" class="warehouse-content">
      <section class="warehouse-overview">
        <p class="warehouse-eyebrow">库存记录</p>
        <h1>库存台账</h1>
        <p class="warehouse-supporting">当前库存统一使用默认仓库；项目只记录业务用途。历史外协在外记录不代表仓库现存。</p>
      </section>
      <section class="warehouse-card warehouse-filter">
        <div class="warehouse-section-heading">
          <span class="warehouse-eyebrow">业务筛选</span>
          <h2>筛选条件</h2>
        </div>
        <ProjectSelectField v-model="query.projectId" />
        <MaterialSelectField v-model="query.materialId" />
        <label>
          业务类型
          <select
            v-model="query.bizType"
            @change="
              () => {
                query.bizId = ''
                query.ledgerId = ''
              }
            "
          >
            <option value="">全部</option>
            <option v-for="(label, key) in stockBusinessTypes" :key="key" :value="key">
              {{ label }}
            </option>
          </select>
        </label>
        <LedgerSelectField
          v-model="query.bizId"
          field="bizId"
          :project-id="query.projectId"
          :material-id="query.materialId"
          :biz-type="query.bizType"
          @business-change="
            (value) => {
              query.bizType = value
              query.ledgerId = ''
            }
          "
        />
        <LedgerSelectField
          v-model="query.ledgerId"
          field="ledgerId"
          :project-id="query.projectId"
          :material-id="query.materialId"
          :biz-type="query.bizType"
          :biz-id="query.bizId"
        />
        <label>
          开始日期
          <input v-model="startDate" type="date" />
        </label>
        <label>
          结束日期
          <input v-model="endDate" type="date" />
        </label>
        <div class="warehouse-actions">
          <van-button type="primary" :loading="loading" @click="load(1)">查询</van-button>
          <van-button @click="reset">重置</van-button>
        </div>
      </section>
      <p v-if="error" class="warehouse-error" role="alert">{{ error }}</p>
      <van-loading v-if="loading" vertical>加载中</van-loading>
      <van-empty v-else-if="!rows.length && !error" description="暂无库存流水" />
      <article v-for="row in rows" :key="row.id" class="warehouse-card">
        <div class="warehouse-record-heading">
          <div>
            <span class="warehouse-eyebrow">库存流水</span>
            <h3>{{ row.materialName || '物料名称未返回' }}</h3>
          </div>
          <span class="warehouse-status">{{ stockBusinessTypes[row.bizType] || row.bizType }}</span>
        </div>
        <p class="warehouse-meta">所属项目：{{ row.projectName || '未关联项目' }}</p>
        <p class="warehouse-meta">操作人：{{ operatorLabel(row) }}</p>
        <p class="warehouse-meta">
          {{ row.bizNo || row.bizDescription || '业务单号未返回' }}
          <br />
          {{ formatDisplayDateTime(row.createTime) }}
        </p>
        <div class="warehouse-grid">
          <div>
            <span>记录变动数量</span>
            <strong>{{ formatDisplayNumber(row.changeQty) }}</strong>
          </div>
          <div>
            <span>物料总现存（前） → 物料总现存（后）</span>
            <strong>{{ totalQty(row, 'beforeQty') }} → {{ totalQty(row, 'afterQty') }}</strong>
          </div>
          <div><span>物料总可用（前）</span><strong>{{ totalQty(row, 'beforeAvailableQty') }}</strong></div>
          <div><span>物料总可用（后）</span><strong>{{ totalQty(row, 'afterAvailableQty') }}</strong></div>
        </div>
        <div class="warehouse-actions">
          <van-button
            size="small"
            @click="openDetail(row)"
          >
            详情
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
    <section v-if="detailVisible && detail" class="warehouse-content warehouse-detail">
      <header class="warehouse-overview">
        <div class="warehouse-record-heading"><div><p class="warehouse-eyebrow">库存流水</p><h1>{{ detail.materialName || '名称未返回' }}</h1></div><span class="warehouse-status">{{ detail.reverseFlag ? '反向流水' : '原始流水' }}</span></div>
        <p class="warehouse-supporting">{{ stockBusinessTypes[detail.bizType] || detail.bizType }}</p>
      </header>
      <section class="warehouse-card">
        <h2>业务信息</h2>
        <van-cell title="物料" :value="detail.materialName || '名称未返回'" />
        <van-cell title="项目" :value="detail.projectName || '未关联项目'" />
        <van-cell title="业务类型" :value="stockBusinessTypes[detail.bizType] || detail.bizType" />
        <van-cell title="操作人" :value="operatorLabel(detail)" />
        <van-cell title="业务单据" :value="detail.bizNo || detail.bizDescription || '—'" />
      </section>
      <section class="warehouse-card">
        <h2>库存变动</h2>
        <van-cell title="物料总现存（前）" :value="totalQty(detail, 'beforeQty')" />
        <van-cell title="记录变动数量" :value="recordedQty(detail.changeQty)" />
        <van-cell title="物料总现存（后）" :value="totalQty(detail, 'afterQty')" />
        <van-cell title="物料总可用（前）" :value="totalQty(detail, 'beforeAvailableQty')" />
        <van-cell title="物料总可用（后）" :value="totalQty(detail, 'afterAvailableQty')" />
        <van-cell title="单价" :value="formatDisplayNumber(detail.unitPrice)" />
        <van-cell title="金额" :value="formatDisplayNumber(detail.amount)" />
      </section>
      <section class="warehouse-card">
        <h2>原始数量</h2>
        <van-cell title="数量口径" :value="scopeLabel(detail)" />
        <van-cell title="原口径现存（前）" :value="recordedQty(detail.beforeQty)" />
        <van-cell title="原口径现存（后）" :value="recordedQty(detail.afterQty)" />
        <van-cell title="原口径可用（前）" :value="recordedQty(detail.beforeAvailableQty)" />
        <van-cell title="原口径可用（后）" :value="recordedQty(detail.afterAvailableQty)" />
      </section>
      <details v-if="scopeSnapshot.rows.length || scopeSnapshot.error" class="warehouse-card">
        <summary>原始库存范围快照（{{ scopeSnapshot.rows.length }} 项）</summary>
        <template v-if="scopeSnapshot.error"><p class="warehouse-error" role="alert">{{ scopeSnapshot.error }}</p><pre style="white-space: pre-wrap; overflow-wrap: anywhere">{{ detail.scopeChanges }}</pre></template>
        <div v-for="(scope, index) in scopeSnapshot.rows" :key="index">
          <van-cell title="项目编号" :value="String(scope.projectId ?? '未关联项目')" />
          <van-cell title="原记录位置" :value="String(scope.warehouseCode || '未记录')" />
          <van-cell title="原记录数量（前 → 后）" :value="`${recordedQty(scope.beforeQty)} → ${recordedQty(scope.afterQty)}`" />
          <van-cell title="原记录可用（前 → 后）" :value="`${recordedQty(scope.beforeAvailableQty)} → ${recordedQty(scope.afterAvailableQty)}`" />
        </div>
      </details>
      <section class="warehouse-card">
        <h2>流水记录</h2>
        <van-cell title="记录关系" :value="detail.reverseFlag ? '反向流水' : '原始流水'" />
        <van-cell title="创建时间" :value="formatDisplayDateTime(detail.createTime)" />
        <van-button
          v-if="detail.reverseSourceId"
          block
          plain
          type="primary"
          :loading="sourceLoading"
          @click="openSource(detail.reverseSourceId)"
        >
          查看原始流水
        </van-button>
        <p v-if="sourceError" class="warehouse-error">{{ sourceError }}</p>
      </section>
    </section>
  </main>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import { goBack } from '@/router/goBack'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import MaterialSelectField from '@/components/MaterialSelectField.vue'
import { stockLedgerPage, stockBusinessTypes, type StockLedger } from '@/api/mobileWarehouse'
import LedgerSelectField from './LedgerSelectField.vue'
import './warehouse.css'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
const recordedQty = (value: unknown) => formatDisplayNumber(value, '未记录')
const operatorLabel = (row: StockLedger) => row.operatorName?.trim() || (row.creator?.trim() ? `人员编号 ${row.creator.trim()}` : '未记录')
const router = useRouter(),
  query = reactive({ projectId: '', materialId: '', bizType: '', bizId: '', ledgerId: '' }),
  startDate = ref(''),
  endDate = ref(''),
  rows = ref<StockLedger[]>([]),
  page = ref(1),
  total = ref(0),
  loading = ref(false),
  error = ref('')
let sequence = 0
const load = async (target = page.value) => {
  error.value = ''
  if (
    (startDate.value && !endDate.value) ||
    (!startDate.value && endDate.value) ||
    startDate.value > endDate.value
  ) {
    error.value = '请选择完整且正确的日期范围'
    return
  }
  const current = ++sequence
  loading.value = true
  try {
    const result = await stockLedgerPage({
      projectId: query.projectId || undefined,
      materialId: query.materialId || undefined,
      bizType: query.bizType || undefined,
      bizId: query.bizId || undefined,
      ledgerId: query.ledgerId || undefined,
      ...(startDate.value
        ? {
            'createTime[0]': `${startDate.value} 00:00:00`,
            'createTime[1]': `${endDate.value} 23:59:59`
          }
        : {}),
      pageNo: target,
      pageSize: 10
    })
    if (current !== sequence) return
    rows.value = result.list || []
    total.value = result.total
    page.value = target
  } catch (e) {
    if (current === sequence)
      error.value = e instanceof Error ? e.message : '库存流水加载失败，请重试'
  } finally {
    if (current === sequence) loading.value = false
  }
}
const reset = () => {
  Object.assign(query, { projectId: '', materialId: '', bizType: '', bizId: '', ledgerId: '' })
  startDate.value = ''
  endDate.value = ''
  void load(1)
}
const detail = ref<StockLedger>(),
  detailVisible = ref(false),
  sourceLoading = ref(false),
  sourceError = ref('')
const totalQty = (row: StockLedger, field: 'beforeQty' | 'afterQty' | 'beforeAvailableQty' | 'afterAvailableQty') => {
  const totals = { beforeQty: row.totalBeforeQty, afterQty: row.totalAfterQty, beforeAvailableQty: row.totalBeforeAvailableQty, afterAvailableQty: row.totalAfterAvailableQty }
  return recordedQty(totals[field] ?? (row.quantityScope === 'material' ? row[field] : undefined))
}
const scopeLabel = (row: StockLedger) => row.quantityScope === 'material' ? '物料总库存' : row.quantityScope === 'warehouse' ? '历史项目 / 仓库口径' : '未记录'
const scopeSnapshot = computed(() => {
  const raw = detail.value?.scopeChanges
  if (!raw) return { rows: [] as Record<string, unknown>[], error: '' }
  try {
    const rows: unknown = JSON.parse(raw)
    if (!Array.isArray(rows) || rows.some((row) => !row || typeof row !== 'object' || Array.isArray(row))) throw new Error('分仓快照格式无效')
    return { rows: rows as Record<string, unknown>[], error: '' }
  } catch {
    return { rows: [] as Record<string, unknown>[], error: '分仓快照格式异常，请核对原始记录。' }
  }
})
let detailListScroll = 0
let sourceSequence = 0
const openDetail = async (row: StockLedger) => {
  sourceSequence += 1
  sourceLoading.value = false
  detailListScroll = window.scrollY
  detail.value = row
  sourceError.value = ''
  detailVisible.value = true
  await nextTick()
  window.scrollTo({ top: 0 })
}
const closeDetail = async () => {
  sourceSequence += 1
  detailVisible.value = false
  await nextTick()
  window.scrollTo({ top: detailListScroll })
}
const openSource = async (id: string) => {
  const currentSource = ++sourceSequence
  sourceLoading.value = true
  sourceError.value = ''
  try {
    const result = await stockLedgerPage({ ledgerId: id, pageNo: 1, pageSize: 1 })
    if (currentSource !== sourceSequence) return
    if (!result.list?.length) throw new Error('未找到可访问的原始流水')
    detail.value = result.list[0]
  } catch (e) {
    if (currentSource === sourceSequence) sourceError.value = e instanceof Error ? e.message : '原始流水加载失败'
  } finally {
    if (currentSource === sourceSequence) sourceLoading.value = false
  }
}
watch(
  () => [query.projectId, query.materialId],
  () => {
    query.bizId = ''
    query.ledgerId = ''
  }
)
onMounted(() => void load())
</script>
