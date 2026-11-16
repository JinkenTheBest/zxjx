<template>
  <Dialog
    v-model="dialogVisible"
    class="material-requisition-dialog"
    :before-close="beforeClose"
    :title="dialogTitle"
    width="min(1120px, calc(100vw - 32px))"
  >
    <div class="form-intro">
      <span>领料申请</span>
      <div>
        <strong>{{ mode === 'update' ? '维护领料申请草稿' : '创建领料申请' }}</strong>
        <p>先选择项目或公司归属，每条明细先选仓库，再选择本仓物料并填写数量；带 * 的字段为必填项。</p>
      </div>
    </div>

    <div v-if="loadErrorMessage" class="form-error-state" role="alert">
      <el-alert :closable="false" :title="loadErrorMessage" show-icon type="error" />
      <el-button plain type="primary" @click="retryLoad">重新加载</el-button>
    </div>

    <el-form
      v-else
      ref="formRef"
      v-loading="loadLoading"
      class="requisition-form"
      :model="formData"
      :rules="formRules"
      label-position="top"
      @submit.prevent
    >
      <el-alert
        v-if="submitErrorMessage"
        class="submit-error"
        :closable="false"
        :title="submitErrorMessage"
        show-icon
        type="error"
      />

      <section class="form-section">
        <div class="section-heading">
          <span>01</span>
          <div>
            <strong>申请归属</strong>
            <small>明确成本归属、申请人和部门</small>
          </div>
        </div>
        <div class="form-grid form-grid--three">
          <el-form-item label="申请单号" prop="requisitionNo">
            <el-input v-model="formData.requisitionNo" data-field="requisitionNo" maxlength="64" placeholder="例如：LL-2026-001" />
          </el-form-item>
          <el-form-item label="成本归属" prop="ownerType">
            <el-select v-model="formData.ownerType" data-field="ownerType" placeholder="请选择项目或公司" @change="onOwnerTypeChange">
              <el-option label="项目" value="PROJECT" />
              <el-option label="公司" value="COMPANY" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="formData.ownerType === 'PROJECT'" label="项目名称" prop="projectId" required>
            <ProjectSelect v-model="formData.projectId" class="!w-100%" data-field="projectId" placeholder="请选择或检索项目/订单" />
          </el-form-item>
          <ApplicantDeptFields
            v-model:user-id="formData.applicantUserId"
            v-model:dept-id="formData.applicantDeptId"
            :dept-required="false"
            disabled
          />
        </div>
      </section>

      <section class="form-section">
        <div class="section-heading">
          <span>02</span>
          <div>
            <strong>申请说明</strong>
            <small>说明领料用途，并维护业务补充字段</small>
          </div>
        </div>
        <el-form-item label="领料原因" prop="reason">
          <el-input v-model="formData.reason" data-field="reason" :maxlength="1000" :rows="4" placeholder="说明领料用途、生产环节和紧急程度" show-word-limit type="textarea" />
        </el-form-item>
        <el-form-item :error="customDataError" label="自定义字段">
          <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
        </el-form-item>
      </section>

      <section class="form-section form-section--items">
        <div class="section-heading section-heading--items">
          <span>03</span>
          <div>
            <strong>领料明细</strong>
            <small>数量只取整数，小数部分直接舍去；实际成本以审批出库的批次取价为准</small>
          </div>
          <el-button data-test="requisition-add-item" plain type="primary" @click="addItem"><Icon icon="ep:plus" />新增明细</el-button>
        </div>
        <div v-if="warehouseError" class="warehouse-error" role="alert">
          <el-alert :title="warehouseError" :closable="false" show-icon type="error" />
          <el-button :loading="warehouseLoading" plain type="primary" @click="loadWarehouses">重试仓库</el-button>
        </div>
        <el-table class="item-table" :data="formData.items" empty-text="请新增领料明细" table-layout="fixed">
          <el-table-column align="center" label="序号" type="index" width="64" />
          <el-table-column label="仓库 *" min-width="200">
            <template #default="{ row: item, $index }">
              <el-select v-model="item.warehouseId" :data-field="`items.${$index}.warehouseId`" filterable clearable :loading="warehouseLoading" placeholder="请选择仓库" @change="onWarehouseSelection(item)">
                <el-option v-if="item.warehouseId && !warehouseOptions.some(option => option.id === item.warehouseId)" :value="item.warehouseId" :label="`${item.warehouseName || '原仓库'}（不可用）`" disabled />
                <el-option v-for="option in warehouseOptions" :key="option.id" :value="option.id" :label="option.name" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="物料 *" min-width="260">
            <template #default="{ row: item, $index }"><RequisitionMaterialSelect v-model="item.materialId" :warehouse-id="item.warehouseId" :active="dialogVisible" :disabled="warehouseLoading || !!warehouseError || !warehouseOptions.some(option => option.id === item.warehouseId)" :data-field="`items.${$index}.materialId`" @update:model-value="onMaterialSelection(item)" /></template>
          </el-table-column>
          <el-table-column label="所选仓可用库存" min-width="180">
            <template #default="{ row: item }">
              <span v-if="item.stockLoading" class="field-help">正在读取库存…</span>
              <div v-else-if="item.stockError" class="stock-error" role="alert"><span>{{ item.stockError }}</span><el-button link type="primary" @click="loadItemStock(item)">重试</el-button></div>
              <span v-else-if="item.availableStock !== undefined">{{ item.availableStock }} {{ item.stockUnit }}</span>
              <span v-else class="field-help">请先选择仓库，再选择物料</span>
            </template>
          </el-table-column>
          <el-table-column label="数量 *" min-width="190">
            <template #default="{ row: item, $index }"><el-input v-model="item.qty" :data-field="`items.${$index}.qty`" inputmode="numeric" maxlength="23" placeholder="请输入正整数，最多14位" @change="normalizeItemQuantity(item)" /></template>
          </el-table-column>
          <el-table-column label="备注" min-width="220">
            <template #default="{ row: item, $index }"><el-input v-model="item.remark" :data-field="`items.${$index}.remark`" :maxlength="500" placeholder="选填" /></template>
          </el-table-column>
          <el-table-column align="center" fixed="right" label="操作" width="88">
            <template #default="{ $index }"><el-button :data-test="`requisition-remove-item-${$index}`" :disabled="formData.items.length === 1" link type="danger" @click="removeItem($index)">删除</el-button></template>
          </el-table-column>
        </el-table>
        <el-alert v-if="stockValidationMessage" :title="stockValidationMessage" :closable="false" show-icon type="error" />
        <p class="table-help">同仓同物料按合计数量检查库存，不会从其他仓库自动补足；保存、提交和审批时均校验库存。</p>
      </section>
    </el-form>

    <template #footer>
      <div class="form-action-bar">
        <span>保存失败时，当前填写内容会保留。</span>
        <div>
          <el-button :disabled="submitLoading" @click="dialogVisible = false">取消</el-button>
          <el-button data-test="requisition-submit" :disabled="submitLoading || loadLoading || !!loadErrorMessage || warehouseLoading || !!warehouseError || formData.items.some(item => item.stockLoading)" :loading="submitLoading" type="primary" @click="submitForm">
            保存领料申请
          </el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectMaterialRequisitionApi,
  type ProjectMaterialRequisitionSaveReqVO,
  type ProjectMaterialRequisitionUpdateReqVO,
  type ProjectMaterialRequisitionVO
} from '@/api/project/materialRequisition'
import ApplicantDeptFields from '@/components/ApplicantDeptFields/index.vue'
import { useUserStore } from '@/store/modules/user'
import RequisitionMaterialSelect from './RequisitionMaterialSelect.vue'
import { ProjectWarehouseApi, type ProjectWarehouseVO } from '@/api/project/warehouse'
import { ProjectWarehouseStockApi } from '@/api/project/warehouse/stock'
import { buildRequisitionItemPayloads, createAtomicActionLock, createDetailSession, createRequisitionStockLoader } from './materialRequisitionRules.mjs'

