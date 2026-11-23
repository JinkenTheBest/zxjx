<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, reactive, ref, watch } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'

import {
  createCostApplicationWithAttachments,
  createMaterialApplicationWithAttachments,
  createPlanApplication,
  getApplicationDetail,
  getMaterialOptions,
  isOutsourcingPlanType,
  isPurchasePlanType,
  purchaseMaterialError,
  purchaseMaterialFields,
  updateCostApplication,
  updateMaterialApplication,
  updatePlanApplication,
  type ApplicationKind,
  type ApplicationAttachment,
  type CostApplicationSave,
  type MaterialOption,
  type MaterialApplicationSave,
  type PurchaseMaterialFields
} from '@/api/applications'
import { getProjectOptions } from '@/api/projectProcess'
import { getUserProfile } from '@/api/auth'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { createRequestId, customEntriesError, eventValue, formatDate, fromCustomEntries, toCustomEntries, today } from '@/domain/businessDisplay'
import { businessTypeLabel } from '@/domain/businessLabels'
import { normalizeLongId } from '@/domain/longId'
import { isSavedTaxRateLocked, savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { BusinessRequestError } from '@/platform/request'
import { authState, refreshAuth } from '@/stores/auth'
import { useMaterialWarehouses } from './useMaterialWarehouses'
import DraftApplicationAttachments from './DraftApplicationAttachments.vue'
import MaterialWarehousePicker from './MaterialWarehousePicker.vue'
import { normalizeRequisitionQuantity, requisitionQuantityError, requisitionStockIssue } from '@/domain/materialRequisition'

type MaterialLine = { materialId: string; warehouseId: string; warehouseName?: string; qty: string; remark: string }
type PurchaseLine = PurchaseMaterialFields & {
  ownerType: 'PROJECT' | 'COMPANY'; projectId: string; materialId: string; qty: string; manualMaterial: boolean
}

const kind = ref<ApplicationKind>('cost')
const id = ref('')
const loading = ref(true)
const ready = ref(false)
const saving = ref(false)
const error = ref('')
const projectOptions = ref<Array<{ label: string; value: string }>>([])
const materialOptions = ref<MaterialOption[]>([])
const legacyPurchaseDraft = ref(false)
const customEntries = ref<CustomFieldEntry[]>([])
const attachmentEditor = ref<InstanceType<typeof AttachmentEditor>>()
const draftAttachments = ref<InstanceType<typeof DraftApplicationAttachments>>()
const attachmentRetryOnly = ref(false)
const pendingAtomic = ref<
  | { kind: 'cost'; requestId: string; application: CostApplicationSave; attachments: ApplicationAttachment[] }
  | { kind: 'material'; requestId: string; application: MaterialApplicationSave; attachments: ApplicationAttachment[] }
>()
const costDraft = ref<{ applicantUserId: string; applicantDeptId: string; customData: Record<string, unknown> }>()
const applicant = reactive({ name: '', department: '' })
const taxLocks = reactive({ amount: false })

const form = reactive({
  ownerType: '' as '' | 'PROJECT' | 'COMPANY',
  projectId: '', applyNo: '', requisitionNo: '', costType: '', amount: '', occurDate: today(), description: '', reason: '',
  planNo: '', planType: '', supplier: '', budget: '', content: '', remark: '', attachmentUrls: [] as string[],
  taxRate: '0',
  materialItems: [{ materialId: '', warehouseId: '', qty: '', remark: '' }] as MaterialLine[],
  purchaseItems: [] as PurchaseLine[]
})

const definitions = {
  cost: { title: '费用申请', create: 'project:cost-apply:create', update: 'project:cost-apply:update' },
  material: { title: '领料申请', create: 'project:material-requisition:create', update: 'project:material-requisition:update' },
  plan: { title: '计划申请', create: 'project:plan-approval:create', update: 'project:plan-approval:update' },
  purchase: { title: '采购审批', create: 'project:plan-approval:create', update: 'project:plan-approval:update' }
} as const
const title = computed(() => `${id.value ? '编辑' : '新建'}${definitions[kind.value].title}`)
const isPlanKind = computed(() => kind.value === 'plan' || kind.value === 'purchase')
const isPurchase = computed(() => kind.value === 'purchase')
const isOutsourcing = computed(() => kind.value === 'plan' && form.planType === 'outsourcing')
const isCompactPurchase = computed(() => {
  // #ifdef H5
  if (isPurchase.value) return true
  // #endif
  return false
})
const permission = computed(() => id.value ? definitions[kind.value].update : definitions[kind.value].create)
const materialWarehouses = useMaterialWarehouses(() => form.materialItems,
  () => kind.value === 'material' && authState.ready
    && (authState.permissions.includes(permission.value) || authState.permissions.includes('*:*:*'))
    && decidePermission(permission.value) === 'allowed')
const materialStockIssue = computed(() => requisitionStockIssue(form.materialItems, materialWarehouses.stockFor))
const materialPickerOptions = computed(() => materialOptions.value.map((item) => ({ label: item.label, value: item.id })))
const planTypes = [{ label: '外协', value: 'outsourcing' }]
const ownerTypes: Array<{ label: string; value: PurchaseLine['ownerType'] }> = [
  { label: '项目', value: 'PROJECT' }, { label: '公司', value: 'COMPANY' }
]
watch(() => form.ownerType, value => { if (kind.value === 'material' && value === 'COMPANY') form.projectId = '' }, { flush: 'sync' })
const missingProject = '申请保存：请选择项目'
watch(() => form.projectId, value => {
  if (error.value === missingProject && normalizeLongId(value)) error.value = ''
})

const decimalError = (value: string, places: number, positive = false): boolean => {
  if (!new RegExp(`^\\d+(?:\\.\\d{1,${places}})?$`).test(value)) return true
  return positive && !/[1-9]/.test(value)
}
const materialQuantityError = requisitionQuantityError
const purchaseQuantityError = (value: string): boolean => !/^[1-9]\d{0,13}$/.test(value)

const addMaterial = () => form.materialItems.push({ materialId: '', warehouseId: '', qty: '', remark: '' })
const normalizeMaterialLineQuantity = (row: MaterialLine) => { row.qty = normalizeRequisitionQuantity(row.qty) }
const changeMaterialWarehouse = (row: MaterialLine, warehouseId: string | number) => {
  row.warehouseId = String(warehouseId)
  row.warehouseName = materialWarehouses.options.value.find(item => item.id === row.warehouseId)?.name
  row.materialId = ''
  void materialWarehouses.refreshStock(row)
}
const changeMaterial = (row: MaterialLine, materialId: string) => {
  row.materialId = materialId
  void materialWarehouses.refreshStock(row)
}
const addPurchase = () => {
  const previous = isCompactPurchase.value ? form.purchaseItems[form.purchaseItems.length - 1] : undefined
  const ownerType = previous?.ownerType === 'COMPANY' ? 'COMPANY' : 'PROJECT'
  const projectId = previous?.ownerType === 'PROJECT'
    && projectOptions.value.some(option => option.value === previous.projectId) ? previous.projectId : ''
  form.purchaseItems.push({
    ownerType, projectId, materialId: '', qty: '',
    manualMaterial: !legacyPurchaseDraft.value, materialName: '', specModel: '', unit: ''
  })
}
const changePurchaseOwner = (row: PurchaseLine, ownerType: PurchaseLine['ownerType']) => {
  if (row.ownerType === ownerType) return
  row.ownerType = ownerType
  row.projectId = ''
}
const removeMaterial = (index: number) => { if (form.materialItems.length > 1) form.materialItems.splice(index, 1) }
const removePurchase = (index: number) => form.purchaseItems.splice(index, 1)

let generation = 0, disposed = false
const load = async () => {
  const request = ++generation, selectedId = id.value, selectedKind = kind.value
  const current = () => !disposed && request === generation
  loading.value = true
  ready.value = false
  error.value = ''
  try {
    if (!await requireSession() || !current()) return
    if (!authState.ready) await refreshAuth()
    if (!current()) return
    if (!permission.value || decidePermission(permission.value) !== 'allowed') throw new Error('申请表单读取：当前账号没有此操作权限')
    const [projects, materials, profile] = await Promise.all([
      getProjectOptions(),
      selectedKind === 'plan' ? getMaterialOptions() : Promise.resolve([]),
      selectedKind === 'material' ? getUserProfile() : Promise.resolve(undefined)
    ])
    if (!current()) return
    projectOptions.value = projects.map((item) => ({ label: item.name, value: item.id }))
    materialOptions.value = materials
    applicant.name = profile?.nickname || profile?.username || ''
    applicant.department = profile?.dept?.name || ''
    if (selectedId) {
      const detail = await getApplicationDetail(selectedKind, selectedId)
      if (!current()) return
      if (!detail.availableActions?.includes('EDIT') || (detail.kind === 'material' && detail.status === 'confirmed')) throw new Error('申请表单读取：当前申请不允许编辑，请返回列表刷新')
      form.projectId = detail.projectId || ''
      form.amount = detail.amount == null ? '' : String(detail.amount)
      form.taxRate = savedTaxRate(detail.taxRate)
      taxLocks.amount = isSavedTaxRateLocked(form.taxRate)
      form.reason = detail.reason || ''
      kind.value = detail.kind
      form.planType = isPurchasePlanType(detail.planType) ? 'purchase'
        : isOutsourcingPlanType(detail.planType) ? 'outsourcing' : detail.planType || ''
      form.costType = detail.costType || ''
      form.description = detail.description || ''
      form.supplier = detail.supplier || ''
      form.budget = detail.budget == null ? '' : String(detail.budget)
      form.content = detail.content || ''
      form.remark = detail.remark || ''
      form.attachmentUrls = [...(detail.attachmentUrls || [])]
      customEntries.value = toCustomEntries(detail.customData)
      if (detail.kind === 'cost') {
        if (!detail.applicantUserId || !detail.applicantDeptId) {
          throw new Error('费用申请编辑：原申请人或部门信息缺失')
        }
        costDraft.value = {
          applicantUserId: detail.applicantUserId, applicantDeptId: detail.applicantDeptId,
          customData: detail.customData || {}
        }
        applicant.name = detail.applicantUserName || ''
        applicant.department = detail.applicantDeptName || ''
        form.applyNo = detail.number
        form.occurDate = typeof detail.occurDate === 'string' ? detail.occurDate : formatDate(detail.occurDate)
        if (detail.projectId && detail.projectName && !projectOptions.value.some(option => option.value === detail.projectId)) {
          projectOptions.value.push({ label: detail.projectName, value: detail.projectId })
        }
      } else if (detail.kind === 'material') {
        applicant.name = detail.applicantUserName || ''
        applicant.department = detail.applicantDeptName || ''
        form.ownerType = detail.ownerType || ''
        if (form.ownerType === 'COMPANY') form.projectId = ''
        form.requisitionNo = detail.number
        form.materialItems = (detail.items || []).map((item) => ({ materialId: item.materialId || '', warehouseId: item.warehouseId || '', warehouseName: item.warehouseName, qty: String(item.qty || ''), remark: item.remark || '' }))
        if (!form.materialItems.length) addMaterial()
      } else {
        form.planNo = detail.number
        form.purchaseItems = (detail.purchaseItems || []).map((item) => ({
          ownerType: item.ownerType || 'PROJECT', projectId: item.projectId || '', materialId: item.materialId || '',
          qty: String(item.qty ?? '').replace(/\.0{1,4}$/, ''), manualMaterial: item.manualMaterial === true,
          ...purchaseMaterialFields(item)
        }))
        if (kind.value === 'purchase') {
          legacyPurchaseDraft.value = !form.purchaseItems.some(item => item.manualMaterial)
          if (selectedKind === 'purchase' && (legacyPurchaseDraft.value || form.purchaseItems.some(item => !item.manualMaterial))) {
            const legacyMaterials = await getMaterialOptions()
            if (!current()) return
            materialOptions.value = legacyMaterials
          }
        }
      }
    }
    if (isCompactPurchase.value && !form.purchaseItems.length) addPurchase()
    ready.value = true
    if (kind.value === 'material') await materialWarehouses.loadWarehouses()
  } catch (reason) {
    if (current()) error.value = reason instanceof Error ? reason.message : '申请表单读取：加载失败，请重试'
  } finally {
    if (current()) loading.value = false
  }
}

const validate = (): string => {
  if (kind.value !== 'material' && !isPurchase.value && !normalizeLongId(form.projectId)) return missingProject
  if (kind.value === 'cost') {
    if (!form.applyNo.trim() || !form.costType.trim()) return '费用申请保存：请填写单据号和费用类型'
    if (decimalError(form.amount, 2, true)) return '费用申请保存：金额须大于0且最多两位小数'
    if (taxRateError(form.taxRate)) return `费用申请保存：${taxRateError(form.taxRate)}`
    if (!/^\d{4}-\d{2}-\d{2}$/.test(form.occurDate)) return '费用申请保存：请选择发生日期'
  }
  if (kind.value === 'material') {
    if (form.ownerType !== 'PROJECT' && form.ownerType !== 'COMPANY') return '领料申请保存：请选择项目或公司归属'
    if (form.ownerType === 'PROJECT' && (!normalizeLongId(form.projectId) || !projectOptions.value.some(item => item.value === form.projectId))) return '领料申请保存：请选择当前可用项目'
    if (!form.requisitionNo.trim()) return '领料申请保存：请填写申请单号'
    if (!form.materialItems.length) return '领料申请保存：请至少添加一条领料明细'
    for (const [index, item] of form.materialItems.entries()) {
      if (!normalizeLongId(item.materialId)) return `领料申请第 ${index + 1} 行：请选择物料`
      if (materialQuantityError(item.qty)) return `领料申请第 ${index + 1} 行：数量须为正整数且最多14位`
    }
    const warehouseError = materialWarehouses.validate()
    if (warehouseError) return warehouseError
  }
  if (isPlanKind.value) {
    if (!form.planNo.trim() || form.planNo.trim().length > 64) {
      return isCompactPurchase.value ? '采购申请保存：请填写不超过64个字符的采购名称' : '计划申请保存：请填写不超过64个字符的计划名称'
    }
    if (!form.planType) return '计划申请保存：请选择计划类型'
    if (!id.value && !isPurchase.value && !isOutsourcing.value) return '计划申请保存：请选择外协'
    if (!isPurchase.value && !isOutsourcing.value && form.amount && decimalError(form.amount, 2)) return '计划申请保存：申请金额须为非负数且最多两位小数'
    if (form.budget && decimalError(form.budget, 2)) return '计划申请保存：预算金额须为非负数且最多两位小数'
    if (isPurchase.value) {
      if (!form.purchaseItems.length) return '采购申请保存：请至少添加一条采购明细'
      for (const [index, item] of form.purchaseItems.entries()) {
        if (item.ownerType === 'PROJECT' && !normalizeLongId(item.projectId)) return `采购申请第 ${index + 1} 行：请选择项目`
        if (item.ownerType === 'COMPANY' && item.projectId) return `采购申请第 ${index + 1} 行：公司归属不能关联项目`
        if (item.manualMaterial) {
          const materialError = purchaseMaterialError(item)
          if (materialError) return `采购申请第 ${index + 1} 行：${materialError}`
        } else if (!normalizeLongId(item.materialId)) {
          return `采购申请第 ${index + 1} 行：请选择物料`
        }
        if (purchaseQuantityError(item.qty)) return `采购申请第 ${index + 1} 行：数量须为正整数且最多14位`
      }
    }
  }
  if (attachmentEditor.value?.busy) return '计划申请保存：附件正在上传，请稍后保存'
  if (attachmentEditor.value?.valid === false) return '计划申请保存：附件上传失败，请重新上传'
  if (draftAttachments.value?.busy) return '申请保存：附件正在处理，请稍后保存'
  if (draftAttachments.value?.valid === false) return '申请保存：请先处理附件错误'
  const customError = customEntriesError(customEntries.value)
  if (customError) return `申请保存：${customError}`
  return ''
}

const submitAtomic = async () => {
  const command = pendingAtomic.value
  if (!command) throw new Error('申请保存：原请求不存在，请重新填写')
  const result = command.kind === 'cost'
    ? await createCostApplicationWithAttachments(command.requestId, command.application, command.attachments)
    : await createMaterialApplicationWithAttachments(command.requestId, command.application, command.attachments)
  if (!normalizeLongId(result)) throw new Error('申请保存：服务未返回有效单据编号，请重试')
}

const save = async () => {
  if (!ready.value || saving.value) return
  if (pendingAtomic.value) {
    saving.value = true
    error.value = ''
    try {
      await submitAtomic()
      uni.showToast({ title: '申请草稿已保存', icon: 'success' })
      await navigateBack()
    } catch (reason) {
      if (reason instanceof BusinessRequestError && reason.code !== undefined
          && (reason.code < 500 || reason.code >= 600)) pendingAtomic.value = undefined
      error.value = reason instanceof Error ? reason.message : '申请保存：提交失败，请重试'
    } finally {
      saving.value = false
    }
    return
  }
  if (attachmentRetryOnly.value) {
    saving.value = true
    error.value = ''
    try {
      if (!draftAttachments.value) throw new Error('申请附件保存：附件组件未就绪，请重试')
      await draftAttachments.value.flush(id.value)
      uni.showToast({ title: '申请草稿已保存', icon: 'success' })
      await navigateBack()
    } catch (reason) {
      error.value = reason instanceof Error ? reason.message : '附件关联失败，请重试'
    } finally {
      saving.value = false
    }
    return
  }
  if (kind.value === 'material') form.materialItems.forEach(normalizeMaterialLineQuantity)
  const validationError = validate()
  error.value = kind.value === 'material' && validationError === materialStockIssue.value?.message ? '' : validationError
  if (validationError) return
  saving.value = true
  try {
    const customData = fromCustomEntries(customEntries.value)
    let result: string | number | boolean
    if (kind.value === 'cost') {
      const data: CostApplicationSave = {
        applyNo: form.applyNo.trim(), projectId: form.projectId, costType: form.costType.trim(),
        amount: form.amount, taxRate: savedTaxRate(form.taxRate), occurDate: form.occurDate,
        description: form.description.trim(), customData
      }
      if (id.value) {
        if (!costDraft.value) throw new Error('费用申请编辑：原申请人或部门信息缺失')
        const { applicantUserId, applicantDeptId, customData: original } = costDraft.value
        const updatedCustomData = Object.fromEntries(customEntries.value
          .filter(entry => entry.key.trim())
          .map(({ key, value }) => {
            const previous = original[key]
            const unchanged = Object.prototype.hasOwnProperty.call(original, key)
              && value === (previous == null ? '' : String(previous))
            return unchanged ? [key, previous] : [key.trim(), value]
          }))
        result = await updateCostApplication({
          ...data, id: id.value, applicantUserId, applicantDeptId, customData: updatedCustomData
        })
      } else {
        if (!draftAttachments.value) throw new Error('申请附件保存：附件组件未就绪，请重试')
        pendingAtomic.value = { kind: 'cost', requestId: createRequestId('cost-apply'),
          application: { ...data, description: data.description || undefined }, attachments: draftAttachments.value.snapshot() }
        await submitAtomic()
        uni.showToast({ title: '申请草稿已保存', icon: 'success' })
        await navigateBack()
        return
      }
    } else if (kind.value === 'material') {
      const data: MaterialApplicationSave = { requisitionNo: form.requisitionNo.trim(), ownerType: form.ownerType as 'PROJECT' | 'COMPANY', ...(form.ownerType === 'PROJECT' ? { projectId: form.projectId } : {}), reason: form.reason.trim() || undefined, customData, items: form.materialItems.map((item) => ({ materialId: item.materialId, warehouseId: item.warehouseId, qty: item.qty, remark: item.remark.trim() || undefined })) }
      if (id.value) result = await updateMaterialApplication(id.value, data)
      else {
        if (!draftAttachments.value) throw new Error('申请附件保存：附件组件未就绪，请重试')
        pendingAtomic.value = { kind: 'material', requestId: createRequestId('material-requisition'),
          application: data, attachments: draftAttachments.value.snapshot() }
        await submitAtomic()
        uni.showToast({ title: '申请草稿已保存', icon: 'success' })
        await navigateBack()
        return
      }
    } else {
      const data = {
        planNo: form.planNo.trim(), projectId: isPurchase.value ? undefined : form.projectId, planType: form.planType,
        purchaseItems: isPurchase.value ? form.purchaseItems.map(item => ({
          ownerType: item.ownerType, projectId: item.ownerType === 'PROJECT' ? item.projectId : undefined, qty: item.qty,
          ...(item.manualMaterial ? purchaseMaterialFields(item) : { materialId: item.materialId })
        })) : [],
        supplier: form.supplier.trim() || undefined, amount: isPurchase.value || isOutsourcing.value ? undefined : form.amount || undefined,
        budget: form.budget || undefined, content: form.content.trim() || undefined, reason: form.reason.trim() || undefined,
        remark: form.remark.trim() || undefined, attachmentUrls: form.attachmentUrls, customData
      }
      result = id.value ? await updatePlanApplication({ ...data, id: id.value }) : await createPlanApplication(data)
    }
    if (id.value ? result !== true : !normalizeLongId(result)) throw new Error('申请保存：服务未返回有效成功结果')
    if (kind.value === 'cost' || kind.value === 'material') {
      if (!id.value) id.value = normalizeLongId(result) || ''
      attachmentRetryOnly.value = true
      if (!draftAttachments.value) throw new Error('申请附件保存：附件组件未就绪，请重试')
      await draftAttachments.value.flush(id.value)
    }
    uni.showToast({ title: '申请草稿已保存', icon: 'success' })
    await navigateBack()
  } catch (reason) {
    if (pendingAtomic.value && reason instanceof BusinessRequestError && reason.code !== undefined
        && (reason.code < 500 || reason.code >= 600)) pendingAtomic.value = undefined
    error.value = reason instanceof Error ? reason.message : '申请保存：提交失败，请重试'
  } finally {
    saving.value = false
  }
}

onLoad((query) => {
  const requested = String(query?.kind || '')
  if (requested === 'cost' || requested === 'material' || requested === 'plan' || requested === 'purchase') kind.value = requested
  else { error.value = '申请表单读取：申请类型无效'; loading.value = false; return }
  if (kind.value === 'purchase') form.planType = 'purchase'
  if (kind.value === 'plan') form.planType = 'outsourcing'
  id.value = String(query?.id || '')
  void load()
})
onUnload(() => { disposed = true; generation++; ready.value = false; materialWarehouses.dispose() })
</script>

<template>
  <view class="business-page application-form secondary-page">
    <PageHeader :title="title" eyebrow="申请办理" back />
    <BusinessState v-if="loading" type="loading" title="正在读取申请表单" />
    <BusinessState v-else-if="!ready" type="error" title="申请表单不可用" :description="error" />
    <template v-else>
      <view v-show="!attachmentRetryOnly && !pendingAtomic">
      <view class="form-card zx-card">
        <text v-if="!isCompactPurchase" class="form-card__title">申请归属</text>
        <label v-if="kind === 'material'" class="form-field"><text>领用归属 *</text><BusinessPicker v-model="form.ownerType" :options="ownerTypes" title="选择领用归属" /></label>
        <label v-if="kind === 'material' ? form.ownerType === 'PROJECT' : !isPlanKind || !isPurchase" class="form-field"><text>项目 *</text><BusinessPicker v-model="form.projectId" :options="projectOptions" /></label>
        <template v-if="kind === 'material' || (kind === 'cost' && id)">
          <label class="form-field"><text>申请人</text><input :value="applicant.name" disabled /></label>
          <label class="form-field"><text>申请部门</text><input :value="applicant.department" disabled /></label>
        </template>
        <label v-if="kind === 'cost'" class="form-field"><text>费用单号 *</text><input v-model="form.applyNo" placeholder="请输入费用单号" /></label>
        <label v-if="kind === 'material'" class="form-field"><text>领料单号 *</text><input v-model="form.requisitionNo" placeholder="请输入领料单号" /></label>
        <label v-if="isPlanKind" class="form-field" :class="{ 'purchase-name-field': isCompactPurchase }">
          <text :class="{ 'form-card__title purchase-name-title': isCompactPurchase }">{{ isPurchase ? '采购名称' : '计划名称' }} *</text>
          <input v-model="form.planNo" maxlength="64" :placeholder="isPurchase ? '请输入采购名称' : '请输入计划名称'" />
        </label>
      </view>

      <view v-if="kind === 'cost'" class="form-card zx-card">
        <text class="form-card__title">费用信息</text>
        <label class="form-field"><text>费用类型 *</text><input v-model="form.costType" placeholder="请输入费用类型" /></label>
        <TaxAmountFields v-model:amount="form.amount" v-model:tax-rate="form.taxRate"
          amount-label="含税费用（元）*" net-label="税后费用" :locked="taxLocks.amount" />
        <label class="form-field"><text>发生日期 *</text><BusinessDatePicker :value="form.occurDate" @change="form.occurDate=eventValue($event)"><view class="picker-like">{{ form.occurDate }}</view></BusinessDatePicker></label>
        <label class="form-field"><text>费用说明</text><textarea v-model="form.description" placeholder="填写费用用途或说明" /></label>
      </view>

      <view v-if="kind === 'material'" class="form-card zx-card">
        <view class="section-head"><view><text class="form-card__title">领料明细</text><text class="section-note">先选仓库再选本仓物料；数量只取整数，小数部分直接舍去。成本由审批通过后的库存批次确定。</text></view><button class="mini-button" @click="addMaterial">＋ 添加物料</button></view>
        <view v-if="materialWarehouses.error.value" class="warehouse-notice"><text class="form-error">{{ materialWarehouses.error.value }}</text><button class="mini-button" :disabled="materialWarehouses.loading.value" @click="materialWarehouses.loadWarehouses">重新读取仓库</button></view>
        <text v-else-if="materialWarehouses.loading.value" class="section-note">正在读取可用仓库…</text>
        <view v-else-if="materialWarehouses.loaded.value && !materialWarehouses.options.value.length" class="warehouse-notice"><text class="form-error">当前没有可用仓库，请联系管理员维护后重新读取。</text><button class="mini-button" @click="materialWarehouses.loadWarehouses">重新读取仓库</button></view>
        <view v-for="(materialLine,index) in form.materialItems" :key="index" class="line-card">
          <view class="line-head"><text>第 {{ index + 1 }} 项</text><button :disabled="form.materialItems.length===1" @click="removeMaterial(index)">移除</button></view>
          <label class="form-field"><text>领料仓库 *</text><BusinessPicker :model-value="materialLine.warehouseId" :options="materialWarehouses.pickerOptions.value" :disabled="materialWarehouses.loading.value || !materialWarehouses.loaded.value" title="选择领料仓库" placeholder="请选择仓库" @update:model-value="changeMaterialWarehouse(materialLine, $event)" /></label>
          <view class="form-field"><text>物料 *</text><MaterialWarehousePicker :model-value="materialLine.materialId" :warehouse-id="materialLine.warehouseId" :disabled="materialWarehouses.loading.value || !materialWarehouses.loaded.value || !!materialWarehouses.warehouseError(materialLine,index)" @update:model-value="changeMaterial(materialLine, $event)" /></view>
          <text v-if="materialLine.warehouseId && materialWarehouses.warehouseError(materialLine,index)" class="form-error">{{ materialLine.warehouseName ? `原仓库：${materialLine.warehouseName}。` : '' }}{{ materialWarehouses.warehouseError(materialLine,index) }}</text>
          <view class="warehouse-stock">
            <text v-if="materialWarehouses.stockFor(materialLine).loading">正在读取所选仓库存…</text>
            <template v-else-if="materialWarehouses.stockFor(materialLine).error"><text class="form-error">{{ materialWarehouses.stockFor(materialLine).error }}</text><button class="mini-button" @click="materialWarehouses.refreshStock(materialLine)">重试库存查询</button></template>
            <text v-else-if="materialWarehouses.stockFor(materialLine).availableStock !== null">所选仓可用库存 {{ materialWarehouses.stockFor(materialLine).availableStock }} {{ materialWarehouses.stockFor(materialLine).unit }}</text>
            <text v-else>先选仓库，再选本仓物料后显示可用库存</text>
          </view>
          <label class="form-field"><text>数量 *</text><input v-model="materialLine.qty" type="number" :maxlength="23" placeholder="请输入正整数，最多14位" @blur="normalizeMaterialLineQuantity(materialLine)" /></label>
          <text v-if="materialStockIssue?.index === index && !materialWarehouses.stockFor(materialLine).error" class="form-error">{{ materialStockIssue.message }}</text>
          <label class="form-field"><text>备注</text><input v-model="materialLine.remark" /></label>
        </view>
        <text class="section-note">同仓同物料按合计数量检查库存；保存、提交及审批均校验，不从其他仓库补足。</text>
        <label class="form-field"><text>领料原因</text><textarea v-model="form.reason" /></label>
      </view>

      <view v-if="isPlanKind" class="form-card zx-card">
        <text v-if="!isCompactPurchase" class="form-card__title">计划信息</text>
        <label v-if="!isPurchase" class="form-field"><text>计划类型 *</text>
          <input v-if="id && !isOutsourcing" :value="businessTypeLabel(form.planType)" disabled />
          <BusinessPicker v-else v-model="form.planType" :options="planTypes" />
        </label>
        <template v-if="isPurchase">
          <view v-if="!isCompactPurchase" class="pricing-note"><text>采购金额待采购节点定价</text><text>{{ legacyPurchaseDraft ? '申请阶段只填写归属、物料和整数数量。' : '填写物料名称、规格型号、单位和整数数量。' }}</text></view>
          <view class="section-head"><text class="form-card__title">采购明细</text><button v-if="!isCompactPurchase" class="mini-button" @click="addPurchase">＋ 添加明细</button></view>
          <view v-for="(purchaseLine,index) in form.purchaseItems" :key="index" class="line-card" :class="{ 'purchase-line--compact': isCompactPurchase }">
            <view class="line-head purchase-line__full">
              <text>第 {{ index + 1 }} 项</text>
              <button v-if="!isCompactPurchase || form.purchaseItems.length > 1" @click="removePurchase(index)">移除</button>
            </view>
            <view v-if="isCompactPurchase" class="form-field purchase-line__full">
              <text>采购归属 *</text>
              <view class="purchase-owner-options" role="group" aria-label="采购归属">
                <button v-for="option in ownerTypes" :key="option.value" :aria-pressed="purchaseLine.ownerType === option.value"
                  :class="{ 'purchase-owner-options__active': purchaseLine.ownerType === option.value }" @click="changePurchaseOwner(purchaseLine, option.value)">
                  {{ option.label }}
                </button>
              </view>
            </view>
            <label v-else class="form-field"><text>归属 *</text><BusinessPicker v-model="purchaseLine.ownerType" :options="ownerTypes" @update:model-value="purchaseLine.projectId=''" /></label>
            <view v-if="isCompactPurchase && purchaseLine.ownerType==='PROJECT'" class="form-field purchase-line__full">
              <text>项目 *</text><BusinessPicker v-model="purchaseLine.projectId" :options="projectOptions" title="选择项目" placeholder="请选择项目" />
            </view>
            <label v-else-if="purchaseLine.ownerType==='PROJECT'" class="form-field"><text>项目 *</text><BusinessPicker v-model="purchaseLine.projectId" :options="projectOptions" /></label>
            <template v-if="purchaseLine.manualMaterial">
              <label class="form-field purchase-line__full"><text>物料名称 *</text><input v-model="purchaseLine.materialName" maxlength="200" placeholder="请输入物料名称" /></label>
              <label class="form-field purchase-line__full"><text>规格型号 *</text><input v-model="purchaseLine.specModel" maxlength="200" placeholder="请输入规格型号" /></label>
              <label class="form-field"><text>单位 *</text><input v-model="purchaseLine.unit" maxlength="32" placeholder="请输入单位" /></label>
            </template>
            <label v-else class="form-field purchase-line__full"><text>物料 *</text><BusinessPicker v-model="purchaseLine.materialId" :options="materialPickerOptions" /></label>
            <label class="form-field" :class="{ 'purchase-line__full': !purchaseLine.manualMaterial }"><text>采购数量 *</text><input v-model="purchaseLine.qty" type="number" :placeholder="isCompactPurchase ? '正整数' : '请输入正整数'" /></label>
          </view>
          <button v-if="isCompactPurchase" class="mini-button purchase-add-button" @click="addPurchase">＋ 添加下一条</button>
          <text v-if="isCompactPurchase" class="form-card__title purchase-extra-title">其他信息</text>
        </template>
        <label class="form-field"><text>供应商</text><input v-model="form.supplier" placeholder="可不填写" /></label>
        <label v-if="!isPurchase && !isOutsourcing" class="form-field"><text>申请金额（元）</text><input v-model="form.amount" type="digit" /></label>
        <label class="form-field"><text>预算金额（元）</text><input v-model="form.budget" type="digit" /></label>
        <label class="form-field"><text>计划内容</text><textarea v-model="form.content" /></label>
        <label class="form-field"><text>申请原因</text><textarea v-model="form.reason" /></label>
        <label class="form-field"><text>备注</text><textarea v-model="form.remark" /></label>
        <view class="form-field"><text>附件</text><AttachmentEditor ref="attachmentEditor" v-model="form.attachmentUrls" directory="project/plan-approval" :disabled="saving" unique-directory /></view>
      </view>

      <view class="form-card zx-card"><text class="form-card__title">补充信息</text><CustomFieldsEditor v-model="customEntries" /></view>
      </view>
      <DraftApplicationAttachments v-if="kind === 'cost' || kind === 'material'" ref="draftAttachments" :kind="kind" :application-id="id" :disabled="saving || !!pendingAtomic" />
      <text v-if="attachmentRetryOnly" class="form-error">申请草稿已保存，请完成附件关联后返回。</text>
      <text v-if="pendingAtomic" class="form-error">申请保存结果尚未确认，请重试原请求。</text>
      <text v-if="error" class="form-error">{{ error }}</text>
      <button class="primary-submit" :disabled="saving || draftAttachments?.busy || (kind === 'material' && !pendingAtomic && form.materialItems.some(row => materialWarehouses.stockFor(row).loading))" @click="save">{{ saving ? '保存中…' : pendingAtomic ? '重试保存' : attachmentRetryOnly ? '重试附件关联' : '保存申请草稿' }}</button>
    </template>
  </view>
</template>

<style scoped>
.form-error { padding: 0; background: transparent; }
.section-head > .mini-button {
  flex-shrink: 0;
  white-space: nowrap;
}
.form-field.purchase-name-field {
  margin-top: 0;
}
.form-field > .purchase-name-title {
  margin: 0;
  color: var(--zx-color-title);
  font-size: 30rpx;
  font-weight: 650;
}
.line-card.purchase-line--compact {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
.purchase-line--compact .purchase-line__full {
  grid-column: 1 / -1;
}
.purchase-line--compact .form-field {
  min-width: 0;
  margin-top: 0;
}
.purchase-line--compact .form-field input {
  box-sizing: border-box;
}
.purchase-owner-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12rpx;
}
.purchase-owner-options button,
.mini-button.purchase-add-button {
  display: flex;
  min-width: 0;
  min-height: 44px;
  box-sizing: border-box;
  align-items: center;
  justify-content: center;
  margin: 0;
  border: 1rpx solid var(--zx-color-border);
  border-radius: var(--zx-radius-control);
  background: #fff;
  color: var(--zx-color-primary-dark);
  font-size: 26rpx;
  line-height: 1.4;
}
.purchase-owner-options button::after,
.purchase-add-button::after {
  border: 0;
}
.purchase-owner-options .purchase-owner-options__active,
.mini-button.purchase-add-button {
  border-color: var(--zx-color-primary);
  background: var(--zx-color-primary-soft);
  font-weight: 700;
}
.mini-button.purchase-add-button {
  width: 100%;
  margin-top: 18rpx;
}
.purchase-extra-title {
  margin: 24rpx 0 0;
  padding-top: 20rpx;
  border-top: 1rpx solid var(--zx-color-border);
}
@media (max-width: 340px) {
  .line-card.purchase-line--compact {
    grid-template-columns: minmax(0, 1fr);
  }
}
.warehouse-notice,.warehouse-stock{display:flex;align-items:flex-start;flex-direction:column;gap:14rpx}.warehouse-notice{margin-top:18rpx}.warehouse-stock{color:var(--zx-color-muted);font-size:23rpx;line-height:1.6}.warehouse-stock .mini-button,.warehouse-notice .mini-button{height:54rpx;line-height:52rpx}
.application-form{padding-bottom:calc(42rpx + env(safe-area-inset-bottom))}.section-head,.line-head{display:flex;align-items:flex-start;justify-content:space-between;gap:18rpx}.section-head>view{display:flex;min-width:0;flex-direction:column;gap:5rpx}.section-note{color:var(--zx-color-muted);font-size:19rpx;font-weight:500;line-height:1.45}.mini-button,.line-head button{height:58rpx;margin:0;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:13rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:20rpx;line-height:56rpx}.line-card{display:flex;flex-direction:column;gap:18rpx;margin-top:18rpx;padding:22rpx;border:1rpx solid var(--zx-color-border);border-radius:20rpx;background:#f9fbfc}.line-head{align-items:center}.line-head>text{color:var(--zx-color-title);font-size:23rpx;font-weight:800}.line-head button{border:0;background:var(--zx-color-danger-soft);color:var(--zx-color-danger)}.line-head button[disabled]{opacity:.38}.pricing-note{display:flex;flex-direction:column;gap:5rpx;padding:20rpx;border-radius:16rpx;background:#fff6df}.pricing-note text:first-child{color:#9a5a00;font-size:24rpx;font-weight:850}.pricing-note text:last-child{color:#8c6b35;font-size:20rpx;line-height:1.5}
</style>
