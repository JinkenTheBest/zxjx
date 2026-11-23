<template>
  <div class="material-page" aria-labelledby="material-page-title">
    <header class="material-hero">
      <div class="material-hero__copy">
        <p>MATERIAL MASTER · 库存基础</p>
        <div class="material-hero__title">
          <span aria-hidden="true"><Icon icon="ep:box" :size="25" /></span>
          <div>
            <h1 id="material-page-title">物料档案</h1>
            <small>统一维护物料身份、库存边界、计价基准和预警等级，为领料与库存流水提供真实来源。</small>
          </div>
        </div>
      </div>
      <div class="material-hero__actions">
        <div class="material-hero__context"><span>数值口径</span><strong>库存 4 位 / 单价 2 位</strong></div>
        <el-button v-hasPermi="['project:material:create']" type="primary" @click="openForm('create')"><Icon class="mr-5px" icon="ep:plus" />新增物料</el-button>
      </div>
      <div class="material-hero__trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>

    <ContentWrap class="material-filter-card" :body-style="{ padding: '20px 22px 5px' }">
      <div class="material-section-heading"><div><span>FILTERS</span><h2>筛选物料档案</h2></div><p>按编码、名称、规格、预警等级和档案状态定位</p></div>
      <el-form ref="queryFormRef" class="material-filter-form -mb-15px" :inline="true" :model="queryParams" label-width="80px" @submit.prevent>
        <el-form-item label="物料编码" prop="materialCode"><el-input v-model="queryParams.materialCode" class="!w-220px" clearable placeholder="请输入物料编码" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="物料名称" prop="materialName"><el-input v-model="queryParams.materialName" class="!w-220px" clearable placeholder="请输入物料名称" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="规格型号" prop="specModel"><el-input v-model="queryParams.specModel" class="!w-200px" clearable placeholder="请输入规格型号" @keyup.enter="handleQuery" /></el-form-item>
        <el-form-item label="预警等级" prop="warningLevel"><el-select v-model="queryParams.warningLevel" class="!w-145px" clearable placeholder="全部等级"><el-option label="高" value="high" /><el-option label="中" value="medium" /><el-option label="低" value="low" /></el-select></el-form-item>
        <el-form-item label="档案状态" prop="status"><el-select v-model="queryParams.status" class="!w-145px" clearable placeholder="全部状态"><el-option label="启用" :value="0" /><el-option label="停用" :value="1" /></el-select></el-form-item>
        <el-form-item class="material-filter-form__actions"><el-button type="primary" @click="handleQuery"><Icon class="mr-5px" icon="ep:search" />搜索</el-button><el-button @click="resetQuery"><Icon class="mr-5px" icon="ep:refresh" />重置</el-button></el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap class="material-data-card" :body-style="{ padding: '0' }">
      <div class="material-data-card__header"><div><span>INVENTORY CATALOG</span><h2>物料档案列表</h2><p>当前库存、可用库存和安全库存并列呈现，便于识别风险。</p></div><div class="material-result-count" aria-live="polite"><span>筛选结果</span><strong>{{ total }}</strong><small>条</small></div></div>
      <section v-if="errorMessage" class="material-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>物料档案暂时无法加载</strong><p>{{ errorMessage }}</p></div><el-button plain type="primary" @click="getList">重新加载</el-button></section>
      <section v-if="actionErrorMessage" class="material-state material-state--warning" role="alert"><span><Icon icon="ep:circle-close" :size="26" /></span><div><strong>物料操作未完成</strong><p>{{ actionErrorMessage }}</p></div><el-button v-if="deleteRetryRow" plain type="primary" @click="retryDelete">重试删除</el-button></section>
      <div v-if="!errorMessage || list.length" class="material-table-shell">
        <el-table v-loading="loading" class="material-table" :data="list">
          <el-table-column label="物料编码" min-width="150" prop="materialCode" show-overflow-tooltip />
          <el-table-column label="物料名称" min-width="180" prop="materialName" show-overflow-tooltip />
          <el-table-column label="规格型号" min-width="155" prop="specModel" show-overflow-tooltip />
          <el-table-column align="center" label="单位" prop="unit" width="82" />
          <el-table-column align="right" label="当前库存" prop="currentStock" width="120"><template #default="{ row }"><strong class="material-number">{{ formatDecimalDisplay(row.currentStock, '-') }}</strong></template></el-table-column>
          <el-table-column align="right" label="可用库存" prop="availableStock" width="120"><template #default="{ row }"><strong class="material-number">{{ formatDecimalDisplay(row.availableStock, '-') }}</strong></template></el-table-column>
          <el-table-column align="right" label="安全库存" prop="safeStock" width="120"><template #default="{ row }"><span class="material-number">{{ formatDecimalDisplay(row.safeStock, '-') }}</span></template></el-table-column>
          <el-table-column align="center" label="预警" prop="warningLevel" width="92"><template #default="{ row }"><el-tag :type="getWarningMeta(row.warningLevel).type" effect="light">{{ getWarningMeta(row.warningLevel).label }}</el-tag></template></el-table-column>
          <el-table-column align="center" label="状态" prop="status" width="88"><template #default="{ row }"><el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light">{{ getMaterialStatusLabel(row.status) }}</el-tag></template></el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="188"><template #default="{ row }"><el-button link type="primary" @click="openDetail(row.id)">详情</el-button><el-button v-hasPermi="['project:material:update']" link type="primary" @click="openForm('update', row.id)">编辑</el-button><el-button v-hasPermi="['project:material:delete']" :disabled="deleteLoading" :loading="deleteLoadingId === String(row.id)" link type="danger" @click="handleDelete(row)">删除</el-button></template></el-table-column>
          <template #empty><div class="material-empty"><span><Icon icon="ep:box" :size="30" /></span><strong>当前没有匹配的物料档案</strong><p>调整筛选条件，或新建物料档案。</p></div></template>
        </el-table>
      </div>
      <div class="material-pagination"><span>共 {{ total }} 条物料档案</span><Pagination v-model:limit="queryParams.pageSize" v-model:page="queryParams.pageNo" :total="total" @pagination="getList" /></div>
    </ContentWrap>

    <el-drawer v-model="detailDrawerVisible" class="material-drawer" destroy-on-close size="min(700px, 100%)" @closed="clearDetail">
      <template #header><div class="material-drawer__header"><span>物料档案详情</span><strong>{{ detail?.materialName || '正在加载' }}</strong></div></template>
      <div v-loading="detailLoading" class="material-detail">
        <section v-if="detailErrorMessage" class="material-state" role="alert"><span><Icon icon="ep:warning" :size="26" /></span><div><strong>物料详情暂时无法加载</strong><p>{{ detailErrorMessage }}</p></div><el-button plain type="primary" @click="retryDetail">重试加载</el-button></section>
        <template v-if="detail">
          <div class="material-detail__summary">
            <article><span>当前库存</span><strong>{{ formatDecimalDisplay(detail.currentStock, '-') }}</strong><small>{{ detail.unit }}</small></article>
            <article><span>可用库存</span><strong>{{ formatDecimalDisplay(detail.availableStock, '-') }}</strong><small>安全库存 {{ formatDecimalDisplay(detail.safeStock, '-') }}</small></article>
            <article><span>有效参考单价</span><strong>{{ formatTaxMoney(detail.netReferencePrice ?? detail.referencePrice) }}</strong><small>元</small></article>
          </div>
          <section class="material-detail__section"><header><Icon icon="ep:document" /><h3>物料基础信息</h3></header><dl class="material-detail-grid"><div><dt>物料编码</dt><dd>{{ detail.materialCode }}</dd></div><div><dt>物料名称</dt><dd>{{ detail.materialName }}</dd></div><div><dt>规格型号</dt><dd>{{ detail.specModel || '-' }}</dd></div><div><dt>计量单位</dt><dd>{{ detail.unit }}</dd></div><div><dt>档案状态</dt><dd>{{ getMaterialStatusLabel(detail.status) }}</dd></div><div><dt>最大库存</dt><dd>{{ formatDecimalDisplay(detail.maxStock, '-') }}</dd></div><div><dt>预警等级</dt><dd>{{ getWarningMeta(detail.warningLevel).label }}</dd></div></dl></section>
          <section class="material-detail__section">
            <header><Icon icon="ep:coin" /><h3>参考价税</h3></header>
            <dl class="material-detail-grid">
              <div><dt>含税参考单价（元）</dt><dd>{{ formatTaxMoney(detail.referencePrice) }}</dd></div>
              <div><dt>税率</dt><dd>{{ detail.taxRate == null ? '—' : `${formatTaxMoney(detail.taxRate)}%` }}</dd></div>
              <div><dt>去税参考单价（元）</dt><dd>{{ formatTaxMoney(detail.netReferencePrice) }}</dd></div>
            </dl>
          </section>
          <section class="material-detail__section"><header><Icon icon="ep:collection-tag" /><h3>自定义字段</h3></header><CustomFieldsEditor :model-value="detail.customData || {}" readonly /></section>
        </template>
      </div>
      <template v-if="detail" #footer><el-button v-hasPermi="['project:material:update']" type="primary" @click="openForm('update', detail.id); detailDrawerVisible = false">编辑物料</el-button></template>
    </el-drawer>

    <MaterialForm ref="materialFormRef" @success="getList" />
  </div>