defineOptions({ name: 'ProjectMaterialRequisitionForm' })

type FormMode = 'create' | 'update'
interface FormItem {
  id?: string
  materialId: string
  warehouseId: string
  warehouseName: string
  availableStock?: number | string
  stockUnit: string
  stockLoading: boolean
  stockError: string
  qty: string
  remark: string
}
interface FormData {
  id?: string
  requisitionNo: string
  ownerType: '' | 'PROJECT' | 'COMPANY'
  projectId: string
  applicantUserId: string
  applicantDeptId: string
  reason: string
  customData: Record<string, unknown>
  items: FormItem[]
}

const LONG_MAX = '9223372036854775807'
const POSITIVE_LONG_PATTERN = /^[1-9]\d{0,18}$/
const DECIMAL_PATTERN = /^[+-]?\d+(?:\.\d+)?$/

const normalizePositiveLong = (value: unknown) => {
  const normalized = String(value ?? '').trim().replace(/^0+/, '')
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}

const inspectDecimal = (value: string, precision: number, scale: number) => {
  const text = value.trim()
  if (!DECIMAL_PATTERN.test(text)) return undefined
  const sign = text.startsWith('-') ? -1n : 1n
  const unsigned = text.replace(/^[+-]/, '')
  const [integerPart, fractionPart = ''] = unsigned.split('.')
  const significantInteger = integerPart.replace(/^0+/, '') || '0'
  if (fractionPart.length > scale || significantInteger.length > precision - scale) return undefined
  const scaled = BigInt(`${integerPart}${fractionPart.padEnd(scale, '0')}`)
  return sign * scaled
}

