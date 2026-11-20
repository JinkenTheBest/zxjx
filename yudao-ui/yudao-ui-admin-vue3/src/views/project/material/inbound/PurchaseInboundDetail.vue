<template>
  <el-drawer v-model="visible" size="min(980px, 94vw)" @close="clear">
    <template #header><div class="inbound-drawer__header"><span>采购入库详情</span><strong>{{ detail?.inboundNo || '正在加载' }}</strong></div></template>
    <div v-loading="loading" class="inbound-detail">
      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" /><el-button v-if="error" @click="load">重新加载</el-button>
      <template v-if="detail">
        <el-alert v-if="detail.purchaseSourceVerified === false" title="采购来源明细已缺失或关联不一致。下方仅展示原入库单记录。" type="warning" show-icon :closable="false" />
        <div class="inbound-detail__summary"><article><span>入库状态</span><strong>{{ statuses[detail.status || ''] || detail.status }}</strong></article><article><span>入库日期</span><strong>{{ formatDisplayDate(detail.inboundDate) }}</strong></article><article><span>明细数量</span><strong>{{ detail.items.length }}</strong><small>条</small></article></div>
        <section class="inbound-detail__section"><header><Icon icon="ep:document" /><h3>入库基础信息</h3></header><dl class="inbound-detail-grid">
          <div><dt>入库单号</dt><dd>{{ detail.inboundNo }}</dd></div><div><dt>采购归属</dt><dd>{{ detail.ownerType === 'COMPANY' ? '公司采购' : `项目采购 · ${detail.projectName || '名称不可用'}` }}</dd></div>
          <div>
            <dt>来源采购单</dt>
            <dd>
              <el-button v-if="purchaseSourceId" class="purchase-inbound-source" link type="primary" @click="openPurchaseSource">
                {{ detail.planNo }}
              </el-button>
              <template v-else>{{ detail.planNo || '单号不可用' }}</template>
            </dd>
          </div>
          <div><dt>入库日期</dt><dd>{{ formatDisplayDate(detail.inboundDate) }}</dd></div>
          <div><dt>批次状态</dt><dd>{{ batchStatuses[detail.batchStatus || ''] }}</dd></div><div><dt>备注</dt><dd>{{ detail.remark || '—' }}</dd></div>
          <div><dt>确认人</dt><dd>{{ confirmationName }}</dd></div><div><dt>确认时间</dt><dd>{{ confirmationTime }}</dd></div>
        </dl></section>
        <section class="inbound-detail__section"><header><Icon icon="ep:list" /><h3>采购入库明细</h3></header><el-table :data="detail.items" row-key="planItemId" border size="small">
          <el-table-column type="index" label="序号" width="65" /><el-table-column prop="materialName" label="物料名称" min-width="180" show-overflow-tooltip />
          <el-table-column label="当前物料规格" min-width="140" show-overflow-tooltip><template #default="{ row }">{{ row.specModel || '—' }}</template></el-table-column><el-table-column prop="unit" label="单位" width="75" />
          <el-table-column label="入库仓库" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ row.warehouseName || '名称不可用' }}</template></el-table-column>
          <el-table-column label="数量" min-width="100"><template #default="{ row }">{{ formatDecimalDisplay(row.qty) }}</template></el-table-column><el-table-column label="原入库单价（元）" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ formatPurchasePrice(row.unitPrice) }}</template></el-table-column>
          <template v-if="detail.batchStatus === 'RECORDED'">
            <el-table-column label="批次确认规格" min-width="140" show-overflow-tooltip><template #default="{ row }">{{ row.batchSpecModel || '—' }}</template></el-table-column>
            <el-table-column label="批次原价（元）" min-width="190" show-overflow-tooltip><template #default="{ row }">{{ formatPurchasePrice(row.originalUnitPrice) }}</template></el-table-column>
            <el-table-column label="批次有效价（元）" min-width="190" show-overflow-tooltip><template #default="{ row }">{{ formatPurchasePrice(row.effectiveUnitPrice) }}</template></el-table-column>
            <el-table-column prop="priceVersion" label="价格版本" width="90" />
          </template>
        </el-table></section>
      </template>
    </div>
    <PlanApprovalDetailDialog v-if="visible && purchaseSourceId" ref="purchaseDetailRef" purchase-drawer />
    <template #footer>
      <el-button v-if="detail && printCustomerState === 'failed'" text @click="loadDetailPrintCustomer">客户名称加载失败，点击重试</el-button>
      <StockDocumentPrintButton v-if="detail" title="采购入库单" :document-no="detail.inboundNo" :status="statuses[detail.status || ''] || '状态未提供'" :disabled="loading || Boolean(error) || printCustomerState === 'loading'" :items="detail.items" :remark="detail.remark" :confirmed-by="confirmationName" :confirmed-at="confirmationTime" :fields="[
        { label: '采购归属', value: detail.ownerType === 'COMPANY' ? '公司' : detail.projectName },
        { label: '客户', value: printCustomerName },
        { label: '来源采购单', value: detail.planNo },
        { label: '入库日期', value: formatDisplayDate(detail.inboundDate) }
      ]" />
      <el-button v-if="detail?.status === 'draft' && canUpdate" type="primary" @click="edit">编辑草稿</el-button>
    </template>
  </el-drawer>
