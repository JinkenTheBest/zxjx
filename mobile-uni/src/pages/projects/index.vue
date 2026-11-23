<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import ProcessProgress from '@/components/ProcessProgress.vue'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'

import {
  createProject, getCustomers, getProject, getProjectPage,
  updateProject, type Project, type ProjectSave, type ProjectUpdate, type SimpleOption
} from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { eventValue, formatDate, formatNumber, fromCustomEntries, toCustomEntries } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { isSavedTaxRateLocked, savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { decidePermission } from '@/platform/permissions'
import { navigateTo, replaceWith } from '@/platform/navigation'
import { useProjectLeaveGuard } from '@/platform/useProjectLeaveGuard'

type Mode = 'list' | 'form'
type ProjectForm = ((ProjectSave & { id?: never }) | (ProjectUpdate & Pick<ProjectSave, 'productQty'>))
  & { contractAmount: string; taxRate: string; customEntries: CustomFieldEntry[] }
type ProjectFormField = 'projectName' | 'customerId' | 'productQty' | 'planFinishDate'
const PAGE_SIZE = 10
const mode = ref<Mode>('list'), rows = ref<Project[]>([]), total = ref(0), pageNo = ref(1), keyword = ref('')
const loading = ref(false), saving = ref(false), error = ref(''), formError = ref('')
const fieldError = ref<{ field: ProjectFormField; message: string }>()
const customers = ref<SimpleOption[]>([])
const blank = (): ProjectForm => ({ projectName: '', projectType: 'REPAIR', customerId: '', productQty: '1', productUnit: '台', status: 'opened', contractAmount: '', taxRate: '0', returnToFactoryDate: null, customEntries: [] })
const form = ref<ProjectForm>(blank())
const taxRateLocked = ref(false)
const originalProjectDates = ref<Pick<ProjectForm, 'startDate' | 'planFinishDate'>>({})
const formBaseline = ref('')
const leavePromptOpen = ref(false)
const hasUnsavedChanges = computed(() => mode.value === 'form' && JSON.stringify(form.value) !== formBaseline.value)
const can = (permission: string) => decidePermission(permission) === 'allowed'
const allowed = computed(() => decidePermission('project:base:query'))
const customerOptions = computed<PickerOption[]>(() => customers.value.map((item) => ({ label: item.name, value: item.id })))
const projectTypes: PickerOption[] = [{ label: '维修', value: 'REPAIR' }, { label: '制作', value: 'PROCESS' }]
const projectTypeLabel = computed(() => projectTypes.find(option => option.value === form.value.projectType)?.label || '未记录')
const statuses: Record<string, string> = { opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认', pending_dispatch: '待分派', dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收', reworking: '返修中', pending_inbound: '待入库', partial_inbound: '部分入库', pending_outbound: '待发货', partial_outbound: '部分发货', delivered: '已发货', warranty: '售后/质保中', completed: '已完成', cancelled: '已取消', voided: '已作废' }

const load = async () => {
  loading.value = true; error.value = ''
  try { const result = await getProjectPage({ pageNo: pageNo.value, pageSize: PAGE_SIZE, keyword: keyword.value.trim() || undefined }); rows.value = result.list; total.value = result.total }
  catch (reason) { error.value = reason instanceof Error ? reason.message : '项目列表读取：加载失败' }
  finally { loading.value = false }
}
const openCreate = async () => {
  formError.value = ''
  fieldError.value = undefined
  originalProjectDates.value = {}
  form.value = blank()
  taxRateLocked.value = false
  await loadCustomers()
  formBaseline.value = JSON.stringify(form.value)
  mode.value = 'form'
}
const loadCustomers = async () => { if (!customers.value.length) customers.value = await getCustomers() }
const openEdit = async (id: string) => {
  formError.value = ''
  fieldError.value = undefined
  try {
    const item = await getProject(id); await loadCustomers()
    const contractAmount = String(item.contractAmountText ?? item.contractAmount ?? '').trim()
    const taxRate = savedTaxRate(item.taxRate)
    taxRateLocked.value = isSavedTaxRateLocked(taxRate)
    originalProjectDates.value = {
      startDate: formatDate(item.startDate, false).replace('—', '') || undefined,
      planFinishDate: formatDate(item.planFinishDate, false).replace('—', '') || undefined
    }
    form.value = { id: item.id, projectName: item.projectName, projectType: item.projectType || undefined, customerId: item.customerId || '', productName: item.productName, specModel: item.specModel, productQty: String(item.productQty), productUnit: item.productUnit, status: 'opened', contractAmount, taxRate, returnToFactoryDate: formatDate(item.returnToFactoryDate, false).replace('—', '') || null, ...originalProjectDates.value, remark: item.remark, customEntries: toCustomEntries(item.customData) }
    formBaseline.value = JSON.stringify(form.value)
    mode.value = 'form'
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '项目读取：加载失败' }
}
const openDetail = async (id: string) => { try { await navigateTo(`/pages/projects/detail?id=${encodeURIComponent(id)}`) } catch { error.value = '项目详情页面打开失败，请重试' } }

const clearFieldError = (field: ProjectFormField) => {
  if (fieldError.value?.field === field) fieldError.value = undefined
}

const showFieldError = async (field: ProjectFormField, message: string) => {
  fieldError.value = { field, message }
  await nextTick()
  if (mode.value !== 'form' || fieldError.value?.field !== field) return
  uni.pageScrollTo({
    selector: `#project-field-${field}`,
    duration: 200,
    fail: () => uni.showToast({ title: message, icon: 'none' })
  })
}

const save = async () => {
  if (saving.value) return
  formError.value = ''
  if (!form.value.projectName.trim()) return showFieldError('projectName', '请输入项目名称')
  if (!form.value.customerId) return showFieldError('customerId', '请选择客户')
  if (!form.value.id) {
    const quantity = Number(form.value.productQty)
    if (!Number.isFinite(quantity) || quantity <= 0) return showFieldError('productQty', '产品数量必须大于 0')
  }
  const original = originalProjectDates.value
  const startDate = form.value.startDate || original.startDate
  const planFinishDate = form.value.planFinishDate || original.planFinishDate
  if (startDate && planFinishDate && planFinishDate < startDate
    && (startDate !== original.startDate || planFinishDate !== original.planFinishDate)) {
    return showFieldError('planFinishDate', '计划完工日期不能早于开工日期')
  }
  fieldError.value = undefined
  const contractAmount = form.value.contractAmount.trim()
  const rateError = taxRateError(form.value.taxRate)
  if (rateError) { formError.value = `项目保存：${rateError}`; return }
  saving.value = true
  const { customEntries, ...values } = form.value
  const data = { ...values, contractAmount: contractAmount || undefined, taxRate: savedTaxRate(values.taxRate), returnToFactoryDate: values.returnToFactoryDate || null, startDate: values.startDate || undefined, planFinishDate: values.planFinishDate || undefined, projectName: form.value.projectName.trim(), customData: fromCustomEntries(customEntries) }
  try {
    if (data.id !== undefined) {
      const { projectType, productQty, ...updateData } = data
      await updateProject(updateData)
    } else {
      await createProject(data)
    }
    uni.showToast({ title: '项目已保存', icon: 'success' })
    mode.value = 'list'
    await load()
  }
  catch (reason) { formError.value = reason instanceof Error ? reason.message : '项目保存：操作失败' }
  finally { saving.value = false }
}
const backToList = async () => {
  if (saving.value || leavePromptOpen.value) return
  if (hasUnsavedChanges.value) {
    leavePromptOpen.value = true
    try {
      const discard = await new Promise<boolean>((resolve, reject) => uni.showModal({
        title: '项目尚未保存', content: '离开后本次填写的内容将丢弃，是否继续？',
        confirmText: '放弃离开', cancelText: '继续填写',
        success: result => resolve(result.confirm), fail: reject
      }))
      if (!discard || saving.value) return
    } catch (reason) {
      const message = '项目返回：未能打开离开确认，请重试'
      console.error(message, reason)
      uni.showToast({ title: message, icon: 'none' })
      return
    }
    finally { leavePromptOpen.value = false }
  }
  mode.value = 'list'; formError.value = ''
}
onBackPress(() => {
  if (mode.value !== 'form') return false
  void backToList()
  return true
})
useProjectLeaveGuard({
  editing: computed(() => mode.value === 'form'),
  dirty: hasUnsavedChanges,
  backToList,
  reportError: message => { formError.value = message; uni.showToast({ title: message, icon: 'none' }) }
})
watch(pageNo, () => void load())
onLoad((query) => {
  const projectId = normalizeLongId(query?.projectId)
  if (projectId) void replaceWith(`/pages/projects/detail?id=${projectId}`).catch(() => { error.value = '项目详情页面打开失败，请重试' })
})
onMounted(() => { if (allowed.value === 'allowed') void load() })
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="mode === 'list' ? '项目档案' : (form.id ? '编辑项目' : '新建项目')" eyebrow="PROJECTS" back :back-action="mode === 'list' ? undefined : backToList" />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无项目查看权限" description="请联系管理员配置项目档案权限。" />
    <template v-else-if="mode === 'list'">
      <view class="business-toolbar zx-card"><input v-model="keyword" placeholder="项目名称或编号" @confirm="pageNo=1;load()" /><button @click="pageNo=1;load()">查询</button></view>
      
      <BusinessState v-if="loading" type="loading" title="正在读取项目" />
      <BusinessState v-else-if="error" type="error" title="项目加载失败" :description="error" @click="load" />
      <BusinessState v-else-if="!rows.length" type="empty" title="暂无项目" />
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card">
        <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.projectName }}</text><text class="business-card__sub">{{ item.projectCode }} · {{ item.customerName || '客户信息暂缺' }}</text></view><text class="business-status">{{ statuses[item.status] || item.status }}</text></view>
        <ProcessProgress :value="item.acceptanceProgressPercent" label="验收进度" /><view class="business-grid"><view><text>项目类型</text><text>{{ item.projectType === 'PROCESS' ? '制作' : '维修' }}</text></view><view><text>产品数量</text><text>{{ formatNumber(item.productQty) }} {{ item.productUnit || '' }}</text></view><view><text>验收合格</text><text>{{ formatNumber(item.acceptedQualifiedQty) }}</text></view></view>
        <view class="business-actions"><button @click="openDetail(item.id)">详情</button><button v-if="can('project:base:update')" @click="openEdit(item.id)">编辑</button></view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </template>

    <template v-else-if="mode === 'form'">
      
      <view class="form-card zx-card"><text class="form-card__title">项目与产品</text>
        <label id="project-field-projectName" class="form-field">
          <text>项目名称 *</text>
          <input v-model="form.projectName" maxlength="100" placeholder="请输入项目名称" @input="clearFieldError('projectName')" />
          <view v-if="fieldError?.field === 'projectName'" class="project-field-error">{{ fieldError.message }}</view>
        </label>
        <label class="form-field">
          <text>{{ form.id ? '项目类型' : '项目类型 *' }}</text>
          <input v-if="form.id" :value="projectTypeLabel" disabled />
          <BusinessPicker v-else v-model="form.projectType" :options="projectTypes" />
        </label>
        <label id="project-field-customerId" class="form-field">
          <text>客户 *</text>
          <BusinessPicker v-model="form.customerId" :options="customerOptions" placeholder="请选择客户" @update:model-value="clearFieldError('customerId')" />
          <view v-if="fieldError?.field === 'customerId'" class="project-field-error">{{ fieldError.message }}</view>
        </label>
        <label class="form-field"><text>产品名称</text><input v-model="form.productName" placeholder="可不填写名称" /></label>
        <label class="form-field"><text>规格型号</text><input v-model="form.specModel" /></label>
        <label id="project-field-productQty" class="form-field">
          <text>{{ form.id ? '产品数量' : '产品数量 *' }}</text>
          <input v-if="form.id" :value="form.productQty" disabled />
          <input v-else v-model="form.productQty" type="number" placeholder="请输入数量" @input="clearFieldError('productQty')" />
          <view v-if="fieldError?.field === 'productQty'" class="project-field-error">{{ fieldError.message }}</view>
        </label>
        <label class="form-field"><text>产品单位</text><input v-model="form.productUnit" /></label>
      </view>
      <view class="form-card zx-card"><text class="form-card__title">计划与金额</text>
        <TaxAmountFields v-model:amount="form.contractAmount" v-model:tax-rate="form.taxRate"
          amount-label="含税项目金额" net-label="税后项目金额" :locked="taxRateLocked" />
        <label class="form-field"><text>开工日期</text><BusinessDatePicker :value="form.startDate" @change="form.startDate=eventValue($event); clearFieldError('planFinishDate')"><view class="picker-like">{{ form.startDate || '请选择' }}</view></BusinessDatePicker></label>
        <view class="form-field"><text>回厂日期（选填）</text><BusinessDatePicker :value="form.returnToFactoryDate || ''" @change="form.returnToFactoryDate=eventValue($event)"><view class="picker-like">{{ form.returnToFactoryDate || '请选择回厂日期' }}</view></BusinessDatePicker><button v-if="form.returnToFactoryDate" class="mini-button" @click="form.returnToFactoryDate=null">清空回厂日期</button></view>
        <label id="project-field-planFinishDate" class="form-field">
          <text>计划完工</text>
          <BusinessDatePicker :value="form.planFinishDate" @change="form.planFinishDate=eventValue($event); clearFieldError('planFinishDate')"><view class="picker-like">{{ form.planFinishDate || '请选择' }}</view></BusinessDatePicker>
          <view v-if="fieldError?.field === 'planFinishDate'" class="project-field-error">{{ fieldError.message }}</view>
        </label>
        <label class="form-field"><text>备注</text><textarea v-model="form.remark" maxlength="500" /></label>
        <text class="form-card__title custom-title">补充字段</text><CustomFieldsEditor v-model="form.customEntries" />
      </view>
      <text v-if="formError" class="form-error">{{ formError }}</text><button class="primary-submit" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存项目' }}</button>
    </template>

<view class="empty-gap" />
  <FloatingAction v-if="allowed!=='denied' && mode === 'list' && can('project:base:create')" label="新建项目" @click="openCreate" />
  </view>
</template>

<style scoped lang="scss">
.form-error { padding: 0; background: transparent; }
.picker-like{display:flex;height:82rpx;align-items:center;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:25rpx}.custom-title{margin-top:26rpx}.repair-form{margin-top:20rpx;padding-top:4rpx;border-top:1rpx solid var(--zx-color-border)}
.project-field-error {
  color: var(--zx-color-danger);
  font-size: 24rpx;
  line-height: 1.5;
}
</style>
