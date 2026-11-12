<script setup lang="ts">
import { computed } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { getTechnical } from '@/api/projectProcess'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import { toCustomEntries } from '@/domain/businessDisplay'
const readonly = true
const { id, detail, loading, error, load } = useBusinessDetail('技术准备详情读取', () => 'project:technical-prepare:query', async value => {
  const item = await getTechnical(value)
  return { ...item, drawingUrls: (item.drawingFiles || []).map(file => file.url), customEntries: toCustomEntries(item.customData) }
})
const form = computed(() => detail.value!)
const projectOptions = computed(() => detail.value ? [{ label: detail.value.projectName || '项目名称不可用', value: detail.value.projectId }] : [])
const userOptions = computed(() => detail.value?.technicalOwnerUserId ? [{ label: detail.value.technicalOwnerUserName || '负责人名称不可用', value: detail.value.technicalOwnerUserId }] : [{ label: '未指定', value: '' }])
const drawingLabels = computed(() => (detail.value?.drawingFiles || []).map((file, index) => file.name || `图纸${index + 1}`))
onLoad(query => { id.value = normalizeLongId(query?.id) || '' })

</script>
<template>
<view class="business-page secondary-page">
<PageHeader title="技术准备详情" back />
<BusinessState v-if="loading" type="loading" title="正在读取技术准备详情" />
<BusinessState v-else-if="error" type="error" title="技术准备详情加载失败" :description="error" @click="load" />
<template v-else-if="detail">

      
      <view class="form-card zx-card"><text class="form-card__title">项目与责任人</text><label class="form-field"><text>准备单号 *</text><input v-model="form.prepareNo" :disabled="readonly" /></label><label class="form-field"><text>项目 *</text><BusinessPicker v-model="form.projectId" :options="projectOptions" :disabled="readonly || Boolean(form.id)" /></label><label class="form-field"><text>技术负责人</text><BusinessPicker v-model="form.technicalOwnerUserId" :options="userOptions" :disabled="readonly" /></label></view>
      <view class="form-card zx-card info-section"><text class="info-section-title">图纸与说明</text><AttachmentEditor v-model="form.drawingUrls" :labels="drawingLabels" directory="project/technical" add-label="添加图纸" :disabled="readonly" /><label class="form-field"><text>图纸说明</text><textarea v-model="form.drawingDescription" :disabled="readonly" /></label></view><view class="form-card zx-card info-section"><text class="info-section-title">技术要求</text><label class="form-field"><text>工艺要求</text><textarea v-model="form.processRequirement" :disabled="readonly" /></label><label class="form-field"><text>技术要求</text><textarea v-model="form.technicalRequirement" :disabled="readonly" /></label><label class="form-field"><text>安全要求</text><textarea v-model="form.safetyRequirement" :disabled="readonly" /></label><label class="form-field"><text>备注</text><textarea v-model="form.remark" :disabled="readonly" /></label></view><view class="form-card zx-card info-section"><text class="info-section-title">补充字段</text><CustomFieldsEditor v-model="form.customEntries" :disabled="readonly" /></view>
      
</template><view class="empty-gap" /></view>
</template>
<style scoped>.filter-picker{margin:16rpx 0}.custom-title{margin-top:26rpx}</style>
