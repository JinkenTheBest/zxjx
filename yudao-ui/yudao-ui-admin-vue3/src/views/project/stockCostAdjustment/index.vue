<template>
  <div class="stock-cost-page" :class="{ 'stock-cost-page--embedded': embedded }">
    <header v-if="!embedded" class="stock-cost-hero"><div><p>STOCK COST · 库存成本调整</p><h1>成本调整</h1><span>供应发起、仓库核对、财务入账，保留原入库与每次调价依据。</span></div><div><el-button v-if="canConfigureProcess" plain @click="processSettingsRef?.open()"><Icon class="mr-5px" icon="ep:setting" />审批流程设置</el-button><el-button :disabled="loading || !canQuery" @click="load">刷新</el-button><el-button v-if="canCreate" type="primary" @click="formRef?.open()">新建成本调整</el-button></div></header>
    <ContentWrap>
      <el-form inline :model="query" @submit.prevent="search">
        <el-form-item label="调整单号"><el-input v-model="query.adjustmentNo" clearable maxlength="100" placeholder="输入调整单号" /></el-form-item>
        <el-form-item label="原入库单号"><el-input v-model="query.sourceDocumentNo" clearable maxlength="100" placeholder="输入入库单号" /></el-form-item>
        <el-form-item label="存货名称"><el-input v-model="query.materialName" clearable maxlength="100" placeholder="输入存货名称" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" class="!w-150px"><el-option v-for="(name, value) in statuses" :key="value" :value="value" :label="name" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" :disabled="!canQuery" @click="search">搜索</el-button><el-button @click="reset">重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap :body-style="{ padding: embedded ? '20px 22px' : '10px' }">
      <div class="stock-cost-section-title"><div><h2>{{ embedded ? '本仓改价记录' : '调整记录' }}</h2><span>只有已入账的改价生效；调价不改变库存数量，待审批和拒绝记录均保留。</span></div><el-button v-if="embedded" :disabled="loading || !canQuery" @click="load">刷新记录</el-button></div>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon><el-button link @click="load">重新加载</el-button></el-alert>
      <el-table v-else v-loading="loading" :data="list" class="stock-cost-records" empty-text="暂无成本调整记录">
        <el-table-column v-if="!embedded" label="调整单号" prop="adjustmentNo" min-width="170" show-overflow-tooltip />
        <el-table-column label="原入库单号" prop="sourceDocumentNo" :min-width="embedded ? 165 : 150" show-overflow-tooltip />
        <el-table-column v-if="!embedded" label="仓库" prop="warehouseName" min-width="110" show-overflow-tooltip />
        <el-table-column v-if="embedded" label="物料 / 规格" min-width="165"><template #default="{ row }"><strong class="stock-cost-records__material" :title="row.materialName">{{ row.materialName }}</strong><small class="stock-cost-records__spec" :title="row.specModel || undefined">{{ row.specModel || '规格未记录' }}</small></template></el-table-column>
        <el-table-column v-if="!embedded" label="存货名称" prop="materialName" min-width="130" show-overflow-tooltip />
        <el-table-column v-if="!embedded" label="规格型号" prop="specModel" min-width="100" show-overflow-tooltip />
        <el-table-column v-if="embedded" label="单价变动（元）" min-width="310"><template #default="{ row }">
          <div class="stock-cost-records__prices"><div><small>调整前</small><span class="price-before" :title="formatCostPrice(row.beforeUnitPrice ?? row.checkedUnitPrice)">{{ formatCostPrice(row.beforeUnitPrice ?? row.checkedUnitPrice) }}</span></div><span class="stock-cost-records__arrow">→</span><div><small>{{ row.status === 'posted' ? '入账单价' : '申请有效单价' }}</small><span class="price-after" :title="formatTargetUnitPrice(row)">{{ formatTargetUnitPrice(row) }}</span></div></div>
        </template></el-table-column>
        <el-table-column v-if="!embedded" label="原入库单价" min-width="150" align="right"><template #default="{ row }"><span class="price-before">{{ formatCostPrice(row.originalUnitPrice) }}</span></template></el-table-column>
        <el-table-column v-if="!embedded" label="正式有效单价" min-width="145" align="right" show-overflow-tooltip><template #default="{ row }"><span class="price-after">{{ formatTargetUnitPrice(row) }}</span></template></el-table-column>
        <el-table-column label="调价差额" min-width="130" align="right"><template #default="{ row }">{{ formatCostAmount(row.differenceAmount) }}</template></el-table-column>
        <el-table-column label="状态" width="115"><template #default="{ row }"><el-tag :type="row.status === 'posted' ? 'success' : row.status === 'rejected' ? 'danger' : 'info'">{{ statuses[row.status] }}</el-tag></template></el-table-column>
        <el-table-column label="申请人" prop="applicantName" min-width="100" show-overflow-tooltip />
        <el-table-column v-if="!embedded" label="创建时间" min-width="160"><template #default="{ row }">{{ formatDisplayDateTime(row.createTime) }}</template></el-table-column>
        <el-table-column v-if="embedded" label="创建 / 入账时间" width="210"><template #default="{ row }"><div class="stock-cost-records__time"><span>创建</span><time>{{ formatDisplayDateTime(row.createTime) }}</time></div><div class="stock-cost-records__time"><span>入账</span><time>{{ row.status === 'posted' ? formatDisplayDateTime(row.financeTime) : '尚未生效' }}</time></div></template></el-table-column>
        <el-table-column label="操作" :width="embedded ? 145 : 160" fixed="right"><template #default="{ row }"><el-button v-if="canQuery" link type="primary" @click="openDetail(row.id)">详情</el-button><el-button v-if="canQuery && row.status === 'draft' && (has('update') || has('submit'))" link type="primary" @click="formRef?.open(row.id)">办理草稿</el-button></template></el-table-column>
      </el-table>
      <Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="load" />
    </ContentWrap>
    <StockCostAdjustmentForm ref="formRef" :warehouse-id="warehouseId" @success="saved" @deleted="deleted" />
    <ApprovalProcessSettings ref="processSettingsRef" object-code="project_stock_cost_adjustment" object-name="成本调整" />
    <el-drawer v-model="detailOpen" class="stock-cost-drawer" title="成本调整详情" size="min(1240px, 96vw)" @closed="closeDetail">
      <div v-loading="detailLoading"><el-alert v-if="detailError" :title="detailError" type="error" :closable="false" show-icon><el-button link @click="openDetail(selectedId)">重新加载</el-button></el-alert><StockCostAdjustmentDetail v-else-if="detail" :detail="detail" :active="detailOpen" @completed="completed" /></div>
    </el-drawer>
  </div>
