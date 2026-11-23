<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { formatTaxDetail, formatTaxTotal } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { getHistory } from '@/api/projectProcess'
const { id, detail, loading, error, load } = useBusinessDetail('调度记录详情读取', () => 'project:dispatch-history:query', getHistory)
onLoad(query => { id.value = normalizeLongId(query?.id) || '' })
const actions:Record<string,string>={dispatch:'派工',assign:'派工',supplement:'补派',withdraw:'撤回',handover:'交接',reassign:'改派'}
</script>
<template>
  <view class="business-page secondary-page">
    <PageHeader title="调度记录详情" back />
    <BusinessState v-if="loading" type="loading" title="正在读取调度记录详情" />
    <BusinessState v-else-if="error" type="error" title="调度记录详情加载失败" :description="error" @click="load" />
    <template v-else-if="detail">
<view class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ detail.projectName||'项目名称暂缺' }} · {{ detail.processName||'工序名称暂缺' }}</text><text class="business-card__sub">{{ detail.operatorUserName||'操作人不可用' }} · {{ formatDate(detail.operateTime,true) }}</text></view><text class="business-status">{{ actions[detail.actionType]||detail.actionType }}</text></view></view>
<view class="form-card zx-card info-section"><text class="info-section-title">人员与部门</text><view class="detail-list"><view v-for="item in [['原部门',detail.fromOwnerDeptName||'未分配'],['原负责人',detail.fromOwnerUserName||'未分配'],['新部门',detail.toOwnerDeptName||'未分配'],['新负责人',detail.toOwnerUserName||'未分配']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
<view class="form-card zx-card info-section">
  <text class="info-section-title">工费变动</text>
  <view class="detail-list">
    <view class="detail-row"><text>本次有效追加工费</text><text>{{ formatTaxDetail(detail.additionalLaborAmount) }}</text></view>
    <view class="detail-row"><text>含税追加工费</text><text>{{ formatTaxDetail(detail.grossAdditionalLaborAmount) }}</text></view>
    <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(detail.taxRate, '%') }}</text></view>
    <view class="detail-row"><text>税后追加工费</text><text>{{ formatTaxDetail(detail.netAdditionalLaborAmount) }}</text></view>
    <view v-for="item in [['工费日期',formatDate(detail.feeDate)],['实际入账日',formatDate(detail.occurDate)],['工费统计月',detail.laborMonth||'—'],['追加后总工费',formatTaxTotal(detail.totalLaborAmount)]]"
      :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view>
  </view>
</view>
<view class="form-card zx-card info-section"><text class="info-section-title">调度说明</text><view class="detail-list"><view v-for="item in [['交接进度',formatNumber(detail.transferProgress)],['原因',detail.reason||'—'],['备注',detail.remark||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
<text class="section-note">历史记录只读；原费用归属不会因人员调度而追溯改写。</text>
    </template>
    <view class="empty-gap" />
  </view>
</template>
