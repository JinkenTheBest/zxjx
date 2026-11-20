<template>
  <Dialog
    v-model="dialogVisible"
    :title="formData.id ? '编辑客户签收' : '新增客户签收'"
    width="min(940px, calc(100vw - 32px))"
  >
    <div class="signoff-form" v-loading="formLoading">
      <header class="signoff-form__hero">
        <div class="signoff-form__hero-icon" aria-hidden="true">
          <Icon icon="ep:document-checked" />
        </div>
        <div>
          <span class="signoff-form__eyebrow">DELIVERY SIGN-OFF</span>
          <h2>{{ formData.id ? '维护客户签收单' : '登记客户签收' }}</h2>
          <p>签收记录将关联项目、出库单与质保周期，请以客户实际确认资料为准。</p>
        </div>
      </header>

      <el-alert
        :closable="false"
        show-icon
        title="客户签收后将进入质保流程，并更新关联出库单和项目状态；请核对出库单与质保日期。"
        type="warning"
      />
      <section v-if="loadErrorMessage" class="signoff-form__state" role="alert">
        <Icon icon="ep:warning" />
        <div><strong>签收详情未准备完成</strong><p>{{ loadErrorMessage }}</p></div>
        <el-button plain type="primary" @click="retryLoad">重试加载</el-button>
      </section>
      <section v-if="submitErrorMessage" class="signoff-form__state signoff-form__state--error" role="alert">
        <Icon icon="ep:circle-close" />
        <div><strong>签收保存未完成</strong><p>{{ submitErrorMessage }}</p></div>
        <el-button plain type="primary" @click="submitForm">重试保存</el-button>
      </section>

      <el-form ref="formRef" class="signoff-form__sections" :model="formData" :rules="formRules" label-position="top">
        <section class="signoff-form__section" aria-labelledby="signoff-document-title">
          <div class="signoff-form__section-heading">
            <div>
              <h3 id="signoff-document-title">签收单信息</h3>
              <p>选择项目和出库单。维修项目可逐单签收，整项目发齐并签齐后才可创建质保记录。</p>
            </div>
            <span>签收依据</span>
          </div>
          <el-row :gutter="18">
            <el-col :xs="24" :sm="12">
              <el-form-item label="签收单号" prop="signoffNo">
                <el-input v-model="formData.signoffNo" data-field="form-signoffNo" maxlength="64" placeholder="请输入签收单号" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="签收日期" prop="signoffDate">
                <el-date-picker v-model="formData.signoffDate" data-field="form-signoffDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择签收日期" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="项目" prop="projectId">
                <ProjectSelect v-model="formData.projectId" class="!w-100%" data-field="form-projectId" @change="handleProjectChange" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="出库单" prop="outboundId">
                <el-select
                  v-model="formData.outboundId"
                  class="!w-100%"
                  clearable
                  data-field="form-outboundId"
                  :disabled="!formData.projectId"
                  filterable
                  :loading="outboundOptionsLoading"
                  :no-data-text="outboundOptionsError || '暂无可签收出库单'"
                  :placeholder="formData.projectId ? '请选择出库单' : '请先选择项目'"
                  @visible-change="handleOutboundVisibleChange"
                >
                  <el-option
                    v-for="outbound in outboundOptions"
                    :key="outbound.id"
                    :label="outboundOptionLabel(outbound)"
                    :value="outbound.id"
                  />
                </el-select>
                <div v-if="outboundOptionsError" class="signoff-form__field-error" role="alert">
                  <span>{{ outboundOptionsError }}</span>
                  <el-button link type="primary" @click="retryOutboundOptions">重新加载</el-button>
                </div>
              </el-form-item>
            </el-col>
          </el-row>
        </section>

        <section class="signoff-form__section" aria-labelledby="signoff-customer-title">
          <div class="signoff-form__section-heading">
            <div>
              <h3 id="signoff-customer-title">客户与质保</h3>
              <p>质保起止日期可同时留空，系统从出库日起计算六个月，结束日为满六个月的前一天。</p>
            </div>
          </div>
          <el-row :gutter="18">
            <el-col :xs="24" :sm="12">
              <el-form-item label="客户名称" prop="customerName" :error="customerError">
                <el-select v-model="formData.customerName" clearable filterable :value-on-clear="''" :loading="customerLoading" :disabled="customerLoading || Boolean(customerError)" placeholder="请选择或搜索客户">
                  <el-option v-if="formData.customerName && !customerOptions.some(customer => customer.customerName === formData.customerName)" :label="formData.customerName" :value="formData.customerName" disabled />
                  <el-option v-for="customer in customerOptions" :key="customer.id" :label="customer.customerName" :value="customer.customerName" />
                </el-select>
                <el-button v-if="customerError" link type="primary" @click="loadCustomers">重新加载客户</el-button>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="签收人" prop="signoffUser">
                <el-input v-model="formData.signoffUser" data-field="form-signoffUser" maxlength="64" placeholder="请输入签收人" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="质保开始" prop="warrantyStartDate">
                <el-date-picker v-model="formData.warrantyStartDate" clearable type="date" value-format="YYYY-MM-DD" placeholder="请选择质保开始日期" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12">
              <el-form-item label="质保结束" prop="warrantyEndDate">
                <el-date-picker v-model="formData.warrantyEndDate" clearable type="date" value-format="YYYY-MM-DD" placeholder="请选择质保结束日期" />
              </el-form-item>
            </el-col>
          </el-row>
        </section>

        <section class="signoff-form__section" aria-labelledby="signoff-files-title">
          <div class="signoff-form__section-heading">
            <div>
              <h3 id="signoff-files-title">正式签收附件</h3>
              <p>上传客户签字、盖章或其他正式签收凭证，支持预览和移除。</p>
            </div>
            <span>最多 10 个文件</span>
          </div>
          <el-form-item class="signoff-form__upload" prop="attachmentUrls">
            <UploadFile v-model="formData.attachmentUrls" :limit="10" />
          </el-form-item>
        </section>

        <section class="signoff-form__section" aria-labelledby="signoff-extra-title">
          <div class="signoff-form__section-heading">
            <div>
              <h3 id="signoff-extra-title">补充信息</h3>
              <p>补充签收相关的扩展信息和备注。</p>
            </div>
          </div>
          <el-form-item class="signoff-form__custom-fields" prop="customData">
            <CustomFieldsEditor v-model="formData.customData" v-model:valid="customFieldsValid" />
          </el-form-item>
          <el-form-item label="备注" prop="remark">
            <el-input v-model="formData.remark" :maxlength="500" :rows="3" placeholder="请输入签收补充说明" show-word-limit type="textarea" />
          </el-form-item>
        </section>
      </el-form>
    </div>
    <template #footer>
      <div class="signoff-form__footer">
        <span>保存前请核对项目、出库单和质保日期。</span>
        <div>
          <el-button :disabled="formLoading" @click="dialogVisible = false">取消</el-button>
          <el-button data-test="signoff-form-submit" :disabled="formLoading || Boolean(loadErrorMessage)" :loading="formLoading" type="primary" @click="submitForm">保存签收单</el-button>
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import {
  ProjectDeliverySignoffApi,
  type ProjectDeliverySignoffSaveReqVO,
  type ProjectDeliverySignoffVO
} from '@/api/project/deliverySignoff'
import {
  normalizePositiveLong,
  ProjectProductOutboundApi,
  type ProjectProductOutboundVO
} from '@/api/project/productOutbound'
import { createSignoffThenRefresh, createSubmitLock } from './signoffActions.mjs'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { ProjectCustomerApi, type ProjectCustomerSimpleVO } from '@/api/project/customer'