const normalizeItemQuantity = (item: FormItem) => {
  const text = item.qty.trim()
  const match = text.match(/^([+-]?)(\d*)(?:\.\d*)?$/)
  if (match && /\d/.test(text)) item.qty = `${match[1]}${match[2] || '0'}`
}

const validateItemStock = (items: FormItem[]) => {
  const scopes = new Map<string, { quantity: bigint; available: bigint; availableText: string }>()
  for (const [index, item] of items.entries()) {
    const quantity = inspectDecimal(item.qty, 14, 0)
    if (!item.warehouseId || !item.materialId || quantity === undefined || quantity <= 0n) continue
    const row = index + 1
    if (item.stockLoading) return `第 ${row} 条明细的库存正在读取，请稍后保存`
    if (item.stockError) return `第 ${row} 条明细的库存读取失败，请重试`
    const available = item.availableStock == null ? undefined : inspectDecimal(String(item.availableStock), 18, 4)
    if (available === undefined || available < 0n) return `第 ${row} 条明细的库存数据无效，请重新读取库存`
    const key = `${item.warehouseId}:${item.materialId}`
    const previous = scopes.get(key)
    const total = (previous?.quantity ?? 0n) + quantity * 10000n
    const minimum = previous && previous.available < available ? previous.available : available
    const availableText = previous && previous.available < available ? previous.availableText : String(item.availableStock)
    scopes.set(key, { quantity: total, available: minimum, availableText })
    if (total > minimum) return `第 ${row} 条明细库存不足：本仓同物料申请合计 ${total / 10000n}，可用库存 ${availableText}`
  }
  return undefined
}

const validateItemValues = (items: FormItem[]) => {
  if (!items.length) return '至少需要一条领料明细'
  for (const [index, item] of items.entries()) {
    const row = index + 1
    if (!normalizePositiveLong(item.materialId)) return `第 ${row} 条明细请选择物料`
    if (!normalizePositiveLong(item.warehouseId)) return `第 ${row} 条明细请选择仓库`
    if (!warehouseOptions.value.some(option => option.id === item.warehouseId)) return `第 ${row} 条明细的仓库不可用，请重新选择仓库`
    const quantity = inspectDecimal(item.qty, 14, 0)
    if (quantity === undefined) return `第 ${row} 条明细的数量须为整数，最多14位`
    if (quantity <= 0n) return `第 ${row} 条明细的数量必须大于 0`
  }
  return validateItemStock(items)
}