</template>

<style lang="scss" scoped>
.material-page, .material-state, .material-detail { --ui-blue-700: var(--ui-blue-600); --ui-gold-500: var(--ui-gold-600); --ui-gold-800: var(--ui-gold-700); --ui-gold-50: var(--ui-gold-050); --ui-danger-border: rgb(227 73 73 / 28%); --ui-danger-bg: rgb(227 73 73 / 7%); --ui-warning-border: rgb(229 150 34 / 35%); --ui-warning-bg: rgb(229 150 34 / 9%); }
.material-page { min-width: 0; min-height: 100%; padding: 4px 4px 28px; color: var(--ui-text); background: var(--ui-canvas); }
.material-hero { position: relative; display: flex; min-height: 132px; align-items: center; justify-content: space-between; gap: 32px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.material-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.material-hero__copy > p, .material-section-heading span, .material-data-card__header > div:first-child > span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.material-hero__title { display: flex; align-items: center; gap: 14px; margin-top: 8px; } .material-hero__title > span { display: inline-flex; width: 48px; height: 48px; flex: 0 0 48px; align-items: center; justify-content: center; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
.material-hero h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; } .material-hero__title small { display: block; max-width: 680px; margin-top: 7px; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.material-hero__actions { display: flex; flex: 0 0 auto; align-items: center; gap: 16px; } .material-hero__context { display: grid; gap: 2px; padding-right: 16px; border-right: 1px solid var(--ui-border); text-align: right; } .material-hero__context span { color: var(--ui-text-secondary); font-size: 11px; } .material-hero__context strong { color: var(--ui-navy-800); font-size: 14px; }
.material-hero__trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); } .material-hero__trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); } .material-hero__trail i:nth-child(1) { left: 0; } .material-hero__trail i:nth-child(2) { left: 48%; } .material-hero__trail i:nth-child(3) { right: 0; }
.material-filter-card, .material-data-card { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); } .material-data-card { overflow: hidden; }
.material-section-heading, .material-data-card__header { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; } .material-section-heading { margin-bottom: 18px; } .material-section-heading h2, .material-data-card__header h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; } .material-section-heading p, .material-data-card__header p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.material-filter-form :deep(.el-form-item) { margin-right: 18px; margin-bottom: 15px; } .material-filter-form__actions { margin-left: auto; }
.material-data-card__header { min-height: 82px; padding: 18px 22px; border-bottom: 1px solid var(--ui-border); } .material-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); } .material-result-count span, .material-result-count small { color: var(--ui-text-secondary); font-size: 12px; } .material-result-count strong { color: var(--ui-navy-950); font-family: 'DIN Alternate', sans-serif; font-size: 26px; }
.material-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); } .material-state--warning { border-left-color: var(--ui-warning); } .material-state > span { display: inline-flex; width: 44px; height: 44px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); } .material-state strong { font-size: 14px; } .material-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.material-table-shell { min-width: 0; overflow: hidden; } .material-page :deep(.material-table .el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } .material-page :deep(.material-table .el-table__row td.el-table__cell) { height: 48px; font-size: 13px; } .material-number, .material-detail-grid dd { font-family: 'DIN Alternate', 'Microsoft YaHei', sans-serif; font-variant-numeric: tabular-nums; }
.material-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 28px; text-align: center; } .material-empty > span { display: inline-flex; width: 52px; height: 52px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-blue-600); background: var(--ui-canvas); } .material-empty p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.material-pagination { display: flex; min-height: 68px; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; border-top: 1px solid var(--ui-border); color: var(--ui-text-secondary); font-size: 12px; } .material-pagination :deep(.pagination-container) { margin: 0; }
.material-drawer__header { display: grid; gap: 4px; } .material-drawer__header span { color: var(--ui-text-secondary); font-size: 12px; } .material-drawer__header strong { color: var(--ui-navy-950); font-size: 18px; }
.material-detail { display: grid; gap: 16px; } .material-detail__summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; } .material-detail__summary article { display: flex; min-height: 88px; align-items: baseline; align-content: center; flex-wrap: wrap; gap: 6px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .material-detail__summary article:first-child { border-top: 3px solid var(--ui-gold-600); } .material-detail__summary span { width: 100%; color: var(--ui-text-secondary); font-size: 12px; } .material-detail__summary strong { color: var(--ui-navy-900); font-family: 'DIN Alternate', sans-serif; font-size: 21px; } .material-detail__summary small { color: var(--ui-text-secondary); font-size: 11px; }
.material-detail__section { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); } .material-detail__section > header { display: flex; align-items: center; gap: 8px; margin-bottom: 15px; color: var(--ui-blue-600); } .material-detail__section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.material-detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; margin: 0; } .material-detail-grid > div { display: grid; grid-template-columns: 110px minmax(0, 1fr); gap: 12px; padding: 11px 0; border-bottom: 1px dashed var(--ui-border); } .material-detail-grid dt, .material-detail-grid dd { margin: 0; overflow-wrap: anywhere; } .material-detail-grid dt { color: var(--ui-text-secondary); font-size: 12px; } .material-detail-grid dd { color: var(--ui-text); font-size: 13px; font-weight: 600; }
.material-page :deep(.el-button:focus-visible), .material-page :deep(.el-input__wrapper:focus-within), .material-page :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1279px) { .material-page { padding: 0 0 24px; } }
@media (max-width: 960px) { .material-hero, .material-section-heading, .material-data-card__header, .material-pagination { align-items: flex-start; flex-direction: column; } .material-hero__actions { width: 100%; justify-content: space-between; } .material-hero__context { padding-right: 0; border-right: 0; text-align: left; } .material-result-count { padding-left: 0; border-left: 0; } }
@media (max-width: 767px) { .material-hero__actions, .material-state { align-items: stretch; flex-direction: column; } .material-state { display: flex; } .material-detail__summary, .material-detail-grid { grid-template-columns: 1fr; } .material-detail-grid > div { grid-template-columns: 1fr; gap: 5px; } }
@media (prefers-reduced-motion: reduce) { .material-page *, .material-page *::before, .material-page *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatTaxMoney } from '@/views/project/shared/taxMoney'
import type { FormInstance } from 'element-plus'
import { ProjectMaterialApi, type ProjectMaterialPageReqVO, type ProjectMaterialVO } from '@/api/project/material'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'
import MaterialForm from './MaterialForm.vue'
import { deleteMaterialWithReason } from './deleteMaterialWithReason.mjs'

