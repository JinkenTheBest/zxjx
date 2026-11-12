<template>
  <div class="warehouse-workbench" :aria-busy="loading">
    <header class="warehouse-hero">
      <div>
        <p class="warehouse-eyebrow">WAREHOUSE · 仓库工作台</p>
        <div class="warehouse-hero__title">
          <span class="warehouse-hero__icon"><Icon icon="ep:box" :size="25" /></span>
          <div><h1>{{ warehouse?.name || '仓库详情' }}</h1><p>查看本仓库存与业务记录，办理本仓入库和成品出库。</p></div>
          <el-tag v-if="warehouse" :type="warehouse.status === 0 ? 'success' : 'info'">{{ warehouse.status === 0 ? '可用' : '停用' }}</el-tag>
        </div>
      </div>
      <div class="warehouse-hero__actions"><el-button v-if="warehouse && canCreateCost" type="primary" @click="costFormRef?.open()">发起改价</el-button><el-button :disabled="loading" plain @click="loadWarehouse"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button></div>
    </header>
    <ContentWrap v-if="error" class="warehouse-state" role="alert">
      <strong>仓库详情暂时无法加载</strong><p>{{ error }}</p>
      <el-button :disabled="loading" type="primary" plain @click="loadWarehouse">重新加载</el-button>
    </ContentWrap>
    <ContentWrap v-else-if="loading" class="warehouse-state"><p role="status">正在加载仓库信息…</p></ContentWrap>
    <template v-else-if="warehouse">
      <ContentWrap class="warehouse-tabs" :body-style="{ padding: '0 20px' }">
        <el-tabs v-model="activeTab">
          <el-tab-pane v-if="canViewStock" label="物料列表" name="stock" />
          <el-tab-pane v-if="canViewInbound" label="入库" name="inbound" />
          <el-tab-pane v-if="canViewOutbound" label="成品出库" name="outbound" />
          <el-tab-pane v-if="canViewLedger" label="库存流水" name="ledger" />
          <el-tab-pane v-if="canViewCost" label="改价记录" name="cost" />
          <el-tab-pane label="领料出库" name="requisition-outbound" />
        </el-tabs>
      </ContentWrap>
      <WarehouseStock v-if="activeTab === 'stock' && canViewStock" :key="`stock-${warehouse.id}`" :warehouse-id="String(warehouse.id)" @view-cost="viewCost" />
      <ProductInbound v-else-if="activeTab === 'inbound' && canViewInbound" :key="`inbound-${warehouse.id}`" :warehouse-id="String(warehouse.id)" embedded />
      <ProductOutbound v-else-if="activeTab === 'outbound' && canViewOutbound" :key="`outbound-${warehouse.id}`" :warehouse-id="String(warehouse.id)" embedded />
      <WarehouseLedger v-else-if="activeTab === 'ledger' && canViewLedger" :key="`ledger-${warehouse.id}`" :warehouse-id="String(warehouse.id)" />
      <StockCostAdjustment v-else-if="activeTab === 'cost' && canViewCost" ref="costRecordsRef" :key="`cost-${warehouse.id}-${costRefresh}`" :warehouse-id="String(warehouse.id)" embedded />
      <MaterialRequisitionOutbound v-else-if="activeTab === 'requisition-outbound'" :key="`requisition-${warehouse.id}`" :warehouse-id="String(warehouse.id)" />
      <ContentWrap v-else class="warehouse-state"><p>当前没有可查看的仓库业务权限。</p></ContentWrap>
      <StockCostAdjustmentForm v-if="canCreateCost" ref="costFormRef" :warehouse-id="String(warehouse.id)" @success="costSaved" @deleted="costSaved" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { ProjectWarehouseApi, WAREHOUSE_NAVIGATION_PERMISSIONS, normalizeWarehouseId, type ProjectWarehouseVO } from '@/api/project/warehouse'
import { checkPermi } from '@/utils/permission'
import { usePermissionStore } from '@/store/modules/permission'
import ProductInbound from '@/views/project/material/inbound/index.vue'
import ProductOutbound from '@/views/project/productOutbound/index.vue'
import WarehouseStock from './WarehouseStock.vue'
import WarehouseLedger from './WarehouseLedger.vue'
import MaterialRequisitionOutbound from './MaterialRequisitionOutbound.vue'
import { warehouseError } from './warehouseError'
import StockCostAdjustment from '@/views/project/stockCostAdjustment/index.vue'
import StockCostAdjustmentForm from '@/views/project/stockCostAdjustment/StockCostAdjustmentForm.vue'

