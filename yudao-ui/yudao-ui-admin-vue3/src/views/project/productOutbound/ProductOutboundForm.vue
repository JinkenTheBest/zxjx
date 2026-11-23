<template>
  <Dialog v-model="dialogVisible" class="outbound-dialog" :title="dialogTitle" width="min(1180px, calc(100vw - 32px))">
    <div class="outbound-form-shell">
      <header class="form-intro">
        <div class="form-intro__mark" aria-hidden="true"><Icon icon="ep:box" /></div>
        <div class="form-intro__copy"><span class="form-intro__eyebrow">PRODUCT OUTBOUND</span><strong>{{ formData.id ? '维护出库草稿' : '创建出库草稿' }}</strong><p>按出库归属、物流信息、产品明细与补充资料分组填写；带 * 的字段为必填项。</p></div>
        <div class="form-intro__status"><span>{{ formData.id ? '编辑模式' : '新建模式' }}</span><small>当前仅保存草稿</small></div>
      </header>

      <div v-if="detailErrorMessage" class="form-alert" role="alert">
        <span>{{ detailErrorMessage }}</span>
        <el-button link type="primary" @click="retryLoad">重新加载详情</el-button>
      </div>
      <p v-if="submitErrorMessage" class="form-alert" role="alert">{{ submitErrorMessage }}</p>
      <div v-if="warehouseError" class="form-alert" role="alert">
        <span>{{ warehouseError }}</span>
        <el-button link type="primary" @click="loadWarehouses">重新加载仓库</el-button>
      </div>

      <el-form ref="formRef" v-loading="detailLoading" class="outbound-form" :model="formData" :rules="formRules" label-position="top">
        <div class="form-layout">
          <div class="form-main">
            <section class="form-section" aria-labelledby="outbound-basic-title">
              <div class="section-heading"><span>01</span><div><strong id="outbound-basic-title">出库归属</strong><small>确认出库单、项目、客户与日期</small></div><em>必填信息</em></div>
              <div class="form-grid form-grid--four">
                <el-form-item label="出库单号" prop="outboundNo"><el-input v-model="formData.outboundNo" data-field="outboundNo" maxlength="64" placeholder="例如：CK-2026-001" /></el-form-item>
                <el-form-item :error="projectIdError" label="项目" prop="projectId"><ProjectSelect v-model="formData.projectId" class="!w-100%" data-field="projectId" /></el-form-item>
                <el-form-item label="客户名称" prop="customerName" :error="customerError">
                  <el-select v-model="formData.customerName" data-field="customerName" clearable filterable :loading="customerLoading" :disabled="customerLoading || Boolean(customerError)" placeholder="请选择或搜索客户">
                    <el-option v-if="formData.customerName && !customerOptions.some(customer => customer.customerName === formData.customerName)" :label="formData.customerName" :value="formData.customerName" disabled />
                    <el-option v-for="customer in customerOptions" :key="customer.id" :label="customer.customerName" :value="customer.customerName" />
                  </el-select>
                  <el-button v-if="customerError" link type="primary" @click="loadCustomers">重新加载客户</el-button>
                </el-form-item>
                <el-form-item label="出库日期" prop="outboundDate"><el-date-picker v-model="formData.outboundDate" data-field="outboundDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择出库日期" /></el-form-item>
              </div>
            </section>

            <section class="form-section" aria-labelledby="outbound-logistics-title">
              <div class="section-heading"><span>02</span><div><strong id="outbound-logistics-title">物流信息</strong><small>填写车辆信息，所有明细均从当前仓库出库</small></div></div>
              <div class="form-grid form-grid--three">
                <el-form-item label="当前出库仓库"><el-input :model-value="currentWarehouse?.name || ''" readonly :placeholder="warehouseLoading ? '仓库加载中…' : '仓库名称不可用'" /></el-form-item>
                <el-form-item label="车辆号" prop="vehicleNo"><el-input v-model="formData.vehicleNo" data-field="vehicleNo" maxlength="64" placeholder="请输入车牌或车辆编号" /></el-form-item>
                <el-form-item label="项目生成日期" :error="projectDateError">
                  <el-input :model-value="projectGeneratedDate" data-field="projectGeneratedDate" readonly :placeholder="projectDateLoading ? '加载中…' : formData.projectId ? '暂无创建日期' : '选择项目后自动显示'" />
                  <el-button v-if="projectDateError" link type="primary" @click="projectDateReload++">重新加载日期</el-button>
                </el-form-item>
              </div>
            </section>

            <section class="form-section form-section--items" aria-labelledby="outbound-items-title">
              <div class="section-heading section-heading--items"><span>03</span><div><strong id="outbound-items-title">出库明细</strong><small>逐项填写物料、产品、数量和单价</small></div><el-button data-test="outbound-add-item" plain type="primary" @click="appendItem"><Icon icon="ep:plus" />新增明细</el-button></div>
              <section v-for="(row, index) in formData.items" :key="row.formKey" class="outbound-item" :aria-label="`出库明细第 ${index + 1} 项`">
                <div class="outbound-item__heading">
                  <strong>明细 {{ index + 1 }}</strong>
                  <el-button :data-test="`outbound-remove-item-${index}`" link type="danger" @click="removeItem(index)">删除</el-button>
                </div>
                <div class="outbound-item__fields">
                  <el-form-item label="物料" :error="materialIdErrors[index]" :prop="`items.${index}.materialId`" :rules="[{ required: true, message: '请选择物料', trigger: 'change' }]">
                    <MaterialSelect :model-value="row.materialId" :data-field="`items.${index}.materialId`" placeholder="请选择或检索物料" @update:model-value="handleMaterialIdChange(row, $event)" @change="handleOutboundMaterialChange(row, $event)" />
                  </el-form-item>
                  <el-form-item label="出库仓库" :error="row.warehouseError" :prop="`items.${index}.warehouseId`">
                    <span>{{ row.warehouseName || (warehouseLoading ? '仓库加载中…' : '仓库名称不可用') }}</span>
                  </el-form-item>
                  <el-form-item label="当前仓可用库存">
                    <div class="stock-cell" aria-live="polite">
                      <span v-if="row.stockLoading">库存加载中…</span>
                      <template v-else-if="row.stockError"><span class="stock-cell__error">{{ row.stockError }}</span><el-button link type="primary" @click="loadRowStock(row)">重试库存</el-button></template>
                      <span v-else-if="row.availableStock !== undefined">{{ row.availableStock }} {{ row.unit }}</span>
                      <span v-else>{{ currentWarehouse ? '请选择物料' : '请先核对当前仓库' }}</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="产品名称" :prop="`items.${index}.productName`" :rules="[{ required: true, message: '请输入产品名称', trigger: 'blur' }]">
                    <el-input v-model="row.productName" :data-field="`items.${index}.productName`" :disabled="isMaterialFieldLocked(row, 'materialName')" maxlength="128" placeholder="产品名称" />
                  </el-form-item>
                  <el-form-item label="规格型号">
                    <el-input v-model="row.specModel" :data-field="`items.${index}.specModel`" :disabled="isMaterialFieldLocked(row, 'specModel')" maxlength="128" placeholder="选填" />
                  </el-form-item>
                  <el-form-item label="单位">
                    <el-input v-model="row.unit" :data-field="`items.${index}.unit`" :disabled="isMaterialFieldLocked(row, 'unit')" maxlength="32" placeholder="单位" />
                  </el-form-item>
                  <el-form-item label="数量" :prop="`items.${index}.qty`" :rules="[{ required: true, message: '请输入出库数量', trigger: 'blur' }, { validator: validateQuantity, trigger: 'blur' }]">
                    <el-input v-model="row.qty" :data-field="`items.${index}.qty`" inputmode="decimal" placeholder="请输入数量" />
                  </el-form-item>
                  <TaxMoneyFields v-model:tax-rate="row.taxRate" :amount="formatTaxMoney(row.unitPrice, 2)" :locked="row.taxRateLocked" :disabled="formLoading" net-label="税后单价">
                    <el-form-item label="含税单价">
                      <el-input v-model="row.unitPrice" :data-field="`items.${index}.unitPrice`" :disabled="isMaterialFieldLocked(row, 'referencePrice')" inputmode="decimal" placeholder="0.00"><template #prepend>¥</template></el-input>
                    </el-form-item>
                  </TaxMoneyFields>
                  <el-form-item label="明细备注" class="outbound-item__remark">
                    <el-input v-model="row.remark" :data-field="`items.${index}.remark`" maxlength="500" placeholder="选填" />
                  </el-form-item>
                </div>
              </section>
              <div class="table-help"><strong>{{ formData.items.length }} 项明细</strong></div>
            </section>

            <section class="form-section" aria-labelledby="outbound-extra-title">
              <div class="section-heading"><span>04</span><div><strong id="outbound-extra-title">补充信息</strong><small>维护结构化业务字段和本次出库备注</small></div></div>
              <el-form-item :error="customDataError" label="自定义字段"><CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" /></el-form-item>
              <el-form-item label="备注" prop="remark"><el-input v-model="formData.remark" data-field="remark" :maxlength="500" :rows="4" show-word-limit type="textarea" placeholder="补充包装、交接或运输注意事项" /></el-form-item>
            </section>
          </div>

          <aside class="form-rail" aria-label="出库填写提示">
            <section class="rail-card rail-card--accent"><div class="rail-card__eyebrow">填写进度</div><strong>{{ formData.items.length }}</strong><span>项出库明细</span><p>所有明细保存为当前出库草稿的一部分，确认出库前仍可编辑。</p></section>
            <section class="rail-card"><header><Icon icon="ep:connection" /><h3>出库流程</h3></header><ol class="flow-list"><li class="is-current"><i>1</i><div><strong>保存草稿</strong><span>填写并保存当前资料</span></div></li><li><i>2</i><div><strong>确认出库</strong><span>从列表执行库存动作</span></div></li><li><i>3</i><div><strong>签收与质保</strong><span>沿正式业务链继续处理</span></div></li></ol></section>
          </aside>
        </div>
      </el-form>
    </div>
    <template #footer>
      <div class="form-action-bar"><span><Icon icon="ep:lock" /> 当前仅保存草稿；确认出库等状态动作仍在出库列表按原流程执行。</span><div><el-button :disabled="formLoading" @click="dialogVisible = false">取消</el-button><el-button data-test="outbound-submit" :disabled="detailLoading || Boolean(detailErrorMessage)" :loading="formLoading" type="primary" @click="submitForm">保存出库草稿</el-button></div></div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import type { ProjectMaterialVO } from '@/api/project/material'