</template>
<script setup lang="ts">
import { ProjectStockCostAdjustmentApi, type StockCostAdjustmentSummary, type StockCostAdjustmentStatus, type StockCostAdjustmentDetail as StockCostAdjustmentDetailData } from '@/api/project/stockCostAdjustment'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatCostPrice, formatCostAmount, formatTargetUnitPrice, stockCostError } from './stockCostAdjustmentDisplay'
import StockCostAdjustmentForm from './StockCostAdjustmentForm.vue'
import StockCostAdjustmentDetail from './StockCostAdjustmentDetail.vue'
import ApprovalProcessSettings from '@/views/project/shared/ApprovalProcessSettings.vue'
defineOptions({ name: 'ProjectStockCostAdjustment' })
const props = withDefaults(defineProps<{ warehouseId?: string; embedded?: boolean }>(), { embedded: false })
const formRef = ref<InstanceType<typeof StockCostAdjustmentForm>>()
const processSettingsRef = ref<InstanceType<typeof ApprovalProcessSettings>>()
const canConfigureProcess = computed(() => checkPermi(['project:object-def:create', 'project:object-def:update']))
const query = reactive<{ pageNo: number; pageSize: number; adjustmentNo: string; sourceDocumentNo: string; materialName: string; status: StockCostAdjustmentStatus | '' }>({ pageNo: 1, pageSize: 10, adjustmentNo: '', sourceDocumentNo: '', materialName: '', status: '' })
const statuses: Record<string, string> = { draft: '草稿', warehouse_pending: '待仓库核对', finance_pending: '待财务审核', posted: '已入账', rejected: '已拒绝' }
const list = ref<StockCostAdjustmentSummary[]>([]), total = ref(0), loading = ref(false), error = ref('')
const detail = ref<StockCostAdjustmentDetailData>(), detailOpen = ref(false), detailLoading = ref(false), detailError = ref(''), selectedId = ref('')
const has = (action: string) => checkPermi([`project:stock-cost-adjustment:${action}`])
const canQuery = computed(() => has('query')), canCreate = computed(() => has('create'))
let listGeneration = 0, detailGeneration = 0
const load = async () => {
  const current = ++listGeneration
  error.value = ''; list.value = []; total.value = 0
  if (!canQuery.value) { loading.value = false; error.value = '成本调整列表加载失败：没有查询权限'; return }
  loading.value = true
  try {
    if (props.embedded && !props.warehouseId) throw new Error('库存成本调整失败：缺少当前仓库')
    const page = await ProjectStockCostAdjustmentApi.getPage({ ...query, warehouseId: props.warehouseId, status: query.status || undefined })
    if (current !== listGeneration || !canQuery.value) return
    list.value = page.list; total.value = page.total
  } catch (cause) { if (current === listGeneration) error.value = stockCostError('成本调整列表加载失败', cause) }
  finally { if (current === listGeneration) loading.value = false }
}
const search = () => { query.pageNo = 1; return load() }
const reset = () => { Object.assign(query, { adjustmentNo: '', sourceDocumentNo: '', materialName: '', status: '' }); return search() }
const openDetail = async (id: string) => {
  const current = ++detailGeneration
  detail.value = undefined; detailError.value = ''; selectedId.value = id; detailOpen.value = true
  if (!canQuery.value) { detailLoading.value = false; detailError.value = '成本调整详情加载失败：没有查询权限'; return }
  detailLoading.value = true
  try {
    const result = await ProjectStockCostAdjustmentApi.getDetail(id)
    if (current !== detailGeneration || !detailOpen.value || !canQuery.value) return
    if (props.warehouseId && result.warehouseId !== props.warehouseId) throw new Error('库存成本调整失败：改价详情不属于当前仓库')
    detail.value = result
  } catch (cause) { if (current === detailGeneration) detailError.value = stockCostError('成本调整详情加载失败', cause) }
  finally { if (current === detailGeneration) detailLoading.value = false }
}
const closeDetail = () => { detailGeneration++; detailOpen.value = false; detail.value = undefined; detailLoading.value = false }
const completed = async () => { await Promise.all([load(), ...(detailOpen.value && selectedId.value ? [openDetail(selectedId.value)] : [])]) }
const saved = async (id: string) => { await Promise.all([load(), ...(detailOpen.value && selectedId.value === id ? [openDetail(id)] : [])]) }
const deleted = async (id: string) => { if (selectedId.value === id) closeDetail(); await load() }
watch(canQuery, () => { listGeneration++; detailGeneration++; list.value = []; total.value = 0; detail.value = undefined; loading.value = false; detailLoading.value = false; if (!canQuery.value) { error.value = '成本调整查询权限已变化，请重新核对'; detailError.value = error.value } }, { flush: 'sync' })
onMounted(load)
watch(() => props.warehouseId, () => { closeDetail(); query.pageNo = 1; void load() }, { flush: 'sync' })
onBeforeUnmount(() => { listGeneration++; detailGeneration++ })
defineExpose({ openDetail })
</script>
<style scoped>
:global(.stock-cost-drawer .el-drawer__header) { margin-bottom: 0; padding: 20px 28px; border-bottom: 1px solid var(--ui-border); background: var(--ui-surface); color: var(--ui-navy-900); }
:global(.stock-cost-drawer .el-drawer__body) { padding: 24px 28px; background: var(--ui-canvas); }
.price-before { color: var(--ui-blue-600); font-weight: 600; }
.price-after { color: var(--ui-danger); font-weight: 600; }
.stock-cost-page { display: grid; gap: 16px; }.stock-cost-hero { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding: 24px; background: var(--ui-surface); border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); }
.stock-cost-hero p { color: var(--ui-gold-700); font-size: 11px; letter-spacing: .12em; margin: 0 0 8px; }.stock-cost-hero h1 { margin: 0 0 8px; color: var(--ui-navy-900); font-size: 26px; }.stock-cost-hero span, .stock-cost-section-title span { color: var(--ui-text-secondary); font-size: 13px; }
.stock-cost-section-title { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 16px; }.stock-cost-section-title h2 { margin: 0; color: var(--ui-navy-900); font-size: 17px; }
.stock-cost-page--embedded { min-width: 0; gap: 4px; }
.stock-cost-page--embedded .stock-cost-section-title h2 { margin-bottom: 6px; }
.stock-cost-page--embedded .stock-cost-records { font-size: 14px; }
.stock-cost-page--embedded .stock-cost-records :deep(.cell) { padding-right: 16px; padding-left: 16px; }
.stock-cost-records__material, .stock-cost-records__spec { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.stock-cost-records__material { font-weight: 500; color: var(--ui-navy-900); }
.stock-cost-records__spec { margin-top: 4px; font-size: 12px; color: var(--ui-text-secondary); }
.stock-cost-records__prices { display: grid; grid-template-columns: minmax(0, 1fr) 18px minmax(0, 1fr); gap: 10px; align-items: center; font-variant-numeric: tabular-nums; }
.stock-cost-records__prices small { display: block; margin-bottom: 4px; color: var(--ui-text-secondary); font-size: 12px; }
.stock-cost-records__prices .price-before, .stock-cost-records__prices .price-after { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.stock-cost-records__arrow { padding-top: 18px; color: var(--ui-text-secondary); }
.stock-cost-records__time { display: flex; gap: 8px; font-size: 12px; white-space: nowrap; line-height: 22px; font-variant-numeric: tabular-nums; }
.stock-cost-records__time > span { color: var(--ui-text-secondary); }
@media (max-width: 760px) { .stock-cost-hero, .stock-cost-section-title { align-items: flex-start; flex-direction: column; } }
</style>