</template>
<script setup lang="ts">
import PlanApprovalDetailDialog from '@/views/project/planApproval/PlanApprovalDetailDialog.vue'
import StockDocumentPrintButton from '@/views/project/shared/StockDocumentPrintButton.vue'
import { PurchaseInboundApi, type PurchaseInbound } from '@/api/project/purchaseInbound'
import { normalizeWarehouseId } from '@/api/project/warehouse'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { checkPermi } from '@/utils/permission'
import { useInboundPrintCustomer } from './inboundPrintCustomer'
import { formatPurchasePrice } from './purchaseInboundDisplay'
const emit = defineEmits<{ edit: [id: string] }>()
const canUpdate = computed(() => checkPermi(['project:product-inbound:update']))
const statuses: Record<string, string> = { draft: '草稿', confirmed: '已确认', reversed: '已冲销' }
const batchStatuses: Record<string, string> = { NOT_CONFIRMED: '尚未确认入库', RECORDED: '已记录批次', NO_BATCH_RECORD: '原单无批次记录' }
const visible = ref(false)
const loading = ref(false)
const error = ref('')
const id = ref('')
const detail = ref<PurchaseInbound>()
const purchaseDetailRef = ref<InstanceType<typeof PlanApprovalDetailDialog>>()
const purchaseSourceId = computed(() => {
  const source = detail.value
  if (!checkPermi(['project:product-inbound:query']) || source?.purchaseSourceVerified !== true || !source.planNo?.trim()) return undefined
  return normalizeWarehouseId(source.planApprovalId)
})
const openPurchaseSource = () => {
  if (purchaseSourceId.value) void purchaseDetailRef.value?.open(purchaseSourceId.value)
}
const confirmationName = computed(() => {
  const row = detail.value
  if (!row || row.status === 'draft') return '—'
  return row.confirmUserName?.trim() || (row.confirmUserId == null ? '—' : '名称不可用')
})
const confirmationTime = computed(() => detail.value?.status === 'draft'
  ? '—'
  : formatDisplayDateTime(detail.value?.confirmTime, '—'))
const { printCustomerName, printCustomerState, loadPrintCustomer, clearPrintCustomer } = useInboundPrintCustomer()
const loadDetailPrintCustomer = () => {
  if (!detail.value) return
  void loadPrintCustomer(detail.value.ownerType === 'PROJECT' ? detail.value.projectId : undefined)
}
let sequence = 0
const load = async () => {
  const current = ++sequence
  clearPrintCustomer()
  loading.value = true
  error.value = ''
  detail.value = undefined
  try {
    const data = await PurchaseInboundApi.get(id.value)
    if (current !== sequence) return
    detail.value = data
    loadDetailPrintCustomer()
  }
  catch (cause) { if (current === sequence) { console.error('采购入库详情加载失败', cause); error.value = '采购入库详情加载失败：无法读取完整明细，请重试' } }
  finally { if (current === sequence) loading.value = false }
}
const open = async (value: string) => { detail.value = undefined; id.value = value; visible.value = true; await load() }
const clear = () => { sequence++; clearPrintCustomer(); detail.value = undefined; id.value = ''; loading.value = false; error.value = '' }
const edit = () => { emit('edit', id.value); visible.value = false }
const refreshIfOpen = async (value: string) => { if (visible.value && id.value === value) await load() }
defineExpose({ open, refreshIfOpen })
</script>
<style scoped>
.inbound-drawer__header { display: grid; gap: 4px; } .inbound-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; } .inbound-drawer__header strong { color: var(--ui-navy-950); font-size: 18px; }
.inbound-detail { display: grid; gap: 16px; } .inbound-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .inbound-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .inbound-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .inbound-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; } .inbound-detail__summary strong { color: var(--ui-navy-900); font-size: 20px; } .inbound-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.inbound-detail__section { min-width: 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .inbound-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); } h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.inbound-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; } .inbound-detail-grid > div { display: grid; grid-template-columns: 118px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); } dt, dd { margin: 0; overflow-wrap: anywhere; } dt { color: var(--ui-text-secondary); font-size: 12px; } dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.purchase-inbound-source { max-width: 100%; height: auto; font-weight: inherit; white-space: normal; text-align: left; }
@media (max-width: 767px) { .inbound-detail__summary, .inbound-detail-grid { grid-template-columns: 1fr; } }
</style>
