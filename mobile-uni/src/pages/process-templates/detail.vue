<script setup lang="ts">
import { computed } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { getTemplate, getDepts, getUsers } from '@/api/projectProcess'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { eventValue } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxDetail } from '@/domain/taxAmount'
const readonly = true
const { id, detail, loading, error, load } = useBusinessDetail('工序模板详情读取', () => 'project:process-template:query', async value => {
  const [item, departments, people] = await Promise.all([getTemplate(value), getDepts(), getUsers()])
  return { ...item, items: item.items || [], departments, people }
})
const form = computed(() => detail.value!)
const enabledOptions = [{ label: '启用', value: 1 }, { label: '停用', value: 0 }]
const deptOptions = computed(() => [{ label: '不指定', value: '' }, ...(detail.value?.departments || []).map(item => ({ label: item.name, value: item.id }))])
const userOptions = computed(() => [{ label: '不指定', value: '' }, ...(detail.value?.people || []).map(item => ({ label: item.name, value: item.id }))])
onLoad(query => { id.value = normalizeLongId(query?.id) || '' })

</script>
<template>
<view class="business-page secondary-page">
<PageHeader title="工序模板详情" back />
<BusinessState v-if="loading" type="loading" title="正在读取工序模板详情" />
<BusinessState v-else-if="error" type="error" title="工序模板详情加载失败" :description="error" @click="load" />
<template v-else-if="detail">

      
      <view class="form-card zx-card"><text class="form-card__title">模板信息</text><label class="form-field"><text>模板编码 *</text><input v-model="form.templateCode" :disabled="readonly" /></label><label class="form-field"><text>模板名称 *</text><input v-model="form.templateName" :disabled="readonly" /></label><label class="form-field"><text>状态</text><BusinessPicker :model-value="form.enabled?1:0" :options="enabledOptions" :disabled="readonly" @update:model-value="form.enabled=Number($event)===1" /></label><label class="form-field"><text>备注</text><textarea v-model="form.remark" :disabled="readonly" /></label></view>
      <view class="form-card zx-card"><view class="business-card__head"><text class="form-card__title">工序明细</text></view>
        <BusinessState v-if="!form.items.length" type="empty" title="暂无工序" description="至少需要一道工序。" />
        <view v-for="(item,index) in form.items" :key="item.id||index" class="template-item"><view class="item-head"><text>第 {{ index+1 }} 道工序</text></view><label class="form-field"><text>工序编码 *</text><input v-model="item.processCode" :disabled="readonly" /></label><label class="form-field"><text>工序名称 *</text><input v-model="item.processName" :disabled="readonly" /></label>
          <view class="detail-list template-labor">
            <view class="detail-row"><text>有效初始工费</text><text>{{ formatTaxDetail(effectiveAmount(item.initialLaborAmount, item.netInitialLaborAmount)) }}</text></view>
            <view class="detail-row"><text>含税初始工费</text><text>{{ formatTaxDetail(item.initialLaborAmount) }}</text></view>
            <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(item.taxRate, '%') }}</text></view>
            <view class="detail-row"><text>税后初始工费</text><text>{{ formatTaxDetail(item.netInitialLaborAmount) }}</text></view>
          </view>
          <label class="form-field"><text>目标产出数量 *</text><input v-model="item.targetQty" type="digit" :disabled="readonly" /></label><view class="two-columns"><label class="form-field"><text>计划开始 *</text><BusinessDatePicker :value="item.planStartDate" :disabled="readonly" @change="item.planStartDate=eventValue($event)"><view class="picker-like">{{ item.planStartDate||'请选择' }}</view></BusinessDatePicker></label><label class="form-field"><text>计划结束 *</text><BusinessDatePicker :value="item.planFinishDate" :disabled="readonly" @change="item.planFinishDate=eventValue($event)"><view class="picker-like">{{ item.planFinishDate||'请选择' }}</view></BusinessDatePicker></label></view><label class="form-field"><text>默认部门</text><BusinessPicker v-model="item.defaultOwnerDeptId" :options="deptOptions" :disabled="readonly" /></label><label class="form-field"><text>默认负责人</text><BusinessPicker v-model="item.defaultOwnerUserId" :options="userOptions" :disabled="readonly" /></label><label class="form-field"><text>明细备注</text><textarea v-model="item.remark" :disabled="readonly" /></label></view>
      </view>
</template><view class="empty-gap" /></view>
</template>
<style scoped>
.template-labor{padding:0}
.template-labor .detail-row{padding:12rpx 0}
.template-item{margin-top:22rpx;padding-top:22rpx;border-top:1rpx solid var(--zx-color-border)}.item-head{display:flex;align-items:center;justify-content:space-between}.item-head text{color:var(--zx-color-primary-dark);font-size:24rpx;font-weight:850}.item-head button{height:54rpx;margin:0;padding:0 18rpx;border-radius:12rpx;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:20rpx;line-height:54rpx}.two-columns{display:grid;grid-template-columns:1fr 1fr;gap:14rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;font-size:23rpx}</style>