defineOptions({ name: 'ProjectMaterial' })

type WarningTagType = 'danger' | 'warning' | 'info'
type MaterialRow = Omit<ProjectMaterialVO, 'id'> & { id: string }
type MaterialFormInstance = { open: (type: 'create' | 'update', id?: string) => Promise<void> }
const message = useMessage()
const warningMeta: Record<string, { label: string; type: WarningTagType }> = { high: { label: '高', type: 'danger' }, medium: { label: '中', type: 'warning' }, low: { label: '低', type: 'info' } }
const getWarningMeta = (warningLevel?: string) => warningLevel ? warningMeta[warningLevel] ?? { label: '未知等级', type: 'info' as const } : { label: '—', type: 'info' as const }
const getMaterialStatusLabel = (status: unknown) => status === 0 ? '启用' : status === 1 ? '停用' : status == null || status === '' ? '—' : '未知状态'
const LONG_MAX = '9223372036854775807'
const normalizePositiveLong = (value: unknown) => { const normalized = typeof value === 'string' ? value.trim().replace(/^0+/, '') : typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : ''; if (!/^[1-9]\d{0,18}$/.test(normalized)) return undefined; if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined; return normalized }
const toMaterialRow = (data: ProjectMaterialVO): MaterialRow => {
  const id = normalizePositiveLong(data.id)
  if (!id) throw new Error('物料档案返回了无效的物料 ID')
  return { ...data, id }
}