interface SignoffFormData {
  id?: string
  signoffNo: string
  projectId: string
  outboundId: string
  customerName: string
  signoffUser: string
  signoffDate: string
  warrantyStartDate: string
  warrantyEndDate: string
  attachmentUrls: string[]
  customData: Record<string, unknown>
  remark: string
}

const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref<FormInstance>()
const submitOnce = createSubmitLock()
const customFieldsValid = ref(true)
const formSourceId = ref<string>()
const loadErrorMessage = ref('')
const submitErrorMessage = ref('')
const outboundOptions = ref<ProjectProductOutboundVO[]>([])
const outboundOptionsLoading = ref(false)
const outboundOptionsError = ref('')
const customerOptions = ref<ProjectCustomerSimpleVO[]>([])
const customerLoading = ref(false)
const customerError = ref('')
let customerRequest = 0
const loadCustomers = async () => {
  const request = ++customerRequest
  customerOptions.value = []
  customerLoading.value = true
  customerError.value = ''
  try {
    const options = await ProjectCustomerApi.getCustomerSimpleList()
    if (request === customerRequest && dialogVisible.value) customerOptions.value = options
  } catch (error) {
    if (request !== customerRequest || !dialogVisible.value) return
    customerError.value = '签收客户加载失败，请重新加载客户'
    console.error('签收客户加载失败：', error)
  } finally {
    if (request === customerRequest) customerLoading.value = false
  }
}
watch(dialogVisible, visible => {
  if (!visible) {
    customerRequest++
    customerOptions.value = []
    customerLoading.value = false
    customerError.value = ''
  }
}, { flush: 'sync' })
onBeforeUnmount(() => { customerRequest++ })
const OUTBOUND_PAGE_SIZE = 100
const OUTBOUND_MAX_PAGES = 100
const OUTBOUND_STATUSES = ['confirmed', 'delivered'] as const
let outboundRequestSequence = 0