const message = useMessage()
const userStore = useUserStore()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const mode = ref<FormMode>('create')
const sourceId = ref<string>()
const loadLoading = ref(false)
const loadErrorMessage = ref('')
const submitLoading = ref(false)
const submitErrorMessage = ref('')
const formRef = ref<FormInstance>()
const detailSession = createDetailSession()
const formActionLock = createAtomicActionLock()
const formSessionId = ref(formActionLock.startSession())
const customFieldsValid = ref(true)
const customDataError = computed(() => customFieldsValid.value ? '' : '请先修正自定义字段中的空名称或重复名称')
const warehouseOptions = ref<ProjectWarehouseVO[]>([])
const warehouseLoading = ref(false)
const warehouseError = ref('')
let warehouseRequestId = 0
const loadWarehouses = async () => {
  const sessionId = formSessionId.value
  const requestId = ++warehouseRequestId
  const isCurrent = () => dialogVisible.value && formActionLock.isCurrent(sessionId) && requestId === warehouseRequestId
  warehouseLoading.value = true
  warehouseError.value = ''
  warehouseOptions.value = []
  try {
    const options = await ProjectWarehouseApi.getWarehouseSimpleList()
    if (isCurrent()) warehouseOptions.value = options.map(option => ({ ...option, id: String(option.id) }))
  } catch (error) {
    if (isCurrent()) {
      warehouseError.value = '领料仓库选项加载失败，请重试。'
      console.error('领料仓库选项加载失败：', error)
    }
  } finally {
    if (isCurrent()) warehouseLoading.value = false
  }
}

const onMaterialSelection = (item: FormItem) => {
  void loadItemStock(item)
}

const createItem = (): FormItem => ({ materialId: '', warehouseId: '', warehouseName: '', stockUnit: '', stockLoading: false, stockError: '', qty: '', remark: '' })
const createFormData = (): FormData => ({
  requisitionNo: '',
  ownerType: '',
  projectId: '',
  applicantUserId: String(userStore.getUser.id || ''),
  applicantDeptId: String(userStore.getUser.deptId || ''),
  reason: '',
  customData: {},
  items: [createItem()]
})
const formData = reactive<FormData>(createFormData())
const stockValidationMessage = computed(() => validateItemStock(formData.items) || '')
const loadItemStock = createRequisitionStockLoader({
  request: (warehouseId, materialId) => ProjectWarehouseStockApi.getStock(warehouseId, materialId, true),
  getItems: () => formData.items,
  getSessionId: () => formSessionId.value,
  isOpen: () => dialogVisible.value
})
const onWarehouseSelection = (item: FormItem) => {
  item.warehouseId = normalizePositiveLong(item.warehouseId) || ''
  item.warehouseName = warehouseOptions.value.find(option => option.id === item.warehouseId)?.name || ''
  item.materialId = ''
  return loadItemStock(item)
}

const validateRequiredLong = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  callback(normalizePositiveLong(value) ? undefined : new Error('请输入有效的正整数 ID'))
}
const validateOwnerType = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  callback(value === 'PROJECT' || value === 'COMPANY' ? undefined : new Error('请选择成本归属'))
}
const validateProject = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  callback(formData.ownerType !== 'PROJECT' || normalizePositiveLong(value) ? undefined : new Error('请选择有效项目'))
}
const onOwnerTypeChange = (ownerType: FormData['ownerType'] = formData.ownerType) => {
  formData.ownerType = ownerType
  if (ownerType !== 'PROJECT') formData.projectId = ''
  formRef.value?.clearValidate(['ownerType', 'projectId'])
}
const formRules = reactive<FormRules>({
  requisitionNo: [{ required: true, message: '请输入申请单号', trigger: 'blur' }],
  ownerType: [{ required: true, validator: validateOwnerType, trigger: 'change' }],
  projectId: [{ validator: validateProject, trigger: ['blur', 'change'] }],
  applicantUserId: [{ required: true, validator: validateRequiredLong, trigger: ['blur', 'change'] }]
})

