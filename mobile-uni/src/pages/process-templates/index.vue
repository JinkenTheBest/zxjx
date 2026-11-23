<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, onMounted, ref, watch } from 'vue'

import { createTemplate, deleteTemplate, getDepts, getTemplate, getTemplatePage, getUsers, updateTemplate, type ProcessTemplate, type SimpleOption, type TemplateItem, type TemplateSave } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { eventValue } from '@/domain/businessDisplay'
import { isSavedTaxRateLocked, savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

type Mode = 'list' | 'form'
type TemplateItemForm = TemplateItem & { initialLaborAmount: string; taxRate: string; savedTaxRateLocked: boolean }
type TemplateForm = Omit<TemplateSave, 'items'> & { items: TemplateItemForm[] }
const PAGE_SIZE = 10
const mode = ref<Mode>('list'), rows = ref<ProcessTemplate[]>([]), total = ref(0), pageNo = ref(1), keyword = ref('')
const loading = ref(false), saving = ref(false), error = ref(''), formError = ref(''), readonly = ref(false)
const depts = ref<SimpleOption[]>([]), users = ref<SimpleOption[]>([])
const blank = (): TemplateForm => ({ templateCode: '', templateName: '', enabled: true, items: [] })
const form = ref<TemplateForm>(blank())
const allowed = computed(() => decidePermission('project:process-template:query'))
const can = (permission: string) => decidePermission(permission) === 'allowed'
const enabledOptions: PickerOption[] = [{ label: '启用', value: 1 }, { label: '停用', value: 0 }]
const deptOptions = computed<PickerOption[]>(() => [{ label: '不指定', value: '' }, ...depts.value.map((item) => ({ label: item.name, value: item.id }))])
const userOptions = computed<PickerOption[]>(() => [{ label: '不指定', value: '' }, ...users.value.map((item) => ({ label: item.name, value: item.id }))])
const loadOptions = async () => { if (!depts.value.length || !users.value.length) [depts.value, users.value] = await Promise.all([getDepts(), getUsers()]) }
const load = async () => { loading.value = true; error.value = ''; try { const result = await getTemplatePage({ pageNo: pageNo.value, pageSize: PAGE_SIZE, templateName: keyword.value.trim() || undefined }); rows.value = result.list; total.value = result.total } catch (reason) { error.value = reason instanceof Error ? reason.message : '工序模板列表读取：加载失败' } finally { loading.value = false } }
const addItem = () => form.value.items.push({ processCode: '', processName: '', sortNo: form.value.items.length + 1, weightPercent: '0', initialLaborAmount: '', taxRate: '0', savedTaxRateLocked: false, targetQty: '', planStartDate: '', planFinishDate: '' })
const removeItem = (index: number) => { form.value.items.splice(index, 1); form.value.items.forEach((item, current) => { item.sortNo = current + 1 }) }
const open = async (itemId?: string, readOnly = false) => {
  if (readOnly && itemId) { try { await navigateTo(`/pages/process-templates/detail?id=${encodeURIComponent(itemId)}`) } catch { error.value = '工序模板详情页面打开失败，请重试' }; return }
  formError.value = ''; readonly.value = readOnly
  try {
    await loadOptions()
    if (itemId) {
      const item = await getTemplate(itemId)
      form.value = {
        ...item,
        items: (item.items || []).map(row => ({
          ...row,
          initialLaborAmount: String(row.initialLaborAmount ?? ''),
          taxRate: savedTaxRate(row.taxRate),
          savedTaxRateLocked: isSavedTaxRateLocked(row.taxRate)
        }))
      }
    } else form.value = blank()
    mode.value = 'form'
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '工序模板读取：加载失败' }
}
const validateItem = (item: TemplateItemForm, index: number): string => {
  const prefix = `第${index + 1}道工序`
  if (!item.processCode.trim() || !item.processName.trim()) return `${prefix}请填写编码和名称`
  if (item.initialLaborAmount.trim() && !/^\d{1,16}(\.\d{1,2})?$/.test(item.initialLaborAmount.trim())) return `${prefix}初始工费须为非负数，最多16位整数和2位小数`
  const taxIssue = taxRateError(item.taxRate)
  if (taxIssue) return `${prefix}${taxIssue}`
  if (Number(item.targetQty) <= 0) return `${prefix}目标产出数量须大于0`
  if (!item.planStartDate || !item.planFinishDate) return `${prefix}请填写计划开始和结束日期`
  return item.planStartDate > item.planFinishDate ? `${prefix}计划结束日期不能早于开始日期` : ''
}
const save = async () => {
  if (saving.value || readonly.value) return
  if (!form.value.templateCode.trim() || !form.value.templateName.trim() || !form.value.items.length) { formError.value = '工序模板保存：请填写模板编码、名称并至少添加一道工序'; return }
  for (const [index, item] of form.value.items.entries()) { const message = validateItem(item, index); if (message) { formError.value = `工序模板保存：${message}`; return } }
  saving.value = true; formError.value = ''
  try {
    const data: TemplateSave = {
      ...form.value,
      items: form.value.items.map(({ savedTaxRateLocked, netInitialLaborAmount, ...item }, index) => ({
        ...item,
        sortNo: index + 1,
        initialLaborAmount: item.initialLaborAmount.trim() || undefined,
        taxRate: savedTaxRate(item.taxRate),
        weightPercent: String(item.weightPercent ?? '0'),
        defaultOwnerDeptId: item.defaultOwnerDeptId || undefined,
        defaultOwnerUserId: item.defaultOwnerUserId || undefined
      }))
    }
    if (data.id) await updateTemplate({ ...data, id: data.id })
    else await createTemplate(data)
    uni.showToast({ title: '模板已保存', icon: 'success' }); mode.value = 'list'; await load()
  }
  catch (reason) { formError.value = reason instanceof Error ? reason.message : '工序模板保存：操作失败' }
  finally { saving.value = false }
}
const remove = (item: ProcessTemplate) => uni.showModal({ title: '删除工序模板', editable: true, placeholderText: '请输入删除原因', content: '', success: async (result) => { if (!result.confirm) return; const reason = (result.content || '').trim(); if (!reason) { uni.showToast({ title: '工序模板删除：请填写删除原因', icon: 'none' }); return } try { await deleteTemplate(item.id, reason); uni.showToast({ title: '模板已删除', icon: 'success' }); await load() } catch (cause) { uni.showToast({ title: cause instanceof Error ? cause.message : '工序模板删除：操作失败', icon: 'none' }) } } })
const backToList = () => { mode.value = 'list' }
watch(pageNo, () => void load())
onMounted(() => { if (allowed.value === 'allowed') void load() })
</script>

<template>
  <view class="business-page secondary-page"><PageHeader :title="mode==='list'?'工序模板':(form.id?'编辑工序模板':'新增工序模板')" eyebrow="PROCESS TEMPLATE" back :back-action="mode==='list' ? undefined : backToList" />
    <BusinessState v-if="allowed==='denied'" type="denied" title="无工序模板查看权限" />
    <template v-else-if="mode==='list'">
      <view class="business-toolbar zx-card"><input v-model="keyword" placeholder="模板名称" @confirm="pageNo=1;load()" /><button @click="pageNo=1;load()">查询</button></view>
      <BusinessState v-if="loading" type="loading" title="正在读取工序模板" /><BusinessState v-else-if="error" type="error" title="工序模板加载失败" :description="error" @click="load" /><BusinessState v-else-if="!rows.length" type="empty" title="暂无工序模板" />
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.templateName }}</text><text class="business-card__sub">{{ item.templateCode }}</text></view><text class="business-status" :class="{'business-status--warn':!item.enabled}">{{ item.enabled?'启用':'停用' }}</text></view><view class="business-grid"><view><text>工序数量</text><text>{{ item.itemCount ?? item.items?.length ?? 0 }}</text></view><view><text>备注</text><text>{{ item.remark || '—' }}</text></view></view><view class="business-actions"><button @click="open(item.id,true)">详情</button><button v-if="can('project:process-template:update')" @click="open(item.id,false)">编辑</button><button v-if="can('project:process-template:delete')" class="danger" @click="remove(item)">删除</button></view></view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </template>
    <template v-else>
      
      <view class="form-card zx-card"><text class="form-card__title">模板信息</text><label class="form-field"><text>模板编码 *</text><input v-model="form.templateCode" :disabled="readonly" /></label><label class="form-field"><text>模板名称 *</text><input v-model="form.templateName" :disabled="readonly" /></label><label class="form-field"><text>状态</text><BusinessPicker :model-value="form.enabled?1:0" :options="enabledOptions" :disabled="readonly" @update:model-value="form.enabled=Number($event)===1" /></label><label class="form-field"><text>备注</text><textarea v-model="form.remark" :disabled="readonly" /></label></view>
      <view class="form-card zx-card"><view class="business-card__head"><text class="form-card__title">工序明细</text><button v-if="!readonly" class="mini-button" @click="addItem">＋ 添加工序</button></view>
        <BusinessState v-if="!form.items.length" type="empty" title="暂无工序" description="至少需要一道工序。" />
        <view v-for="(item,index) in form.items" :key="item.id||index" class="template-item"><view class="item-head"><text>第 {{ index+1 }} 道工序</text><button v-if="!readonly" @click="removeItem(index)">删除</button></view><label class="form-field"><text>工序编码 *</text><input v-model="item.processCode" :disabled="readonly" /></label><label class="form-field"><text>工序名称 *</text><input v-model="item.processName" :disabled="readonly" /></label>
          <TaxAmountFields v-model:amount="item.initialLaborAmount" v-model:tax-rate="item.taxRate"
            amount-label="含税初始工费" net-label="税后初始工费"
            :locked="item.savedTaxRateLocked || readonly || saving" :amount-disabled="readonly || saving" />
          <label class="form-field"><text>目标产出数量 *</text><input v-model="item.targetQty" type="digit" :disabled="readonly" /></label><view class="two-columns"><label class="form-field"><text>计划开始 *</text><BusinessDatePicker :value="item.planStartDate" :disabled="readonly" @change="item.planStartDate=eventValue($event)"><view class="picker-like">{{ item.planStartDate||'请选择' }}</view></BusinessDatePicker></label><label class="form-field"><text>计划结束 *</text><BusinessDatePicker :value="item.planFinishDate" :disabled="readonly" @change="item.planFinishDate=eventValue($event)"><view class="picker-like">{{ item.planFinishDate||'请选择' }}</view></BusinessDatePicker></label></view><label class="form-field"><text>默认部门</text><BusinessPicker v-model="item.defaultOwnerDeptId" :options="deptOptions" :disabled="readonly" /></label><label class="form-field"><text>默认负责人</text><BusinessPicker v-model="item.defaultOwnerUserId" :options="userOptions" :disabled="readonly" /></label><label class="form-field"><text>明细备注</text><textarea v-model="item.remark" :disabled="readonly" /></label></view>
      </view><text v-if="formError" class="form-error">{{ formError }}</text><button v-if="!readonly" class="primary-submit" :disabled="saving" @click="save">{{ saving?'保存中…':'保存工序模板' }}</button>
    </template><view class="empty-gap" />
  <FloatingAction v-if="allowed!=='denied' && mode==='list' && can('project:process-template:create')" label="新建工序模板" @click="open()" />
  </view>
</template>

<style scoped>
.form-error{padding:0;background:none}
.template-item{margin-top:22rpx;padding-top:22rpx;border-top:1rpx solid var(--zx-color-border)}.item-head{display:flex;align-items:center;justify-content:space-between}.item-head text{color:var(--zx-color-primary-dark);font-size:24rpx;font-weight:850}.item-head button{height:54rpx;margin:0;padding:0 18rpx;border-radius:12rpx;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:20rpx;line-height:54rpx}.two-columns{display:grid;grid-template-columns:1fr 1fr;gap:14rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;font-size:23rpx}</style>