const createEmptyForm = (): SignoffFormData => ({
  id: undefined,
  signoffNo: '',
  projectId: '',
  outboundId: '',
  customerName: '',
  signoffUser: '',
  signoffDate: '',
  warrantyStartDate: '',
  warrantyEndDate: '',
  attachmentUrls: [],
  customData: {},
  remark: ''
})
const formData = reactive<SignoffFormData>(createEmptyForm())
const formRules: FormRules = {
  signoffNo: [{ required: true, message: '请输入签收单号', trigger: 'blur' }],
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  outboundId: [{ required: true, message: '请选择出库单', trigger: 'change' }],
  signoffDate: [{ required: true, message: '请选择签收日期', trigger: 'change' }]
}

const asLongString = (value: string | number | undefined) => value == null ? '' : String(value)
const outboundOptionLabel = (outbound: ProjectProductOutboundVO) =>
  [outbound.outboundNo || `出库单 ${outbound.id}`, formatDisplayDate(outbound.outboundDate, '')]
    .filter(Boolean)
    .join(' · ')

const loadOutboundStatusPages = async (
  projectId: string,
  status: (typeof OUTBOUND_STATUSES)[number]
) => {
  const rows: ProjectProductOutboundVO[] = []
  for (let pageNo = 1; pageNo <= OUTBOUND_MAX_PAGES; pageNo += 1) {
    const page = await ProjectProductOutboundApi.getOutboundPage({
      pageNo,
      pageSize: OUTBOUND_PAGE_SIZE,
      projectId,
      status
    })
    const pageRows = page.list ?? []
    rows.push(...pageRows)
    if (!pageRows.length || rows.length >= Number(page.total ?? 0)) return rows
  }
  throw new Error('可签收出库单数量超过加载上限，请缩小项目范围或联系管理员')
}

const loadOutboundOptions = async (projectValue: unknown) => {
  const sequence = ++outboundRequestSequence
  const projectId = normalizePositiveLong(projectValue)
  outboundOptions.value = []
  outboundOptionsError.value = ''
  if (!projectId) return
  outboundOptionsLoading.value = true
  try {
    const groups = await Promise.all(
      OUTBOUND_STATUSES.map((status) => loadOutboundStatusPages(projectId, status))
    )
    if (sequence !== outboundRequestSequence) return
    const uniqueRows = new Map<string, ProjectProductOutboundVO>()
    groups.flat().forEach((outbound) => {
      const outboundId = normalizePositiveLong(outbound.id)
      if (!outboundId || !OUTBOUND_STATUSES.includes(outbound.status as (typeof OUTBOUND_STATUSES)[number])) return
      uniqueRows.set(outboundId, { ...outbound, id: outboundId })
    })
    outboundOptions.value = [...uniqueRows.values()].sort((first, second) => {
      const dateOrder = formatDisplayDate(second.outboundDate, '').localeCompare(formatDisplayDate(first.outboundDate, ''))
      return dateOrder || (first.outboundNo || '').localeCompare(second.outboundNo || '')
    })
  } catch (error) {
    if (sequence === outboundRequestSequence) {
      outboundOptionsError.value = error instanceof Error
        ? error.message
        : '可签收出库单加载失败，请重试'
    }
  } finally {
    if (sequence === outboundRequestSequence) outboundOptionsLoading.value = false
  }
}

const handleProjectChange = (projectId?: string) => {
  formData.outboundId = ''
  outboundOptions.value = []
  outboundOptionsError.value = ''
  formRef.value?.clearValidate('outboundId')
  void loadOutboundOptions(projectId)
}
const retryOutboundOptions = () => void loadOutboundOptions(formData.projectId)
const handleOutboundVisibleChange = (visible: boolean) => {
  if (visible && formData.projectId && !outboundOptionsLoading.value
      && (!outboundOptions.value.length || outboundOptionsError.value)) {
    void loadOutboundOptions(formData.projectId)
  }
}

