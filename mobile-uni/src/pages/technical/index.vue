<script setup lang="ts">
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, onMounted, ref, watch } from 'vue'

import { createTechnical, getProjectOptions, getTechnical, getTechnicalPage, getUsers, updateTechnical, type SimpleOption, type TechnicalPrepare, type TechnicalSave } from '@/api/projectProcess'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import { fromCustomEntries, toCustomEntries } from '@/domain/businessDisplay'
import { navigateTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

type Mode = 'list' | 'form'
type TechnicalForm = TechnicalSave & { customEntries: CustomFieldEntry[]; drawingUrls: string[] }
const PAGE_SIZE = 10
const mode = ref<Mode>('list'), rows = ref<TechnicalPrepare[]>([]), total = ref(0), pageNo = ref(1), prepareNo = ref('')
const projectFilter = ref(''), projects = ref<SimpleOption[]>([]), users = ref<SimpleOption[]>([])
const loading = ref(false), saving = ref(false), error = ref(''), formError = ref(''), readonly = ref(false)
const blank = (): TechnicalForm => ({ prepareNo: '', projectId: '', drawingFiles: [], drawingUrls: [], customEntries: [] })
const form = ref<TechnicalForm>(blank())
const drawingEditor = ref<{ busy: boolean; valid: boolean }>()
const drawingNameMap = ref<Record<string, string>>({})
const allowed = computed(() => decidePermission('project:technical-prepare:query'))
const can = (permission: string) => decidePermission(permission) === 'allowed'
const projectOptions = computed<PickerOption[]>(() => projects.value.map((item) => ({ label: item.name, value: item.id })))
const userOptions = computed<PickerOption[]>(() => [{ label: '不指定', value: '' }, ...users.value.map((item) => ({ label: item.name, value: item.id }))])
const drawingLabels = computed(() => form.value.drawingUrls.map((url, index) => drawingNameMap.value[url] || decodeURIComponent(url.split(/[?#]/)[0].split('/').pop() || `图纸${index + 1}`)))
const statusLabel = (status: string) => ({ draft: '草稿', pending: '待确认', confirmed: '已确认', returned: '已退回', voided: '已作废' }[status] || status)
const loadOptions = async () => { if (!projects.value.length) projects.value = await getProjectOptions(); if (!users.value.length) users.value = await getUsers() }
const load = async () => { loading.value = true; error.value = ''; try { const result = await getTechnicalPage({ pageNo: pageNo.value, pageSize: PAGE_SIZE, prepareNo: prepareNo.value.trim() || undefined, projectId: projectFilter.value || undefined }); rows.value = result.list; total.value = result.total } catch (reason) { error.value = reason instanceof Error ? reason.message : '技术准备列表读取：加载失败' } finally { loading.value = false } }
const open = async (itemId?: string, readOnly = false) => {
  if (readOnly && itemId) { try { await navigateTo(`/pages/technical/detail?id=${encodeURIComponent(itemId)}`) } catch { error.value = '技术准备详情页面打开失败，请重试' }; return }

  formError.value = ''; readonly.value = readOnly
  try { await loadOptions(); if (itemId) { const item = await getTechnical(itemId); const files = item.drawingFiles || []; drawingNameMap.value = Object.fromEntries(files.map((file) => [file.url, file.name])); form.value = { ...item, drawingUrls: files.map((file) => file.url), customEntries: toCustomEntries(item.customData) } } else { drawingNameMap.value = {}; form.value = blank() } mode.value = 'form' }
  catch (reason) { error.value = reason instanceof Error ? reason.message : '技术准备读取：加载失败' }
}
const save = async () => {
  if (saving.value || readonly.value) return
  if (!form.value.prepareNo.trim() || !form.value.projectId) { formError.value = '技术准备保存：请填写准备单号并选择项目'; return }
  if (drawingEditor.value?.busy) {
    formError.value = '技术准备保存：请等待图纸上传完成'
    return
  }
  if (drawingEditor.value?.valid === false) {
    formError.value = '技术准备保存：请重新上传失败的图纸'
    return
  }
  saving.value = true; formError.value = ''
  const drawingFiles = form.value.drawingUrls.map((url, index) => ({ url, name: drawingNameMap.value[url] || decodeURIComponent(url.split(/[?#]/)[0].split('/').pop() || `图纸${index + 1}`) }))
  const data: TechnicalSave = { id: form.value.id, prepareNo: form.value.prepareNo.trim(), projectId: form.value.projectId, technicalOwnerUserId: form.value.technicalOwnerUserId || undefined, drawingFiles, drawingDescription: form.value.drawingDescription?.trim(), processRequirement: form.value.processRequirement?.trim(), technicalRequirement: form.value.technicalRequirement?.trim(), safetyRequirement: form.value.safetyRequirement?.trim(), customData: fromCustomEntries(form.value.customEntries), remark: form.value.remark?.trim() }
  try { if (data.id) await updateTechnical(data as TechnicalSave & { id: string }); else await createTechnical(data); uni.showToast({ title: '技术准备已保存', icon: 'success' }); mode.value = 'list'; await load() }
  catch (reason) { formError.value = reason instanceof Error ? reason.message : '技术准备保存：操作失败' }
  finally { saving.value = false }
}
const backToList = () => { mode.value = 'list' }
watch(pageNo, () => void load())
onMounted(async () => { if (allowed.value === 'allowed') { try { await loadOptions() } catch (reason) { error.value = reason instanceof Error ? reason.message : '技术准备选项读取：加载失败' }; await load() } })
</script>

<template>
  <view class="business-page secondary-page"><PageHeader :title="mode==='list'?'技术准备':(form.id?'编辑技术准备':'新增技术准备')" eyebrow="TECHNICAL" back :back-action="mode==='list' ? undefined : backToList" />
    <BusinessState v-if="allowed==='denied'" type="denied" title="无技术准备查看权限" />
    <template v-else-if="mode==='list'">
      <view class="business-toolbar zx-card"><input v-model="prepareNo" placeholder="准备单号" @confirm="pageNo=1;load()" /><button @click="pageNo=1;load()">查询</button></view>
      <view class="form-field filter-picker"><text>项目筛选</text><BusinessPicker v-model="projectFilter" :options="[{label:'全部项目',value:''},...projectOptions]" @update:model-value="pageNo=1;load()" /></view>
      
      <BusinessState v-if="loading" type="loading" title="正在读取技术准备" /><BusinessState v-else-if="error" type="error" title="技术准备加载失败" :description="error" @click="load" /><BusinessState v-else-if="!rows.length" type="empty" title="暂无技术准备" />
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.prepareNo }}</text><text class="business-card__sub">{{ item.projectCode || '项目编号暂缺' }} · {{ item.projectName || '项目名称暂缺' }}</text></view><text class="business-status">{{ statusLabel(item.status) }}</text></view><view class="business-grid"><view><text>客户</text><text>{{ item.customerName || '—' }}</text></view><view><text>技术负责人</text><text>{{ item.technicalOwnerUserName || '未指定' }}</text></view><view><text>项目类型</text><text>{{ item.projectType==='REPAIR'?'维修':'制作' }}</text></view><view><text>图纸</text><text>{{ item.drawingFiles?.length || 0 }} 个</text></view></view><view class="business-actions"><button @click="open(item.id,true)">详情</button><button v-if="can('project:technical-prepare:update')" @click="open(item.id,false)">编辑</button></view></view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </template>
    <template v-else>
      
      <view class="form-card zx-card"><text class="form-card__title">项目与责任人</text><label class="form-field"><text>准备单号 *</text><input v-model="form.prepareNo" :disabled="readonly" /></label><label class="form-field"><text>项目 *</text><BusinessPicker v-model="form.projectId" :options="projectOptions" :disabled="readonly || Boolean(form.id)" /></label><label class="form-field"><text>技术负责人</text><BusinessPicker v-model="form.technicalOwnerUserId" :options="userOptions" :disabled="readonly" /></label></view>
      <view class="form-card zx-card"><text class="form-card__title">图纸与技术要求</text>
        <AttachmentEditor ref="drawingEditor" v-model="form.drawingUrls" :labels="drawingLabels" directory="project/technical" add-label="添加图纸" :disabled="readonly || saving" />
        <label class="form-field"><text>图纸说明</text><textarea v-model="form.drawingDescription" :disabled="readonly" /></label><label class="form-field"><text>工艺要求</text><textarea v-model="form.processRequirement" :disabled="readonly" /></label><label class="form-field"><text>技术要求</text><textarea v-model="form.technicalRequirement" :disabled="readonly" /></label><label class="form-field"><text>安全要求</text><textarea v-model="form.safetyRequirement" :disabled="readonly" /></label><label class="form-field"><text>备注</text><textarea v-model="form.remark" :disabled="readonly" /></label><text class="form-card__title custom-title">补充字段</text><CustomFieldsEditor v-model="form.customEntries" :disabled="readonly" /></view>
      <text v-if="formError" class="form-error">{{ formError }}</text>
      <button v-if="!readonly" class="primary-submit" :disabled="saving || drawingEditor?.busy" @click="save">
        {{ saving ? '保存中…' : drawingEditor?.busy ? '图纸上传中…' : '保存技术准备' }}
      </button>
    </template><view class="empty-gap" />
  <FloatingAction v-if="allowed!=='denied' && mode==='list' && can('project:technical-prepare:create')" label="新增技术准备" @click="open()" />
  </view>
</template>

<style scoped>.filter-picker{margin:16rpx 0}.custom-title{margin-top:26rpx}</style>