const loading = ref(false)
const errorMessage = ref('')
const total = ref(0)
const list = ref<MaterialRow[]>([])
const queryFormRef = ref<FormInstance>()
const queryParams = reactive<ProjectMaterialPageReqVO>({ pageNo: 1, pageSize: 10, materialCode: undefined, materialName: undefined, specModel: undefined, warningLevel: undefined, status: undefined })
const runLatestListRequest = createLatestRequest()
const getList = async () => {
  await runLatestListRequest({
    request: async (params: ProjectMaterialPageReqVO) => { const data = await ProjectMaterialApi.getMaterialPage(params); return { ...data, list: data.list.map(toMaterialRow) } }, args: [queryParams],
    onStart: () => { loading.value = true; errorMessage.value = '' },
    onSuccess: (data: PageResult<MaterialRow[]>) => { list.value = data.list; total.value = data.total },
    onError: () => { errorMessage.value = '物料档案列表未更新，已保留当前页面数据。请重新加载。' },
    onFinish: () => { loading.value = false }
  })
}
const handleQuery = () => { queryParams.pageNo = 1; void getList() }
const resetQuery = () => { queryFormRef.value?.resetFields(); handleQuery() }

const detailDrawerVisible = ref(false)
const detailLoading = ref(false)
const detailErrorMessage = ref('')
const detailId = ref<string>()
const detail = ref<MaterialRow>()
const runLatestDetailRequest = createLatestRequest()
const loadDetail = async (id: string) => {
  await runLatestDetailRequest({
    request: async (materialId: string) => toMaterialRow(await ProjectMaterialApi.getMaterial(materialId)), args: [id],
    onStart: () => { detailLoading.value = true; detailErrorMessage.value = '' },
    onSuccess: (data: MaterialRow) => { detail.value = data },
    onError: () => { detailErrorMessage.value = '物料档案详情未加载，业务数据没有变化。' },
    onFinish: () => { detailLoading.value = false }
  })
}
const openDetail = async (id: string) => { if (detailId.value !== id) detail.value = undefined; detailId.value = id; detailDrawerVisible.value = true; await loadDetail(id) }
const retryDetail = () => { if (detailId.value) void loadDetail(detailId.value) }
const clearDetail = () => { detailId.value = undefined; detail.value = undefined; detailErrorMessage.value = ''; detailLoading.value = false }