const assignFormData = (data?: ProjectDeliverySignoffVO) => {
  Object.assign(formData, createEmptyForm(), data ? {
    id: normalizePositiveLong(data.id),
    signoffNo: data.signoffNo || '',
    projectId: asLongString(data.projectId),
    outboundId: asLongString(data.outboundId),
    customerName: data.customerName || '',
    signoffUser: data.signoffUser || '',
    signoffDate: data.signoffDate || '',
    warrantyStartDate: data.warrantyStartDate || '',
    warrantyEndDate: data.warrantyEndDate || '',
    attachmentUrls: [...(data.attachmentUrls || [])],
    customData: data.customData ? { ...data.customData } : {},
    remark: data.remark || ''
  } : {})
}
const open = async (initialData?: ProjectDeliverySignoffVO) => {
  outboundRequestSequence += 1
  outboundOptions.value = []
  outboundOptionsLoading.value = false
  outboundOptionsError.value = ''
  assignFormData(initialData)
  formSourceId.value = formData.id
  loadErrorMessage.value = ''
  submitErrorMessage.value = ''
  customFieldsValid.value = true
  dialogVisible.value = true
  void loadCustomers()
  await nextTick()
  formRef.value?.clearValidate()
  if (formData.id) await loadForm(formData.id)
  else if (formData.projectId) await loadOutboundOptions(formData.projectId)
}

const loadForm = async (id: string) => {
  formLoading.value = true
  loadErrorMessage.value = ''
  try {
    const current = await ProjectDeliverySignoffApi.getSignoff(id)
    const currentId = normalizePositiveLong(current.id)
    if (!currentId || !normalizePositiveLong(current.projectId) || !normalizePositiveLong(current.outboundId)) throw new Error('签收详情中的项目或出库单编号无效')
    if (current.status !== 'pending') throw new Error('签收状态已变化，仅待签收记录可以编辑')
    formSourceId.value = currentId
    assignFormData(current)
    await loadOutboundOptions(formData.projectId)
  } catch (error) {
    loadErrorMessage.value = error instanceof Error ? error.message : '客户签收详情加载失败，请重试'
  } finally { formLoading.value = false }
}
const retryLoad = () => { if (formSourceId.value) void loadForm(formSourceId.value) }

const submitForm = async () => {
  if (loadErrorMessage.value) return
  submitErrorMessage.value = ''
  if (customerLoading.value || customerError.value) {
    submitErrorMessage.value = customerLoading.value ? '签收客户加载中，请稍后保存' : customerError.value
    return
  }
  if (!customFieldsValid.value) {
    message.warning('请先修正补充字段中的空名称或重复名称')
    return
  }
  await submitOnce(async () => {
    formLoading.value = true
    try {
      const valid = await formRef.value?.validate()
      if (valid === false) return
      formData.signoffNo = formData.signoffNo.trim()
      formData.projectId = formData.projectId.trim()
      formData.outboundId = formData.outboundId.trim()
      const projectId = normalizePositiveLong(formData.projectId)
      const outboundId = normalizePositiveLong(formData.outboundId)
      if (!projectId) throw new Error('请选择项目')
      if (!outboundId) throw new Error('请选择出库单')
      if (formData.warrantyStartDate && formData.warrantyEndDate && formData.warrantyEndDate < formData.warrantyStartDate) {
        throw new Error('质保结束日期不能早于开始日期')
      }
      formData.projectId = projectId
      formData.outboundId = outboundId

      const data: ProjectDeliverySignoffSaveReqVO = {
        ...(formData.id ? { id: formData.id } : {}),
        signoffNo: formData.signoffNo.trim(),
        projectId,
        outboundId,
        customerName: formData.customerName.trim() || undefined,
        signoffUser: formData.signoffUser.trim() || undefined,
        signoffDate: formData.signoffDate,
        warrantyStartDate: formData.warrantyStartDate || undefined,
        warrantyEndDate: formData.warrantyEndDate || undefined,
        attachmentUrls: [...formData.attachmentUrls],
        customData: Object.keys(formData.customData).length ? { ...formData.customData } : undefined,
        remark: formData.remark.trim() || undefined
      }

      const performed = await createSignoffThenRefresh({
        confirm: () => message.confirm(`确认提交签收单 ${data.signoffNo} 吗？客户签收后将进入质保流程。`),
        request: async () => {
          const result = formData.id
            ? await ProjectDeliverySignoffApi.updateSignoff(data)
            : await ProjectDeliverySignoffApi.createSignoff(data)
          if (formData.id && result !== true) throw new Error('客户签收更新未成功')
          if (!formData.id && !normalizePositiveLong(result)) throw new Error('客户签收创建未返回有效编号')
          return result
        },
        refresh: async () => emit('success')
      })
      if (performed) {
        dialogVisible.value = false
        message.success(formData.id ? '客户签收已更新' : '客户签收已创建')
      }
    } catch (error) {
      submitErrorMessage.value = error instanceof Error ? error.message : '客户签收保存失败，页面数据已保留，请重试'
      message.error(submitErrorMessage.value)
    } finally {
      formLoading.value = false
    }
  })
}

