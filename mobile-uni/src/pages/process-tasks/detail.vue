<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxDetail, formatTaxTotal } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { getTask } from '@/api/projectProcess'
import ProcessProgress from '@/components/ProcessProgress.vue'
import type { PickerOption } from '@/components/BusinessPicker.vue'
const { id, detail, loading, error, load } = useBusinessDetail('工序详情读取', () => 'project:process-task:query', getTask)
onLoad(query => { id.value = normalizeLongId(query?.id) || '' })
const statusOptions: PickerOption[] = [{ label: '全部状态', value: '' }, { label: '待开工', value: 'pending' }, { label: '进行中', value: 'in_progress' }, { label: '已暂停', value: 'paused' }, { label: '待交接审核', value: 'pending_review' }, { label: '已完工', value: 'finished' }, { label: '返工', value: 'rework' }, { label: '已取消', value: 'canceled' }]
const statusLabel = (value: string) => statusOptions.find((item) => item.value === value)?.label || value
</script>
<template>
  <view class="business-page secondary-page">
    <PageHeader title="工序详情" back />
    <BusinessState v-if="loading" type="loading" title="正在读取工序详情" />
    <BusinessState v-else-if="error" type="error" title="工序详情加载失败" :description="error" @click="load" />
    <template v-else-if="detail">

      <view class="business-card process-detail-summary">
        <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ detail.processName }}</text><text class="business-card__sub">{{ detail.projectName || '项目名称暂缺' }} · {{ detail.processCode }}</text></view><text class="business-status" :class="{'business-status--warn':detail.overdue,'business-status--info':!detail.overdue && detail.status==='in_progress'}">{{ statusLabel(detail.status) }}</text></view>
        <ProcessProgress :value="detail.progressPercent" summary />
      </view>
      <view class="process-detail-section"><text class="detail-section-title">执行安排</text><view class="detail-list zx-card"><view v-for="item in [['来源模板',detail.templateName||'—'],['目标产出数量',formatNumber(detail.targetQty)],['负责部门',detail.ownerDeptName||'未分配'],['负责人',detail.ownerUserName||'未分配'],['计划开始',formatDate(detail.planStartDate)],['计划完成',formatDate(detail.planFinishDate)],['实际开始',formatDate(detail.startTime,true)],['实际完成',formatDate(detail.finishTime,true)],['是否逾期',detail.overdue?'是，'+(detail.overdueDays||0)+'天':'否']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
      <view class="process-detail-section">
        <text class="detail-section-title">工费与权重</text>
        <view class="detail-list zx-card">
          <view class="detail-row"><text>有效初始工费</text><text>{{ formatTaxDetail(effectiveAmount(detail.initialLaborAmount, detail.netInitialLaborAmount)) }}</text></view>
          <view class="detail-row"><text>含税初始工费</text><text>{{ formatTaxDetail(detail.initialLaborAmount) }}</text></view>
          <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(detail.taxRate, '%') }}</text></view>
          <view class="detail-row"><text>税后初始工费</text><text>{{ formatTaxDetail(detail.netInitialLaborAmount) }}</text></view>
          <view class="detail-row"><text>累计追加工费</text><text>{{ formatTaxTotal(detail.additionalLaborAmount) }}</text></view>
          <view class="detail-row"><text>工序总工费</text><text>{{ formatTaxTotal(detail.totalLaborAmount) }}</text></view>
          <view class="detail-row"><text>工序权重</text><text>{{ formatNumber(detail.weightPercent) }}%</text></view>
        </view>
      </view>
      <view class="process-detail-section"><text class="detail-section-title">备注</text><view class="detail-list zx-card"><text class="section-note">{{ detail.remark || '—' }}</text></view></view>
      <text class="section-note">实际开始时计入有效累积工费，已开始后的追加计操作当月，不按跨月重复统计。</text>
    
    </template>
    <view class="empty-gap" />
  </view>
</template>