const materialFormRef = ref<MaterialFormInstance>()
const openForm = (type: 'create' | 'update', id?: string) => { void materialFormRef.value?.open(type, id) }

const deleteLoading = ref(false)
const deleteLoadingId = ref<string>()
const actionErrorMessage = ref('')
const deleteRetryRow = ref<MaterialRow>()
const handleDelete = async (row: MaterialRow) => {
  if (deleteLoading.value) return
  deleteLoading.value = true; deleteLoadingId.value = String(row.id); actionErrorMessage.value = ''; deleteRetryRow.value = row
  try {
    await deleteMaterialWithReason({
      material: row,
      promptReason: (content: string) => message.prompt(content, '删除物料档案'),
      deleteMaterial: async (id: string, reason: string) => { const result = await ProjectMaterialApi.deleteMaterial(id, reason); if (result !== true) throw new Error('物料档案删除未成功'); return result },
      onInvalidReason: (content: string) => message.warning(content),
      onDeleted: async () => { message.success('物料档案已删除'); deleteRetryRow.value = undefined; await getList() }
    })
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') actionErrorMessage.value = error instanceof Error ? error.message : '物料档案删除失败，列表数据已保留。'
  } finally { deleteLoading.value = false; deleteLoadingId.value = undefined }
}
const retryDelete = () => { if (deleteRetryRow.value) void handleDelete(deleteRetryRow.value) }

onMounted(getList)
</script>
