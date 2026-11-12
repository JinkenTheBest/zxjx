<template>
  <div class="warehouse-page">
    <header class="warehouse-hero" aria-labelledby="warehouse-page-title">
      <div>
        <p class="warehouse-eyebrow">WAREHOUSE ARCHIVE · 仓库档案</p>
        <div class="warehouse-hero__title">
          <span class="warehouse-hero__icon" aria-hidden="true"><Icon icon="ep:box" :size="25" /></span>
          <div><h1 id="warehouse-page-title">仓库档案</h1><small>维护仓库名称及可用状态。</small></div>
        </div>
      </div>
      <div class="warehouse-hero__actions">
        <el-button :disabled="loading || !!statusSavingId || !canBrowse" plain @click="handleSaved"><Icon class="mr-5px" icon="ep:refresh" />刷新</el-button>
        <el-button v-if="checkPermi(['project:warehouse:create'])" type="primary" @click="formRef?.open()"><Icon class="mr-5px" icon="ep:plus" />新增仓库</el-button>
      </div>
    </header>
    <ContentWrap class="warehouse-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="app-filter-heading"><div><span>FILTERS</span><h2>筛选仓库</h2></div><p>按仓库名称和状态查找档案</p></div>
      <el-form class="app-filter-form" :model="query" :inline="true" label-width="80px" @submit.prevent="handleQuery">
        <el-form-item label="仓库名称"><el-input v-model="query.name" maxlength="200" clearable placeholder="请输入仓库名称" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="仓库状态">
          <el-select v-model="query.status" clearable placeholder="全部状态">
            <el-option label="可用" :value="0" /><el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button v-if="canBrowse" type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button>
          <el-button :disabled="!canBrowse" @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>
    <ContentWrap class="warehouse-data-card" :body-style="{ padding: '0' }" :aria-busy="loading">
      <div class="warehouse-data-card__header">
        <div><span class="warehouse-eyebrow">WAREHOUSE LIST</span><h2>仓库档案列表</h2></div>
        <div v-if="!error && !loading" class="warehouse-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div>
      </div>
      <div v-if="statusError" class="warehouse-state" role="alert">
        <Icon icon="ep:warning" :size="24" /><div><strong>仓库状态操作提示</strong><p>{{ statusError }}</p></div>
      </div>
      <div v-if="error" class="warehouse-state" role="alert">
        <Icon icon="ep:warning" :size="24" /><div><strong>仓库列表暂时无法加载</strong><p>{{ error }}</p></div>
        <el-button :disabled="loading || !!statusSavingId || !canBrowse" plain type="primary" @click="handleSaved">重新加载</el-button>
      </div>
      <template v-else>
        <el-table v-loading="loading" class="warehouse-table" :data="list" empty-text="暂无仓库">
          <el-table-column label="仓库名称" prop="name" min-width="240" show-overflow-tooltip><template #default="{ row }"><strong class="warehouse-name">{{ row.name }}</strong></template></el-table-column>
          <el-table-column label="仓库状态" width="140"><template #default="{ row }"><el-tag :type="row.status === 0 ? 'success' : 'info'">{{ row.status === 0 ? '可用' : row.status === 1 ? '停用' : '未知状态' }}</el-tag></template></el-table-column>
          <el-table-column label="创建时间" min-width="190"><template #default="{ row }">{{ formatDisplayDateTime(row.createTime) }}</template></el-table-column>
          <el-table-column label="操作" width="230" align="center" :fixed="list.length ? 'right' : false">
            <template #default="{ row }">
              <el-button link type="primary" @click="openWarehouse(row)">进入仓库</el-button>
              <el-button v-if="checkPermi(['project:warehouse:update'])" link type="primary" @click="formRef?.open(String(row.id))">编辑</el-button>
              <el-button v-if="checkPermi(['project:warehouse:update'])" link :type="row.status === 0 ? 'danger' : 'primary'" :loading="statusSavingId === String(row.id)" :disabled="!!statusSavingId || loading || ![0, 1].includes(row.status)" @click="handleStatus(row)">{{ row.status === 0 ? '停用' : '启用' }}</el-button>
            </template>
          </el-table-column>
          <template #empty><div class="warehouse-empty"><span><Icon icon="ep:box" :size="30" /></span><strong>当前条件下暂无仓库</strong><p>可调整筛选条件，或由有权限的人员新增仓库档案。</p></div></template>
        </el-table>
        <div class="warehouse-pagination"><Pagination v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="getList" /></div>
      </template>
    </ContentWrap>
    <WarehouseForm ref="formRef" @success="handleSaved" />
  </div>
