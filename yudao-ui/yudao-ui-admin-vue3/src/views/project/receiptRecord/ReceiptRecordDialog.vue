<template>
  <Dialog v-model="visible" :title="title" width="min(800px, calc(100vw - 32px))" :before-close="beforeClose">
    <el-alert class="mb-16px" :title="readonly ? '已确认回款计入统计，草稿不计入。' : '保存为草稿后，请核实实际到账情况，再在列表中确认到账。'" type="info" :closable="false" show-icon />
    <div v-if="loadError" class="receipt-dialog-error" role="alert"><el-alert :title="loadError" type="error" :closable="false" /><el-button :disabled="loading" @click="loadRecord">重新加载</el-button></div>
    <el-alert v-if="saveError" class="mb-16px" :title="saveError" type="error" :closable="false" show-icon />
    <div v-loading="loading">
      <template v-if="readonly && detail && !loadError">
        <el-descriptions :column="2" border class="receipt-detail">
          <el-descriptions-item label="回款单号">{{ detail.receiptNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ receiptStatusLabel(detail.approvalStatus) }}</el-descriptions-item>
          <el-descriptions-item label="项目">{{ detail.projectName || '项目名称未返回' }}</el-descriptions-item>
          <el-descriptions-item label="回款金额（元）">{{ formatCostAmount(String(detail.receiptAmount)) }}</el-descriptions-item>
          <el-descriptions-item label="回款日期">{{ formatDisplayDate(detail.receiptDate) }}</el-descriptions-item>
          <el-descriptions-item label="付款方">{{ detail.payerName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="记录编号">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="项目编号">{{ detail.projectCode || '项目编号未返回' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createTime ? formatDate(detail.createTime) : '—' }}</el-descriptions-item>
          <el-descriptions-item label="历史流程编号">{{ detail.processInstanceId || '—' }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2"><span class="receipt-remark">{{ detail.remark || '—' }}</span></el-descriptions-item>
        </el-descriptions>
        <h3>补充字段</h3><CustomFieldsEditor :model-value="detail.customData || {}" readonly />
      </template>
      <el-form v-else-if="!readonly && !loadError" ref="formRef" :model="form" :rules="rules" :disabled="loading || saving" label-position="top">
        <div class="receipt-form-grid">
          <el-form-item label="回款单号" prop="receiptNo"><el-input v-model="form.receiptNo" maxlength="64" placeholder="例如：HK-2026-001" /></el-form-item>
          <el-form-item label="项目" prop="projectId"><ProjectSelect v-model="form.projectId" :disabled="loading || saving" class="!w-full" /></el-form-item>
          <el-form-item label="回款金额（元）" prop="receiptAmount"><el-input v-model="form.receiptAmount" maxlength="19" inputmode="decimal" placeholder="请输入大于零的金额"><template #prepend>¥</template></el-input></el-form-item>
          <el-form-item label="回款日期" prop="receiptDate"><el-date-picker v-model="form.receiptDate" class="!w-full" type="date" value-format="YYYY-MM-DD" placeholder="请选择实际回款日期" /></el-form-item>
        </div>
        <el-form-item label="付款方" prop="payerName"><el-input v-model="form.payerName" maxlength="200" placeholder="请输入付款单位或个人名称" /></el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="填写回款说明" /></el-form-item>
        <el-form-item label="补充字段" :error="customValid ? '' : '请修正空字段名或重复字段名'"><CustomFieldsEditor v-model="form.customData" v-model:valid="customValid" /></el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">{{ readonly ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!readonly" v-hasPermi="[mode === 'create' ? 'project:receipt-record:create' : 'project:receipt-record:update']" type="primary" :loading="saving" :disabled="loading || saving || Boolean(loadError)" @click="save">保存草稿</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { ReceiptRecordApi, receiptStatusLabel, type ReceiptRecordVO, type ReceiptRecordSaveReqVO } from '@/api/project/receiptRecord'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor/index.vue'
import { createFormSessionGuard } from '@/views/project/planApproval/planApprovalActions.mjs'
import { isValidCostAmount, formatCostAmount } from '@/views/project/costApply/costApplyActions.mjs'
import { formatDate } from '@/utils/formatTime'
import { formatDisplayDate } from '@/utils/dateDisplay'

type Mode = 'create' | 'update' | 'detail'
type ReceiptForm = Omit<ReceiptRecordSaveReqVO, 'projectId' | 'customData'> & { projectId?: string; customData: Record<string, unknown> }
const emptyForm = (): ReceiptForm => ({ receiptNo: '', projectId: undefined, receiptAmount: '', receiptDate: '', payerName: '', remark: '', customData: {} })
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const mode = ref<Mode>('create')
const readonly = computed(() => mode.value === 'detail')
const title = computed(() => ({ create: '登记回款', update: '编辑回款草稿', detail: '回款详情' })[mode.value])
const form = ref<ReceiptForm>(emptyForm())
const detail = ref<ReceiptRecordVO>()
const formRef = ref<FormInstance>()
const currentId = ref<string>()
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const saveError = ref('')
const customValid = ref(true)
const sessions = createFormSessionGuard()
let sessionId = 0
const isCurrent = (id: number) => visible.value && sessions.isActive(id)
const beforeClose = (done: () => void) => { if (!saving.value) done() }

const rules: FormRules = {
  receiptNo: [{ required: true, whitespace: true, message: '请输入回款单号', trigger: 'blur' }],
  projectId: [{ required: true, validator: (_rule, value, callback) => callback(normalizePositiveLong(value) ? undefined : new Error('请选择有效项目')), trigger: 'change' }],
  receiptAmount: [{ required: true, validator: (_rule, value, callback) => callback(isValidCostAmount(value?.trim()) ? undefined : new Error('回款金额必须大于零，最多16位整数和2位小数')), trigger: 'blur' }],
  receiptDate: [{ required: true, message: '请选择回款日期', trigger: 'change' }]
}

const loadRecord = async () => {
  const id = currentId.value
  const token = sessionId
  if (!id || loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const record = await ReceiptRecordApi.get(id)
    if (!isCurrent(token)) return
    const recordId = normalizePositiveLong(record.id)
    const projectId = normalizePositiveLong(record.projectId)
    if (recordId !== id || !projectId) throw new Error('回款详情中的记录或项目编号无效，请刷新后重试。')
    if (mode.value === 'update' && record.approvalStatus !== 'draft') throw new Error('回款状态已变化，仅草稿可以编辑。请关闭并刷新列表。')
    detail.value = { ...record, id: recordId, projectId }
    form.value = {
      id: recordId, projectId, receiptNo: record.receiptNo,
      receiptAmount: String(record.receiptAmount), receiptDate: formatDisplayDate(record.receiptDate, ''),
      payerName: record.payerName || '', remark: record.remark || '',
      customData: { ...record.customData }
    }
  } catch (error) {
    if (isCurrent(token)) loadError.value = error instanceof Error ? error.message : '回款详情加载失败，请重新加载。'
  } finally { if (isCurrent(token)) loading.value = false }
}

const open = async (nextMode: Mode, id?: unknown) => {
  if (saving.value) return
  sessionId = sessions.startSession()
  mode.value = nextMode
  form.value = emptyForm()
  detail.value = undefined
  loading.value = false
  loadError.value = ''
  saveError.value = ''
  customValid.value = true
  currentId.value = normalizePositiveLong(id)
  visible.value = true
  if (nextMode !== 'create') {
    if (!currentId.value) loadError.value = '回款记录编号无效，请刷新列表。'
    else await loadRecord()
  }
  await nextTick()
  formRef.value?.clearValidate()
}

const save = async () => {
  if (saving.value || loading.value || loadError.value || readonly.value) return
  const token = sessionId
  saving.value = true
  saveError.value = ''
  try {
    const valid = await formRef.value?.validate().catch(() => false)
    if (!isCurrent(token) || !valid) return
    if (!customValid.value) { saveError.value = '请修正补充字段中的空名称或重复名称。'; return }
    const projectId = normalizePositiveLong(form.value.projectId)
    if (!projectId) throw new Error('请选择有效项目。')
    const payload: ReceiptRecordSaveReqVO = {
      ...(mode.value === 'update' ? { id: currentId.value } : {}),
      receiptNo: form.value.receiptNo.trim(), projectId,
      receiptAmount: form.value.receiptAmount.trim(), receiptDate: form.value.receiptDate,
      payerName: form.value.payerName?.trim(), remark: form.value.remark?.trim(),
      customData: { ...form.value.customData }
    }
    const result = mode.value === 'update' ? await ReceiptRecordApi.update(payload) : await ReceiptRecordApi.create(payload)
    if (!isCurrent(token)) return
    if (mode.value === 'update' ? result !== true : !normalizePositiveLong(result)) throw new Error('保存结果未确认，请关闭并刷新列表核实，避免重复登记。')
    message.success('回款草稿已保存')
    saving.value = false
    visible.value = false
    emit('success')
  } catch (error) {
    if (isCurrent(token)) saveError.value = error instanceof Error ? error.message : '保存未完成，填写内容已保留。请核实列表后再重试。'
  } finally { if (isCurrent(token)) saving.value = false }
}
watch(visible, (value) => { if (!value) { sessions.invalidate(); loading.value = false } }, { flush: 'sync' })
onBeforeUnmount(() => sessions.invalidate())
defineExpose({ open })
</script>

<style scoped>
.receipt-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 20px; }
.receipt-dialog-error { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
.receipt-detail :deep(.el-descriptions__content) { overflow-wrap: anywhere; }
.receipt-remark { white-space: pre-wrap; }
h3 { margin: 22px 0 12px; font-size: 15px; color: #203754; }
@media (max-width: 600px) { .receipt-form-grid { grid-template-columns: 1fr; } }
</style>