defineExpose({ open })
</script>

<style scoped>
.signoff-form {
  --signoff-danger-bg: rgb(227 73 73 / 7%);
  --signoff-warning-bg: rgb(229 150 34 / 9%);
  display: grid;
  gap: 16px;
  color: var(--ui-text);
}

.signoff-form__hero,
.signoff-form__section,
.signoff-form__state {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.signoff-form__hero {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 16px;
  align-items: center;
  padding: 18px 20px;
  background: linear-gradient(135deg, var(--ui-gold-050), var(--ui-surface) 62%);
}

.signoff-form__hero-icon {
  display: grid;
  width: 46px;
  height: 46px;
  place-items: center;
  border: 1px solid rgb(200 138 36 / 24%);
  border-radius: 14px;
  background: var(--ui-surface);
  color: var(--ui-gold-700);
  font-size: 24px;
}

.signoff-form__eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
}

.signoff-form__hero h2,
.signoff-form__section-heading h3 {
  margin: 0;
  color: var(--ui-navy-950);
}

.signoff-form__hero h2 {
  margin-top: 4px;
  font-size: 21px;
}

.signoff-form__hero p,
.signoff-form__section-heading p {
  margin: 5px 0 0;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.signoff-form__sections {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.signoff-form__section {
  padding: 22px 24px 4px;
}

.signoff-form__section :deep(.el-form-item) {
  margin-bottom: 24px;
}

.signoff-form__state {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
  border-left: 4px solid var(--ui-danger);
  background: var(--signoff-danger-bg);
}

.signoff-form__state > svg {
  color: var(--ui-danger);
  font-size: 20px;
}

.signoff-form__state strong {
  color: var(--ui-navy-900);
  font-size: 13px;
}

.signoff-form__state p {
  margin: 3px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.signoff-form__state--error {
  border-left-color: var(--ui-warning);
  background: var(--signoff-warning-bg);
}

.signoff-form__state--error > svg {
  color: var(--ui-warning);
}

.signoff-form__section-heading {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--ui-border);
}

.signoff-form__section-heading h3 {
  font-size: 16px;
}

.signoff-form__section-heading > span,
.signoff-form__footer > span {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.signoff-form__section :deep(.el-form-item__label) {
  color: var(--ui-text);
  font-weight: 600;
}

.signoff-form__field-error {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--ui-danger);
  font-size: 12px;
}

.signoff-form__section :deep(.el-input),
.signoff-form__section :deep(.el-select),
.signoff-form__section :deep(.el-date-editor) {
  width: 100%;
}

.signoff-form__upload :deep(.el-form-item__content),
.signoff-form__custom-fields :deep(.el-form-item__content) {
  display: block;
}

.signoff-form__footer {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.signoff-form :deep(.el-input__wrapper:focus-within),
.signoff-form :deep(.el-select__wrapper:focus-within),
.signoff-form :deep(.el-textarea__inner:focus),
.signoff-form :deep(.el-button:focus-visible) {
  outline: 3px solid rgb(40 120 232 / 20%);
  outline-offset: 2px;
}

@media (max-width: 700px) {
  .signoff-form__section-heading,
  .signoff-form__footer,
  .signoff-form__state {
    align-items: flex-start;
    flex-direction: column;
  }

  .signoff-form__state {
    display: flex;
  }

  .signoff-form__footer > div {
    align-self: flex-end;
  }
}

@media (prefers-reduced-motion: reduce) {
  .signoff-form,
  .signoff-form :deep(*) {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