const dialogTitle = computed(() => mode.value === 'create' ? '新增领料申请' : '编辑领料申请')

const resetForm = () => {
  Object.assign(formData, createFormData())
  delete formData.id
  sourceId.value = undefined
  loadLoading.value = false
  loadErrorMessage.value = ''
  submitLoading.value = false
  submitErrorMessage.value = ''
  customFieldsValid.value = true
  formRef.value?.resetFields()
}

const asLongString = (value: unknown) => value == null ? '' : String(value)

const assignDetail = (detail: ProjectMaterialRequisitionVO) => {
  Object.assign(formData, {
    id: asLongString(detail.id),
    requisitionNo: detail.requisitionNo,
    ownerType: detail.ownerType === 'PROJECT' || detail.ownerType === 'COMPANY' ? detail.ownerType : '',
    projectId: detail.ownerType === 'PROJECT' ? asLongString(detail.projectId) : '',
    applicantUserId: asLongString(detail.applicantUserId),
    applicantDeptId: asLongString(detail.applicantDeptId),
    reason: detail.reason ?? '',
    customData: detail.customData ? { ...detail.customData } : {},
    items: (detail.items ?? []).map((item) => ({
      ...createItem(),
      id: asLongString(item.id),
      materialId: asLongString(item.materialId),
      warehouseId: asLongString(item.warehouseId),
      warehouseName: item.warehouseName || '',
      qty: asLongString(item.qty),
      remark: item.remark ?? ''
    }))
  })
  if (!formData.items.length) formData.items = [createItem()]
  for (const item of formData.items) void loadItemStock(item)
}

const loadDetail = async (sessionId: number, id: string) => {
  await detailSession.run({
    sessionId,
    request: () => ProjectMaterialRequisitionApi.getRequisition(id),
    onStart: () => {
      loadLoading.value = true
      loadErrorMessage.value = ''
    },
    onSuccess: (data: ProjectMaterialRequisitionVO) => assignDetail(data),
    onError: () => {
      loadErrorMessage.value = '领料申请未加载，当前表单内容未被覆盖。请重试。'
    },
    onFinish: () => {
      loadLoading.value = false
    }
  })
}

const retryLoad = async () => {
  if (sourceId.value) await loadDetail(detailSession.start(), sourceId.value)
}

const open = async (formMode: FormMode, id?: string) => {
  if (formMode !== 'create' && formMode !== 'update') {
    message.warning('领料申请不支持变更，请另建申请')
    return
  }
  formSessionId.value = formActionLock.startSession()
  const sessionId = detailSession.start()
  resetForm()
  mode.value = formMode
  sourceId.value = id
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  if (formMode !== 'create' && !sourceId.value) throw new Error('未选择领料申请')
  await Promise.all([loadWarehouses(), formMode !== 'create' ? loadDetail(sessionId, sourceId.value!) : undefined])
}

const beforeClose = (done: () => void) => {
  if (submitLoading.value) {
    message.warning('领料申请正在提交，请等待处理完成')
    return
  }
  formSessionId.value = formActionLock.startSession()
  detailSession.start()
  done()
}

const addItem = () => formData.items.push(createItem())
const removeItem = (index: number) => {
  if (formData.items.length > 1) formData.items.splice(index, 1)
}

