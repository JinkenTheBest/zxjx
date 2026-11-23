<script setup lang="ts">
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import { createContract, getContract, getContractPage, updateContract, type Contract, type ContractLongId } from '@/api/contracts'
import { getCustomerOptions } from '@/api/customers'
import { formatTaxTotal } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 20
const contracts = ref<Contract[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const showForm = ref(false)
const editingId = ref<ContractLongId>()
const formLoading = ref(false)
const saving = ref(false)
const formError = ref('')
const attachmentEditor = ref<{ busy: boolean; valid: boolean }>()
const filters = reactive<{ contractNo: string; customerId: string; status: '' | 'active' | 'voided' }>({ contractNo: '', customerId: '', status: '' })
const form = reactive({ contractNo: '', customerId: '', remark: '', attachmentUrls: [] as string[], customFields: [] as CustomFieldEntry[] })
const customerChoices = ref<Array<{ label: string; value: string }>>([])
const customerError = ref('')
const customerLoading = ref(false)
const loadCustomerOptions = async () => {
  if (!await requireSession()) return
  customerLoading.value = true; customerError.value = ''
  try { customerChoices.value = (await getCustomerOptions()).map(customer => ({ label: customer.customerName, value: customer.id })) }
  catch (cause) { customerError.value = cause instanceof Error ? cause.message : '客户选择读取失败，请重试' }
  finally { customerLoading.value = false }
}
const statusOptions = [
  { label: '全部状态', value: '' }, { label: '有效', value: 'active' }, { label: '已作废', value: 'voided' }
]
const hasMore = computed(() => contracts.value.length < total.value)
const canCreate = computed(() => decidePermission('project:contract:create') === 'allowed')
const canUpdate = computed(() => decidePermission('project:contract:update') === 'allowed')

const statusText = (status: string) => status === 'active' ? '有效' : status === 'voided' ? '已作废' : '未知状态'
const resetForm = () => {
  form.contractNo = ''; form.customerId = ''; form.remark = ''; form.attachmentUrls = []; form.customFields = []
  editingId.value = undefined; formError.value = ''
}
const customDataToEntries = (value?: Record<string, unknown>): CustomFieldEntry[] => Object.entries(value || {}).map(([key, item]) => ({ key, value: item == null ? '' : String(item) }))
const entriesToCustomData = (): Record<string, string> | undefined => {
  const result: Record<string, string> = {}
  for (const entry of form.customFields) {
    const key = entry.key.trim(); const value = entry.value.trim()
    if (!key && !value) continue
    if (!key) throw new Error('合同保存：补充字段名称不能为空')
    if (Object.prototype.hasOwnProperty.call(result, key)) throw new Error(`合同保存：补充字段“${key}”重复`)
    result[key] = value
  }
  return Object.keys(result).length ? result : undefined
}

const load = async (reset = true) => {
  if (!await requireSession()) return
  if (reset) { loading.value = true; pageNo.value = 1; error.value = '' } else loadingMore.value = true
  try {
    const result = await getContractPage({
      pageNo: pageNo.value,
      pageSize: PAGE_SIZE,
      ...(filters.contractNo.trim() ? { contractNo: filters.contractNo.trim() } : {}),
      ...(filters.customerId ? { customerId: filters.customerId } : {}),
      ...(filters.status ? { status: filters.status } : {})
    })
    const items = result.list || result.records || []
    contracts.value = reset ? items : contracts.value.concat(items.filter((item) => !contracts.value.some((known) => known.id === item.id)))
    total.value = result.total
    pageNo.value += 1
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '合同列表读取：读取失败，请重试'
  } finally {
    loading.value = false; loadingMore.value = false
  }
}

const startCreate = () => { resetForm(); showForm.value = true }
const startEdit = async (id: string) => {
  if (!canUpdate.value || formLoading.value) return
  resetForm(); editingId.value = id; showForm.value = true; formLoading.value = true
  try {
    const item = await getContract(id)
    form.contractNo = item.contractNo; form.customerId = item.customerId || '';
    if (item.customerId && item.customerName && !customerChoices.value.some(choice => choice.value === item.customerId)) customerChoices.value.push({ label: item.customerName, value: item.customerId });
    form.remark = item.remark || ''; form.attachmentUrls = [...(item.attachmentUrls || [])]; form.customFields = customDataToEntries(item.customData)
  } catch (reason) {
    formError.value = reason instanceof Error ? reason.message : '合同详情读取：读取失败，请重试'
  } finally { formLoading.value = false }
}
const closeForm = () => { if (!saving.value && !attachmentEditor.value?.busy) { showForm.value = false; resetForm() } }
const save = async () => {
  if (saving.value) return
  if (!form.contractNo.trim()) { formError.value = '合同保存：请输入合同编号'; return }
  if (attachmentEditor.value?.busy) { formError.value = '合同保存：附件仍在上传，请稍候'; return }
  if (attachmentEditor.value && !attachmentEditor.value.valid) { formError.value = '合同保存：请先处理失败附件'; return }
  saving.value = true; formError.value = ''
  try {
    const payload = { contractNo: form.contractNo.trim(), customerId: form.customerId || null, remark: form.remark.trim(), attachmentUrls: [...form.attachmentUrls], customData: entriesToCustomData() }
    if (editingId.value) await updateContract(editingId.value, payload)
    else await createContract(payload)
    uni.showToast({ title: editingId.value ? '合同已更新' : '合同已创建', icon: 'success' })
    showForm.value = false; resetForm(); await load(true)
  } catch (reason) {
    formError.value = reason instanceof Error ? reason.message : '合同保存：保存失败，请重试'
  } finally { saving.value = false }
}
const openDetail = (id: string) => navigateTo(`/pages/contracts/detail?id=${encodeURIComponent(id)}`)
onShow(() => { void load(true); void loadCustomerOptions() })
</script>

<template>
  <view class="contracts-page secondary-page">
    <PageHeader title="合同管理" eyebrow="CONTRACTS" back></PageHeader>
    <view class="filter-card zx-card">
      <input v-model="filters.contractNo" class="filter-input" placeholder="输入合同编号检索" confirm-type="search" @confirm="load(true)" />
      <BusinessPicker v-model="filters.customerId" :options="[{ label: '全部客户', value: '' }, ...customerChoices]" title="筛选客户" placeholder="全部客户" :disabled="customerLoading" />
      <view v-if="customerError" class="form-error">{{ customerError }}<button @click="loadCustomerOptions">重新加载客户</button></view>
      <BusinessPicker v-model="filters.status" :options="statusOptions" />
      <view class="filter-actions"><button class="secondary-button" @click="filters.contractNo='';filters.customerId='';filters.status='';load(true)">重置</button><button class="primary-button" @click="load(true)">查询</button></view>
    </view>
    <BusinessState v-if="loading" type="loading" title="合同列表加载中" />
    <BusinessState v-else-if="error && !contracts.length" type="error" title="合同列表加载失败" :description="error" />
    <BusinessState v-else-if="!contracts.length" type="empty" title="暂无合同" description="当前筛选条件下没有合同记录。" />
    <view v-else class="contract-list">
      <view class="record-list" v-if="contracts.length"><view v-for="item in contracts" :key="item.id" class="contract-card zx-card">
        <view class="contract-card__head"><view><text class="contract-card__eyebrow">合同档案</text><text class="contract-card__no">{{ item.contractNo }}</text></view><text class="contract-status" :class="`contract-status--${item.status}`">{{ statusText(item.status) }}</text></view>
        <view class="contract-card__meta">
          <text>客户：{{ item.customerName || '未选择' }}</text>
          <text>合同金额（元）：{{ formatTaxTotal(item.contractAmount) }}</text>
          <text>关联项目 {{ item.projectIds.length }} 个</text>
          <text>附件 {{ item.attachmentUrls?.length || 0 }} 个</text>
        </view>
        <text v-if="item.remark" class="contract-card__remark">{{ item.remark }}</text>
        <view class="contract-card__actions"><button @click="openDetail(item.id)">查看详情</button><button v-if="canUpdate && item.status === 'active'" @click="startEdit(item.id)">编辑</button></view>
      </view></view>
      <BusinessState v-if="error" type="error" title="更多合同加载失败" :description="error" />
      <button v-if="hasMore" class="load-more" :loading="loadingMore" @click="load(false)">{{ loadingMore ? '加载中…' : '加载更多' }}</button>
      <text v-else class="list-end">已加载全部 {{ total }} 条合同</text>
    </view>
    <view v-if="showForm" class="sheet-mask" @click="closeForm"><view class="form-sheet" @click.stop>
      <view class="form-sheet__head"><view><text class="form-sheet__eyebrow">合同信息</text><text class="form-sheet__title">{{ editingId ? '编辑合同' : '新建合同' }}</text></view><button @click="closeForm">关闭</button></view>
      <scroll-view class="form-sheet__body" scroll-y>
        <BusinessState v-if="formLoading" type="loading" title="合同详情加载中" />
        <template v-else>
          <view class="form-field"><text>合同编号 <text class="required">必填</text></text><input v-model="form.contractNo" placeholder="请输入合同编号" /></view>
          <view class="form-field"><text>客户（选填）</text><BusinessPicker v-model="form.customerId" :options="[{ label: '不选择客户', value: '' }, ...customerChoices]" title="选择客户" placeholder="请选择客户（选填）" :disabled="customerLoading" /></view>
          <view v-if="customerError" class="form-error">{{ customerError }}<button @click="loadCustomerOptions">重新加载客户</button></view>
          <view class="form-field"><text>备注</text><textarea v-model="form.remark" maxlength="500" placeholder="请输入合同备注（选填）"></textarea></view>
          <view class="form-field"><text>附件</text><AttachmentEditor ref="attachmentEditor" v-model="form.attachmentUrls" utf8-text-preview allow-download /></view>
          <view class="form-field"><text>补充字段</text><CustomFieldsEditor v-model="form.customFields" /></view>
          <view v-if="formError" class="form-error">{{ formError }}</view>
          <button class="save-button zx-pressable" :loading="saving" @click="save">{{ saving ? '保存中…' : '保存合同' }}</button>
        </template>
      </scroll-view>
    </view></view>
  <FloatingAction v-if="canCreate && !showForm" label="新建合同" @click="startCreate" />
  </view>
</template>

<style scoped lang="scss">
.contracts-page{min-height:100vh;padding:0 28rpx;background:var(--zx-color-canvas)}.header-action{height:60rpx;margin:0;padding:0 20rpx;border-radius:16rpx;background:var(--zx-color-primary);color:#fff;font-size:22rpx;line-height:60rpx}.filter-card{display:flex;flex-direction:column;gap:14rpx;margin:20rpx 0 26rpx;padding:22rpx}.filter-input{height:86rpx;padding:0 24rpx;border:1rpx solid var(--zx-color-border);border-radius:18rpx;background:#fff;color:var(--zx-color-title);font-size:26rpx}.filter-actions{display:grid;grid-template-columns:1fr 1.4fr;gap:14rpx}.filter-actions button{height:72rpx;margin:0;border-radius:16rpx;font-size:24rpx;line-height:70rpx}.secondary-button{border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-text)}.primary-button,.save-button{background:var(--zx-color-primary);color:#fff}.contract-list{display:flex;flex-direction:column;gap:18rpx}.contract-card{padding:26rpx}.contract-card__head{display:flex;align-items:flex-start;justify-content:space-between;gap:20rpx}.contract-card__head>view{display:flex;min-width:0;flex:1;flex-direction:column}.contract-card__eyebrow,.form-sheet__eyebrow{color:var(--zx-color-primary);font-size:18rpx;font-weight:800;letter-spacing:2rpx}.contract-card__no{margin-top:5rpx;overflow:hidden;color:var(--zx-color-title);font-size:31rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.contract-status{padding:8rpx 14rpx;border-radius:99rpx;font-size:20rpx;font-weight:800}.contract-status--active{background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark)}.contract-status--voided{background:#eef1f5;color:var(--zx-color-muted)}.contract-card__meta{display:flex;flex-wrap:wrap;gap:24rpx;margin-top:20rpx;color:var(--zx-color-muted);font-size:22rpx}.contract-card__remark{display:-webkit-box;margin-top:16rpx;overflow:hidden;color:var(--zx-color-text);font-size:23rpx;line-height:1.55;-webkit-box-orient:vertical;-webkit-line-clamp:2}.contract-card__actions{display:grid;grid-template-columns:1fr 1fr;gap:12rpx;margin-top:22rpx}.contract-card__actions button{height:66rpx;margin:0;border:1rpx solid var(--zx-color-border);border-radius:15rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:22rpx;line-height:64rpx}.load-more{height:72rpx;margin:4rpx 0;border-radius:16rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:23rpx;line-height:72rpx}.list-end{padding:12rpx 0;color:var(--zx-color-muted);font-size:21rpx;text-align:center}.sheet-mask{position:fixed;z-index:50;inset:0;display:flex;align-items:flex-end;background:rgba(10,28,44,.5)}.form-sheet{display:flex;width:100%;height:min(82vh,1280rpx);flex-direction:column;border-radius:34rpx 34rpx 0 0;background:var(--zx-color-canvas)}.form-sheet__head{display:flex;align-items:center;justify-content:space-between;padding:28rpx;border-bottom:1rpx solid var(--zx-color-border)}.form-sheet__head>view{display:flex;flex-direction:column}.form-sheet__title{margin-top:4rpx;color:var(--zx-color-title);font-size:32rpx;font-weight:900}.form-sheet__head button{height:56rpx;margin:0;padding:0 18rpx;border-radius:14rpx;background:#fff;color:var(--zx-color-text);font-size:21rpx;line-height:56rpx}.form-sheet__body{min-height:0;flex:1;padding:26rpx 28rpx calc(36rpx + env(safe-area-inset-bottom))}.form-field{display:flex;flex-direction:column;gap:12rpx;margin-bottom:24rpx;color:var(--zx-color-title);font-size:24rpx;font-weight:700}.required{color:var(--zx-color-danger);font-size:19rpx}.form-field>input,.form-field>textarea{width:100%;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:17rpx;background:#fff;color:var(--zx-color-title);font-size:25rpx;font-weight:400}.form-field>input{height:84rpx}.form-field>textarea{min-height:140rpx;padding-top:18rpx}.form-error{margin-bottom:18rpx;padding:18rpx;border-radius:16rpx;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:22rpx;line-height:1.5}.save-button{width:100%;height:86rpx;margin:0;border-radius:19rpx;font-size:27rpx;font-weight:800;line-height:86rpx}.page-bottom-space{height:calc(132rpx + env(safe-area-inset-bottom))}
</style>