defineOptions({ name: 'ProjectWarehouseDetail' })
const route = useRoute()
const routeWarehouseId = computed(() => (route.meta.query as Record<string, unknown> | undefined)?.warehouseId ?? route.params.warehouseId)
const permissionStore = usePermissionStore()
const warehouse = ref<ProjectWarehouseVO>()
const loading = ref(false)
const error = ref('')
const activeTab = ref('')
const costFormRef = ref<InstanceType<typeof StockCostAdjustmentForm>>()
const costRecordsRef = ref<InstanceType<typeof StockCostAdjustment>>()
const costRefresh = ref(0)
const canCreateCost = computed(() => checkPermi(['project:stock-cost-adjustment:create']))
const canViewCost = computed(() => checkPermi(['project:stock-cost-adjustment:query']))
const costSaved = () => { costRefresh.value++; if (canViewCost.value) activeTab.value = 'cost' }
const viewCost = async (id: string) => {
  if (!warehouse.value || !canViewCost.value) return
  const warehouseId = warehouse.value.id
  activeTab.value = 'cost'
  await nextTick()
  if (warehouse.value?.id === warehouseId && canViewCost.value) void costRecordsRef.value?.openDetail(id)
}
const canViewStock = computed(() => checkPermi([
  'project:warehouse:query', 'project:material:query',
  'project:product-inbound:create', 'project:product-inbound:update',
  'project:material-requisition:create', 'project:material-requisition:update',
  'project:product-outbound:create', 'project:product-outbound:update'
]))
const canViewInbound = computed(() => checkPermi(['project:product-inbound:query', 'project:product-inbound:create', 'project:product-inbound:update']))
const canViewOutbound = computed(() => checkPermi(['project:product-outbound:query', 'project:product-outbound:create', 'project:product-outbound:update']))
// 流水沿已授权菜单可达性，不凭仓库档案权限授予业务查看入口。
const canViewLedger = computed(() => {
  const containsLedger = (routes: AppRouteRecordRaw[]): boolean => routes.some(item =>
    item.name === 'ProjectStockLedger' || !!(item.children && containsLedger(item.children)))
  return checkPermi(['project:stock-ledger:query']) && containsLedger(permissionStore.getRouters)
})
let requestId = 0
const loadWarehouse = async () => {
  const current = ++requestId
  warehouse.value = undefined
  error.value = ''
  loading.value = false
  if (!checkPermi(WAREHOUSE_NAVIGATION_PERMISSIONS)) {
    error.value = '仓库详情加载失败：没有查看权限'
    return
  }
  const rawId = routeWarehouseId.value
  if (typeof rawId !== 'string' || !normalizeWarehouseId(rawId)) {
    error.value = '仓库详情加载失败：仓库参数无效，请从仓库菜单重新进入'
    return
  }
  loading.value = true
  try {
    const data = await ProjectWarehouseApi.getWarehouse(rawId)
    if (current !== requestId) return
    if (!data || normalizeWarehouseId(data.id) !== rawId) throw new Error('仓库详情响应与当前仓库不一致')
    warehouse.value = { ...data, id: rawId }
    const tabs = [canViewStock.value && 'stock', canViewInbound.value && 'inbound', canViewOutbound.value && 'outbound', canViewLedger.value && 'ledger', canViewCost.value && 'cost', 'requisition-outbound'].filter(Boolean)
    if (!tabs.includes(activeTab.value)) activeTab.value = String(tabs[0] || '')
  } catch (cause) {
    if (current === requestId) error.value = warehouseError('仓库详情加载失败', cause)
  } finally {
    if (current === requestId) loading.value = false
  }
}
watch(routeWarehouseId, loadWarehouse, { immediate: true })
onBeforeUnmount(() => { requestId++ })
</script>

<style scoped lang="scss">
.warehouse-workbench { min-width: 0; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.warehouse-hero { position: relative; display: flex; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 16px; padding: 22px 24px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.warehouse-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; border-radius: var(--ui-radius-lg) 0 0 var(--ui-radius-lg); background: var(--ui-navy-900); content: ''; }
.warehouse-hero__actions { display: flex; flex-wrap: wrap; gap: 8px; }
.warehouse-eyebrow { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.warehouse-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.warehouse-hero__icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-gold-700); background: var(--ui-gold-050); }
.warehouse-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; overflow-wrap: anywhere; }
.warehouse-hero p:not(.warehouse-eyebrow) { margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.warehouse-tabs { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); }
.warehouse-tabs :deep(.el-tabs__header) { margin: 0; }
.warehouse-tabs :deep(.el-tabs__nav-wrap::after) { height: 0; }
.warehouse-state { padding: 12px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-text-secondary); }
.warehouse-state[role='alert'] { border-left: 4px solid var(--ui-danger); }
@media (max-width: 768px) { .warehouse-hero { align-items: flex-start; flex-direction: column; padding: 20px; } .warehouse-hero h1 { font-size: 25px; } .warehouse-hero__title { flex-wrap: wrap; } }
</style>