const buildPayload = (): ProjectMaterialRequisitionSaveReqVO => {
  const ownerType = formData.ownerType
  if (ownerType !== 'PROJECT' && ownerType !== 'COMPANY') throw new Error('领料申请保存失败：请选择成本归属')
  const projectId = ownerType === 'PROJECT' ? normalizePositiveLong(formData.projectId) : undefined
  if (ownerType === 'PROJECT' && !projectId) throw new Error('领料申请保存失败：请选择有效项目')
  const applicantUserId = normalizePositiveLong(formData.applicantUserId)
  if (!applicantUserId) {
    throw new Error('领料申请主体信息不完整，请检查申请人信息')
  }
  return {
    id: sourceId.value,
    requisitionNo: formData.requisitionNo.trim(),
    ownerType,
    ...(ownerType === 'PROJECT' ? { projectId } : {}),
    applicantUserId,
    ...(formData.applicantDeptId ? { applicantDeptId: formData.applicantDeptId } : {}),
    reason: formData.reason.trim() || undefined,
    customData: Object.keys(formData.customData).length ? { ...formData.customData } : undefined,
    items: buildRequisitionItemPayloads(formData.items).map((item) => ({
      ...(item.id ? { id: item.id } : {}),
      materialId: normalizePositiveLong(item.materialId)!,
      warehouseId: normalizePositiveLong(item.warehouseId)!,
      qty: item.qty,
      remark: item.remark
    }))
  }
}

const submitForm = async () => {
  if (mode.value !== 'create' && mode.value !== 'update') {
    message.warning('领料申请不支持变更，请另建申请')
    return
  }
  const sessionId = formSessionId.value
  await formActionLock.run({
    sessionId,
    action: async () => {
      submitLoading.value = true
      submitErrorMessage.value = ''
      try {
        let valid = false
        try {
          valid = (await formRef.value?.validate()) === true
        } catch {
          valid = false
        }
        if (!valid || !formActionLock.isCurrent(sessionId)) return
        if (warehouseLoading.value || warehouseError.value) {
          message.warning('领料仓库选项尚未就绪，请加载成功后重试')
          return
        }
        if (!customFieldsValid.value) {
          message.warning(customDataError.value)
          return
        }

        formData.requisitionNo = formData.requisitionNo.trim()
        formData.projectId = String(formData.projectId ?? '').trim()
        formData.applicantUserId = formData.applicantUserId.trim()
        formData.applicantDeptId = formData.applicantDeptId.trim()
        for (const item of formData.items) {
          item.materialId = item.materialId.trim()
          item.warehouseId = item.warehouseId.trim()
          item.qty = item.qty.trim()
          normalizeItemQuantity(item)
          item.remark = item.remark.trim()
        }
        if (!formData.requisitionNo) {
          message.warning('申请单号不能为空')
          return
        }
        const itemError = validateItemValues(formData.items)
        if (itemError) {
          message.warning(itemError)
          return
        }

        const payload = buildPayload()
        if (mode.value === 'create') {
          const id = await ProjectMaterialRequisitionApi.createRequisition(payload)
          if (!normalizePositiveLong(id)) throw new Error('领料申请创建未返回有效 ID')
        } else if (mode.value === 'update') {
          if (!sourceId.value) throw new Error('缺少领料申请 ID')
          const result = await ProjectMaterialRequisitionApi.updateRequisition({
            ...payload,
            id: sourceId.value
          } as ProjectMaterialRequisitionUpdateReqVO)
          if (result !== true) throw new Error('领料申请更新未成功')
        }
        if (!formActionLock.isCurrent(sessionId)) return
        message.success(mode.value === 'create' ? '领料申请已创建' : '领料申请已更新')
        dialogVisible.value = false
        emit('success')
      } catch (error) {
        if (formActionLock.isCurrent(sessionId)) {
          submitErrorMessage.value = error instanceof Error ? error.message : '领料申请保存失败，已填写内容仍保留。请重试。'
        }
      } finally {
        if (formActionLock.isCurrent(sessionId)) submitLoading.value = false
      }
    }
  })
}

defineExpose({ open })
</script>

