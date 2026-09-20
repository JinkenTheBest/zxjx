<template>
  <Dialog
    v-model="visible"
    class="outsourcing-order-form-dialog"
    :title="mode === 'create' ? '新增外协订单' : '编辑外协订单'"
    width="min(1240px, calc(100vw - 32px))"
  >
    <div v-loading="loading" class="min-h-240px">
      <div class="order-form-intro">
        <div>
          <span>{{ mode === 'create' ? 'NEW OUTSOURCING ORDER' : 'ORDER UPDATE' }}</span>
          <strong>{{ mode === 'create' ? '建立外协订单草稿' : '更新外协订单草稿' }}</strong>
        </div>
        <p>发布前可编辑；发布后冻结供应商、物料、价格与税率快照。</p>
      </div>
      <section v-if="errorMessage" class="order-form-state" role="alert">
        <span><Icon icon="ep:warning" :size="24" /></span>
        <div><strong>{{ loadFailed ? '订单草稿暂时无法加载' : '订单草稿尚未保存' }}</strong><p>{{ errorMessage }}</p></div>
        <el-button v-if="editingId && loadFailed" plain type="primary" @click="loadOrder(editingId)">重新加载</el-button>
      </section>
      <el-form
        v-if="!loadFailed"
        ref="formRef"
        class="order-form-layout"
        :model="formData"
        :rules="formRules"
        label-position="top"
      >
        <aside class="order-type-panel">
          <header><Icon icon="ep:set-up" /><div><h3>外协类型</h3><p>类型切换会重置当前明细。</p></div></header>
          <button
            type="button"
            :aria-pressed="formData.orderType === 'PROCESSING'"
            :class="{ 'is-active': formData.orderType === 'PROCESSING' }"
            @click="chooseOrderType('PROCESSING')"
          >
            <Icon icon="ep:operation" :size="24" />
            <span><strong>加工外协</strong><small>分别维护投入与产出明细</small></span>
          </button>
          <button
            type="button"
            :aria-pressed="formData.orderType === 'REPAIR'"
            :class="{ 'is-active': formData.orderType === 'REPAIR' }"
            @click="chooseOrderType('REPAIR')"
          >
            <Icon icon="ep:refresh-right" :size="24" />
            <span><strong>返修外协</strong><small>投入与返修产出一一配对</small></span>
          </button>
        </aside>
        <main class="order-form-main">
        <section class="order-form-section">
          <header><span>01</span><div><h3>订单基础信息</h3><p>关联项目、计划审批与供应商，安排外协执行日期。</p></div></header>
          <el-row :gutter="16">
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="外协单号" prop="orderNo">
              <el-input v-model="formData.orderNo" :maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="项目" prop="projectId">
              <ProjectSelect
                :model-value="formData.projectId"
                class="!w-100%"
                @update:model-value="handleProjectChange"
              />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="计划审批" prop="planApprovalId">
              <ProjectPlanApprovalSelect
                v-model="formData.planApprovalId"
                class="!w-100%"
                :disabled="!formData.projectId"
                :project-id="formData.projectId"
              />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="供应商" prop="vendorId">
              <el-select
                v-model="formData.vendorId"
                class="!w-100%"
                clearable
                filterable
                :loading="vendorLoading"
                placeholder="请选择或检索供应商"
                remote
                :remote-method="loadVendorOptions"
                @visible-change="handleVendorVisibleChange"
              >
                <el-option
                  v-for="vendor in vendorOptions"
                  :key="vendor.id"
                  :label="vendor.vendorName"
                  :value="vendor.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="计划开始">
              <el-date-picker
                v-model="formData.plannedStartDate"
                class="!w-100%"
                placeholder="请选择计划开始日期"
                type="date"
                value-format="YYYY-MM-DD"
              />
            </el-form-item>
          </el-col>
          <el-col :md="8" :sm="12" :xs="24">
            <el-form-item label="计划结束">
              <el-date-picker
                v-model="formData.plannedEndDate"
                class="!w-100%"
                placeholder="请选择计划结束日期"
                type="date"
                value-format="YYYY-MM-DD"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="formData.remark" :maxlength="500" :rows="2" show-word-limit type="textarea" />
        </el-form-item>
        </section>

        <section class="order-form-section order-form-section--items">
          <header class="order-form-section__items-header">
            <span>02</span><div><h3>订单明细</h3><p>投入、产出和返修配对均按当前外协类型显式维护。</p></div>
          <div>
            <template v-if="formData.orderType === 'PROCESSING'">
              <el-button plain type="primary" @click="addProcessingItem('INPUT')">
                <Icon class="mr-5px" icon="ep:plus" />新增投入
              </el-button>
              <el-button plain type="success" @click="addProcessingItem('OUTPUT')">
                <Icon class="mr-5px" icon="ep:plus" />新增产出
              </el-button>
            </template>
            <el-button v-else plain type="primary" @click="addRepairPair">
              <Icon class="mr-5px" icon="ep:plus" />新增返修配对
            </el-button>
          </div>
          </header>
        <div class="order-form-table-shell">
        <el-table class="order-form-table" :data="formData.items" border empty-text="请添加订单明细" max-height="420">
          <el-table-column align="center" label="角色" width="90">
            <template #default="{ row }">
              <el-tag :type="row.itemRole === 'INPUT' ? 'warning' : 'success'" effect="plain">
                {{ row.itemRole === 'INPUT' ? '投入' : '产出' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="物料" min-width="180">
            <template #default="{ row }">
              <el-select
                v-model="row.materialId"
                class="!w-100%"
                clearable
                filterable
                :loading="materialLoading"
                placeholder="请选择或检索物料"
                remote
                :remote-method="loadMaterialOptions"
                @change="handleMaterialChange(row, $event)"
                @visible-change="handleMaterialVisibleChange"
              >
                <el-option
                  v-for="material in materialOptions"
                  :key="material.id"
                  :label="material.materialName"
                  :value="material.id"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="单位" min-width="100">
            <template #default="{ row }">
              <el-input
                v-model="row.unit"
                placeholder="用于配对校验"
                @change="syncRepairPair(row)"
              />
            </template>
          </el-table-column>
          <el-table-column label="计划数量" min-width="130">
            <template #default="{ row }">
              <el-input v-model="row.plannedQuantity" inputmode="decimal" @change="syncRepairPair(row)" />
            </template>
          </el-table-column>
          <el-table-column label="结算基础" min-width="170">
            <template #default="{ row }">
              <el-select v-model="row.settlementBasis" :disabled="formData.orderType === 'REPAIR'">
                <el-option label="固定数量" value="FIXED" />
                <el-option
                  v-if="row.itemRole === 'OUTPUT'"
                  label="加工产出"
                  value="PROCESSED_OUTPUT"
                />
                <el-option
                  v-if="formData.orderType === 'REPAIR' && row.itemRole === 'INPUT'"
                  label="返修回收"
                  value="REPAIRED_RETURN"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="含税单价" min-width="120">
            <template #default="{ row }"><el-input v-model="row.taxIncludedUnitPrice" inputmode="decimal" /></template>
          </el-table-column>
          <el-table-column label="税率(%)" min-width="110">
            <template #default="{ row }"><el-input v-model="row.taxRate" inputmode="decimal" /></template>
          </el-table-column>
          <el-table-column v-if="formData.orderType === 'REPAIR'" label="配对投入" min-width="130">
            <template #default="{ row }">
              <span v-if="row.itemRole === 'INPUT'">配对源</span>
              <el-select v-else v-model="row.returnOfItemId" @change="applySelectedPair(row)">
                <el-option
                  v-for="input in repairInputs"
                  :key="input.id"
                  :label="`投入 #${input.id}`"
                  :value="input.id"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="80">
            <template #default="{ row }">
              <el-button link type="danger" @click="removeItem(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        </div>
        <el-alert
          v-if="itemErrorMessage"
          :closable="false"
          class="mt-12px"
          :title="itemErrorMessage"
          show-icon
          type="error"
        />
        </section>
        </main>
      </el-form>
    </div>
    <template #footer>
      <div class="order-form-footer">
        <span>当前 {{ formData.items.length }} 条明细 · 保存失败时表单内容保持不变</span>
        <div>
          <el-button :disabled="loading || submitLoading" @click="visible = false">取消</el-button>
          <el-button v-if="!loadFailed" :loading="submitLoading" type="primary" @click="submitForm">保存草稿</el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<style lang="scss" scoped>
.order-form-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; margin-bottom: 16px; padding: 4px 2px 14px; border-bottom: 1px solid var(--ui-border); }
.order-form-intro span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.order-form-intro strong { display: block; margin-top: 5px; color: var(--ui-navy-950); font-size: 19px; }
.order-form-intro p { max-width: 520px; margin: 0; color: var(--ui-text-secondary); font-size: 12px; text-align: right; }
.order-form-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin-bottom: 16px; padding: 16px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.order-form-state > span { display: inline-flex; width: 42px; height: 42px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-danger); background: var(--ui-surface); }
.order-form-state strong { color: var(--ui-text); font-size: 14px; } .order-form-state p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.order-form-layout { display: grid; width: 100%; min-width: 0; grid-template-columns: 218px minmax(0, 1fr); align-items: start; gap: 16px; }
.order-type-panel { position: sticky; top: 0; display: grid; gap: 12px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.order-type-panel > header { display: flex; align-items: flex-start; gap: 9px; padding-bottom: 12px; border-bottom: 1px solid var(--ui-border); color: var(--ui-blue-600); }
.order-type-panel h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .order-type-panel header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 11px; }
.order-type-panel > button { display: flex; width: 100%; min-height: 84px; align-items: center; gap: 12px; padding: 13px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); color: var(--ui-blue-600); background: var(--ui-surface); cursor: pointer; text-align: left; transition: border-color var(--ui-motion-fast) var(--ui-ease-out), box-shadow var(--ui-motion-fast) var(--ui-ease-out), transform var(--ui-motion-fast) var(--ui-ease-out); }
.order-type-panel > button:hover { transform: translateY(-2px); border-color: var(--ui-blue-500); box-shadow: var(--ui-shadow-card); }
.order-type-panel > button.is-active { border-color: var(--ui-blue-500); color: var(--ui-gold-700); background: var(--ui-gold-050); box-shadow: inset 3px 0 0 var(--ui-gold-600); }
.order-type-panel button span { display: grid; gap: 5px; min-width: 0; } .order-type-panel button strong { color: var(--ui-navy-900); font-size: 13px; } .order-type-panel button small { color: var(--ui-text-secondary); font-size: 11px; line-height: 1.5; }
.order-form-main { display: grid; gap: 16px; min-width: 0; }
.order-form-section { min-width: 0; padding: 18px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.order-form-section > header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; }
.order-form-section > header > span { display: inline-flex; width: 30px; height: 30px; flex: 0 0 30px; align-items: center; justify-content: center; border-radius: 50%; color: var(--ui-gold-700); background: var(--ui-gold-050); font-family: 'DIN Alternate', sans-serif; font-size: 12px; font-weight: 700; }
.order-form-section h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; } .order-form-section header p { margin: 4px 0 0; color: var(--ui-text-secondary); font-size: 12px; }
.order-form-section__items-header { align-items: center !important; }
.order-form-section__items-header > div:nth-child(2) { min-width: 0; flex: 1; }
.order-form-section__items-header > div:last-child { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; }
.order-form-section__items-header :deep(.el-button + .el-button) { margin-left: 0; }
.order-form-table-shell { min-width: 0; overflow-x: auto; border-radius: var(--ui-radius-sm); }
.order-form-table { min-width: 980px; }
.order-form-layout :deep(.el-form-item) { margin-bottom: 16px; }
.order-form-layout :deep(.el-form-item__label) { color: var(--ui-navy-800); font-size: 12px; font-weight: 600; }
.order-form-layout :deep(.el-table__header th.el-table__cell) { height: 44px; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.order-form-layout :deep(.el-table__row td.el-table__cell) { height: 48px; }
.order-form-footer { display: flex; width: 100%; align-items: center; justify-content: space-between; gap: 16px; }
.order-form-footer > span { color: var(--ui-text-secondary); font-size: 12px; } .order-form-footer > div { display: flex; gap: 10px; }
.order-form-layout :deep(.el-button:focus-visible), .order-form-layout :deep(.el-input__wrapper:focus-within), .order-form-layout :deep(.el-select:focus-within), .order-type-panel > button:focus-visible { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1100px) { .order-form-layout { grid-template-columns: 1fr; } .order-type-panel { position: static; grid-template-columns: repeat(2, minmax(0, 1fr)); } .order-type-panel > header { grid-column: 1 / -1; } }
@media (max-width: 767px) { .order-form-intro, .order-form-footer { align-items: flex-start; flex-direction: column; } .order-form-intro p { text-align: left; } .order-form-state { display: flex; align-items: stretch; flex-direction: column; } .order-type-panel { grid-template-columns: 1fr; } .order-type-panel > header { grid-column: auto; } .order-form-footer > div { width: 100%; justify-content: flex-end; } }
@media (prefers-reduced-motion: reduce) { .order-form-layout *, .order-form-layout *::before, .order-form-layout *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectOutsourcingOrderApi,
  type ProjectOutsourcingOrderItemSaveReqVO,
  type ProjectOutsourcingOrderSaveReqVO,
  type ProjectOutsourcingOrderType
} from '@/api/project/outsourcing/order'
import {
  ProjectOutsourcingVendorApi,
  type ProjectOutsourcingVendorVO
} from '@/api/project/outsourcing/vendor'
import { ProjectMaterialApi, type ProjectMaterialVO } from '@/api/project/material'
import ProjectPlanApprovalSelect from '../components/ProjectPlanApprovalSelect.vue'

defineOptions({ name: 'ProjectOutsourcingOrderForm' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const mode = ref<'create' | 'update'>('create')
const editingId = ref<string>()
const loading = ref(false)
const loadFailed = ref(false)
const submitLoading = ref(false)
const errorMessage = ref('')
const itemErrorMessage = ref('')
const formRef = ref<FormInstance>()
const vendorLoading = ref(false)
const materialLoading = ref(false)
const vendorOptions = ref<ProjectOutsourcingVendorVO[]>([])
const materialOptions = ref<ProjectMaterialVO[]>([])
let nextItemAlias = Date.now()

interface EditableOrderItem extends ProjectOutsourcingOrderItemSaveReqVO {
  id: string
  unit?: string
}

interface EditableOrder {
  id?: string
  orderNo: string
  projectId?: string
  planApprovalId?: string
  vendorId?: string
  orderType: ProjectOutsourcingOrderType
  plannedStartDate?: string
  plannedEndDate?: string
  remark: string
  items: EditableOrderItem[]
}

const emptyForm = (): EditableOrder => ({
  orderNo: '',
  projectId: undefined,
  planApprovalId: undefined,
  vendorId: undefined,
  orderType: 'PROCESSING',
  plannedStartDate: undefined,
  plannedEndDate: undefined,
  remark: '',
  items: []
})
const formData = reactive<EditableOrder>(emptyForm())
const formRules: FormRules = {
  orderNo: [{ required: true, message: '请输入外协单号', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  planApprovalId: [{ required: true, message: '请输入计划审批 ID', trigger: 'change' }],
  vendorId: [{ required: true, message: '请输入供应商 ID', trigger: 'change' }],
  orderType: [{ required: true, message: '请选择外协类型', trigger: 'change' }]
}

const repairInputs = computed(() => formData.items.filter((item) => item.itemRole === 'INPUT'))
const createItem = (
  itemRole: 'INPUT' | 'OUTPUT',
  values: Partial<EditableOrderItem> = {}
): EditableOrderItem => ({
  id: String(++nextItemAlias),
  itemRole,
  materialId: '',
  unit: '',
  plannedQuantity: '1.0000',
  settlementBasis: itemRole === 'OUTPUT' ? 'PROCESSED_OUTPUT' : 'FIXED',
  taxIncludedUnitPrice: '0.00',
  taxRate: '0.0000',
  ...values
})

const addProcessingItem = (itemRole: 'INPUT' | 'OUTPUT') => {
  formData.items.push(createItem(itemRole))
  itemErrorMessage.value = ''
}

const addRepairPair = () => {
  const input = createItem('INPUT', { settlementBasis: 'REPAIRED_RETURN' })
  const output = createItem('OUTPUT', {
    returnOfItemId: input.id,
    materialId: input.materialId,
    unit: input.unit,
    plannedQuantity: input.plannedQuantity,
    settlementBasis: 'FIXED'
  })
  formData.items.push(input, output)
  itemErrorMessage.value = ''
}

const findPair = (row: EditableOrderItem) => {
  if (row.itemRole === 'INPUT') {
    return formData.items.find(
      (item) => item.itemRole === 'OUTPUT' && item.returnOfItemId === row.id
    )
  }
  return formData.items.find((item) => item.itemRole === 'INPUT' && item.id === row.returnOfItemId)
}
const copyPairFacts = (source: EditableOrderItem, target: EditableOrderItem) => {
  target.materialId = source.materialId
  target.unit = source.unit
  target.plannedQuantity = source.plannedQuantity
}
const syncRepairPair = (row: EditableOrderItem) => {
  if (formData.orderType !== 'REPAIR' || row.itemRole !== 'INPUT') return
  const pair = findPair(row)
  if (pair) copyPairFacts(row, pair)
}

const handleProjectChange = (projectId?: string) => {
  formData.projectId = projectId
  formData.planApprovalId = undefined
}
const loadVendorOptions = async (keyword = '') => {
  vendorLoading.value = true
  try {
    const data = await ProjectOutsourcingVendorApi.getVendorPage({
      pageNo: 1,
      pageSize: 100,
      name: keyword.trim() || undefined,
      status: 'ACTIVE'
    })
    vendorOptions.value = data.list
  } finally {
    vendorLoading.value = false
  }
}
const loadMaterialOptions = async (keyword = '') => {
  materialLoading.value = true
  try {
    const data = await ProjectMaterialApi.getMaterialPage({
      pageNo: 1,
      pageSize: 100,
      materialName: keyword.trim() || undefined,
      status: 0
    })
    materialOptions.value = data.list
  } finally {
    materialLoading.value = false
  }
}
const handleVendorVisibleChange = (visible: boolean) => {
  if (visible && vendorOptions.value.length === 0) void loadVendorOptions()
}
const handleMaterialVisibleChange = (visible: boolean) => {
  if (visible && materialOptions.value.length === 0) void loadMaterialOptions()
}
const handleMaterialChange = (row: EditableOrderItem, materialId?: string) => {
  const material = materialOptions.value.find((item) => item.id === materialId)
  row.unit = material?.unit || row.unit
  syncRepairPair(row)
}
const applySelectedPair = (row: EditableOrderItem) => {
  const input = findPair(row)
  if (input) copyPairFacts(input, row)
}

const removeItem = (row: EditableOrderItem) => {
  const ids = new Set<string>([row.id])
  if (formData.orderType === 'REPAIR') {
    const pair = findPair(row)
    if (pair) ids.add(pair.id)
  }
  formData.items = formData.items.filter((item) => !ids.has(item.id))
}

const handleOrderTypeChange = () => {
  formData.items = []
  itemErrorMessage.value = ''
  if (formData.orderType === 'REPAIR') addRepairPair()
  else {
    addProcessingItem('INPUT')
    addProcessingItem('OUTPUT')
  }
}
const chooseOrderType = (type: ProjectOutsourcingOrderType) => {
  if (formData.orderType === type) return
  formData.orderType = type
  handleOrderTypeChange()
}

const resetForm = () => {
  Object.assign(formData, emptyForm())
  loadFailed.value = false
  errorMessage.value = ''
  itemErrorMessage.value = ''
  addProcessingItem('INPUT')
  addProcessingItem('OUTPUT')
}

const loadOrder = async (id: string) => {
  loading.value = true
  loadFailed.value = false
  errorMessage.value = ''
  try {
    const data = await ProjectOutsourcingOrderApi.getOrder(id)
    Object.assign(formData, {
      id: data.id,
      orderNo: data.orderNo,
      projectId: data.projectId,
      planApprovalId: data.planApprovalId,
      vendorId: data.vendorId,
      orderType: data.orderType,
      plannedStartDate: data.plannedStartDate,
      plannedEndDate: data.plannedEndDate,
      remark: data.remark ?? '',
      items: (data.items ?? []).map((item) => ({
        id: item.id,
        itemRole: item.itemRole,
        returnOfItemId: item.returnOfItemId,
        materialId: item.materialId,
        unit: item.unitSnapshot,
        plannedQuantity: item.plannedQuantity,
        settlementBasis: item.settlementBasis,
        taxIncludedUnitPrice: item.taxIncludedUnitPrice,
        taxRate: item.taxRate,
        remark: item.remark
      }))
    })
  } catch (error) {
    loadFailed.value = true
    errorMessage.value =
      error instanceof Error ? error.message : '外协订单详情加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const normalizePositiveLong = (value: unknown, field: string) => {
  const normalized = String(value ?? '').trim()
  if (!/^[1-9]\d{0,18}$/.test(normalized) ||
      (normalized.length === 19 && normalized > '9223372036854775807')) {
    throw new Error(`${field}必须是有效的正整数`)
  }
  return normalized
}
const normalizeLongFields = () => {
  formData.projectId = normalizePositiveLong(formData.projectId, '项目 ID')
  formData.planApprovalId = normalizePositiveLong(
    formData.planApprovalId,
    '计划审批 ID'
  )
  formData.vendorId = normalizePositiveLong(formData.vendorId, '供应商 ID')
  formData.items.forEach((item, index) => {
    item.materialId = normalizePositiveLong(
      item.materialId,
      `第 ${index + 1} 条明细的物料 ID`
    )
  })
}

const decimalParts = (value: string) => {
  const match = value.trim().match(/^(\d+)(?:\.(\d+))?$/)
  if (!match) return undefined
  return {
    integer: match[1].replace(/^0+(?=\d)/, ''),
    fraction: match[2] ?? ''
  }
}
const hasDecimalShape = (value: string, integerDigits: number, fractionDigits: number) => {
  const parts = decimalParts(value)
  return !!parts && parts.integer.length <= integerDigits && parts.fraction.length <= fractionDigits
}
const isZero = (value: string) => {
  const parts = decimalParts(value)
  return !!parts && /^0+$/.test(parts.integer) && (!parts.fraction || /^0+$/.test(parts.fraction))
}
const isTaxRateInRange = (value: string) => {
  const parts = decimalParts(value)
  if (!parts) return false
  if (parts.integer.length < 3) return true
  if (parts.integer.length > 3 || parts.integer > '100') return false
  return parts.integer < '100' || !parts.fraction || /^0+$/.test(parts.fraction)
}
const normalizeDecimal = (value: string) => {
  const [integerPart, fractionPart = ''] = value.trim().split('.')
  const normalizedInteger = integerPart.replace(/^0+(?=\d)/, '') || '0'
  const normalizedFraction = fractionPart.replace(/0+$/, '')
  return normalizedFraction ? `${normalizedInteger}.${normalizedFraction}` : normalizedInteger
}
const validateOrderItems = (orderType: ProjectOutsourcingOrderType, items: EditableOrderItem[]) => {
  if (items.length < 1 || items.length > 50) return '订单明细必须为 1 至 50 条'
  for (const [index, item] of items.entries()) {
    const line = `第 ${index + 1} 条明细`
    if (item.plannedQuantity.trim().startsWith('-') || isZero(item.plannedQuantity)) {
      return `${line}计划数量必须大于 0`
    }
    if (!hasDecimalShape(item.plannedQuantity, 14, 4)) return `${line}计划数量最多保留 4 位小数`
    if (item.taxIncludedUnitPrice.trim().startsWith('-')) return `${line}含税单价不能小于 0`
    if (!hasDecimalShape(item.taxIncludedUnitPrice, 14, 2)) {
      return `${line}含税单价最多保留 2 位小数`
    }
    if (item.taxRate.trim().startsWith('-')) return `${line}税率必须在 0 至 100 之间`
    if (!hasDecimalShape(item.taxRate, 3, 4)) return `${line}税率整数最多 3 位，小数最多 4 位`
    if (!isTaxRateInRange(item.taxRate)) return `${line}税率必须在 0 至 100 之间`
  }
  const inputs = items.filter((item) => item.itemRole === 'INPUT')
  const outputs = items.filter((item) => item.itemRole === 'OUTPUT')
  if (inputs.length === 0) return '至少需要一条投入明细'
  if (outputs.length === 0) {
    return orderType === 'REPAIR' ? '返修订单需要返修产出' : '加工订单需要产出明细'
  }
  if (orderType === 'PROCESSING') return undefined
  if (orderType !== 'REPAIR') return '外协类型不合法'

  const pairedInputIds = new Set<string>()
  for (const output of outputs) {
    const input = inputs.find((candidate) => candidate.id === output.returnOfItemId)
    if (!input) return '返修产出必须选择有效的投入配对'
    if (output.returnOfItemId === undefined || pairedInputIds.has(output.returnOfItemId)) {
      return '每条返修投入只能配对一条产出'
    }
    pairedInputIds.add(output.returnOfItemId)
    if (input.materialId !== output.materialId) return '返修配对的投入与产出物料必须一致'
    if (normalizeDecimal(input.plannedQuantity) !== normalizeDecimal(output.plannedQuantity)) {
      return '返修配对的投入与产出数量必须一致'
    }
  }
  if (pairedInputIds.size !== inputs.length) return '每条返修投入都必须配对一条产出'
  return undefined
}

const optionalText = (value?: string) => value?.trim() || undefined
const buildOrderSaveData = (): ProjectOutsourcingOrderSaveReqVO => {
  if (!formData.projectId || !formData.planApprovalId || !formData.vendorId) {
    throw new Error('订单基础信息不完整')
  }
  return {
    id: formData.id,
    orderNo: formData.orderNo.trim(),
    projectId: formData.projectId,
    planApprovalId: formData.planApprovalId,
    vendorId: formData.vendorId,
    orderType: formData.orderType,
    plannedStartDate: formData.plannedStartDate,
    plannedEndDate: formData.plannedEndDate,
    remark: optionalText(formData.remark),
    items: formData.items.map((item) => ({
      id: item.id,
      itemRole: item.itemRole,
      returnOfItemId: item.returnOfItemId,
      materialId: item.materialId,
      plannedQuantity: item.plannedQuantity.trim(),
      settlementBasis: item.settlementBasis,
      taxIncludedUnitPrice: item.taxIncludedUnitPrice.trim(),
      taxRate: item.taxRate.trim(),
      remark: optionalText(item.remark)
    }))
  }
}

const open = (formMode: 'create' | 'update', id?: string) => {
  mode.value = formMode
  editingId.value = id
  resetForm()
  visible.value = true
  void Promise.all([loadVendorOptions(), loadMaterialOptions()])
  if (formMode === 'update') {
    if (!id) throw new Error('编辑外协订单时缺少 ID')
    void loadOrder(id)
  }
}

const submitForm = async () => {
  if (!(await formRef.value?.validate())) return
  try {
    normalizeLongFields()
  } catch (error) {
    itemErrorMessage.value = error instanceof Error ? error.message : '订单关联 ID 不正确'
    return
  }
  itemErrorMessage.value = validateOrderItems(formData.orderType, formData.items) ?? ''
  if (itemErrorMessage.value) return

  let data: ProjectOutsourcingOrderSaveReqVO
  try {
    data = buildOrderSaveData()
  } catch (error) {
    message.warning(error instanceof Error ? error.message : '订单数据不完整')
    return
  }

  submitLoading.value = true
  errorMessage.value = ''
  try {
    if (mode.value === 'create') await ProjectOutsourcingOrderApi.createOrder(data)
    else await ProjectOutsourcingOrderApi.updateOrder(data)
    visible.value = false
    message.success(mode.value === 'create' ? '外协订单已创建' : '外协订单已更新')
    emit('success')
  } catch (error) {
    errorMessage.value =
      error instanceof Error ? error.message : '外协订单保存失败，已填写内容仍保留，请重试'
  } finally {
    submitLoading.value = false
  }
}

defineExpose({ open })
</script>