import { ProjectBaseApi } from '@/api/project/base'
import { ProjectCustomerApi, type ProjectCustomerSimpleVO } from '@/api/project/customer'
import { ProjectWarehouseApi, type ProjectWarehouseVO } from '@/api/project/warehouse'
import { ProjectWarehouseStockApi } from '@/api/project/warehouse/stock'
import { formatDisplayDate } from '@/utils/dateDisplay'
import TaxMoneyFields from '@/views/project/shared/TaxMoneyFields.vue'
import { formatTaxMoney, isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'
import {
  ProjectProductOutboundApi,
  normalizePositiveLong,
  type ProjectProductOutboundRespItemVO,
  type ProjectProductOutboundSaveReqVO,
  type ProjectProductOutboundVO
} from '@/api/project/productOutbound'
import { quantitiesEqual, quantityExceeds } from './quantity.mjs'
import {
  assertSafeEditableOutbound,
  buildOutboundSavePayload,
  createOutboundStockLoader,
  createOpenSession,
  createSubmitLock
} from './outboundActions.mjs'

type EditableOutboundItem = Omit<ProjectProductOutboundRespItemVO, 'materialId' | 'outboundId' | 'taxRate'> & {
  formKey: number
  materialId?: string
  outboundId?: string
  taxRate: string
  taxRateLocked: boolean
  pendingMaterialId?: string
  selectedMaterial?: ProjectMaterialVO
  warehouseError?: string
  availableStock?: number | string
  stockLoading?: boolean
  stockError?: string
}

interface OutboundFormData {
  id?: string
  outboundNo: string
  projectId?: string
  customerName: string
  outboundDate: string
  vehicleNo: string
  remark: string
  customData: Record<string, unknown>
  items: EditableOutboundItem[]
}

const message = useMessage()
const emit = defineEmits<{ success: [] }>()

const dialogVisible = ref(false)
const detailLoading = ref(false)
const formLoading = ref(false)
const formRef = ref<FormInstance>()
const customDataError = ref('')
const customFieldsValid = ref(true)
const projectIdError = ref('')
const materialIdErrors = ref<string[]>([])
const detailErrorMessage = ref('')
const submitErrorMessage = ref('')
const detailSourceId = ref<string>()
const currentWarehouseId = ref('')
const currentWarehouse = ref<ProjectWarehouseVO>()
let formItemKey = 0
const formData = reactive<OutboundFormData>(createEmptyForm())
const submitOnce = createSubmitLock()
const openSession = createOpenSession()
const dialogTitle = computed(() => (formData.id ? '编辑出库草稿' : '新增出库草稿'))
const warehouseLoading = ref(false)
const warehouseError = ref('')
const customerOptions = ref<ProjectCustomerSimpleVO[]>([])
const customerLoading = ref(false)
const customerError = ref('')
let customerRequest = 0
const loadCustomers = async () => {
  const request = ++customerRequest
  customerLoading.value = true
  customerError.value = ''
  customerOptions.value = []
  try {
    const options = await ProjectCustomerApi.getCustomerSimpleList()
    if (request === customerRequest && dialogVisible.value) customerOptions.value = options
  } catch (error) {
    if (request !== customerRequest || !dialogVisible.value) return
    customerError.value = '出库客户加载失败，请重新加载客户'
    console.error('出库客户加载失败：', error)
  } finally {
    if (request === customerRequest) customerLoading.value = false
  }
}
let formGeneration = 0
let warehouseRequest = 0
watch(dialogVisible, (visible) => {
  if (!visible) {
    formGeneration++
    customerRequest++
    customerOptions.value = []
    customerError.value = ''
    customerLoading.value = false
  }
}, { flush: 'sync' })
const loadRowStock = createOutboundStockLoader({
  getStock: (warehouseId: string, materialId: string) => {
    if (!dialogVisible.value || detailErrorMessage.value || warehouseLoading.value || warehouseError.value
      || !currentWarehouse.value || warehouseId !== currentWarehouseId.value) {
      throw new Error('出库库存查询的仓库与当前可用仓库不一致')
    }
    return ProjectWarehouseStockApi.getStock(currentWarehouseId.value, materialId)
  },
  getRows: () => formData.items,
  getGeneration: () => formGeneration
})
const loadWarehouses = async () => {
  const generation = ++formGeneration, request = ++warehouseRequest
  const isCurrent = () => generation === formGeneration && request === warehouseRequest
  warehouseLoading.value = true
  warehouseError.value = ''
  currentWarehouse.value = undefined
  formData.items.forEach((row) => { row.availableStock = undefined; row.stockLoading = false; row.stockError = '' })
  try {
    const items = await ProjectWarehouseApi.getWarehouseSimpleList()
    if (!isCurrent()) return
    const warehouses = items.filter((item) => item.status === 0).map((item) => {
      const id = normalizePositiveLong(item.id)
      if (!id || !item.name?.trim()) throw new Error('仓库选项缺少有效编号或名称')
      return { ...item, id }
    })
    currentWarehouse.value = warehouses.find((warehouse) => warehouse.id === currentWarehouseId.value)
    if (!currentWarehouse.value) {
      warehouseError.value = '当前出库仓库不可用或已停用，请返回仓库详情核对'
      return
    }
    formData.items.forEach((row) => {
      if (row.warehouseId === currentWarehouseId.value) {
        row.warehouseName = currentWarehouse.value!.name
        row.warehouseCode = currentWarehouse.value!.code
      }
    })
  } catch (error) {
    if (!isCurrent()) return
    warehouseError.value = '出库仓库加载失败，请重新加载仓库'
    console.error('出库仓库加载失败：', error)
  } finally {
    if (isCurrent()) warehouseLoading.value = false
  }
  if (isCurrent() && dialogVisible.value && currentWarehouse.value && !detailErrorMessage.value) {
    formData.items.forEach((row) => { void loadRowStock(row) })
  }
}
const handleMaterialIdChange = (row: EditableOutboundItem, value: unknown) => {
  const materialId = normalizePositiveLong(value) || ''
  if (materialId === row.materialId) return
  if (isMaterialFieldLocked(row, 'referencePrice')) row.unitPrice = ''
  row.materialId = materialId
  row.pendingMaterialId = materialId || undefined
  row.selectedMaterial = undefined
  return loadRowStock(row)
}

const projectGeneratedDate = ref('')
const projectDateLoading = ref(false)
const projectDateError = ref('')
const projectDateReload = ref(0)
watch([() => formData.projectId, projectDateReload], async ([projectId], _previous, onCleanup) => {
  let current = true
  onCleanup(() => { current = false })
  projectGeneratedDate.value = ''
  projectDateError.value = ''
  projectDateLoading.value = false
  if (!projectId) return
  projectDateLoading.value = true
  try {
    const project = await ProjectBaseApi.getProject(projectId)
    if (current) projectGeneratedDate.value = formatDisplayDate(project.createTime, '')
  } catch (error) {
    if (current) projectDateError.value = error instanceof Error ? error.message : '项目生成日期加载失败'
  } finally {
    if (current) projectDateLoading.value = false
  }
}, { flush: 'sync' })

const formRules: FormRules = {
  outboundNo: [{ required: true, message: '请输入出库单号', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  outboundDate: [{ required: true, message: '请选择出库日期', trigger: 'change' }]
}

function createEmptyItem(): EditableOutboundItem {
  return { formKey: ++formItemKey, materialId: '', warehouseId: currentWarehouseId.value, warehouseName: currentWarehouse.value?.name, warehouseCode: currentWarehouse.value?.code, productName: '', specModel: '', unit: '', qty: '', unitPrice: '', taxRate: '0', taxRateLocked: false, remark: '' }
}

type MaterialAutofillField = 'materialName' | 'specModel' | 'unit' | 'referencePrice'
const materialFieldValue = (material: ProjectMaterialVO | undefined, field: MaterialAutofillField) => {
  const value = material?.[field]
  return value == null ? '' : String(value).trim()
}
const isMaterialFieldLocked = (row: EditableOutboundItem, field: MaterialAutofillField) => Boolean(materialFieldValue(row.selectedMaterial, field))
const handleOutboundMaterialChange = (row: EditableOutboundItem, material?: ProjectMaterialVO) => {
  if (!material || normalizePositiveLong(material.id) !== row.materialId) return
  row.selectedMaterial = material
  // Reopening a saved row loads its material label without replacing the document price.
  if (row.pendingMaterialId !== row.materialId) return
  row.pendingMaterialId = undefined
  const fields = [
    ['materialName', 'productName'],
    ['specModel', 'specModel'],
    ['unit', 'unit'],
    ['referencePrice', 'unitPrice']
  ] as const
  for (const [source, target] of fields) {
    const value = materialFieldValue(material, source)
    if (value) row[target] = value
  }
}

function createEmptyForm(): OutboundFormData {
  return {
    outboundNo: '',
    projectId: '',
    customerName: '',
    outboundDate: '',
    vehicleNo: '',
    remark: '',
    customData: {},
    items: [createEmptyItem()]
  }
}

const validateQuantity: FormItemRule['validator'] = (_rule, value, callback) => {
  try {
    if (quantitiesEqual(value, 0) || !quantityExceeds(value, 0)) {
      callback(new Error('出库数量必须大于 0'))
      return
    }
    callback()
  } catch {
    callback(new Error('请输入有效的出库数量'))
  }
}

const resetForm = () => {
  Object.assign(formData, createEmptyForm())
  delete formData.id
  customDataError.value = ''
  customFieldsValid.value = true
  projectIdError.value = ''
  materialIdErrors.value = []
  detailErrorMessage.value = ''
  submitErrorMessage.value = ''
  detailSourceId.value = undefined
}
const appendItem = () => formData.items.push(createEmptyItem())
const removeItem = (index: number) => {
  formData.items.splice(index, 1)
  if (formData.items.length === 0) appendItem()
}

const open = async ({ mode, id, warehouseId }: { mode: 'create' | 'update'; id?: string; warehouseId: string }) => {
  const sessionId = openSession.begin()
  dialogVisible.value = false
  formGeneration++
  currentWarehouseId.value = normalizePositiveLong(warehouseId) || ''
  currentWarehouse.value = undefined
  warehouseError.value = ''
  detailLoading.value = false
  resetForm()
  detailErrorMessage.value = ''
  if (!currentWarehouseId.value) {
    message.error('请先进入具体仓库，再办理成品出库')
    return
  }
  if (mode === 'update') {
    if (!id || !normalizePositiveLong(id)) {
      message.error('编辑出库草稿失败：缺少有效单据编号')
      return
    }
    detailSourceId.value = id
    formData.id = id
    detailLoading.value = true
    try {
      const applied = await openSession.run(sessionId, {
        request: () => ProjectProductOutboundApi.getOutbound(id),
        onSuccess: (outbound: ProjectProductOutboundVO) => {
          Object.assign(formData, {
            ...outbound,
            customerName: outbound.customerName ?? '',
            vehicleNo: outbound.vehicleNo ?? '',
            remark: outbound.remark ?? '',
            customData: outbound.customData ? { ...outbound.customData } : {},
            items: outbound.items.map((item) => ({
              ...item,
              formKey: ++formItemKey,
              materialId: normalizePositiveLong(item.materialId),
              warehouseId: normalizePositiveLong(item.warehouseId) || '',
              taxRate: taxRateText(item.taxRate),
              taxRateLocked: isTaxRateLocked(item.taxRate)
            }))
          })
          try {
            assertSafeEditableOutbound(formData, currentWarehouseId.value)
          } catch (error) {
            detailErrorMessage.value = error instanceof Error ? error.message : '原出库明细仓库校验失败，请核对原单据'
          }
        },
        onFinally: () => {
          detailLoading.value = false
        }
      })
      if (!applied) return
    } catch (error) {
      if (!openSession.isCurrent(sessionId)) return
      detailErrorMessage.value = '出库详情加载失败，请重新加载'
      console.error('出库详情加载失败：', error)
      detailLoading.value = false
    }
  }
  if (!openSession.isCurrent(sessionId)) return
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  await Promise.all([loadWarehouses(), loadCustomers()])
}

const retryLoad = () => {
  if (detailSourceId.value) void open({ mode: 'update', id: detailSourceId.value, warehouseId: currentWarehouseId.value })
}

const submitForm = async () => {
  await submitOnce(async () => {
    formLoading.value = true
    submitErrorMessage.value = ''
    try {
      if (!dialogVisible.value || detailLoading.value || detailErrorMessage.value) return
      if (customerLoading.value || customerError.value) {
        submitErrorMessage.value = customerLoading.value ? '出库客户加载中，请稍后保存' : customerError.value
        return
      }
      const valid = await formRef.value?.validate()
      if (valid === false) return
      projectIdError.value = ''
      materialIdErrors.value = []
      const normalizedProjectId = normalizePositiveLong(formData.projectId)
      if (!normalizedProjectId) {
        projectIdError.value = '请选择项目'
        return
      }
      const invalidMaterialIndex = formData.items.findIndex((item) => !normalizePositiveLong(item.materialId))
      if (invalidMaterialIndex >= 0) {
        materialIdErrors.value[invalidMaterialIndex] = '请选择有效物料'
        return
      }
      const invalidTaxIndex = formData.items.findIndex((item) => taxRateError(item.taxRate))
      if (invalidTaxIndex >= 0) {
        message.warning(`成品出库草稿未保存，第 ${invalidTaxIndex + 1} 项${taxRateError(formData.items[invalidTaxIndex].taxRate)}`)
        return
      }
      formData.projectId = normalizedProjectId
      formData.items.forEach((item) => { item.materialId = normalizePositiveLong(item.materialId) })
      if (warehouseLoading.value || warehouseError.value || !currentWarehouse.value) {
        submitErrorMessage.value = warehouseLoading.value ? '出库仓库加载中，请稍后保存' : warehouseError.value || '当前出库仓库未加载，请先重新加载仓库'
        return
      }
      let invalidWarehouse = false
      formData.items.forEach((item) => {
        const id = normalizePositiveLong(item.warehouseId)
        item.warehouseError = !id ? '出库明细仓库缺失，请核对原单据' : id !== currentWarehouseId.value ? '明细仓库与当前仓库不一致，不能跨仓办理出库' : ''
        if (item.warehouseError) invalidWarehouse = true
        else item.warehouseId = id!
      })
      if (invalidWarehouse) return

      customDataError.value = ''
      if (!customFieldsValid.value) {
        customDataError.value = '请先修正自定义字段中的空名称或重复名称'
        return
      }
      const data = {
        ...buildOutboundSavePayload(formData, currentWarehouseId.value),
        ...(Object.keys(formData.customData).length ? { customData: { ...formData.customData } } : {})
      } as ProjectProductOutboundSaveReqVO
      if (formData.id) {
        const updated = await ProjectProductOutboundApi.updateOutbound(data)
        if (updated !== true) throw new Error('出库草稿更新未成功')
        message.success('出库草稿已更新')
      } else {
        const createdId = await ProjectProductOutboundApi.createOutbound(data)
        if (!normalizePositiveLong(createdId)) throw new Error('出库草稿创建未返回有效编号')
        message.success('出库草稿已创建')
      }
      dialogVisible.value = false
      emit('success')
    } catch (error) {
      submitErrorMessage.value = error instanceof Error ? error.message : '出库草稿保存失败，已保留当前内容，请重试'
    } finally {
      formLoading.value = false
    }
  })
}

onBeforeUnmount(() => { customerRequest++ })

defineExpose({ open })
</script>

<style scoped>
.outbound-form-shell {
  --ui-navy-950: #06244a;
  --ui-navy-900: #0b2a55;
  --ui-navy-800: #173f73;
  --ui-blue-600: #2878e8;
  --ui-blue-500: #3488f4;
  --ui-gold-700: #b97712;
  --ui-gold-600: #c88a24;
  --ui-gold-400: #e6b95c;
  --ui-gold-050: #fff7e8;
  --ui-success: #1f9d6a;
  --ui-danger: #e34949;
  --ui-canvas: #f4f7fb;
  --ui-surface: #fff;
  --ui-border: #dde5ef;
  --ui-text: #102a4c;
  --ui-text-secondary: #60738d;
  --ui-radius-sm: 8px;
  --ui-radius-md: 12px;
  --ui-radius-lg: 16px;
  --ui-shadow-card: 0 2px 8px rgb(14 42 82 / 6%), 0 12px 30px rgb(14 42 82 / 5%);
  display: grid;
  gap: 16px;
  color: var(--ui-text);
  font-family: 'HarmonyOS Sans SC', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.form-intro { position: relative; display: flex; align-items: center; gap: 16px; min-height: 108px; padding: 20px 22px 22px 24px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: linear-gradient(118deg, var(--ui-surface) 0%, #f5f8fc 70%, var(--ui-gold-050) 100%); box-shadow: var(--ui-shadow-card); }
.form-intro::after { position: absolute; right: 28%; bottom: 0; width: 32%; height: 1px; background: var(--ui-gold-400); content: ''; }
.form-intro::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.form-intro__mark { display: inline-flex; width: 52px; height: 52px; flex: 0 0 52px; align-items: center; justify-content: center; border: 1px solid #ecd8ad; border-radius: var(--ui-radius-md); color: var(--ui-gold-700); background: var(--ui-gold-050); font-size: 24px; }
.form-intro__copy { display: grid; min-width: 0; gap: 5px; }
.form-intro__eyebrow, .rail-card__eyebrow { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.form-intro__copy strong { color: var(--ui-navy-950); font-size: 22px; font-weight: 700; line-height: 1.25; letter-spacing: -.02em; }
.form-intro__copy p { margin: 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.form-intro__status { display: grid; min-width: 94px; margin-left: auto; gap: 4px; padding-left: 18px; border-left: 1px solid var(--ui-border); text-align: right; }
.form-intro__status span { color: var(--ui-navy-800); font-size: 12px; font-weight: 700; }
.form-intro__status small { color: var(--ui-text-secondary); font-size: 11px; }
.form-alert { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px 12px; margin: 0; color: var(--el-color-danger); line-height: 1.5; overflow-wrap: anywhere; }
.outbound-form { min-width: 0; padding-bottom: 2px; }
.form-layout { display: grid; grid-template-columns: minmax(0, 1fr) 248px; align-items: start; gap: 16px; }
.form-main { min-width: 0; }
.form-section { margin-top: 16px; padding: 20px 22px 4px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.form-main > .form-section:first-child { margin-top: 0; }
.form-section--items { overflow: hidden; padding-bottom: 16px; }
.section-heading { display: flex; align-items: center; gap: 12px; margin-bottom: 19px; padding-bottom: 14px; border-bottom: 1px solid var(--ui-border); }
.section-heading > span { display: grid; width: 34px; height: 34px; flex: none; place-items: center; border: 1px solid var(--ui-gold-400); border-radius: 50%; color: var(--ui-gold-700); font-family: 'DIN Alternate', 'Arial Narrow', sans-serif; font-size: 13px; font-weight: 700; }
.section-heading > div { display: grid; min-width: 0; flex: 1; gap: 3px; }
.section-heading strong { color: var(--ui-navy-900); font-size: 16px; font-weight: 700; }
.section-heading small { overflow: hidden; color: var(--ui-text-secondary); font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.section-heading em { padding: 4px 8px; border-radius: 999px; color: var(--ui-gold-700); background: var(--ui-gold-050); font-size: 11px; font-style: normal; white-space: nowrap; }
.section-heading--items .el-button { flex: none; }
.section-heading--items :deep(.el-icon) { margin-right: 4px; }
.form-grid { display: grid; gap: 0 18px; }
.form-grid--four { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.outbound-form :deep(.el-form-item__label) { color: var(--ui-text); font-weight: 600; }
.outbound-form :deep(.el-input), .outbound-form :deep(.el-select), .outbound-form :deep(.el-date-editor) { width: 100%; }
.outbound-form :deep(.el-input__wrapper), .outbound-form :deep(.el-select__wrapper), .outbound-form :deep(.el-textarea__inner) { box-shadow: 0 0 0 1px var(--ui-border) inset; transition: box-shadow 160ms ease, background-color 160ms ease; }
.outbound-form :deep(.el-input__wrapper:hover), .outbound-form :deep(.el-select__wrapper:hover), .outbound-form :deep(.el-textarea__inner:hover) { box-shadow: 0 0 0 1px #b8c9dd inset; }
.outbound-form :deep(.el-input__wrapper:focus-within), .outbound-form :deep(.el-select__wrapper:focus-within), .outbound-form :deep(.el-textarea__inner:focus) { box-shadow: 0 0 0 2px rgb(52 136 244 / 22%) inset, 0 0 0 1px var(--ui-blue-500) inset; }
.outbound-item { min-width: 0; padding: 14px 16px 0; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); }
.outbound-item + .outbound-item { margin-top: 12px; }
.outbound-item__heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; color: var(--ui-navy-800); font-size: 13px; }
.outbound-item__fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 150px), 1fr)); column-gap: 14px; }
.outbound-item__fields > :deep(.el-form-item) { min-width: 0; overflow-wrap: anywhere; }
.outbound-item__remark { grid-column: 1 / -1; }
.stock-cell { display: grid; gap: 4px; color: var(--ui-text-secondary); font-size: 12px; }
.stock-cell__error { color: var(--ui-danger); }
.table-help { display: flex; align-items: center; justify-content: flex-end; margin: 12px 0 0; line-height: 1.5; }
.table-help strong { color: var(--ui-navy-800); font-size: 12px; white-space: nowrap; }
.form-rail { display: grid; position: sticky; top: 12px; gap: 12px; }
.rail-card { padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.rail-card--accent { position: relative; overflow: hidden; background: var(--ui-navy-900); color: #fff; }
.rail-card--accent::after { position: absolute; right: -24px; bottom: 20px; width: 110px; height: 110px; border: 1px solid rgb(230 185 92 / 42%); border-radius: 50%; box-shadow: 0 0 0 12px rgb(230 185 92 / 10%), 0 0 0 24px rgb(230 185 92 / 7%); content: ''; }
.rail-card--accent .rail-card__eyebrow { color: var(--ui-gold-400); }
.rail-card--accent > strong { display: block; margin-top: 9px; color: #fff; font-family: 'DIN Alternate', 'Arial Narrow', sans-serif; font-size: 34px; line-height: 1; }
.rail-card--accent > span { display: block; margin-top: 5px; color: #d8e5f5; font-size: 12px; }
.rail-card p { margin: 12px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.7; }
.rail-card--accent p { position: relative; z-index: 1; color: #c3d3e7; }
.rail-card header { display: flex; align-items: center; gap: 8px; padding-bottom: 12px; border-bottom: 1px solid var(--ui-border); color: var(--ui-blue-600); }
.rail-card header h3 { margin: 0; color: var(--ui-navy-900); font-size: 14px; }
.flow-list { display: grid; position: relative; gap: 16px; margin: 16px 0 0; padding: 0; list-style: none; }
.flow-list::before { position: absolute; top: 16px; bottom: 16px; left: 13px; width: 1px; background: var(--ui-border); content: ''; }
.flow-list li { display: grid; position: relative; grid-template-columns: 27px minmax(0, 1fr); align-items: start; gap: 9px; }
.flow-list i { z-index: 1; display: grid; width: 27px; height: 27px; place-items: center; border: 1px solid var(--ui-border); border-radius: 50%; color: var(--ui-text-secondary); background: var(--ui-surface); font-size: 11px; font-style: normal; }
.flow-list li.is-current i { border-color: var(--ui-gold-400); color: var(--ui-gold-700); background: var(--ui-gold-050); }
.flow-list div { display: grid; gap: 3px; padding-top: 2px; }
.flow-list strong { color: var(--ui-navy-900); font-size: 12px; }
.flow-list span { color: var(--ui-text-secondary); font-size: 11px; line-height: 1.5; }
.form-action-bar { display: flex; align-items: center; justify-content: space-between; gap: 20px; text-align: left; }
.form-action-bar > span { display: inline-flex; align-items: center; gap: 6px; color: var(--ui-text-secondary); font-size: 12px; }
.form-action-bar > span :deep(.el-icon) { color: var(--ui-gold-700); }
:deep(.outbound-dialog .el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid var(--ui-border); background: rgb(255 255 255 / 96%); backdrop-filter: blur(8px); }
:deep(.outbound-dialog .el-dialog__body) { max-height: min(72vh, 760px); overflow-y: auto; padding: 18px 22px 24px; background: var(--ui-canvas); }

@media (max-width: 1199px) {
  .form-layout { grid-template-columns: minmax(0, 1fr) 220px; }
  .form-grid--four { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 1023px) {
  .form-layout { grid-template-columns: 1fr; }
  .form-rail { position: static; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .form-grid--three { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 767px) {
  .form-intro { align-items: flex-start; padding: 18px 16px 20px 18px; }
  .form-intro__mark { width: 44px; height: 44px; flex-basis: 44px; font-size: 20px; }
  .form-intro__copy strong { font-size: 18px; }
  .form-intro__status { display: none; }
  .form-section { padding: 17px 16px 3px; }
  .form-section--items { padding-bottom: 14px; }
  .form-grid--four, .form-grid--three { grid-template-columns: 1fr; }
  .section-heading { align-items: flex-start; }
  .section-heading--items { flex-wrap: wrap; }
  .section-heading--items .el-button { width: 100%; }
  .section-heading small { white-space: normal; }
  .form-rail { grid-template-columns: 1fr; }
  .form-action-bar { align-items: stretch; flex-direction: column; gap: 12px; }
  .form-action-bar > div { display: grid; grid-template-columns: 1fr 1.35fr; }
  :deep(.outbound-dialog .el-dialog__body) { max-height: 70vh; padding: 14px 12px 20px; }
  :deep(.outbound-dialog .el-dialog__footer) { padding: 12px; }
}
@media (prefers-reduced-motion: reduce) {
  .outbound-form-shell *, .outbound-form-shell *::before, .outbound-form-shell *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; }
}
</style>