<style scoped>
.form-intro { display: flex; align-items: flex-start; gap: 14px; padding: 17px 19px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: linear-gradient(112deg, var(--ui-canvas), var(--ui-gold-050)); }
.form-intro > span { flex: none; padding: 5px 10px; border-radius: 999px; color: var(--ui-surface); background: var(--ui-navy-800); font-size: 12px; letter-spacing: .08em; }
.form-intro > div { display: grid; gap: 4px; }.form-intro strong { color: var(--ui-navy-950); font-size: 18px; }.form-intro p { margin: 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.6; }
.submit-error { margin-top: 16px; }.form-error-state { display: flex; align-items: center; gap: 12px; margin-top: 16px; }.form-error-state :deep(.el-alert) { flex: 1; }
.requisition-form { padding-top: 2px; }.form-section { margin-top: 18px; padding: 21px 22px 5px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }.form-section--items { overflow: hidden; padding-bottom: 18px; }
.section-heading { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; padding-bottom: 14px; border-bottom: 1px solid var(--ui-border); }.section-heading > span { display: grid; width: 34px; height: 34px; flex: none; place-items: center; border: 1px solid var(--ui-gold-400); border-radius: 50%; color: var(--ui-gold-700); font-family: 'DIN Alternate', sans-serif; font-weight: 700; }.section-heading > div { display: grid; gap: 3px; }.section-heading strong { color: var(--ui-navy-900); font-size: 16px; }.section-heading small { color: var(--ui-text-secondary); font-size: 12px; }.section-heading--items > div { flex: 1; }
.form-grid { display: grid; gap: 0 18px; }.form-grid--three { grid-template-columns: repeat(3, minmax(0, 1fr)); }.requisition-form :deep(.el-form-item__label) { color: var(--ui-text); font-weight: 600; }.requisition-form :deep(.el-input), .requisition-form :deep(.el-select) { width: 100%; }.field-help, .table-help { color: var(--ui-text-secondary); font-size: 12px; line-height: 1.5; }.field-help { margin: 7px 0 0; }.table-help { margin: 12px 0 0; }
.item-table { --el-table-header-bg-color: var(--ui-canvas); --el-table-row-hover-bg-color: var(--ui-gold-050); border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); }.item-table :deep(th.el-table__cell) { color: var(--ui-navy-800); font-weight: 700; }.item-table :deep(.el-input__wrapper) { box-shadow: none; }
.warehouse-error { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }.warehouse-error :deep(.el-alert) { flex: 1; }.stock-error { color: var(--ui-danger); font-size: 12px; line-height: 1.5; }.stock-error .el-button { margin-left: 8px; }
.form-action-bar { display: flex; align-items: center; justify-content: space-between; gap: 20px; text-align: left; }.form-action-bar > span { color: var(--ui-text-secondary); font-size: 12px; }.form-action-bar > div { display: flex; gap: 10px; }.material-requisition-dialog :deep(.el-dialog__footer) { position: sticky; z-index: 3; bottom: 0; border-top: 1px solid var(--ui-border); background: color-mix(in srgb, var(--ui-surface) 96%, transparent); backdrop-filter: blur(8px); }.material-requisition-dialog :deep(.el-button:focus-visible), .material-requisition-dialog :deep(.el-input__wrapper:focus-within), .material-requisition-dialog :deep(.el-select:focus-within) { outline: 2px solid var(--ui-gold-400); outline-offset: 2px; }
@media (max-width: 1023px) { .form-grid--three { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 767px) { .form-intro, .form-error-state, .form-action-bar { align-items: stretch; flex-direction: column; }.form-section { padding: 17px 16px 3px; }.form-grid--three { grid-template-columns: 1fr; }.section-heading--items { align-items: flex-start; flex-wrap: wrap; }.section-heading--items .el-button { width: 100%; }.form-action-bar > div { display: grid; grid-template-columns: 1fr 1.35fr; }.form-action-bar > div .el-button { min-height: 40px; } }
@media (prefers-reduced-motion: reduce) { :deep(.material-requisition-dialog *), :deep(.material-requisition-dialog *::before), :deep(.material-requisition-dialog *::after) { animation-duration: .01ms !important; animation-iteration-count: 1 !important; scroll-behavior: auto !important; transition-duration: .01ms !important; } }
</style>