</template>

<script setup lang="ts">
import { ProjectWarehouseApi, WAREHOUSE_NAVIGATION_PERMISSIONS, normalizeWarehouseId, type ProjectWarehouseVO, type ProjectWarehousePageReqVO } from '@/api/project/warehouse'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { checkPermi } from '@/utils/permission'
import { usePermissionStore } from '@/store/modules/permission'
import WarehouseForm from './WarehouseForm.vue'
import { warehouseError } from './warehouseError'

defineOptions({ name: 'ProjectWarehouse' })
const router = useRouter()
const message = useMessage()
const permissionStore = usePermissionStore()
const formRef = ref<InstanceType<typeof WarehouseForm>>()
const canBrowse = computed(() => WAREHOUSE_NAVIGATION_PERMISSIONS.some(permission => checkPermi([permission])))
const query = reactive<ProjectWarehousePageReqVO>({ pageNo: 1, pageSize: 10, name: '', status: undefined })
const list = ref<ProjectWarehouseVO[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const statusError = ref('')
const statusSavingId = ref('')
let requestId = 0
const getList = async () => {
  const current = ++requestId
  error.value = ''
  loading.value = false
  if (!canBrowse.value) {
    error.value = '仓库列表加载失败：没有查看权限'
    return false
  }
  loading.value = true
  try {
    let data: { list: ProjectWarehouseVO[]; total: number }
    if (checkPermi(['project:warehouse:query'])) {
      data = await ProjectWarehouseApi.getWarehousePage({ ...query })
    } else {
      const warehouses = await ProjectWarehouseApi.getWarehouseNavigationList()
      const matches = warehouses.filter(warehouse =>
        (!query.name?.trim() || warehouse.name.includes(query.name.trim())) &&
        (query.status === undefined || warehouse.status === query.status))
      const start = (query.pageNo - 1) * query.pageSize
      data = { list: matches.slice(start, start + query.pageSize), total: matches.length }
    }
    if (current !== requestId) return false
    list.value = data.list
    total.value = data.total
    return true
  } catch (cause) {
    if (current === requestId) error.value = warehouseError('仓库列表加载失败', cause)
    return false
  } finally {
    if (current === requestId) loading.value = false
  }
}
const handleQuery = async () => { query.pageNo = 1; await getList() }
const resetQuery = () => { query.name = ''; query.status = undefined; return handleQuery() }
const openWarehouse = (warehouse: ProjectWarehouseVO) => router.push(`/project/warehouse/view/${warehouse.id}`)
const handleSaved = async () => {
  statusError.value = ''
  const [listResult, navigationResult] = await Promise.allSettled([getList(), permissionStore.refreshWarehouseNavigation()])
  const failures: string[] = []
  if (listResult.status === 'rejected') failures.push(warehouseError('仓库列表刷新失败', listResult.reason))
  else if (!listResult.value) failures.push(error.value || '仓库列表刷新失败：查询已变化，请重新加载')
  if (navigationResult.status === 'rejected') failures.push(warehouseError('仓库目录刷新失败', navigationResult.reason))
  else if (permissionStore.warehouseNavigationError) failures.push(permissionStore.warehouseNavigationError)
  statusError.value = failures.join('；')
  return failures.length === 0
}
const handleStatus = async (warehouse: ProjectWarehouseVO) => {
  if (statusSavingId.value || loading.value) return
  statusError.value = ''
  if (!checkPermi(['project:warehouse:update'])) {
    statusError.value = '仓库启停失败：没有操作权限'
    return
  }
  const id = normalizeWarehouseId(warehouse.id)
  if (!id || ![0, 1].includes(warehouse.status)) {
    statusError.value = warehouseError('仓库启停失败', new Error(!id ? '仓库启停失败：仓库标识无效' : '仓库启停失败：仓库当前状态未知'))
    return
  }
  const status = warehouse.status === 0 ? 1 : 0
  const action = status === 1 ? '停用' : '启用'
  statusSavingId.value = id
  try {
    try {
      await message.confirm(`确认${action}仓库“${warehouse.name}”？${status === 1 ? '库存清零且相关入库、领料单据全部处理完后才可停用，历史记录仍可查看。' : ''}`, `仓库${action}确认`)
    } catch (cause) {
      if (cause === 'cancel' || cause === 'close') return
      throw cause
    }
    if (!checkPermi(['project:warehouse:update'])) throw new Error('没有操作权限')
    const result = await ProjectWarehouseApi.updateWarehouseStatus({ id, status })
    if (result !== true) throw new Error('未确认保存结果')
    if (await handleSaved()) message.success(`仓库${action}成功`)
    else statusError.value = `仓库已${action}，但${statusError.value}；请刷新核对`
  } catch (cause) {
    statusError.value = warehouseError(`仓库${action}失败`, cause)
  } finally {
    statusSavingId.value = ''
  }
}
onMounted(getList)
</script>

<style scoped lang="scss">
.warehouse-page { min-width: 0; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.warehouse-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 16px; padding: 22px 24px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.warehouse-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.warehouse-eyebrow { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: 0.14em; }
.warehouse-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.warehouse-hero__icon { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-gold-700); background: var(--ui-gold-050); }
.warehouse-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -0.025em; }
.warehouse-hero small { display: block; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.warehouse-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 10px; }
.warehouse-filter-card, .warehouse-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.warehouse-data-card { overflow: hidden; }
.warehouse-data-card__header { display: flex; min-height: 88px; align-items: flex-end; justify-content: space-between; gap: 20px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); }
.warehouse-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.warehouse-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); }
.warehouse-result-count span, .warehouse-result-count small { color: var(--ui-text-secondary); font-size: 12px; }
.warehouse-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-size: 26px; font-variant-numeric: tabular-nums; }
.warehouse-state { display: flex; align-items: center; gap: 14px; margin: 18px 22px; padding: 16px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.warehouse-state > div { flex: 1; }
.warehouse-state strong { color: var(--ui-text); font-size: 14px; }
.warehouse-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.warehouse-table :deep(.el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.warehouse-table :deep(.el-table__row td.el-table__cell) { height: 48px; font-size: 13px; }
.warehouse-table :deep(.cell) { font-variant-numeric: tabular-nums; }
.warehouse-name { color: var(--ui-navy-800); font-weight: 700; }
.warehouse-empty { display: flex; min-height: 200px; flex-direction: column; align-items: center; justify-content: center; gap: 8px; line-height: 1.6; }
.warehouse-empty > span { display: flex; width: 58px; height: 58px; align-items: center; justify-content: center; margin-bottom: 4px; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); }
.warehouse-empty strong { color: var(--ui-navy-900); font-size: 14px; }
.warehouse-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.warehouse-pagination { display: flex; min-height: 68px; align-items: center; justify-content: flex-end; padding: 12px 20px; border-top: 1px solid var(--ui-border); }
.warehouse-pagination :deep(.pagination-container) { margin: 0; }
@media (max-width: 768px) {
  .warehouse-hero { align-items: flex-start; flex-direction: column; gap: 18px; padding: 20px; }
  .warehouse-hero h1 { font-size: 25px; }
  .warehouse-state { flex-wrap: wrap; }
  .warehouse-pagination { justify-content: flex-start; padding: 12px 8px; overflow-x: auto; }
}
</style>
